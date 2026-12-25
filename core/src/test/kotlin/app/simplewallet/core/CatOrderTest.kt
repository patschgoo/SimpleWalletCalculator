package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CatOrderTest {
    private val day = LocalDate.of(2026, 12, 1)
    private fun spend(d: WalletData, cat: String, n: Int) = (1..n).fold(d) { w, _ -> Ops.addTx(w, Tx(0, TxKind.OUT, 100, "x", "k1", day, cat)).first }
    private fun ids(d: WalletData) = Cats.page(d, false).map { it.id }

    @Test fun draggingCountsEverywhere() {
        val d = WalletData.fresh(day)
        val m = Cats.move(d, false, 3, 0)
        assertEquals(ids(d)[3], ids(m)[0])
        assertEquals(ids(m)[0], Cats.spent(m).first { it.id == ids(m)[0] || it.onSpent }.id)
        assertEquals(d.categories.size, m.categories.size)
        assertEquals(d.categories.filter { it.isIncome }, m.categories.filter { it.isIncome })
    }

    @Test fun mostUsedFirstKeepsDraggedOnes() {
        var d = WalletData.fresh(day)
        val a = ids(d)
        d = spend(spend(d, a[4], 5), a[2], 3)
        assertEquals(a, ids(d))
        val on = d.copy(settings = d.settings.copy(catsByUse = true))
        assertEquals(listOf(a[4], a[2]), ids(on).take(2))
        // Dragged to the first place: it stays there, the others go on by use.
        val m = Cats.move(on, false, ids(on).indexOf(a[1]), 0)
        assertEquals(listOf(a[1], a[4], a[2]), ids(m).take(3))
        assertEquals(m.settings.catsFixed, WalletJson.read(WalletJson.write(m), day).settings.catsFixed)
    }

    @Test fun deletedCategoryGoesWhereYouSay() {
        var d = spend(WalletData.fresh(day), "eat", 2)
        d = d.copy(learned = mapOf("roma" to "eat", "lidl" to "groc"), categories = d.categories.map { if (it.id == "eat") it.copy(limitCents = 5000) else if (it.id == "groc") it.copy(limitCents = 10000) else it },
            favs = listOf(Favourite("Roma", "eat")))
        assertEquals(2, Ops.categoryUses(d, "eat"))
        val x = Ops.deleteCategory(d, "eat", "groc")
        assertTrue(x.txs.all { it.categoryId == "groc" })
        assertEquals("groc", x.learned["roma"])
        assertEquals("groc", x.favs[0].categoryId)
        assertEquals(15000L, x.categories.first { it.id == "groc" }.limitCents)
        // Into one without a limit: it doesn't get one. Something that isn't there, or money in: Other.
        assertEquals(0L, Ops.deleteCategory(d, "eat", "other").categories.first { it.id == "other" }.limitCents)
        assertTrue(Ops.deleteCategory(d, "eat", "salary").txs.all { it.categoryId == "other" })
        assertEquals("other", Cats.near(d, "groc").last().id)
    }
}
