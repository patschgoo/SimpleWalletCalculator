package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Full review 2 (9 Dec 2026): each test states the correct behaviour. */
class Review2Test {
    private val day = LocalDate.of(2026, 12, 8)

    // B1: a paycheck tagged with the old main currency after a switch is converted, and its account keeps the exact euros.
    @Test fun incomeAfterMainSwitchIsConverted() {
        var d = WalletData.fresh(day)
        d = d.copy(settings = d.settings.copy(rates = mapOf("USD" to 1.08)))
        d = Ops.addRecurring(d, Recurring("r1", "Lohn", 300_000, 1, RepeatUnit.MONTH, day.plusDays(1), "k1", 0xFF000000, income = true))
        d = Ops.switchMainCurrency(d, "USD")
        d = Ops.processRecurring(d, day.plusDays(1))
        val t = d.txs.single { it.sourceId == "r1" }
        assertEquals(324_000L, t.amountCents)
        assertEquals(300_000L, t.fx?.cents)
    }

    // B4: undo on a finished item removes only the last payment.
    @Test fun undoKeepsEarlierPartPayments() {
        var d = WalletData.fresh(day)
        d = Ops.setBalance(d, "k1", 100_000, day)
        d = Ops.lend(d, "Anna", 10_000, "k1", day)
        val id = d.owed.single().id
        d = Ops.settleOwed(d, id, day, 4_000)
        d = Ops.settleOwed(d, id, day.plusDays(1))
        assertTrue(d.owed.single().done)
        d = Ops.unsettleOwed(d, id)
        assertEquals(6_000L, Ledger(d, day.plusDays(1)).owedLeft(d.owed.single()))
    }

    // B5: a "This month" backup doesn't take this month's paybacks off twice.
    @Test fun thisMonthBackupCountsPaybacksOnce() {
        var d = WalletData.fresh(day)
        d = Ops.setBalance(d, "k1", 100_000, day.minusMonths(1))
        d = Ops.lend(d, "Anna", 10_000, "k1", day.minusMonths(1))
        val id = d.owed.single().id
        d = Ops.settleOwed(d, id, day.withDayOfMonth(3), 3_000)
        val b = Backup.withoutHistory(d, day, keepMonth = true)
        assertEquals(7_000L, Ledger(b, day).owedLeft(b.owed.single()))
    }

    // B8: a refund expected later goes back to its category when it arrives.
    @Test fun laterRefundKeepsCategory() {
        var d = WalletData.fresh(day)
        val cat = d.categories.first { !it.isIncome && it.id != "other" }.id
        d = Ops.addOwed(d, "Zalando", 2_000, "k1", "", day, day.plusDays(3), refundCat = cat)
        d = WalletJson.read(WalletJson.write(d), day)
        d = Ops.settleOwed(d, d.owed.single().id, day.plusDays(3))
        assertEquals(cat, d.txs.last().categoryId)
    }

    // B11: deleting a category moves planned purchases to Other.
    @Test fun deleteCategoryMovesPlanned() {
        var d = WalletData.fresh(day)
        val cat = d.categories.first { !it.isIncome && it.id != "other" }.id
        d = Ops.addPlanned(d, "Schuhe", 8_000, "k1", day.plusDays(5), cat)
        d = Ops.deleteCategory(d, cat)
        assertEquals("other", d.planned.single().categoryId)
    }
}
