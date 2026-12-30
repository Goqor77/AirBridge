import io.github.jqssun.airplay.castconnect.CastMediaPolicy
fun main() {
    val accepted = listOf("https://example.org/video.mp4", "https://example.org:443/a.m3u8?x=1", "HTTPS://example.org/audio.mp3")
    val rejected = listOf("", "http://example.org/a", "file:///etc/passwd", "content://media/a", "https://user:pass@example.org/a", "https://example.org:444/a", "https://example.org/a#frag", "https://example.org/a b", "https://", "https://example.org/\n", "https://example.org/"+"a".repeat(8192), "opaque-id")
    accepted.forEach { check(CastMediaPolicy.url(it,null)==it) }
    rejected.forEach { check(CastMediaPolicy.url(it,null)==null) }
    check(CastMediaPolicy.url(null,accepted[0])==accepted[0]); check(CastMediaPolicy.url("http://bad",accepted[0])==null)
    listOf(null,"video/mp4","audio/mpeg","application/vnd.apple.mpegurl","application/x-mpegurl","application/octet-stream").forEach { check(CastMediaPolicy.supportedMime(it)) }
    listOf("text/html","image/png","application/dash+xml").forEach { check(!CastMediaPolicy.supportedMime(it)) }
    println("PASS: 26 Cast URL / MIME checks")
}
