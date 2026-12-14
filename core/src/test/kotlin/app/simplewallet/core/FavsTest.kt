package app.simplewallet.core

import java.time.LocalDate
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull

class FavsTest {
    private val today = LocalDate.of(2026, 12, 14)

    @Test fun recentNamesNewestFirstOncePerNameWithoutFavourites() {
        var d = WalletData.fresh(today)
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 1250, "Lidl", "k1", today.minusDays(3), "groc")).first
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 320, "Bäckerei", "cash", today.minusDays(1), "eat")).first
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 4000, "lidl ", "k1", today, "groc")).first
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 999, "Netflix", "k1", today, "subs", sourceId = "r9")).first
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 500, "Later", "k1", today.plusDays(2), "groc")).first
        assertEquals(listOf("lidl", "Bäckerei"), Favs.recent(d, today).map { it.name })
        assertEquals("cash", Favs.recent(d, today)[1].accountId)
        assertNull(Favs.recent(d, today)[0].amountCents)

        d = Favs.star(d, "Lidl", "groc", "k1", null)
        assertEquals(listOf("Bäckerei"), Favs.recent(d, today).map { it.name })
    }

    @Test fun starUpdatesAndUnstarAndJsonKeepsThem() {
        var d = WalletData.fresh(today)
        d = Favs.star(d, "Deutschlandticket", "other", "k1", 5800)
        d = Favs.star(d, "Kaffee", "other", null, null)
        d = Favs.star(d, " deutschlandticket ", "other", "k2", 6300)
        assertEquals(listOf("deutschlandticket", "Kaffee"), d.favs.map { it.name })
        assertEquals(6300L, Favs.find(d, "Deutschlandticket")?.amountCents)

        val back = WalletJson.read(WalletJson.write(d), today)
        assertEquals(d.favs, back.favs)

        d = Favs.unstar(d, "KAFFEE")
        assertEquals(1, d.favs.size)
        // A deleted account falls back to none.
        assertNull(Favs.all(d.copy(accounts = d.accounts.filter { it.id != "k2" })).first().accountId)
    }
}
