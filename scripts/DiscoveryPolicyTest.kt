package io.github.jqssun.airplay.discovery

fun main() {
    var checks = 0
    fun verify(expected: Any, actual: Any) { check(expected == actual) { "Expected $expected, got $actual" }; checks++ }
    listOf(2000L, 4000L, 8000L, 16000L, 30000L, 30000L).forEachIndexed { i, delay ->
        verify(delay, DiscoveryPolicy.retryDelay(i + 1))
    }
    verify(2000L, DiscoveryPolicy.retryDelay(0))
    for (attempt in 1..10000) verify(true, DiscoveryPolicy.retryDelay(attempt) in 2000L..30000L)
    verify("offline", DiscoveryPolicy.status(true, 2, 2, false))
    verify("ready", DiscoveryPolicy.status(false, 2, 2, false))
    verify("retrying", DiscoveryPolicy.status(false, 2, 1, true))
    verify("registering", DiscoveryPolicy.status(false, 2, 1, false))
    verify("registering", DiscoveryPolicy.status(false, 0, 0, false))
    val wifi = setOf("wifi:192.168.0.4")
    val eth = setOf("eth:192.168.0.5")
    verify(false, DiscoveryPolicy.changed(wifi, wifi))
    verify(true, DiscoveryPolicy.changed(wifi, eth))
    verify(true, DiscoveryPolicy.changed(wifi, emptySet()))
    verify(true, DiscoveryPolicy.changed(emptySet(), eth))
    verify(false, DiscoveryPolicy.changed(wifi, null))
    verify(true, DiscoveryPolicy.changed(null, wifi))
    verify(false, DiscoveryPolicy.changed(null, null))
    println("PASS: $checks pure discovery policy checks (not Android integration tests)")
}
