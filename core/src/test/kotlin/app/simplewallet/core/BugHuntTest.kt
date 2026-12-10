package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class BugHuntTest {
    private val day = LocalDate.of(2026, 12, 7)
    private val ids = Defaults.categories.filter { it.onSpent && !it.isIncome }.map { it.id }.toSet()

    private fun setUp(mode: LimitMode = LimitMode.KEEP): WalletData = Ops.finishSetup(
        WalletData.fresh(day),
        listOf(
            Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000),
            Ops.SetupAccount("Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, 1_000_000)
        ),
        mode, 200_000
    )

    @Test fun deletingIncomeRemovesItsSavingsPart() {
        var d = setUp()
        val (giro, tg) = d.accounts[0].id to d.accounts[1].id
        d = Ops.receive(d, Tx(0, TxKind.IN, 100_000, "Lohn", giro, day), 20_000, tg)
        assertEquals(2, d.txs.size)
        d = Ops.deleteTx(d, d.txs.first { it.kind == TxKind.IN }.id)
        assertTrue(d.txs.isEmpty())
        assertEquals(1_000_000L, Ledger(d, day).balance(tg))
    }

    @Test fun lockedRecurringDoesNotEatSpendable() {
        var d = setUp()
        val tg = d.accounts[1].id
        val before = Ledger(d, day).stillDueThisMonth()
        d = Ops.addRecurring(d, Recurring("", "Sparplan", 10_000, 1, RepeatUnit.MONTH, day.plusDays(5), tg, 0))
        assertEquals(before, Ledger(d, day).stillDueThisMonth())
    }

    @Test fun missedCardPayDayIsCaughtUp() {
        var d = setUp()
        d = Ops.addAccount(d, "Card", AccountKind.CARD, SavingsMode.NONE)
        val card = d.accounts.last().id
        d = Ops.setPayDay(d, card, 15, LocalDate.of(2026, 10, 1))
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 5_000, "Shop", card, LocalDate.of(2026, 10, 2))).first
        d = Ops.processCards(d, LocalDate.of(2026, 10, 20))
        assertEquals(0L, Ledger(d, day).balance(card))
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 7_000, "Shop", card, LocalDate.of(2026, 10, 25))).first
        // App opened again only on 3 Dec: November's pay day (15th) was missed.
        d = Ops.processCards(d, LocalDate.of(2026, 12, 3))
        assertEquals(0L, Ledger(d, day).balance(card))
        assertEquals(LocalDate.of(2026, 11, 15), d.txs.last().date)
    }

    @Test fun savingsTargetOfIncomeBlocksDelete() {
        var d = setUp()
        d = Ops.addAccount(d, "Extra", AccountKind.BANK, SavingsMode.WHOLE)
        val extra = d.accounts.last().id
        assertTrue(Ops.canDeleteAccount(d, extra))
        d = Ops.addRecurring(d, Recurring("", "Lohn", 100_000, 1, RepeatUnit.MONTH, day.plusDays(5), d.accounts[0].id, 0, income = true, saveCents = 10_000, saveTo = extra))
        assertFalse(Ops.canDeleteAccount(d, extra))
    }

    @Test fun plannedPurchaseWithCategoryIsSpending() {
        var d = setUp(LimitMode.SPEND)
        d = Ops.addPlanned(d, "TV", 50_000, d.accounts[0].id, day, "shop")
        d = Ops.payPlanned(d, d.planned[0].id, day)
        assertEquals(50_000L, Ledger(d, day).monthStats(YearMonth.from(day)).spentCents)
        d = Ops.unpayPlanned(d, d.planned[0].id)
        assertTrue(d.txs.isEmpty())
        assertEquals(d.planned[0].categoryId, WalletJson.read(WalletJson.write(d), day).planned[0].categoryId)
    }

    @Test fun futureLendIsNotOwedYet() {
        var d = setUp()
        d = Ops.lend(d, "Hans", 5_000, d.accounts[0].id, day.plusDays(3))
        assertEquals(0L, Ledger(d, day).openOwedCents)
        assertEquals(5_000L, Ledger(d, day.plusDays(3)).openOwedCents)
    }

    @Test fun wrapUpIsDatedTodayAndOnlyInSpendMode() {
        var d = setUp(LimitMode.KEEP).copy(lastSeenMonth = "2026-11")
        assertEquals(0L, Ops.pendingWrapUp(d, day)!!.canPutAside)
        d = setUp(LimitMode.SPEND).let { it.copy(lastSeenMonth = "2026-11", settings = it.settings.copy(monthlyLimitCents = 50_000)) }
        val w = Ops.pendingWrapUp(d, day)!!
        assertTrue(w.canPutAside > 0)
        d = Ops.applyWrapUp(d, w, day)
        assertEquals(day, d.txs.last().date)
    }

    @Test fun recognitionFixes() {
        fun g(t: String) = Recognition.builtIn(t, ids)?.categoryId
        assertEquals("groc", g("PayPal Lidl"))
        assertEquals("shop", g("paypal"))
        assertNull(g("hemd"))
        assertNull(g("Apple"))
        assertEquals("clothes", g("H&M"))
        assertNull(g("Tom&Mia"))
    }

    @Test fun parseRejectsDoubleMinus() {
        assertNull(Money.parse("--5"))
        assertEquals(-500L, Money.parse("-5"))
    }

    @Test fun brokenDatesAndRepeatsAreSafe() {
        var d = setUp()
        d = Ops.addRecurring(d, Recurring("", "X", 1_000, 999_999, RepeatUnit.MONTH, day.plusDays(5), d.accounts[0].id, 0))
        val back = WalletJson.read(WalletJson.write(d), day)
        assertEquals(1200, back.recurring[0].every)
        val bad = WalletJson.write(Ops.addTx(d, Tx(0, TxKind.OUT, 100, "old", d.accounts[0].id, LocalDate.of(9999, 1, 1))).first)
        assertTrue(WalletJson.read(bad, day).txs.isEmpty())
    }
}
