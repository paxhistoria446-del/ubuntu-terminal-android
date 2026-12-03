package az.orimind.ubuntuterminal

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val TerminalColors = darkColorScheme(
    primary = Color(0xFFFF6B35),
    onPrimary = Color(0xFF1A0A04),
    primaryContainer = Color(0xFF442015),
    secondary = Color(0xFF7EE787),
    background = Color(0xFF090B0F),
    surface = Color(0xFF11151B),
    surfaceVariant = Color(0xFF1A2029),
    onBackground = Color(0xFFF0F3F6),
    onSurface = Color(0xFFF0F3F6),
    onSurfaceVariant = Color(0xFF9DA7B3),
    error = Color(0xFFFF7B72),
    outline = Color(0xFF2B3440)
)

@Composable
fun UbuntuTerminalTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TerminalColors,
        typography = Typography(),
        content = content
    )
}
