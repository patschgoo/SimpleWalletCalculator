package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class CashTest {
    private val day = LocalDate.of(2026, 12, 8)

    @Test fun countsSetBalanceAndSavedPart() {
        var d = Ops.finishSetup(WalletData.fresh(day), listOf(
            Ops.SetupAccount("Konto", AccountKind.BANK, SavingsMode.PART, 100_000),
            Ops.SetupAccount("Cash", AccountKind.CASH, SavingsMode.PART, 7_000)
        ), LimitMode.SPEND, 50_000)
        val cash = d.accounts[1].id
        d = Cash.setCounts(d, cash, mapOf(2000 to 2, 500 to 1, 200 to 3), mapOf(5000 to 2), day)
        var l = Ledger(d, day)
        assertEquals(15_100L, l.balance(cash))
        assertEquals(10_000L, l.savingsOf(cash))
        assertEquals(5_100L, l.free(cash))
        // Moving one 20\u00A0€ bill to savings changes the saved part, not the balance.
        d = Cash.move(d, cash, mapOf(2000 to 1, 1000 to 3), true, day)
        l = Ledger(d, day)
        assertEquals(15_100L, l.balance(cash))
        assertEquals(12_000L, l.savingsOf(cash))
        assertEquals(mapOf(2000 to 1, 500 to 1, 200 to 3), d.accounts[1].cashSpend)
        val back = WalletJson.read(WalletJson.write(d), day).accounts[1]
        assertEquals(d.accounts[1].cashSaved, back.cashSaved)
        // Taking out again.
        d = Cash.move(d, cash, mapOf(5000 to 1), false, day)
        assertEquals(7_000L, Ledger(d, day).savingsOf(cash))
    }
}
