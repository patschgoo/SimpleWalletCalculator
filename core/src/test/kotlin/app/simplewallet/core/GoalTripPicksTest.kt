package app.simplewallet.core

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

/** 25 Dec picks 74 to 78: goals and trips. */
class GoalTripPicksTest {
    private val day = LocalDate.of(2026, 12, 25)
    private fun base() = WalletData.fresh(day).let { d ->
        d.copy(accounts = listOf(Account("k1", "Konto 1", AccountKind.BANK, openingCents = 500_000, savings = SavingsMode.PART), Account("k2", "Konto 2", AccountKind.BANK, openingCents = 100_000, savings = SavingsMode.WHOLE)),
            settings = d.settings.copy(defaultAccountId = "k1", monthlyLimitCents = 100_000), lastSeenMonth = "2026-12", nextId = 100)
    }
    private fun WalletData.goal(name: String = "Bike", put: Long = 70_000): Pair<WalletData, String> {
        val id = "g$nextId"
        return Goals.add(this, name, 250_000, null, null, 0xFF).let { if (put > 0) Goals.putIn(it, id, put, "k1", day) else it } to id
    }
    private fun trip(d: WalletData) = WalletJson.read(WalletJson.write(d), day)

    @Test fun missesTheDate() {
        val pay = Recurring("r1", "Salary", 265_000, 1, RepeatUnit.MONTH, LocalDate.of(2027, 1, 1), "k1", 0, income = true)
        val d = base().copy(recurring = listOf(pay))
        // Four paydays until 1 May at 120 €, three until 31 March.
        val x = Goals.late(d, 48_000, 12_000, LocalDate.of(2027, 3, 31), "r1", day)!!
        assertEquals(LocalDate.of(2027, 4, 1), x.doneOn); assertEquals(16_000L, x.enough)
        assertNull(Goals.late(d, 48_000, 16_000, LocalDate.of(2027, 3, 31), "r1", day))
        assertNull(Goals.late(d, 48_000, 0, LocalDate.of(2027, 3, 31), null, day))
        assertNull(Goals.late(d, 48_000, 12_000, day, "r1", day)!!.enough)
        assertEquals(LocalDate.of(2027, 4, 25), Goals.late(base(), 48_000, 12_000, LocalDate.of(2027, 3, 31), null, day)!!.doneOn)
    }

    @Test fun boughtForLessOrMore() {
        val (d, g) = base().goal()
        val less = Goals.spendFor(d, g, 64_000, "shop", day)
        assertTrue(less.goals.single().done); assertEquals(64_000L, less.txs.single { it.kind == TxKind.OUT }.amountCents)
        val l = Ledger(less, day)
        assertEquals(436_000L, l.balance("k1")); assertEquals(436_000L, l.free("k1")); assertEquals(0L, l.goalIn("k1"))
        val more = Goals.spendFor(d, g, 80_000, "shop", day)
        assertEquals(420_000L, Ledger(more, day).free("k1"))
        assertEquals(Goals.spend(d, g, "shop", day), Goals.spendFor(d, g, 70_000, "shop", day))
    }

    @Test fun restIntoAGoalOrSavings() {
        val (d, g) = base().goal(put = 0)
        val jan = LocalDate.of(2027, 1, 2)
        val w = Ops.pendingWrapUp(d, jan)!!
        assertEquals(100_000L, w.leftover)
        assertEquals(listOf(g, MonthRest.SAVE), MonthRest.targets(d, w, jan))
        val a = MonthRest.apply(d, w, g, jan)
        assertEquals(100_000L, Goals.held(Ledger(a, jan), a.goals.single())); assertNull(Ops.pendingWrapUp(a, jan))
        assertEquals(100_000L, Ledger(MonthRest.apply(d, w, MonthRest.SAVE, jan), jan).savedPart("k1"))
    }

    @Test fun restByItselfWithUndo() {
        val (d0, g) = base().goal(put = 0)
        val jan = LocalDate.of(2027, 1, 2)
        assertEquals(d0, MonthRest.auto(d0, jan))
        for (to in listOf(g, MonthRest.SAVE)) {
            val d = d0.copy(settings = d0.settings.copy(restTo = to))
            val a = trip(MonthRest.auto(d, jan))
            assertEquals(100_000L, a.restDone!!.cents); assertEquals("2026-12", a.restDone!!.month); assertEquals(400_000L, Ledger(a, jan).free("k1"))
            assertEquals(a, MonthRest.auto(a, jan)) // once
            val u = MonthRest.undo(a, jan); assertTrue(to + a.txs + a.restDone, MonthRest.canUndo(a, jan))
            assertNull(u.restDone); assertEquals(500_000L, Ledger(u, jan).free("k1")); assertTrue(u.txs.isEmpty())
        }
        // The goal is gone: the card asks as usual.
        assertNotNull(Ops.pendingWrapUp(MonthRest.auto(d0.copy(settings = d0.settings.copy(restTo = "gone")), jan), jan))
    }

    @Test fun tripIsKept() {
        val start = LocalDate.of(2026, 12, 6)
        var d = Trip.start(base(), emptySet(), start, LocalDate.of(2026, 12, 14), "Rome")
        fun buy(c: Long, cat: String, on: Int) { d = Ops.addTx(d, Tx(0, TxKind.OUT, c, "x", "k1", LocalDate.of(2026, 12, on), categoryId = cat)).first }
        buy(1_000, "clothes", 5); buy(29_800, "clothes", 7); buy(19_600, "travel", 9); buy(11_800, "clothes", 14)
        assertFalse(Trip.asksBack(d, LocalDate.of(2026, 12, 13))); assertTrue(Trip.asksBack(d, LocalDate.of(2026, 12, 14)))
        d = trip(d)
        val (e, _) = Trip.end(d, LocalDate.of(2026, 12, 16))
        val t = trip(e).trips.single()
        assertEquals("Rome", t.name); assertEquals(LocalDate.of(2026, 12, 14), t.to); assertEquals(9, t.days)
        assertEquals(61_200L, t.cents); assertEquals(6_800L, t.perDay); assertEquals(listOf("clothes" to 41_600L, "travel" to 19_600L), t.parts)
        assertFalse(e.settings.travelMode); assertNull(e.settings.tripUntil); assertFalse(Trip.asksBack(e, day))
        assertTrue(Trip.end(Trip.start(base(), emptySet(), start), day).first.trips.isEmpty())
    }
}
