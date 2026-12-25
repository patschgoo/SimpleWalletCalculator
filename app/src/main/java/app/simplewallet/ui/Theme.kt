package app.simplewallet.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import app.simplewallet.R
import app.simplewallet.core.InColor
import app.simplewallet.core.OutColor

/** Inter, bundled, for every text in the app. */
val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold)
)

data class Accent(val id: String, val label: String, val light: Color, val dark: Color)

val ACCENTS = listOf(
    Accent("cobalt", "Cobalt", Color(0xFF3447D4), Color(0xFF9AA7FF)),
    Accent("teal", "Teal", Color(0xFF0D6B63), Color(0xFF2DD4BF)),
    Accent("plum", "Plum", Color(0xFF9D174D), Color(0xFFF472B6)),
    Accent("amber", "Amber", Color(0xFF9A4A06), Color(0xFFFBBF24))
)

@Immutable
data class Palette(
    val dark: Boolean,
    val bg: Color, val surface: Color, val surface2: Color, val line: Color,
    val text: Color, val muted: Color, val pos: Color, val posSoft: Color, val warn: Color,
    val track: Color, val dash: Color, val acc: Color, val accInk: Color, val accSoft: Color,
    val hero: Color, val overBg: Color, val heroInk: Color, val heroFill: Color, val heroTrack: Color,
    val scrim: Color,
    /** Soft background for the over-budget card. */
    val warnSoft: Color = Color.Transparent,
    /** Card edge in dark mode (light cards have none). */
    val edge: Color = Color.Transparent,
    /** Colours of money coming in and going out, chosen in Settings. */
    val moneyIn: Color = pos,
    val moneyOut: Color = text,
    /** Over budget, and balances below 0 / card debt, chosen in Settings. */
    val over: Color = warn,
    val overSoft: Color = warnSoft,
    val minus: Color = warn
) {
    /** Category colours get lighter in dark mode so they stay readable. */
    fun cat(c: Long): Color {
        val base = Color(c)
        if (!dark) return base
        return DARK_CAT[c and 0xFFFFFFFF]?.let { Color(it) } ?: lerp(base, Color.White, 0.25f)
    }
}

/** A category or goal colour as the widgets draw it: the same lighter shade in dark mode as in the app. */
fun catArgb(c: Long, dark: Boolean): Int {
    if (!dark) return c.toInt()
    DARK_CAT[c and 0xFFFFFFFF]?.let { return it.toInt() }
    return lerp(Color(c), Color.White, 0.25f).toArgb()
}

private val DARK_CAT = mapOf(
    0xFF16A34AL to 0xFF4ADE80L, 0xFFEA580CL to 0xFFFB923CL, 0xFF0284C7L to 0xFF38BDF8L, 0xFF7C3AEDL to 0xFFA78BFAL,
    0xFFDB2777L to 0xFFF472B6L, 0xFF4F46E5L to 0xFF818CF8L, 0xFF0D9488L to 0xFF2DD4BFL, 0xFFE11D48L to 0xFFFB7185L,
    0xFFA16207L to 0xFFFACC15L, 0xFF059669L to 0xFF34D399L, 0xFF64748BL to 0xFF94A3B8L, 0xFFDC2626L to 0xFFF87171L,
    0xFF2563EBL to 0xFF60A5FAL, 0xFF65A30DL to 0xFFA3E635L
)

/** Your own accent: a deep shade for light mode (white text stays readable) and a lighter one for dark mode. */
fun customAccent(hue: Float, bright: Float): Accent {
    val h = hue.coerceIn(0f, 359.9f)
    val b = bright.coerceIn(0f, 1f)
    return Accent("custom", "Yours", Color.hsl(h, 0.72f, 0.22f + 0.22f * b), Color.hsl(h, 0.85f, 0.55f + 0.22f * b))
}

fun palette(dark: Boolean, accentId: String, hue: Float = 140f, bright: Float = 0.5f, wallpaper: Accent? = null): Palette {
    val a = if (accentId == "wallpaper" && wallpaper != null) wallpaper else if (accentId == "custom") customAccent(hue, bright) else ACCENTS.firstOrNull { it.id == accentId } ?: ACCENTS[0]
    return if (dark) {
        val acc = a.dark
        val surface = Color(0xFF17191D)
        Palette(
            dark = true,
            bg = Color(0xFF0E0F12), surface = surface, surface2 = Color(0xFF22252B), line = Color(0xFF2A2D34),
            text = Color(0xFFF1F2F4), muted = Color(0xFF9BA1AB), pos = Color(0xFF4ADE80), posSoft = Color(0xFF4ADE80).copy(alpha = 0.16f),
            warn = Color(0xFFFB923C), track = Color(0xFF30343C), dash = Color(0xFF4A4F59), acc = acc, accInk = Color(0xFF0E0F12),
            accSoft = acc.copy(alpha = 0.16f), hero = surface, overBg = Color(0xFF3A2418),
            heroInk = Color(0xFFF1F2F4), heroFill = acc, heroTrack = Color(0xFF30343C), scrim = Color.Black.copy(alpha = 0.6f),
            warnSoft = Color(0xFF3A2418), edge = Color.White.copy(alpha = 0.07f)
        )
    } else {
        val acc = a.light
        Palette(
            dark = false,
            bg = Color(0xFFF6F6F3), surface = Color.White, surface2 = Color(0xFFEEEEE9), line = Color(0xFFE6E5E0),
            text = Color(0xFF15171A), muted = Color(0xFF61656D), pos = Color(0xFF137A38), posSoft = Color(0xFF137A38).copy(alpha = 0.12f),
            warn = Color(0xFFB03A0B), track = Color(0xFFE1E0DA), dash = Color(0xFFA5A29A), acc = acc, accInk = Color.White,
            accSoft = acc.copy(alpha = 0.12f), hero = Color.White, overBg = Color(0xFFFCEEE6),
            heroInk = Color(0xFF15171A), heroFill = acc, heroTrack = Color(0xFFE1E0DA), scrim = Color.Black.copy(alpha = 0.45f),
            warnSoft = Color(0xFFFCEEE6)
        )
    }
}

/** Pure black dark mode (pick 17A): black background, near-black cards. */
fun Palette.black(): Palette = if (!dark) this else copy(
    bg = Color.Black, surface = Color(0xFF0C0D0F), surface2 = Color(0xFF17191C), line = Color(0xFF3A3D44), // audit 4 pick 26A: outlines visible on black
    hero = Color(0xFF0C0D0F), accInk = Color.Black, heroTrack = Color(0xFF26292F), track = Color(0xFF26292F)
)

/** The wallpaper's colours (pick 18A, Android 12+): Material You primary for light and dark mode. */
@Composable
fun wallpaperAccent(): Accent? {
    if (android.os.Build.VERSION.SDK_INT < 31) return null
    val ctx = androidx.compose.ui.platform.LocalContext.current
    return androidx.compose.runtime.remember(ctx) {
        Accent("wallpaper", "Wallpaper", androidx.compose.material3.dynamicLightColorScheme(ctx).primary, androidx.compose.material3.dynamicDarkColorScheme(ctx).primary)
    }
}

/** Travel mode colour (warm amber), dark enough for white text. */
val TRAVEL = Color(0xFFB45309)

/** The "Grey" money colour: clearly darker (or lighter on white) than Plain text, so the two never look alike. */
val Palette.moneyGrey: Color get() = if (dark) Color(0xFF868C96) else Color(0xFF6D717A)

/** Applies the money in/out colours chosen in Settings. */
fun Palette.withMoney(inc: InColor, out: OutColor): Palette = copy(
    moneyIn = when (inc) { InColor.GREEN -> pos; InColor.GREY -> moneyGrey; InColor.PLAIN -> text },
    moneyOut = when (out) { OutColor.PLAIN -> text; OutColor.RED -> if (dark) Color(0xFFF87171) else Color(0xFFB91C1C); OutColor.GREY -> moneyGrey }
)

/** Colour of an amount made by a goal (Settings › Colours › Goal amounts); [goalColor] is used when the pick is "each goal's own". */
fun Palette.goalAmount(s: app.simplewallet.core.Settings, goalColor: Long): Color = when (s.goalAmounts) {
    app.simplewallet.core.GoalAmtColor.PLAIN -> text
    app.simplewallet.core.GoalAmtColor.GREY -> muted
    app.simplewallet.core.GoalAmtColor.COLOR -> cat(if (s.goalAmtColor == 0L) goalColor else s.goalAmtColor)
}

/** The colour of a warning choice ([WarnColor]); orange is the app's own warning colour. */
fun Palette.warnColor(w: app.simplewallet.core.WarnColor): Color = when (w) {
    app.simplewallet.core.WarnColor.PLAIN -> text
    app.simplewallet.core.WarnColor.GREY -> moneyGrey
    app.simplewallet.core.WarnColor.RED -> if (dark) Color(0xFFF87171) else Color(0xFFB91C1C)
}

/** Applies the over-budget and minus colours chosen in Settings. */
fun Palette.withWarn(over: app.simplewallet.core.WarnColor, minus: app.simplewallet.core.WarnColor): Palette = copy(
    over = warnColor(over),
    overSoft = warnColor(over).copy(alpha = if (dark) 0.16f else 0.08f),
    minus = warnColor(minus)
)

val LocalPalette = staticCompositionLocalOf { palette(false, "cobalt") }

val P: Palette
    @Composable get() = LocalPalette.current

/** Each account's colour (by its place in the list), the same in the money bar, its list and coloured icons. */
fun Palette.accountColor(d: app.simplewallet.core.WalletData, id: String?): Color {
    val cols = listOf(acc, pos, cat(0xFFA16207), cat(0xFF7C3AED), cat(0xFF0284C7), cat(0xFFDB2777), cat(0xFF64748B))
    val i = d.accounts.indexOfFirst { it.id == id }.coerceAtLeast(0)
    return cols[i % cols.size]
}
