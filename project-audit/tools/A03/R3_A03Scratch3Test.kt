package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** A03 round 3, batch 3: quick re-runs of round-2 budget findings against today's code. Failing = still open. */
class R3_A03Scratch3Test {
    private val day = LocalDate.of(2026, 12, 10)
    private val dec = YearMonth.of(2026, 12)

    private fun setUp(): WalletData = Ops.finishSetup(
        WalletData.fresh(day),
        listOf(
            Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000),
            Ops.SetupAccount("Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, 820_000)
        ),
        LimitMode.SPEND, 100_000
    )

    // LOG-12: total spent vs category bars.
    @Test fun spentTotalMatchesCategoryBars() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 30_000, "Lidl", giro, day, categoryId = "groc")).first
        d = Ops.addTx(d, Tx(0, TxKind.IN, 8_000, "Refund restaurant (Nov)", giro, day, categoryId = "eat")).first
        val st = Ledger(d, day).monthStats(dec)
        assertEquals(st.spentCents, st.byCategory.sumOf { it.spentCents })
    }

    // LOG-8: "count recurring in limit" counts a savings plan from a locked account and friends' shares.
    @Test fun countRecurringInLimitUsesYourPartOnly() {
        var d = setUp()
        val giro = d.accounts[0].id
        val tg = d.accounts[1].id
        d = d.copy(settings = d.settings.copy(limitCountsRecurring = true))
        d = Ops.addRecurring(d, Recurring("", "ETF plan", 20_000, 1, RepeatUnit.MONTH, day.plusDays(5), tg, 0))
        d = Ops.addRecurring(d, Recurring("", "Netflix", 1_800, 1, RepeatUnit.MONTH, day.plusDays(5), giro, 0, shares = listOf(Share("Lena", 1_200))))
        val st = Ledger(d, day).monthStats(dec)
        assertEquals(600L, st.countedCents)
    }

    // LOG-15: expected money with a date is missing from Budget's money still coming.
    @Test fun datedExpectedMoneyShowsAsComing() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.addOwed(d, "Tax refund", 40_000, giro, "", day, expected = day.plusDays(10))
        assertEquals(1, Ledger(d, day).moneyInItems(dec).count { !it.done })
    }
}
