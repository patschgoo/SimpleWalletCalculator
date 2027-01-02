package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Closing an account, "does it match", bank names and old entries (25 Dec picks 58 to 64). */
class AccountCareTest {
    private val day = LocalDate.of(2026, 12, 25)
    private fun rec(id: String, name: String, acct: String) = Recurring(id, name, 1000, 1, RepeatUnit.MONTH, day.plusDays(5), acct, 0xFF000000)
    private val base = WalletData(accounts = listOf(
        Account("k", "Konto 1", openingCents = 100_000, openingSavedCents = 20_000), Account("z", "Konto 2", openingCents = 5_000),
        Account("u", "Dollar", openingCents = 10_000, currency = "USD"), Account("v", "Visa", AccountKind.CARD, payFromId = "k", openingCents = -3000)),
        categories = Defaults.categories, settings = Settings(defaultAccountId = "k", rates = mapOf("USD" to 1.1)), nextId = 90)

    @Test fun closingMovesEverythingAndKeepsTheTotal() {
        var d = Goals.add(base, "Bike", 50_000, null, null, 0xFFF472B6)
        d = Ops.addTx(d, Tx(0, TxKind.GOAL, 15_000, "Bike", "k", day.minusDays(3), sourceId = d.goals[0].id)).first
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 700, "Later", "k", day.plusDays(3), categoryId = "eat")).first
        d = d.copy(recurring = listOf(rec("r1", "Rent", "k"), rec("r2", "To savings", "z").copy(moveTo = "k"), rec("r3", "Old", "k").copy(endDate = day.minusDays(9))),
            planned = listOf(Planned("p1", "Sofa", 500, null, "k")), owed = listOf(Owed("o1", "Tom", 900, "k", true, since = day)))
        val at = CloseAccount.attached(d, "k", day)
        assertEquals(100_000L, at.balance); assertEquals(2, at.recurring.size); assertEquals(1, at.planned.size); assertEquals(1, at.cards.size); assertEquals(1, at.goals.size); assertEquals(1, at.ahead)
        val e = CloseAccount.close(d, "k", "z", day)
        val a = Ledger(d, day); val b = Ledger(e, day)
        assertEquals(a.total, b.total); assertEquals(0L, b.nativeBalance("k")); assertEquals(a.savingsTotal, b.savingsTotal); assertEquals(15_000L, b.goalIn("z"))
        assertTrue(e.accounts.first { it.id == "k" }.archived); assertEquals("z", e.settings.defaultAccountId); assertEquals("z", e.accounts.first { it.id == "v" }.payFromId)
        assertTrue(CloseAccount.attached(e, "k", day).nothing); assertEquals(listOf("r1", "r3"), e.recurring.map { it.id })
        assertEquals("k", e.recurring.first { it.id == "r3" }.accountId)
        assertEquals("k", e.txs.first { it.kind == TxKind.GOAL }.accountId)
        // Another currency, and a card with a debt.
        assertEquals(0L, Ledger(CloseAccount.close(base, "u", "z", day), day).nativeBalance("u"))
        CloseAccount.close(base, "v", "z", day).let { assertEquals(Ledger(base).total, Ledger(it, day).total); assertEquals(2000L, Ledger(it, day).nativeBalance("z")) }
        // With shares on it nothing happens.
        val s = base.copy(accounts = base.accounts + Account("p", "Depot", AccountKind.DEPOT, stocks = listOf(Stock("a", "Fund", 1.0, 100))))
        assertEquals(s, CloseAccount.close(s, "p", "z", day))
    }

    @Test fun asksOnceAMonthWhetherItMatches() {
        val d = Ops.addTx(Ops.addTx(base, Tx(0, TxKind.OUT, 100, "A", "k", day.minusDays(40), categoryId = "eat")).first, Tx(0, TxKind.OUT, 100, "B", "k", day.minusDays(2), categoryId = "eat")).first
        assertEquals("k", BalanceCheck.ask(d, day)?.id)
        val ok = BalanceCheck.matches(d, "k", day)
        assertNull(BalanceCheck.ask(ok, day.plusDays(29)))
        // Nothing booked since: nothing to ask.
        assertNull(BalanceCheck.ask(ok, day.plusDays(60)))
        assertNull(BalanceCheck.ask(BalanceCheck.never(d, "k", false), day))
        WalletJson.read(WalletJson.write(BalanceCheck.never(ok, "k", false)), day).accounts[0].let { assertEquals(day, it.matchedOn); assertEquals(false, it.askMatch) }
    }

    private fun line(date: LocalDate, cents: Cents, name: String) = BankCsv.Line(date, cents, name, "")

    @Test fun aNameChangedOnceIsRemembered() {
        val d = BankRules.set(BankRules.set(base, "AMZN MKTP DE", BankRule("Amazon", "shop")), "SPAREN 12", BankRule("Savings", null, "z"))
        val items = BankCsv.plan(d, listOf(line(day, -4990, "AMZN MKTP DE"), line(day, -5000, "SPAREN 12"), line(day, -1, "Else")), "k")
        assertEquals(listOf("Amazon", "Savings", "Else"), items.map { it.title }); assertEquals("shop", items[0].categoryId)
        val out = BankCsv.apply(d, items, "k", today = day).first
        assertEquals("z", out.txs.first { it.title == "Savings" }.toAccountId)
        assertEquals(d.bankRules, WalletJson.read(WalletJson.write(d), day).bankRules)
        val n = BankNotif.Pending("x", "ING", -4990, "AMZN MKTP DE", day)
        assertEquals("Amazon" to "shop", BankNotif.toTx(d, n, "k").let { it.title to it.categoryId })
        // Not a move after all.
        val e = BankRules.edit(d, items[1], BankRule("Shop", "eat"), "k"); assertNull(e.match); assertEquals("eat", e.categoryId)
    }

    @Test fun oldEntriesMayLeaveTodaysBalanceAlone() {
        val d = Ops.addTx(base, Tx(0, TxKind.OUT, 1000, "First", "k", day.minusDays(10), categoryId = "eat")).first
        val items = BankCsv.plan(d, listOf(line(day.minusDays(60), -90_000, "Rewe"), line(day.minusDays(50), 5_000, "Oma"), line(day.minusDays(1), -300, "Aral")), "k")
        val all = items.indices.toSet()
        assertEquals(2, OldEntries.older(d, items, "k", all).size)
        assertEquals(-85_000L, OldEntries.effect(d, items, "k", OldEntries.older(d, items, "k", all), day))
        val keep = OldEntries.add(d, items, "k", all, true, day).first; val count = OldEntries.add(d, items, "k", all, false, day).first
        assertEquals(98_700L, Ledger(keep, day).nativeBalance("k")); assertEquals(13_700L, Ledger(count, day).nativeBalance("k"))
        assertEquals(Ledger(d, day).savedPart("k"), Ledger(keep, day).savedPart("k"))
    }

    @Test fun neverAskForThisCash() {
        val d = base.copy(accounts = base.accounts + Account("c", "Cash", AccountKind.CASH, openingCents = 5000, neverCount = true))
        assertNull(Cash.nudge(d, Ledger(d, day), day))
        assertTrue(WalletJson.read(WalletJson.write(d), day).accounts.last().neverCount)
    }

    /** 2 Jan audit: a depot a savings plan buys into isn't deleted from under it. */
    @Test fun depotOfASavingsPlanStays() {
        val b = base.copy(accounts = base.accounts + Account("dep9", "Depot", AccountKind.DEPOT, stocks = listOf(Stock("s9", "ETF", 0.0, 100))))
        assertTrue(Ops.canDeleteAccount(b, "dep9"))
        val r = Recurring("rp", "Plan", 5_000, 1, RepeatUnit.MONTH, day.plusDays(3), b.accounts[0].id, 0, stockId = "s9", depotId = "dep9")
        assertFalse(Ops.canDeleteAccount(b.copy(recurring = listOf(r)), "dep9"))
    }

    /** 2 Jan audit: joining two categories joins their old limits and the bank rules too. */
    @Test fun joinedCategoriesKeepOldLimits() {
        val old = OldLimits(java.time.YearMonth.from(day).minusMonths(1), 0, mapOf("groc" to 20_000L, "eat" to 5_000L))
        val b = Ops.deleteCategory(base.copy(categories = Defaults.categories, oldLimits = listOf(old), bankRules = mapOf("pizza" to BankRule("Pizza", "eat"))), "eat", "groc")
        assertEquals(mapOf("groc" to 25_000L), b.oldLimits.single().cats)
        assertEquals("groc", b.bankRules.getValue("pizza").categoryId)
    }
}
