package app.simplewallet.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.simplewallet.core.Cats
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
internal fun MoneyInChips(d: WalletData, cats: List<Category>, picked: String, hint: String?, off: List<Category> = emptyList(), onPick: (String) -> Unit) {
    val p = P
    if (hint != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        LineIcon("sparkle", p.acc, 11.dp)
        EvenText(hint, color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
    // Two groups (pick 3A): money that comes in, and money back that lowers a spending category.
    val isIn = { c: Category -> c.isIncome || c.id in MoneyIn.IN_SPENDING }
    val back = cats.filter { !isIn(it) }
    if (back.isEmpty()) { CatPills(d, cats, off, picked, onPick); return }
    androidx.compose.material3.Text("↓ " + tr("Money in"), color = p.pos, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
    CatPills(d, cats.filter(isIn), emptyList(), picked, onPick)
    androidx.compose.material3.Text("↩ " + tr("Money back · lowers spending"), color = p.pos, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
    CatPills(d, back, off, picked, onPick)
}

/**
 * Category chips: the switched-on ones, then "More…" with the switched-off ones (Settings › Categories).
 * Picking an off one uses it for this entry only; it stays off. [extra] adds chips after the on ones ("None").
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CatPills(d: WalletData, on: List<Category>, off: List<Category>, picked: String?, onPick: (String) -> Unit, extra: @Composable () -> Unit = {}) {
    val p = P
    var more by remember { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        on.forEach { c -> Pill(c.name, c.id == picked, catIcon(c), catColor(d, c) ?: if (c.id == picked) p.cat(c.color) else null) { onPick(c.id) } }
        extra()
        if (off.isNotEmpty()) Pill(if (more) tr("Show less") else tr("More… (%1\$s off)", off.size.toString()), false, if (more) "up" else "down") { more = !more }
    }
    if (more && off.isNotEmpty()) {
        EvenText(tr("Switched off · picking one uses it just for this"), color = p.muted, fontSize = 12.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            off.forEach { c -> Pill(c.name, c.id == picked, catIcon(c), if (c.id == picked) p.cat(c.color) else null) { onPick(c.id); more = false } }
        }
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
    return Recognition.guess(name, d.learned, Cats.guessIds(d, received = false), Recognition.peopleOf(d))?.categoryId
}

/** Category row of the recurring form: guessed from the name until one is picked. Payments can have none. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecurringCategoryRow(d: WalletData, income: Boolean, name: String, picked: String?, onPick: (String?) -> Unit) {
    val p = P
    val now = recurringCategory(d, income, name, picked)
    val guessed = picked == null && name.isNotBlank() && now != null
    EvenText(if (guessed) tr("Category · guessed from the name") else tr("Category"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    val on = if (income) Cats.received(d, now).filter { it.isIncome } else Cats.spent(d, now)
    val off = if (income) Cats.receivedOff(d, now).filter { it.isIncome } else Cats.spentOff(d, now)
    CatPills(d, on, off, now, { onPick(it) }) { if (!income) Pill(tr("None"), now == null) { onPick("") } }
}
