package ir.aria.vpn.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val AriaColors = darkColorScheme(
    primary = Color(0xFF25D9E8),
    onPrimary = Color(0xFF061A2B),
    secondary = Color(0xFF8B7CFF),
    background = Color(0xFF081225),
    surface = Color(0xFF111F38),
    surfaceVariant = Color(0xFF1A2B49),
    onBackground = Color(0xFFF4F7FF),
    onSurface = Color(0xFFF4F7FF),
    onSurfaceVariant = Color(0xFFB5C2D8)
)

@Composable
fun AriaVpnTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = AriaColors, content = content)
}
