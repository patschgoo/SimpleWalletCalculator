package app.simplewallet.core

import java.time.LocalDate
import java.time.YearMonth

/** What the home-screen widget shows: "Left to spend in December · 412 € · 12 days" (the same numbers as Home). */
object HomeWidget {
    data class Info(
        val month: YearMonth,
        /** What is left of the month's limit; negative when over. */
        val leftCents: Cents,
        val over: Boolean,
        /** False when there is no limit (or nothing above what you keep). */
        val limitSet: Boolean,
        /** Days left in the month, today included. */
        val daysLeft: Int,
        /** The month's limit and what came off it so far (the month bar). */
        val limitCents: Cents = 0,
        val countedCents: Cents = 0,
        /** "≈ 21 € a day": what is left shared over the days left (0 when nothing is left). */
        val perDayCents: Cents = 0,
        /** How far through the month today is, 0..1 (the tick on the month bar). */
        val timeFraction: Float = 0f,
        /** Saved out of the month's free money ("Keep at least"): its own part of the bar (28 Dec pick 6A). */
        val savedCents: Cents = 0
    ) {
        private val whole: Cents get() = limitCents + savedCents
        /** How much of the bar is saved money, 0..1. */
        val savedFraction: Float get() = if (whole <= 0) 0f else (savedCents.toFloat() / whole).coerceIn(0f, 1f)
        /** How much of the bar is spent, 0..1 (1 when over). */
        val usedFraction: Float get() = if (over) 1f else if (whole <= 0) 0f else (countedCents.toFloat() / whole).coerceIn(0f, 1f)
    }

    fun info(l: Ledger, today: LocalDate): Info {
        val m = l.period.monthOf(today)
        val st = if (m == l.curMonth) l.barStats else l.monthStats(m)
        val limitSet = st.limitCents > 0 || (st.countedCents > 0 || st.over) && (l.data.settings.limitMode == LimitMode.KEEP || l.data.settings.travelMode) || m == l.curMonth && Fresh.of(l) != null
        val daysLeft = (l.period.end(m).toEpochDay() - today.toEpochDay() + 1).toInt()
        return Info(m, st.leftCents, st.over, limitSet, daysLeft, st.limitCents, st.countedCents,
            if (st.leftCents > 0) st.leftCents / daysLeft else 0, mark(st, l.barTime(today, 0.5f)) * (if (st.wholeCents > 0) st.limitCents.toFloat() / st.wholeCents else 1f), st.asideCents)
    }

    /** The tick on the month bar: bills are set aside first, the days only spread the everyday part (like Home). */
    private fun mark(st: Ledger.MonthStats, days: Float): Float =
        if (st.limitCents <= 0) days else ((st.countedRecurringCents + st.everydayLimitCents * days) / st.limitCents).coerceIn(0f, 1f)

    /** "Log cash" (app shortcut): the default account when it is cash, otherwise the first cash account still in use. */
    fun cashAccountId(d: WalletData): String? {
        val open = d.accounts.filter { it.kind == AccountKind.CASH && !it.archived }
        return open.firstOrNull { it.id == d.settings.defaultAccountId }?.id ?: open.firstOrNull()?.id
    }
}
