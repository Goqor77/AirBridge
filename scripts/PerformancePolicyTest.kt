import io.github.jqssun.airplay.performance.PerformancePolicy as P

fun main() {
    var checks = 0
    fun verify(ok: Boolean) { check(ok); checks++ }
    for (ram in listOf(false, true)) for (bit64 in listOf(false, true)) {
        verify(P.lite("auto", ram, bit64) == (ram || !bit64))
        verify(P.lite("on", ram, bit64))
        verify(!P.lite("off", ram, bit64))
        verify(P.lite("unknown", ram, bit64) == (ram || !bit64))
    }
    for (lite in listOf(false, true)) {
        verify(P.operatingRateOverride(lite, true) == true)
        verify(P.operatingRateOverride(lite, false) == false)
        verify(P.operatingRateOverride(lite, null) == if (lite) false else null)
        verify(P.networkDisplayIntervalMs(lite) == if (lite) 10000L else 3000L)
    }
    println("PASS: $checks performance policy checks")
}
