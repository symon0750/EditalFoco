package com.example.domain

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure-Kotlin color palette, #RRGGBB codec, HSV conversion, and WCAG contrast helpers
 * for subject colors. Keeps Room v5 schema untouched by reusing subjects.color_token.
 */
object SubjectColorPalette {

    val legacyTokens: Set<String> = setOf("primary", "tertiary", "secondary", "warning", "error")

    /** 24 visually distinct, balanced preset colors stored verbatim as uppercase #RRGGBB. */
    val presetHexColors: List<String> = listOf(
        "#EF5350", "#EC407A", "#AB47BC", "#7E57C2", "#5C6BC0", "#42A5F5",
        "#29B6F6", "#26C6DA", "#26A69A", "#66BB6A", "#9CCC65", "#D4E157",
        "#FFEE58", "#FFCA28", "#FFA726", "#FF7043", "#8D6E63", "#78909C",
        "#C62828", "#6A1B9A", "#1565C0", "#00695C", "#2E7D32", "#4E342E",
    )

    private val hexRegex = Regex("^#[0-9A-Fa-f]{6}$")

    fun parseHexRgb(token: String): Int? {
        val trimmed = token.trim()
        if (!hexRegex.matches(trimmed)) return null
        return trimmed.substring(1).toIntOrNull(16)
    }

    fun isLegacyToken(token: String): Boolean = token in legacyTokens

    fun isPresetHex(token: String): Boolean {
        val normalized = normalizeColorToken(token)
        return presetHexColors.contains(normalized)
    }

    fun normalizeColorToken(token: String): String {
        if (token in legacyTokens) return token
        val rgb = parseHexRgb(token) ?: return "primary"
        return rgbToHex(rgb)
    }

    fun rgbToHex(rgb: Int): String {
        val masked = rgb and 0xFFFFFF
        return "#%06X".format(masked)
    }

    fun hsvToRgb(hue: Float, saturation: Float, value: Float): Int {
        val h = ((hue % 360f) + 360f) % 360f
        val s = saturation.coerceIn(0f, 1f)
        val v = value.coerceIn(0f, 1f)

        val c = v * s
        val x = c * (1f - abs(((h / 60f) % 2f) - 1f))
        val m = v - c

        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }

        val r = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
        return (r shl 16) or (g shl 8) or b
    }

    fun rgbToHsv(rgb: Int): FloatArray {
        val r = ((rgb shr 16) and 0xFF) / 255f
        val g = ((rgb shr 8) and 0xFF) / 255f
        val b = (rgb and 0xFF) / 255f

        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC

        val hue = when {
            delta == 0f -> 0f
            maxC == r -> 60f * (((g - b) / delta) % 6f)
            maxC == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }

        val sat = if (maxC == 0f) 0f else delta / maxC
        return floatArrayOf(hue, sat, maxC)
    }

    private fun linearizeChannel(channel255: Int): Double {
        val c = channel255 / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    fun relativeLuminance(rgb: Int): Double {
        val r = linearizeChannel((rgb shr 16) and 0xFF)
        val g = linearizeChannel((rgb shr 8) and 0xFF)
        val b = linearizeChannel(rgb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    fun contrastRatio(rgbA: Int, rgbB: Int): Double {
        val l1 = relativeLuminance(rgbA)
        val l2 = relativeLuminance(rgbB)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    /** Returns pure black or white, whichever yields higher WCAG contrast against [bgRgb]. */
    fun bestForegroundRgb(bgRgb: Int): Int {
        val blackContrast = contrastRatio(bgRgb, 0x000000)
        val whiteContrast = contrastRatio(bgRgb, 0xFFFFFF)
        return if (blackContrast >= whiteContrast) 0x000000 else 0xFFFFFF
    }

    /** WCAG 1.4.11 non-text component threshold (3:1) to add an adaptive outline without altering the color. */
    fun needsBoundaryOutline(fgRgb: Int, surfaceRgb: Int): Boolean =
        contrastRatio(fgRgb, surfaceRgb) < 3.0

    /** Returns an auxiliary neutral outline color with strong contrast against [surfaceRgb]. */
    fun boundaryOutlineRgb(surfaceRgb: Int): Int =
        if (relativeLuminance(surfaceRgb) >= 0.5) 0x595D66 else 0xB8BCC4
}
