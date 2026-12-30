package io.github.jqssun.airplay.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object ReleaseLookup {
    const val PAGE = "https://github.com/Goqor77/AirBridge/releases"
    private const val API = "https://api.github.com/repos/Goqor77/AirBridge/releases/latest"
    suspend fun latest(): String? = withContext(Dispatchers.IO) {
        val conn = URL(API).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 7000
            conn.readTimeout = 7000
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("User-Agent", "AirBridge-Android")
            when (conn.responseCode) {
                404 -> null
                200 -> {
                    val raw = conn.inputStream.bufferedReader().use { reader ->
                        val buf = CharArray(4096)
                        val out = StringBuilder()
                        while (true) {
                            val n = reader.read(buf)
                            if (n < 0) break
                            check(out.length + n <= 1_000_000) { "Response too large" }
                            out.append(buf, 0, n)
                        }
                        out.toString()
                    }
                    val obj = JSONObject(raw)
                    val tag = obj.getString("tag_name")
                    if (obj.optBoolean("draft") || obj.optBoolean("prerelease")) null
                    else tag.takeIf { VersionPolicy.parse(it) != null } ?: error("Invalid release tag")
                }
                else -> error("HTTP ${conn.responseCode}")
            }
        } finally { conn.disconnect() }
    }
}
