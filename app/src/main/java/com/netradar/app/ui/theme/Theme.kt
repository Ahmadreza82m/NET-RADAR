package com.netradar.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.graphics.Color

val Ink = Color(0xFF080F1D)
val Panel = Color(0xFF111D30)
val PanelRaised = Color(0xFF17263B)
val Cyan = Color(0xFF54D9E8)
val Blue = Color(0xFF5C8DFF)
val Muted = Color(0xFF8C9BB0)
val TextPrimary = Color(0xFFEAF3FF)
val Good = Color(0xFF58D6B0)
val Warning = Color(0xFFFFB86B)
val Danger = Color(0xFFFF6D7A)

private val DarkColors = darkColorScheme(
    primary = Cyan, secondary = Blue, background = Ink, surface = Panel,
    onPrimary = Ink, onBackground = TextPrimary, onSurface = TextPrimary
)

@Composable
fun NetradarTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(colorScheme = DarkColors, content = content)
    }
}
