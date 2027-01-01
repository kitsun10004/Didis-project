package com.pooks.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import kotlin.math.max
import kotlin.math.min

// Light Palette
val MidnightBlue = Color(0xFF1C2B48)
val Platinum = Color(0xFFE8ECEF)
val LightBlueGrey = Color(0xFFC4D8E5)
val BabyBlueEyes = Color(0xFFA7C7E7)
val CoolCerulean = Color(0xFF8EB1D1)

// Soft tints for subtle layering
val SoftPlatinumSurface = Color(0xFFF2F5F7)
val ShelfShadow = Color(0xFF6A8CAB)
val ShelfHighlight = Color(0xFFA4C2DC)

// Night Palette
val NightBackground = Color(0xFF111A2C)
val NightCard = Color(0xFF1C2B48)
val NightText = Color(0xFFE8ECEF)
val NightAccent = Color(0xFF8EB1D1)
val NightElevated = Color(0xFF233557)
val NightShelf = Color(0xFF2B4366)

// Semantic muted red strictly for errors and destructive confirmations
val MutedRedLight = Color(0xFF9B3A3A)
val MutedRedNight = Color(0xFFD17A7A)
val MutedRedContainerLight = Color(0xFFF2DFDF)
val MutedRedContainerNight = Color(0xFF472527)

// Subtle WCAG-safe contrast helpers
fun contrastRatio(fg: Color, bg: Color): Float {
    val l1 = fg.luminance() + 0.05f
    val l2 = bg.luminance() + 0.05f
    return max(l1, l2) / min(l1, l2)
}

fun accessibleTextOn(background: Color): Color {
    val darkContrast = contrastRatio(MidnightBlue, background)
    val lightContrast = contrastRatio(Platinum, background)
    return if (darkContrast >= lightContrast) {
        if (darkContrast >= 4.5f) MidnightBlue else Color(0xFF0E1728)
    } else {
        if (lightContrast >= 4.5f) Platinum else Color.White
    }
}

/**
 * Blends a cover's dominant color toward the Pooks blue palette so every spine feels
 * harmonious on Cool Cerulean shelves while preserving distinctive book identity.
 */
fun blendSpineColor(dominantColorInt: Int?, isNight: Boolean): Color {
    val base = if (dominantColorInt != null) Color(dominantColorInt) else MidnightBlue
    val target = if (isNight) Color(0xFF233759) else Color(0xFF3E5E84)
    val blendFactor = 0.42f
    val r = base.red * (1f - blendFactor) + target.red * blendFactor
    val g = base.green * (1f - blendFactor) + target.green * blendFactor
    val b = base.blue * (1f - blendFactor) + target.blue * blendFactor
    val blended = Color(red = r, green = g, blue = b, alpha = 1f)
    // Gently darken if too bright so it never blends into Platinum background
    return if (!isNight && blended.luminance() > 0.72f) {
        Color(
            red = blended.red * 0.78f,
            green = blended.green * 0.80f,
            blue = blended.blue * 0.84f,
            alpha = 1f
        )
    } else {
        blended
    }
}

fun spineColorToArgb(dominantColorInt: Int?, isNight: Boolean): Int {
    return blendSpineColor(dominantColorInt, isNight).toArgb()
}

fun subtleTintFromCover(coverColorInt: Int?, fallback: Color): Color {
    if (coverColorInt == null) return fallback
    val c = Color(coverColorInt)
    val ratio = 0.14f
    return Color(
        red = fallback.red * (1f - ratio) + c.red * ratio,
        green = fallback.green * (1f - ratio) + c.green * ratio,
        blue = fallback.blue * (1f - ratio) + c.blue * ratio,
        alpha = 1f
    )
}
