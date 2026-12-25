package app.simplewallet.core

import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Reading a bank's CSV export (14 Dec pick 4A): Sparkasse, ING, DKB, N26, comdirect, Volksbank, PayPal and most
 * others; any other bank after the user says which column is what (15 Dec pick 9A). Finds the header line, the date, amount, name and purpose columns, and turns each line into a new entry.
 * Lines already in the app (typed by hand or booked as recurring) are skipped. Nothing leaves the phone.
 */
object BankCsv {
    /** [cur]: the currency the file names for this line (null = the account's own). */
    data class Line(val date: LocalDate, val cents: Cents, val name: String, val purpose: String, val cur: String? = null)

    /** Why a line isn't ticked. [NO_RATE]: in a currency without a saved rate, so it can't be worked out yet. */
    enum class Skip { NONE, DUPLICATE, RECURRING, MOVE, SPLIT, NO_RATE }

    /** [match]: what a new line really is (your salary, your rent, a move); adding it books that instead of a new entry. */
    data class Item(val line: Line, val title: String, val kind: TxKind, val categoryId: String?, val skip: Skip, val match: BankMatch.Match? = null)

    /**
     * Which column holds what, counted from 0 ([header] is the header line; -1 = none). Set by the user when the
     * file's columns aren't known (15 Dec pick 9A).
     */
    data class Columns(val header: Int, val date: Int, val amount: Int, val name: Int)

    /**
     * [headers], [guess] and [key] are filled when the columns weren't found by name, so the user can pick them:
     * [key] names this bank's layout, to remember the pick for the next file.
     */
    class Result(val lines: List<Line>, val bank: String?, val error: String? = null,
                 val headers: List<String> = emptyList(), val guess: Columns? = null, val key: String? = null,
                 /** Lines that look like payments but couldn't be read, and ones the bank cancelled. */
                 val unread: Int = 0, val cancelled: Int = 0)

    // German banks first, then English, French, Spanish, Italian, Dutch and Polish headers (15 Dec pick 9A).
    private val DATE_COLS = listOf("buchungstag", "buchungsdatum", "buchung", "datum", "date", "booking date", "valutadatum", "wertstellung", "valuta", "value date",
        "posting date", "transaction date", "trans. date", "started date", "completed date", "date opération", "date de l'opération", "date operation", "fecha", "fecha operación",
        "fecha valor", "data", "data operazione", "data contabile", "boekdatum", "transactiedatum", "data operacji", "data księgowania")
    private val AMOUNT_COLS = listOf("betrag (eur)", "betrag (€)", "betrag", "amount (eur)", "amount", "umsatz", "brutto", "netto", "betrag in eur",
        "amount (usd)", "amount (gbp)", "transaction amount", "value", "montant", "montant (eur)", "importe", "importo", "bedrag", "bedrag (eur)", "kwota")
    private val NAME_COLS = listOf("beguenstigter/zahlungspflichtiger", "begünstigter/zahlungspflichtiger", "auftraggeber/empfänger", "auftraggeber / begünstigter", "zahlungsempfänger*in", "zahlungsempfänger", "empfänger", "payee", "partner name", "name", "gegenkonto name", "zahlungspflichtige*r", "auftraggeber",
        "merchant", "counterparty", "beneficiary", "tiers", "bénéficiaire", "beneficiario", "naam / omschrijving", "naam", "nadawca / odbiorca", "kontrahent")
    private val PURPOSE_COLS = listOf("verwendungszweck", "buchungstext", "payment reference", "beschreibung", "description", "betreff", "vorgang",
        "details", "memo", "reference", "transaction description", "libellé", "libelle", "concepto", "descripción", "descrizione", "causale", "omschrijving", "mededelingen", "opis", "tytuł")
    private val SOLL_COLS = listOf("soll", "ausgang", "debit", "debit amount", "paid out", "money out", "withdrawals", "débit", "cargo", "addebiti", "af", "obciążenia")
    private val CUR_COLS = listOf("währung", "waehrung", "currency", "devise", "divisa", "moneda", "munt", "moeda", "waluta", "para birimi")
    private val STATE_COLS = listOf("status", "state", "zustand", "statut", "estado", "stato", "stan")
    /** One column that says whether money left or came: S/H (Volksbank), Af Bij (ING NL), Debit/Credit. */
    private val SIDE_COLS = listOf("s/h", "soll/haben", "af bij", "af/bij", "debit/credit", "credit/debit", "cdi", "sens")
    private val SIDE_OUT = setOf("S", "SOLL", "AF", "DEBIT", "D", "DBIT")
    private val NOT_PAID = Regex("(?iu)revert|cancel|declin|reject|fail|storn|abgelehnt|fehlgeschlagen|annul|refus|rechaz|rifiut|odrzuc|pending|vorgemerkt|ausstehend")
    private val HABEN_COLS = listOf("haben", "eingang", "credit", "credit amount", "paid in", "money in", "deposits", "crédit", "abono", "accrediti", "bij", "uznania")

    fun parse(text: String, cols: Columns? = null): Result {
        val clean = text.removePrefix("﻿")
        val raw = clean.lines().filter { it.isNotBlank() }
        if (raw.isEmpty()) return Result(emptyList(), null, "empty")
        val sep = listOf(';', ',', '\t').maxByOrNull { s -> raw.take(30).maxOf { l -> split(l, s).size } } ?: ';'
        val table = raw.map { split(it, sep) }
        if (cols != null) return lines(table, cols.header, cols.date, cols.amount, -1, -1, cols.name, -1, -1).let { if (it.lines.isEmpty()) Result(it.lines, null, "noLines", unread = it.unread) else it }
        // The header is the first line with a date column and an amount (or Soll/Haben) column.
        val hi = table.indexOfFirst { r -> val low = r.map { norm(it) }; find(low, DATE_COLS) >= 0 && (find(low, AMOUNT_COLS) >= 0 || find(low, SOLL_COLS) >= 0) }
        if (hi < 0) return unknown(table)
        val h = table[hi].map { norm(it) }
        val di = find(h, DATE_COLS)
        val ai = find(h, AMOUNT_COLS)
        val si = find(h, SOLL_COLS)
        val hbi = find(h, HABEN_COLS)
        val ni = find(h, NAME_COLS)
        val pi = find(h, PURPOSE_COLS)
        // Some banks write the sign in a separate S/H column (Volksbank).
        val shi = h.indexOfFirst { it in SIDE_COLS }
        val out = lines(table, hi, di, ai, si, hbi, ni, pi, shi, find(h, CUR_COLS), find(h, STATE_COLS))
        val bank = when {
            "beguenstigter/zahlungspflichtiger" in h -> "Sparkasse"
            "auftraggeber/empfänger" in h -> "ING"
            "zahlungsempfänger*in" in h -> "DKB"
            "payee" in h && "amount (eur)" in h -> "N26"
            else -> null
        }
        return if (out.lines.isEmpty()) unknown(table) else Result(out.lines, bank, unread = out.unread, cancelled = out.cancelled)
    }

    private fun lines(table: List<List<String>>, hi: Int, di: Int, ai: Int, si: Int, hbi: Int, ni: Int, pi: Int, shi: Int, ci: Int = -1, sti: Int = -1): Result {
        val rows = table.drop(hi + 1)
        val mdy = monthFirst(rows.mapNotNull { it.getOrNull(di) })
        val out = ArrayList<Line>()
        var unread = 0
        var cancelled = 0
        for (r in rows) {
            val date = r.getOrNull(di)?.let { date(it, mdy) }
            if (date == null) { if (ai >= 0 && !r.getOrNull(di).isNullOrBlank() && r.size > maxOf(di, ai) && amount(r[ai])?.let { it != 0L } == true) unread++; continue }
            var cents = if (ai >= 0) r.getOrNull(ai)?.let { amount(it) } else null
            if (cents == null && si >= 0) {
                val s = r.getOrNull(si)?.let { amount(it) }
                val hb = if (hbi >= 0) r.getOrNull(hbi)?.let { amount(it) } else null
                cents = when { s != null && s != 0L -> -Math.abs(s); hb != null -> Math.abs(hb); else -> null }
            }
            if (cents == null) { unread++; continue }
            if (cents == 0L) continue
            // Cancelled, declined or not booked yet: no money moved.
            if (sti >= 0 && r.getOrNull(sti)?.let { NOT_PAID.containsMatchIn(it) } == true) { cancelled++; continue }
            if (shi >= 0) r.getOrNull(shi)?.trim()?.trim('"')?.uppercase()?.takeIf { it.isNotEmpty() }?.let { s -> cents = if (s in SIDE_OUT) -Math.abs(cents!!) else Math.abs(cents!!) }
            val name = r.getOrNull(ni)?.trim().orEmpty()
            val purpose = r.getOrNull(pi)?.trim().orEmpty()
            out += Line(date, cents!!, name, purpose, if (ci >= 0) r.getOrNull(ci)?.trim()?.trim('"')?.uppercase()?.takeIf { Currency.known(it) } else null)
        }
        return Result(out, null, unread = unread, cancelled = cancelled)
    }

    /**
     * A file whose columns aren't known: a guess for the user to check (15 Dec pick 9A). The header is the first
     * line (when it has no date in it); the date column is the one with the most dates, the amount column the one
     * with the most amounts, the name the one with the longest texts.
     */
    private fun unknown(table: List<List<String>>): Result {
        if (table.size < 2) return Result(emptyList(), null, "noHeader")
        val first = table[0]
        val hi = if (first.none { date(it) != null || date(it, true) != null }) 0 else -1
        val rows = table.drop(hi + 1).take(60)
        val width = table.maxOf { it.size }
        fun score(f: (String) -> Boolean) = (0 until width).map { j -> rows.count { r -> r.getOrNull(j)?.let { v -> v.isNotBlank() && f(v) } == true } }
        val ds = score { v -> date(v) != null || date(v, true) != null }
        val di = ds.indices.maxByOrNull { ds[it] }?.takeIf { ds[it] > 0 } ?: return Result(emptyList(), null, "noHeader")
        val am = score { v -> date(v) == null && date(v, true) == null && amount(v) != null && (v.contains('.') || v.contains(',') || v.trim().startsWith("-")) }
        val ai = am.indices.filter { it != di }.maxByOrNull { am[it] }?.takeIf { am[it] > 0 } ?: -1
        val len = (0 until width).map { j -> rows.sumOf { r -> r.getOrNull(j)?.takeIf { v -> amount(v) == null && date(v) == null }?.length ?: 0 } }
        val ni = len.indices.filter { it != di && it != ai }.maxByOrNull { len[it] }?.takeIf { len[it] > 0 } ?: -1
        val headers = (0 until width).map { j -> (if (hi >= 0) first.getOrNull(j)?.trim()?.trim('"') else null)?.takeIf { it.isNotBlank() } ?: rows.firstOrNull()?.getOrNull(j)?.trim()?.trim('"').orEmpty() }
        val key = if (hi >= 0) first.joinToString("|") { norm(it) } else "cols:$width"
        return Result(emptyList(), null, "noHeader", headers, Columns(hi, di, ai, ni), key)
    }

    /**
     * Whether a date column is written month first (12/31/2026, US). Decided by a day above 12 in either place;
     * when no line tells, month first only for a phone in the US.
     */
    fun monthFirst(values: List<String>): Boolean {
        val parts = values.mapNotNull { v -> Regex("""^\s*"?(\d{1,2})/(\d{1,2})/\d{2,4}""").find(v)?.groupValues?.let { it[1].toInt() to it[2].toInt() } }
        if (parts.isEmpty()) return false
        if (parts.any { it.first > 12 }) return false
        if (parts.any { it.second > 12 }) return true
        return Region.phone.country.equals("US", true)
    }

    /**
     * What each line would become in [accountId]: money out = spending with a guessed category, money in = money in
     * with a guessed category. Already in the app (same amount within 3 days in that account) = skipped; booked by
     * a recurring payment = skipped as recurring.
     */
    fun plan(d: WalletData, lines: List<Line>, accountId: String): List<Item> {
        val used = HashSet<Long>()
        val usedIds = HashSet<String>()
        val l = Ledger(d)
        // A file without a currency column is in the account's own currency.
        val own = l.curOf(l.account(accountId))
        val sorted = lines.sortedBy { it.date }
        // First every line that is here as one entry, so a split or a due payment never takes its place.
        val matches = sorted.map { ln ->
            val out = ln.cents < 0
            val cur = curOf(d, ln, own)
            d.txs.firstOrNull { t ->
                // A move into this account is money in here (audit 4 pick 10A, LOGIC-104).
                val into = !out && t.kind == TxKind.MOVE && t.toAccountId == accountId
                t.id !in used && (t.accountId == accountId || into) && l.amountIn(t, cur) == Math.abs(ln.cents) &&
                    Math.abs(t.date.toEpochDay() - ln.date.toEpochDay()) <= 3 &&
                    (if (out) t.kind in setOf(TxKind.OUT, TxKind.BILL, TxKind.LEND, TxKind.MOVE) else t.kind in setOf(TxKind.IN, TxKind.REPAY, TxKind.MOVE))
            }?.also { used += it.id }
        }
        return sorted.mapIndexed { i, ln ->
            val out = ln.cents < 0
            val title = title(ln)
            val text = "$title ${ln.purpose}"
            val cur = curOf(d, ln, own)
            val match = matches[i]
            val rule = BankRules.of(d, title)
            val real = if (match != null) null else BankRules.move(d, rule, accountId) ?: BankMatch.find(d, ln.cents, ln.date, text, accountId, cur, used, usedIds)
            when (real?.how) {
                BankMatch.How.RECURRING, BankMatch.How.PLANNED -> usedIds += real.id
                BankMatch.How.SPLIT -> used += real.id.split(',').map { it.toLong() }
                else -> Unit
            }
            val skip = when {
                match != null && match.sourceId != null && d.recurring.any { it.id == match.sourceId } -> Skip.RECURRING
                match != null && match.kind == TxKind.MOVE -> Skip.MOVE
                match != null -> Skip.DUPLICATE
                real?.how == BankMatch.How.SPLIT -> Skip.SPLIT
                !l.hasRate(cur) -> Skip.NO_RATE
                else -> Skip.NONE
            }
            val cat = BankRules.category(d, rule, out) ?: if (out) Recognition.guess(text, d.learned, Cats.guessIds(d, received = false), Recognition.peopleOf(d))?.categoryId
                else MoneyIn.guessReceived(d, text)?.categoryId
            Item(ln, rule?.name?.ifBlank { null } ?: title, if (out) TxKind.OUT else TxKind.IN, cat, skip, real)
        }
    }

    private fun curOf(d: WalletData, ln: Line, own: String?): String? = (ln.cur ?: own)?.takeIf { it != d.settings.currency }

    /**
     * Adds the lines that aren't skipped, or with [picked] (indexes into [items]) exactly the ticked ones
     * (audit 4 pick 10A): a matched line confirms the salary, pays the rent or becomes a move. Returns the new data and
     * how many were added. Lines in a currency without a rate are never added.
     */
    fun apply(d: WalletData, items: List<Item>, accountId: String, picked: Set<Int>? = null, today: LocalDate = LocalDate.now()): Pair<WalletData, Int> {
        var out = d
        var n = 0
        val own = Ledger(d).let { it.curOf(it.account(accountId)) }
        for ((i, it) in items.withIndex()) if (it.skip != Skip.NO_RATE && if (picked != null) i in picked else it.skip == Skip.NONE) {
            val note = it.line.purpose.take(200).takeIf { p -> p.isNotBlank() && p != it.title } ?: ""
            // Money in nothing recognised is other money in, never income (pick 9A).
            val cat = it.categoryId ?: if (it.kind == TxKind.OUT) "other" else MoneyIn.otherIn(out).let { (o2, c) -> out = o2; c }
            val abs = Math.abs(it.line.cents)
            val fx = curOf(out, it.line, own)?.let { c -> Ledger(out).rate(c)?.let { r -> Fx(c, abs, r) } }
            val tx = Tx(0, it.kind, fx?.let { f -> Money.convert(abs, f.rate) } ?: abs, it.title, accountId, it.line.date, cat, memo = note, fx = fx).let { t -> Bulk.forAccount(out, t, accountId) } ?: continue
            val m = it.match?.takeIf { m -> m.how != BankMatch.How.SPLIT }
            out = if (m != null) BankMatch.apply(out, m, tx, today) else Ops.addTx(out, tx).first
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

    private val DATE_FORMATS = listOf("dd.MM.yyyy", "dd.MM.yy", "yyyy-MM-dd", "yyyyMMdd", "d/M/yyyy", "d.M.yyyy", "d-M-yyyy", "d/M/yy").map { DateTimeFormatter.ofPattern(it) }
    private val MDY_FORMATS = listOf("yyyy-MM-dd", "yyyyMMdd", "M/d/yyyy", "M/d/yy").map { DateTimeFormatter.ofPattern(it) }

    /** A date like 31.12.2026, 2026-12-31 or 31/12/2026; [mdy] reads 12/31/2026 (month first) instead. */
    fun date(s: String, mdy: Boolean = false): LocalDate? {
        val t = s.trim().trim('"').take(10).trim()
        for (f in if (mdy) MDY_FORMATS else DATE_FORMATS) runCatching { LocalDate.parse(t, f) }.getOrNull()?.takeIf { it.year in 1990..2100 }?.let { return it }
        return null
    }

    /** "-1.234,56", "1234.56", "−12,30 €", "12,30-" → cents. */
    fun amount(s: String): Cents? {
        var t = s.trim().trim('"').replace(Regex("""[€${'$'}£¥₹₺₩₪₱฿]|\b[A-Z]{3}\b"""), "").replace('−', '-').replace(" ", "").replace(" ", "").replace("'", "")
        // (12,30) = minus in English statements.
        if (t.startsWith("(") && t.endsWith(")")) t = "-" + t.drop(1).dropLast(1)
        if (t.isEmpty()) return null
        var neg = false
        if (t.endsWith("-")) { neg = true; t = t.dropLast(1) }
        if (t.startsWith("-")) { neg = true; t = t.drop(1) } else if (t.startsWith("+")) t = t.drop(1)
        val lastComma = t.lastIndexOf(','); val lastDot = t.lastIndexOf('.')
        val dec = when {
            // "1,500" and "120,000": three digits after the comma are thousands, a bank never writes tenths of a cent.
            lastDot < 0 && Regex("\\d{1,3}(,\\d{3})+").matches(t) -> null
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
