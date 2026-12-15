package app.simplewallet.core

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalcPadTest {
    private val today = LocalDate.of(2026, 12, 16)

    @Test fun codesTripFirstAndOnlyWithRate() {
        val s = Settings(currency = "EUR", rates = mapOf("USD" to 1.08, "GBP" to 0.85, "CHF" to 0.0), travelMode = true, tripCurrency = "GBP")
        assertEquals(listOf("GBP", "USD"), CalcPad.codes(s))
        assertEquals(listOf("USD", "GBP"), CalcPad.codes(s.copy(travelMode = false)))
        assertEquals(emptyList<String>(), CalcPad.codes(Settings(currency = "EUR")))
    }

    @Test fun typingAndConverting() {
        var st = CalcPad.fix(CalcPad.State(), listOf("USD"))
        for (k in listOf("1", "0", "8", ",", "5")) st = CalcPad.press(st, k)
        assertEquals("108,5", st.input)
        assertEquals(10_850L, CalcPad.typed(st))
        assertEquals(10_046L, CalcPad.result(st, 1.08))
        assertEquals("USD", CalcPad.from(st, "EUR"))
        assertEquals("EUR", CalcPad.to(st, "EUR"))
        st = CalcPad.press(st, "<")
        assertEquals("108,", st.input)
        st = CalcPad.press(st, "swap")
        assertTrue(st.fromMain)
        assertEquals("", st.input)
        st = CalcPad.press(CalcPad.press(st, "5"), "00")
        assertEquals(54_000L, CalcPad.result(st, 1.08))
        assertEquals("EUR", CalcPad.from(st, "EUR"))
        assertEquals("USD", CalcPad.to(st, "EUR"))
        assertEquals("", CalcPad.press(st, "C").input)
        assertEquals("GBP", CalcPad.press(st, "cur:GBP").code)
    }

    @Test fun fixKeepsOrReplacesCode() {
        assertEquals("GBP", CalcPad.fix(CalcPad.State(code = "GBP"), listOf("USD", "GBP")).code)
        assertEquals("USD", CalcPad.fix(CalcPad.State(code = "JPY"), listOf("USD", "GBP")).code)
    }

    @Test fun shownInputUsesCurrencyMarks() {
        assertEquals("12,5\u00A0$", CalcPad.shownInput(CalcPad.State(input = "12,5"), Currency.of("USD")))
        assertEquals("12,5 €", CalcPad.shownInput(CalcPad.State(input = "12,5"), Currency.of("EUR")))
        assertEquals("0 €", CalcPad.shownInput(CalcPad.State(), Currency.of("EUR")))
    }

    @Test fun quickCatsMostUsedFirst() {
        val base = WalletData.fresh(LocalDate.of(2026, 1, 1))
        val cats = base.categories.filter { !it.isIncome && it.onSpent }
        val a = cats[3].id; val b = cats[5].id
        fun out(id: Long, cat: String, date: LocalDate = today) = Tx(id, TxKind.OUT, 100, "x", base.accounts.first().id, date, categoryId = cat)
        val d = base.copy(txs = listOf(out(1, a), out(2, b), out(3, b), out(4, a, today.minusDays(200)), out(5, a, today.minusDays(200))))
        val q = WidgetData.quickCats(Ledger(d, today), today)
        assertEquals(4, q.size)
        assertEquals(listOf(b, a), q.take(2).map { it.id })
        assertEquals(q.size, q.distinct().size)
    }
}
