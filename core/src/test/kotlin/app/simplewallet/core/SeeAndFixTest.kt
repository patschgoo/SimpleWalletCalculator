package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 19 Dec cash-style upgrades (picks 1A 3A 5A 6A 7A 8A): the history lists and fixing a buy or a sale. */
class SeeAndFixTest {
    private val day = LocalDate.of(2026, 12, 19)
    private val now = "2026-12-19T12:00"

    private fun base(): WalletData {
        val d = WalletData.fresh(day)
        return d.copy(settings = d.settings.copy(currency = "EUR"),
            accounts = d.accounts.map { if (it.id == "k1") it.copy(openingCents = 500_000) else it })
    }

    // ---- 1A goal moves ----
    @Test fun goalMovesListSetAsidesAndReleasesNewestFirst() {
        var d = Goals.add(base(), "Japan", 300_000, null, null, 0xFFDB2777)
        val g = d.goals.last()
        d = Goals.putIn(d, g.id, 15_000, "k1", day.minusDays(10))
        d = Goals.putIn(d, g.id, 10_000, "k1", day.minusDays(5))
        d = Goals.takeOut(d, g.id, 5_000, null, day)
        val m = Goals.moves(d, g.id)
        assertEquals(listOf(-5_000L, 10_000L, 15_000L), m.map { it.amountCents })
        // The newest set-aside can be undone; afterwards the list is one shorter.
        val undoable = m.first { it.amountCents == 10_000L }
        assertTrue(Goals.canUndo(d, undoable, day))
        d = Goals.undo(d, undoable.id, day)
        assertEquals(2, Goals.moves(d, g.id).size)
    }

    // ---- 3A change a buy or a sale ----
    private fun depot(): WalletData = base().copy(accounts = base().accounts.map {
        if (it.id == "tr") it.copy(openingCents = 100_000, stocks = listOf(Stock("w", "World", 0.0, 8_500))) else it
    })
    private fun world(d: WalletData) = d.accounts.first { it.id == "tr" }.stocks.first()

    @Test fun editBuyFixesCashSharesAndCost() {
        var d = Stocks.buy(depot(), "tr", "w", 10.0, 8_000, 100, day.minusDays(3), now)
        val buy = d.txs.single { it.kind == TxKind.TRADE }
        assertTrue(Stocks.canEdit(buy))
        d = Stocks.editBuy(d, buy.id, 12.0, 8_100, 0, day.minusDays(2))!!
        val t = d.txs.single { it.kind == TxKind.TRADE }
        assertEquals(buy.id, t.id)
        assertEquals(-97_200L, t.amountCents)
        assertEquals(day.minusDays(2), t.date)
        assertEquals(12.0, world(d).shares, 1e-9)
        assertEquals(97_200L, world(d).costCents)
        assertEquals(100_000L - 97_200, Ledger(d, day).cashBalance("tr"))
    }

    @Test fun editBuyRefusesFewerSharesThanWereSoldSince() {
        var d = Stocks.buy(depot(), "tr", "w", 10.0, 8_000, 0, day.minusDays(3), now)
        val buy = d.txs.single { it.kind == TxKind.TRADE }
        d = Stocks.sell(d, "tr", "w", 8.0, 70_000, 0, 0, day, now)
        assertNull(Stocks.editBuy(d, buy.id, 5.0, 8_000, 0, buy.date))
        assertNotNull(Stocks.editBuy(d, buy.id, 9.0, 8_000, 0, buy.date))
    }

    @Test fun editSaleKeepsThePriceAndFixesCash() {
        var d = Stocks.buy(depot(), "tr", "w", 10.0, 8_000, 0, day.minusDays(3), now)
        d = Stocks.sell(d, "tr", "w", 4.0, 32_000, 0, 0, day.minusDays(1), now)
        val price = world(d).priceCents
        val sale = d.txs.first { it.kind == TxKind.TRADE && it.amountCents > 0 }
        d = Stocks.editSale(d, sale.id, 5.0, 42_000, 100, 0, day)!!
        assertEquals(5.0, world(d).shares, 1e-9)
        assertEquals(price, world(d).priceCents)
        assertEquals(100_000L - 80_000 + 42_000, Ledger(d, day).cashBalance("tr"))
        assertEquals(1, d.txs.count { it.kind == TxKind.TRADE && it.amountCents > 0 })
        assertNull(Stocks.editSale(d, d.txs.first { it.kind == TxKind.TRADE && it.amountCents > 0 }.id, 11.0, 1, 0, 0, day))
    }

    @Test fun splitsAndCoinMovesAreNotEditable() {
        val d = Stocks.split(Stocks.buy(depot(), "tr", "w", 2.0, 8_000, 0, day, now), "tr", "w", 2.0, day)
        assertFalse(Stocks.canEdit(d.txs.first { it.trade?.split ?: 0.0 > 0 }))
    }

    // ---- 5A recurring payments ----
    @Test fun recurringPaymentsAreListedNewestFirst() {
        val r = Recurring("nf", "Netflix", 1_599, 1, RepeatUnit.MONTH, day.minusMonths(3), "k1", 0xFFE91E63)
        var d = Ops.addRecurring(base(), r)
        d = Ops.processRecurring(d, day)
        val l = Ledger(d, day)
        val rr = d.recurring.first { it.id == "nf" }
        val list = l.payments(rr)
        assertTrue(list.size >= 3)
        assertEquals(list.sortedByDescending { it.date }, list)
        assertEquals(l.paidSoFar(rr), list.sumOf { it.amountCents })
    }

    // ---- 6A paybacks ----
    @Test fun owedPaybacksAreListedAndCanBeTakenBack() {
        var d = Ops.addOwed(base(), "Anna", 10_000, "k1", "", day.minusDays(20))
        val o = d.owed.last()
        d = Ops.settleOwed(d, o.id, day.minusDays(10), 4_000)
        d = Ops.settleOwed(d, o.id, day.minusDays(2), 2_000)
        val l = Ledger(d, day)
        val o2 = d.owed.first { it.id == o.id }
        assertEquals(listOf(2_000L, 4_000L), l.owedPayments(o2).map { it.amountCents })
        d = Ops.deleteTx(d, l.owedPayments(o2).first().id)
        assertEquals(4_000L, Ledger(d, day).owedPaid(d.owed.first { it.id == o.id }))
    }

    // ---- 7A card since last pay-off ----
    @Test fun cardListsWhatWasBookedSinceTheLastPayOff() {
        var d = base()
        d = d.copy(accounts = d.accounts + Account("visa", "Visa", AccountKind.CARD, SavingsMode.NONE, payFromId = "k1"))
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 5_000, "Old", "visa", day.minusDays(20), "shop")).first
        d = Ops.payCard(d, "visa", 5_000, day.minusDays(15))
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 2_340, "Lidl", "visa", day.minusDays(3), "groc")).first
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 3_850, "Pizzeria", "visa", day, "eat")).first
        val (last, since) = Ledger(d, day).sinceLastPayOff("visa")
        assertEquals(day.minusDays(15), last!!.date)
        assertEquals(listOf("Pizzeria", "Lidl"), since.map { it.title })
        assertEquals(-Ledger(d, day).balance("visa"), since.sumOf { it.amountCents })
    }

    // ---- 8A what the last sync brought ----
    @Test fun lastSyncRemembersNewAndChangedEntries() {
        var clock = 2_000_000L
        fun now() = ++clock * 1000
        val key = Partner.newKey()
        var paul = Partner.setAccount(Partner.start(WalletData.fresh(day), "Paul"), "k1", true)
        var anna = Partner.join(WalletData.fresh(day), Partner.parsePair(Partner.pairText(paul.share!!, key))!!, "Anna")
        fun sync() {
            val (a1, pa) = Partner.packet(paul, now(), day)
            val (b1, pb) = Partner.packet(anna, now(), day)
            paul = Partner.apply(a1, pb, now()).data
            anna = Partner.apply(b1, pa, now()).data
        }
        paul = Ops.addTx(paul, Tx(0, TxKind.OUT, 3_420, "Rewe", "k1", day, "groc")).first
        sync()
        assertEquals(listOf("Rewe"), anna.share!!.lastNew.map { id -> anna.txs.first { it.id == id }.title })
        val rewe = paul.txs.first { it.title == "Rewe" }
        paul = Ops.updateTx(paul, rewe.copy(amountCents = 3_520))
        sync()
        assertTrue(anna.share!!.lastNew.isEmpty())
        assertEquals(1, anna.share!!.lastChanged.size)
        // It survives the wallet file.
        val back = ShareJson.read(ShareJson.write(anna.share!!))
        assertEquals(anna.share!!.lastChanged, back.lastChanged)
    }
}
