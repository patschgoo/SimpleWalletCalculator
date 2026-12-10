package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** Mockup 14 A (QA-1, PROD-2, INT-2): refunds on + "Received" are money back, and only income fills goals. */
class RefundReceivedTest {
    private val day = LocalDate.of(2026, 12, 8)

    private fun setUp(): WalletData = Ops.finishSetup(
        WalletData.fresh(day),
        listOf(
            Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000),
            Ops.SetupAccount("Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, 500_000)
        ),
        LimitMode.SPEND, 100_000
    )

    @Test fun refundWordsPickTheSpendingCategoryFromTheRestOfTheName() {
        val d = setUp()
        val zalando = MoneyIn.guessReceived(d, "Rückerstattung Zalando")!!
        assertTrue(zalando.refund)
        assertEquals("clothes", zalando.categoryId)
        assertTrue(MoneyIn.isBack(d, zalando.categoryId))
        val amazon = MoneyIn.guessReceived(d, "Amazon Rückerstattung")!!
        assertEquals("shop", amazon.categoryId)
        assertTrue(amazon.refund)
        assertEquals("travel", MoneyIn.guessReceived(d, "Storno Hotel")!!.categoryId)
        assertEquals("games", MoneyIn.guessReceived(d, "Refund Steam")!!.categoryId)
        // Nothing else in the name: Other, never Income.
        val krankenkasse = MoneyIn.guessReceived(d, "Erstattung Krankenkasse")!!
        assertEquals("other", krankenkasse.categoryId)
        assertTrue(krankenkasse.refund)
        assertEquals("other", MoneyIn.guessReceived(d, "Retoure")!!.categoryId)
    }

    @Test fun otherMoneyInAndLearnedPicksStillWin() {
        var d = setUp()
        // Tax back and deposit back are their own money-in categories.
        assertEquals("in_tax", MoneyIn.guessReceived(d, "Steuererstattung")!!.categoryId)
        assertEquals("in_dep", MoneyIn.guessReceived(d, "Pfand zurück")!!.categoryId)
        // A person paying back is Family & friends (money in), not a refund.
        val hans = MoneyIn.guessReceived(d, "Hans Rückzahlung")!!
        assertEquals(MoneyIn.FAMILY, hans.categoryId)
        assertFalse(hans.refund)
        // A pick by hand is remembered and wins.
        d = Ops.learn(d, "Rückerstattung Zalando", MoneyIn.SALARY)
        assertEquals(MoneyIn.SALARY, MoneyIn.guessReceived(d, "Rückerstattung Zalando")!!.categoryId)
        // Salary stays salary; "Gutschrift" alone is what banks call any money in.
        assertEquals(MoneyIn.SALARY, MoneyIn.guessReceived(setUp(), "Gutschrift Gehalt")!!.categoryId)
        assertEquals(null, MoneyIn.guessReceived(setUp(), "Gutschrift")?.takeIf { it.refund })
        assertEquals("shop", MoneyIn.guessReceived(setUp(), "Gutschrift Amazon")!!.categoryId)
    }

    @Test fun refundLowersSpendingAndFillsNoGoal() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Goals.add(d, "New laptop", 100_000, null, null, 0)
        d = Goals.setPayday(d, d.goals[0].id, 20_000, null, null)
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 2_999, "Zalando", giro, day, categoryId = "clothes")).first
        val g = MoneyIn.guessReceived(d, "Rückerstattung Zalando")!!
        d = Ops.receive(d, Tx(0, TxKind.IN, 2_999, "Rückerstattung Zalando", giro, day, categoryId = g.categoryId), 0, null)
        val (d2, msgs) = Goals.automatic(d, day)
        val l = Ledger(d2, day)
        assertEquals(0L, Goals.held(l, d2.goals[0]))
        assertTrue(msgs.none { it.startsWith("payday") })
        val m = l.monthStats(YearMonth.from(day))
        assertEquals(0L, m.spentCents)
        assertEquals(0L, m.incomeCents)
        // Real income still fills it.
        val d3 = Ops.addTx(d2, Tx(0, TxKind.IN, 200_000, "Lohn", giro, day, categoryId = MoneyIn.SALARY)).first
        assertEquals(20_000L, Goals.held(Ledger(Goals.automatic(d3, day).first, day), d3.goals[0]))
    }

    @Test fun onlyIncomeCategoriesAreIncomeForGoals() {
        val d = setUp()
        fun t(cat: String?) = Tx(1, TxKind.IN, 100, "x", "k1", day, categoryId = cat)
        assertTrue(Goals.isIncome(d, t(MoneyIn.SALARY)))
        assertTrue(Goals.isIncome(d, t("in_side")))
        assertTrue(Goals.isIncome(d, t(null)))
        assertFalse(Goals.isIncome(d, t("in_tax")))
        assertFalse(Goals.isIncome(d, t("in_gift")))
        assertFalse(Goals.isIncome(d, t("shop")))
        assertFalse(Goals.isIncome(d, t(MoneyIn.FAMILY)))
        assertFalse(Goals.isIncome(d, t("gone")))
    }

    @Test fun settleOwedGuessesLikeReceivedMoney() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.addOwed(d, "Hans", 5_000, giro, "", day)
        d = Ops.settleOwed(d, d.owed.single().id, day)
        assertEquals(MoneyIn.FAMILY, d.txs.last().categoryId)
        d = Ops.addOwed(d, "Rückerstattung Amazon", 3_000, giro, "", day)
        d = Ops.settleOwed(d, d.owed.last().id, day)
        assertEquals("shop", d.txs.last().categoryId)
    }

    @Test fun deletingACategoryKeepsAPendingRefundMoneyBack() {
        var d = setUp()
        val giro = d.accounts[0].id
        val (d1, cid) = Ops.addCategory(d, "Jackets", 0xFF000000, "shirt")
        d = Goals.add(d1, "New laptop", 100_000, null, null, 0)
        d = Goals.setPayday(d, d.goals[0].id, 5_000, null, null)
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 8_000, "Jacket", giro, day, categoryId = cid)).first
        d = Ops.addOwed(d, "Jacket return", 8_000, giro, "", day, day, refundCat = cid)
        d = Ops.deleteCategory(d, cid)
        assertEquals("other", d.owed.single().refundCat)
        d = Ops.settleOwed(d, d.owed.single().id, day)
        val (d2, msgs) = Goals.automatic(d, day)
        val l = Ledger(d2, day)
        assertTrue(l.isRefund(d2.txs.last { it.kind == TxKind.IN }))
        assertEquals(0L, l.monthStats(YearMonth.from(day)).spentCents)
        assertEquals(0L, l.monthStats(YearMonth.from(day)).incomeCents)
        assertTrue(msgs.none { it.startsWith("payday") })
        // A money-in category's expected money goes to Income, like its entries.
        val (d3, inId) = Ops.addCategory(d2, "Tips", 0xFF000000, "cash", moneyIn = true)
        val d4 = Ops.deleteCategory(Ops.addOwed(d3, "Tips", 1_000, giro, "", day, day, refundCat = inId), inId)
        assertEquals(MoneyIn.SALARY, d4.owed.last().refundCat)
    }
}

/** Mockup 13 A (PROD-8, RT-3): Correct balance asks what the difference was. */
class CorrectBalanceTest {
    private val day = LocalDate.of(2026, 12, 8)

    private fun setUp(): WalletData = Ops.finishSetup(
        WalletData.fresh(day),
        listOf(Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 100_000)),
        LimitMode.SPEND, 100_000
    )

    @Test fun gapIsBankMinusApp() {
        val d = setUp()
        val giro = d.accounts[0].id
        assertEquals(-4_620L, Ops.balanceGap(d, giro, 95_380))
        assertEquals(500L, Ops.balanceGap(d, giro, 100_500))
        assertEquals(null, Ops.balanceGap(d, "nope", 1))
    }

    @Test fun spentItCountsAgainstTheMonth() {
        var d = setUp()
        val giro = d.accounts[0].id
        val before = Ledger(d, day).monthStats(YearMonth.from(day))
        d = Ops.correctBalance(d, giro, 95_380, day, asEntry = true, categoryId = "groc")
        val l = Ledger(d, day)
        assertEquals(95_380L, l.balance(giro))
        val t = d.txs.last()
        assertEquals(TxKind.OUT, t.kind)
        assertEquals(4_620L, t.amountCents)
        assertEquals("groc", t.categoryId)
        assertEquals(Ops.UNLOGGED_OUT, t.title)
        val m = l.monthStats(YearMonth.from(day))
        assertEquals(before.spentCents + 4_620, m.spentCents)
        assertEquals(before.leftCents - 4_620, m.leftCents)
        // No or a wrong category: Other.
        val d2 = Ops.correctBalance(setUp(), giro, 95_380, day, asEntry = true, categoryId = MoneyIn.SALARY)
        assertEquals("other", d2.txs.last().categoryId)
    }

    @Test fun justCorrectItIsNeutral() {
        var d = setUp()
        val giro = d.accounts[0].id
        val before = Ledger(d, day).monthStats(YearMonth.from(day))
        d = Ops.correctBalance(d, giro, 95_380, day, asEntry = false, categoryId = "groc")
        assertEquals(TxKind.ADJ, d.txs.last().kind)
        assertEquals(95_380L, Ledger(d, day).balance(giro))
        assertEquals(before.spentCents, Ledger(d, day).monthStats(YearMonth.from(day)).spentCents)
        assertEquals(d, Ops.correctBalance(d, giro, 95_380, day, asEntry = true))
    }

    @Test fun gotMoneyIsMoneyIn() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.correctBalance(d, giro, 101_000, day, asEntry = true, categoryId = "in_gift")
        val t = d.txs.last()
        assertEquals(TxKind.IN, t.kind)
        assertEquals(1_000L, t.amountCents)
        assertEquals("in_gift", t.categoryId)
        assertEquals(Ops.UNLOGGED_IN, t.title)
        assertEquals(101_000L, Ledger(d, day).balance(giro))
        val d2 = Ops.correctBalance(setUp(), giro, 101_000, day, asEntry = true)
        assertEquals(MoneyIn.SALARY, d2.txs.last().categoryId)
    }

    @Test fun depotOnlyCorrects() {
        val d = WalletData.fresh(day)
        assertFalse(Ops.asksAboutGap(d, "tr"))
        assertTrue(Ops.asksAboutGap(d, "k1"))
        val d2 = Ops.correctBalance(d, "tr", 5_000, day, asEntry = true)
        assertNotNull(d2.txs.lastOrNull())
        assertEquals(TxKind.ADJ, d2.txs.last().kind)
    }
}
