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
    }

    @Test fun onlyIncomeCategoriesCountAsIncome() {
        var d = WalletData.fresh(day)
        d = Ops.addTx(d, Tx(0, TxKind.IN, 180_000, "Lohn", "k1", day, categoryId = MoneyIn.SALARY)).first
        d = Ops.addTx(d, Tx(0, TxKind.IN, 1_600, "Kirchensteuer", "k1", day, categoryId = "in_tax")).first
        d = Ops.addTx(d, Tx(0, TxKind.IN, 5_000, "Oma", "k1", day, categoryId = "in_gift")).first
        val m = Ledger(d, day).monthStats(YearMonth.from(day))
        assertEquals(180_000L, m.incomeCents)
        assertEquals(6_600L, m.otherInCents)
        assertEquals(listOf(MoneyIn.SALARY, "in_gift", "in_tax"), m.inByCategory.map { it.category.id })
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
        assertEquals("Salary", back.categories.first { it.id == MoneyIn.SALARY }.name)
        assertTrue(back.categories.any { it.id == "ins" } && back.categories.any { it.id == "in_tax" })
        assertEquals(listOf("in_tax", MoneyIn.SALARY, MoneyIn.OTHER_IN), back.txs.filter { it.kind == TxKind.IN }.map { it.categoryId })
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
        assertEquals(MoneyIn.ORDER, back.settings.receivedOrder)
    }

    @Test fun deletingMoneyInCategoryMovesToOtherMoneyIn() {
        var d = WalletData.fresh(day)
        d = Ops.addTx(d, Tx(0, TxKind.IN, 1_000, "Bonus", "k1", day, categoryId = "in_cb")).first
        d = Ops.deleteCategory(d, "in_cb")
        assertEquals(MoneyIn.OTHER_IN, d.txs.single().categoryId)
        assertEquals(d, Ops.deleteCategory(d, MoneyIn.OTHER_IN))
    }
}
