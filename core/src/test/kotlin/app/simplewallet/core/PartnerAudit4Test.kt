package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Audit round 4 partner-sharing fixes (picks 1-8 of 15 Dec 2026). */
class PartnerAudit4Test {
    private val today = LocalDate.of(2026, 12, 14)
    private var clock = 2_000_000L
    private fun now() = ++clock * 1000

    private fun pair(): Pair<WalletData, WalletData> {
        val key = Partner.newKey()
        var paul = Partner.start(WalletData.fresh(today), "Paul")
        paul = Partner.setAccount(paul, "k1", true)
        val anna = Partner.join(WalletData.fresh(today), Partner.parsePair(Partner.pairText(paul.share!!, key))!!, "Anna")
        return paul to anna
    }

    private fun sync(a: WalletData, b: WalletData): Pair<WalletData, WalletData> {
        val (a1, pa) = Partner.packet(a, now(), today)
        val (b1, pb) = Partner.packet(b, now(), today)
        val ra = Partner.apply(a1, pb, now())
        val rb = Partner.apply(b1, pa, now())
        assertNull(ra.error); assertNull(rb.error)
        return ra.data to rb.data
    }

    private fun joint(d: WalletData) = d.accounts.filter { it.shareId != null }

    @Test fun stopSharingKeepsOneAccountAndPrivateEntries() { // SEC-001, pick 1A
        var (paul, anna) = pair()
        paul = Ops.addTx(paul, Tx(0, TxKind.OUT, 500, "Kiosk", "k1", today, "groc")).first
        anna = Ops.addTx(anna, Tx(0, TxKind.OUT, 900, "Own", "k1", today, "groc")).first
        sync(paul, anna).let { paul = it.first; anna = it.second }
        paul = Partner.setAccount(paul, "k1", false)
        repeat(2) { sync(paul, anna).let { paul = it.first; anna = it.second } }
        assertEquals(WalletData.fresh(today).accounts.size, paul.accounts.size)
        assertEquals(1, paul.txs.count { it.title == "Kiosk" })
        assertTrue(anna.txs.any { it.title == "Own" })
        assertTrue(anna.txs.none { it.title == "Kiosk" })
    }

    @Test fun pairingAgainReconnectsWithoutCopies() { // DATA-003, pick 2A
        var (paul, anna) = pair()
        paul = Ops.addTx(paul, Tx(0, TxKind.OUT, 500, "Kiosk", "k1", today, "groc")).first
        sync(paul, anna).let { paul = it.first; anna = it.second }
        val accounts = anna.accounts.size
        paul = Partner.remove(paul); anna = Partner.remove(anna)
        paul = Partner.start(paul, "Paul")
        anna = Partner.join(anna, Partner.parsePair(Partner.pairText(paul.share!!, Partner.newKey()))!!, "Anna")
        repeat(2) { sync(paul, anna).let { paul = it.first; anna = it.second } }
        assertEquals(accounts, anna.accounts.size)
        assertEquals(1, joint(anna).size)
        assertEquals(1, anna.txs.count { it.title == "Kiosk" })
        assertEquals(1, paul.txs.count { it.title == "Kiosk" })
    }

    @Test fun restoringAnOlderCopyDeletesNothingOnThePartner() { // DATA-001/002, pick 3A
        var (paul, anna) = pair()
        paul = Ops.addTx(paul, Tx(0, TxKind.OUT, 500, "Kiosk", "k1", today, "groc")).first
        sync(paul, anna).let { paul = it.first; anna = it.second }
        val old = paul
        paul = Ops.addTx(paul, Tx(0, TxKind.OUT, 700, "Bakery", "k1", today, "groc")).first
        anna = Ops.addTx(anna, Tx(0, TxKind.OUT, 300, "Anna's", joint(anna).single().id, today, "groc")).first
        sync(paul, anna).let { paul = it.first; anna = it.second }
        // Paul puts back the older copy: Bakery and Anna's entry are missing from it.
        paul = Partner.afterRestore(old)
        assertTrue(paul.share!!.paused)
        repeat(2) { sync(paul, anna).let { paul = it.first; anna = it.second } }
        assertTrue(anna.txs.any { it.title == "Bakery" })
        assertTrue(anna.txs.any { it.title == "Anna's" })
        assertTrue(paul.txs.any { it.title == "Anna's" })
        assertFalse(paul.share!!.paused)
        // New entries after the restore don't reuse an id the partner already knows.
        paul = Ops.addTx(paul, Tx(0, TxKind.OUT, 100, "New", "k1", today, "groc")).first
        repeat(2) { sync(paul, anna).let { paul = it.first; anna = it.second } }
        assertEquals(1, anna.txs.count { it.title == "Bakery" })
        assertEquals(1, anna.txs.count { it.title == "New" })
    }

    @Test fun restoringABalancesOnlyBackupKeepsTheSharedHistory() { // DATA-001
        var (paul, anna) = pair()
        paul = Ops.addTx(paul, Tx(0, TxKind.OUT, 500, "Kiosk", "k1", today.minusDays(3), "groc")).first
        anna = Ops.addTx(anna, Tx(0, TxKind.OUT, 300, "Anna's", "k1", today, "groc")).first
        sync(paul, anna).let { paul = it.first; anna = it.second }
        anna = Ops.addTx(anna, Tx(0, TxKind.OUT, 300, "Shared", joint(anna).single().id, today.minusDays(2), "groc")).first
        sync(paul, anna).let { paul = it.first; anna = it.second }
        val bal = Ledger(paul, today).balance("k1")
        val back = WalletJson.read(Backup.text(paul, today, 2), today)
        paul = Partner.afterRestore(back)
        repeat(3) { sync(paul, anna).let { paul = it.first; anna = it.second } }
        assertTrue(anna.txs.any { it.title == "Kiosk" })
        assertTrue(anna.txs.any { it.title == "Shared" })
        assertEquals(bal, Ledger(paul, today).balance("k1"))
        // A later change by Anna still reaches Paul.
        anna = Ops.addTx(anna, Tx(0, TxKind.OUT, 100, "Later", joint(anna).single().id, today, "groc")).first
        sync(paul, anna).let { paul = it.first; anna = it.second }
        assertTrue(paul.txs.any { it.title == "Later" })
    }

    @Test fun editManyCannotDeletePartnerLockedEntries() { // LOGIC-101, pick 4A
        var (paul, anna) = pair()
        paul = Ops.addTx(paul, Tx(0, TxKind.MOVE, 1000, "To savings", "k1", today, toAccountId = "k2")).first
        sync(paul, anna).let { paul = it.first; anna = it.second }
        val ro = anna.txs.single()
        assertTrue(Bulk.locked(ro))
        val (a2, n) = Bulk.delete(anna, setOf(ro.id))
        assertEquals(0, n)
        assertEquals(1, a2.txs.size)
    }

    @Test fun movedOutEntryStaysOnTheOwnPhone() { // DATA-004
        var (paul, anna) = pair()
        paul = Ops.addTx(paul, Tx(0, TxKind.OUT, 500, "Kiosk", "k1", today, "groc")).first
        sync(paul, anna).let { paul = it.first; anna = it.second }
        val t = paul.txs.single()
        paul = Ops.updateTx(paul, t.copy(accountId = "k2"))
        repeat(2) { sync(paul, anna).let { paul = it.first; anna = it.second } }
        assertEquals("k2", paul.txs.single().accountId)
        assertTrue(anna.txs.isEmpty())
    }

    @Test fun partnerPayNeverFillsMyGoals() { // LOGIC-103, pick 6
        var (paul, anna) = pair()
        paul = Ops.addTx(paul, Tx(0, TxKind.IN, 300000, "Salary", "k1", today, "salary")).first
        sync(paul, anna).let { paul = it.first; anna = it.second }
        val pay = anna.txs.single()
        assertTrue(Partner.isPartners(anna, pay))
    }

    @Test fun partnersSetAsideIsNotFreeHere() { // pick 7A
        var (paul, anna) = pair()
        paul = Ops.addTx(paul, Tx(0, TxKind.IN, 100000, "Pay", "k1", today)).first
        paul = Saving.setSavings(paul, "k1", true).let { it.copy(accounts = it.accounts.map { a -> if (a.id == "k1") a.copy(savings = SavingsMode.PART) else a }) }
        paul = Ops.putAside(paul, "k1", 40000, today)
        sync(paul, anna).let { paul = it.first; anna = it.second }
        val j = joint(anna).single()
        assertEquals(40000L, Partner.heldByPartner(anna, j))
        val l = Ledger(anna, today)
        assertEquals(l.balance(j.id) - 40000, l.free(j.id))
    }

    @Test fun clockAheadDoesNotFreezeTheBudget() { // SEC-006
        var (paul, anna) = pair()
        paul = Partner.setCategory(paul, "groc", true); anna = Partner.setCategory(anna, "groc", true)
        paul = Ops.addTx(paul, Tx(0, TxKind.OUT, 2000, "Lidl", "k2", today, "groc")).first
        val (p1, pk) = Partner.packet(paul, now() + 50L * 365 * 24 * 3600 * 1000, today)
        anna = Partner.apply(anna, pk, now()).data
        paul = Ops.addTx(p1, Tx(0, TxKind.OUT, 3000, "Aldi", "k2", today, "groc")).first
        sync(paul, anna).let { paul = it.first; anna = it.second }
        assertEquals(5000L, anna.share!!.budget.sumOf { it.cents })
    }
}
