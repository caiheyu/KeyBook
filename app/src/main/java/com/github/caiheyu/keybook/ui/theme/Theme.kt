package com.github.caiheyu.keybook.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class KeyBookExtraColors(
    val cardContainer: Color,
    val quaternaryContainer: Color,
    val onQuaternaryContainer: Color,
)

private val LightExtraColors = KeyBookExtraColors(
    cardContainer = LightSurfaceContainerLowest,
    quaternaryContainer = AvatarSageContainerLight,
    onQuaternaryContainer = AvatarOnSageContainerLight,
)

private val DarkExtraColors = KeyBookExtraColors(
    cardContainer = DarkSurfaceContainerLow,
    quaternaryContainer = AvatarSageContainerDark,
    onQuaternaryContainer = AvatarOnSageContainerDark,
)

val LocalKeyBookExtraColors = staticCompositionLocalOf { LightExtraColors }

private val DarkColorScheme = darkColorScheme(
    primary = KeyBookGreenDark,
    onPrimary = KeyBookOnPrimaryDark,
    primaryContainer = KeyBookPrimaryContainerDark,
    onPrimaryContainer = KeyBookOnPrimaryContainerDark,
    secondary = KeyBookSecondaryDark,
    onSecondary = KeyBookOnSecondaryDark,
    secondaryContainer = KeyBookSecondaryContainerDark,
    onSecondaryContainer = KeyBookOnSecondaryContainerDark,
    tertiary = KeyBookTertiaryDark,
    onTertiary = KeyBookOnTertiaryDark,
    tertiaryContainer = KeyBookTertiaryContainerDark,
    onTertiaryContainer = KeyBookOnTertiaryContainerDark,
    background = DarkBackground,
    onBackground = DarkInk,
    surface = DarkSurface,
    onSurface = DarkInk,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkMuted,
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = DarkSurfaceContainerHighest,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
)

private val LightColorScheme = lightColorScheme(
    primary = KeyBookGreen,
    onPrimary = KeyBookOnPrimaryLight,
    primaryContainer = KeyBookPrimaryContainerLight,
    onPrimaryContainer = KeyBookOnPrimaryContainerLight,
    secondary = KeyBookSecondaryLight,
    onSecondary = KeyBookOnSecondaryLight,
    secondaryContainer = KeyBookSecondaryContainerLight,
    onSecondaryContainer = KeyBookOnSecondaryContainerLight,
    tertiary = KeyBookTertiaryLight,
    onTertiary = KeyBookOnTertiaryLight,
    tertiaryContainer = KeyBookTertiaryContainerLight,
    onTertiaryContainer = KeyBookOnTertiaryContainerLight,
    background = LightBackground,
    onBackground = LightInk,
    surface = LightSurface,
    onSurface = LightInk,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightMuted,
    surfaceContainerLowest = LightSurfaceContainerLowest,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
)

val KeyBookShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun KeyBookTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val extraColors = if (darkTheme) DarkExtraColors else LightExtraColors
    CompositionLocalProvider(LocalKeyBookExtraColors provides extraColors) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
            typography = Typography,
            shapes = KeyBookShapes,
            content = content,
        )
    }
}
