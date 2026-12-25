package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 25 Dec picks 4A, 5B, 7A and 8A: the last used names, the pad with + and −, and one form for everything later. */
class LaterTest {
    private val today = LocalDate.of(2026, 12, 25)
    private val day = LocalDate.of(2027, 1, 8)

    private fun base(): WalletData = WalletData.fresh(today).let { d ->
        d.copy(settings = d.settings.copy(currency = "EUR"), accounts = d.accounts.map { if (it.id == "k1") it.copy(openingCents = 500_000) else it })
    }
    private fun bal(d: WalletData, id: String) = Ledger(d, today).balance(id)

    // ---- 5B ----
    private fun typed(keys: String) = keys.fold("") { s, k -> PadSum.press(s, k) }
    @Test fun padAddsUpWhatIsTyped() {
        assertEquals("12,50+3,20", typed("12,50+3,20"))
        assertEquals("15,7", PadSum.total(typed("12,50+3,20")).trimEnd('0'))
        assertEquals(930L, Money.parse(PadSum.total(typed("12,50−3,20"))))
        // An operator still waiting for its number changes nothing yet.
        assertEquals(1250L, Money.parse(PadSum.total(typed("12,50+"))))
        // Two operators in a row: the last one counts; a sum can't start with one.
        assertEquals("5−", typed("+5+−"))
        // = turns it into its total, ⌫ takes the last key back, 00 types two zeros.
        assertEquals(1570L, Money.parse(typed("12,50+3,20=")))
        assertEquals("12,50+3,2", typed("12,50+3,20<"))
        assertEquals("500", typed("5d"))
        assertEquals("3,20", typed("3,205"))
        assertEquals("", PadSum.total("5+").let { PadSum.total("5−5") })
    }
    @Test fun plainTypingStaysAsItWas() {
        assertEquals("12,5", typed("12,5"))
        assertEquals("12,5", PadSum.total("12,5"))
        assertEquals("0", typed("d"))
        assertEquals("1", typed("12<"))
    }

    // ---- 7A, 8A ----
    @Test fun plannedKeepsEverythingTyped() {
        val t = Tx(0, TxKind.OUT, 30_000, "Garage", "k1", day, "transport", memo = "Winter tyres", tags = listOf("Car"), photo = "a.jpg")
        var d = Later.ask(base(), t, "Garage", day, listOf("groc" to 5_000L), today)
        assertEquals(500_000L, bal(d, "k1"))
        d = WalletJson.read(WalletJson.write(d), today)
        val p = d.planned.single()
        assertEquals("Winter tyres", p.draft?.memo)
        assertEquals(listOf("groc" to 5_000L), p.split)
        val paid = Ops.payPlanned(d, p.id, today)
        assertEquals(470_000L, bal(paid, "k1"))
        val parts = paid.txs.filter { it.kind == TxKind.OUT }
        assertEquals(listOf(5_000L, 25_000L), parts.map { it.amountCents }.sorted())
        assertTrue(parts.all { it.date == today })
        assertTrue(parts.any { it.memo == "Winter tyres" && it.tags == listOf("Car") && it.photo == "a.jpg" })
        // Undone: the money is back and it waits again.
        val back = Ops.unpayPlanned(paid, p.id)
        assertEquals(500_000L, bal(back, "k1"))
        assertTrue(back.planned.none { it.done })
    }
    @Test fun aPlannedMoveIsNotSpending() {
        val d = Later.ask(base(), Tx(0, TxKind.MOVE, 20_000, "", "k1", day, toAccountId = "k2"), "Move to K2", day, today = today)
        val l = Ledger(d, today)
        assertEquals(0L, l.openPlannedCents)
        assertTrue(l.upcoming(Coming.until(today)).none { it.kind == UpcomingKind.PLANNED && it.counts })
        val done = Ops.payPlanned(d, d.planned.single().id, today)
        assertEquals(480_000L, bal(done, "k1"))
        assertEquals(20_000L, bal(done, "k2") - bal(d, "k2"))
        assertEquals(0L, Ledger(done, today).let { it.monthStats(it.curMonth).spentCents })
        assertEquals(500_000L, bal(Ops.unpayPlanned(done, d.planned.single().id), "k1"))
    }
    @Test fun plannedLoanIsOwedOnceGiven() {
        val d = Later.ask(base(), Tx(0, TxKind.LEND, 5_000, "Hans", "k1", day, memo = "for the train"), "Lend to Hans", day, today = today)
        val done = Ops.payPlanned(d, d.planned.single().id, today)
        val o = done.owed.single()
        assertEquals("Hans", o.name); assertTrue(o.lent)
        assertEquals("for the train", done.txs.single { it.kind == TxKind.LEND }.memo)
    }
    @Test fun expectedMoneyKeepsItsNoteAndCategory() {
        val d = Later.ask(base(), Tx(0, TxKind.IN, 5_000, "Grandma", "k1", day, "in_gift", memo = "Birthday"), "Grandma", day, today = today)
        val done = Ops.settleOwed(d, d.owed.single().id, today)
        val t = done.txs.single { it.kind == TxKind.IN }
        assertEquals("in_gift", t.categoryId); assertEquals("Birthday", t.memo)
    }
    @Test fun openingAndChangingAnItem() {
        var d = Later.ask(base(), Tx(0, TxKind.OUT, 8_000, "Gift", "k1", day, "family"), "Gift", day, today = today)
        val id = d.planned.single().id
        assertEquals("family", Later.entryOf(d, id, today)?.categoryId)
        // Without a category it stays a bill that isn't counted.
        d = Later.change(d, id, Tx(0, TxKind.BILL, 9_000, "Gift", "k1", day), "Gift for Dad", null, emptyList(), today)
        assertNull(d.planned.single().categoryId); assertNull(d.planned.single().date)
        assertEquals(TxKind.BILL, Ops.payPlanned(d, id, today).txs.last().kind)
        // Switched to money coming in: it moves to the expected list.
        val e = Later.change(d, id, Tx(0, TxKind.IN, 9_000, "Gift", "k1", day, "in_gift"), "Gift", day, emptyList(), today)
        assertTrue(e.planned.isEmpty()); assertEquals(9_000L, e.owed.single().amountCents)
        // Paid from the form with a changed amount.
        val p = Later.done(d, id, Tx(0, TxKind.OUT, 7_500, "Gift", "k1", day, "family"), "Gift", emptyList(), today, today)
        assertEquals(492_500L, bal(p, "k1")); assertTrue(p.planned.single().done)
        assertNull(Later.entryOf(p, id, today))
    }
    @Test fun oldPlannedItemsStillWork() {
        val d = Ops.addPlanned(base(), "Old", 1_000, "k1", day, "groc")
        val e = Later.entryOf(d, d.planned.single().id, today)
        assertNotNull(e); assertEquals("Old", e!!.title); assertEquals(1_000L, e.amountCents)
    }
    @Test fun changedPriceKeepsTheForeignAmountInStep() {
        val b = base().let { it.copy(settings = it.settings.copy(rates = mapOf("USD" to 1.1))) }
        val d = Later.ask(b, Tx(0, TxKind.OUT, 10_000, "Hotel", "k1", day, "transport", fx = Fx("USD", 11_000, 1.1)), "Hotel", day, today = today)
        // The rate moved: the dollars stay, the euros follow.
        val moved = d.copy(settings = d.settings.copy(rates = mapOf("USD" to 1.0)))
        val t = Ops.payPlanned(moved, d.planned.single().id, today).txs.last()
        assertEquals(11_000L, t.amountCents); assertEquals(11_000L, t.fx?.cents)
        val t2 = Ops.payPlanned(d, d.planned.single().id, today, amount = 5_000).txs.last()
        assertEquals(5_000L, t2.amountCents); assertEquals(5_500L, t2.fx?.cents)
    }

    // ---- 4A ----
    @Test fun lastUsedNamesForEveryKind() {
        var d = base()
        d = Ops.addTx(d, Tx(0, TxKind.IN, 5_000, "Grandma", "k1", today.minusDays(3), "in_gift")).first
        d = Ops.addTx(d, Tx(0, TxKind.IN, 2_000, "eBay", "k2", today, "in_sold")).first
        d = Ops.addTx(d, Tx(0, TxKind.MOVE, 1_000, "", "k1", today, toAccountId = "k2")).first
        d = Ops.addTx(d, Tx(0, TxKind.MOVE, 1_000, "", "k1", today, toAccountId = "k2")).first
        d = Ops.lend(d, "Hans", 1_000, "k1", today)
        assertEquals(listOf("eBay", "Grandma"), Favs.recentIn(d, today).map { it.name })
        assertEquals("in_gift", Favs.recentIn(d, today)[1].categoryId)
        assertEquals(listOf("k1" to "k2"), Favs.recentMoves(d, today))
        assertEquals(listOf("Hans"), Favs.recentPeople(d, today))
    }
}
