package app.simplewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * "See and fix" pieces shared by the 19 Dec cash-style upgrades (picks 1A 2B 3A 4A 5A 6A 7A 8A):
 * a coloured value chip, a titled card of history lines, and a split bar with its legend.
 */

/** A chip like the bills chips: a coloured dot, a name and an amount ("● Konto 1 1.500 €"). */
@Composable
internal fun DotChip(label: String, value: String, dot: Color, onTap: (() -> Unit)? = null) {
    val p = P
    Row(Modifier.height(32.dp).clip(RoundedCornerShape(50)).background(dot.copy(alpha = 0.16f))
        .then(if (onTap != null) Modifier.tap(onTap) else Modifier).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        Text(label, color = p.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
        Text(value, style = num(13.sp, FontWeight.SemiBold, p.text), maxLines = 1, softWrap = false)
    }
}

/** A titled card holding [HistoryRow]s (and dividers between them, which the caller adds). */
@Composable
internal fun HistoryCard(title: String, trailing: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val p = P
    Card(padding = 0.dp) {
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EvenText(title, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (trailing != null) Text(trailing, color = p.muted, fontSize = 12.sp, maxLines = 1)
            }
            content()
        }
    }
}

/** The date column of history lists: wide enough for "28.12.26". */
internal val DATE_COL = 60.dp

/** One line of history: date · what (and a grey line under it) · amount, and an optional small action like Undo. */
@Composable
internal fun HistoryRow(date: String, label: String, sub: String?, amount: String, amountColor: Color, action: String? = null,
                        onAction: (() -> Unit)? = null, onTap: (() -> Unit)? = null) {
    val p = P
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).then(if (onTap != null) Modifier.tap(onTap) else Modifier).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(date, color = p.muted, fontSize = 12.5.sp, maxLines = 1, modifier = Modifier.width(DATE_COL))
        Column(Modifier.weight(1f)) {
            Text(label, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!sub.isNullOrBlank()) Text(sub, color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(amount, style = num(14.sp, FontWeight.SemiBold, amountColor), maxLines = 1, softWrap = false)
        if (action != null && onAction != null) Box(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).tap(onAction).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
            Text(action, color = p.acc, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

/** A small link line at the bottom of a [HistoryCard] ("See all 11"). */
@Composable
internal fun HistoryMore(text: String, onClick: () -> Unit) {
    val p = P
    Divider()
    Box(Modifier.fillMaxWidth().heightIn(min = 44.dp).tap(onClick), contentAlignment = Alignment.Center) {
        Text(text, color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** One bar split into coloured parts (the rest stays grey), with a legend line per part (19 Dec pick 2B). */
@Composable
internal fun SplitBar(total: Long, parts: List<Triple<String, Long, Color>>, rest: Pair<String, Long>?, amount: (Long) -> String, onPart: ((Int) -> Unit)? = null) {
    val p = P
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)).background(p.surface2)) {
            val sum = total.coerceAtLeast(1)
            parts.forEach { (_, v, c) -> if (v > 0) Box(Modifier.weight((v.toFloat() / sum).coerceAtLeast(0.004f)).height(14.dp).background(c)) }
            val left = (sum - parts.sumOf { it.second.coerceAtLeast(0) }).coerceAtLeast(0)
            if (left > 0) Box(Modifier.weight(left.toFloat() / sum).height(14.dp))
        }
        parts.forEachIndexed { i, (name, v, c) ->
            Row(Modifier.fillMaxWidth().then(if (onPart != null) Modifier.tap { onPart(i) } else Modifier).padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(c))
                Text(name, color = p.text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(amount(v), style = num(13.sp, FontWeight.SemiBold, p.text), maxLines = 1)
            }
        }
        if (rest != null) Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(p.surface2))
            Text(rest.first, color = p.muted, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
            Text(amount(rest.second), style = num(13.sp, FontWeight.Medium, p.muted), maxLines = 1)
        }
    }
}

/** 19 Dec pick 4A: hold a depot or crypto row on Money to see each stock or coin, its value and gain. */
@Composable
internal fun DepotPeekDialog(vm: app.simplewallet.WalletViewModel, ui: Ui, fmt: Fmt, accountId: String, onClose: () -> Unit) {
    val p = P
    val l = vm.ledger
    val a = vm.data.accounts.firstOrNull { it.id == accountId } ?: run { onClose(); return }
    val dc = app.simplewallet.core.Cash.currencyOf(a)
    fun money(c: Long) = if (fmt.hidden) app.simplewallet.core.Money.withSymbol("••••", dc) else app.simplewallet.core.Money.format(c, c = dc)
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose,
        title = { EvenText(a.name + " · " + fmt.big(l.shown(a.id)), fontSize = 20.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                a.stocks.sortedByDescending { it.valueCents }.forEachIndexed { i, s ->
                    if (i > 0) Divider()
                    Row(Modifier.fillMaxWidth().tap { onClose(); ui.accountOpen = a.id; ui.stockPage = StockRef(a.id, s.id) }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(s.name, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (s.coin) coinAmt(s, s.shares) else tr("%1\$s shares", sharesText(s.shares)), color = p.muted, fontSize = 12.sp, maxLines = 1)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(money(s.valueCents), style = num(14.sp, FontWeight.SemiBold, p.text), maxLines = 1)
                            val pc = app.simplewallet.core.Stocks.gainPercent(s)
                            if (pc != null && !fmt.hidden) Text((if (pc >= 0) "+" else "−") + pct(String.format(appLocale(), "%.1f", kotlin.math.abs(pc))),
                                color = if (pc >= 0) p.pos else p.warn, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
                if (!a.coinsOnly) {
                    Divider()
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(cashName(a), color = p.muted, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
                        Text(money(l.nativeCash(a.id)), style = num(14.sp, FontWeight.SemiBold, p.text), maxLines = 1)
                    }
                }
                Gap(8.dp)
                ButtonRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DialogChoice(tr("Close"), Modifier.weight(1f), p.surface2, p.text, onClose)
                    DialogChoice(tr("Open"), Modifier.weight(1f), p.acc, p.accInk) { onClose(); ui.accountOpen = a.id }
                }
            }
        },
        confirmButton = {},
        containerColor = p.surface
    )
}
