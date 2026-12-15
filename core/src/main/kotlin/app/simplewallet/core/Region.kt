package app.simplewallet.core

import java.text.DecimalFormatSymbols
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale

/**
 * Where the user lives and how they write numbers, weeks and times (15 Dec "work outside Germany" picks 1A, 5C, 6A,
 * 7B). Each setting is null until the user changes it, and then follows the phone ([phone]).
 */
object Region {
    /** Number styles: 1.240,50 · 1,240.50 · 1 240,50. */
    val STYLES = listOf("de", "en", "space")

    /** The phone's language and region (Locale.getDefault() on the phone; tests can set it). */
    @Volatile var phone: Locale = Locale.getDefault()
    /** Whether the phone uses a 24-hour clock (set by the app from Android's setting). */
    @Volatile var phone24: Boolean = true

    /** The week's first day and the clock in use, set by [apply]. */
    @Volatile var firstDay: DayOfWeek = DayOfWeek.MONDAY
    @Volatile var clock24: Boolean = true
    /** The country in use, set by [apply] (stock search order); "" until then. */
    @Volatile var countryNow: String = ""

    /** The country in use: the chosen one, else the phone's ("" when the phone has none). */
    fun country(s: Settings): String = s.country ?: phone.country.uppercase()

    /** German tax helpers (Sparerpauschbetrag, 26,375 % guess, crypto 1-year rule) only for Germany (picks 2A-4A). */
    fun germanRules(s: Settings): Boolean = country(s) == "DE"

    fun numStyle(s: Settings): String = s.numStyle ?: styleOf(phone)
    fun weekStart(s: Settings): DayOfWeek = when (s.weekStart) {
        "sun" -> DayOfWeek.SUNDAY
        "mon" -> DayOfWeek.MONDAY
        else -> if (WeekFields.of(phone).firstDayOfWeek == DayOfWeek.SUNDAY) DayOfWeek.SUNDAY else DayOfWeek.MONDAY
    }
    fun clock24(s: Settings): Boolean = s.clock24 ?: phone24

    /** How [l] writes numbers: a point as decimal mark = "en", a space between thousands = "space", else "de". */
    fun styleOf(l: Locale): String {
        val f = DecimalFormatSymbols.getInstance(l)
        return when {
            f.decimalSeparator == '.' -> "en"
            f.groupingSeparator == ' ' || f.groupingSeparator == ' ' || f.groupingSeparator == ' ' -> "space"
            else -> "de"
        }
    }

    /** The main currency a new wallet starts with (pick 6A): the phone's region's, when the app knows it; else euro. */
    fun phoneCurrency(l: Locale = phone): String =
        runCatching { java.util.Currency.getInstance(l).currencyCode }.getOrNull()?.takeIf { Currency.known(it) } ?: "EUR"

    /** Makes the app show money, weeks and times the way [s] says. Call wherever the currency is set. */
    fun apply(s: Settings) {
        Money.numStyle = numStyle(s)
        Money.currency = Currency.of(s.currency)
        firstDay = weekStart(s)
        clock24 = clock24(s)
        countryNow = country(s)
    }

    /** The first day of the week [d] is in. */
    fun weekOf(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(firstDay))

    /** "15:40" or "3:40 PM". */
    fun time(t: LocalTime): String =
        if (clock24) "%02d:%02d".format(t.hour, t.minute)
        else "%d:%02d %s".format(if (t.hour % 12 == 0) 12 else t.hour % 12, t.minute, if (t.hour < 12) "AM" else "PM")

    /** Countries offered in setup and Settings first; "More…" shows every ISO country. */
    val COMMON = listOf("DE", "AT", "CH", "FR", "IT", "ES", "NL", "BE", "PL", "PT", "TR", "GB", "IE", "US", "CA", "AU")
    val ALL: List<String> get() = Locale.getISOCountries().toList()

    /** A country's name in [lang] ("Germany", "Deutschland"). */
    fun name(code: String, lang: Locale): String = Locale("", code).getDisplayCountry(lang).ifBlank { code }

    /** The flag emoji of a two-letter code. */
    fun flag(code: String): String = if (code.length != 2) "" else
        code.uppercase().map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
}
