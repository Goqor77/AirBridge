package io.github.jqssun.airplay.dlna
import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory

fun main(){
    var checks=0
    fun verify(ok:Boolean){check(ok){"Check ${checks+1} failed"};checks++}
    val own=DlnaProtocol.ipv4("192.168.1.20")!!
    for(i in 1..254){val ip=DlnaProtocol.ipv4("192.168.1.$i")!!;verify(DlnaProtocol.sameLan(own,ip,24)==(i!=20));verify((DlnaProtocol.mediaUri("http://192.168.1.$i:8080/video.mp4",own,24)!=null)==(i!=20))}
    for(s in listOf("http://127.0.0.1/a","http://8.8.8.8/a","http://192.168.2.1/a","https://192.168.1.21/a","http://localhost/a","http://192.168.1.20/a","http://192.168.1.21@8.8.8.8/a","http://192.168.1.21/a#fragment","file:///etc/passwd","http://192.168.01.21/a","http://169.254.169.254/","http://192.168.1.21:0/a","http://192.168.1.0/a","http://192.168.1.255/a"))verify(DlnaProtocol.mediaUri(s,own,24)==null)
    val ns=DlnaProtocol.AV
    val soap="<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\"><s:Body><u:Play xmlns:u=\"$ns\"><InstanceID>0</InstanceID><Speed>1</Speed></u:Play></s:Body></s:Envelope>"
    val action=DlnaProtocol.soap(soap,ns,"\"$ns#Play\"")!!
    verify(action.name=="Play"&&action.args["Speed"]=="1"&&DlnaServices.valid(ns,action))
    verify(DlnaProtocol.soap(soap,ns,"$ns#Stop")==null)
    verify(DlnaProtocol.soap("<!DOCTYPE x>$soap",ns,"$ns#Play")==null)
    verify(DlnaProtocol.soap(soap.replace("<Speed>1</Speed>","<Speed>1</Speed><Speed>2</Speed>"),ns,"$ns#Play")==null)
    verify(!DlnaServices.valid(ns,action.copy(args=mapOf("InstanceID" to "0"))))
    fun req(s:String)=DlnaProtocol.readRequest(ByteArrayInputStream(s.toByteArray()))
    verify(req("GET /device.xml HTTP/1.1\r\nHost: tv\r\n\r\n").path=="/device.xml")
    verify(req("POST /av/control HTTP/1.1\r\nContent-Length: 3\r\n\r\nabc").body=="abc")
    for(s in listOf("Content-Length: 999999","Content-Length: -1","Transfer-Encoding: chunked","Content-Length: 3\r\nContent-Length: 4","Content-Length: 5"))verify(runCatching{req("POST /av/control HTTP/1.1\r\n$s\r\n\r\nabc")}.isFailure)
    val uuid="uuid:1234";val location="http://192.168.1.20:18765/device.xml"
    val search="M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nST: ssdp:all\r\n\r\n"
    verify(DlnaProtocol.searchTarget(search)=="ssdp:all");verify(DlnaProtocol.searchTarget(search.replace("ssdp:discover","bad"))==null)
    for(t in DlnaProtocol.targets(uuid)){verify(DlnaProtocol.response(uuid,t,location).contains("ST: $t\r\n"));verify(DlnaProtocol.notify(uuid,t,location,false).contains("ssdp:byebye"))}
    fun xml(s:String)=DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(ByteArrayInputStream(s.toByteArray()))
    verify(xml(DlnaServices.description(uuid,"Air & Bridge")).getElementsByTagName("friendlyName").item(0).textContent=="Air & Bridge")
    for(s in listOf(ns,DlnaProtocol.CM,DlnaProtocol.RC)){verify(xml(DlnaServices.scpd(s)).getElementsByTagName("action").length>0)}
    verify(xml(DlnaProtocol.envelope(ns,"GetMediaInfo",mapOf("CurrentURI" to "http://a/?x=1&y=2"))).getElementsByTagName("CurrentURI").item(0).textContent.endsWith("&y=2"))
    verify(xml(DlnaProtocol.fault(402,"Invalid Args")).getElementsByTagName("errorCode").item(0).textContent=="402")
    for(i in 0..3599){verify(DlnaServices.parseTime(DlnaServices.time(i*1000L))==i*1000L)}
    verify(DlnaServices.parseTime("00:00:NaN")==null);verify(DlnaServices.parseTime("00:60:00")==null)
    verify(DlnaServices.isPhoto("http://x/p.jpg?a=1",""));verify(!DlnaServices.isPhoto("http://x/a.mp4",""))
    val peer=DlnaProtocol.ipv4("192.168.1.21")!!
    verify(DlnaEvents.callback("<http://192.168.1.21:8080/event>",own,peer,24)!=null)
    for(raw in listOf("<http://192.168.1.22/event>","<http://127.0.0.1/event>","<http://192.168.1.21/event><http://192.168.1.22/event>","<https://192.168.1.21/event>"))verify(DlnaEvents.callback(raw,own,peer,24)==null)
    verify(DlnaEvents.timeout("Second-999999")==300);verify(DlnaEvents.timeout("Second-0")==null)
    DlnaEvents(own,24){emptyMap()}.use { e ->
        val h=mapOf("nt" to "upnp:event","callback" to "<http://192.168.1.21:8080/event>")
        val sub=e.request(peer,ns,"SUBSCRIBE",h);verify(sub.status==200);val sid=sub.headers.getValue("SID")
        verify(e.request(peer,ns,"SUBSCRIBE",mapOf("sid" to sid)).status==200)
        verify(e.request(DlnaProtocol.ipv4("192.168.1.22")!!,ns,"UNSUBSCRIBE",mapOf("sid" to sid)).status==412)
        verify(e.request(peer,ns,"UNSUBSCRIBE",mapOf("sid" to sid)).status==200)
        verify(e.request(peer,ns,"SUBSCRIBE",mapOf("sid" to sid)).status==412)
    }
    verify(DlnaServices.title("","http://192.168.1.21/movie.mp4")=="movie.mp4")
    verify(DlnaServices.title("<item xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><dc:title>My movie</dc:title></item>","http://192.168.1.21/file")=="My movie")
    println("PASS: $checks DLNA protocol checks")
}
