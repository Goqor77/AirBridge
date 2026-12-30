package io.github.jqssun.airplay.ui

import android.app.Activity
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay

@Composable
internal fun IdleDim(minutes: Int, eligible: Boolean) {
    val window = (LocalContext.current as? Activity)?.window ?: return
    // The setting only applies while the idle receiver screen is visible.
    // Window brightness is best effort (many TVs manage panel brightness separately).
    LaunchedEffect(window, minutes, eligible) {
        if (!eligible || minutes <= 0) return@LaunchedEffect
        val old = window.attributes.screenBrightness
        try {
            delay(minutes * 60_000L)
            window.attributes = window.attributes.apply { screenBrightness = 0.10f }
            kotlinx.coroutines.awaitCancellation()
        } finally {
            window.attributes = window.attributes.apply { screenBrightness = old }
        }
    }
}
