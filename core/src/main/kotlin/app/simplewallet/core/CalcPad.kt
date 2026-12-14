package app.simplewallet.core

/**
 * The currency calculator widget (14 Dec picks: sizes 5×2 and 4×3, two-line display, currency pills and ⇄, ✓ logs).
 * Pure logic, so it can be tested here; the widget keeps [State] between taps.
 */
object CalcPad {
    /**
     * [input] is keypad text as on + ("12,5"); [code] is the other currency; [fromMain] false means you type in
     * [code] and see the main currency under it, true the other way round (⇄).
     */
    data class State(val input: String = "", val code: String? = null, val fromMain: Boolean = false)

    /** Currencies to offer, at most [max]: the trip currency first while travelling, then those with a saved rate. */
    fun codes(s: Settings, max: Int = 3): List<String> {
        val main = s.currency
        val ok = s.rates.filter { (k, v) -> k != main && v > 0 && v.isFinite() }.keys
        val trip = s.tripCurrency?.takeIf { s.travelMode && it in ok }
        return (listOfNotNull(trip) + ok.filter { it != trip }).take(max)
    }

    /** Keeps the picked currency if it still has a rate, else the first one offered. */
    fun fix(st: State, codes: List<String>): State =
        if (st.code != null && st.code in codes) st else st.copy(code = codes.firstOrNull())

    /** One key: digits, ",", "00", "<" (back), "C" (clear), "swap" (⇄), or "cur:<code>" (a pill). */
    fun press(st: State, key: String): State = when {
        key == "C" -> st.copy(input = "")
        key == "swap" -> st.copy(fromMain = !st.fromMain, input = "")
        key.startsWith("cur:") -> st.copy(code = key.removePrefix("cur:"), input = "")
        key == "00" -> st.copy(input = Money.press(Money.press(st.input, '0'), '0'))
        key == "<" -> st.copy(input = Money.press(st.input, '<'))
        key.length == 1 -> st.copy(input = Money.press(st.input, key[0]))
        else -> st
    }

    /** The typed amount in cents, 0 when nothing is typed. */
    fun typed(st: State): Cents = Money.parse(st.input)?.let { kotlin.math.abs(it) } ?: 0L

    /** The other line: [typed] converted with [rate] (1 main = rate × other). */
    fun result(st: State, rate: Double): Cents {
        val t = typed(st)
        return if (st.fromMain) Math.round(t * rate) else Math.round(t / rate)
    }

    /** The currency typed in and the one shown under it. */
    fun from(st: State, main: String): String = if (st.fromMain || st.code == null) main else st.code
    fun to(st: State, main: String): String = if (st.fromMain && st.code != null) st.code else main

    /** The typed text as shown big: keypad text with the currency sign, in that currency's decimal mark. */
    fun shownInput(st: State, cur: CurrencyInfo): String {
        val t = st.input.ifEmpty { "0" }.replace(',', cur.decimal)
        return Money.withSymbol(t, cur)
    }
}
