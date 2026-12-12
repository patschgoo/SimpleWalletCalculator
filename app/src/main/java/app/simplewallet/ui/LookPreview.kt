package app.simplewallet.ui

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.core.ComingStyle
import app.simplewallet.core.FxStyle
import app.simplewallet.core.HomeShows
import app.simplewallet.core.LookStyle
import app.simplewallet.core.MoneyListStyle
import app.simplewallet.core.MoneySummaryStyle
import app.simplewallet.core.PaidStyle
import app.simplewallet.core.RecurringTotalStyle
import app.simplewallet.core.Money

/** A setting's title with a small (i) that opens a picture of every option. */
@Composable
fun TitleInfo(title: String, onInfo: () -> Unit) {
    val p = P
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f, fill = false))
        Box(Modifier.size(40.dp).clip(CircleShape).tap(onInfo).semanticsLabel(tr("Show what each option looks like")), contentAlignment = Alignment.Center) {
            Box(Modifier.size(20.dp).border(1.5.dp, p.muted, CircleShape), contentAlignment = Alignment.Center) {
                Text("i", color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Every option of a look setting drawn small, side by side; tapping one picks it. */
@Composable
fun <T> LookPreviewDialog(title: String, options: List<Pair<T, String>>, selected: T, onPick: (T) -> Unit, onClose: () -> Unit, draw: @Composable ColumnScope.(T) -> Unit) {
    val p = P
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                EvenText(tr("Tap one to use it."), color = p.muted, fontSize = 13.sp)
                Gap(10.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.forEach { (v, name) ->
                        val on = v == selected
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(p.bg)
                                .border(if (on) 2.dp else 1.dp, if (on) p.acc else p.line, RoundedCornerShape(12.dp))
                                .tap { onPick(v); onClose() }.semanticsLabel(name).padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Column(Modifier.fillMaxWidth().height(118.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { draw(v) }
                            Gap(6.dp)
                            WholeWordText((if (on) "✓ " else "") + name, color = if (on) p.acc else p.text, fontSize = 12.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 2)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButtonSmall(tr("Close"), P.acc, onClose) },
        containerColor = P.surface
    )
}

// Small drawing pieces: grey lines stand for text, boxes for cards.
@Composable private fun Ln(frac: Float, h: Dp = 5.dp, c: Color = P.muted.copy(alpha = 0.45f)) =
    Box(Modifier.fillMaxWidth(frac).height(h).clip(RoundedCornerShape(3.dp)).background(c))

@Composable private fun Tile(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit = { Ln(0.6f); Ln(0.85f, 7.dp, P.text) }) =
    Column(modifier.clip(RoundedCornerShape(7.dp)).background(P.surface).padding(5.dp), verticalArrangement = Arrangement.spacedBy(3.dp), content = content)

@Composable private fun Tiny(t: String, c: Color = P.text, w: FontWeight = FontWeight.SemiBold, size: Int = 10) =
    Text(t, color = c, fontSize = size.sp, fontWeight = w, maxLines = 1)

@Composable
fun ColumnScope.DrawComing(v: ComingStyle) {
    val p = P
    when (v) {
        ComingStyle.TILES -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(2) { i -> Tile(Modifier.weight(1f)) { Box(Modifier.size(12.dp).clip(CircleShape).background(if (i == 0) p.acc else p.moneyIn)); Ln(0.8f); Ln(0.6f, 7.dp, p.text); Ln(0.5f) } }
        }
        ComingStyle.COMPACT -> Tile(Modifier.fillMaxWidth()) {
            repeat(4) { Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(8.dp).clip(CircleShape).background(p.acc)); Box(Modifier.width(4.dp)); Ln(0.5f); Box(Modifier.weight(1f)); Ln(0.6f, 5.dp, p.text) } }
        }
        ComingStyle.DATES -> repeat(3) { i ->
            Row(Modifier.clip(RoundedCornerShape(7.dp)).background(p.surface).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.clip(RoundedCornerShape(5.dp)).background(p.accSoft).padding(horizontal = 4.dp, vertical = 1.dp), horizontalAlignment = Alignment.CenterHorizontally) { Tiny("${12 + i * 5}", p.acc) }
                Box(Modifier.width(4.dp)); Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) { Ln(0.8f); Ln(0.5f, 4.dp) }
            }
        }
    }
}

@Composable
fun ColumnScope.DrawRecurringTotal(v: RecurringTotalStyle) {
    val p = P
    when (v) {
        RecurringTotalStyle.TILES -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { Tile(Modifier.weight(1f)); Tile(Modifier.weight(1f)) }
        RecurringTotalStyle.SPLIT -> Tile(Modifier.fillMaxWidth()) {
            Ln(0.5f, 7.dp, p.text)
            Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))) {
                listOf(0.4f to p.acc, 0.25f to p.moneyIn, 0.2f to p.over, 0.15f to p.muted).forEach { (w, c) -> Box(Modifier.weight(w).height(8.dp).background(c)) }
            }
            Ln(0.8f, 4.dp)
        }
        RecurringTotalStyle.DAYS30 -> Tile(Modifier.fillMaxWidth()) {
            Ln(0.5f, 4.dp); Ln(0.6f, 7.dp, p.text)
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom, modifier = Modifier.height(16.dp)) {
                listOf(4, 0, 10, 0, 0, 6, 0, 14, 0, 3).forEach { h -> Box(Modifier.weight(1f).height((2 + h).dp).clip(RoundedCornerShape(1.dp)).background(if (h > 0) p.acc else p.line)) }
            }
        }
    }
    Tile(Modifier.fillMaxWidth()) { Ln(0.7f); Ln(0.4f, 4.dp) }
}

@Composable
fun ColumnScope.DrawMoneySummary(v: MoneySummaryStyle) {
    val p = P
    when (v) {
        MoneySummaryStyle.TILES -> repeat(2) { Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { Tile(Modifier.weight(1f)); Tile(Modifier.weight(1f)) } }
        MoneySummaryStyle.SPLIT -> Tile(Modifier.fillMaxWidth()) {
            Ln(0.6f, 8.dp, p.text)
            Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))) {
                listOf(0.45f to p.acc, 0.3f to p.moneyIn, 0.25f to p.muted).forEach { (w, c) -> Box(Modifier.weight(w).height(10.dp).background(c)) }
            }
            repeat(3) { Ln(0.75f, 4.dp) }
        }
    }
}

@Composable
fun ColumnScope.DrawMoneyList(v: MoneyListStyle) {
    val p = P
    repeat(2) {
        Tile(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (v == MoneyListStyle.TICK) { Box(Modifier.size(12.dp).border(1.5.dp, p.acc, CircleShape)); Box(Modifier.width(4.dp)) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) { Ln(0.8f); Ln(0.5f, 4.dp) }
            }
            if (v == MoneyListStyle.BUTTONS) Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(p.surface2))
                Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(p.acc))
            }
        }
    }
}

@Composable
fun ColumnScope.DrawPaid(v: PaidStyle) {
    val p = P
    Tile(Modifier.fillMaxWidth()) { Ln(0.8f); Ln(0.5f, 4.dp) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(p.acc).padding(5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (v == PaidStyle.BRACKETS) Tiny(tr("Paid") + " (" + Money.format(4700) + ")", p.accInk)
        else { Tiny(tr("Paid"), p.accInk); Tiny(Money.format(4700), p.accInk, FontWeight.Normal, 9) }
    }
}

@Composable
fun ColumnScope.DrawHomeShows(v: HomeShows) {
    val p = P
    if (v != HomeShows.ACCOUNTS) Tile(Modifier.fillMaxWidth()) { Ln(0.4f, 4.dp); Ln(0.75f, 10.dp, p.text); Ln(0.55f, 4.dp) }
    if (v != HomeShows.TOTAL) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { Tile(Modifier.weight(1f)); Tile(Modifier.weight(1f)) }
    Tile(Modifier.fillMaxWidth()) { Ln(0.8f); Ln(0.6f) }
}

@Composable
fun ColumnScope.DrawFxStyle(v: FxStyle) {
    val p = P
    repeat(2) { i ->
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp)).background(p.surface).padding(5.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Tiny(if (i == 0) "Taxi" else "7-Eleven", p.text, FontWeight.Medium, 9)
                    if (v == FxStyle.BADGE) { Box(Modifier.width(2.dp)); Box(Modifier.clip(RoundedCornerShape(3.dp)).background(p.surface2).padding(horizontal = 2.dp)) { Tiny("$", p.muted, FontWeight.Bold, 8) } }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                if (v == FxStyle.BOTH) { Tiny("−" + (if (i == 0) "12,00" else "4,50") + " $", p.moneyOut, size = 9); Tiny("≈ " + Money.format(if (i == 0) -1104 else -414), p.muted, FontWeight.Normal, 8) }
                else Tiny(Money.format(if (i == 0) -1104 else -414), p.moneyOut, size = 9)
            }
        }
    }
}

@Composable
fun ColumnScope.DrawCalcTravel(on: Boolean) {
    val p = P
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp)).background(p.surface).padding(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(TRAVEL.copy(alpha = 0.3f))); Box(Modifier.width(4.dp)); Tiny(tr("Travel mode"), size = 9)
        }
        Ln(0.8f, 4.dp); Ln(0.6f, 4.dp)
        Box(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(5.dp)).background(p.surface2))
        if (on) Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(5.dp)).background(TRAVEL.copy(alpha = 0.14f)).padding(2.dp), contentAlignment = Alignment.Center) { LineIcon("calc", TRAVEL, 9.dp) }
    }
    Tile(Modifier.fillMaxWidth()) { Ln(0.7f); Ln(0.4f, 4.dp) }
}

@Composable
fun ColumnScope.DrawCalcHome(on: Boolean) {
    val p = P
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) { Ln(0.6f, 4.dp); Ln(0.9f, 8.dp, p.text) }
        if (on) Box(Modifier.clip(RoundedCornerShape(99.dp)).background(p.surface2).padding(horizontal = 3.dp, vertical = 1.dp)) { LineIcon("calc", P.text, 9.dp) }
    }
    Tile(Modifier.fillMaxWidth()) { Ln(0.5f, 4.dp); Ln(0.8f, 8.dp, p.text) }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { Tile(Modifier.weight(1f)); Tile(Modifier.weight(1f)) }
}

/** Settings › Look › Style: Home drawn small in one of the ready-made styles. */
@Composable
fun StyleMini(style: LookStyle) {
    val p = P
    val compact = style == LookStyle.COMPACT
    val colourful = style == LookStyle.COLOURFUL
    val dots = listOf(0xFFF59E0B, 0xFF3B82F6, 0xFF10B981)
    Column(
        Modifier.width(80.dp).height(132.dp).clip(RoundedCornerShape(12.dp)).background(p.bg)
            .border(1.5.dp, p.line, RoundedCornerShape(12.dp)).padding(horizontal = 5.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 4.dp)
    ) {
        // The total with its budget bar.
        Tile(Modifier.fillMaxWidth()) {
            if (!compact) Ln(0.6f, 4.dp)
            Ln(0.7f, if (compact) 6.dp else 7.dp, if (colourful) p.acc else p.text)
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(p.accSoft)) {
                Box(Modifier.fillMaxWidth(0.6f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(p.acc))
            }
        }
        // Coming up as two tiles (coloured in Colourful); Compact has a one-line list instead.
        if (!compact) Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            listOf(0xFFE91E63, 0xFF16A34A).forEach { c ->
                Box(Modifier.weight(1f).height(20.dp).clip(RoundedCornerShape(4.dp)).background(if (colourful) p.cat(c) else p.surface))
            }
        }
        // Recent: icon dot, name, amount.
        Tile(Modifier.fillMaxWidth()) {
            repeat(if (compact) 6 else 3) { i ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(if (compact) 6.dp else 8.dp).clip(CircleShape).background(if (colourful) p.cat(dots[i % 3]) else p.surface2))
                    Box(Modifier.width(3.dp))
                    Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(p.track))
                    Box(Modifier.width(3.dp))
                    Box(Modifier.width(14.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(if (!colourful) p.muted else if (i % 3 == 2) p.moneyIn else p.moneyOut))
                }
            }
        }
        if (compact) Tile(Modifier.fillMaxWidth()) {
            repeat(3) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(p.track))
                    Box(Modifier.width(3.dp))
                    Box(Modifier.width(14.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(p.muted))
                }
            }
        }
    }
}

val RAINBOW = listOf(Color(0xFFF87171), Color(0xFFFBBF24), Color(0xFF4ADE80), Color(0xFF2DD4BF), Color(0xFF60A5FA), Color(0xFFA78BFA), Color(0xFFF472B6), Color(0xFFF87171))

/** Pick your own accent: a shade slider and a brightness slider, with a live preview. */
@Composable
fun AccentPicker(hue0: Float, bright0: Float, onUse: (Float, Float) -> Unit, onClose: () -> Unit) {
    val p = P
    var hue by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(hue0) }
    var bright by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(bright0) }
    val a = customAccent(hue, bright)
    val c = if (p.dark) a.dark else a.light
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(tr("Your colour")) },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(tr("Shade"), color = p.muted, fontSize = 13.sp)
                GradientSlider(hue / 360f, { hue = it * 360f }, androidx.compose.ui.graphics.Brush.horizontalGradient((0..12).map { Color.hsl(it * 30f % 360f, 0.8f, 0.55f) }), Color.hsl(hue.coerceIn(0f, 359.9f), 0.8f, 0.55f))
                Text(tr("Brightness"), color = p.muted, fontSize = 13.sp)
                val h = hue.coerceIn(0f, 359.9f)
                GradientSlider(bright, { bright = it }, androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color.hsl(h, 0.8f, 0.18f), Color.hsl(h, 0.8f, 0.5f), Color.hsl(h, 0.8f, 0.82f))), c)
                Gap(8.dp)
                Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp)).background(c), contentAlignment = Alignment.Center) {
                    Text(tr("Preview"), color = if (p.dark) Color(0xFF0E0F12) else Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                EvenText(tr("Light and dark mode each get a matching shade."), color = p.muted, fontSize = 12.sp)
            }
        },
        confirmButton = { TextButtonSmall(tr("Use this colour"), P.acc) { onUse(hue, bright); onClose() } },
        dismissButton = { TextButtonSmall(tr("Cancel"), P.muted, onClose) },
        containerColor = P.surface
    )
}

@Composable
private fun GradientSlider(value: Float, onChange: (Float) -> Unit, track: androidx.compose.ui.graphics.Brush, thumb: Color) {
    Box(Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(14.dp).clip(RoundedCornerShape(7.dp)).background(track))
        androidx.compose.material3.Slider(
            value = value, onValueChange = onChange,
            colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = thumb, activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent, activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent)
        )
    }
}
