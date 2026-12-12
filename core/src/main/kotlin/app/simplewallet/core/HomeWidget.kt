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
        val daysLeft: Int
    )

    fun info(l: Ledger, today: LocalDate): Info {
        val m = YearMonth.from(today)
        val st = l.monthStats(m)
        val limitSet = st.limitCents > 0 || st.countedCents > 0 && l.data.settings.limitMode == LimitMode.KEEP
        return Info(m, st.leftCents, st.over, limitSet, m.lengthOfMonth() - today.dayOfMonth + 1)
    }

    /** "Log cash" (app shortcut): the default account when it is cash, otherwise the first cash account still in use. */
    fun cashAccountId(d: WalletData): String? {
        val open = d.accounts.filter { it.kind == AccountKind.CASH && !it.archived }
        return open.firstOrNull { it.id == d.settings.defaultAccountId }?.id ?: open.firstOrNull()?.id
    }
}
