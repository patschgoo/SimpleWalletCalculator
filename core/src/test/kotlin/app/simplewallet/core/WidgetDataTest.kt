package app.simplewallet.core

import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetDataTest {
    private val today = LocalDate.of(2026, 12, 16) // a Wednesday

    private fun data(vararg txs: Tx, goals: List<Goal> = emptyList(), settings: Settings = Settings(setupDone = true)): WalletData {
        val base = WalletData.fresh(LocalDate.of(2026, 1, 1))
        return base.copy(txs = txs.toList(), goals = goals, settings = settings.copy(currency = base.settings.currency.takeIf { settings.rates.isEmpty() } ?: settings.currency))
    }

    private fun out(id: Long, cents: Long, date: LocalDate, cat: String) =
        Tx(id = id, kind = TxKind.OUT, amountCents = cents, title = "x", accountId = "cash1", date = date, categoryId = cat)

    @Test fun weekStartsMondayAndSumsSpending() {
        val d = data(out(1, 500, today, "groceries"), out(2, 250, today, "groceries"), out(3, 900, today.minusDays(2), "fuel"),
            out(4, 100, today.minusDays(3), "fuel"))
        val w = WidgetData.week(Ledger(d, today), today)
        assertEquals(7, w.size)
        assertEquals(LocalDate.of(2026, 12, 14), w[0].first)
        assertEquals(900L, w[0].second)
        assertEquals(750L, w[2].second)
        assertEquals(0L, w[6].second)
    }

    @Test fun topCatsBiggestFirst() {
        val d = data(out(1, 500, today, "groceries"), out(2, 900, today, "fuel"))
        val ids = d.categories.map { it.id }
        val top = WidgetData.topCats(Ledger(d.copy(txs = d.txs.filter { it.categoryId in ids }), today), YearMonth.from(today))
        assertEquals(top.map { it.spentCents }, top.map { it.spentCents }.sortedDescending())
    }

    @Test fun noRateNoCurrency() {
        assertNull(WidgetData.fxCode(Ledger(data(), today)))
        val s = Settings(setupDone = true, currency = "EUR", rates = mapOf("USD" to 1.08))
        assertEquals("USD", WidgetData.fxCode(Ledger(data(settings = s), today)))
    }

    @Test fun mainGoalSkipsDone() {
        val g1 = Goal("a", "Done one", 1000, done = true)
        val g2 = Goal("b", "Bike", 50000)
        assertEquals("b", WidgetData.mainGoal(Ledger(data(goals = listOf(g1, g2)), today))?.id)
    }
}
