package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** Audit round 4 pick 27A: Quick log shows favourites first; one with a price books at once. */
class Audit4QuickLogTest {
    private val today = LocalDate.of(2026, 12, 15)

    @Test fun favouritesComeFirstAndPricedOnesBook() {
        var d = WalletData.fresh(today)
        val cat = d.categories.first { !it.isIncome && it.id != "other" }.id
        d = Favs.star(d, "Bäcker", cat, null, 350)
        d = Favs.star(d, "Tanken", null, null, null)
        val items = WidgetData.quickItems(Ledger(d, today), today, 4)
        assertEquals(listOf("Tanken", "Bäcker"), items.take(2).map { it.fav?.name })
        assertEquals(cat, items[1].category.id)
        assertEquals(4, items.size)
        assertNull(items[2].fav)

        val (d2, t) = Favs.book(d, "bäcker", today)!!
        assertEquals(350L, t.amountCents)
        assertEquals(TxKind.OUT, t.kind)
        assertEquals(cat, t.categoryId)
        assertEquals(d.settings.defaultAccountId, t.accountId)
        assertEquals(d.txs.size + 1, d2.txs.size)
        assertNull(Favs.book(d, "Tanken", today)) // no price: opens + instead
    }
}
