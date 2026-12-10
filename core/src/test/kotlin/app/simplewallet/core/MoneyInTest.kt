package app.simplewallet.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class MoneyInTest {
    private val day = LocalDate.of(2026, 12, 9)

    @Test fun namesPickMoneyInCategories() {
        val d = WalletData.fresh(day)
        fun g(t: String) = MoneyIn.guess(d, t)?.categoryId
        assertEquals("in_tax", g("Kirchensteuer"))
        assertEquals("in_tax", g("Steuererstattung 2025"))
        assertEquals(MoneyIn.SALARY, g("Lohn November"))
        assertEquals("in_ben", g("Kindergeld"))
        assertEquals("in_sold", g("Kleinanzeigen Fahrrad"))
        assertEquals("in_gift", g("Geburtstag Oma"))
        assertEquals("in_int", g("Zinsen Tagesgeld"))
        assertNull(g("Hans"))
        assertTrue(Recognition.isRefund("Amazon Rückerstattung"))
        assertFalse(Recognition.isRefund("Lohn"))
        fun r(t: String) = MoneyIn.guessReceived(d, t)?.categoryId
        assertEquals("in_tax", r("Kirchensteuer"))
        // Eating out and Shopping start switched off for received money (10 Dec picks).
        assertEquals("family", r("Mama"))
        assertNull(r("Amazon"))
        val on = Cats.setOn(Cats.setOn(d, "eat", true, true), "shop", true, true)
        assertEquals("eat", MoneyIn.guessReceived(on, "Pizza Lena")?.categoryId)
        assertEquals("shop", MoneyIn.guessReceived(on, "Amazon")?.categoryId)
    }

    @Test fun onlyIncomeCategoriesCountAsIncome() {
        var d = WalletData.fresh(day)
        d = Ops.addTx(d, Tx(0, TxKind.IN, 180_000, "Lohn", "k1", day, categoryId = MoneyIn.SALARY)).first
        d = Ops.addTx(d, Tx(0, TxKind.IN, 1_600, "Kirchensteuer", "k1", day, categoryId = "in_tax")).first
        d = Ops.addTx(d, Tx(0, TxKind.IN, 5_000, "Oma", "k1", day, categoryId = "in_gift")).first
        // Money from family is money in, not money back; pizza paid back lowers Eating out.
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 6_000, "Pizza", "k1", day, categoryId = "eat")).first
        d = Ops.addTx(d, Tx(0, TxKind.IN, 2_000, "Pizza Lena", "k1", day, categoryId = "eat")).first
        d = Ops.addTx(d, Tx(0, TxKind.IN, 3_000, "Mama", "k1", day, categoryId = "family")).first
        val m = Ledger(d, day).monthStats(YearMonth.from(day))
        assertEquals(180_000L, m.incomeCents)
        assertEquals(9_600L, m.otherInCents)
        assertEquals(4_000L, m.byCategory.first { it.category.id == "eat" }.spentCents)
        assertEquals(listOf(MoneyIn.SALARY, "in_gift", "family", "in_tax"), m.inByCategory.map { it.category.id })
    }

    @Test fun oldDataGetsCategoriesAndSortsReceivedMoneyOnce() {
        var d = WalletData.fresh(day)
        // Data as it was before: only one fixed "Income" category.
        d = d.copy(categories = d.categories.filter { !it.isIncome && it.id != "ins" && it.id != "tel" } + Category("income", "Income", 0xFF16A34A, "arrowIn", 0, isIncome = true))
        d = Ops.addTx(d, Tx(0, TxKind.IN, 1_600, "Kirchensteuer", "k1", day, categoryId = "income")).first
        d = Ops.addTx(d, Tx(0, TxKind.IN, 180_000, "Lohn", "k1", day, categoryId = "income")).first
        d = Ops.addTx(d, Tx(0, TxKind.IN, 2_000, "Hans", "k1", day, categoryId = "income")).first
        d = d.copy(recurring = listOf(Recurring("r90", "Kindergeld", 25_500, 1, RepeatUnit.MONTH, day.plusDays(5), "k1", 0xFF000000, income = true)))
        val json = JSONObject(WalletJson.write(d))
        json.getJSONObject("settings").remove("moneyIn")
        val back = WalletJson.read(json.toString(), day)
        assertEquals("Income", back.categories.first { it.id == MoneyIn.SALARY }.name)
        assertTrue(back.categories.any { it.id == "ins" } && back.categories.any { it.id == "in_tax" })
        assertEquals(listOf("in_tax", MoneyIn.SALARY, "family"), back.txs.filter { it.kind == TxKind.IN }.map { it.categoryId })
        assertEquals("in_ben", back.recurring.single().categoryId)
        assertEquals(2, MoneyIn.sortedCount(back))
        // Saved and read again: nothing changes a second time.
        val again = WalletJson.read(WalletJson.write(back), day)
        assertEquals(back.txs, again.txs)
        assertEquals(back.inSorted, again.inSorted)
        // Undo puts the old category back.
        val undone = MoneyIn.undo(again)
        assertEquals(listOf("income", "income", "income"), undone.txs.filter { it.kind == TxKind.IN }.map { it.categoryId })
        assertNull(undone.recurring.single().categoryId)
        assertTrue(undone.inSorted.isEmpty())
    }

    @Test fun recurringBooksWithItsCategory() {
        var d = WalletData.fresh(day)
        d = d.copy(recurring = listOf(
            Recurring("r91", "Allianz", 3_850, 1, RepeatUnit.MONTH, day, "k1", 0xFF000000, categoryId = "ins"),
            Recurring("r92", "Kindergeld", 25_500, 1, RepeatUnit.MONTH, day, "k1", 0xFF000000, income = true, categoryId = "in_ben")
        ))
        d = Ops.processRecurring(d, day)
        assertEquals("ins", d.txs.first { it.kind == TxKind.BILL }.categoryId)
        assertEquals("in_ben", d.txs.first { it.kind == TxKind.IN }.categoryId)
        val back = WalletJson.read(WalletJson.write(d), day)
        assertEquals(listOf("ins", "in_ben"), back.recurring.map { it.categoryId })
    }

    @Test fun deletingMoneyInCategoryMovesToOtherMoneyIn() {
        var d = WalletData.fresh(day)
        d = Ops.addTx(d, Tx(0, TxKind.IN, 1_000, "Oma", "k1", day, categoryId = "in_gift")).first
        d = Ops.deleteCategory(d, "in_gift")
        assertEquals(MoneyIn.SALARY, d.txs.single().categoryId)
        assertEquals(d, Ops.deleteCategory(d, MoneyIn.SALARY))
    }

    @Test fun simplerListMovesRemovedCategories() {
        var d = WalletData.fresh(day)
        // As saved by the first money-in version: Salary, Cashback & bonus, Other money in.
        d = d.copy(categories = d.categories.map { if (it.id == MoneyIn.SALARY) it.copy(name = "Salary") else it } +
            Category("in_cb", "Cashback & bonus", 0, "sparkle", isIncome = true) + Category(MoneyIn.OTHER_IN, "Other money in", 0, "grid", isIncome = true))
        d = Ops.addTx(d, Tx(0, TxKind.IN, 500, "Payback", "k1", day, categoryId = "in_cb")).first
        d = Ops.addTx(d, Tx(0, TxKind.IN, 700, "Hm", "k1", day, categoryId = MoneyIn.OTHER_IN)).first
        val json = JSONObject(WalletJson.write(d))
        json.getJSONObject("settings").remove("moneyIn2")
        val back = WalletJson.read(json.toString(), day)
        assertEquals(listOf("shop", "other"), back.txs.map { it.categoryId })
        assertEquals("Income", back.categories.first { it.id == MoneyIn.SALARY }.name)
        assertTrue(back.categories.none { it.id == "in_cb" || it.id == MoneyIn.OTHER_IN })
        assertEquals(2, MoneyIn.sortedCount(back))
    }
}

class SharedPaymentTest {
    private val day = LocalDate.of(2026, 12, 3)

    @Test fun sharedPaymentLeavesWhatTheyOweYou() {
        var d = WalletData.fresh(day)
        d = d.copy(recurring = listOf(Recurring("r93", "Spotify Family", 1_799, 1, RepeatUnit.MONTH, day, "k1", 0xFF000000, categoryId = "subs",
            shares = listOf(Share("Max", 400), Share("Tom", 400)))))
        d = Ops.processRecurring(d, day)
        assertEquals(listOf("Max" to 400L, "Tom" to 400L), d.owed.map { it.name to it.amountCents })
        assertTrue(d.owed.all { it.lent && it.note == "Spotify Family" && it.expected == day })
        val back = WalletJson.read(WalletJson.write(d), day)
        assertEquals(999L, Ledger(back, day).yourPart(back.recurring.single()))
        // Booked once: running again the same day adds nothing.
        assertEquals(2, Ops.processRecurring(back, day).owed.size)
    }
}
