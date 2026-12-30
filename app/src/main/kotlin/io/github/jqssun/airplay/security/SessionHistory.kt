package io.github.jqssun.airplay.security

import android.content.Context
import android.content.SharedPreferences
import io.github.jqssun.airplay.observe

object SessionHistory {
    private const val NAME = "session_history"
    private const val ENABLED = "enabled"
    private const val EVENTS = "events"
    fun prefs(context: Context): SharedPreferences = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
    fun enabled(context: Context) = prefs(context).observe { getBoolean(ENABLED, false) }
    fun events(context: Context) = prefs(context).observe { SessionPolicy.decode(getString(EVENTS, "") ?: "") }
    @Synchronized fun setEnabled(context: Context, enabled: Boolean) {
        val edit = prefs(context).edit().putBoolean(ENABLED, enabled)
        if (!enabled) edit.remove(EVENTS)
        edit.apply()
    }
    @Synchronized fun clear(context: Context) { prefs(context).edit().remove(EVENTS).apply() }
    @Synchronized fun record(context: Context, kind: String, count: Int) {
        val p = prefs(context)
        if (!p.getBoolean(ENABLED, false)) return
        val next = SessionPolicy.append(p.getString(EVENTS, "") ?: "", SessionEvent(System.currentTimeMillis(), kind, count))
        p.edit().putString(EVENTS, next).apply()
    }
}
