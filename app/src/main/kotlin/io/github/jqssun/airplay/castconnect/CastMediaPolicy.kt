package io.github.jqssun.airplay.castconnect

import java.net.URI

/** Preview accepts direct HTTPS audio/video only, not application-specific IDs or DRM credentials. */
object CastMediaPolicy {
    fun url(contentUrl: String?, contentId: String?): String? {
        val raw = contentUrl?.takeIf { it.isNotBlank() } ?: contentId ?: return null
        if (raw.length > 8192 || raw.any { it.isWhitespace() || it.isISOControl() }) return null
        val uri = runCatching { URI(raw) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", true) || uri.host.isNullOrBlank() || uri.rawUserInfo != null || uri.rawFragment != null || uri.port !in listOf(-1, 443)) return null
        return raw
    }
    fun supportedMime(type: String?): Boolean = type.isNullOrBlank() || type.lowercase().substringBefore(';').trim().let {
        it.startsWith("video/") || it.startsWith("audio/") || it in setOf("application/x-mpegurl", "application/vnd.apple.mpegurl", "application/octet-stream")
    }
}
