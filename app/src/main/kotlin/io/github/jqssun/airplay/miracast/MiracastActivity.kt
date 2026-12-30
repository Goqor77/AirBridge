package io.github.jqssun.airplay.miracast

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.wifi.WifiManager
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import io.github.jqssun.airplay.R
import io.github.jqssun.airplay.service.AirPlayService

/** Launches an existing firmware receiver only; does not advertise or decode WFD. */
class MiracastActivity : Activity() {
    private data class Entry(val component: ComponentName, val label: String, val candidate: Boolean)
    private lateinit var root: LinearLayout
    private var showAll = false
    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scroll = ScrollView(this).apply { isFillViewport = true; setBackgroundColor(Color.rgb(12,16,23)) }
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(32),dp(20),dp(32),dp(20)) }
        scroll.addView(root)
        setContentView(scroll)
    }
    override fun onResume() { super.onResume(); render() }
    private fun text(value: CharSequence, size: Float = 18f) {
        root.addView(TextView(this).apply { text = value; textSize = size; setTextColor(Color.WHITE); setPadding(0,dp(6),0,dp(6)); gravity = Gravity.START })
    }
    private fun button(label: CharSequence, enabled: Boolean = true, action: () -> Unit): Button = Button(this).apply {
        text = label; isEnabled = enabled; isFocusable = enabled; setOnClickListener { action() }; root.addView(this)
    }
    private fun entries(): List<Entry> {
        val pm = packageManager
        val categories = listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)
        return categories.flatMap { category ->
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(category), 0)
        }.mapNotNull { ri ->
            val a = ri.activityInfo ?: return@mapNotNull null
            val system = a.applicationInfo.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            val permitted = a.permission.isNullOrEmpty() || checkSelfPermission(a.permission) == PackageManager.PERMISSION_GRANTED
            if (!MiracastPolicy.eligible(system, a.exported, a.enabled && a.applicationInfo.enabled, permitted, a.packageName == packageName)) return@mapNotNull null
            val label = ri.loadLabel(pm).toString()
            Entry(ComponentName(a.packageName, a.name), label, MiracastPolicy.candidate(label, a.packageName, a.name))
        }.distinctBy { it.component }.sortedWith(compareByDescending<Entry> { it.candidate }.thenBy { it.label.lowercase(java.util.Locale.ROOT) })
    }
    private fun render() {
        root.removeAllViews()
        text(getString(R.string.mira_title), 30f)
        text(getString(R.string.mira_limit))
        val wifi = applicationContext.getSystemService(WIFI_SERVICE) as? WifiManager
        val direct = packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)
        text(getString(if (direct) R.string.mira_direct_yes else R.string.mira_direct_no))
        text(getString(if (wifi?.isWifiEnabled == true) R.string.mira_wifi_on else R.string.mira_wifi_off))
        val blocked = AirPlayService.castAirPlayRunning
        if (blocked) text(getString(R.string.mira_stop_airplay))
        val all = runCatching { entries() }.getOrDefault(emptyList())
        val matches = all.filter { it.candidate }
        text(if (matches.isEmpty()) getString(R.string.mira_none) else getString(R.string.mira_found, matches.size))
        val first = button(getString(R.string.mira_wifi_settings)) {
            try { startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) } catch (_: Exception) { error() }
        }
        button(getString(if (showAll) R.string.mira_hide_all else R.string.mira_show_all)) { showAll = !showAll; render() }
        (if (showAll) all else matches).forEach { entry ->
            button("${entry.label} · ${entry.component.packageName}", !blocked) { confirm(entry) }
        }
        text(getString(R.string.mira_sender_hint))
        button(getString(R.string.mira_back)) { finish() }
        first.requestFocus()
    }
    private fun confirm(entry: Entry) {
        AlertDialog.Builder(this).setTitle(entry.label).setMessage(R.string.mira_confirm)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                if (AirPlayService.castAirPlayRunning) { render(); return@setPositiveButton }
                // Revalidate the component before dispatch; do not accept arbitrary intents or extras.
                if (runCatching { entries().none { it.component == entry.component } }.getOrDefault(true)) { error(); return@setPositiveButton }
                try { startActivity(Intent(Intent.ACTION_MAIN).setComponent(entry.component)) } catch (_: Exception) { error() }
            }.show()
    }
    private fun error() { AlertDialog.Builder(this).setMessage(R.string.mira_launch_error).setPositiveButton(android.R.string.ok, null).show() }
}
