package app.simplewallet.ui

import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.core.Ledger
import app.simplewallet.core.Tx
import app.simplewallet.core.TxKind
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The date style in use (Settings › Dates): "dmy" 08.12., "mdy" 12/08, "name" 8 Dec. Set from the settings on each draw. */
object Dates {
    var style: String = "dmy"
    /** The style for these settings: the picked one, or the language's own. */
    fun of(s: app.simplewallet.core.Settings): String = s.dateStyle ?: if (s.language != app.simplewallet.core.Lang.EN) "dmy" else "name"
}

/** A day and month (and the year when [withYear]) in the chosen style. */
fun shortDate(d: LocalDate, withYear: Boolean = false, style: String = Dates.style): String = when (style) {
    "mdy" -> String.format("%02d/%02d", d.monthValue, d.dayOfMonth) + if (withYear) "/" + d.year.toString() else ""
    "name" -> d.format(DateTimeFormatter.ofPattern(if (withYear) "d MMM yyyy" else "d MMM", appLocale())).replace(".", "")
    else -> String.format("%02d.%02d.", d.dayOfMonth, d.monthValue) + if (withYear) d.year.toString() else ""
}

fun dayLabel(d: LocalDate, today: LocalDate): String = when (d) {
    today -> tr("Today")
    today.minusDays(1) -> tr("Yesterday")
    today.plusDays(1) -> tr("Tomorrow")
    else -> shortDate(d, d.year != today.year)
}

fun dateText(d: LocalDate, today: LocalDate): String = shortDate(d, d.year != today.year)

/** The message after deleting an entry: "Netflix deleted" (with Undo). */
internal fun deletedText(t: app.simplewallet.core.Tx): String = sysTitle(t.title).takeIf { it.isNotBlank() }?.let { tr("%1\$s deleted", it) } ?: tr("Deleted")

/** For the narrow date column of history lists: other years with a short year ("28.12.26"). */
fun rowDate(d: LocalDate, today: LocalDate): String = if (d.year == today.year) shortDate(d) else shortDate(d, true).let { it.dropLast(4) + it.takeLast(2) }

fun inDays(n: Long): String = when {
    n < 0 -> tr("due")
    n == 0L -> tr("today")
    n == 1L -> tr("tomorrow")
    else -> tr("in %1\$s days", n)
}

/** [approx]: the main currency amount under a foreign one; [badge]: a small currency mark by the title. */
data class TxLook(val icon: String, val color: Color, val meta: String, val amount: String, val amountColor: Color, val approx: String? = null, val badge: String? = null,
    /** A purchase money came back for: "↩ 20 € back" under the amount (14 Dec pick 4B). */
    val back: String? = null,
    /** Under the name when the money isn't gone or new: "↩ comes back", "still yours · Konto 1" (25 Dec pick 50 A). */
    val own: String? = null)

@Composable
fun txLook(t: Tx, l: Ledger, fmt: Fmt, today: LocalDate): TxLook {
    val back0 = if (t.kind == TxKind.OUT || t.kind == TxKind.BILL) l.refundedFor(t.id) else 0L
    val base = txLookMain(t, l, fmt, today).let { x ->
        // Minus only for money that is gone, plus only for new money; the rest is grey and says where it is.
        if (app.simplewallet.core.Flow.of(l, t) != app.simplewallet.core.Flow.OWN || t.kind == TxKind.ADJ || x.amount.isEmpty()) x
        else x.copy(amount = x.amount.removePrefix("−").removePrefix("+"), amountColor = if (t.kind == TxKind.GOAL || t.kind == TxKind.SAVE) x.amountColor else P.muted, own = ownText(t, l))
    }.let { if (t.shares.isNotEmpty() && t.kind == TxKind.OUT) it.copy(own = tr("your part %1\$s", fmt.small(t.myCents))) else it }.let { if (back0 > 0) it.copy(back = tr("↩ %1\$s back", fmt.small(back0))) else it }
    // Paid in another currency: show it the way chosen in Settings.
    val fx = t.fx?.takeIf { it.code != app.simplewallet.core.Money.currency.code } ?: return base
    val sign = base.amount.takeWhile { it == '−' || it == '+' }
    return if (l.data.settings.fxStyle == app.simplewallet.core.FxStyle.BOTH)
        base.copy(amount = sign + fmt.inCur(kotlin.math.abs(fx.cents), fx.code), approx = "≈ " + sign + fmt.small(kotlin.math.abs(t.amountCents)))
    else base.copy(badge = app.simplewallet.core.Currency.of(fx.code).symbol)
}

/** Where money is that is neither gone nor new. */
private fun ownText(t: Tx, l: Ledger): String {
    val acct = l.account(t.accountId)?.name ?: "?"
    return when (t.kind) {
        TxKind.LEND -> "↩ " + tr("comes back")
        TxKind.REPAY -> if (app.simplewallet.core.People.isLetGo(t)) tr("not coming back") else if (t.title.startsWith("Borrowed from ")) "↩ " + tr("you pay it back") else "↩ " + tr("came back · %1\$s", acct)
        TxKind.BILL -> "↩ " + tr("paid back")
        TxKind.MOVE -> tr("still yours") + " · " + acct + " → " + (l.account(t.toAccountId)?.name ?: "?")
        TxKind.GOAL, TxKind.SAVE -> if (t.amountCents < 0) tr("free again · %1\$s", acct) else tr("still yours") + " · " + acct
        else -> tr("still yours") + " · " + acct
    }
}

@Composable
private fun txLookMain(t: Tx, l: Ledger, fmt: Fmt, today: LocalDate): TxLook {
    val p = P
    val acct = l.account(t.accountId)?.name ?: "?"
    val date = dayLabel(t.date, today)
    // Goal money (into/out of a goal, moved for a goal, kept from a goal) shows the goal's flag and colour.
    val goal = if (t.kind == TxKind.GOAL || t.kind == TxKind.SAVE || t.kind == TxKind.MOVE) l.data.goals.firstOrNull { it.id == t.sourceId } else null
    if (goal != null) {
        val gc = p.cat(goal.color)
        // Amount: white, grey or a colour (Settings › Colours › Goal amounts); the flag always has the goal colour.
        val ac = p.goalAmount(l.data.settings, goal.color)
        val gl = when (t.kind) {
            TxKind.SAVE -> TxLook(GOAL_TAG_ICON, gc, tr("%1\$s · set aside in %2\$s", date, acct), (if (t.amountCents < 0) "−" else "") + fmt.small(kotlin.math.abs(t.amountCents)), ac)
            TxKind.MOVE -> TxLook(GOAL_TAG_ICON, gc, "${date} · ${acct} → ${l.account(t.toAccountId)?.name ?: "?"}", fmt.small(t.amountCents), ac)
            else -> TxLook(GOAL_TAG_ICON, gc, if (t.amountCents >= 0) tr("%1\$s · set aside in %2\$s", date, acct) else tr("%1\$s · free again in %2\$s", date, acct), fmt.small(kotlin.math.abs(t.amountCents)), ac)
        }
        return gl
    }
    return when (t.kind) {
        TxKind.LEND -> TxLook("user", p.cat(0xFF0284C7), if (l.data.owed.any { it.id == t.sourceId && it.deposit }) tr("%1\$s · Deposit from %2\$s · not spending", date, acct) else tr("%1\$s · Lent from %2\$s · not spending", date, acct), "−" + fmt.small(t.amountCents), p.moneyOut)
        TxKind.REPAY -> TxLook("user", p.cat(0xFF0284C7), if (t.title.startsWith("Borrowed from ")) tr("%1\$s · Into %2\$s · borrowed, not income", date, acct) else tr("%1\$s · Back to %2\$s · not income", date, acct), "+" + fmt.small(t.amountCents), p.moneyIn)
        TxKind.SAVE -> TxLook("piggy", p.cat(0xFF16A34A), tr("%1\$s · set aside in %2\$s", date, acct), (if (t.amountCents < 0) "−" else "") + fmt.small(kotlin.math.abs(t.amountCents)), p.muted)
        TxKind.GOAL -> TxLook("move", p.cat(0xFF64748B), if (t.amountCents >= 0) tr("%1\$s · set aside in %2\$s", date, acct) else tr("%1\$s · free again in %2\$s", date, acct), fmt.small(kotlin.math.abs(t.amountCents)), p.muted)
        TxKind.MOVE -> TxLook("move", p.cat(0xFF64748B), "${date} · ${acct} → ${l.account(t.toAccountId)?.name ?: "?"}", fmt.small(t.amountCents), p.muted)
        // A buy or sale of shares (pick 5A): neither spending nor money in.
        TxKind.TRADE -> {
            val sold = (t.trade?.shares ?: 0.0) < 0
            // A split (pick 4A) moves no money: it only says how many shares one became.
            val sp = t.trade?.split ?: 0.0
            if (sp > 0) return TxLook("grid", p.cat(0xFF4338CA), "${date} · ${tr("Stock split %1\$s", splitText(sp))} · ${acct}", "", p.muted)
            TxLook(if (sold) "bank" else "trend", p.cat(0xFF4338CA), "${date} · ${if (sold) tr("Stock sale") else tr("Stock bought")} · ${acct}",
                (if (t.amountCents >= 0) "+" else "−") + fmt.small(kotlin.math.abs(t.amountCents)), if (sold) p.moneyIn else p.muted)
        }
        TxKind.ADJ -> TxLook("adjust", p.cat(0xFF64748B), "${date} · ${acct}", (if (t.amountCents > 0) "+" else "−") + fmt.small(kotlin.math.abs(t.amountCents)), p.muted)
        TxKind.BILL -> {
            val rec = l.data.recurring.firstOrNull { it.id == t.sourceId }
            // A recurring payment with a category shows its picture and colour.
            val rc = rec?.let { recCategory(l.data, it) } ?: l.category(t.categoryId)?.takeIf { !it.isIncome }
            TxLook(rc?.let { catIcon(it) } ?: if (rec != null) "repeat" else "receipt", rc?.let { p.cat(it.color) } ?: if (rec != null) Color(rec.color).let { if (it.luminance() > 0.85f) p.muted else it } else p.cat(0xFF64748B),
                "${date} · ${if (rec != null) tr("Recurring") else tr("Planned")}${rc?.let { " · " + it.name } ?: ""} · ${acct}", "−" + fmt.small(t.amountCents), p.moneyOut)
        }
        TxKind.IN -> {
            val c = l.category(t.categoryId) ?: l.category(app.simplewallet.core.MoneyIn.SALARY)
            TxLook(c?.let { catIcon(it) } ?: "arrowIn", p.cat(c?.color ?: 0xFF16A34A), if (t.title.isBlank()) "${date} · ${acct}" else "${date} · ${c?.let { if (app.simplewallet.core.MoneyIn.isBack(l.data, it.id)) tr("%1\$s · money back", it.name) else it.name } ?: tr("Money in")} · ${acct}", "+" + fmt.small(t.amountCents), p.moneyIn)
        }
        TxKind.OUT -> {
            val c = l.category(t.categoryId) ?: l.category("other")
            // Typed in setup (25 Dec pick 122 A): it was spent before, so the balance never had it.
            if (t.sourceId == app.simplewallet.core.Ops.BEFORE) return TxLook("adjust", p.cat(0xFF64748B), "${date} · ${tr("before the app, balance unchanged")}", "−" + fmt.small(t.amountCents), p.moneyOut)
            val fromGoal = if (t.noBudget) " · " + tr("not in your budget") else if (app.simplewallet.core.Goals.isGoalSpend(t)) " · " + tr("from goal") else ""
            TxLook(c?.let { catIcon(it) } ?: "grid", p.cat(c?.color ?: 0xFF64748B), (if (t.title.isBlank()) "${date} · ${acct}" else "${date} · ${c?.name ?: tr("Other")} · ${acct}") + (if (t.shares.isNotEmpty()) " · " + tr("your part %1\$s", fmt.small(t.myCents)) else "") + fromGoal, "−" + fmt.small(t.amountCents), p.moneyOut)
        }
    }
}

private fun Color.luminance(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue

@Composable
fun TxRow(t: Tx, l: Ledger, fmt: Fmt, today: LocalDate, hidden: Boolean, onClick: () -> Unit) {
    val look = txLook(t, l, fmt, today)
    Row(
        Modifier.fillMaxWidth().alpha(if (hidden) 0.55f else 1f).tap(onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GoalBadged(t, l) { Chip(look.icon, look.color.copy(alpha = if (P.dark) 0.18f else 0.12f), look.color) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(txName(t, l), color = P.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                look.badge?.let { CurBadge(it) }
            }
            Text((if (hidden) tr("Hidden · ") else "") + look.meta, color = P.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            TxExtrasLine(t, 12.5f)
            // Cash: the bills and coins it moved, or that they are still missing.
            t.bills?.let { b ->
                val side = app.simplewallet.core.Cash.sideOf(l.data, t)
                if (side != null && b.paid.isNotEmpty()) BillChips(b, side.first, side.second, Modifier.padding(top = 2.dp))
                else if (side != null && b.mark == app.simplewallet.core.BillsMark.NONE) Text(tr("No bills yet"), color = P.warn, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        AmountColumn(look, 16.sp)
    }
}

/**
 * Names the app gives entries itself are stored in English ("Lent to Anna", "Balance corrected") and shown in the
 * app's language, so switching the language changes them too.
 */
fun sysTitle(title: String): String {
    fun after(prefix: String) = title.takeIf { it.startsWith(prefix) && it.length > prefix.length }?.removePrefix(prefix)
    fun before(suffix: String) = title.takeIf { it.endsWith(suffix) && it.length > suffix.length }?.removeSuffix(suffix)
    return when (title) {
        "Balance corrected" -> tr("Balance corrected")
        app.simplewallet.core.Goals.MOVED -> tr("Moved (goal)")
        "Put aside" -> trAs("entry.putAside", "Set aside")
        "Taken from savings" -> tr("Released")
        "Cash put aside" -> tr("Cash set aside")
        "Cash taken from savings" -> tr("Cash released")
        "Cash spent" -> tr("Cash spent")
        "Cash received" -> tr("Cash received")
        app.simplewallet.core.Ops.UNLOGGED_OUT -> tr("Unlogged spending")
        app.simplewallet.core.Ops.UNLOGGED_IN -> tr("Unlogged money in")
        else -> after("Lent to ")?.let { tr("Lent to %1\$s", it) }
            ?: after("Borrowed from ")?.let { tr("Borrowed from %1\$s", it) }
            ?: after("Saved from ")?.let { tr("Saved from %1\$s", if (it == "income") tr("income") else it) }
            ?: after(app.simplewallet.core.People.GONE)?.let { tr("Not coming back: %1\$s", it) }
            ?: before(" paid back part")?.let { tr("%1\$s paid back part", it) }
            ?: before(" paid back")?.let { tr("%1\$s paid back", it) }
            ?: before(" paid off")?.let { tr("%1\$s paid off", it) }
            ?: before(" (part)")?.let { tr("%1\$s (part)", it) }
            ?: title
    }
}

/** The person in a lend entry's name, in either language ("Lent to Anna" / "Verliehen an Anna" -> "Anna"). */
fun lentName(title: String): String = title.removePrefix("Lent to ").removePrefix(tr("Lent to ")).trim()

/** An entry's name; without one, its category (e.g. "Tanken", "Family & friends"), else its kind. */
fun txName(t: Tx, l: Ledger): String = tradeName(t, l) ?: if (t.kind == TxKind.GOAL) (if (t.amountCents >= 0) tr("Set aside for %1\$s", t.title) else tr("Released from %1\$s", t.title)) else sysTitle(t.title).ifBlank {
    (if (t.kind == TxKind.OUT || t.kind == TxKind.IN) t.categoryId?.let { l.category(it)?.name } else null) ?: kindName(t.kind)
}

fun kindName(k: TxKind): String = when (k) {
    TxKind.OUT -> tr("Spent"); TxKind.IN -> tr("Received"); TxKind.MOVE -> tr("Moved"); TxKind.LEND -> tr("Lent")
    TxKind.REPAY -> tr("Paid back"); TxKind.SAVE -> tr("Savings"); TxKind.ADJ -> tr("Balance corrected"); TxKind.BILL -> tr("Payment")
    TxKind.GOAL -> tr("Goal"); TxKind.TRADE -> tr("Stock trade")
}

/** One-line entry row for Recent: round icon, title, amount (and the account under it if wanted). */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun TxRowCompact(t: Tx, l: Ledger, fmt: Fmt, today: LocalDate, hidden: Boolean, showAccount: Boolean, selected: Boolean = false, selecting: Boolean = false, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    val look = txLook(t, l, fmt, today)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).alpha(if (hidden) 0.55f else 1f)
            .then(if (onLongClick != null) Modifier.combinedClickable(onLongClick = onLongClick, onClick = onClick) else Modifier.tap(onClick))
            .then(if (selecting) Modifier.semantics { this.selected = selected } else Modifier).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Selected for "edit many at once" (pick 16A): a tick takes the picture's place.
        if (selected) Chip("check", P.acc, P.accInk, 34.dp, 17.dp, 17.dp)
        else GoalBadged(t, l) { Chip(look.icon, look.color.copy(alpha = if (P.dark) 0.18f else 0.12f), look.color, 34.dp, 17.dp, 17.dp) }
        // The account (if shown) sits under the title, so the amount stays alone on the right and nothing gets squeezed.
        val acct = l.account(t.accountId)?.name ?: "?"
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(txName(t, l), color = P.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                look.badge?.let { CurBadge(it) }
                if (t.photo != null) LineIcon("camera", P.muted, 14.dp)
                if (t.group != null) LineIcon("split", P.muted, 14.dp)
                if (hidden) LineIcon("eyeOff", P.muted, 14.dp)
                // While editing many: a partner's correction can't be ticked (audit 4 pick 4A).
                if (selecting && app.simplewallet.core.Bulk.locked(t)) LineIcon("lock", P.muted, 14.dp)
                // From the partner's phone (pick 3A): their name as a small tag.
                if (app.simplewallet.core.Partner.isPartners(l.data, t)) PartnerTag(l.data.share?.partnerName ?: "")
            }
            if (look.own != null) Text(look.own, color = P.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (showAccount && (look.own == null || acct !in look.own)) Text(l.account(t.accountId)?.name ?: "", color = P.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            TxExtrasLine(t, 12.5f)
        }
        AmountColumn(look, 15.sp)
    }
}

/** The partner's name on an entry that came from their phone (pick 3A). */
@Composable
fun PartnerTag(name: String) {
    Text(name.ifBlank { tr("Partner") }, color = P.acc, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
        modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp)).background(P.accSoft).padding(horizontal = 6.dp, vertical = 1.dp))
}

/** A note and tags under an entry's name (14 Dec picks 1B, 6A); nothing when it has neither. */
@Composable
fun TxExtrasLine(t: Tx, size: Float) {
    if (t.memo.isBlank() && t.tags.isEmpty()) return
    val text = (t.tags.map { "#" + it } + listOfNotNull(t.memo.trim().takeIf { it.isNotEmpty() })).joinToString(" · ")
    Text(text, color = P.muted, fontSize = size.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** The amount on the right, with the main currency amount small underneath when it was paid in another one. */
@Composable
private fun AmountColumn(look: TxLook, size: androidx.compose.ui.unit.TextUnit) {
    Column(horizontalAlignment = Alignment.End) {
        Text(look.amount, style = num(size, FontWeight.SemiBold, look.amountColor), maxLines = 1, softWrap = false)
        look.approx?.let { Text(it, color = P.muted, fontSize = 12.sp, maxLines = 1, softWrap = false) }
        look.back?.let { Text(it, color = P.pos, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) }
    }
}

/** The symbol on the tag of something bought with a goal's money. */
const val GOAL_TAG_ICON = "flag"

/** Something bought with a goal's money: its icon gets a small flag badge in the goal's colour on the corner. */
@Composable
fun GoalBadged(t: Tx, l: Ledger, icon: @Composable () -> Unit) {
    // Linked to a stock (pick 5A): a small link mark; tapping the entry opens the stock.
    if (t.trade != null) {
        Box(Modifier.semanticsLabel(tr("linked to a stock"))) {
            icon()
            Box(
                Modifier.align(Alignment.BottomEnd).offset(5.dp, 5.dp).size(18.dp).clip(RoundedCornerShape(9.dp)).background(P.surface).padding(1.5.dp)
                    .clip(RoundedCornerShape(8.dp)).background(P.acc),
                contentAlignment = Alignment.Center
            ) { LineIcon("link", P.accInk, 10.dp) }
        }
        return
    }
    if (!app.simplewallet.core.Goals.isGoalSpend(t)) { icon(); return }
    val col = P.cat(l.data.goals.firstOrNull { app.simplewallet.core.Goals.spendSource(it.id) == t.sourceId }?.color ?: 0xFFDB2777)
    Box(Modifier.semanticsLabel(tr("from goal"))) {
        icon()
        // Mini goal tile (decision 4 C, 13 Dec): soft goal colour with a flag in the goal colour, like the goal's own rows.
        Box(
            Modifier.align(Alignment.BottomEnd).offset(5.dp, 5.dp).size(20.dp).clip(RoundedCornerShape(7.dp)).background(P.surface).padding(1.5.dp)
                .clip(RoundedCornerShape(6.dp)).background(androidx.compose.ui.graphics.lerp(P.surface, col, 0.3f)),
            contentAlignment = Alignment.Center
        ) { LineIcon(GOAL_TAG_ICON, col, 11.dp) }
    }
}

/** Small currency mark next to a title ("$"). */
@Composable
fun CurBadge(symbol: String) {
    Box(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp)).background(P.surface2).padding(horizontal = 6.dp, vertical = 1.dp)) {
        Text(symbol, color = P.muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
