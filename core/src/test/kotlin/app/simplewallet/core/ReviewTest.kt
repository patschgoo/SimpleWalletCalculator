package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/**
 * Review findings. Each test states the CORRECT behaviour, so a failing test = a confirmed bug.
 */
class ReviewTest {
    private val day = LocalDate.of(2026, 12, 7)
    private fun base() = WalletData.fresh(day)

    // 1. Depot "Cash in depot · tap to correct" calls setBalance, which compares against cash + stocks.
    @Test fun depotCashCorrectionKeepsStocks() {
        var d = base()
        d = Ops.updateAccount(d, d.accounts.first { it.id == "tr" }.copy(openingCents = 20_000, stocks = listOf(Stock("s1", "MSFT", 10.0, 100_000))))
        // User types the real depot cash: 500\u00A0€
        d = Ops.setBalance(d, "tr", 50_000, day)
        assertEquals("depot cash", 50_000L, Ledger(d).cashBalance("tr"))
    }

    // 2. Editing a negative SAVE/ADJ entry: the sheet shows abs() and saves a positive amount.
    @Test fun editNegativeEntryKeepsSign() {
        var d = base()
        d = Ops.setBalance(d, "k1", 100_000, day)
        d = Ops.putAside(d, "k1", 40_000, day)
        d = Ops.putAside(d, "k1", -20_000, day)
        val t = d.txs.last()
        // What EntrySheet does for signed kinds: toInput(signed) -> parse -> copy(amountCents = amt)
        val amt = Money.parse(Money.toInput(t.amountCents, signed = true))!!
        d = Ops.updateTx(d, t.copy(amountCents = amt))
        assertEquals("saved part after re-saving unchanged entry", 20_000L, Ledger(d).savedPart("k1"))
    }

    // 3. Deleting a lend that was already paid back leaves the repayment: phantom money.
    @Test fun deletingRepaidLendDoesNotCreateMoney() {
        var d = base()
        d = Ops.setBalance(d, "k1", 100_000, day)
        d = Ops.lend(d, "Hans", 5_000, "k1", day)
        val owedId = d.owed.single().id
        d = Ops.settleOwed(d, owedId, day)
        val lendId = d.txs.first { it.kind == TxKind.LEND }.id
        d = Ops.deleteTx(d, lendId)
        assertEquals(100_000L, Ledger(d).balance("k1"))
    }

    // 4. Spending without a category is counted twice in "Other" (byCategory).
    @Test fun uncategorisedCountedOnce() {
        var d = base()
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 1_000, "x", "k1", day, categoryId = null)).first
        val other = Ledger(d).monthStats(YearMonth.from(day)).byCategory.first { it.category.id == "other" }
        assertEquals(1_000L, other.spentCents)
    }

    // 5. Loading a file whose nextId is missing/low: ids of owed/planned/recurring collide.
    @Test fun jsonNextIdCoversAllIds() {
        var d = base()
        d = Ops.addOwed(d, "Steuer", 10_000, "k1", "", day)        // o1
        val json = WalletJson.write(d).replace("\"nextId\":2", "\"nextId\":1")
        var r = WalletJson.read(json, day)
        r = Ops.addOwed(r, "Hans", 5_000, "k1", "", day)
        assertEquals(2, r.owed.map { it.id }.toSet().size)
    }

    // 6. Unknown tx kind (newer file / typo) drops the entry silently; next save loses it for good.
    @Test fun jsonUnknownKindIsReported() {
        var d = base()
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 1_000, "x", "k1", day, categoryId = "groc")).first
        val json = WalletJson.write(d).replace("\"OUT\"", "\"REFUND\"")
        val r = WalletJson.readReport(json, day)
        assertEquals(1, r.skipped)
    }

    // 7. A non-string in "hidden" or "learned" crashes the whole read -> app starts empty.
    @Test fun jsonOddHiddenDoesNotCrash() {
        val json = WalletJson.write(base()).replace("\"hidden\":[]", "\"hidden\":[1]")
        WalletJson.read(json, day)
    }

    // 8. Wrap-up "put aside" into a WHOLE (or depot) default account does nothing to savings.
    @Test fun wrapUpNoPutAsideIntoWholeAccount() {
        var d = base().copy(lastSeenMonth = "2026-11", settings = Settings(defaultAccountId = "k2"))
        d = Ops.setBalance(d, "k2", 100_000, LocalDate.of(2026, 11, 1))
        val w = Ops.pendingWrapUp(d, day)!!
        assertEquals(0L, w.canPutAside)
        // Into an everyday + savings account it works, dated today (never back-dated into the closed month).
        var d2 = base().copy(lastSeenMonth = "2026-11")
        d2 = Ops.setBalance(d2, "k1", 100_000, LocalDate.of(2026, 11, 1))
        val w2 = Ops.pendingWrapUp(d2, day)!!
        assertTrue(w2.canPutAside > 0)
        d2 = Ops.applyWrapUp(d2, w2, day)
        assertEquals(w2.canPutAside, Ledger(d2).savingsTotal)
        assertEquals(w2.canPutAside, Ledger(d2).monthStats(YearMonth.from(day)).savedCents)
        assertTrue(Ops.pendingWrapUp(d2, day) == null)
    }

    // 9. Recognition false positives for common German texts.
    @Test fun recognitionGermanFalsePositives() {
        val ids = Defaults.categories.filter { it.onSpent && !it.isIncome }.map { it.id }.toSet()
        val wrong = listOf("Sparplan ETF", "TK Beitrag", "Bar abgehoben", "Müller",
            "Rentenversicherung", "Raiffeisenbank", "Roller", "Mangos")
            .mapNotNull { t -> Recognition.builtIn(t, ids)?.let { "$t -> ${it.categoryId}" } }
        assertEquals(emptyList<String>(), wrong)
    }

    // 10. Recurring on the 31st / Feb 29 keeps its day.
    @Test fun recurringMonthEndAndLeap() {
        val r = Recurring("r1", "Miete", 1, 1, RepeatUnit.MONTH, LocalDate.of(2026, 1, 31), "k1", 0)
        var d = base().copy(recurring = listOf(r))
        d = Ops.processRecurring(d, LocalDate.of(2026, 5, 1))
        assertEquals(listOf("2026-01-31", "2026-02-28", "2026-03-31", "2026-04-30"), d.txs.map { it.date.toString() })
        val y = Recurring("r2", "Geb", 1, 1, RepeatUnit.YEAR, LocalDate.of(2024, 2, 29), "k1", 0)
        val d2 = Ops.processRecurring(base().copy(recurring = listOf(y)), LocalDate.of(2028, 3, 1))
        assertEquals(listOf("2024-02-29", "2025-02-28", "2026-02-28", "2027-02-28", "2028-02-29"), d2.txs.map { it.date.toString() })
    }

    // 11. Repayment edited to a partial amount: owed stays "done", the rest vanishes.
    //     (Documented, not asserted: needs a partial-repayment feature.)

    // 12. Money.parse with a minus sign gets the cents wrong (not reachable from the keypad today).
    @Test fun parseNegative() {
        assertEquals(-550L, Money.parse("-5,50"))
    }

    // 13. A saved part that was spent / moved away comes back when the next income arrives.
    @Test fun savedPartDoesNotResurrect() {
        var d = base()
        d = Ops.setBalance(d, "k1", 100_000, day)            // 1.000\u00A0€
        d = Ops.putAside(d, "k1", 80_000, day)               // 800\u00A0€ saved
        d = Ops.addTx(d, Tx(0, TxKind.MOVE, 100_000, "", "k1", day, toAccountId = "k2")).first // all to savings account
        assertEquals(100_000L, Ledger(d).savingsTotal)
        d = Ops.addTx(d, Tx(0, TxKind.IN, 200_000, "Gehalt", "k1", day, categoryId = "income")).first
        // 1.000\u00A0€ on k2 is the only money set aside; the salary is free money.
        assertEquals(100_000L, Ledger(d).savingsTotal)
        assertEquals(200_000L, Ledger(d).free("k1"))
    }
}
