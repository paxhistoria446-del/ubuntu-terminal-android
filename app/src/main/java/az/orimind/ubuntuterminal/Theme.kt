package az.orimind.ubuntuterminal

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Colors = darkColorScheme(
    primary = Color(0xFFE95420),
    secondary = Color(0xFF8AE234),
    background = Color(0xFF111318),
    surface = Color(0xFF191C22),
    onBackground = Color(0xFFE7EAF0),
    onSurface = Color(0xFFE7EAF0)
)

@Composable
fun UbuntuTerminalTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, content = content)
}
