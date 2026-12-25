package app.simplewallet.core

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * What an entry typed on + probably is (25 Dec picks 9 to 18): a payment that is already in Recurring, something planned,
 * bought with a goal's money, money back for a purchase, a deposit, your own money moved, or typed twice. It only finds
 * things; nothing is booked differently without the line on + saying so.
 */
object Typed {
    private fun words(s: String): List<String> = Recognition.normalise(s).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
    private fun key(s: String): String = words(s).joinToString(" ")

    /** Is one of [phrases] in [text], as whole words? */
    private fun says(text: String, phrases: Collection<List<String>>): Boolean {
        val w = words(text)
        return phrases.any { p -> w.windowed(p.size).any { it == p } }
    }
    private fun phrases(s: String): List<List<String>> = s.split(',').map { words(it) }.filter { it.isNotEmpty() }

    private fun days(a: LocalDate, b: LocalDate): Long = abs(ChronoUnit.DAYS.between(a, b))

    // ---------- 10: already in Recurring ----------

    /**
     * The recurring payment (or pay, [income]) that [text] typed for [cents] on [date] is: its name is in the text, it is
     * due around then (or already waits for a yes), and the amount isn't something completely different. [cents] is in the
     * main currency; 0 while no amount is typed.
     */
    fun recurring(d: WalletData, text: String, cents: Cents, date: LocalDate, income: Boolean, today: LocalDate): Recurring? {
        if (text.isBlank()) return null
        val l = Ledger(d, today)
        return d.recurring.filter { r ->
            r.income == income && r.stockId == null && !r.isMove && !Life.isOver(r) && !Life.isOpenPause(r) && l.hasRate(r.currency) && BankMatch.sameName(r.name, text) && due(r, date) &&
                (cents <= 0 || l.mainAmount(r).let { u -> abs(u - cents) * 2 <= u })
        }.minWithOrNull(compareBy({ days(it.nextDate, date) }, { it.name }))
    }

    /** Is the next date of [r] close enough to [date] to be this payment? One that is long due counts too. */
    private fun due(r: Recurring, date: LocalDate): Boolean {
        if (!r.nextDate.isAfter(date)) return true
        val early = when (r.unit) { RepeatUnit.WEEK -> 2L * r.every; else -> 10L }
        return !r.nextDate.isAfter(date.plusDays(minOf(early, 10L)))
    }

    /** The date [r] asks for after the one that is due now; null when that was its last. */
    fun nextOf(r: Recurring): LocalDate? = Life.booked(r, r.nextDate).takeIf { !Life.isOver(it) }?.nextDate

    /** Books [t] as this time's payment of the recurring [id]: once, with what you typed ([cat]: a category picked by hand for this one); the next date moves on. */
    fun payRecurring(d: WalletData, id: String, t: Tx, today: LocalDate, cat: String? = null): WalletData {
        val r = d.recurring.firstOrNull { it.id == id } ?: return Ops.addTx(d, t).first
        val code = r.currency?.takeIf { it != d.settings.currency }
        val amount = if (code == null) t.amountCents else t.fx?.takeIf { it.code == code }?.cents
        val done = AskFirst.arrived(d, id, t.date, today, amount, t.accountId)
        val mine = done.txs.lastOrNull { x -> x.id >= d.nextId && x.sourceId == id && (x.kind == TxKind.BILL || x.kind == TxKind.IN) } ?: return Ops.addTx(d, t).first
        // What was typed counts: the amount the bank took, the note, the tags, the receipt.
        val fx = t.fx ?: mine.fx?.let { f -> if (r.income || t.amountCents <= 0) f else f.copy(rate = f.cents.toDouble() / t.amountCents, feeCents = 0) }
        val typed = mine.copy(amountCents = t.amountCents, fx = fx, memo = t.memo, tags = t.tags, photo = t.photo, care = t.care, categoryId = cat ?: mine.categoryId)
        val out = Ops.updateTx(done, typed)
        return if (t.bills != null) Ops.setBills(out, mine.id, t.bills) else out
    }

    // ---------- 11: something planned ----------

    /** The planned payment [text] typed for [cents] is; a move, a loan or paying back borrowed money isn't one. */
    fun planned(d: WalletData, text: String, cents: Cents): Planned? {
        if (text.isBlank()) return null
        val debts = Ops.borrowedOpen(d).map { it.planned.id }.toSet()
        return d.planned.filter { p ->
            !p.done && p.kind != TxKind.MOVE && p.kind != TxKind.LEND && p.id !in debts && BankMatch.sameName(p.name, text) &&
                (cents <= 0 || (cents * 5 >= p.amountCents * 2 && cents * 2 <= p.amountCents * 5))
        }.minWithOrNull(compareBy({ abs(it.amountCents - cents) }, { it.date ?: LocalDate.MAX }))
    }

    /** Books [t] as the planned payment [id]: the plan closes with what was really paid. */
    fun payPlanned(d: WalletData, id: String, t: Tx, cat: String? = null): WalletData {
        val done = Ops.payPlanned(d, id, t.date, t.amountCents, t.accountId)
        val mine = done.txs.filter { x -> x.id >= d.nextId && x.sourceId == id }
        val x = mine.singleOrNull() ?: return done
        val out = Ops.updateTx(done, x.copy(amountCents = t.amountCents, fx = t.fx ?: x.fx, memo = t.memo.ifBlank { x.memo }, tags = t.tags.ifEmpty { x.tags }, photo = t.photo ?: x.photo, care = t.care ?: x.care, kind = if (cat != null) TxKind.OUT else x.kind, categoryId = cat ?: x.categoryId))
        return if (t.bills != null) Ops.setBills(out, x.id, t.bills) else out
    }

    // ---------- 12: bought with a goal's money ----------

    /** The buy goal [text] is about, when its money is about what this costs (at least half of it is used). */
    fun goal(d: WalletData, text: String, cents: Cents, today: LocalDate): Goal? {
        if (text.isBlank() || cents <= 0) return null
        val l = Ledger(d, today)
        return d.goals.filter { g -> Goals.isBuy(g) && !g.done && BankMatch.sameName(g.name, text) && Goals.held(l, g).let { it > 0 && cents * 2 >= it } }
            .minByOrNull { abs(Goals.held(l, it) - cents) }
    }

    // ---------- 13: money back for a purchase ----------

    /**
     * The purchase or bill that [cents] coming back is probably for: the name without the refund words ("Zalando refund"),
     * then the one that cost exactly this, then the newest. Without a name only a single exact amount counts.
     */
    fun purchase(l: Ledger, text: String, cents: Cents, date: LocalDate): Tx? {
        val said = Recognition.refundWords(text)
        val name = words(text).filterNot { w -> said.any { r -> w == r || (r.length >= 6 && (w.startsWith(r) || w.endsWith(r))) } }.joinToString(" ")
        val open = l.refundable().filter { !it.date.isAfter(date) && ChronoUnit.DAYS.between(it.date, date) <= 400 }
        fun left(t: Tx) = t.amountCents - l.refundedFor(t.id)
        if (name.isBlank()) return if (said.isEmpty() || cents <= 0) null else open.filter { left(it) == cents }.singleOrNull()
        val named = open.filter { BankMatch.sameName(Recognition.normalise(it.title), name) && (cents <= 0 || left(it) >= cents) }
        return named.firstOrNull { cents > 0 && left(it) == cents } ?: named.firstOrNull()
    }

    // ---------- 14, 15: a deposit you get back ----------

    private val DEPOSIT = phrases("kaution, mietkaution, kautionszahlung, deposit, security deposit, flat deposit, rent deposit, fianza, caution, depot de garantie, cauzione, deposito cauzionale, kaucja, caucao, depozito, kira depozitosu")
    private val NO_DEPOSIT = phrases("pfand, flaschenpfand, leergut, bottle, bottles, flaschen, cash deposit")

    /** "Kaution", "Flat deposit": money you get back later; never the deposit on bottles. */
    fun isDeposit(text: String): Boolean = says(text, DEPOSIT) && !says(text, NO_DEPOSIT)

    /** Pays a deposit: not spending; it waits as money to get back ([from] says who has it, [back] when it's due). */
    fun payDeposit(d: WalletData, t: Tx, from: String, back: LocalDate?): WalletData {
        val name = t.title.trim()
        val d1 = Ops.lend(d, name, t.amountCents, t.accountId, t.date, t.fx, t.bills)
        val o = d1.owed.last()
        return d1.copy(
            owed = d1.owed.map { if (it.id == o.id) it.copy(deposit = true, note = from.trim(), expected = back) else it },
            txs = d1.txs.map { if (it.sourceId == o.id && it.kind == TxKind.LEND) it.copy(title = name, memo = t.memo, tags = t.tags, photo = t.photo, care = t.care) else it }
        )
    }

    /** The open deposit that received money is: named in [text], or [text] says deposit and it is the closest in amount. */
    fun deposit(d: WalletData, text: String, cents: Cents, today: LocalDate): Owed? {
        val l = Ledger(d, today)
        val open = l.openOwed.filter { it.deposit && l.owedLeft(it) > 0 }
        if (open.isEmpty() || text.isBlank()) return null
        fun near(list: List<Owed>) = list.minByOrNull { abs(l.owedLeft(it) - cents) }
        return near(open.filter { o -> BankMatch.sameName(o.name, text) || (o.note.isNotBlank() && BankMatch.sameName(o.note, text)) }) ?: if (isDeposit(text)) near(open) else null
    }

    /**
     * A deposit came back with [t]. When less came back, [kept] says the rest is gone: it becomes spending that day (in
     * [categoryId]) and the deposit closes; else the rest stays open. More than was paid is ordinary money received.
     */
    fun depositBack(d: WalletData, id: String, t: Tx, kept: Boolean, keptTitle: String, categoryId: String): WalletData {
        val o = d.owed.firstOrNull { it.id == id } ?: return Ops.receive(d, t, 0, null)
        val rest = Ledger(d, t.date).owedLeft(o) - t.amountCents
        val d1 = Ops.receivePayback(d, id, t).let { x ->
            x.copy(txs = x.txs.map { if (it.id >= d.nextId && it.sourceId == id) it.copy(memo = t.memo, tags = t.tags, photo = t.photo, care = t.care) else it })
        }
        if (!kept || rest <= 0) return d1
        // Nothing moves on the account: the rest left it when the deposit was paid. Only now it is spent.
        val d2 = Ops.settleOwed(d1, id, t.date, rest, t.accountId, CashBills())
        return Ops.addTx(d2, Tx(0, TxKind.OUT, rest, keptTitle, t.accountId, t.date, categoryId = categoryId, bills = CashBills())).first
    }

    // ---------- 16: your own money, typed as spending ----------

    enum class OwnHow { CARD, CASH, SAVINGS }
    /** [accountId]: where the money goes instead of being spent. */
    data class Own(val how: OwnHow, val accountId: String)

    private val CARD = phrases("credit card, creditcard, card payment, card bill, kreditkarte, kreditkartenabrechnung, visa, mastercard, amex, american express, tarjeta de credito, carte de credit, carta di credito, karta kredytowa, cartao de credito, kredi karti")
    private val CASH = phrases("atm, cash withdrawal, withdrawal, geldautomat, bankautomat, bargeld, bargeldabhebung, abhebung, geld abgehoben, geld abheben, cajero, cajero automatico, retirada de efectivo, distributeur, retrait, retrait especes, bancomat, prelievo, bankomat, wyplata z bankomatu, multibanco, levantamento, bankamatik, atm cekim, nakit cekme")
    private val SAVE = phrases("savings, saving, to savings, sparen, sparkonto, tagesgeld, tagesgeldkonto, erspartes, ersparnisse, ahorro, ahorros, epargne, livret a, risparmi, risparmio, oszczednosci, poupanca, birikim, tasarruf")

    /**
     * Money that only changes place, typed as spending from [accountId]: paying the credit card, cash from the machine,
     * or moving it to savings. An account's own name counts too ("Visa Gold", "Konto 2").
     */
    fun own(d: WalletData, text: String, accountId: String, today: LocalDate): Own? {
        if (text.isBlank()) return null
        val from = d.accounts.firstOrNull { it.id == accountId } ?: return null
        val others = d.accounts.filter { it.id != accountId && !it.archived }
        val named = others.filter { a -> words(a.name).let { n -> n.joinToString(" ").length >= 4 && words(text) == n } }
        fun how(a: Account) = Own(when (a.kind) { AccountKind.CARD -> OwnHow.CARD; AccountKind.CASH -> OwnHow.CASH; else -> OwnHow.SAVINGS }, a.id)
        named.firstOrNull()?.takeIf { from.kind != AccountKind.CARD }?.let { return how(it) }
        if (from.kind != AccountKind.CARD && says(text, CARD)) {
            val l = Ledger(d, today)
            val cards = others.filter { it.kind == AccountKind.CARD }
            (cards.filter { BankMatch.sameName(it.name, text) }.firstOrNull() ?: cards.maxByOrNull { -l.balance(it.id) })?.let { return Own(OwnHow.CARD, it.id) }
        }
        if (from.kind != AccountKind.CASH && says(text, CASH)) others.firstOrNull { it.kind == AccountKind.CASH }?.let { return Own(OwnHow.CASH, it.id) }
        if (from.kind != AccountKind.CARD && says(text, SAVE)) others.firstOrNull { it.savings == SavingsMode.WHOLE && it.kind != AccountKind.CARD && it.kind != AccountKind.CASH }?.let { return Own(OwnHow.SAVINGS, it.id) }
        return null
    }

    // ---------- 17, 18: twice, or a slipped comma ----------

    /** The same thing already there: same name and amount on that day, or booked by Recurring within three days of it. */
    fun twice(d: WalletData, kind: TxKind, text: String, cents: Cents, date: LocalDate): Tx? {
        val k = key(text)
        if (k.isEmpty() || cents <= 0 || (kind != TxKind.OUT && kind != TxKind.IN)) return null
        val recs = d.recurring.map { it.id }.toSet()
        return d.txs.lastOrNull { t ->
            t.amountCents == cents && key(t.title) == k && when {
                t.kind == kind && t.sourceId !in recs -> t.date == date
                t.kind == (if (kind == TxKind.OUT) TxKind.BILL else TxKind.IN) && t.sourceId in recs -> days(t.date, date) <= 3
                else -> false
            }
        }
    }

    /**
     * What this name usually costs, when [cents] looks like a slipped comma: eight times more, or less, than usual, and
     * further away than anything before. Needs five earlier entries, so it doesn't cry wolf; null = nothing to say.
     */
    fun usually(d: WalletData, kind: TxKind, text: String, cents: Cents): Cents? {
        val k = key(text)
        if (k.isEmpty() || cents <= 0 || (kind != TxKind.OUT && kind != TxKind.IN)) return null
        val past = d.txs.filter { it.kind == kind && it.group == null && it.amountCents > 0 && key(it.title) == k }.map { it.amountCents }.sorted()
        if (past.size < 5) return null
        val mid = past[past.size / 2]
        val odd = (cents >= mid * 8 && cents > past.last() * 2) || (cents * 8 <= mid && cents * 2 < past.first())
        return if (odd) mid else null
    }

    // ---------- 9: could be recurring ----------

    private val SHOPS = setOf("groc", "eat", "fuel", "shop", "drug", "clothes")

    /** Is a saved spend the kind of thing that comes every month (a subscription) and not in Recurring yet? Never for shops. */
    fun asksRecurring(d: WalletData, t: Tx): Boolean {
        if (t.kind != TxKind.OUT || t.title.isBlank() || t.sourceId != null || t.group != null || key(t.title) in d.settings.noRecAsk || known(d, t.title)) return false
        if (t.categoryId in SHOPS) return false
        return t.categoryId == SUBS || Recognition.builtIn(t.title, setOf(SUBS))?.let { !it.typo } == true
    }
    const val SUBS = "subs"

    private fun known(d: WalletData, name: String) = d.recurring.any { !Life.isOver(it) && BankMatch.sameName(it.name, name) }

    /** "Never ask for Netflix", or No on the Recurring page. */
    fun neverAsk(d: WalletData, name: String): WalletData = d.copy(settings = d.settings.copy(noRecAsk = d.settings.noRecAsk + key(name)))

    /** Three months in a row: [cents] is the last amount, [day] about which day of the month, [last] the latest one. */
    data class Found(val name: String, val cents: Cents, val day: Int, val last: Tx, val income: Boolean)

    /**
     * What looks recurring but isn't in Recurring: the same name once a month, three months in a row up to this or last
     * month, for about the same amount (10 %) on about the same day (five days). Biggest first.
     */
    fun looksRecurring(d: WalletData, today: LocalDate): List<Found> {
        val from = YearMonth.from(today).minusMonths(3).atDay(1)
        return d.txs.filter { t ->
            (t.kind == TxKind.OUT || (t.kind == TxKind.IN && MoneyIn.countsAsIncome(d, t.categoryId))) && t.sourceId == null && t.group == null && t.refundOf == null &&
                t.title.isNotBlank() && !t.date.isBefore(from) && !t.date.isAfter(today) && t.sid.let { it == null || !Partner.isPartners(d, t) }
        }.groupBy { it.kind to key(it.title) }.mapNotNull { (k, ts) ->
            if (k.second.isEmpty() || k.second in d.settings.noRecAsk) return@mapNotNull null
            val byMonth = ts.groupBy { YearMonth.from(it.date) }
            if (byMonth.values.any { it.size > 1 }) return@mapNotNull null
            val end = byMonth.keys.max()
            val three = (0L..2L).map { byMonth[end.minusMonths(it)]?.single() ?: return@mapNotNull null }
            val cents = three.map { it.amountCents }
            if ((cents.max() - cents.min()) * 10 > cents.max()) return@mapNotNull null
            // About the same day; the turn of the month can't be told apart from two in one month, so it doesn't count.
            val at = three.map { it.date.dayOfMonth }
            if (at.max() - at.min() > 5) return@mapNotNull null
            val last = three.first()
            if (known(d, last.title)) null else Found(last.title, last.amountCents, at.sorted()[1], last, k.first == TxKind.IN)
        }.sortedByDescending { it.cents }
    }

    /** The recurring payment made from an entry: the entry stays, only the next ones are booked, first on [next]. */
    fun toRecurring(d: WalletData, t: Tx, unit: RepeatUnit, next: LocalDate?, color: Long, today: LocalDate, ask: Boolean = t.kind == TxKind.IN): WalletData {
        val r0 = Recurring("", t.title.trim(), t.fx?.cents ?: t.amountCents, 1, unit, t.date, t.accountId, color, startDate = t.date, income = t.kind == TxKind.IN,
            currency = t.fx?.code?.takeIf { it != d.settings.currency }, categoryId = t.categoryId, ask = ask)
        val auto = nextAfter(r0, maxOf(t.date, today))
        return Ops.addRecurring(d, if (next == null || next == auto) r0.copy(nextDate = auto) else r0.copy(nextDate = next, startDate = next))
    }

    /** The first one after [day] for something paid on [Recurring.startDate]. */
    fun nextAfter(r: Recurring, day: LocalDate): LocalDate = Recur.after(r, day)
    fun nextAfter(t: Tx, unit: RepeatUnit, today: LocalDate): LocalDate = Recur.after(Recurring("", t.title, 0, 1, unit, t.date, t.accountId, 0), maxOf(t.date, today))
}
