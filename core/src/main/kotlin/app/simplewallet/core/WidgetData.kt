package app.simplewallet.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/** The numbers behind the extra home-screen widgets (13 Dec picks): category ring, week ring, goals, currency, Coming up, cash. */
object WidgetData {
    /** The month's top spending categories, biggest first (only ones with spending). */
    fun topCats(l: Ledger, m: YearMonth, n: Int = 3): List<Ledger.CatSpend> =
        l.monthStats(m).byCategory.filter { it.spentCents > 0 }.sortedByDescending { it.spentCents }.take(n)

    /** Everyday spending per day for the week of [today], first day as set in [Region.firstDay] (later days are 0), by [Ledger.spendIn]. */
    fun week(l: Ledger, today: LocalDate): List<Pair<LocalDate, Cents>> {
        val mon = Region.weekOf(today)
        return (0L..6L).map { i -> val day = mon.plusDays(i); day to l.spendIn(day, day).everyday }
    }

    /** The week of [today] as one number plus its bills (audit 4 pick 14C), the same as the week view. */
    fun weekTotal(l: Ledger, today: LocalDate): Ledger.SpendIn = Region.weekOf(today).let { l.spendIn(it, it.plusDays(6)) }

    /**
     * Quick log (14 Dec pick 6A): the spending categories you used most in the last 90 days, most first, topped up
     * with the first ones on + when there are fewer. Only categories shown on + when spending.
     */
    fun quickCats(l: Ledger, today: LocalDate, n: Int = 4): List<Category> {
        val shown = l.data.categories.filter { !it.isIncome && it.onSpent }
        val since = today.minusDays(90)
        val used = l.booked.filter { it.kind == TxKind.OUT && !it.date.isBefore(since) }
            .groupingBy { it.categoryId }.eachCount()
        val top = shown.filter { (used[it.id] ?: 0) > 0 }.sortedByDescending { used[it.id] ?: 0 }
        return (top + shown.filter { it !in top && it.id != "other" }).take(n)
    }

    /** A Quick log tile: a starred favourite (with its category) or a category alone. */
    data class QuickItem(val fav: Favourite?, val category: Category)

    /** Audit 4 pick 27A: starred favourites first, then the categories you use most. */
    fun quickItems(l: Ledger, today: LocalDate, n: Int = 4): List<QuickItem> {
        val d = l.data
        val other = d.categories.firstOrNull { it.id == "other" } ?: d.categories.firstOrNull { !it.isIncome }
        val favs = Favs.all(d).mapNotNull { v -> (d.categories.firstOrNull { it.id == v.categoryId } ?: other)?.let { QuickItem(v, it) } }.take(n)
        val cats = quickCats(l, today, n).map { QuickItem(null, it) }
        return (favs + cats).take(n)
    }

    /** Goals the widget can show: not finished, in the order of the Goals list. */
    fun openGoals(l: Ledger): List<Goal> = l.data.goals.filter { !it.done && it.targetCents > 0 && !Goals.doneThisMonth(l, it) }

    /** The goal the small goal widgets show: the first open one that isn't reached yet, else the first open one. */
    fun mainGoal(l: Ledger): Goal? = openGoals(l).let { gs -> gs.firstOrNull { !Goals.reached(l, it) } ?: gs.firstOrNull() }

    /**
     * The currency the currency widget converts to: the trip currency while travel mode is on, otherwise the first
     * currency with a saved rate. Null when there is none (the widget then says how to add one).
     */
    fun fxCode(l: Ledger): String? {
        val s = l.data.settings
        val main = s.currency
        if (s.travelMode) s.tripCurrency?.takeIf { it != main && l.rate(it) != null }?.let { return it }
        return s.rates.keys.firstOrNull { it != main && l.rate(it) != null }
    }

    /** The trip budget widget shows while travel mode is on with a trip budget. */
    fun tripBudgetShown(l: Ledger): Boolean = l.data.settings.travelMode && l.data.settings.tripBudgetOn && l.data.settings.travelBudgetCents > 0

    /** Payments still ahead (to pay, with a date), soonest first. */
    fun charges(l: Ledger, today: LocalDate): List<Upcoming> =
        Coming.filter(l.upcoming(Coming.until(today)), UpcomingFilter.PAY).filter { it.date != null }.sortedBy { it.date }

    /** What is still to pay this month, from [charges]; overdue payments count too. */
    fun chargesThisMonth(items: List<Upcoming>, today: LocalDate): Cents =
        items.filter { !it.date!!.isAfter(YearMonth.from(today).atEndOfMonth()) }.sumOf { it.cents }
}
