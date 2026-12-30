package io.github.jqssun.airplay.renderer

/** Receiver-local pacing; not a measurement of end-to-end or A/V latency. */
object LatencyPolicy {
    val modes = setOf("custom", "fast", "balanced", "stable")
    fun scheduled(mode: String, manual: Boolean) = when (mode) {
        "fast" -> false
        "balanced", "stable" -> true
        else -> manual
    }
    fun maxLeadMs(mode: String): Long = if (mode == "stable") 80L else 40L
    fun audio(mode: String, manual: AudioConfig): AudioConfig = when (mode) {
        "fast" -> manual.copy(cushionMs = 0, percentilePct = 85, oboeBufferFrames = 0, lowLatency = true)
        "balanced" -> manual.copy(cushionMs = 0, percentilePct = 95, oboeBufferFrames = 0, lowLatency = true)
        "stable" -> manual.copy(cushionMs = 0, percentilePct = 99, oboeBufferFrames = 0, lowLatency = false)
        else -> manual
    }
}

class FramePacer {
    private var basePts: Long? = null
    private var baseNs = 0L
    var resets = 0L; private set
    fun reset() { basePts = null; baseNs = 0L; resets = 0L }
    fun releaseAt(ptsUs: Long, nowNs: Long, maxLeadMs: Long): Long {
        val base = basePts
        if (base == null) { basePts = ptsUs; baseNs = nowNs; return nowNs }
        // Use a wide floating-point intermediate to avoid overflow on untrusted timestamps.
        val offset = (ptsUs.toDouble() - base.toDouble()) * 1000.0 +
            (baseNs.toDouble() - nowNs.toDouble())
        val maxLeadNs = maxLeadMs.coerceIn(0L, 100L) * 1_000_000L
        if (offset < -80_000_000.0 || offset > maxLeadNs.toDouble()) {
            basePts = ptsUs; baseNs = nowNs; resets++; return nowNs
        }
        val delay = offset.coerceAtLeast(0.0).toLong()
        return if (nowNs > Long.MAX_VALUE - delay) nowNs else nowNs + delay
    }
}
