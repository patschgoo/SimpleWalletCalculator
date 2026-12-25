package app.simplewallet.core

import kotlin.math.abs

/**
 * A currency the app can show: its symbol, whether the symbol goes before the number, whether it has cents,
 * its separators (1.234,50 or 1,234.50) and its bills and coins (in cents; a yen counts as 100 so all
 * amounts share one scale). [minor] is the short name of the small unit ("ct", "¢"), null if none is used.
 */
data class CurrencyInfo(
    val code: String, val symbol: String, val before: Boolean, val cents: Boolean = true,
    val group: Char = '.', val decimal: Char = ',',
    val bills: List<Int> = emptyList(), val coins: List<Int> = emptyList(), val minor: String? = null
)

object Currency {
    val EUR = CurrencyInfo("EUR", "€", before = false,
        bills = listOf(500, 1000, 2000, 5000, 10000, 20000, 50000), coins = listOf(200, 100, 50, 20, 10, 5, 2, 1), minor = "ct")
    /**
     * Every currency is written in the chosen number style ([Money.numStyle], 15 Dec pick 5C): "de" 1.234,50 $,
     * "en" $1,234.50 (symbol where the currency puts it), "space" 1 234,50 $. [NATIVE] lists each currency's own marks.
     */
    val ALL: List<CurrencyInfo> get() = when (Money.numStyle) { "en" -> ENGLISH; "space" -> SPACED; else -> GERMAN }
    private val NATIVE = listOf(
        EUR,
        CurrencyInfo("USD", "$", before = true, group = ',', decimal = '.',
            bills = listOf(100, 200, 500, 1000, 2000, 5000, 10000), coins = listOf(50, 25, 10, 5, 1), minor = "¢"),
        CurrencyInfo("GBP", "£", before = true, group = ',', decimal = '.',
            bills = listOf(500, 1000, 2000, 5000), coins = listOf(200, 100, 50, 20, 10, 5, 2, 1), minor = "p"),
        CurrencyInfo("CHF", "CHF", before = false, group = '\'', decimal = '.',
            bills = listOf(1000, 2000, 5000, 10000, 20000, 100000), coins = listOf(500, 200, 100, 50, 20, 10, 5), minor = "Rp."),
        CurrencyInfo("JPY", "¥", before = true, cents = false, group = ',', decimal = '.',
            bills = listOf(100000, 200000, 500000, 1000000), coins = listOf(50000, 10000, 5000, 1000, 500, 100)),
        CurrencyInfo("CNY", "CN¥", before = true, group = ',', decimal = '.',
            bills = listOf(500, 1000, 2000, 5000, 10000), coins = listOf(100, 50, 10)),
        CurrencyInfo("PLN", "zł", before = false, group = ' ', decimal = ',',
            bills = listOf(1000, 2000, 5000, 10000, 20000, 50000), coins = listOf(500, 200, 100, 50, 20, 10, 5, 2, 1), minor = "gr"),
        CurrencyInfo("SEK", "kr", before = false, group = ' ', decimal = ',',
            bills = listOf(2000, 5000, 10000, 20000, 50000, 100000), coins = listOf(1000, 500, 200, 100)),
        CurrencyInfo("TRY", "₺", before = true, group = '.', decimal = ',',
            bills = listOf(500, 1000, 2000, 5000, 10000, 20000), coins = listOf(100, 50, 25, 10, 5), minor = "kr"),
        CurrencyInfo("INR", "₹", before = true, group = ',', decimal = '.',
            bills = listOf(1000, 2000, 5000, 10000, 20000, 50000), coins = listOf(500, 200, 100)),
        // The rest of the currencies the ECB publishes rates for (so live rates work for all of them).
        CurrencyInfo("AUD", "A$", before = true, group = ',', decimal = '.',
            bills = listOf(500, 1000, 2000, 5000, 10000), coins = listOf(200, 100, 50, 20, 10, 5), minor = "c"),
        CurrencyInfo("BRL", "R$", before = true, group = '.', decimal = ',',
            bills = listOf(200, 500, 1000, 2000, 5000, 10000, 20000), coins = listOf(100, 50, 25, 10, 5)),
        CurrencyInfo("CAD", "C$", before = true, group = ',', decimal = '.',
            bills = listOf(500, 1000, 2000, 5000, 10000), coins = listOf(200, 100, 25, 10, 5), minor = "¢"),
        CurrencyInfo("CZK", "Kč", before = false, cents = false, group = ' ', decimal = ',',
            bills = listOf(10000, 20000, 50000, 100000, 200000, 500000), coins = listOf(5000, 2000, 1000, 500, 200, 100)),
        CurrencyInfo("DKK", "kr.", before = false, group = '.', decimal = ',',
            bills = listOf(5000, 10000, 20000, 50000, 100000), coins = listOf(2000, 1000, 500, 200, 100, 50), minor = "øre"),
        CurrencyInfo("HKD", "HK$", before = true, group = ',', decimal = '.',
            bills = listOf(1000, 2000, 5000, 10000, 50000, 100000), coins = listOf(500, 200, 100, 50, 20, 10)),
        CurrencyInfo("HUF", "Ft", before = false, cents = false, group = ' ', decimal = ',',
            bills = listOf(50000, 100000, 200000, 500000, 1000000, 2000000), coins = listOf(20000, 10000, 5000, 2000, 1000, 500)),
        CurrencyInfo("IDR", "Rp", before = true, cents = false, group = '.', decimal = ',',
            bills = listOf(100000, 200000, 500000, 1000000, 2000000, 5000000, 10000000), coins = listOf(50000, 20000, 10000)),
        CurrencyInfo("ILS", "₪", before = true, group = ',', decimal = '.',
            bills = listOf(2000, 5000, 10000, 20000), coins = listOf(1000, 500, 200, 100, 50, 10)),
        CurrencyInfo("ISK", "kr", before = false, cents = false, group = '.', decimal = ',',
            bills = listOf(50000, 100000, 200000, 500000, 1000000), coins = listOf(10000, 5000, 1000, 500, 100)),
        CurrencyInfo("KRW", "₩", before = true, cents = false, group = ',', decimal = '.',
            bills = listOf(100000, 500000, 1000000, 5000000), coins = listOf(50000, 10000, 5000, 1000)),
        CurrencyInfo("MXN", "MX$", before = true, group = ',', decimal = '.',
            bills = listOf(2000, 5000, 10000, 20000, 50000, 100000), coins = listOf(1000, 500, 200, 100, 50)),
        CurrencyInfo("MYR", "RM", before = true, group = ',', decimal = '.',
            bills = listOf(100, 500, 1000, 2000, 5000, 10000), coins = listOf(50, 20, 10, 5), minor = "sen"),
        CurrencyInfo("NOK", "kr", before = false, group = ' ', decimal = ',',
            bills = listOf(5000, 10000, 20000, 50000, 100000), coins = listOf(2000, 1000, 500, 100)),
        CurrencyInfo("NZD", "NZ$", before = true, group = ',', decimal = '.',
            bills = listOf(500, 1000, 2000, 5000, 10000), coins = listOf(200, 100, 50, 20, 10), minor = "c"),
        CurrencyInfo("PHP", "₱", before = true, group = ',', decimal = '.',
            bills = listOf(2000, 5000, 10000, 20000, 50000, 100000), coins = listOf(1000, 500, 100, 25)),
        CurrencyInfo("RON", "lei", before = false, group = '.', decimal = ',',
            bills = listOf(100, 500, 1000, 5000, 10000, 20000, 50000), coins = listOf(50, 10, 5, 1), minor = "bani"),
        CurrencyInfo("SGD", "S$", before = true, group = ',', decimal = '.',
            bills = listOf(200, 500, 1000, 5000, 10000, 100000), coins = listOf(100, 50, 20, 10, 5), minor = "¢"),
        CurrencyInfo("THB", "฿", before = true, group = ',', decimal = '.',
            bills = listOf(2000, 5000, 10000, 50000, 100000), coins = listOf(1000, 500, 200, 100, 50, 25)),
        CurrencyInfo("ZAR", "R", before = true, group = ' ', decimal = ',',
            bills = listOf(1000, 2000, 5000, 10000, 20000), coins = listOf(500, 200, 100, 50, 20, 10), minor = "c")
    )
    private val GERMAN by lazy { NATIVE.map { it.copy(before = false, group = '.', decimal = ',') } }
    private val ENGLISH by lazy { NATIVE.map { it.copy(group = ',', decimal = '.') } }
    private val SPACED by lazy { NATIVE.map { it.copy(before = false, group = ' ', decimal = ',') } }
    fun of(code: String): CurrencyInfo = ALL.firstOrNull { it.code == code } ?: EUR
    fun known(code: String): Boolean = ALL.any { it.code == code }

    /** "$ USD", or just "CHF" when the symbol is the code. */
    fun label(c: CurrencyInfo): String = if (c.symbol == c.code) c.code else c.symbol + " " + c.code

    /**
     * Rates are kept as "1 main = X other". When the main currency changes from [old] to [new], they are
     * worked out again for the new one (1 new = X / (1 old in new)), and the old main gets its own rate.
     * Without a rate for [new] nothing can be worked out, so the rates are dropped (live rates fetch new ones).
     */
    fun rebase(rates: Map<String, Double>, old: String, new: String): Map<String, Double> {
        if (old == new) return rates
        val k = rates[new]?.takeIf { it > 0 && it.isFinite() } ?: return emptyMap()
        return rates.filterKeys { it != new && it != old }.mapValues { it.value / k } + (old to 1.0 / k)
    }
}

object Money {
    /** The currency every amount is shown in; set from Settings. Numbers keep the German style (1.234,50). */
    @Volatile var currency: CurrencyInfo = Currency.EUR
    /** The number style ("de", "en", "space"); set with the currency by [Region.apply]. Change it before [currency]. */
    @Volatile var numStyle: String = "de"

    /** Puts the currency symbol on [number] ("12" -> "12 €" or "$12"), with no-break spaces. */
    fun withSymbol(number: String, c: CurrencyInfo = currency): String {
        if (!c.before) return number + "\u00A0" + c.symbol
        // A sign or "≈ " stays in front of the symbol: −$12, ≈ $33.300.
        val lead = number.takeWhile { it == '−' || it == '-' || it == '+' || it == '≈' || it == '\u00A0' }
        return lead + c.symbol + number.substring(lead.length)
    }

    /**
     * German format: 12.277,50 €, with no-break spaces so a line never splits the number from "€" or "≈".
     * Whole amounts drop the cents (12 €).
     * Rounding TEN/HUNDRED marks a changed value with "≈" and leaves amounts below
     * ten steps (e.g. under 1.000 € for HUNDRED) at whole euros; amounts under 1 € stay exact, so they never show 0.
     */
    fun format(cents: Cents, rounding: Rounding = Rounding.EXACT, c: CurrencyInfo = currency): String {
        var v = abs(cents)
        var approx = false
        var showCents = v % 100 != 0L
        when (rounding) {
            Rounding.EXACT -> Unit
            // Under one euro stays exact, so a small balance never reads 0 € (audit 4 pick 28A, LOGIC-122).
            Rounding.EURO -> if (v >= 100) { v = roundTo(v, 100); showCents = false }
            Rounding.TEN, Rounding.HUNDRED -> {
                val step = if (rounding == Rounding.TEN) 1_000L else 10_000L
                if (v >= 100) {
                    if (v < step * 10) v = roundTo(v, 100)
                    else { val r = roundTo(v, step); approx = r != v; v = r }
                    showCents = false
                }
            }
        }
        if (!c.cents) { v = roundTo(v, 100); showCents = false }
        val euros = v / 100
        val rest = v % 100
        val sb = StringBuilder()
        if (approx) sb.append("≈\u00A0")
        if (cents < 0 && v != 0L) sb.append('−')
        sb.append(group(euros, c))
        if (showCents) sb.append(c.decimal).append(rest.toString().padStart(2, '0'))
        return withSymbol(sb.toString(), c)
    }

    private fun roundTo(v: Long, step: Long): Long = ((v + step / 2) / step) * step

    private fun group(n: Long, c: CurrencyInfo): String {
        val s = n.toString()
        val out = StringBuilder()
        for (i in s.indices) {
            if (i > 0 && (s.length - i) % 3 == 0) out.append(if (c.group == ' ') '\u00A0' else c.group)
            out.append(s[i])
        }
        return out.toString()
    }

    /** Parses keypad input like "12", "12,5", "12,50" into cents. Returns null for empty or invalid input. */
    fun parse(input: String): Cents? {
        var t = input.trim().replace("'", "").replace(" ", "").replace("\u00A0", "")
        // Currencies written 1,234.50: swap the marks so the rules below (1.234,50) apply.
        if (currency.decimal == '.') t = t.map { when (it) { '.' -> ','; ',' -> '.'; else -> it } }.joinToString("")
        val negative = t.startsWith("-") || t.startsWith("−")
        if (negative) t = t.substring(1).trim()
        if (t.startsWith("-") || t.startsWith("−")) return null
        // "1.000" or "1.234,50" use dots for thousands.
        if (Regex("^\\d{1,3}(\\.\\d{3})+(,\\d*)?$").matches(t)) t = t.replace(".", "")
        t = t.replace('.', ',')
        if (t.isEmpty() || t == ",") return null
        val parts = t.split(',')
        if (parts.size > 2) return null
        val euros = parts[0].ifEmpty { "0" }.toLongOrNull() ?: return null
        val centsPart = if (parts.size == 2) parts[1] else ""
        if (centsPart.length > 2 || centsPart.any { !it.isDigit() }) return null
        val c = centsPart.padEnd(2, '0').ifEmpty { "00" }.toLong()
        val v = euros * 100 + c
        return if (negative) -v else v
    }

    /**
     * Converts an amount typed in a foreign currency to the main one. [rate] is how much of the foreign
     * currency one unit of the main currency buys (1 € = 1,08 $ -> 1.08). Null for a rate of 0 or less.
     */
    fun convert(foreignCents: Cents, rate: Double): Cents? =
        if (!(rate > 0) || !rate.isFinite()) null else Math.round(foreignCents / rate)

    /** Reads a price with parts of a cent ("0,1249") as cents (12.49); up to 8 decimals. Null when it isn't a number. */
    fun parseFine(input: String): Double? = parse(input)?.toDouble() ?: input.trim().replace(',', '.')
        .takeIf { Regex("\\d{0,9}\\.\\d{1,8}").matches(it) }?.toDoubleOrNull()?.times(100)?.takeIf { it.isFinite() }

    /** A price in cents with its parts of a cent back as text: 12.49 -> "0,1249". */
    fun fineInput(cents: Double): String = if (cents == Math.rint(cents)) toInput(cents.toLong())
        else java.math.BigDecimal(cents / 100).setScale(8, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString().replace('.', ',')

    /** A price with its parts of a cent ("0,1249 €"), rounded to what matters; whole cents look like every amount. */
    fun formatPrice(cents: Double, c: CurrencyInfo = currency): String {
        val whole = Math.round(cents)
        if (cents >= 1000 || Math.abs(cents - whole) < 1e-6 || !cents.isFinite()) return format(whole, c = c)
        val e = java.math.BigDecimal(cents / 100).round(java.math.MathContext(4)).setScale(8, java.math.RoundingMode.HALF_UP).stripTrailingZeros()
        return withSymbol(e.setScale(maxOf(2, e.scale())).toPlainString().replace('.', c.decimal), c)
    }

    /** Reads a typed rate like "1,08" or "1.08". */
    fun parseRate(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }

    /** Writes number examples in UI text ("1.240,50") the way the current currency does ("1,240.50"). */
    fun localNum(text: String): String {
        val c = currency
        if (c.group == '.' && c.decimal == ',') return text
        val g = if (c.group == ' ') "\u00A0" else c.group.toString()
        return Regex("(?<=\\d)[.,](?=\\d)").replace(text) { if (it.value == ".") g else c.decimal.toString() }
    }

    /** Turns cents back into keypad text: 1250 -> "12,5", 1200 -> "12". */
    fun toInput(cents: Cents, signed: Boolean = false): String {
        val sign = if (signed && cents < 0) "-" else ""
        return sign + toInputAbs(cents)
    }

    private fun toInputAbs(cents: Cents): String {
        val v = abs(cents)
        val e = v / 100
        val c = v % 100
        return when {
            c == 0L -> e.toString()
            c % 10 == 0L -> "$e,${c / 10}"
            else -> "$e,${c.toString().padStart(2, '0')}"
        }
    }

    /** Applies one keypad press to the current input. */
    fun press(current: String, key: Char): String {
        return when (key) {
            '<' -> current.dropLast(1).let { if (it == "-") "" else it }
            '-' -> if (current.startsWith("-")) current.drop(1) else "-$current"
            ',' -> if (current.contains(',')) current else (if (current.isEmpty()) "0," else "$current,")
            else -> {
                if (!key.isDigit()) return current
                val comma = current.indexOf(',')
                if (comma >= 0 && current.length - comma > 2) return current
                if (comma < 0 && current.removePrefix("-").length >= 8) return current
                if (current == "0") key.toString() else if (current == "-0") "-$key" else current + key
            }
        }
    }
}
