package io.freeflix.tv.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object FreeFlixColors {
    val Background = Color(0xFF0D090C)
    val Surface = Color(0xFF171115)
    val CardSurface = Color(0xFF21181E)
    val SurfaceHighlight = Color(0xFF2E222A)
    val NetflixRed = Color(0xFFC81D3A)
    val NetflixRedBright = Color(0xFFE32848)
    val VelvetGold = Color(0xFFE5B95C)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFBEB5BC)
    val TextMuted = Color(0xFF887C85)
    val SuccessGreen = Color(0xFF46D369)
}

private val DarkColorScheme = darkColorScheme(
    primary = FreeFlixColors.NetflixRed,
    onPrimary = FreeFlixColors.TextPrimary,
    primaryContainer = FreeFlixColors.NetflixRedBright,
    onPrimaryContainer = FreeFlixColors.TextPrimary,
    secondary = FreeFlixColors.VelvetGold,
    onSecondary = Color(0xFF0D090C),
    background = FreeFlixColors.Background,
    onBackground = FreeFlixColors.TextPrimary,
    surface = FreeFlixColors.Surface,
    onSurface = FreeFlixColors.TextPrimary,
    surfaceVariant = FreeFlixColors.CardSurface,
    onSurfaceVariant = FreeFlixColors.TextSecondary,
    error = Color(0xFFFF5252),
    onError = FreeFlixColors.TextPrimary
)

@Composable
fun FreeFlixTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        content = content
    )
}
