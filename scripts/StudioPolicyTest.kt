import io.github.jqssun.airplay.security.SessionPolicy
import io.github.jqssun.airplay.security.SessionEvent
import io.github.jqssun.airplay.update.VersionPolicy

fun main() {
    var log = ""
    for (i in 0L..199L) log = SessionPolicy.append(log, SessionEvent(i, "open", 1))
    val events = SessionPolicy.decode(log)
    check(events.size == 50)
    check(events.first().time == 199L && events.last().time == 150L)
    check(SessionPolicy.decode("1|pin|2\n-1|open|1\n4|close|-1\n1|open|2").size == 1)
    check(SessionPolicy.append(log, SessionEvent(0, "invalid", 1)) == log)
    check(SessionPolicy.decode("").isEmpty())
    check(VersionPolicy.newer("1.7.0", "v1.10.0") == true)
    check(VersionPolicy.newer("1.7.0", "v2.0.0") == true)
    check(VersionPolicy.newer("1.7.0", "v1.7.0") == false)
    check(VersionPolicy.newer("1.7.0", "v1.6.99") == false)
    check(VersionPolicy.newer("1.7.0", "v2.0.0-beta") == null)
    check(VersionPolicy.parse("v01.2.3") == null)
    check(VersionPolicy.parse("9999999999.0.0") == null)
    println("PASS: bounded local history, malformed event rejection, stable version comparison")
}
