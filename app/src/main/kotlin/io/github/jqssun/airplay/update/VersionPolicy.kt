package io.github.jqssun.airplay.update

object VersionPolicy {
    private val stable = Regex("v?(0|[1-9][0-9]{0,8})\\.(0|[1-9][0-9]{0,8})\\.(0|[1-9][0-9]{0,8})")
    fun parse(value: String): List<Int>? = stable.matchEntire(value)?.groupValues?.drop(1)?.map { it.toInt() }
    fun newer(current: String, candidate: String): Boolean? {
        val a = parse(current) ?: return null
        val b = parse(candidate) ?: return null
        for (i in a.indices) if (a[i] != b[i]) return b[i] > a[i]
        return false
    }
}
