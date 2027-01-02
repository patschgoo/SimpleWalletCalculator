package app.simplewallet.core

import java.time.LocalDate
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/** 25 Dec picks 108 A, 109 B, 110 A: nothing typed gets lost, deleted things come back, connected things are named. */
class TrashTest {
    private val today = LocalDate.of(2026, 12, 25)
    private fun wallet() = WalletData.fresh(today).let { it.copy(settings = it.settings.copy(setupDone = true)) }
    private fun tx(kind: TxKind = TxKind.OUT, cents: Long = 2340, title: String = "Lidl", cat: String? = "groc") = Tx(0, kind, cents, title, "k1", today, categoryId = cat)
    private fun del(d: WalletData, id: Long, all: Boolean = true) = Trash.keep(d, Linked.delete(d, id, all), today)
    private fun same(a: WalletData, b: WalletData) {
        val l1 = Ledger(a, today); val l2 = Ledger(b, today)
        a.accounts.forEach { assertEquals(l1.balance(it.id), l2.balance(it.id)) }
        assertEquals(a.txs.sortedBy { it.id }, b.txs.sortedBy { it.id }); assertEquals(a.owed.toSet(), b.owed.toSet()); assertEquals(a.planned.toSet(), b.planned.toSet())
    }

    @Test fun `a deleted entry comes back as it was, also from a file`() {
        val d = Ops.addTx(wallet(), tx().copy(memo = "Party", photo = "r1.jpg", tags = listOf("Fest"))).first
        val gone = del(d, d.txs.last().id)
        assertEquals(0, gone.txs.size); assertEquals(1, gone.trash.size)
        assertEquals(Ledger(wallet(), today).balance("k1"), Ledger(gone, today).balance("k1"))
        val read = WalletJson.read(WalletJson.write(gone), today)
        assertEquals(gone.trash, read.trash)
        same(d, Trash.restore(read, read.trash.first()))
    }

    @Test fun `kept for 30 days`() {
        val d = Ops.addTx(wallet(), tx()).first
        val gone = del(d, d.txs.last().id)
        assertEquals(1, Trash.prune(gone, today.plusDays(29)).trash.size)
        assertEquals(0, Trash.prune(gone, today.plusDays(30)).trash.size)
    }

    @Test fun `money lent comes back with what was paid back`() {
        var d = Ops.lend(wallet(), "Max", 5000, "k1", today)
        d = Ops.settleOwed(d, d.owed.first().id, today, 2000)
        val gone = del(d, d.txs.first { it.kind == TxKind.LEND }.id)
        assertEquals(0, gone.owed.size); assertEquals(0, gone.txs.size)
        same(d, Trash.restore(gone, gone.trash.first()))
        // Only the payback deleted: Max owes it again, then it's back.
        val g2 = del(d, d.txs.last { it.kind == TxKind.REPAY }.id)
        assertEquals(5000L, Ledger(g2, today).owedLeft(g2.owed.first()))
        same(d, Trash.restore(g2, g2.trash.first()))
    }

    @Test fun `a paid planned payment is paid again`() {
        var d = Ops.addPlanned(wallet(), "Tyres", 32000, "k1", today)
        d = Ops.payPlanned(d, d.planned.first().id, today)
        val gone = del(d, d.txs.last().id)
        assertFalse(gone.planned.first().done)
        same(d, Trash.restore(gone, gone.trash.first()))
    }

    @Test fun `split receipt whole or one part`() {
        val d = Tags.addSplit(wallet(), tx(cents = 10000), listOf("shop" to 4000L))
        val part = d.txs.last()
        assertEquals(1, Linked.of(d, part).parts.size)
        assertEquals(0, del(d, part.id).txs.size)
        val one = del(d, part.id, all = false)
        assertEquals(6000L, one.txs.single().amountCents)
        same(d, Trash.restore(del(d, part.id), del(d, part.id).trash.first()))
    }

    @Test fun `a shared bill, with or without what a friend owes`() {
        val r = Recurring("r1", "Spotify", 1800, 1, RepeatUnit.MONTH, today, "k1", 0xFF0000FF, "", today, shares = listOf(Share("Max", 600)))
        val d = Ops.processRecurring(wallet().copy(recurring = listOf(r)), today)
        val bill = d.txs.single { it.kind == TxKind.BILL }
        assertEquals("Max", Linked.of(d, bill).owes.single().name)
        assertEquals(0, del(d, bill.id).owed.size)
        val alone = del(d, bill.id, all = false)
        assertEquals(600L, alone.owed.single().amountCents)
        assertTrue(Health.check(alone, today).none { it.kind == HealthKind.OWED_ORPHAN })
        same(d, Trash.restore(alone, alone.trash.first()))
    }

    @Test fun `a refund finds its purchase again`() {
        var d = Ops.addTx(wallet(), tx()).first
        val buy = d.txs.last()
        d = Ops.addTx(d, tx(TxKind.IN, 1000).copy(refundOf = buy.id)).first
        val one = del(d, buy.id, all = false)
        assertEquals(null, one.txs.single().refundOf)
        same(d, Trash.restore(one, one.trash.first()))
        assertEquals(0, del(d, buy.id).txs.size)
    }

    @Test fun `counted cash stays right`() {
        var d = wallet()
        d = Ops.setBalance(d, "cash", 5000, today)
        d = Cash.setCounts(d, "cash", mapOf(2000 to 2, 1000 to 1), emptyMap(), today)
        d = Ops.addTx(d, tx(cents = 1000).copy(accountId = "cash", bills = CashBills(mapOf(1000 to 1)))).first
        val gone = del(d, d.txs.last().id)
        val back = Trash.restore(gone, gone.trash.first())
        assertEquals(d.accounts.first { it.id == "cash" }.cashSpend, back.accounts.first { it.id == "cash" }.cashSpend)
    }

    @Test fun `a sale comes back`() {
        var d = wallet().copy(accounts = wallet().accounts + Account("dp", "Depot", AccountKind.DEPOT, SavingsMode.NONE, openingCents = 100000, stocks = listOf(Stock("s1", "ETF", 0.0, 10000))))
        d = Stocks.buy(d, "dp", "s1", 5.0, 10000, 0, today, "")
        val b = d
        val gone = del(d, d.txs.last().id)
        val back = Trash.restore(gone, gone.trash.first())
        assertEquals(Stocks.stock(b, "dp", "s1")!!.shares, Stocks.stock(back, "dp", "s1")!!.shares, 1e-9)
        assertEquals(Stocks.stock(b, "dp", "s1")!!.costCents, Stocks.stock(back, "dp", "s1")!!.costCents)
    }

    @Test fun `without its account it cannot come back`() {
        val d = Ops.addTx(wallet(), tx()).first
        val gone = del(d, d.txs.last().id)
        val none = gone.copy(accounts = gone.accounts.filter { it.id != "k1" })
        assertTrue(Trash.blocked(none, none.trash.first()))
        assertEquals(none, Trash.restore(none, none.trash.first()))
    }

    @Test fun `note and photo stay on money lent`() {
        val d = wallet()
        val t = tx(TxKind.LEND, 10000, "Anna", null).copy(memo = "Train", tags = listOf("Trip"), photo = "r2.jpg")
        val out = Ops.withExtras(d, Ops.lend(d, "Anna", 10000, "k1", today), t)
        assertEquals("Train", out.txs.single().memo); assertEquals("r2.jpg", out.txs.single().photo)
    }

    @Test fun `another main currency also changes what was deleted`() {
        val d = Ops.addTx(wallet().let { it.copy(settings = it.settings.copy(rates = mapOf("USD" to 2.0))) }, tx()).first
        val gone = Ops.switchMainCurrency(del(d, d.txs.last().id), "USD")
        assertEquals(4680L, gone.trash.first().txs.single().amountCents)
    }

    /** 2 Jan audit: one part of a split receipt deleted and brought back belongs to the receipt again. */
    @Test fun aPartComesBackIntoItsReceipt() {
        val a = WalletData(accounts = listOf(Account("g", "Giro", openingCents = 10_000)), categories = Defaults.categories, settings = Settings(defaultAccountId = "g"), nextId = 5)
        val d = Tags.addSplit(a, Tx(0, TxKind.OUT, 5_000, "Markt", "g", today, categoryId = "groc"), listOf("shop" to 2_000L))
        val gone = WalletJson.read(WalletJson.write(del(d, d.txs[0].id, all = false)), today)
        assertEquals(null, gone.txs.single().group)
        assertEquals(d.txs, Trash.restore(gone, gone.trash.single()).txs)
    }

    /** 2 Jan audit: a standing move to an account that is gone can't come back. */
    @Test fun aMoveToADeletedAccountStaysDeleted() {
        val a = WalletData(accounts = listOf(Account("g", "Giro"), Account("s", "Savings")), categories = Defaults.categories, settings = Settings(defaultAccountId = "g"), nextId = 5,
            recurring = listOf(Recurring("r1", "To savings", 1_000, 1, RepeatUnit.MONTH, today.plusDays(3), "g", 0, moveTo = "s")))
        val d = Trash.keep(a, Ops.deleteRecurring(a, "r1"), today)
        assertEquals(false, Trash.blocked(d, d.trash.single()))
        assertEquals(true, Trash.blocked(Ops.deleteAccount(d, "s"), d.trash.single()))
    }
}
