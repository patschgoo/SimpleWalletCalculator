package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** Audit round 4 pick 14C: one "this week" number everywhere, bills on their own line. */
class Audit4WeekTest {
    @Test fun weekViewWidgetAndVsLastWeekAgree() {
        val today = LocalDate.of(2026, 12, 18) // Friday
        val mon = LocalDate.of(2026, 12, 14)
        var d = WalletData.fresh(today)
        val shop = d.categories.first { !it.isIncome && it.id != "other" }.id
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 5_000, "Lidl", "k1", mon, shop)).first
        d = Ops.addTx(d, Tx(0, TxKind.BILL, 90_000, "Rent", "k1", mon.plusDays(2), "home")).first
        d = Ops.addTx(d, Tx(0, TxKind.IN, 2_000, "Refund: jacket", "k1", today, shop)).first
        val l = Ledger(d, today)
        val sp = l.spendIn(mon, mon.plusDays(6))
        assertEquals(3_000L, sp.everyday)
        assertEquals(90_000L, sp.bills)
        assertEquals(listOf("Rent"), sp.billNames)
        assertEquals(sp, WidgetData.weekTotal(l, today))
        assertEquals(5_000L, WidgetData.week(l, today).sumOf { it.second }) // bars: Monday 50 €, the refund day shows 0
        val (tot, sp2) = MoneyCalendar(l).weekTotal(mon)
        assertEquals(3_000L, tot.spent)
        assertEquals(0L, tot.received)
        assertEquals(sp, sp2)
        assertEquals(3_000L, MoneyCalendar(l).vsLastWeek(mon))
    }
}
