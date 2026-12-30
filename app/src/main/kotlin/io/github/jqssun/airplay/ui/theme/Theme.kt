package io.github.jqssun.airplay.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable
fun AirPlayTheme(theme: String = "studio", content: @Composable () -> Unit) {
    val scheme = when (theme) {
        "light" -> lightColorScheme(primary = Color(0xFF145BA5), background = Color(0xFFF2F5FA), surface = Color(0xFFFFFFFF), surfaceVariant = Color(0xFFE4EBF5))
        "oled" -> darkColorScheme(primary = Color(0xFF8CD1FF), background = Color.Black, surface = Color.Black, surfaceVariant = Color(0xFF151515), surfaceContainer = Color(0xFF101010))
        "apple" -> darkColorScheme(primary = Color(0xFFB7C6FF), background = Color(0xFF15151B), surface = Color(0xFF1F1F27), surfaceVariant = Color(0xFF292A36), surfaceContainer = Color(0xFF24252F))
        else -> darkColorScheme(primary = Color(0xFF83C9FF), onPrimary = Color(0xFF09263C), background = Color(0xFF0C1017), surface = Color(0xFF101722), surfaceVariant = Color(0xFF1B293B), surfaceContainer = Color(0xFF172231), onSurface = Color(0xFFEAF1FC), onSurfaceVariant = Color(0xFFA6B7CC))
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
