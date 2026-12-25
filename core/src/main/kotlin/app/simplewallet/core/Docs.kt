package app.simplewallet.core

import java.time.LocalDate
import java.time.YearMonth

/** Money tab › Documents: small helpers for the passport / licence list. The photos themselves never touch wallet.json. */
object Docs {
    /** The kinds you can pick, with their icon. The first three also name a new document if you leave the name empty. */
    val KINDS = listOf("passport" to "Passport", "licence" to "Driving licence", "id" to "ID card", "other" to "Other")

    /**
     * Expiry typed as month and year ("3/31", "03.2031", "03-2031") as "03/2031", or with its day ("16.12.2026") as
     * "16/12/2026"; [monthFirst] reads 12/16/2026 like in the US.
     * Blank gives "" (no expiry); anything else gives null.
     */
    fun expiry(text: String, monthFirst: Boolean = false): String? {
        val t = text.trim()
        if (t.isEmpty()) return ""
        Regex("""^(\d{1,2})\s*[./\-]\s*(\d{1,2})\s*[./\-]\s*(\d{2}|\d{4})$""").find(t)?.let { m ->
            val (a, b, y) = m.destructured
            val day = (if (monthFirst) b else a).toInt(); val month = (if (monthFirst) a else b).toInt()
            val date = runCatching { LocalDate.of(if (y.length == 2) 2000 + y.toInt() else y.toInt(), month, day) }.getOrNull()?.takeIf { it.year in 1990..2100 } ?: return null
            return "%02d/%02d/%04d".format(date.dayOfMonth, date.monthValue, date.year)
        }
        val m = Regex("""^(\d{1,2})\s*[./\-]\s*(\d{2}|\d{4})$""").find(t) ?: return null
        val month = m.groupValues[1].toInt()
        if (month !in 1..12) return null
        val y = m.groupValues[2]
        val year = if (y.length == 2) 2000 + y.toInt() else y.toInt()
        if (year !in 1990..2100) return null
        return "%02d/%04d".format(month, year)
    }

    /** The last day an [expiry] as kept is valid: its day, or the end of its month. Null = none. */
    fun lastDay(expiry: String): LocalDate? {
        val x = expiry.split('/').map { it.toIntOrNull() ?: return null }
        return runCatching { if (x.size == 3) LocalDate.of(x[2], x[1], x[0]) else if (x.size == 2) YearMonth.of(x[1], x[0]).atEndOfMonth() else null }.getOrNull()
    }

    /** From this many months before, the list says so and the one reminder comes (25 Dec pick 119 A). */
    const val MONTHS = 3L

    /** Whether the day its reminder is due has come and the document still counts. */
    fun soon(expiry: String, today: LocalDate): Boolean = lastDay(expiry)?.let { !today.isAfter(it) && !today.isBefore(it.minusMonths(MONTHS)) } ?: false
    fun over(expiry: String, today: LocalDate): Boolean = lastDay(expiry)?.let { today.isAfter(it) } ?: false
}
