package com.voipdfk.phone.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

// Identité VOIPDFK : thème sombre unique, pas de couleurs dynamiques Android.
private val VoipDfkColors = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = NightBlue,
    secondary = Turquoise,
    onSecondary = NightBlue,
    background = NightBlue,
    onBackground = White,
    surface = DeepBlue,
    onSurface = White,
    surfaceVariant = SurfaceBlue,
    onSurfaceVariant = MutedText,
    surfaceContainer = DeepBlue,
    error = StatusBusy,
    outline = SurfaceBlue,
)

private val VoipDfkShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun VoipDFKPhoneTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VoipDfkColors,
        typography = Typography,
        shapes = VoipDfkShapes,
        content = content,
    )
}
