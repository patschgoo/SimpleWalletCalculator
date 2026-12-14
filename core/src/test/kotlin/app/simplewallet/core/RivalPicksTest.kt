package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RivalPicksTest {
    private val today = LocalDate.of(2026, 12, 14)
    private fun base() = WalletData.fresh(today).copy(settings = Settings(setupDone = true))

    @Test fun noteTagsPhotoSurviveSaving() {
        val (d, t) = Ops.addTx(base(), Tx(0, TxKind.OUT, 3850, "Pizza", "k1", today, "groc", memo = "with Tom", tags = listOf("Italien 2027"), photo = "r12-1.jpg"))
        val back = WalletJson.read(WalletJson.write(d), today).txs.first { it.id == t.id }
        assertEquals("with Tom", back.memo)
        assertEquals(listOf("Italien 2027"), back.tags)
        assertEquals("r12-1.jpg", back.photo)
    }

    @Test fun unsafePhotoNamesAreDropped() {
        val (d, t) = Ops.addTx(base(), Tx(0, TxKind.OUT, 100, "x", "k1", today, "groc", photo = "../wallet.json"))
        assertNull(WalletJson.read(WalletJson.write(d), today).txs.first { it.id == t.id }.photo)
    }

    @Test fun tagTotalsAndRename() {
        var d = base()
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 3850, "Pizza", "k1", today, "groc", tags = listOf("Italien 2027"))).first
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 1000, "Museum", "k1", today, "groc", tags = listOf("italien 2027", "Kultur"))).first
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 500, "Lidl", "k1", today, "groc")).first
        assertEquals(4850L, Tags.total(d, "Italien 2027"))
        assertEquals(setOf("italien 2027", "kultur"), Tags.all(d).map { it.lowercase() }.toSet())
        d = Tags.rename(d, "Italien 2027", "Italy")
        assertEquals(4850L, Tags.total(d, "Italy"))
        assertEquals(0L, Tags.total(d, "Italien 2027"))
    }

    @Test fun splitKeepsTheTotalAndCountsEachCategory() {
        val d0 = base()
        val before = Ledger(d0, today).total
        val d = Tags.addSplit(d0, Tx(0, TxKind.OUT, 6230, "Lidl", "k1", today, "groc"), listOf("shop" to 1400L))
        val parts = d.txs.filter { it.title == "Lidl" }
        assertEquals(2, parts.size)
        assertEquals(6230L, parts.sumOf { it.amountCents })
        assertTrue(parts.all { it.group == parts.minOf { p -> p.id } })
        assertEquals(4830L, parts.first { it.categoryId == "groc" }.amountCents)
        assertEquals(before - 6230, Ledger(d, today).total)
    }

    @Test fun splitThatDoesNotFitIsOnePayment() {
        val d = Tags.addSplit(base(), Tx(0, TxKind.OUT, 1000, "Lidl", "k1", today, "groc"), listOf("shop" to 1000L))
        assertEquals(1, d.txs.count { it.title == "Lidl" })
        assertNull(d.txs.first { it.title == "Lidl" }.group)
    }
}
