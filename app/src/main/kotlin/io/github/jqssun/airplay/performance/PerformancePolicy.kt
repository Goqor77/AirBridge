package io.github.jqssun.airplay.performance

/** Pure policy: architecture refers to this process, not the advertised device ABI list. */
object PerformancePolicy {
    fun lite(mode: String, lowRam: Boolean, process64Bit: Boolean): Boolean = when (mode) {
        "on" -> true
        "off" -> false
        else -> lowRam || !process64Bit
    }

    fun networkDisplayIntervalMs(lite: Boolean): Long = if (lite) 10_000L else 3_000L
    fun operatingRateOverride(lite: Boolean, override: Boolean?): Boolean? = override ?: if (lite) false else null
}
