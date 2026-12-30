package io.github.jqssun.airplay.dlna

import android.app.Activity
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.wifi.WifiManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.*
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import io.github.jqssun.airplay.R
import io.github.jqssun.airplay.hasLocalNetwork
import io.github.jqssun.airplay.ui.networkInfo
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.Proxy
import java.net.URL
import java.util.UUID
import java.util.concurrent.FutureTask
import java.util.concurrent.Future
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Manually enabled foreground receiver; the user leaves AirPlay stopped before opening this screen. */
@UnstableApi
class DlnaActivity:Activity() {
    private lateinit var status:TextView
    private lateinit var surface:SurfaceView
    private lateinit var image:ImageView
    private lateinit var start:Button
    private lateinit var stop:Button
    private lateinit var play:Button
    private lateinit var progress:SeekBar
    private lateinit var timing:TextView
    private lateinit var rewind:Button
    private lateinit var forward:Button
    private lateinit var mediaTitle:TextView
    private val ui=Handler(Looper.getMainLooper())
    private var dragging=false
    private val ticker=object:Runnable{override fun run(){refreshControls();ui.postDelayed(this,750)}}
    private var server:DlnaServer?=null
    private var lock:WifiManager.MulticastLock?=null
    private var player:ExoPlayer?=null
    private var address:Inet4Address?=null
    private var prefix=0
    private var uri="";private var metadata="";private var photo=false
    private var state="NO_MEDIA_PRESENT";private var failed=false
    private var volume=100;private var muted=false
    @Volatile private var generation=0L
    private val photoExecutor=Executors.newSingleThreadExecutor()
    private var photoJob:Future<*>?=null
    @Volatile private var photoConnection:HttpURLConnection?=null
    private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState);window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setBackgroundColor(Color.rgb(12,16,23));setPadding(dp(24),dp(12),dp(24),dp(12))}
        fun label(size:Float)=TextView(this).apply{textSize=size;setTextColor(Color.WHITE);gravity=Gravity.CENTER}
        root.addView(label(24f).apply{text=getString(R.string.dlna_title)})
        status=label(17f).apply{text=getString(R.string.dlna_stopped)};root.addView(status)
        root.addView(label(13f).apply{text=getString(R.string.dlna_warning)})
        mediaTitle=label(16f).apply{maxLines=1;ellipsize=android.text.TextUtils.TruncateAt.END;setTextColor(Color.rgb(131,201,255))};root.addView(mediaTitle)
        val frame=FrameLayout(this).apply{setBackgroundColor(Color.BLACK)}
        surface=SurfaceView(this);image=ImageView(this).apply{scaleType=ImageView.ScaleType.FIT_CENTER;visibility=View.GONE}
        frame.addView(surface,FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT));frame.addView(image,FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT))
        surface.visibility=View.INVISIBLE
        root.addView(frame,LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1f))
        val timeline=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
        timing=label(12f);timeline.addView(timing)
        progress=SeekBar(this).apply{max=1000;isEnabled=false;keyProgressIncrement=10;progressTintList=ColorStateList.valueOf(Color.rgb(131,201,255));thumbTintList=progressTintList;contentDescription=getString(R.string.dlna_timeline)}
        timeline.addView(progress,LinearLayout.LayoutParams(0,dp(40),1f));root.addView(timeline)
        progress.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
            override fun onStartTrackingTouch(bar:SeekBar){dragging=true}
            override fun onStopTrackingTouch(bar:SeekBar){dragging=false;seekFraction(bar.progress)}
            override fun onProgressChanged(bar:SeekBar,value:Int,fromUser:Boolean){if(fromUser&&!dragging)seekFraction(value)}
        })
        val buttons=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER}
        fun button(text:Int,click:()->Unit)=Button(this).apply{
            setText(text);setAllCaps(false);textSize=13f;setTextColor(Color.WHITE);minWidth=dp(78);minimumWidth=dp(78)
            backgroundTintList=ColorStateList(arrayOf(intArrayOf(-android.R.attr.state_enabled),intArrayOf(android.R.attr.state_focused),intArrayOf()),intArrayOf(Color.rgb(32,39,49),Color.rgb(44,91,137),Color.rgb(24,39,57)))
            setOnClickListener{click()};buttons.addView(this,LinearLayout.LayoutParams(0,dp(48),1f).apply{setMargins(dp(3),0,dp(3),0)})
        }
        start=button(R.string.btn_start){begin()};stop=button(R.string.btn_stop){end()}.apply{isEnabled=false}
        rewind=button(R.string.dlna_rewind){skip(-10000)}.apply{isEnabled=false}
        play=button(R.string.dlna_play_pause){if(state=="PLAYING"||state=="TRANSITIONING") pauseMedia() else playMedia()}.apply{isEnabled=false}
        forward=button(R.string.dlna_forward){skip(10000)}.apply{isEnabled=false}
        button(R.string.cd_back){finish()};root.addView(buttons);setContentView(root);start.requestFocus();refreshControls()
    }
    private fun seekFraction(value:Int){player?.let{p->if(p.isCurrentMediaItemSeekable&&p.duration>0)p.seekTo((p.duration*(value/1000.0)).toLong())}}
    private fun skip(delta:Long){player?.let{p->if(p.isCurrentMediaItemSeekable&&p.duration>0)p.seekTo((p.currentPosition+delta).coerceIn(0,p.duration))}}
    private fun refreshControls(){
        val p=player;val duration=p?.duration?.coerceAtLeast(0)?:0L;val pos=p?.currentPosition?.coerceAtLeast(0)?:0L
        val seekable=p?.isCurrentMediaItemSeekable==true&&duration>0&&!photo
        progress.isEnabled=seekable;rewind.isEnabled=seekable;forward.isEnabled=seekable
        if(!dragging)progress.progress=if(duration>0)(1000.0*pos/duration).toInt().coerceIn(0,1000)else 0
        timing.text="${DlnaServices.time(pos)} / ${DlnaServices.time(duration)}"
        play.setText(if(state=="PLAYING"||state=="TRANSITIONING")R.string.dlna_pause_only else R.string.dlna_play_only)
        play.isEnabled=uri.isNotEmpty()&&(!photo||state!="PLAYING"&&state!="TRANSITIONING")
    }
    override fun onStart(){super.onStart();ui.post(ticker)}
    private fun begin(){
        if(server!=null)return
        val ip=DlnaProtocol.ipv4(networkInfo(this).second)
        val bits=ip?.let{a->runCatching{NetworkInterface.getByInetAddress(a)?.interfaceAddresses?.firstOrNull{it.address==a}?.networkPrefixLength?.toInt()}.getOrNull()}
        if(!hasLocalNetwork()||ip==null||!ip.isSiteLocalAddress||bits==null||bits !in 1..30){status.setText(R.string.dlna_error);return}
        address=ip;prefix=bits
        try{
            val wifi=applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            lock=wifi?.createMulticastLock("AirBridge-DLNA")?.apply{setReferenceCounted(false);acquire()}
            val prefs=getSharedPreferences("dlna_receiver",MODE_PRIVATE)
            val uuid=prefs.getString("uuid",null)?:"uuid:${UUID.randomUUID()}".also{prefs.edit().putString("uuid",it).apply()}
            lateinit var s:DlnaServer
            s=DlnaServer(ip,bits,uuid,"AirBridge DLNA",{service,action->
                val task=FutureTask{if(server===s)handle(service,action) else fault(501,"Stopped")}
                runOnUiThread(task)
                try{task.get(2,TimeUnit.SECONDS)}catch(_:Exception){task.cancel(false);fault(501,"Unavailable")}
            },{runOnUiThread{if(server===s)status.text=getString(R.string.dlna_ready,ip.hostAddress)}},{runOnUiThread{if(server===s){end();status.setText(R.string.dlna_error)}}},{service->
                val task=FutureTask{if(server===s)eventState(service) else emptyMap()};runOnUiThread(task)
                try{task.get(2,TimeUnit.SECONDS)}catch(e:Exception){task.cancel(false);throw e}
            })
            server=s;start.isEnabled=false;stop.isEnabled=true;stop.requestFocus();status.setText(R.string.pc_starting);s.start()
        }catch(_:Exception){end();status.setText(R.string.dlna_error)}
    }
    private fun fault(code:Int,message:String)=DlnaServer.Reply(500,DlnaProtocol.fault(code,message))
    private fun handle(service:String,a:DlnaProtocol.Action):DlnaServer.Reply{
        val args=a.args
        if(service!=DlnaProtocol.CM && args["InstanceID"]!="0")return fault(718,"Invalid InstanceID")
        if(service==DlnaProtocol.RC && args["Channel"]!="Master")return fault(402,"Invalid Channel")
        val pos=player?.currentPosition?:0L;val dur=(player?.duration?:0L).coerceAtLeast(0)
        val fields:Map<String,String> = when(a.name){
            "SetAVTransportURI"->{val raw=args.getValue("CurrentURI");val ip=address?:return fault(501,"Stopped");if(DlnaProtocol.mediaUri(raw,ip,prefix)==null)return fault(716,"Local HTTP URL required");clearMedia();uri=raw;metadata=args.getValue("CurrentURIMetaData");mediaTitle.text=DlnaServices.title(metadata,uri);photo=DlnaServices.isPhoto(uri,metadata);state="STOPPED";play.isEnabled=true;emptyMap()}
            "Play"->{if(args["Speed"]!="1"||uri.isEmpty())return fault(701,"Transition not available");playMedia();emptyMap()}
            "Pause"->{if(player==null||photo)return fault(701,"Transition not available");pauseMedia();emptyMap()}
            "Stop"->{stopMedia();emptyMap()}
            "Seek"->{val p=player?:return fault(701,"Transition not available");if(args["Unit"] !in listOf("REL_TIME","ABS_TIME")||!p.isCurrentMediaItemSeekable)return fault(710,"Seek mode not supported");val time=DlnaServices.parseTime(args.getValue("Target"))?:return fault(711,"Illegal seek target");p.seekTo(if(dur>0)time.coerceAtMost(dur) else time);emptyMap()}
            "GetTransportInfo"->mapOf("CurrentTransportState" to state,"CurrentTransportStatus" to if(failed)"ERROR_OCCURRED" else "OK","CurrentSpeed" to "1")
            "GetPositionInfo"->mapOf("Track" to if(uri.isEmpty())"0" else "1","TrackDuration" to DlnaServices.time(dur),"TrackMetaData" to metadata,"TrackURI" to uri,"RelTime" to DlnaServices.time(pos),"AbsTime" to DlnaServices.time(pos),"RelCount" to "2147483647","AbsCount" to "2147483647")
            "GetMediaInfo"->mapOf("NrTracks" to if(uri.isEmpty())"0" else "1","MediaDuration" to DlnaServices.time(dur),"CurrentURI" to uri,"CurrentURIMetaData" to metadata,"NextURI" to "","NextURIMetaData" to "","PlayMedium" to if(uri.isEmpty())"NONE" else "NETWORK","RecordMedium" to "NOT_IMPLEMENTED","WriteStatus" to "NOT_IMPLEMENTED")
            "GetTransportSettings"->mapOf("PlayMode" to "NORMAL","RecQualityMode" to "NOT_IMPLEMENTED")
            "GetDeviceCapabilities"->mapOf("PlayMedia" to "NETWORK","RecMedia" to "NOT_IMPLEMENTED","RecQualityModes" to "NOT_IMPLEMENTED")
            "GetCurrentTransportActions"->mapOf("Actions" to if(uri.isEmpty())"" else if(photo)"Play,Stop" else "Play,Pause,Stop${if(player?.isCurrentMediaItemSeekable==true)",Seek" else ""}")
            "GetVolume"->mapOf("CurrentVolume" to volume.toString())
            "SetVolume"->{volume=args["DesiredVolume"]?.toIntOrNull()?.takeIf{it in 0..100}?:return fault(402,"Invalid Volume");gain();emptyMap()}
            "GetMute"->mapOf("CurrentMute" to if(muted)"1" else "0")
            "SetMute"->{muted=when(args["DesiredMute"]){"1","true"->true;"0","false"->false;else->return fault(402,"Invalid Mute")};gain();emptyMap()}
            "GetProtocolInfo"->mapOf("Source" to "","Sink" to DlnaServices.sink)
            "GetCurrentConnectionIDs"->mapOf("ConnectionIDs" to "0")
            "GetCurrentConnectionInfo"->{if(args["ConnectionID"]!="0")return fault(706,"Invalid Connection");mapOf("RcsID" to "0","AVTransportID" to "0","ProtocolInfo" to "","PeerConnectionManager" to "","PeerConnectionID" to "-1","Direction" to "Input","Status" to "OK")}
            else->return fault(401,"Invalid Action")
        }
        return DlnaServer.Reply(200,DlnaProtocol.envelope(service,a.name,fields))
    }
    private fun eventState(service:String):Map<String,String> {
        fun attr(name:String,value:String)="<$name val=\"${DlnaProtocol.xml(value)}\"/>"
        return when(service){
            DlnaProtocol.AV->mapOf("LastChange" to ("<Event xmlns=\"urn:schemas-upnp-org:metadata-1-0/AVT/\"><InstanceID val=\"0\">"+attr("TransportState",state)+attr("TransportStatus",if(failed)"ERROR_OCCURRED" else "OK")+attr("AVTransportURI",uri)+attr("CurrentTrackURI",uri)+"</InstanceID></Event>"))
            DlnaProtocol.RC->mapOf("LastChange" to "<Event xmlns=\"urn:schemas-upnp-org:metadata-1-0/RCS/\"><InstanceID val=\"0\"><Volume channel=\"Master\" val=\"$volume\"/><Mute channel=\"Master\" val=\"${if(muted)1 else 0}\"/></InstanceID></Event>")
            DlnaProtocol.CM->mapOf("SourceProtocolInfo" to "","SinkProtocolInfo" to DlnaServices.sink,"CurrentConnectionIDs" to "0")
            else->emptyMap()
        }
    }
    private fun gain(){player?.volume=if(muted)0f else volume/100f}
    private fun playMedia(){
        if(uri.isEmpty()||server==null)return
        if(photo){if(state=="PLAYING"||state=="TRANSITIONING")return;loadPhoto();return}
        player?.let{if(it.playerError==null){if(it.playbackState==Player.STATE_ENDED)it.seekTo(0);it.play();state=if(it.playbackState==Player.STATE_BUFFERING)"TRANSITIONING" else "PLAYING";return};player=null;it.release()}
        val ip=address?:return
        try{
            failed=false;state="TRANSITIONING";image.visibility=View.GONE;surface.visibility=View.VISIBLE
            val p=ExoPlayer.Builder(this).build();player=p
            p.addListener(object:Player.Listener{
                override fun onPlaybackStateChanged(s:Int){if(player!==p)return;state=when(s){Player.STATE_BUFFERING->"TRANSITIONING";Player.STATE_READY->if(p.playWhenReady)"PLAYING" else "PAUSED_PLAYBACK";Player.STATE_ENDED->"STOPPED";else->"STOPPED"};if(s==Player.STATE_READY)status.setText(R.string.dlna_playing)}
                override fun onPlayerError(error:androidx.media3.common.PlaybackException){if(player===p){failed=true;state="STOPPED";status.setText(R.string.dlna_media_error)}}
            });p.setVideoSurfaceView(surface);gain();p.setMediaSource(ProgressiveMediaSource.Factory(DataSource.Factory{LanDataSource(ip,prefix)}).createMediaSource(MediaItem.fromUri(uri)));p.prepare();p.play()
        }catch(_:Exception){stopMedia();failed=true;status.setText(R.string.dlna_media_error)}
    }
    private fun loadPhoto(){
        val ip=address?:return;val validated=DlnaProtocol.mediaUri(uri,ip,prefix)?:return
        val g=++generation;state="TRANSITIONING";failed=false
        photoJob=photoExecutor.submit {
            if(g!=generation)return@submit
            var bitmap:android.graphics.Bitmap?=null;var c:HttpURLConnection?=null
            try{c=URL(validated.toASCIIString()).openConnection(Proxy.NO_PROXY) as HttpURLConnection;photoConnection=c;if(g!=generation)error("Cancelled");c.instanceFollowRedirects=false;c.connectTimeout=5000;c.readTimeout=5000
                if(c.responseCode!=200)error("HTTP");val limit=12*1024*1024;val out=ByteArrayOutputStream();val buf=ByteArray(8192);val deadline=System.nanoTime()+20_000_000_000L
                c.inputStream.use{input->while(true){if(g!=generation||Thread.currentThread().isInterrupted||System.nanoTime()>deadline)error("Cancelled or timeout");val n=input.read(buf);if(n<0)break;if(out.size()+n>limit)error("Too large");out.write(buf,0,n)}}
                val data=out.toByteArray();val options=BitmapFactory.Options().apply{inJustDecodeBounds=true};BitmapFactory.decodeByteArray(data,0,data.size,options)
                if(options.outWidth !in 1..16000||options.outHeight !in 1..16000||options.outMimeType !in listOf("image/jpeg","image/png","image/webp"))error("Unsupported image")
                var sample=1;while(options.outWidth/sample>1920||options.outHeight/sample>1080)sample*=2
                bitmap=BitmapFactory.decodeByteArray(data,0,data.size,BitmapFactory.Options().apply{inSampleSize=sample})
            }catch(_:Exception){}finally{c?.disconnect();if(photoConnection===c)photoConnection=null}
            val result=bitmap;runOnUiThread{if(g!=generation||server==null){result?.recycle()}else if(result==null){failed=true;state="STOPPED";status.setText(R.string.dlna_media_error)}else{surface.visibility=View.INVISIBLE;image.visibility=View.VISIBLE;image.setImageBitmap(result);state="PLAYING";status.setText(R.string.dlna_playing)}}
        }
    }
    private fun pauseMedia(){player?.pause();if(player!=null)state="PAUSED_PLAYBACK"}
    private fun stopMedia(){generation++;photoJob?.cancel(true);photoJob=null;photoConnection?.disconnect();photoConnection=null;player?.let{player=null;it.release()};image.setImageDrawable(null);image.visibility=View.GONE;surface.visibility=View.INVISIBLE;state=if(uri.isEmpty())"NO_MEDIA_PRESENT" else "STOPPED";failed=false}
    private fun clearMedia(){stopMedia();uri="";metadata="";mediaTitle.text="";photo=false;state="NO_MEDIA_PRESENT";play.isEnabled=false}
    private fun end(){val s=server;server=null;s?.close();clearMedia();runCatching{lock?.release()};lock=null;address=null;start.isEnabled=true;stop.isEnabled=false;start.requestFocus();status.setText(R.string.dlna_stopped)}
    override fun onStop(){ui.removeCallbacks(ticker);end();super.onStop()}
    override fun onDestroy(){photoExecutor.shutdownNow();super.onDestroy()}
}
