package ua.buildradar

import android.graphics.Color

/**
 * Theme colors, all derived from four base colors:
 * background, text, accent (buttons, numbers band) and panel (the deep band behind the featured event).
 */
class Pal(val bg: Int, val fg: Int, val accent: Int, val panel: Int) {
    val dark: Boolean = luminance(bg) < 0.5
    val fg2: Int = mix(fg, bg, 0.30f)
    val fg3: Int = mix(fg, bg, 0.52f)
    val line: Int = mix(fg, bg, 0.80f)
    val card: Int = mix(bg, fg, 0.04f)
    val ripple: Int = (fg and 0x00FFFFFF) or (if (dark) 0x22000000 else 0x16000000)
    val onAccent: Int = best(accent)
    val onPanel: Int = best(panel)
    val onPanel2: Int = mix(onPanel, panel, 0.35f)
    val panelLine: Int = mix(onPanel, panel, 0.75f)
    val accentOnPanel: Int = if (contrast(accent, panel) >= 2.2) accent else onPanel

    private fun best(c: Int): Int =
        listOf(bg, fg, 0xFF0B0B0B.toInt(), 0xFFF4EFE6.toInt()).maxByOrNull { contrast(it, c) } ?: fg

    companion object {
        fun mix(a: Int, b: Int, t: Float): Int {
            fun ch(x: Int, y: Int) = (x + (y - x) * t).toInt().coerceIn(0, 255)
            return Color.rgb(
                ch(Color.red(a), Color.red(b)),
                ch(Color.green(a), Color.green(b)),
                ch(Color.blue(a), Color.blue(b))
            )
        }

        fun luminance(c: Int): Double {
            fun lin(v: Int): Double {
                val s = v / 255.0
                return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4)
            }
            return 0.2126 * lin(Color.red(c)) + 0.7152 * lin(Color.green(c)) + 0.0722 * lin(Color.blue(c))
        }

        fun contrast(a: Int, b: Int): Double {
            val la = luminance(a) + 0.05
            val lb = luminance(b) + 0.05
            return if (la > lb) la / lb else lb / la
        }

        fun autoText(bg: Int): Int = if (luminance(bg) < 0.4) 0xFFF1ECE3.toInt() else 0xFF121212.toInt()
    }
}

data class ThemePreset(val key: String, val bg: Int, val fg: Int, val accent: Int, val panel: Int) {
    fun pal() = Pal(bg, fg, accent, panel)
}

object Themes {
    const val SYSTEM = 0
    const val LIGHT = 1
    const val DARK = 2
    const val PRESET_BASE = 10
    const val CUSTOM = 99

    private fun c(hex: Long) = hex.toInt()

    /** Default light: warm paper, ink, burgundy, deep teal. */
    val light = ThemePreset("theme_light", c(0xFFECE6DC), c(0xFF141414), c(0xFF7D1116), c(0xFF0F3B3D))

    /** Default dark: the same idea at night. */
    val dark = ThemePreset("theme_dark", c(0xFF0D1314), c(0xFFECE6DC), c(0xFFC8262E), c(0xFF123F41))

    val presets = listOf(
        ThemePreset("th_noir", c(0xFF0B0B0B), c(0xFFF2F2F2), c(0xFFF2F2F2), c(0xFF1C1C1C)),
        ThemePreset("th_ivory", c(0xFFF4F1EA), c(0xFF111827), c(0xFF1D4ED8), c(0xFF0B1F3A)),
        ThemePreset("th_forest", c(0xFFE9E5DA), c(0xFF15201A), c(0xFFB45309), c(0xFF1F3A2E)),
        ThemePreset("th_sand", c(0xFFF3EADB), c(0xFF2A1F14), c(0xFFC2410C), c(0xFF3B2A1E)),
        ThemePreset("th_plum", c(0xFF12090F), c(0xFFF3E8EE), c(0xFFE11D74), c(0xFF2A1022)),
        ThemePreset("th_signal", c(0xFF0A0F0A), c(0xFFE4F2E6), c(0xFF39FF6A), c(0xFF14301C)),
    )

    val bgSwatches = listOf(
        0xFFECE6DC, 0xFFF4F1EA, 0xFFF3EADB, 0xFFFFFFFF, 0xFFE9E5DA, 0xFFE6ECEF,
        0xFF0D1314, 0xFF0B0B0B, 0xFF12090F, 0xFF0A0F0A, 0xFF101826, 0xFF1A1512,
    ).map { it.toInt() }

    val fgSwatches = listOf(
        0xFF141414, 0xFF111827, 0xFF2A1F14, 0xFFECE6DC, 0xFFF2F2F2, 0xFFE4F2E6,
    ).map { it.toInt() }

    val accentSwatches = listOf(
        0xFF7D1116, 0xFFC8262E, 0xFFE11D74, 0xFFC2410C, 0xFFB45309, 0xFFFFB000,
        0xFF39FF6A, 0xFF0F766E, 0xFF1D4ED8, 0xFF4FC3F7, 0xFF7C3AED, 0xFF141414,
    ).map { it.toInt() }

    val panelSwatches = listOf(
        0xFF0F3B3D, 0xFF123F41, 0xFF0B1F3A, 0xFF1F3A2E, 0xFF3B2A1E, 0xFF2A1022,
        0xFF14301C, 0xFF1C1C1C, 0xFF7D1116, 0xFF141414, 0xFFD9D2C5, 0xFFF4EFE6,
    ).map { it.toInt() }

    fun hex(c: Int): String = String.format("#%06X", c and 0xFFFFFF)

    fun parseHex(s: String): Int? {
        val t = s.trim().removePrefix("#")
        if (t.length != 6 || !t.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
        return (0xFF000000.toInt()) or t.toInt(16)
    }
}
