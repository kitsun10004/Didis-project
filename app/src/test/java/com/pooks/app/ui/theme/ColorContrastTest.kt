package com.pooks.app.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorContrastTest {

    @Test
    fun `contrastRatio is symmetric and maximal for black on white`() {
        val ratio = contrastRatio(Color.Black, Color.White)
        assertTrue(ratio >= 20.9f)
        assertEquals(ratio, contrastRatio(Color.White, Color.Black), 0.001f)
    }

    @Test
    fun `accessibleTextOn picks legible foreground for dark and light spines`() {
        val onDark = accessibleTextOn(MidnightBlue)
        val onLight = accessibleTextOn(Platinum)
        assertTrue(contrastRatio(onDark, MidnightBlue) >= 4.5f)
        assertTrue(contrastRatio(onLight, Platinum) >= 4.5f)
    }

    @Test
    fun `blendSpineColor keeps very bright colors readable on light theme`() {
        val blended = blendSpineColor(0xFFFFFFFF.toInt(), isNight = false)
        assertTrue(contrastRatio(accessibleTextOn(blended), blended) >= 4.5f)
    }
}
