package app.simplewallet.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.core.Category
import app.simplewallet.core.MoneyIn
import app.simplewallet.core.Recognition
import app.simplewallet.core.WalletData

/** The category received money gets in a kind when nothing is guessed: Salary for income, else "Other money in". */
internal fun moneyInFallback(d: WalletData, group: String): String = when (group) {
    MoneyIn.INCOME -> MoneyIn.incomeCats(d).firstOrNull()?.id ?: MoneyIn.SALARY
    else -> MoneyIn.otherCats(d).firstOrNull { it.id == MoneyIn.OTHER_IN }?.id ?: MoneyIn.otherCats(d).firstOrNull()?.id ?: MoneyIn.OTHER_IN
}

/**
 * Received money's name decides its kind and category, like spending: "Kirchensteuer" -> Other · Tax back,
 * "Lohn" -> Income · Salary, "Amazon Rückerstattung" -> Refund · Shopping. A kind or category picked by hand stays.
 */
internal fun guessReceived(d: WalletData, f: Form, text: String, spendCats: List<Category>) {
    val on = d.settings.recognise
    val g = if (on) MoneyIn.guess(d, text) else null
    val gCat = g?.let { x -> d.categories.firstOrNull { it.id == x.categoryId } }
    val first = d.settings.receivedOrder.firstOrNull() ?: MoneyIn.OTHER
    when {
        gCat != null -> {
            val group = if (gCat.asIncome) MoneyIn.INCOME else MoneyIn.OTHER
            if (!f.inTouched) f.inGroup = group
            if (!f.inCatTouched && f.inGroup == group) { f.inCat = gCat.id; f.guess = g }
        }
        on && !f.inTouched && Recognition.isRefund(text) -> f.inGroup = MoneyIn.REFUND
        else -> {
            if (!f.inTouched) f.inGroup = first
            if (!f.inCatTouched) { f.inCat = moneyInFallback(d, f.inGroup); f.guess = null }
        }
    }
    // A refund's spending category, guessed like on Spent.
    if (f.refund && !f.catTouched) {
        val sg = if (on) Recognition.guess(text, d.learned, spendCats.map { it.id }.toSet(), Recognition.peopleOf(d)) else null
        f.guess = sg
        f.cat = sg?.categoryId ?: spendCats.firstOrNull { it.id == "other" }?.id ?: spendCats.firstOrNull()?.id ?: "other"
    }
}

/** The money-in categories of one kind as chips; the picked one is filled. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MoneyInChips(d: WalletData, cats: List<Category>, picked: String, hint: String?, onPick: (String) -> Unit) {
    val p = P
    if (hint != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        LineIcon("sparkle", p.acc, 11.dp)
        EvenText(hint, color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        cats.forEach { c -> Pill(c.name, c.id == picked, c.icon, catColor(d, c) ?: if (c.id == picked) P.cat(c.color) else null) { onPick(c.id) } }
    }
}

/** A recurring payment's category, if it has one that still exists (money-in for money coming in). */
internal fun recCategory(d: WalletData, r: app.simplewallet.core.Recurring): Category? =
    r.categoryId?.let { id -> d.categories.firstOrNull { it.id == id && it.isIncome == r.income } }

/** A recurring payment's colour for its tile and bars: its category's colour, else the one it was given. */
internal fun recTint(d: WalletData, r: app.simplewallet.core.Recurring, p: Palette): androidx.compose.ui.graphics.Color =
    recCategory(d, r)?.let { p.cat(it.color) } ?: recColor(r.color, p)

/** Its card colour: the category's colour, else the one it was given. */
internal fun recBase(d: WalletData, r: app.simplewallet.core.Recurring, p: Palette): androidx.compose.ui.graphics.Color =
    recCategory(d, r)?.let { p.cat(it.color) } ?: androidx.compose.ui.graphics.Color(r.color)

/**
 * The category a recurring payment gets from the form: picked ("" = none), else guessed from its name.
 * Money coming in always has one (Salary when nothing fits).
 */
internal fun recurringCategory(d: WalletData, income: Boolean, name: String, picked: String?): String? {
    if (income) {
        MoneyIn.valid(d, picked)?.let { return it }
        return MoneyIn.guess(d, name)?.categoryId ?: MoneyIn.incomeCats(d).firstOrNull()?.id ?: MoneyIn.SALARY
    }
    if (picked != null) return picked.takeIf { id -> d.categories.any { it.id == id && !it.isIncome } }
    return Recognition.guess(name, d.learned, d.categories.filter { !it.isIncome }.map { it.id }.toSet(), Recognition.peopleOf(d))?.categoryId
}

/** Category row of the recurring form: guessed from the name until one is picked. Payments can have none. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecurringCategoryRow(d: WalletData, income: Boolean, name: String, picked: String?, onPick: (String?) -> Unit) {
    val p = P
    val now = recurringCategory(d, income, name, picked)
    val guessed = picked == null && name.isNotBlank() && now != null
    EvenText(if (guessed) tr("Category · guessed from the name") else tr("Category"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val cats = if (income) MoneyIn.incomeCats(d) + MoneyIn.otherCats(d) else d.categories.filter { !it.isIncome }
        cats.forEach { c -> Pill(c.name, now == c.id, c.icon, catColor(d, c) ?: if (now == c.id) p.cat(c.color) else null) { onPick(c.id) } }
        if (!income) Pill(tr("None"), now == null) { onPick("") }
    }
}
