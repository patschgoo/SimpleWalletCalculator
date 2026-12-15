package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Audit round 4 pick 6B: goals marked "with Anna" show on both phones; each phone's money stays its own. */
class Audit4SharedGoalTest {
    private val today = LocalDate.of(2026, 12, 15)
    private var clock = 3_000_000L
    private fun now() = ++clock * 1000

    private fun sync(a: WalletData, b: WalletData): Pair<WalletData, WalletData> {
        val (a1, pa) = Partner.packet(a, now(), today)
        val (b1, pb) = Partner.packet(b, now(), today)
        val ra = Partner.apply(a1, pb, now())
        val rb = Partner.apply(b1, pa, now())
        assertNull(ra.error); assertNull(rb.error)
        return ra.data to rb.data
    }

    private fun rich(d: WalletData) = Ops.addTx(d, Tx(0, TxKind.IN, 100_000, "Lohn", "k1", today, "salary")).first

    @Test fun sharedGoalTravelsAndCountsBothParts() {
        var paul = rich(Partner.start(WalletData.fresh(today), "Paul"))
        var anna = rich(Partner.join(WalletData.fresh(today), Partner.parsePair(Partner.pairText(paul.share!!, Partner.newKey()))!!, "Anna"))
        sync(paul, anna).let { paul = it.first; anna = it.second }

        paul = Goals.add(paul, "Sofa", 120_000, null, null, 0xFF60A5FA)
        val pg = paul.goals.last()
        paul = Goals.putIn(paul, pg.id, 10_000, "k1", today)
        paul = Partner.setGoalShared(paul, pg.id, true)
        assertTrue(paul.goals.last().sid != null)
        sync(paul, anna).let { paul = it.first; anna = it.second }

        val ag = anna.goals.first { it.sid == paul.goals.last().sid }
        assertEquals("Sofa", ag.name)
        assertEquals(120_000L, ag.targetCents)
        assertEquals(10_000L, ag.partnerCents)
        anna = Goals.putIn(anna, ag.id, 5_000, "k1", today)
        sync(paul, anna).let { paul = it.first; anna = it.second }
        assertEquals(15_000L, Goals.progress(Ledger(paul, today), paul.goals.last()))
        assertEquals(15_000L, Goals.progress(Ledger(anna, today), anna.goals.first { it.id == ag.id }))
        assertEquals(10_000L, Goals.ownProgress(Ledger(paul, today), paul.goals.last()))

        // A rename on one phone reaches the other.
        paul = paul.copy(goals = paul.goals.map { if (it.id == pg.id) it.copy(name = "Sofa (grey)") else it })
        sync(paul, anna).let { paul = it.first; anna = it.second }
        assertEquals("Sofa (grey)", anna.goals.first { it.id == ag.id }.name)

        // Unsharing: Anna's copy goes and her 50 € go back to her account; Paul keeps his goal.
        val annaFreeBefore = Goals.canGive(Ledger(anna, today), "k1")
        paul = Partner.setGoalShared(paul, pg.id, false)
        sync(paul, anna).let { paul = it.first; anna = it.second }
        assertTrue(anna.goals.none { it.id == ag.id })
        assertEquals(annaFreeBefore + 5_000, Goals.canGive(Ledger(anna, today), "k1"))
        assertEquals(10_000L, Goals.progress(Ledger(paul, today), paul.goals.first { it.id == pg.id }))
        // And it doesn't come back with the next sync.
        sync(paul, anna).let { paul = it.first; anna = it.second }
        assertTrue(anna.goals.none { it.name.startsWith("Sofa") })
        // Saved and read back.
        val back = WalletJson.read(WalletJson.write(paul), today)
        assertEquals(paul.share!!.goalsGone.keys, back.share!!.goalsGone.keys)
    }
}
