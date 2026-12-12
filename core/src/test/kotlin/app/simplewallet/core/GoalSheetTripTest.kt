package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Round-3 picks 1 A (LOGIC-005), 8 A (goal entry Undo) and 12 A (trip uses picked set-aside money). */
class GoalSheetTripTest {
    private val day = LocalDate.of(2026, 12, 10)

    private fun setUp(): WalletData = Ops.finishSetup(
        WalletData.fresh(day),
        listOf(
            Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000),
            Ops.SetupAccount("Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, 820_000)
        ),
        LimitMode.SPEND, 80_000
    )

    @Test fun savingsAccountGoalDoesNotCountOtherGoalsMoney() {
        var d = setUp()
        val tg = d.accounts[1].id
        d = Goals.add(d, "Emergency", 1_000_000, null, tg, 0)
        d = Goals.add(d, "Car", 500_000, null, null, 0)
        val em = d.goals[0].id
        val car = d.goals[1].id
        d = Goals.putIn(d, car, 300_000, tg, day)
        val l = Ledger(d, day)
        // 8.200 € in Tagesgeld: 3.000 € are the car's, so the emergency fund has 5.200 €, not 8.200 €.
        assertEquals(520_000L, Goals.shown(l, d.goals.first { it.id == em }))
        assertEquals(520_000L, Goals.progress(l, d.goals.first { it.id == em }))
        assertEquals(300_000L, Goals.shown(l, d.goals.first { it.id == car }))
        val sum = d.goals.sumOf { Goals.shown(l, it) }
        assertTrue(sum <= l.savingsOf(tg))
        assertEquals(480_000L, Goals.room(l, d.goals.first { it.id == em }))
    }

    @Test fun savingsGoalOnEverydayAccountCountsOnlyItsPlainPart() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Goals.add(d, "Cushion", 100_000, null, giro, 0)
        d = Goals.add(d, "Phone", 90_000, null, null, 0)
        d = Ops.putAside(d, giro, 50_000, day)
        d = Goals.putIn(d, d.goals[1].id, 40_000, giro, day)
        val l = Ledger(d, day)
        assertEquals(50_000L, Goals.shown(l, d.goals[0]))
        assertFalse(Goals.reached(l, d.goals[0]))
        assertEquals(90_000L, l.savingsOf(giro))
    }

    @Test fun goalEntryUndo() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Goals.add(d, "Japan trip", 200_000, null, null, 0)
        val g = d.goals[0].id
        d = Goals.putIn(d, g, 50_000, giro, day)
        val put = d.txs.last()
        assertEquals(g, Goals.ofEntry(d, put)?.id)
        assertTrue(Goals.canUndo(d, put, day))
        d = Goals.putIn(d, g, 20_000, giro, day)
        d = Goals.takeOut(d, g, 10_000, null, day)
        val rel = d.txs.last()
        assertTrue(rel.amountCents < 0)
        assertTrue(Goals.canUndo(d, rel, day))
        d = Goals.undo(d, rel.id, day)
        assertEquals(70_000L, Goals.held(Ledger(d, day), d.goals[0]))
        d = Goals.undo(d, put.id, day)
        assertEquals(20_000L, Goals.held(Ledger(d, day), d.goals[0]))
        assertEquals(280_000L, Ledger(d, day).free(giro))
        // Once the money is spent, an old Set aside can't be undone.
        d = Goals.putIn(d, g, 30_000, giro, day)
        val late = d.txs.last()
        d = Goals.spend(d, g, "shop", day)
        assertFalse(Goals.canUndo(d, late, day))
        assertEquals(d, Goals.undo(d, late.id, day))
        // Internal entries (Spent, Keep) have no goal sheet.
        assertNull(Goals.ofEntry(d, d.txs.first { it.kind == TxKind.GOAL && it.title == Goals.INTERNAL }))
    }

    private fun tripData(): WalletData {
        var d = setUp()
        val giro = d.accounts[0].id
        val tg = d.accounts[1].id
        d = Goals.add(d, "Japan trip", 200_000, null, null, 0)
        d = Goals.add(d, "Notgroschen", 1_000_000, null, tg, 0)
        d = Goals.putIn(d, d.goals[0].id, 80_000, giro, day)
        d = Ops.putAside(d, giro, 30_000, day)
        return d
    }

    @Test fun tripSourcesAndDefaults() {
        val d = tripData()
        val l = Ledger(d, day)
        val src = Trip.sources(l)
        assertEquals(listOf(Trip.goalKey(d.goals[0].id), Trip.goalKey(d.goals[1].id), Trip.PLAIN), src.map { it.key })
        assertEquals(listOf(80_000L, 820_000L, 30_000L), src.map { it.cents })
        assertEquals(listOf(true, false, false), src.map { Trip.defaultOn(it) })
        assertEquals(listOf(d.accounts[0].id), src[2].accountIds)
    }

    @Test fun tripUsesOnlyPickedMoneyAndSpendsItDown() {
        var d = tripData()
        val giro = d.accounts[0].id
        val japan = d.goals[0].id
        val free = Ledger(d, day).free(giro)
        assertEquals(190_000L, free)
        d = Trip.start(d, setOf(Trip.goalKey(japan)), day)
        assertTrue(d.settings.travelMode)
        assertEquals(listOf(Trip.goalKey(japan)), d.settings.tripUses)
        assertEquals(80_000L, d.settings.travelBudgetCents)
        assertTrue(d.settings.tripBudgetOn)
        var l = Ledger(d, day)
        // Free money plus Japan trip; Notgroschen and the plain 300 € stay protected.
        assertEquals(270_000L, l.travelSpendable)
        // Saved and read back.
        assertEquals(d.settings.tripUses, WalletJson.read(WalletJson.write(d), day).settings.tripUses)
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 50_000, "Sushi", giro, day, categoryId = "food")).first
        l = Ledger(d, day)
        assertEquals(30_000L, l.tripLeft)
        val (after, used) = Trip.end(d, day)
        assertEquals(50_000L, used)
        assertFalse(after.settings.travelMode)
        assertNull(after.settings.tripUses)
        val la = Ledger(after, day)
        assertEquals(30_000L, Goals.held(la, after.goals[0]))
        // The trip came out of the trip money, so free money is where it was.
        assertEquals(free, la.free(giro))
        assertEquals(820_000L, Goals.shown(la, after.goals[1]))
    }

    @Test fun tripPlainMoneyAndNothingPicked() {
        var d = tripData()
        val giro = d.accounts[0].id
        d = Trip.start(d, setOf(Trip.PLAIN), day)
        assertEquals(220_000L, Ledger(d, day).travelSpendable)
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 50_000, "Hotel", giro, day, categoryId = "food")).first
        val (after, used) = Trip.end(d, day)
        assertEquals(30_000L, used)
        assertEquals(0L, Ledger(after, day).savedPart(giro))
        assertEquals(80_000L, Goals.held(Ledger(after, day), after.goals[0]))
        // Nothing picked: only free money, no trip budget set.
        var e = tripData()
        e = Trip.start(e, emptySet(), day)
        assertEquals(emptyList<String>(), e.settings.tripUses)
        assertEquals(190_000L, Ledger(e, day).travelSpendable)
        assertFalse(e.settings.tripBudgetOn)
    }

    @Test fun oldTripKeepsOldRule() {
        val d = Ops.setTravel(tripData(), true, day).first
        assertNull(d.settings.tripUses)
        assertNull(WalletJson.read(WalletJson.write(d), day).settings.tripUses)
        // All savings count, goal money stays: 3.000 € + 8.200 € − 800 € in Japan trip.
        assertEquals(1_040_000L, Ledger(d, day).travelSpendable)
    }
}
