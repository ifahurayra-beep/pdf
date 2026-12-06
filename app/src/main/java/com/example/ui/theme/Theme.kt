package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = CoralVermilion,
    onPrimary = Color(0xFF280400),
    primaryContainer = CoralDarkContainer,
    onPrimaryContainer = OnCoralDarkContainer,
    secondary = SkyCobalt,
    onSecondary = Color(0xFF041C33),
    secondaryContainer = SkyDarkContainer,
    onSecondaryContainer = OnSkyDarkContainer,
    tertiary = MintSage,
    onTertiary = Color(0xFF022114),
    tertiaryContainer = MintDarkContainer,
    onTertiaryContainer = OnMintDarkContainer,
    background = DeskSlateDark,
    onBackground = WarmIvory,
    surface = CharcoalSurface,
    onSurface = WarmIvory,
    surfaceVariant = ElevatedCharcoal,
    onSurfaceVariant = PewterMuted,
    outline = DarkHairline,
    outlineVariant = Color(0xFF282B33),
)

private val LightColorScheme = lightColorScheme(
    primary = VermilionRed,
    onPrimary = Color.White,
    primaryContainer = VermilionContainer,
    onPrimaryContainer = OnVermilionContainer,
    secondary = CobaltInk,
    onSecondary = Color.White,
    secondaryContainer = CobaltContainer,
    onSecondaryContainer = OnCobaltContainer,
    tertiary = SageStamp,
    onTertiary = Color.White,
    tertiaryContainer = SageContainer,
    onTertiaryContainer = OnSageContainer,
    background = AlabasterCanvas,
    onBackground = CharcoalInk,
    surface = PaperWhite,
    onSurface = CharcoalInk,
    surfaceVariant = WarmParchment,
    onSurfaceVariant = SlateMutedInk,
    outline = HairlineBorder,
    outlineVariant = StoneSurfaceVariant,
)

val FolioShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun FolioPdfTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = FolioShapes,
        content = content,
    )
}
