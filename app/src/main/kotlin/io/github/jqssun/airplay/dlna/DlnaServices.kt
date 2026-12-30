package io.github.jqssun.airplay.dlna

internal object DlnaServices {
    private data class Arg(val name:String,val state:String,val out:Boolean=false)
    private fun i(n:String,s:String)=Arg(n,s)
    private fun o(n:String,s:String)=Arg(n,s,true)
    private val instance=i("InstanceID","A_ARG_TYPE_InstanceID")
    private val channel=i("Channel","A_ARG_TYPE_Channel")
    private val actions=mapOf(
        DlnaProtocol.AV to linkedMapOf(
            "SetAVTransportURI" to listOf(instance,i("CurrentURI","AVTransportURI"),i("CurrentURIMetaData","AVTransportURIMetaData")),
            "Play" to listOf(instance,i("Speed","TransportPlaySpeed")), "Pause" to listOf(instance),"Stop" to listOf(instance),
            "Seek" to listOf(instance,i("Unit","A_ARG_TYPE_SeekMode"),i("Target","A_ARG_TYPE_SeekTarget")),
            "GetTransportInfo" to listOf(instance,o("CurrentTransportState","TransportState"),o("CurrentTransportStatus","TransportStatus"),o("CurrentSpeed","TransportPlaySpeed")),
            "GetPositionInfo" to listOf(instance,o("Track","CurrentTrack"),o("TrackDuration","CurrentTrackDuration"),o("TrackMetaData","CurrentTrackMetaData"),o("TrackURI","CurrentTrackURI"),o("RelTime","RelativeTimePosition"),o("AbsTime","AbsoluteTimePosition"),o("RelCount","RelativeCounterPosition"),o("AbsCount","AbsoluteCounterPosition")),
            "GetMediaInfo" to listOf(instance,o("NrTracks","NumberOfTracks"),o("MediaDuration","CurrentMediaDuration"),o("CurrentURI","AVTransportURI"),o("CurrentURIMetaData","AVTransportURIMetaData"),o("NextURI","NextAVTransportURI"),o("NextURIMetaData","NextAVTransportURIMetaData"),o("PlayMedium","PlaybackStorageMedium"),o("RecordMedium","RecordStorageMedium"),o("WriteStatus","RecordMediumWriteStatus")),
            "GetTransportSettings" to listOf(instance,o("PlayMode","CurrentPlayMode"),o("RecQualityMode","CurrentRecordQualityMode")),
            "GetDeviceCapabilities" to listOf(instance,o("PlayMedia","PossiblePlaybackStorageMedia"),o("RecMedia","PossibleRecordStorageMedia"),o("RecQualityModes","PossibleRecordQualityModes")),
            "GetCurrentTransportActions" to listOf(instance,o("Actions","CurrentTransportActions"))
        ),
        DlnaProtocol.RC to linkedMapOf(
            "GetVolume" to listOf(instance,channel,o("CurrentVolume","Volume")),"SetVolume" to listOf(instance,channel,i("DesiredVolume","Volume")),
            "GetMute" to listOf(instance,channel,o("CurrentMute","Mute")),"SetMute" to listOf(instance,channel,i("DesiredMute","Mute"))
        ),
        DlnaProtocol.CM to linkedMapOf(
            "GetProtocolInfo" to listOf(o("Source","SourceProtocolInfo"),o("Sink","SinkProtocolInfo")),
            "GetCurrentConnectionIDs" to listOf(o("ConnectionIDs","CurrentConnectionIDs")),
            "GetCurrentConnectionInfo" to listOf(i("ConnectionID","A_ARG_TYPE_ConnectionID"),o("RcsID","A_ARG_TYPE_RcsID"),o("AVTransportID","A_ARG_TYPE_AVTransportID"),o("ProtocolInfo","A_ARG_TYPE_ProtocolInfo"),o("PeerConnectionManager","A_ARG_TYPE_ConnectionManager"),o("PeerConnectionID","A_ARG_TYPE_ConnectionID"),o("Direction","A_ARG_TYPE_Direction"),o("Status","A_ARG_TYPE_ConnectionStatus"))
        )
    )
    private val short=mapOf(DlnaProtocol.AV to "av",DlnaProtocol.RC to "rc",DlnaProtocol.CM to "cm")
    fun service(path:String,suffix:String)=short.entries.firstOrNull { path=="/${it.value}/$suffix" }?.key
    fun description(uuid:String,name:String)= """<?xml version="1.0"?><root xmlns="urn:schemas-upnp-org:device-1-0"><specVersion><major>1</major><minor>0</minor></specVersion><device><deviceType>${DlnaProtocol.DEVICE}</deviceType><friendlyName>${DlnaProtocol.xml(name)}</friendlyName><manufacturer>Hamato Yoshi</manufacturer><modelName>AirBridge DLNA Preview</modelName><modelNumber>3.2.0</modelNumber><UDN>$uuid</UDN><serviceList>${short.entries.joinToString("") { (s,p)->"<service><serviceType>$s</serviceType><serviceId>urn:upnp-org:serviceId:${s.substringBeforeLast(':').substringAfterLast(':')}</serviceId><SCPDURL>/$p/scpd.xml</SCPDURL><controlURL>/$p/control</controlURL><eventSubURL>/$p/event</eventSubURL></service>" }}</serviceList></device></root>"""
    fun scpd(service:String):String {
        val map=actions.getValue(service)
        val types=mapOf("A_ARG_TYPE_InstanceID" to "ui4","CurrentTrack" to "ui4","NumberOfTracks" to "ui4","RelativeCounterPosition" to "i4","AbsoluteCounterPosition" to "i4","A_ARG_TYPE_ConnectionID" to "i4","A_ARG_TYPE_RcsID" to "i4","A_ARG_TYPE_AVTransportID" to "i4","Mute" to "boolean","Volume" to "ui2")
        val variables=map.values.flatten().map {it.state}.distinct()+(if(service==DlnaProtocol.CM)emptyList() else listOf("LastChange"))
        return """<?xml version="1.0"?><scpd xmlns="urn:schemas-upnp-org:service-1-0"><specVersion><major>1</major><minor>0</minor></specVersion><actionList>${map.entries.joinToString("") { (name,args)->"<action><name>$name</name><argumentList>${args.joinToString("") { "<argument><name>${it.name}</name><direction>${if(it.out) "out" else "in"}</direction><relatedStateVariable>${it.state}</relatedStateVariable></argument>" }}</argumentList></action>" }}</actionList><serviceStateTable>${variables.joinToString("") { "<stateVariable sendEvents=\"${if(it in listOf("LastChange","SourceProtocolInfo","SinkProtocolInfo","CurrentConnectionIDs"))"yes" else "no"}\"><name>$it</name><dataType>${types[it]?:"string"}</dataType>${if(it=="Volume") "<allowedValueRange><minimum>0</minimum><maximum>100</maximum><step>1</step></allowedValueRange>" else ""}</stateVariable>" }}</serviceStateTable></scpd>"""
    }
    fun known(service:String,action:DlnaProtocol.Action)=actions[service]?.containsKey(action.name)==true
    fun valid(service:String,action:DlnaProtocol.Action)=actions[service]?.get(action.name)?.filterNot{it.out}?.map{it.name}?.toSet()==action.args.keys
    val sink="http-get:*:video/mp4:*,http-get:*:video/mpeg:*,http-get:*:audio/mpeg:*,http-get:*:audio/mp4:*,http-get:*:audio/flac:*,http-get:*:image/jpeg:*,http-get:*:image/png:*,http-get:*:image/webp:*,http-get:*:audio/aac:*"
    fun time(ms:Long):String { val s=ms.coerceAtLeast(0)/1000; return String.format(java.util.Locale.ROOT,"%02d:%02d:%02d",s/3600,s/60%60,s%60) }
    fun parseTime(raw:String):Long? { val p=raw.split(':'); if(p.size!=3) return null; val h=p[0].toLongOrNull()?:return null; val m=p[1].toLongOrNull()?:return null; val s=p[2].toDoubleOrNull()?:return null; if(h !in 0..999 || m !in 0..59 || !s.isFinite() || s<0 || s>=60) return null; return h*3600000+m*60000+(s*1000).toLong() }
    fun title(metadata:String,uri:String):String {
        // Parse untrusted metadata without external entity resolution. No XML declarations/entities required.
        val name=runCatching {
            require(metadata.length<=65536&&!metadata.contains("<!")&&metadata.count{it=='<'}<=512)
            val factory=javax.xml.parsers.DocumentBuilderFactory.newInstance().apply{isNamespaceAware=true;isExpandEntityReferences=false}
            val builder=factory.newDocumentBuilder();builder.setEntityResolver{_,_->org.xml.sax.InputSource(java.io.StringReader(""))}
            builder.setErrorHandler(org.xml.sax.helpers.DefaultHandler())
            builder.parse(org.xml.sax.InputSource(java.io.StringReader(metadata))).getElementsByTagNameNS("http://purl.org/dc/elements/1.1/","title").item(0)?.textContent
        }.getOrNull()
        return (name?.takeIf{it.isNotBlank()}?:runCatching{java.net.URI(uri).path.substringAfterLast('/')}.getOrNull().orEmpty()).replace(Regex("[\\p{Cntrl}]")," ").trim().take(100)
    }
    fun isPhoto(uri:String,metadata:String)=metadata.contains("object.item.imageItem",true) || metadata.contains("http-get:*:image/",true) || uri.substringBefore('?').substringAfterLast('.').lowercase(java.util.Locale.ROOT) in setOf("jpg","jpeg","png","webp")
}
