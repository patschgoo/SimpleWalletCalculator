package app.simplewallet.core

import java.time.LocalDate
import java.time.YearMonth

/**
 * Month and year review (Budget › Chart › Month review / Year review, 13 Dec picks 4C, 5B, 6B): the facts the
 * tap-through cards show. Worked out on the phone from the entries; nothing leaves it.
 */
object Review {
    /** A category's spending, and its change against the usual (null = nothing to compare with). */
    data class Cat(val category: Category, val cents: Cents, val changePct: Int?)

    data class Buy(val title: String, val cents: Cents, val date: LocalDate, val categoryId: String?)

    /** Money set aside for a goal in the period (net), and how far the goal is now (0..100, null = no target). */
    data class GoalMove(val goal: Goal, val cents: Cents, val pct: Int?)

    data class Month(
        val month: YearMonth,
        val inCents: Cents,
        val outCents: Cents,
        val recurringCents: Cents,
        val entries: Int,
        /** Biggest first, with the change against the average of the 3 months before. */
        val top: List<Cat>,
        val biggest: Buy?,
        val goals: List<GoalMove>,
        val limitCents: Cents,
        val countedCents: Cents,
        /** The month still runs: everything is "so far", compared with the other months up to the same day. */
        val soFar: Boolean = false
    ) {
        val keptCents: Cents get() = inCents - outCents
        val empty: Boolean get() = entries == 0 && outCents == 0L && inCents == 0L
    }

    data class Year(
        val year: Int,
        val inCents: Cents,
        val outCents: Cents,
        /** What went out in each month (index 0 = January); months after the last one counted are null. */
        val outByMonth: List<Cents?>,
        /** All your money at the end of each month so far (index 0 = January), as Money › Net worth counts it. */
        val worthByMonth: List<Cents?>,
        val worthStart: Cents,
        val top: List<Cat>,
        val biggest: Buy?,
        /** Months with a limit, and how many of them stayed under it. */
        val limitMonths: Int,
        val underMonths: Int,
        /** Goals finished or reached, with money set aside in this year. */
        val reached: List<Goal>,
        val goals: List<GoalMove>
    ) {
        val keptCents: Cents get() = inCents - outCents
        val worthEnd: Cents get() = worthByMonth.lastOrNull { it != null } ?: worthStart
        val grewCents: Cents get() = worthEnd - worthStart
        /** The month (1..12) that cost the most, or null. */
        val dearestMonth: Int? get() = outByMonth.withIndex().filter { (it.value ?: 0) > 0 }.maxByOrNull { it.value!! }?.index?.plus(1)
        val empty: Boolean get() = inCents == 0L && outCents == 0L
    }

    private fun outOf(st: Ledger.MonthStats) = st.spentCents + st.recurringCents

    /** The usual spending of each category: the average of the [n] months before [m]. */
    private fun usual(l: Ledger, m: YearMonth, n: Int = 3): Map<String, Cents>? {
        val months = (1..n).map { m.minusMonths(it.toLong()) }.filter { l.monthStats(it).let { st -> st.txCount > 0 } }
        if (months.isEmpty()) return null
        val sum = HashMap<String, Cents>()
        months.forEach { pm -> byTheDay(l, m, pm).byCategory.forEach { sum[it.category.id] = (sum[it.category.id] ?: 0) + it.spentCents } }
        return sum.mapValues { it.value / months.size }
    }

    /** Month [pm] up to the same day the running month [m] is at now (a month that is over: all of it). */
    fun byTheDay(l: Ledger, m: YearMonth, pm: YearMonth): Ledger.MonthStats {
        if (m != l.curMonth) return l.monthStats(pm)
        val day = l.today.toEpochDay() - l.period.start(m).toEpochDay()
        val upTo = minOf(l.period.start(pm).plusDays(day), l.period.end(pm))
        return Ledger(l.data, upTo).monthStats(pm)
    }

    private fun pct(now: Cents, was: Cents?): Int? = if (was == null || was <= 0) null else Math.round((now - was) * 100.0 / was).toInt()

    private fun biggest(l: Ledger, from: LocalDate, to: LocalDate): Buy? =
        // Your own buys only (audit RED-103): the partner's entries aren't "your biggest buy".
        l.booked.filter { it.kind == TxKind.OUT && !it.date.isBefore(from) && !it.date.isAfter(to) && !Partner.isPartners(l.data, it) && !l.outside(it) }
            .maxByOrNull { it.myCents }?.let { Buy(it.title, it.myCents, it.date, it.categoryId) }

    private fun goalMoves(l: Ledger, from: LocalDate, to: LocalDate): List<GoalMove> =
        l.booked.filter { it.kind == TxKind.GOAL && !it.date.isBefore(from) && !it.date.isAfter(to) }
            .groupBy { it.sourceId }.mapNotNull { (id, ts) ->
                val g = l.data.goals.firstOrNull { it.id == id } ?: return@mapNotNull null
                val net = ts.sumOf { it.amountCents }
                if (net <= 0) null else GoalMove(g, net, if (g.targetCents > 0) (Goals.progress(l, g) * 100 / g.targetCents).toInt().coerceIn(0, 100) else null)
            }.sortedByDescending { it.cents }

    fun month(l: Ledger, m: YearMonth): Month {
        val st = l.monthStats(m)
        val usual = usual(l, m)
        val top = st.byCategory.filter { it.spentCents > 0 }.sortedByDescending { it.spentCents }
            .map { Cat(it.category, it.spentCents, if (usual == null) null else pct(it.spentCents, usual[it.category.id] ?: 0)) }
        return Month(
            m, st.moneyInCents, outOf(st), st.recurringCents, st.txCount, top,
            // One window for everything (audit 4 pick 12B): the budget month.
            biggest(l, l.period.start(m), l.period.end(m)), goalMoves(l, l.period.start(m), l.period.end(m)),
            st.limitCents, st.countedCents, soFar = m == l.curMonth && l.today.isBefore(l.period.end(m))
        )
    }

    fun year(l: Ledger, y: Int): Year {
        val last = l.curMonth.let { if (it.year > y) YearMonth.of(y, 12) else it }
        val months = (1..12).map { YearMonth.of(y, it) }
        val stats = months.map { m -> if (m.year < last.year || m <= last) l.monthStats(m) else null }
        val counted = stats.filterNotNull()
        val byCat = HashMap<String, Pair<Category, Cents>>()
        counted.forEach { st -> st.byCategory.forEach { c -> byCat[c.category.id] = c.category to ((byCat[c.category.id]?.second ?: 0) + c.spentCents) } }
        // Against the year before (same months), when there is one.
        val prevByCat = HashMap<String, Cents>()
        val prevHas = months.any { m -> l.monthStats(m.minusYears(1)).txCount > 0 }
        if (prevHas) months.filterIndexed { i, _ -> stats[i] != null }.forEach { m ->
            l.monthStats(m.minusYears(1)).byCategory.forEach { prevByCat[it.category.id] = (prevByCat[it.category.id] ?: 0) + it.spentCents }
        }
        val top = byCat.values.filter { it.second > 0 }.sortedByDescending { it.second }
            .map { (c, v) -> Cat(c, v, if (prevHas) pct(v, prevByCat[c.id] ?: 0) else null) }
        val withLimit = counted.filter { it.limitCents > 0 && it.month < l.curMonth && it.txCount > 0 }
        val from = LocalDate.of(y, 1, 1)
        val to = minOf(LocalDate.of(y, 12, 31), l.today)
        val goals = goalMoves(l, from, to)
        return Year(
            y,
            counted.sumOf { it.moneyInCents },
            counted.sumOf { outOf(it) },
            stats.map { it?.let(::outOf) },
            months.mapIndexed { i, m -> if (stats[i] == null) null else l.totalOn(minOf(m.atEndOfMonth(), l.today)) },
            l.totalOn(from.minusDays(1)),
            top,
            biggest(l, from, to),
            withLimit.size,
            withLimit.count { !it.over },
            goals.map { it.goal }.filter { g -> !g.monthly && (g.done || Goals.reached(l, g)) },
            goals
        )
    }
}
