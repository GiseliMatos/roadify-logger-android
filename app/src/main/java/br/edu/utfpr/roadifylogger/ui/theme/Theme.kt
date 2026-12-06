package br.edu.utfpr.roadifylogger.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightColorScheme = lightColorScheme(
    primary = Purple40,
    onPrimary = Neutral99,
    primaryContainer = Purple90,
    onPrimaryContainer = Purple10,

    secondary = Grey40,
    onSecondary = Neutral99,
    secondaryContainer = Grey90,
    onSecondaryContainer = Grey10,

    tertiary = Rose40,
    onTertiary = Neutral99,
    tertiaryContainer = Rose90,
    onTertiaryContainer = Rose10,

    error = Red40,
    onError = Neutral99,
    errorContainer = Red90,
    onErrorContainer = Red10,

    background = Neutral99,
    onBackground = Neutral10,
    surface = Neutral99,
    onSurface = Neutral10,
    surfaceVariant = NeutralVariant90,
    onSurfaceVariant = NeutralVariant30,
    outline = NeutralVariant50,

    surfaceContainer = NeutralVariant90
)

private val DarkColorScheme = darkColorScheme(
    primary = Purple80,
    onPrimary = Purple30,
    primaryContainer = Purple30,
    onPrimaryContainer = Purple90,

    secondary = Grey80,
    onSecondary = Grey30,
    secondaryContainer = Grey30,
    onSecondaryContainer = Grey90,

    tertiary = Rose80,
    onTertiary = Rose30,
    tertiaryContainer = Rose30,
    onTertiaryContainer = Rose90,

    error = Red80,
    onError = Red10,
    errorContainer = Red40,
    onErrorContainer = Red90,

    background = Neutral10,
    onBackground = Neutral90,
    surface = Neutral10,
    onSurface = Neutral90,
    surfaceVariant = NeutralVariant30,
    onSurfaceVariant = NeutralVariant80,
    outline = NeutralVariant50,

    surfaceContainer = Color(0xFF232128)
)

private val OledColorScheme = darkColorScheme(
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF303030),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFFCCCCCC),
    onSecondary = Color(0xFF000000),
    secondaryContainer = Color(0xFF242424),
    onSecondaryContainer = Color(0xFFE6E6E6),
    tertiary = Color(0xFFBDBDBD),
    onTertiary = Color(0xFF000000),
    tertiaryContainer = Color(0xFF303030),
    onTertiaryContainer = Color(0xFFFFFFFF),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color.Black,
    onBackground = Color.White,
    surface = Color.Black,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF181818),
    onSurfaceVariant = Color(0xFFD0D0D0),
    outline = Color(0xFF777777),
    outlineVariant = Color(0xFF333333),
    surfaceContainer = Color(0xFF101010),
    surfaceContainerHigh = Color(0xFF1A1A1A),
)

private data class AccentPalette(
    val lightPrimary: Color,
    val lightOnPrimary: Color,
    val lightContainer: Color,
    val lightOnContainer: Color,
    val darkPrimary: Color,
    val darkOnPrimary: Color,
    val darkContainer: Color,
    val darkOnContainer: Color,
)

private val AccentPalettes = mapOf(
    "lilac" to AccentPalette(
        lightPrimary = Purple40,
        lightOnPrimary = Neutral99,
        lightContainer = Purple90,
        lightOnContainer = Purple10,
        darkPrimary = Purple80,
        darkOnPrimary = Purple30,
        darkContainer = Purple30,
        darkOnContainer = Purple90,
    ),
    "green" to AccentPalette(
        lightPrimary = Color(0xFF386A20),
        lightOnPrimary = Color.White,
        lightContainer = Color(0xFFB7F397),
        lightOnContainer = Color(0xFF0C2000),
        darkPrimary = Color(0xFF9CD67A),
        darkOnPrimary = Color(0xFF183800),
        darkContainer = Color(0xFF254F0F),
        darkOnContainer = Color(0xFFD8FFC1),
    ),
    "blue" to AccentPalette(
        lightPrimary = Color(0xFF315DA8),
        lightOnPrimary = Color.White,
        lightContainer = Color(0xFFD9E2FF),
        lightOnContainer = Color(0xFF001A41),
        darkPrimary = Color(0xFFB0C6FF),
        darkOnPrimary = Color(0xFF062F70),
        darkContainer = Color(0xFF234578),
        darkOnContainer = Color(0xFFD9E2FF),
    ),
)

@Composable
fun RoadifyLoggerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    oledTheme: Boolean = false,
    accentColor: String = "lilac",
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val baseColorScheme = when {
        oledTheme -> OledColorScheme
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    val colorScheme: ColorScheme = if (oledTheme) {
        OledColorScheme
    } else {
        val accent = AccentPalettes[accentColor] ?: AccentPalettes.getValue("lilac")
        baseColorScheme.copy(
            primary = if (darkTheme) accent.darkPrimary else accent.lightPrimary,
            onPrimary = if (darkTheme) accent.darkOnPrimary else accent.lightOnPrimary,
            primaryContainer = if (darkTheme) accent.darkContainer else accent.lightContainer,
            onPrimaryContainer = if (darkTheme) accent.darkOnContainer else accent.lightOnContainer,
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.primary.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
