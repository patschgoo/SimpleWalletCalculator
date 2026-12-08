package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class IdeasTest {
    private val day = LocalDate.of(2026, 12, 7)

    private fun setUp(): WalletData = Ops.finishSetup(
        WalletData.fresh(day),
        listOf(
            Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000),
            Ops.SetupAccount("Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, 1_000_000)
        ),
        LimitMode.SPEND, 100_000
    )

    @Test fun partialPaybacksAddUp() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.lend(d, "Hans", 10_000, giro, day)
        val id = d.owed[0].id
        d = Ops.settleOwed(d, id, day, 3_000)
        var l = Ledger(d, day)
        assertFalse(d.owed[0].done)
        assertEquals(7_000L, l.owedLeft(d.owed[0]))
        assertEquals(7_000L, l.openOwedCents)
        assertEquals(293_000L, l.balance(giro))
        // The rest closes it.
        d = Ops.settleOwed(d, id, day)
        l = Ledger(d, day)
        assertTrue(d.owed[0].done)
        assertEquals(300_000L, l.balance(giro))
        assertEquals(0L, l.openOwedCents)
        // Deleting one payback reopens it with that amount left.
        d = Ops.deleteTx(d, d.txs.last().id)
        assertFalse(d.owed[0].done)
        assertEquals(7_000L, Ledger(d, day).owedLeft(d.owed[0]))
        // A payback above what is left is capped.
        d = Ops.settleOwed(d, id, day, 50_000)
        assertEquals(300_000L, Ledger(d, day).balance(giro))
    }

    @Test fun tripBudgetCountsSpendingSinceStart() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 5_000, "Lidl", giro, day.minusDays(1))).first
        d = Ops.setTravel(d, true, day, 80_000).first
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 30_000, "Hotel", giro, day)).first
        val l = Ledger(d, day)
        assertEquals(30_000L, l.tripSpent)
        assertEquals(50_000L, l.tripLeft)
        val back = WalletJson.read(WalletJson.write(d), day)
        assertEquals(80_000L, back.settings.travelBudgetCents)
        assertEquals(day, back.settings.travelStartDate)
        d = Ops.setTravel(d, false, day).first
        assertEquals(0L, Ledger(d, day).tripSpent)
    }

    @Test fun tripBudgetInTripCurrency() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = d.copy(settings = d.settings.copy(rates = mapOf("JPY" to 174.31), tripCurrency = "JPY", tripBudgetOn = true))
        d = Ops.setTravel(d, true, day, 20_000_000).first // ¥200,000
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 5_000, "Ramen", giro, day, fx = Fx("JPY", 871_550, 174.31))).first
        val l = Ledger(d, day)
        assertEquals(871_550L, l.tripSpentNative)
        assertEquals(20_000_000L - 871_550L, l.tripLeftNative)
        assertTrue(WalletJson.read(WalletJson.write(d), day).settings.tripBudgetOn)
    }
}
