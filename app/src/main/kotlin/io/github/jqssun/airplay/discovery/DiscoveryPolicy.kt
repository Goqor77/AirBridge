package io.github.jqssun.airplay.discovery

/** Pure decisions; null network snapshot means the OS could not provide a list. */
internal object DiscoveryPolicy {
    fun retryDelay(attempts: Int): Long = (2000L * (1L shl (attempts - 1).coerceIn(0, 4))).coerceAtMost(30000L)
    fun status(offline: Boolean, total: Int, ready: Int, retrying: Boolean): String = when {
        offline -> "offline"
        total > 0 && ready == total -> "ready"
        retrying -> "retrying"
        else -> "registering"
    }
    fun changed(previous: Set<String>?, current: Set<String>?): Boolean =
        current != null && (previous == null || previous != current)
}
