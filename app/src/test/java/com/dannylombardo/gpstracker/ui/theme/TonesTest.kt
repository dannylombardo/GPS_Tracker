package com.dannylombardo.gpstracker.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class TonesTest {
    private fun luminance(argb: Int): Double {
        fun ch(v: Int): Double {
            val c = v / 255.0
            return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * ch((argb shr 16) and 0xFF) + 0.7152 * ch((argb shr 8) and 0xFF) + 0.0722 * ch(argb and 0xFF)
    }

    private fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    @Test
    fun seedComesBackAtItsOwnTone() {
        for (seed in listOf(0xFFE10600, 0xFF0077B6, 0xFF6BBE1E, 0xFF7B3FE4, 0xFFF6C700)) {
            val lch = Tones.lch(seed.toInt())
            val back = Tones.argb(lch.h, lch.c, lch.l)
            for (shift in listOf(0, 8, 16)) {
                val a = (seed.toInt() shr shift) and 0xFF
                val b = (back shr shift) and 0xFF
                assertTrue("seed ${seed.toString(16)} channel $shift: $a vs $b", kotlin.math.abs(a - b) <= 2)
            }
        }
    }

    @Test
    fun endsAreBlackAndWhite() {
        assertEquals(0xFF000000.toInt(), Tones.argb(120.0, 50.0, 0.0))
        assertEquals(0xFFFFFFFF.toInt(), Tones.argb(120.0, 50.0, 100.0))
    }

    @Test
    fun tonesGetLighter() {
        val p = TonalPalette(250.0, 60.0)
        var last = -1.0
        for (t in 0..100 step 5) {
            val l = luminance(p.tone(t))
            assertTrue("tone $t", l >= last)
            last = l
        }
    }

    @Test
    fun textOnPrimaryIsReadableForEverySeedHue() {
        for (hue in 0 until 360 step 15) {
            val seed = Tones.argb(hue.toDouble(), 70.0, 50.0)
            val p = ThemePalettes.from(seed)
            // Material's pairings: primary 40 / on 100 in light, 80 / 20 in dark, surfaces 98 / 10 and 6 / 90.
            assertTrue("light primary hue $hue", contrast(p.primary.tone(40), p.primary.tone(100)) >= 4.5)
            assertTrue("dark primary hue $hue", contrast(p.primary.tone(80), p.primary.tone(20)) >= 4.5)
            assertTrue("light surface hue $hue", contrast(p.neutral.tone(98), p.neutral.tone(10)) >= 7.0)
            assertTrue("dark surface hue $hue", contrast(p.neutral.tone(6), p.neutral.tone(90)) >= 7.0)
        }
    }
}
