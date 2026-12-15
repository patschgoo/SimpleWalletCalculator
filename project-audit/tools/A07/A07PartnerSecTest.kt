package app.simplewallet.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** A07 audit probes (round 4). Drive the real core Partner code. */
class A07PartnerSecTest {
    private val today = LocalDate.of(2026, 12, 14)
    private var clock = 1_000_000L
    private fun now() = ++clock * 1000

    private fun pair(): Triple<WalletData, WalletData, ByteArray> {
        val key = Partner.newKey()
        var paul = Partner.start(WalletData.fresh(today), "Paul")
        paul = Partner.setAccount(paul, "k1", true)
        val p = Partner.parsePair(Partner.pairText(paul.share!!, key))!!
        val anna = Partner.join(WalletData.fresh(today), p, "Anna")
        return Triple(paul, anna, key)
    }

    private fun sync(a: WalletData, b: WalletData): Pair<WalletData, WalletData> {
        val (a1, pa) = Partner.packet(a, now(), today)
        val (b1, pb) = Partner.packet(b, now(), today)
        val ra = Partner.apply(a1, pb, now())
        val rb = Partner.apply(b1, pa, now())
        assertNull(ra.error); assertNull(rb.error)
        return ra.data to rb.data
    }

    private fun bal(d: WalletData, acct: String) = Ledger(d, today).balance(acct)

    /** Paul switches Konto 1 back to "Only on this phone", then the two phones sync once more. */
    @Test fun unshareThenSync_movesPrivateEntriesIntoANewDuplicateAccount() {
        var (paul, anna, _) = pair()
        paul = Ops.addTx(paul, Tx(0, TxKind.OUT, 3420, "Rewe", "k1", today, "groc")).first
        paul = Ops.addTx(paul, Tx(0, TxKind.OUT, 1500, "Apotheke", "k1", today, "health")).first
        sync(paul, anna).let { paul = it.first; anna = it.second }
        val k1Before = bal(paul, "k1")
        val accountsBefore = paul.accounts.size
        println("before unshare: accounts=${paul.accounts.map { it.id + "/" + it.name + "/" + it.shareId }} k1=$k1Before")

        paul = Partner.setAccount(paul, "k1", false)               // the toggle in SettingsSharePage
        sync(paul, anna).let { paul = it.first; anna = it.second }

        println("after unshare+sync: accounts=${paul.accounts.map { it.id + "/" + it.name + "/" + it.shareId }}")
        println("txs=${paul.txs.map { "${it.id}:${it.title}@${it.accountId}" }}  k1=${bal(paul, "k1")}")
        // Expected: nothing changes on Paul's phone. Observed:
        assertEquals("a new account appeared", accountsBefore + 1, paul.accounts.size)
        assertTrue("Paul's own entries left Konto 1", paul.txs.none { it.accountId == "k1" })
        assertEquals("Konto 1 balance jumped back by the moved spending", k1Before + 3420 + 1500, bal(paul, "k1"))
    }

    /** After unsharing, Anna deletes "her copy" of Paul's entry: Paul's private entry is deleted too. */
    @Test fun unshareThenPartnerDelete_deletesEntryInPrivateAccount() {
        var (paul, anna, _) = pair()
        paul = Ops.addTx(paul, Tx(0, TxKind.OUT, 3420, "Rewe", "k1", today, "groc")).first
        sync(paul, anna).let { paul = it.first; anna = it.second }
        paul = Partner.setAccount(paul, "k1", false)
        // Paul syncs once without Anna changing anything would already move it; here Anna deletes first.
        val copy = anna.txs.single { it.title == "Rewe" }
        anna = Ops.deleteTx(anna, copy.id)
        sync(paul, anna).let { paul = it.first; anna = it.second }
        println("paul txs after partner delete: ${paul.txs.map { "${it.title}@${it.accountId}" }}")
        assertTrue("Paul's private Rewe entry deleted by the partner", paul.txs.none { it.title == "Rewe" })
    }

    /** A packet naming "<my id>:<n>" reaches ANY local entry n, even one in an account never shared (key holder only). */
    @Test fun ownSidReachesAnyLocalEntry() {
        var (paul, anna, _) = pair()
        paul = Ops.addTx(paul, Tx(0, TxKind.OUT, 999, "Private", "k2", today, "groc")).first
        val priv = paul.txs.single { it.title == "Private" }
        sync(paul, anna).let { paul = it.first; anna = it.second }
        val (_, pkt) = Partner.packet(anna, now(), today)
        val o = JSONObject(pkt)
        o.put("gone", JSONObject().put("${paul.share!!.me}:${priv.id}", now() + 10_000))
        val r = Partner.apply(paul, o.toString(), now())
        println("private entry present after crafted gone: ${r.data.txs.any { it.id == priv.id }} changed=${r.changed}")
        assertTrue(r.data.txs.none { it.id == priv.id })
    }

    /** Replaying an older packet of the partner (e.g. an old file put back into the shared folder) changes nothing. */
    @Test fun replayOfOldPacketIsHarmless() {
        var (paul, anna, key) = pair()
        paul = Ops.addTx(paul, Tx(0, TxKind.OUT, 3420, "Rewe", "k1", today, "groc")).first
        sync(paul, anna).let { paul = it.first; anna = it.second }
        val (anna1, oldPkt) = Partner.packet(anna, now(), today); anna = anna1
        val oldSealed = Partner.seal(key, oldPkt)
        // Anna edits then deletes the entry; Paul takes both in.
        val copy = anna.txs.single { it.title == "Rewe" }
        anna = Ops.updateTx(anna, copy.copy(amountCents = 4000))
        sync(paul, anna).let { paul = it.first; anna = it.second }
        anna = Ops.deleteTx(anna, anna.txs.single { it.title == "Rewe" }.id)
        sync(paul, anna).let { paul = it.first; anna = it.second }
        assertTrue(paul.txs.none { it.title == "Rewe" })
        val r = Partner.apply(paul, Partner.open(key, oldSealed)!!, now())
        println("replay: changed=${r.changed} error=${r.error} rewe back=${r.data.txs.any { it.title == "Rewe" }}")
        assertEquals(0, r.changed)
    }

    /** Tampered or foreign-key packets do not open. */
    @Test fun tamperAndWrongKey() {
        val k = Partner.newKey()
        val s = Partner.seal(k, "{\"v\":1}")
        assertEquals("{\"v\":1}", Partner.open(k, s))
        val t = s.copyOf(); t[t.size - 1] = (t[t.size - 1].toInt() xor 1).toByte()
        assertNull(Partner.open(k, t))
        assertNull(Partner.open(Partner.newKey(), s))
    }

    /** The 4 pictures carry 20 bits: a key with the same pictures as a given one is found by brute force quickly. */
    @Test fun picturesCollisionCost() {
        val target = Partner.pictures(Partner.newKey())
        val t0 = System.nanoTime()
        var n = 0L
        while (true) { n++; if (Partner.pictures(Partner.newKey()) == target) break; if (n > 20_000_000) break }
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("pictures collision after $n keys in $ms ms (expected ~1,048,576)")
    }

    /** Packets of partner's ver far in the future: later local edits still win (Lamport-style +1). */
    @Test fun futureVersionDoesNotFreezeLocalEdits() {
        var (paul, anna, _) = pair()
        paul = Ops.addTx(paul, Tx(0, TxKind.OUT, 3420, "Rewe", "k1", today, "groc")).first
        sync(paul, anna).let { paul = it.first; anna = it.second }
        val (_, pkt) = Partner.packet(anna, now(), today)
        val o = JSONObject(pkt)
        val items = o.getJSONArray("items")
        for (i in 0 until items.length()) items.getJSONObject(i).put("ver", Long.MAX_VALUE - 5).put("amt", 1)
        val r = Partner.apply(paul, o.toString(), now())
        paul = r.data
        val sid = paul.share!!.stamps.keys.first()
        println("stamp after future ver: ${paul.share!!.stamps[sid]}")
        paul = Ops.updateTx(paul, paul.txs.single { it.title == "Rewe" }.copy(amountCents = 5000))
        val (p2, _) = Partner.packet(paul, now(), today)
        println("stamp after local edit: ${p2.share!!.stamps[sid]}")
    }

    /** Both remove the pairing, then pair again and share the same account: what does Anna's phone hold? */
    @Test fun repairAfterRemove_partnerSideDuplicates() {
        var (paul, anna, _) = pair()
        paul = Ops.addTx(paul, Tx(0, TxKind.OUT, 3420, "Rewe", "k1", today, "groc")).first
        sync(paul, anna).let { paul = it.first; anna = it.second }
        val annaTotal1 = Ledger(anna, today).totalOn(today)
        paul = Partner.remove(paul); anna = Partner.remove(anna)
        val key = Partner.newKey()
        paul = Partner.setAccount(Partner.start(paul, "Paul"), "k1", true)
        anna = Partner.join(anna, Partner.parsePair(Partner.pairText(paul.share!!, key))!!, "Anna")
        sync(paul, anna).let { paul = it.first; anna = it.second }
        println("re-pair: anna accounts=${anna.accounts.map { it.id + "/" + it.name + "/" + it.shareId }} txs=${anna.txs.map { it.title + "@" + it.accountId }}")
        println("re-pair: anna total before=${annaTotal1} after=${Ledger(anna, today).totalOn(today)}; paul txs=${paul.txs.map { it.title + "@" + it.accountId }}")
    }

    /** One packet from a phone whose clock ran years ahead freezes the shared budget (time > budgetAt check). */
    @Test fun futureClockFreezesSharedBudget() {
        var (paul, anna, _) = pair()
        paul = Partner.setCategory(paul, "groc", true); anna = Partner.setCategory(anna, "groc", true)
        anna = Ops.addTx(anna, Tx(0, TxKind.OUT, 1000, "Edeka", "k2", today, "groc")).first
        val (_, p1) = Partner.packet(anna, 4_000_000_000_000L, today)   // clock in 2096
        paul = Partner.apply(paul, p1, now()).data
        anna = Ops.addTx(anna, Tx(0, TxKind.OUT, 5000, "Aldi", "k2", today, "groc")).first
        val (_, p2) = Partner.packet(anna, now(), today)                // clock fixed
        paul = Partner.apply(paul, p2, now()).data
        println("shared budget after fixed clock: ${paul.share!!.budget.map { it.cents }} budgetAt=${paul.share!!.budgetAt}")
    }
}
