package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class PartnerTest {
    private val today = LocalDate.of(2026, 12, 14)
    private var clock = 1_000_000L
    private fun now() = ++clock * 1000

    /** Two paired phones: Paul shares Konto 1, Anna scanned his code. */
    private fun pair(): Pair<WalletData, WalletData> {
        val key = Partner.newKey()
        var paul = Partner.start(WalletData.fresh(today), "Paul")
        paul = Partner.setAccount(paul, "k1", true)
        val p = Partner.parsePair(Partner.pairText(paul.share!!, key))!!
        assertTrue(p.key.contentEquals(key))
        assertEquals("Paul", p.name)
        val anna = Partner.join(WalletData.fresh(today), p, "Anna")
        return paul to anna
    }

    /** One Nearby sync: both build their packet, then both take in the other's. */
    private fun sync(a: WalletData, b: WalletData): Pair<WalletData, WalletData> {
        val (a1, pa) = Partner.packet(a, now(), today)
        val (b1, pb) = Partner.packet(b, now(), today)
        val ra = Partner.apply(a1, pb, now())
        val rb = Partner.apply(b1, pa, now())
        assertNull(ra.error); assertNull(rb.error)
        return ra.data to rb.data
    }

    private fun joint(d: WalletData) = d.accounts.first { it.shareId != null }

    @Test fun entriesTravelBothWaysAndEditsAndDeletesFollow() {
        var (paul, anna) = pair()
        paul = Ops.addTx(paul, Tx(0, TxKind.OUT, 3420, "Rewe", "k1", today, "groc")).first
        paul = Ops.addTx(paul, Tx(0, TxKind.OUT, 999, "Private", "k2", today, "groc")).first
        sync(paul, anna).let { paul = it.first; anna = it.second }

        // Anna got the shared account and only the entry in it, marked as Paul's.
        val j = joint(anna)
        assertEquals("Konto 1", j.name)
        val rewe = anna.txs.single { it.accountId == j.id }
        assertEquals(3420L, rewe.amountCents)
        assertTrue(Partner.isPartners(anna, rewe))
        assertEquals("Paul", anna.share!!.partnerName)
        assertEquals(anna.share!!.me, paul.share!!.partnerId)

        // Anna adds one and changes Paul's; both reach Paul.
        anna = Ops.addTx(anna, Tx(0, TxKind.OUT, 480, "Bäckerei", j.id, today, "eat")).first
        anna = Ops.updateTx(anna, rewe.copy(amountCents = 3520))
        sync(paul, anna).let { paul = it.first; anna = it.second }
        assertEquals(3520L, paul.txs.first { it.title == "Rewe" }.amountCents)
        assertNull(paul.txs.first { it.title == "Rewe" }.sid)
        assertEquals(480L, paul.txs.first { it.title == "Bäckerei" }.amountCents)
        assertEquals("k1", paul.txs.first { it.title == "Bäckerei" }.accountId)

        // A second sync with nothing new changes nothing.
        val before = paul.txs to anna.txs
        sync(paul, anna).let { paul = it.first; anna = it.second }
        assertEquals(before, paul.txs to anna.txs)

        // Paul deletes the bakery entry: gone on Anna's phone too.
        paul = Ops.deleteTx(paul, paul.txs.first { it.title == "Bäckerei" }.id)
        sync(paul, anna).let { paul = it.first; anna = it.second }
        assertTrue(anna.txs.none { it.title == "Bäckerei" })
        assertEquals(1, anna.txs.size)
    }

    @Test fun movesToPrivateAccountsArriveAsLockedCorrection() {
        var (paul, anna) = pair()
        paul = Ops.addTx(paul, Tx(0, TxKind.MOVE, 10000, "To savings", "k1", today, toAccountId = "k2")).first
        sync(paul, anna).let { paul = it.first; anna = it.second }
        val t = anna.txs.single()
        assertEquals(TxKind.ADJ, t.kind)
        assertEquals(-10000L, t.amountCents)
        assertTrue(t.ro)
        assertEquals(-10000L, Ledger(anna, today).balance(joint(anna).id) - joint(anna).openingCents)
    }

    @Test fun switchingAnAccountOffRemovesThePartnersCopyAndKeepsMine() {
        var (paul, anna) = pair()
        paul = Ops.addTx(paul, Tx(0, TxKind.OUT, 500, "Kiosk", "k1", today, "groc")).first
        sync(paul, anna).let { paul = it.first; anna = it.second }
        val before = Ledger(paul, today).balance("k1")
        paul = Partner.setAccount(paul, "k1", false)
        sync(paul, anna).let { paul = it.first; anna = it.second }
        sync(paul, anna).let { paul = it.first; anna = it.second }
        // Audit 4 pick 1A: Anna's copy goes, Paul keeps one account with all entries (no duplicate).
        assertEquals(0, anna.txs.size)
        assertTrue(anna.accounts.none { it.fromPartner })
        assertEquals(1, paul.txs.size)
        assertEquals(before, Ledger(paul, today).balance("k1"))
        assertEquals(paul.accounts.size, paul.accounts.map { it.name }.toSet().size)
    }

    @Test fun sharedBudgetCountsOnlySharedCategories() {
        var (paul, anna) = pair()
        paul = Partner.setCategory(paul, "groc", true)
        anna = Partner.setCategory(anna, "groc", true)
        // Paul: groceries from his own account (budget only), clothes from the joint one (balance only for Anna).
        paul = Ops.addTx(paul, Tx(0, TxKind.OUT, 2000, "Lidl", "k2", today, "groc")).first
        paul = Ops.addTx(paul, Tx(0, TxKind.OUT, 7000, "Shoes", "k1", today, "clothes")).first
        sync(paul, anna).let { paul = it.first; anna = it.second }
        val st = Ledger(anna, today).monthStats(YearMonth.from(today))
        assertEquals(2000L, st.spentCents)
        assertEquals(2000L, st.byCategory.first { it.category.id == "groc" }.spentCents)
        assertEquals(1, anna.txs.size)
    }

    @Test fun lockedPacketsOnlyOpenWithTheKey() {
        val key = Partner.newKey()
        val box = Partner.seal(key, "{\"v\":1}")
        assertEquals("{\"v\":1}", Partner.open(key, box))
        assertNull(Partner.open(Partner.newKey(), box))
        val bad = box.copyOf().also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() }
        assertNull(Partner.open(key, bad))
        assertEquals(4, Partner.pictures(key).size)
        assertEquals(Partner.pictures(key), Partner.pictures(key.copyOf()))
    }

    @Test fun packetsFromOtherPhonesAreRefused() {
        val (paul, anna) = pair()
        val stranger = Partner.start(WalletData.fresh(today), "X")
        val (_, pk) = Partner.packet(stranger, now(), today)
        assertNotNull(Partner.apply(anna, pk, now()).error)
        // Paul's own file in the shared folder is skipped without an error.
        val (_, own) = Partner.packet(paul, now(), today)
        assertEquals(0, Partner.apply(paul, own, now()).changed)
    }

    @Test fun stateSurvivesTheWalletFileAndRemoveForgets() {
        var (paul, anna) = pair()
        paul = Ops.addTx(paul, Tx(0, TxKind.OUT, 500, "Kiosk", "k1", today, "groc")).first
        sync(paul, anna).let { paul = it.first; anna = it.second }
        val back = WalletJson.read(WalletJson.write(anna), today)
        assertEquals(anna.share, back.share)
        assertEquals(anna.txs.single().sid, back.txs.single().sid)
        assertEquals(joint(anna).shareId, joint(back).shareId)
        val gone = Partner.remove(back)
        assertNull(gone.share)
        // Pick 2A: the ids stay for pairing again with the same partner; the entries become editable.
        assertEquals(back.share!!.me, gone.pastShare!!.me)
        assertTrue(gone.txs.none { it.ro })
    }
}
