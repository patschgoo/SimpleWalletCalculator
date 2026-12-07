package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class KeepModeTest {
    private val day = LocalDate.of(2026, 12, 7)

    private fun setUp(): WalletData = Ops.finishSetup(
        WalletData.fresh(day),
        listOf(
            Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000),
            Ops.SetupAccount("Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, 1_000_000),
            Ops.SetupAccount("  ", AccountKind.CASH, SavingsMode.PART, 5_000)
        ),
        LimitMode.KEEP, 1_200_000
    )

    @Test fun setupReplacesAccounts() {
        assertFalse(WalletData.fresh(day).settings.setupDone)
        val d = setUp()
        assertTrue(d.settings.setupDone)
        assertEquals(listOf("Giro", "Tagesgeld"), d.accounts.map { it.name })
        assertEquals(d.accounts[0].id, d.settings.defaultAccountId)
        assertEquals(1_300_000L, Ledger(d, day).total)
        val back = WalletJson.read(WalletJson.write(d), day)
        assertEquals(LimitMode.KEEP, back.settings.limitMode)
        assertEquals(1_200_000L, back.settings.keepCents)
        assertTrue(back.settings.setupDone)
    }

    @Test fun keepModeLimitIsWhatIsAboveTheFloor() {
        var d = setUp()
        val giro = d.accounts[0].id
        val m = YearMonth.from(day)
        assertEquals(100_000L, Ledger(d, day).monthStats(m).limitCents)
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 30_000, "Lidl", giro, day)).first
        val st = Ledger(d, day).monthStats(m)
        assertEquals(30_000L, st.spentCents)
        assertEquals(70_000L, st.leftCents)
        // A recurring payment later this month is held back.
        d = Ops.addRecurring(d, Recurring("", "Insurance", 20_000, 1, RepeatUnit.MONTH, day.plusDays(10), giro, 0))
        assertEquals(50_000L, Ledger(d, day).monthStats(m).leftCents)
        // Spending past the floor is over budget.
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 60_000, "TV", giro, day)).first
        assertTrue(Ledger(d, day).monthStats(m).over)
    }

    @Test fun pastMonthUsesItsEndBalance() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 10_000, "Aldi", giro, day.minusMonths(1))).first
        d = Ops.addTx(d, Tx(0, TxKind.IN, 50_000, "Lohn", giro, day)).first
        val nov = Ledger(d, day).monthStats(YearMonth.from(day.minusMonths(1)))
        assertEquals(10_000L + 90_000L, nov.limitCents)
    }
}
