package app.simplewallet.core

import org.junit.Test
import java.io.File

/** A11 check 6: number style, rounding, every currency, parse edge cases. Prints a table (no asserts) for the report. */
class A11MoneyTest {
    // Copy of app ui/App.kt Fmt.shown (App.kt:199-203) so the conversion rule can run on the JVM.
    fun viewShown(c: Long, r: Rounding, view: CurrencyInfo?, rate: Double): String {
        val v = view ?: return Money.format(c, r)
        val t = Money.format(Math.round(c * rate), r, c = v)
        return if (t.contains('≈')) t else "≈ $t"
    }
    @Test fun table() {
        val sb = StringBuilder()
        fun show(s: String) = s.replace(' ', '_')
        Money.currency = Currency.EUR
        sb.append("== EUR formatting x rounding (_ = no-break space)\n")
        val samples = listOf(0L, 1L, 49L, 50L, 99L, 1_240L, 12_345L, 99_960L, 123_456L, 999_499L, 1_234_567L, 12_277_00L, 123_456_789L, -4L, -49L, -50L, -1_240L, -123_456L, -1_234_567L)
        for (r in Rounding.entries) sb.append("$r: " + samples.joinToString(" | ") { "$it->${show(Money.format(it, r))}" } + "\n")
        sb.append("== every currency, 1.234.567 cents (+ rounding EXACT/TEN)\n")
        for (c in Currency.ALL) sb.append("${c.code}: ${show(Money.format(123_456_7L, c = c))}  ${show(Money.format(-123_456_7L, c = c))}  ${show(Money.format(50L, c = c))}  TEN=${show(Money.format(123_456_7L, Rounding.TEN, c))}\n")
        sb.append("== Fmt.view (Show amounts in) conversion\n")
        for ((code, rate) in listOf("JPY" to 162.0, "USD" to 1.08, "CHF" to 0.94)) for (r in listOf(Rounding.EXACT, Rounding.HUNDRED)) sb.append("$code rate $rate $r: " + listOf(1_000L, 1_234_56L, 1_000_000L, -2_500L).joinToString(" | ") { "$it->${show(viewShown(it, r, Currency.of(code), rate))}" } + "\n")
        sb.append("== Money.parse (EUR)\n")
        val inputs = listOf("12", "12,5", "12,50", "12.5", "1.234", "1.234,5", "1.234,56", "1.23", "1 234,56", " 12 ", "-", "−5", "-5", "--5", "+5", ",5", "5,", "0,001", "1,2,3", "", ",", "abc", "1e5", "1.234.567,89", "12.345.678", "9999999", "92233720368547758", "100000000000000000", "١٢", "12'000", "1.2345")
        for (i in inputs) sb.append("'${i}' -> ${Money.parse(i)}\n")
        Money.currency = Currency.of("USD")
        sb.append("== Money.parse (USD main)\n")
        for (i in listOf("1,234.50", "1.234,50", "12.5", "12,5", "1,234", "1.234")) sb.append("'${i}' -> ${Money.parse(i)}\n")
        Money.currency = Currency.EUR
        sb.append("== keypad press limit\n")
        var s = ""; for (k in "123456789") s = Money.press(s, k); sb.append("typed 123456789 -> '$s'\n")
        sb.append("== Money.convert / overflow\n")
        sb.append("format(Long.MIN_VALUE)= ${runCatching { Money.format(Long.MIN_VALUE) }.getOrElse { it.toString() }}\n")
        File("/tmp/A11-out/money.txt").writeText(sb.toString())
    }
}
