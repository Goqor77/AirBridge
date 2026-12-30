package io.github.jqssun.airplay.dlna

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.URL

/** Reject redirects and revalidate every requested URI, including subsequent seeks. */
@UnstableApi
internal class LanDataSource(private val address:Inet4Address, private val prefix:Int):BaseDataSource(true) {
    private var connection:HttpURLConnection?=null
    private var stream:InputStream?=null
    private var currentUri:Uri?=null
    private var remaining:Long=C.LENGTH_UNSET.toLong()
    private var opened=false
    override fun open(dataSpec:DataSpec):Long {
        transferInitializing(dataSpec)
        val validated=DlnaProtocol.mediaUri(dataSpec.uri.toString(),address,prefix) ?: throw IOException("Local HTTP URL required")
        if(dataSpec.httpMethod!=DataSpec.HTTP_METHOD_GET) throw IOException("GET only")
        try {
            val c=(URL(validated.toASCIIString()).openConnection(java.net.Proxy.NO_PROXY) as HttpURLConnection).apply { instanceFollowRedirects=false;connectTimeout=5000;readTimeout=8000;setRequestProperty("Accept-Encoding","identity") }
            connection=c
            if(dataSpec.position>0 || dataSpec.length!=C.LENGTH_UNSET.toLong()) {
                val end=if(dataSpec.length==C.LENGTH_UNSET.toLong()) "" else (dataSpec.position+dataSpec.length-1).toString()
                c.setRequestProperty("Range","bytes=${dataSpec.position}-$end")
            }
            val code=c.responseCode
            if(code!=200 && code!=206 || dataSpec.position>0 && code!=206)throw IOException("HTTP $code or unsupported range")
            if(code==206 && !c.getHeaderField("Content-Range").orEmpty().startsWith("bytes ${dataSpec.position}-"))throw IOException("Unexpected range")
            val count=c.getHeaderField("Content-Length")?.toLongOrNull()?.takeIf{it>=0}?:C.LENGTH_UNSET.toLong()
            remaining=if(dataSpec.length!=C.LENGTH_UNSET.toLong()) dataSpec.length else count
            stream=c.inputStream;currentUri=dataSpec.uri;opened=true;transferStarted(dataSpec);return remaining
        }catch(e:Exception){close();throw IOException("Local media request failed",e)}
    }
    override fun read(buffer:ByteArray,offset:Int,length:Int):Int {
        if(length==0)return 0;if(remaining==0L)return C.RESULT_END_OF_INPUT
        val limit=if(remaining<0)length else minOf(length.toLong(),remaining).toInt()
        val n=stream?.read(buffer,offset,limit)?:throw IOException("Not open")
        if(n<0)return C.RESULT_END_OF_INPUT
        if(remaining>=0)remaining-=n;bytesTransferred(n);return n
    }
    override fun getUri():Uri?=currentUri
    override fun close(){try{stream?.close()}finally{stream=null;connection?.disconnect();connection=null;currentUri=null;if(opened){opened=false;transferEnded()}}}
}
