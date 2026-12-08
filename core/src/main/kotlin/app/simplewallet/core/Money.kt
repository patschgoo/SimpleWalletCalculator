package app.simplewallet.core

import kotlin.math.abs

/** A currency the app can show: its symbol, whether the symbol goes before the number, and whether it has cents. */
data class CurrencyInfo(val code: String, val symbol: String, val before: Boolean, val cents: Boolean = true)

object Currency {
    val EUR = CurrencyInfo("EUR", "€", before = false)
    val ALL = listOf(
        EUR,
        CurrencyInfo("USD", "$", before = true),
        CurrencyInfo("GBP", "£", before = true),
        CurrencyInfo("CHF", "CHF", before = false),
        CurrencyInfo("JPY", "¥", before = true, cents = false),
        CurrencyInfo("CNY", "CN¥", before = true),
        CurrencyInfo("PLN", "zł", before = false),
        CurrencyInfo("SEK", "kr", before = false),
        CurrencyInfo("TRY", "₺", before = true),
        CurrencyInfo("INR", "₹", before = true)
    )
    fun of(code: String): CurrencyInfo = ALL.firstOrNull { it.code == code } ?: EUR
}

object Money {
    /** The currency every amount is shown in; set from Settings. Numbers keep the German style (1.234,50). */
    @Volatile var currency: CurrencyInfo = Currency.EUR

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
     * ten steps (e.g. under 1.000 € for HUNDRED) at whole euros, so small balances never show 0.
     */
    fun format(cents: Cents, rounding: Rounding = Rounding.EXACT): String {
        var v = abs(cents)
        var approx = false
        var showCents = v % 100 != 0L
        when (rounding) {
            Rounding.EXACT -> Unit
            Rounding.EURO -> { v = roundTo(v, 100); showCents = false }
            Rounding.TEN, Rounding.HUNDRED -> {
                val step = if (rounding == Rounding.TEN) 1_000L else 10_000L
                if (v < step * 10) {
                    v = roundTo(v, 100)
                } else {
                    val r = roundTo(v, step)
                    approx = r != v
                    v = r
                }
                showCents = false
            }
        }
        if (!currency.cents) { v = roundTo(v, 100); showCents = false }
        val euros = v / 100
        val rest = v % 100
        val sb = StringBuilder()
        if (approx) sb.append("≈\u00A0")
        if (cents < 0 && v != 0L) sb.append('−')
        sb.append(group(euros))
        if (showCents) sb.append(',').append(rest.toString().padStart(2, '0'))
        return withSymbol(sb.toString())
    }

    private fun roundTo(v: Long, step: Long): Long = ((v + step / 2) / step) * step

    private fun group(n: Long): String {
        val s = n.toString()
        val out = StringBuilder()
        for (i in s.indices) {
            if (i > 0 && (s.length - i) % 3 == 0) out.append('.')
            out.append(s[i])
        }
        return out.toString()
    }

    /** Parses keypad input like "12", "12,5", "12,50" into cents. Returns null for empty or invalid input. */
    fun parse(input: String): Cents? {
        var t = input.trim()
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
                if (comma < 0 && current.removePrefix("-").length >= 7) return current
                if (current == "0") key.toString() else if (current == "-0") "-$key" else current + key
            }
        }
    }
}
