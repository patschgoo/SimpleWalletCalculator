package app.simplewallet.core

import java.time.LocalDate
import java.time.YearMonth

/**
 * Budget warnings (Settings › Reminders › Warn me about my budget): one note when this month's spending passes
 * 80 % and one at 100 % of the monthly limit, and the same for category limits when that is switched on.
 * Each threshold is sent once per month; [due] says which notes are newly due, given the marks already sent.
 *
 * Keep-at-least mode: the month's limit is what you spent plus what is still spendable above the amount you keep
 * (see [Ledger.monthStats]), so the percentages are of that. Travel mode has its own trip budget: no warnings then.
 */
object BudgetAlerts {
    /** One note. [categoryId] null: the monthly limit. [percent] is 80 or 100. */
    data class Alert(
        val key: String,
        val percent: Int,
        val categoryId: String?,
        val categoryName: String?,
        val month: YearMonth,
        val spentCents: Cents,
        val limitCents: Cents,
        /** Days left in the month, today included (like Home). */
        val daysLeft: Int,
        /** Bills of the month that are set aside first; [spentCents] and [limitCents] are then only everyday money. */
        val billsCents: Cents = 0
    ) {
        val leftCents: Cents get() = limitCents - spentCents
    }

    /** What to post, and every mark to remember (a jump straight past 100 % also marks 80 % as done). */
    data class Result(val alerts: List<Alert>, val marks: Set<String>)

    /** The thresholds chosen: 80, 100 or both. */
    fun thresholds(s: Settings): List<Int> = when (s.budgetWarnAt) { 80 -> listOf(80); 100 -> listOf(100); else -> listOf(80, 100) }

    fun key(m: YearMonth, categoryId: String?, percent: Int, from: FreshStart? = null): String = "$m|${categoryId?.let { "cat:$it" } ?: if (from == null) "limit" else "limit@${from.date}#${from.lastId}"}|$percent"

    /** Marks from earlier months are no longer needed. [month] is the budget month (audit ARC-001: else payday starts repeat the note). */
    fun prune(sent: Set<String>, today: LocalDate, month: YearMonth = YearMonth.from(today)): Set<String> = month.toString().let { m -> sent.filter { it.startsWith("$m|") }.toSet() }

    /** The notes that are newly due this month. At most one note per limit at a time (the highest threshold reached). */
    fun due(l: Ledger, today: LocalDate, sent: Set<String>): Result {
        val s = l.data.settings
        if (!s.budgetWarnOn || s.travelMode) return Result(emptyList(), emptySet())
        val m = l.period.monthOf(today)
        val daysLeft = (l.period.end(m).toEpochDay() - today.toEpochDay() + 1).toInt()
        val st = l.barStats
        val wanted = thresholds(s)
        // After a fresh start the bar warns again, about what was left then.
        val from = Fresh.of(l)
        val alerts = ArrayList<Alert>()
        val marks = HashSet<String>()
        fun check(categoryId: String?, name: String?, spent: Cents, limit: Cents, bills: Cents = 0) {
            // Over after a fresh start with nothing left of its bar, or below what you keep: still said.
            if (limit <= 0 && !(categoryId == null && (from != null || s.limitMode == LimitMode.KEEP) && spent > 0)) return
            val reached = wanted.filter { spent * 100 >= limit * it }
            if (reached.isEmpty()) return
            val fresh = reached.filter { key(m, categoryId, it, from) !in sent }
            if (fresh.isEmpty()) return
            reached.forEach { marks += key(m, categoryId, it, from) }
            val top = reached.max()
            // Only announce when the highest threshold reached is new (80 % after 100 % was already said is no news).
            if (top in fresh) alerts += Alert(key(m, categoryId, top, from), top, categoryId, name, m, spent, limit, daysLeft, bills)
        }
        // Rent can't set it off: the bills are set aside, and the note looks at the money you decide about each day.
        val bills = st.countedRecurringCents
        if (bills <= 0) check(null, null, st.countedCents, st.limitCents)
        else if (st.everydayLimitCents > 0) check(null, null, st.spentCents, st.everydayLimitCents, bills)
        // The bills alone use up the limit: any everyday spending is over it.
        else if (st.spentCents > 0 && st.limitCents > 0) check(null, null, st.countedCents, st.limitCents)
        if (s.budgetWarnCats) st.byCategory.forEach { c -> 
            // Like the monthly limit: the category's bills are set aside, the note looks at what you decide about.
            val own = c.limitCents - c.billsCents
            if (c.billsCents <= 0 || own <= 0 && c.spentCents > 0) check(c.category.id, c.category.name, c.countedCents, c.limitCents)
            else check(c.category.id, c.category.name, c.spentCents, own)
        }
        return Result(alerts, marks)
    }
}
