package io.github.jqssun.airplay.security

data class SessionEvent(val time: Long, val kind: String, val count: Int)
object SessionPolicy {
    const val LIMIT = 50
    val kinds = setOf("open", "close", "reset", "stop")
    fun decode(raw: String): List<SessionEvent> = raw.lineSequence().take(LIMIT).mapNotNull { row ->
        val p = row.split('|')
        if (p.size != 3) return@mapNotNull null
        val time = p[0].toLongOrNull() ?: return@mapNotNull null
        val count = p[2].toIntOrNull() ?: return@mapNotNull null
        if (time < 0 || p[1] !in kinds || count < 0) null else SessionEvent(time, p[1], count)
    }.toList()
    fun append(raw: String, e: SessionEvent): String {
        if (e.time < 0 || e.kind !in kinds || e.count < 0) return raw
        return (listOf(e) + decode(raw)).take(LIMIT).joinToString("\n") { "${it.time}|${it.kind}|${it.count}" }
    }
}
