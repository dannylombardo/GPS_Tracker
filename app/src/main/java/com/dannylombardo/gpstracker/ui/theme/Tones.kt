package com.dannylombardo.gpstracker.ui.theme

import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * A small tonal palette maker, so every colour theme gets a full Material 3 colour scheme
 * from one seed colour without a library. It works in CIE LCh (lightness, chroma, hue):
 * a palette keeps a hue and chroma, and "tone" is the lightness, 0 (black) to 100 (white),
 * the same scale Material's own tones use. When a colour of that hue and chroma can't be
 * shown on screen at a tone, chroma is lowered until it can.
 *
 * Pure Kotlin on ARGB ints, so it runs in plain unit tests.
 */
internal object Tones {
    /** A seed colour's lightness (tone), chroma and hue in degrees. */
    data class Lch(val l: Double, val c: Double, val h: Double)

    fun lch(argb: Int): Lch {
        val r = linear((argb shr 16) and 0xFF)
        val g = linear((argb shr 8) and 0xFF)
        val b = linear(argb and 0xFF)
        val x = 0.4124564 * r + 0.3575761 * g + 0.1804375 * b
        val y = 0.2126729 * r + 0.7151522 * g + 0.0721750 * b
        val z = 0.0193339 * r + 0.1191920 * g + 0.9503041 * b
        val fx = f(x / XN)
        val fy = f(y / YN)
        val fz = f(z / ZN)
        val l = 116 * fy - 16
        val a = 500 * (fx - fy)
        val bb = 200 * (fy - fz)
        var h = Math.toDegrees(atan2(bb, a))
        if (h < 0) h += 360
        return Lch(l, hypot(a, bb), h)
    }

    /**
     * The colour at [tone] with [hue] and as much of [chroma] as the screen can show.
     * Tone 0 is black and 100 is white whatever the hue.
     */
    fun argb(hue: Double, chroma: Double, tone: Double): Int {
        if (tone <= 0.0) return 0xFF000000.toInt()
        if (tone >= 100.0) return 0xFFFFFFFF.toInt()
        rgb(hue, chroma, tone)?.let { return it }
        var lo = 0.0
        var hi = chroma
        repeat(18) {
            val mid = (lo + hi) / 2
            if (rgb(hue, mid, tone) != null) lo = mid else hi = mid
        }
        return rgb(hue, lo, tone) ?: grey(tone)
    }

    private fun grey(tone: Double): Int = rgb(0.0, 0.0, tone) ?: 0xFF808080.toInt()

    /** The colour, or null when it falls outside what sRGB can show. */
    private fun rgb(hue: Double, chroma: Double, tone: Double): Int? {
        val rad = Math.toRadians(hue)
        val a = chroma * cos(rad)
        val b = chroma * sin(rad)
        val fy = (tone + 16) / 116
        val fx = fy + a / 500
        val fz = fy - b / 200
        val x = XN * finv(fx)
        val y = YN * finv(fy)
        val z = ZN * finv(fz)
        val r = 3.2404542 * x - 1.5371385 * y - 0.4985314 * z
        val g = -0.9692660 * x + 1.8760108 * y + 0.0415560 * z
        val bl = 0.0556434 * x - 0.2040259 * y + 1.0572252 * z
        val eps = 1e-4
        if (r < -eps || g < -eps || bl < -eps || r > 1 + eps || g > 1 + eps || bl > 1 + eps) return null
        return (0xFF shl 24) or (gamma(r) shl 16) or (gamma(g) shl 8) or gamma(bl)
    }

    private const val XN = 0.95047
    private const val YN = 1.0
    private const val ZN = 1.08883

    private fun f(t: Double) = if (t > 216.0 / 24389) cbrt(t) else (24389.0 / 27 * t + 16) / 116
    private fun finv(t: Double) = if (t * t * t > 216.0 / 24389) t * t * t else (116 * t - 16) / (24389.0 / 27)
    private fun linear(c: Int): Double {
        val v = c / 255.0
        return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }
    private fun gamma(v: Double): Int {
        val c = v.coerceIn(0.0, 1.0)
        val s = if (c <= 0.0031308) c * 12.92 else 1.055 * c.pow(1 / 2.4) - 0.055
        return (s * 255).roundToInt().coerceIn(0, 255)
    }
}

/** One hue and chroma at every tone. */
internal class TonalPalette(val hue: Double, val chroma: Double) {
    fun tone(t: Int): Int = Tones.argb(hue, chroma, t.toDouble())

    companion object {
        fun of(seed: Int, chroma: Double? = null): TonalPalette {
            val lch = Tones.lch(seed)
            return TonalPalette(lch.h, chroma ?: lch.c)
        }
    }
}

/**
 * The palettes a colour theme is built from: the Material roles primary, secondary,
 * tertiary, neutral and neutral variant, plus the seed's own vivid palette for the coloured
 * headline cards and route lines.
 */
internal class ThemePalettes(
    val primary: TonalPalette,
    val secondary: TonalPalette,
    val tertiary: TonalPalette,
    val neutral: TonalPalette,
    val neutralVariant: TonalPalette,
    val vivid: TonalPalette,
    /** How light the seed itself is, so a dark seed keeps its depth on the headline cards. */
    val seedTone: Double,
) {
    companion object {
        /**
         * Palettes from a seed, like Material's "vibrant" scheme style: a strong primary,
         * a quieter secondary, a tertiary 60° round the colour wheel (or from [tertiarySeed]),
         * and faintly tinted greys. [neutralChroma] 0 gives pure greys.
         */
        fun from(seed: Int, tertiarySeed: Int? = null, neutralChroma: Double = 4.0, mono: Boolean = false): ThemePalettes {
            val s = Tones.lch(seed)
            val chroma = if (mono) 0.0 else maxOf(s.c, 48.0)
            val tertiary = if (tertiarySeed != null) {
                val t = Tones.lch(tertiarySeed)
                TonalPalette(t.h, maxOf(t.c, 40.0))
            } else {
                TonalPalette((s.h + 60) % 360, if (mono) 0.0 else 32.0)
            }
            return ThemePalettes(
                primary = TonalPalette(s.h, chroma),
                secondary = TonalPalette(s.h, if (mono) 0.0 else (s.c / 3).coerceIn(12.0, 24.0)),
                tertiary = tertiary,
                neutral = TonalPalette(s.h, if (mono) 0.0 else neutralChroma),
                neutralVariant = TonalPalette(s.h, if (mono) 0.0 else neutralChroma * 2),
                vivid = TonalPalette(s.h, s.c),
                seedTone = s.l,
            )
        }
    }
}
