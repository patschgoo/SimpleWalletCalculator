package app.simplewallet.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

data class Accent(val id: String, val label: String, val light: Color, val dark: Color)

val ACCENTS = listOf(
    Accent("cobalt", "Cobalt", Color(0xFF3447D4), Color(0xFF9AA7FF)),
    Accent("teal", "Teal", Color(0xFF0F766E), Color(0xFF2DD4BF)),
    Accent("plum", "Plum", Color(0xFF9D174D), Color(0xFFF472B6)),
    Accent("amber", "Amber", Color(0xFFB45309), Color(0xFFFBBF24))
)

@Immutable
data class Palette(
    val dark: Boolean,
    val bg: Color, val surface: Color, val surface2: Color, val line: Color,
    val text: Color, val muted: Color, val pos: Color, val posSoft: Color, val warn: Color,
    val track: Color, val dash: Color, val acc: Color, val accInk: Color, val accSoft: Color,
    val hero: Color, val overBg: Color, val heroInk: Color, val heroFill: Color, val heroTrack: Color,
    val scrim: Color
) {
    /** Category colours get lighter in dark mode so they stay readable. */
    fun cat(c: Long): Color {
        val base = Color(c)
        if (!dark) return base
        return DARK_CAT[c and 0xFFFFFFFF]?.let { Color(it) } ?: lerp(base, Color.White, 0.25f)
    }
}

private val DARK_CAT = mapOf(
    0xFF16A34AL to 0xFF4ADE80L, 0xFFEA580CL to 0xFFFB923CL, 0xFF0284C7L to 0xFF38BDF8L, 0xFF7C3AEDL to 0xFFA78BFAL,
    0xFFDB2777L to 0xFFF472B6L, 0xFF4F46E5L to 0xFF818CF8L, 0xFF0D9488L to 0xFF2DD4BFL, 0xFFE11D48L to 0xFFFB7185L,
    0xFFA16207L to 0xFFFACC15L, 0xFF059669L to 0xFF34D399L, 0xFF64748BL to 0xFF94A3B8L, 0xFFDC2626L to 0xFFF87171L,
    0xFF2563EBL to 0xFF60A5FAL
)

fun palette(dark: Boolean, accentId: String): Palette {
    val a = ACCENTS.firstOrNull { it.id == accentId } ?: ACCENTS[0]
    return if (dark) {
        val acc = a.dark
        val surface = Color(0xFF181A1F)
        Palette(
            dark = true,
            bg = Color(0xFF0F1013), surface = surface, surface2 = Color(0xFF23262D), line = Color(0xFF2B2F37),
            text = Color(0xFFF2F3F5), muted = Color(0xFF9BA2AE), pos = Color(0xFF4ADE80), posSoft = Color(0xFF4ADE80).copy(alpha = 0.16f),
            warn = Color(0xFFFB923C), track = Color(0xFF3A3F49), dash = Color(0xFF3A3F49), acc = acc, accInk = Color(0xFF0F1013),
            accSoft = acc.copy(alpha = 0.16f), hero = lerp(surface, acc, 0.22f), overBg = lerp(surface, Color(0xFFFB923C), 0.26f),
            heroInk = Color(0xFFF2F3F5), heroFill = acc, heroTrack = Color.White.copy(alpha = 0.14f), scrim = Color.Black.copy(alpha = 0.6f)
        )
    } else {
        val acc = a.light
        Palette(
            dark = false,
            bg = Color(0xFFF4F3F0), surface = Color.White, surface2 = Color(0xFFEFEDE8), line = Color(0xFFE8E5DF),
            text = Color(0xFF16171A), muted = Color(0xFF62636B), pos = Color(0xFF15803D), posSoft = Color(0xFF15803D).copy(alpha = 0.12f),
            warn = Color(0xFFC2410C), track = Color(0xFFC4C8D0), dash = Color(0xFFC9C6BF), acc = acc, accInk = Color.White,
            accSoft = acc.copy(alpha = 0.12f), hero = acc, overBg = Color(0xFFB42318),
            heroInk = Color.White, heroFill = Color.White, heroTrack = Color.White.copy(alpha = 0.24f), scrim = Color.Black.copy(alpha = 0.45f)
        )
    }
}

/** Travel mode colour (warm amber), the same in light and dark. */
val TRAVEL = Color(0xFFD97706)

val LocalPalette = staticCompositionLocalOf { palette(false, "cobalt") }

val P: Palette
    @Composable get() = LocalPalette.current
