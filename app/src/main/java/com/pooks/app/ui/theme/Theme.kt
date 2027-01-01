package com.pooks.app.ui.theme

import android.app.Activity
import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.pooks.app.data.model.ThemeMode

private val LightColors = lightColorScheme(
    primary = MidnightBlue,
    onPrimary = Platinum,
    primaryContainer = BabyBlueEyes,
    onPrimaryContainer = MidnightBlue,
    secondary = CoolCerulean,
    onSecondary = MidnightBlue,
    secondaryContainer = LightBlueGrey,
    onSecondaryContainer = MidnightBlue,
    tertiary = MidnightBlue,
    onTertiary = Platinum,
    background = Platinum,
    onBackground = MidnightBlue,
    surface = Platinum,
    onSurface = MidnightBlue,
    surfaceVariant = LightBlueGrey,
    onSurfaceVariant = MidnightBlue,
    surfaceContainerLowest = SoftPlatinumSurface,
    surfaceContainerLow = Color(0xFFE1E8EE),
    surfaceContainer = LightBlueGrey,
    surfaceContainerHigh = Color(0xFFB7CFE0),
    surfaceContainerHighest = BabyBlueEyes,
    outline = Color(0xFF7B93AC),
    outlineVariant = Color(0xFFB5C7D6),
    error = MutedRedLight,
    onError = Color.White,
    errorContainer = MutedRedContainerLight,
    onErrorContainer = MutedRedLight
)

private val NightColors = darkColorScheme(
    primary = NightAccent,
    onPrimary = NightBackground,
    primaryContainer = NightElevated,
    onPrimaryContainer = NightText,
    secondary = CoolCerulean,
    onSecondary = NightBackground,
    secondaryContainer = NightCard,
    onSecondaryContainer = NightText,
    tertiary = BabyBlueEyes,
    onTertiary = NightBackground,
    background = NightBackground,
    onBackground = NightText,
    surface = NightBackground,
    onSurface = NightText,
    surfaceVariant = NightCard,
    onSurfaceVariant = NightText,
    surfaceContainerLowest = NightBackground,
    surfaceContainerLow = Color(0xFF162238),
    surfaceContainer = NightCard,
    surfaceContainerHigh = NightElevated,
    surfaceContainerHighest = NightShelf,
    outline = Color(0xFF536C8C),
    outlineVariant = Color(0xFF2E4362),
    error = MutedRedNight,
    onError = NightBackground,
    errorContainer = MutedRedContainerNight,
    onErrorContainer = MutedRedNight
)

data class PooksExtendedColors(
    val shelfColor: Color,
    val shelfHighlight: Color,
    val shelfShadow: Color,
    val isNight: Boolean,
    val reduceMotion: Boolean
)

val LocalPooksExtended = staticCompositionLocalOf {
    PooksExtendedColors(
        shelfColor = CoolCerulean,
        shelfHighlight = ShelfHighlight,
        shelfShadow = ShelfShadow,
        isNight = false,
        reduceMotion = false
    )
}

fun isSystemReduceMotionEnabled(context: Context): Boolean {
    return try {
        val scale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
        scale == 0f
    } catch (_: Exception) {
        false
    }
}

@Composable
fun PooksTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    reduceAnimationsPref: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.NIGHT -> true
        ThemeMode.SYSTEM -> systemDark
    }
    val reduceMotion = reduceAnimationsPref || isSystemReduceMotionEnabled(context)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !useDark
                controller.isAppearanceLightNavigationBars = !useDark
            }
        }
    }

    val extended = if (useDark) {
        PooksExtendedColors(
            shelfColor = NightShelf,
            shelfHighlight = Color(0xFF3A5780),
            shelfShadow = Color(0xFF0A111E),
            isNight = true,
            reduceMotion = reduceMotion
        )
    } else {
        PooksExtendedColors(
            shelfColor = CoolCerulean,
            shelfHighlight = ShelfHighlight,
            shelfShadow = ShelfShadow,
            isNight = false,
            reduceMotion = reduceMotion
        )
    }

    CompositionLocalProvider(LocalPooksExtended provides extended) {
        MaterialTheme(
            colorScheme = if (useDark) NightColors else LightColors,
            typography = PooksTypography,
            shapes = PooksShapes,
            content = content
        )
    }
}

object PooksThemeTokens {
    val extended: PooksExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalPooksExtended.current
}
