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

/**
 * Received money's name picks its category, like spending: "Kirchensteuer" -> Tax back, "Lohn" -> Income,
 * "Pizza Lena" -> Eating out (money back), "Mama" -> Family & friends. A category picked by hand stays.
 */
internal fun guessReceived(d: WalletData, f: Form, text: String) {
    if (f.inCatTouched) return
    val g = if (d.settings.recognise) MoneyIn.guessReceived(d, text) else null
    f.guess = g
    f.setInCat(d, g?.categoryId ?: MoneyIn.SALARY)
}

/** Categories for received money as chips; the picked one is filled. */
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
        val cats = if (income) d.categories.filter { it.isIncome } else d.categories.filter { !it.isIncome }
        cats.forEach { c -> Pill(c.name, now == c.id, c.icon, catColor(d, c) ?: if (now == c.id) p.cat(c.color) else null) { onPick(c.id) } }
        if (!income) Pill(tr("None"), now == null) { onPick("") }
    }
}
