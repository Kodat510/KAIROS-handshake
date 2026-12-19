package com.kairos.handshake.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

// Dark UI only. No dynamic colour: the saffron identity stays fixed.
private val HandshakeColors = darkColorScheme(
    primary = Saffron,
    onPrimary = Ink,
    primaryContainer = Saffron,
    onPrimaryContainer = Ink,
    secondary = DeepSaffron,
    onSecondary = Paper,
    secondaryContainer = DeepSaffron,
    onSecondaryContainer = Paper,
    background = Ink,
    onBackground = Paper,
    surface = Ink,
    onSurface = Paper,
    surfaceVariant = InkRaised,
    onSurfaceVariant = PaperMuted,
    surfaceContainer = InkRaised,
    outline = InkOutline,
)

@Composable
fun HandshakeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = HandshakeColors,
        typography = HandshakeTypography,
        content = content,
    )
}
