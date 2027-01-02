package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** The four ideas of 2 January (picks 1A, 2B, 3A, 4A). */
class JanPicksTest {
    private val dec = LocalDate.of(2026, 12, 20)
    private val jan = LocalDate.of(2027, 1, 2)
    private fun file(d: WalletData) = WalletJson.read(WalletJson.write(d), dec)

    /** 16.340 € on Konto 1 at the end of December, 16.000 € kept. */
    private fun keep(): WalletData {
        val d = Ops.finishSetup(WalletData.fresh(dec), listOf(
            Ops.SetupAccount("Konto 1", AccountKind.BANK, SavingsMode.PART, 1_634_000),
            Ops.SetupAccount("Konto 2", AccountKind.BANK, SavingsMode.PART, 50_000)
        ), LimitMode.KEEP, 1_650_000).copy(lastSeenMonth = "2026-12")
        return Goals.add(d, "Holiday", 100_000, null, null, 0xFF0284C7)
    }
    private fun left(d: WalletData, on: LocalDate) = Ledger(d, on).barStats.leftCents
    private fun k(d: WalletData, i: Int) = d.accounts[i].id

    @Test fun monthEndCountsAsSaved() {
        val d = Ops.addTx(keep(), Tx(0, TxKind.IN, 200_000, "Pay", k(keep(), 0), jan, categoryId = MoneyIn.SALARY)).first
        val w = Ops.pendingWrapUp(d, jan)!!
        assertEquals(34_000L, w.leftover)
        val g = d.goals.single().id
        assertEquals(listOf(g, MonthRest.SAVE), MonthRest.targets(d, w, jan))
        assertEquals(234_000L, left(d, jan))
        val shown = KeepSaving.shown(Ledger(d, jan))
        for (to in listOf(g, MonthRest.SAVE)) {
            val a = MonthRest.apply(d, w, to, jan)
            assertEquals(200_000L, left(a, jan)); assertEquals(34_000L, Ledger(a, jan).barStats.asideCents)
            assertEquals(shown + 34_000, KeepSaving.shown(Ledger(a, jan)))
            assertNull(Ops.pendingWrapUp(a, jan))
            // Less of it, and always by itself with Undo.
            assertEquals(224_000L, left(MonthRest.apply(d, w, to, jan, 10_000), jan))
            val auto = MonthRest.auto(d.copy(settings = d.settings.copy(restTo = to)), jan)
            assertEquals(34_000L, auto.restDone!!.cents); assertTrue(MonthRest.canUndo(auto, jan))
            assertEquals(234_000L, left(MonthRest.undo(auto, jan), jan))
        }
    }

    @Test fun monthEndNeverTakesWhatYouKeep() {
        // 300 € of the 340 € are gone again on the first day.
        val d = Ops.addTx(keep(), Tx(0, TxKind.OUT, 30_000, "Shop", k(keep(), 0), jan, categoryId = "groc")).first
        val w = Ops.pendingWrapUp(d, jan)!!
        assertEquals(4_000L, MonthRest.room(d, w, MonthRest.SAVE, jan))
        assertEquals(0L, left(MonthRest.apply(d, w, MonthRest.SAVE, jan), jan))
        val none = Ops.addTx(d, Tx(0, TxKind.OUT, 10_000, "Shop", k(d, 0), jan, categoryId = "groc")).first
        assertTrue(MonthRest.targets(none, w, jan).isEmpty())
        assertTrue(MonthRest.targets(d.copy(settings = d.settings.copy(travelMode = true)), w, jan).isEmpty())
    }

    /** Konto 1 has 250 €, 200 € of it for the holiday; Konto 2 has 500 €. */
    private fun aside(): Pair<WalletData, String> {
        var d = Ops.finishSetup(WalletData.fresh(dec), listOf(
            Ops.SetupAccount("Konto 1", AccountKind.BANK, SavingsMode.PART, 25_000),
            Ops.SetupAccount("Konto 2", AccountKind.BANK, SavingsMode.PART, 50_000)
        ), LimitMode.SPEND, 100_000)
        d = Goals.add(d, "Holiday", 100_000, null, null, 0xFF0284C7)
        val g = d.goals.single().id
        return Goals.putIn(d, g, 20_000, k(d, 0), dec) to g
    }

    @Test fun purchaseFromSetAsideMoney() {
        val (d, g) = aside()
        val l = Ledger(d, dec)
        assertNull(AsidePay.ask(l, k(d, 0), 5_000)); assertNull(AsidePay.ask(l, k(d, 1), 90_000))
        val a = AsidePay.ask(l, k(d, 0), 9_000)!!
        assertEquals(5_000L, a.free); assertEquals(4_000L, a.short); assertEquals(k(d, 1), a.other)
        val b = Ops.addTx(AsidePay.release(d, a, a.parts.single(), dec), Tx(0, TxKind.OUT, 9_000, "Shoes", k(d, 0), dec, categoryId = "shop")).first
        assertEquals(16_000L, Goals.held(Ledger(b, dec), b.goals.single { it.id == g }))
        assertEquals(0L, Ledger(b, dec).free(k(b, 0)))
        assertTrue(Health.check(b, dec).isEmpty())
        assertEquals(91_000L, left(b, dec))
        // More than the account has: only what is set aside can be freed.
        assertEquals(20_000L, AsidePay.ask(l, k(d, 0), 40_000)!!.short)
        // All of it set aside, a bit in no goal: the rest comes from the goal.
        val m = Ops.putAside(d, k(d, 0), 3_000, dec)
        val am = AsidePay.ask(Ledger(m, dec), k(m, 0), 7_000)!!
        assertEquals(listOf<String?>(null, g), am.parts.map { it.goalId }); assertEquals(5_000L, am.short)
        val r = AsidePay.release(m, am, am.parts[0], dec)
        assertEquals(0L, Ledger(r, dec).savedPart(k(m, 0))); assertEquals(18_000L, Goals.held(Ledger(r, dec), r.goals.single()))
    }

    @Test fun plannedWithoutADate() {
        var d = Ops.addPlanned(keep(), "New tyres", 24_000, k(keep(), 0), null)
        d = Ops.addPlanned(d, "Gift", 2_000, k(d, 0), jan)
        val s = file(NoDate.stamp(d, dec))
        assertEquals(dec, s.planned[0].since); assertNull(s.planned[1].since)
        assertEquals(s, NoDate.stamp(s, jan))
        assertNull(NoDate.toAsk(Ledger(s, LocalDate.of(2027, 2, 19))))
        val feb = LocalDate.of(2027, 2, 20)
        val p = NoDate.toAsk(Ledger(s, feb))!!
        assertEquals("New tyres", p.name); assertEquals(2, NoDate.months(p, feb))
        val still = file(NoDate.still(s, p.id, feb))
        assertNull(NoDate.toAsk(Ledger(still, feb.plusMonths(1))))
        assertEquals(4, NoDate.months(NoDate.toAsk(Ledger(still, feb.plusMonths(2)))!!, feb.plusMonths(2)))
        val day = NoDate.setDay(s, p.id, feb.plusDays(3))
        assertNull(NoDate.toAsk(Ledger(day, feb))); assertTrue(Ledger(day, feb).held(day.planned[0]))
        // Borrowed money and hidden payments are never asked about.
        val owe = NoDate.stamp(Ops.borrow(keep(), "Anna", "Pay back Anna", 5_000, k(d, 0), dec), dec)
        assertNotNull(owe.planned.single().since); assertNull(NoDate.toAsk(Ledger(owe, feb)))
        assertNull(NoDate.toAsk(Ledger(s.copy(hidden = setOf("p:${p.id}")), feb)))
    }

    @Test fun oldPurchaseAfterAFreshStart() {
        val d0 = keep()
        fun buy(d: WalletData, c: Long, on: LocalDate) = Ops.addTx(d, Tx(0, TxKind.OUT, c, "x", k(d, 0), on, categoryId = "groc")).first
        val d = Fresh.start(buy(d0, 10_000, dec), dec)
        assertEquals(5_000L to 19_000L, Fresh.lateSpend(d, buy(d, 5_000, dec.minusDays(5)), dec))
        assertNull(Fresh.lateSpend(d, buy(d, 5_000, dec), dec))
        assertNull(Fresh.lateSpend(d0, buy(d0, 5_000, dec.minusDays(5)), dec))
    }
}
