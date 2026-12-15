package app.simplewallet.core

import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Reading a bank's CSV export (14 Dec pick 4A): Sparkasse, ING, DKB, N26, comdirect, Volksbank, PayPal and most
 * others. Finds the header line, the date, amount, name and purpose columns, and turns each line into a new entry.
 * Lines already in the app (typed by hand or booked as recurring) are skipped. Nothing leaves the phone.
 */
object BankCsv {
    data class Line(val date: LocalDate, val cents: Cents, val name: String, val purpose: String)

    enum class Skip { NONE, DUPLICATE, RECURRING, MOVE }

    data class Item(val line: Line, val title: String, val kind: TxKind, val categoryId: String?, val skip: Skip)

    class Result(val lines: List<Line>, val bank: String?, val error: String? = null)

    private val DATE_COLS = listOf("buchungstag", "buchungsdatum", "buchung", "datum", "date", "booking date", "valutadatum", "wertstellung", "valuta", "value date")
    private val AMOUNT_COLS = listOf("betrag (eur)", "betrag (€)", "betrag", "amount (eur)", "amount", "umsatz", "brutto", "netto", "betrag in eur")
    private val NAME_COLS = listOf("beguenstigter/zahlungspflichtiger", "begünstigter/zahlungspflichtiger", "auftraggeber/empfänger", "auftraggeber / begünstigter", "zahlungsempfänger*in", "zahlungsempfänger", "empfänger", "payee", "partner name", "name", "gegenkonto name", "zahlungspflichtige*r", "auftraggeber")
    private val PURPOSE_COLS = listOf("verwendungszweck", "buchungstext", "payment reference", "beschreibung", "description", "betreff", "vorgang")
    private val SOLL_COLS = listOf("soll", "ausgang", "debit")
    private val HABEN_COLS = listOf("haben", "eingang", "credit")

    fun parse(text: String): Result {
        val clean = text.removePrefix("﻿")
        val raw = clean.lines().filter { it.isNotBlank() }
        if (raw.isEmpty()) return Result(emptyList(), null, "empty")
        val sep = listOf(';', ',', '\t').maxByOrNull { s -> raw.take(30).maxOf { l -> split(l, s).size } } ?: ';'
        val table = raw.map { split(it, sep) }
        // The header is the first line with a date column and an amount (or Soll/Haben) column.
        val hi = table.indexOfFirst { r -> val low = r.map { norm(it) }; find(low, DATE_COLS) >= 0 && (find(low, AMOUNT_COLS) >= 0 || find(low, SOLL_COLS) >= 0) }
        if (hi < 0) return Result(emptyList(), null, "noHeader")
        val h = table[hi].map { norm(it) }
        val di = find(h, DATE_COLS)
        val ai = find(h, AMOUNT_COLS)
        val si = find(h, SOLL_COLS)
        val hbi = find(h, HABEN_COLS)
        val ni = find(h, NAME_COLS)
        val pi = find(h, PURPOSE_COLS)
        // Some banks write the sign in a separate S/H column (Volksbank).
        val shi = h.indexOfFirst { it == "s/h" || it == "soll/haben" }
        val out = ArrayList<Line>()
        for (r in table.drop(hi + 1)) {
            val date = r.getOrNull(di)?.let { date(it) } ?: continue
            var cents = if (ai >= 0) r.getOrNull(ai)?.let { amount(it) } else null
            if (cents == null && si >= 0) {
                val s = r.getOrNull(si)?.let { amount(it) }
                val hb = if (hbi >= 0) r.getOrNull(hbi)?.let { amount(it) } else null
                cents = when { s != null && s != 0L -> -Math.abs(s); hb != null -> Math.abs(hb); else -> null }
            }
            if (cents == null || cents == 0L) continue
            if (shi >= 0 && r.getOrNull(shi)?.trim()?.uppercase() == "S") cents = -Math.abs(cents)
            val name = r.getOrNull(ni)?.trim().orEmpty()
            val purpose = r.getOrNull(pi)?.trim().orEmpty()
            out += Line(date, cents, name, purpose)
        }
        val bank = when {
            "beguenstigter/zahlungspflichtiger" in h -> "Sparkasse"
            "auftraggeber/empfänger" in h -> "ING"
            "zahlungsempfänger*in" in h -> "DKB"
            "payee" in h && "amount (eur)" in h -> "N26"
            else -> null
        }
        return Result(out, bank, if (out.isEmpty()) "noLines" else null)
    }

    /**
     * What each line would become in [accountId]: money out = spending with a guessed category, money in = money in
     * with a guessed category. Already in the app (same amount within 3 days in that account) = skipped; booked by
     * a recurring payment = skipped as recurring.
     */
    fun plan(d: WalletData, lines: List<Line>, accountId: String): List<Item> {
        val used = HashSet<Long>()
        return lines.sortedBy { it.date }.map { ln ->
            val out = ln.cents < 0
            val amt = Math.abs(ln.cents)
            val title = title(ln)
            val match = d.txs.firstOrNull { t ->
                t.id !in used && t.amountCents == amt &&
                    // A move into this account is money in here (audit 4 pick 10A, LOGIC-104).
                    (t.accountId == accountId || (!out && t.kind == TxKind.MOVE && t.toAccountId == accountId)) &&
                    Math.abs(t.date.toEpochDay() - ln.date.toEpochDay()) <= 3 &&
                    (if (out) t.kind in setOf(TxKind.OUT, TxKind.BILL, TxKind.LEND, TxKind.MOVE) else t.kind in setOf(TxKind.IN, TxKind.REPAY, TxKind.MOVE))
            }
            if (match != null) used += match.id
            val skip = when {
                match == null -> Skip.NONE
                match.sourceId != null && d.recurring.any { it.id == match.sourceId } -> Skip.RECURRING
                match.kind == TxKind.MOVE -> Skip.MOVE
                else -> Skip.DUPLICATE
            }
            val text = "$title ${ln.purpose}"
            val cat = if (out) Recognition.guess(text, d.learned, Cats.guessIds(d, received = false), Recognition.peopleOf(d))?.categoryId
                else MoneyIn.guessReceived(d, text)?.categoryId
            Item(ln, title, if (out) TxKind.OUT else TxKind.IN, cat, skip)
        }
    }

    /**
     * Adds the lines that aren't skipped, or with [picked] (indexes into [items]) exactly the ticked ones
     * (audit 4 pick 10A). Returns the new data and how many were added.
     */
    fun apply(d: WalletData, items: List<Item>, accountId: String, picked: Set<Int>? = null): Pair<WalletData, Int> {
        var out = d
        var n = 0
        for ((i, it) in items.withIndex()) if (if (picked != null) i in picked else it.skip == Skip.NONE) {
            val note = it.line.purpose.take(200).takeIf { p -> p.isNotBlank() && p != it.title } ?: ""
            // Money in nothing recognised is other money in, never income (pick 9A).
            val cat = it.categoryId ?: if (it.kind == TxKind.OUT) "other" else MoneyIn.otherIn(out).let { (o2, c) -> out = o2; c }
            out = Ops.addTx(out, Tx(0, it.kind, Math.abs(it.line.cents), it.title, accountId, it.line.date, cat, memo = note)).first
            n++
        }
        return out to n
    }

    /** A short name: the payee, without card-payment noise; else the start of the purpose. */
    fun title(ln: Line): String {
        val base = ln.name.ifBlank { ln.purpose }
        return base.replace(Regex("(?i)\\b(sagt danke|gmbh & co\\.? kg|gmbh|ag|e\\.k\\.|kg)\\b"), "")
            .replace(Regex("\\s+"), " ").trim().trim(',', '.', '-', '/').take(40).ifBlank { "Bank" }
    }

    private fun norm(s: String) = s.trim().trim('"').lowercase().replace(Regex("\\s+"), " ")
    private fun find(h: List<String>, names: List<String>): Int { for (n in names) { val i = h.indexOf(n); if (i >= 0) return i }; return -1 }

    /** Splits one CSV line; quotes may hold the separator and doubled quotes. */
    fun split(line: String, sep: Char): List<String> {
        val out = ArrayList<String>()
        val sb = StringBuilder()
        var q = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                q && c == '"' && i + 1 < line.length && line[i + 1] == '"' -> { sb.append('"'); i++ }
                c == '"' -> q = !q
                !q && c == sep -> { out += sb.toString(); sb.clear() }
                else -> sb.append(c)
            }
            i++
        }
        out += sb.toString()
        return out
    }

    private val DATE_FORMATS = listOf("dd.MM.yyyy", "dd.MM.yy", "yyyy-MM-dd", "dd/MM/yyyy", "d.M.yyyy").map { DateTimeFormatter.ofPattern(it) }

    fun date(s: String): LocalDate? {
        val t = s.trim().trim('"').take(10).trim()
        for (f in DATE_FORMATS) runCatching { return LocalDate.parse(t, f) }
        return null
    }

    /** "-1.234,56", "1234.56", "−12,30 €", "12,30-" → cents. */
    fun amount(s: String): Cents? {
        var t = s.trim().trim('"').replace("€", "").replace("EUR", "").replace('−', '-').replace(" ", "").replace(" ", "")
        if (t.isEmpty()) return null
        var neg = false
        if (t.endsWith("-")) { neg = true; t = t.dropLast(1) }
        if (t.startsWith("-")) { neg = true; t = t.drop(1) } else if (t.startsWith("+")) t = t.drop(1)
        val lastComma = t.lastIndexOf(','); val lastDot = t.lastIndexOf('.')
        val dec = when {
            lastComma > lastDot -> ','
            lastDot > lastComma && t.length - lastDot - 1 != 3 -> '.'
            else -> null
        }
        val (whole, frac) = if (dec != null) t.substringBeforeLast(dec) to t.substringAfterLast(dec) else t to ""
        val w = whole.replace(".", "").replace(",", "").takeIf { it.all { c -> c.isDigit() } && it.isNotEmpty() } ?: if (whole.isEmpty() && frac.isNotEmpty()) "0" else return null
        if (!frac.all { it.isDigit() } || frac.length > 2) return null
        val c = w.toLong() * 100 + frac.padEnd(2, '0').ifEmpty { "00" }.toLong()
        return if (neg) -c else c
    }
}
