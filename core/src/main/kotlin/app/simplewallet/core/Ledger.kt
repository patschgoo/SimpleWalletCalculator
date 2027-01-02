package app.simplewallet.core

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.min

/** Read-only calculations over the wallet data. */
class Ledger(val data: WalletData, val today: LocalDate = LocalDate.now()) {

    /** Entries up to today: only these touch balances and budgets. */
    val booked: List<Tx> by lazy { data.txs.filter { !it.date.isAfter(today) } }

    /** Entries dated after today: shown as coming up, counted on their day. */
    val scheduled: List<Tx> by lazy { data.txs.filter { it.date.isAfter(today) }.sortedWith(compareBy<Tx>({ it.date }, { it.id })) }

    /** The accounts with your own money (25 Dec pick 68 A): only these make totals. */
    val mine: List<Account> get() = data.accounts.filter { !it.notMine }

    fun account(id: String?): Account? = data.accounts.firstOrNull { it.id == id }
    fun category(id: String?): Category? = data.categories.firstOrNull { it.id == id }

    /** Change a transaction makes to one account's balance. */
    fun effect(t: Tx, accountId: String): Cents = effectOf(t, accountId)

    companion object {
        /** Change a transaction makes to one account's balance. */
        // Spent before the app was set up (25 Dec pick 122 A): the balance typed then already is without it.
        fun effectOf(t: Tx, accountId: String): Cents = if (t.sourceId == Ops.BEFORE) 0 else when (t.kind) {
        // Set aside (plain or in a goal) stays in the account: no balance effect.
        TxKind.SAVE, TxKind.GOAL -> 0
        TxKind.MOVE -> when (accountId) {
            t.accountId -> -t.amountCents
            t.toAccountId -> t.amountCents
            else -> 0
        }
        else -> if (t.accountId != accountId) 0 else when (t.kind) {
            TxKind.OUT, TxKind.BILL, TxKind.LEND -> -t.amountCents
            TxKind.IN, TxKind.REPAY, TxKind.ADJ, TxKind.TRADE -> t.amountCents
            else -> 0
        }
    }
    }

    // ---------- accounts kept in another currency ----------

    private val main: String get() = data.settings.currency

    /** The other currency an account is kept in; null for the main currency. */
    fun curOf(a: Account?): String? = a?.currency?.takeIf { it != main }

    /** Saved rate for [code]: how much of it one unit of the main currency buys. */
    fun rate(code: String): Double? = data.settings.rates[code]?.takeIf { it > 0 && it.isFinite() }

    /** Whether amounts in [code] can be worked out in the main currency. */
    fun hasRate(code: String?): Boolean = code == null || code == main || rate(code) != null

    /**
     * An amount in [code] (null = main) in the main currency, at the saved rate. Left out (0) while there is no rate
     * yet, in every sum alike; Home asks for the missing rate ([Ops.missingRates]).
     */
    fun toMain(cents: Cents, code: String?): Cents = if (code == null || code == main) cents else rate(code)?.let { Math.round(cents / it) } ?: 0L

    /** Money held in [code] in the main currency, see [toMain]. */
    fun heldInMain(cents: Cents, code: String?): Cents = toMain(cents, code)

    /** An amount in the main currency in [code], at the saved rate. */
    fun fromMain(cents: Cents, code: String?): Cents = if (code == null || code == main) cents else rate(code)?.let { Math.round(cents * it) } ?: cents

    /** What an entry amounts to in [code]: its own foreign amount when it was in that currency, else converted. */
    fun amountIn(t: Tx, code: String?): Cents = when {
        code == null || code == main -> t.amountCents
        t.fx?.code == code -> t.fx.cents
        t.toFx?.code == code -> t.toFx.cents
        else -> fromMain(t.amountCents, code)
    }

    /** Card fee for paying [mainCents] in [code] from an account: its fee %, unless the account is kept in [code]. */
    fun feeFor(accountId: String, mainCents: Cents, code: String?): Cents {
        val a = account(accountId) ?: return 0
        if (code == null || code == main || code == curOf(a) || !(a.feePercent > 0)) return 0
        return Math.round(mainCents * a.feePercent / 100.0)
    }

    /** Like [effect], but in the currency the account is kept in. */
    fun nativeEffect(t: Tx, accountId: String): Cents {
        val e = effect(t, accountId)
        if (e == 0L || t.amountCents == 0L) return e
        val code = curOf(account(accountId)) ?: return e
        return (e / t.amountCents) * amountIn(t, code)
    }

    /** Balances in each account's own currency (cash part only for a depot). */
    private val balances: Map<String, Cents> by lazy {
        val m = HashMap<String, Long>()
        data.accounts.forEach { m[it.id] = it.openingCents }
        for (t in booked) {
            for (id in listOfNotNull(t.accountId, t.toAccountId.takeIf { t.kind == TxKind.MOVE }).distinct()) {
                if (id in m) m[id] = m.getValue(id) + nativeEffect(t, id)
            }
        }
        m
    }

    /** Cash part of an account in its own currency. */
    fun nativeCash(accountId: String): Cents = balances[accountId] ?: 0

    /** The whole balance in the account's own currency. */
    fun nativeBalance(accountId: String): Cents {
        val a = account(accountId) ?: return 0
        return nativeCash(accountId) + a.stocks.sumOf { it.valueCents }
    }

    /** Cash part of an account (for a depot: the uninvested cash), in the main currency. */
    fun cashBalance(accountId: String): Cents = heldInMain(nativeCash(accountId), curOf(account(accountId)))

    fun stocksValue(a: Account): Cents = heldInMain(a.stocks.sumOf { it.valueCents }, curOf(a))

    /** Balance in the main currency (converted at the saved rate for an account kept in another currency). */
    fun balance(accountId: String): Cents {
        val a = account(accountId) ?: return 0
        return heldInMain(nativeBalance(accountId), curOf(a))
    }

    /**
     * Money set aside inside a PART account outside goals (the plain set-aside part). Worked out in date order:
     * whenever the balance drops below what is set aside (spent or moved away), this part shrinks with it and
     * does not come back with the next income. Goal money in the account is kept first.
     */
    fun savedPart(accountId: String): Cents = heldInMain(nativeSavedPart(accountId), curOf(account(accountId)))

    /** The plain set-aside part in the account's own currency. */
    fun nativeSavedPart(accountId: String): Cents = savedParts[accountId] ?: 0

    /** Goal money set aside in each account, in the main currency (GOAL entries: put in minus given back). */
    private val goalMoney: Map<String, Cents> by lazy {
        val out = HashMap<String, Long>()
        booked.filter { it.kind == TxKind.GOAL }.groupBy { it.sourceId to it.accountId }
            .forEach { (k, ts) -> val s = ts.sumOf { it.amountCents }; if (s > 0) out[k.second] = (out[k.second] ?: 0) + s }
        out
    }

    /** Money in goals that is set aside in this account (main currency). */
    fun goalIn(accountId: String): Cents = goalMoney[accountId] ?: 0

    /** [goalIn] in the account's own currency. */
    fun nativeGoalIn(accountId: String): Cents = goalIn(accountId).let { if (it == 0L) 0 else fromMain(it, curOf(account(accountId))) }

    private val savedParts: Map<String, Cents> by lazy {
        val out = HashMap<String, Long>()
        val parts = data.accounts.filter { it.savings == SavingsMode.PART && it.kind != AccountKind.DEPOT }
        if (parts.isEmpty()) return@lazy out
        val bal = HashMap<String, Long>()
        val inGoals = HashMap<String, Long>()
        parts.forEach { a -> bal[a.id] = a.openingCents; inGoals[a.id] = 0; out[a.id] = max(0, min(a.openingSavedCents, max(0, a.openingCents))) }
        val ordered = booked.sortedWith(compareBy<Tx>({ it.date }, { it.id }))
        for (t in ordered) {
            for (id in listOfNotNull(t.accountId, t.toAccountId).distinct()) {
                val b = bal[id] ?: continue
                if (t.kind == TxKind.SAVE) {
                    if (t.accountId == id) out[id] = (out.getValue(id) + amountIn(t, curOf(account(id)))).coerceIn(0, max(0, b - inGoals.getValue(id)))
                } else {
                    if (t.kind == TxKind.GOAL && t.accountId == id) inGoals[id] = inGoals.getValue(id) + amountIn(t, curOf(account(id)))
                    val nb = b + nativeEffect(t, id)
                    bal[id] = nb
                    // Goal money is kept first: the plain part shrinks when the money left for it does.
                    val room = nb - inGoals.getValue(id)
                    if (out.getValue(id) > room) out[id] = max(0, room)
                }
            }
        }
        out
    }

    /**
     * Everything set aside in an account: a savings account as a whole, else its plain set-aside part plus the
     * goal money in it. Never negative.
     */
    fun savingsOf(accountId: String): Cents {
        val a = account(accountId) ?: return 0
        val bal = balance(accountId)
        return when (a.savings) {
            SavingsMode.WHOLE -> max(0, bal)
            SavingsMode.PART -> max(0, min(savedPart(accountId), bal)) + goalIn(accountId)
            SavingsMode.NONE -> goalIn(accountId)
        }
    }

    /**
     * What is free in an account: balance minus everything set aside (plain and in goals). Negative when spending
     * went into goal money. A savings account has nothing free.
     */
    fun free(accountId: String): Cents {
        val a = account(accountId) ?: return 0
        return when (a.savings) {
            SavingsMode.WHOLE -> 0
            SavingsMode.PART -> balance(accountId) - max(0, min(savedPart(accountId), balance(accountId))) - goalIn(accountId) - partnerHeld(a)
            SavingsMode.NONE -> balance(accountId) - goalIn(accountId) - partnerHeld(a)
        }
    }

    /** A shared account: what the partner holds back in it on their phone (pick 7A), in main currency. */
    fun partnerHeld(a: Account): Cents = Partner.heldByPartner(data, a).let { if (it == 0L) 0 else heldInMain(it, curOf(a)) }

    val total: Cents get() = mine.sumOf { balance(it.id) }

    // ---------- credit cards ----------

    /** Cards paid off from this account. */
    fun cardsOf(accountId: String): List<Account> = data.accounts.filter { it.kind == AccountKind.CARD && it.payFromId == accountId }

    /**
     * A card's last pay-off (null: never paid off) and what was booked on it since, newest first (19 Dec pick 7A).
     * A pay-off is money moved onto the card; what it paid is everything dated up to that day.
     */
    fun sinceLastPayOff(cardId: String): Pair<Tx?, List<Tx>> {
        val pays = booked.filter { it.kind == TxKind.MOVE && it.toAccountId == cardId && it.accountId != cardId }
        val last = pays.maxWithOrNull(compareBy<Tx> { it.date }.thenBy { it.id })
        val since = booked.filter { t ->
            (t.accountId == cardId || t.toAccountId == cardId) && t !in pays &&
                (last == null || t.date.isAfter(last.date) || (t.date == last.date && t.id > last.id))
        }.sortedWith(compareByDescending<Tx> { it.date }.thenByDescending { it.id })
        return last to since
    }

    /** What the cards paid from this account owe right now (0 or negative). */
    fun cardDebtOf(accountId: String): Cents = cardsOf(accountId).sumOf { balance(it.id) }

    /** [cardDebtOf] in the account's own currency (0 or negative). */
    fun nativeCardDebtOf(accountId: String): Cents = cardDebtOf(accountId).let { if (it == 0L) 0 else fromMain(it, curOf(account(accountId))) }

    /**
     * What is free in an account after the cards paid from it ([free] plus [cardDebtOf]): the money that is
     * neither set aside nor already owed on a card. Main currency; may be negative.
     */
    fun freeAfterCards(accountId: String): Cents = free(accountId) + cardDebtOf(accountId)

    /**
     * The balance to show: for an account that pays a card, the card debt is already taken off,
     * because that money is as good as gone. The total stays [total] (cards count once).
     */
    fun shown(accountId: String): Cents {
        val a = account(accountId) ?: return 0
        return if (a.kind == AccountKind.CARD) balance(accountId) else balance(accountId) + cardDebtOf(accountId)
    }

    /** [shown] in the account's own currency. */
    fun nativeShown(accountId: String): Cents {
        val a = account(accountId) ?: return 0
        val code = curOf(a) ?: return shown(accountId)
        return if (a.kind == AccountKind.CARD) nativeBalance(accountId) else nativeBalance(accountId) + fromMain(cardDebtOf(accountId), code)
    }

    // ---------- what you can spend ----------

    /** Spendable part of one account, before card debt: nothing if locked, the saved part never counts. */
    private fun spendablePart(a: Account): Cents = when {
        a.kind == AccountKind.CARD || a.locked -> 0
        a.kind == AccountKind.DEPOT -> cashBalance(a.id) - goalIn(a.id)
        a.savings == SavingsMode.PART -> free(a.id)
        else -> balance(a.id) - goalIn(a.id) - partnerHeld(a)
    }

    /** [spendablePart] for one account's line in "How this number is made" (25 Dec pick 48 A). */
    fun spendableIn(a: Account): Cents = spendablePart(a)

    /** Paying back money you borrowed: neither spending nor a bill of yours. */
    fun isLoanBack(t: Tx): Boolean = t.kind == TxKind.BILL && t.sourceId in borrowedIds

    /** Money you can spend: unlocked accounts without their saved parts, minus what all cards owe. */
    val spendable: Cents get() = mine.sumOf { spendablePart(it) } + cardsTotal

    /**
     * In travel mode free money counts, plus the set-aside money the trip uses ([Trip.spendable], picked when it
     * started). A trip from before that choice: everything counts (savings, locked accounts and depot cash; stocks
     * are not money you can spend) and goal money stays for its goals.
     */
    val travelSpendable: Cents get() = data.settings.tripUses?.let { Trip.spendable(this, it) } ?: mine.sumOf {
        when (it.kind) { AccountKind.CARD -> 0L; AccountKind.DEPOT -> cashBalance(it.id) - goalIn(it.id); else -> balance(it.id) - goalIn(it.id) }
    } + cardsTotal

    private val cardsTotal: Cents get() = mine.filter { it.kind == AccountKind.CARD }.sumOf { balance(it.id) }

    /** One account's balance at the end of [date] (cash part only for a depot). */
    fun balanceOn(accountId: String, date: LocalDate): Cents {
        val a = account(accountId) ?: return 0
        return heldInMain(a.openingCents + data.txs.filter { !it.date.isAfter(date) }.sumOf { nativeEffect(it, accountId) }, curOf(a))
    }

    /** Roughly what was spendable at the end of [date]; saved parts are taken as they are now. */
    fun spendableOn(date: LocalDate): Cents = mine.sumOf { a ->
        val b = balanceOn(a.id, date)
        when {
            a.kind == AccountKind.CARD -> b
            a.locked -> 0L
            a.savings == SavingsMode.PART && a.kind != AccountKind.DEPOT -> b - max(0, min(savedPart(a.id), b)) - goalIn(a.id)
            else -> b - goalIn(a.id)
        }
    }
    val savingsTotal: Cents get() = mine.sumOf { savingsOf(it.id) }

    val openPlanned: List<Planned> get() = data.planned.filter { !it.done }
    /** Open money owed, leaving out lends dated in the future (the money hasn't left yet). */
    val openOwed: List<Owed> get() = data.owed.filter { o -> !o.done && !(o.lent && scheduled.any { it.sourceId == o.id && it.kind == TxKind.LEND }) }
    /** Money that will go out; a planned move between your own accounts isn't. */
    val openPlannedCents: Cents get() = openPlanned.filter { it.kind != TxKind.MOVE }.sumOf { it.amountCents }
    val openOwedCents: Cents get() = openOwed.sumOf { owedLeft(it) }

    /** What was paid back of money owed so far (partial paybacks add up). */
    fun owedPaid(o: Owed): Cents = data.txs.filter { it.sourceId == o.id && (it.kind == TxKind.REPAY || it.kind == TxKind.IN) }.sumOf { it.amountCents }

    /** Each part paid back of money owed, newest first (19 Dec pick 6A). */
    fun owedPayments(o: Owed): List<Tx> = data.txs.filter { it.sourceId == o.id && (it.kind == TxKind.REPAY || it.kind == TxKind.IN) }
        .sortedWith(compareByDescending<Tx> { it.date }.thenByDescending { it.id })

    /** What is still to come of money owed. */
    fun owedLeft(o: Owed): Cents = if (o.done) 0 else max(0, o.amountCents - owedPaid(o))

    /** Total after planned payments are made and money owed has come in. */
    fun afterAll(includeOwed: Boolean): Cents = total - openPlannedCents + (if (includeOwed) openOwedCents else 0)

    fun isHidden(key: String) = key in data.hidden

    // ---------- keep-at-least budget ----------

    /** All your money at the end of [date]: entries up to that day, stocks at today's value. */
    fun totalOn(date: LocalDate): Cents =
        if (data.accounts.none { curOf(it) != null || it.notMine })
            data.accounts.sumOf { it.openingCents + stocksValueOn(it, date) } +
                data.txs.filter { !it.date.isAfter(date) }.sumOf { t -> if (t.kind == TxKind.MOVE) 0L else effect(t, t.accountId) }
        else mine.sumOf { balanceOn(it.id, date) + stocksValueOn(it, date) }

    /**
     * A depot's shares as they were on [date] (trades after it taken back), at today's price (audit RED-102): a buy
     * moves money into shares and is no loss in the year review.
     */
    fun stocksValueOn(a: Account, date: LocalDate): Cents {
        if (a.stocks.isEmpty()) return 0
        // A split doesn't change what the shares are worth, so it is left out (its shares are already at today's price).
        // Trades before a later split count in today's shares ([Stocks.splitAfter]).
        val later = data.txs.filter { it.kind == TxKind.TRADE && it.accountId == a.id && it.date.isAfter(date) && it.trade != null && it.trade.split <= 0 }
        if (later.isEmpty()) return stocksValue(a)
        val native = a.stocks.sumOf { s ->
            val then = s.shares - later.filter { it.trade!!.stockId == s.id }.sumOf { it.trade!!.shares * Stocks.splitAfter(data, it) }
            if (then <= 1e-9) 0L else Math.round(then * s.price)
        }
        return heldInMain(native, curOf(a))
    }

    /** One payment behind "Bills still due this month", or money that isn't counted yet. [date] null = none set; [hidden]: hidden from lists. */
    data class Ahead(val name: String, val date: LocalDate?, val cents: Cents, val income: Boolean = false, val hidden: Boolean = false,
        /** A recurring or planned payment, not an entry you dated later. */
        val bill: Boolean = true,
        /** Money that comes regularly, like a salary. */
        val pay: Boolean = false)

    /**
     * Whether a planned payment with this [date] is held back unless its switch says otherwise (30 Dec pick 1B): with a
     * date yes, without one no. What you borrowed is owed anyway, so paying it back always is.
     */
    fun holdDefault(id: String?, date: LocalDate?): Boolean = date != null || id in borrowedIds

    /** Whether the money for [p] is held back until it's paid. */
    fun held(p: Planned): Boolean = p.hold ?: holdDefault(p.id, p.date)

    // Payments from locked accounts don't come out of spendable money (in travel mode everything is spendable).
    private fun spends(accountId: String?) = account(accountId).let { a -> a?.notMine != true && (data.settings.travelMode || a?.locked != true) }

    /** Whether a payment of this kind leaves your spendable money at all: not from a locked account, nor a move between spendable ones. */
    fun leaves(kind: TxKind, accountId: String, toAccountId: String?): Boolean = spends(accountId) && !(kind == TxKind.MOVE && spends(toAccountId))

    private fun leaves(p: Planned): Boolean = leaves(p.kind, p.accountId, p.draft?.toAccountId ?: "")

    /** Payments still to come this month: recurring ones not booked yet, and open planned ones that are held back ([held]). */
    fun stillDueThisMonth(): Cents = dueItems.sumOf { it.cents }

    /** The payments [stillDueThisMonth] adds up, by date (30 Dec pick 3A). */
    val dueItems: List<Ahead> by lazy {
        val end = period.end(curMonth)
        val out = ArrayList<Ahead>()
        for (r in data.recurring.filter { !it.income && spends(it.accountId) }) {
            // One waiting for "Ask me first" isn't booked yet, so it is still due.
            val waiting = AskFirst.isWaiting(r, today)
            // A standing move counts only when it leaves your spendable money.
            if (r.isMove && spends(r.moveTo!!)) continue
            // What is put aside for a bill is already out of your free money (25 Dec pick 34A).
            var pot = if (r.isMove) 0L else data.goals.filter { it.billId == r.id && !it.done }.sumOf { Goals.held(this, it) }
            for (next in Life.dates(r).takeWhile { !it.isAfter(end) }.take(400)) {
                if (next.isAfter(today) || waiting) { val due = mainAmount(Life.on(r, next)); val from = min(due, pot); pot -= from; out += Ahead(r.name, next, due - from) }
            }
        }
        for (p in openPlanned) if (held(p) && (p.date == null || !p.date.isAfter(end)) && leaves(p)) out += Ahead(p.name, p.date, p.amountCents, hidden = isHidden("p:${p.id}"))
        // Payments the partner's phone still expects in shared accounts leave them too (25 Dec pick 46A).
        for ((a, acct) in Partner.ahead(data, today)) if (!a.income && !a.date.isAfter(end) && spends(acct.id)) out += Ahead(a.name, a.date, a.cents)
        for (t in scheduled) if (!t.date.isAfter(end)) {
            val cents = when (t.kind) {
                // Entries you dated later this month are held back too.
                TxKind.OUT, TxKind.BILL, TxKind.LEND -> if (spends(t.accountId)) t.amountCents else 0L
                // So is money you planned to move into savings (or set aside) later this month: it is promised already.
                TxKind.MOVE -> if (!data.settings.travelMode && spends(t.accountId) && !spends(t.toAccountId ?: "")) t.amountCents else 0L
                TxKind.SAVE -> if (!data.settings.travelMode && spends(t.accountId)) max(0, t.amountCents) else 0L
                else -> 0L
            }
            out += Ahead(t.title.ifBlank { category(t.categoryId)?.name ?: "" }, t.date, cents, hidden = isHidden("t:${t.id}"), bill = false)
        }
        out.filter { it.cents != 0L }.sortedBy { it.date ?: LocalDate.MAX }
    }

    /** Money expected by the end of this month that isn't there yet, by date; it counts once it arrives (30 Dec pick 2A). Hidden things are left out. */
    val expectedIn: List<Ahead> by lazy {
        val end = period.end(curMonth)
        val out = ArrayList<Ahead>()
        for (r in data.recurring) if (r.income && spends(r.accountId)) comingIn(r, curMonth).forEach { out += Ahead(r.name, it, mainAmount(Life.on(r, it)), true, pay = true) }
        for (t in scheduled) if (!t.date.isAfter(end) && (t.kind == TxKind.IN || t.kind == TxKind.REPAY) && spends(t.accountId) && !isHidden("t:${t.id}"))
            out += Ahead(t.title.ifBlank { category(t.categoryId)?.name ?: "" }, t.date, t.amountCents, true)
        if (data.settings.showOwed) for (o in openOwed) if (o.expected != null && !o.expected.isAfter(end) && spends(o.accountId) && !isHidden("o:${o.id}"))
            out += Ahead(o.name, o.expected, owedLeft(o), true)
        out.filter { it.cents > 0 }.sortedBy { it.date }
    }

    /** Planned payments that are not held back though they have no date or are due this month (30 Dec pick 3A). Hidden ones are left out. */
    val notHeld: List<Ahead> by lazy {
        val end = period.end(curMonth)
        openPlanned.filter { !held(it) && (it.date == null || !it.date.isAfter(end)) && leaves(it) && !isHidden("p:${it.id}") }
            .map { Ahead(it.name, it.date, it.amountCents) }.sortedBy { it.date ?: LocalDate.MAX }
    }

    /**
     * In keep-at-least mode: what you can still spend this month from your spendable money without going below
     * the amount you keep, after payments still due. In travel mode: all your money, with no amount kept.
     */
    fun keepRoom(): Cents = max(0, keepRoomSigned())

    /**
     * Home's grey line in "Spend up to" mode (decision 3 A): your spendable money (free, after cards) minus the
     * payments still due this month. May be negative.
     */
    fun freeAfterBills(): Cents = spendable - stillDueThisMonth()

    /** Like [keepRoom], but negative when you are already below the amount you keep. */
    private fun keepRoomSigned(): Cents =
        if (data.settings.travelMode) travelSpendable - stillDueThisMonth()
        else spendable - data.settings.keepCents - stillDueThisMonth() + payCovers

    /**
     * "Keep at least": the part of this month's bills that the pay still expected this month will cover (2 Jan: what was
     * left last month stays left to spend, instead of all of the new month's bills coming off it on the 1st). Paid
     * bills count too, so paying one before payday changes nothing. Never more than that pay, and never so much that
     * the accounts would run empty before it arrives.
     */
    val payCovers: Cents by lazy {
        val s = data.settings
        if (s.travelMode || s.limitMode != LimitMode.KEEP) return@lazy 0L
        val end = period.end(curMonth)
        // What goes to savings as it arrives is not there for bills.
        val pay = data.recurring.filter { it.income && spends(it.accountId) }.flatMap { r ->
            comingIn(r, curMonth).map { it to max(0, mainAmount(Life.on(r, it)) - r.saveCents) }
        }.filter { it.second > 0 }
        if (pay.isEmpty()) return@lazy 0L
        val payments = data.recurring.filter { !it.income }.map { it.id }.toSet() + plannedIds
        // Entries you dated later are no bills: they keep coming off what is left.
        val due = dueItems.filter { it.bill }.sumOf { it.cents }
        val paid = booked.filter { t ->
            inMonth(t, curMonth) && leaves(t.kind, t.accountId, t.toAccountId) &&
                (t.kind == TxKind.BILL && !Loans.isExtra(t) || (t.kind == TxKind.OUT || t.kind == TxKind.MOVE) && t.sourceId in payments)
        }.sumOf { it.amountCents }
        // Bills paid from money put aside for them never came off what is left.
        val pots = data.goals.filter { it.billId != null }.map { it.id }.toSet()
        val fromPots = booked.filter { it.kind == TxKind.GOAL && it.sourceId in pots && inMonth(it, curMonth) }.sumOf { max(0, -it.amountCents) }
        val cover = min(pay.sumOf { it.second }, due + max(0, paid - fromPots))
        // The lowest the accounts get before a pay arrives; something without a date can come any day.
        val lowest = (pay.map { it.first } + end.plusDays(1)).minOf { day ->
            spendable - dueItems.filter { it.date == null || !it.date.isAfter(day) }.sumOf { it.cents } + pay.filter { it.first.isBefore(day) }.sumOf { it.second }
        }
        min(cover, max(0, lowest - (spendable - s.keepCents - stillDueThisMonth())))
    }

    // ---------- trip ----------

    /**
     * Entries since the trip started that count for it (audit RED-101): not the partner's, not goal purchases paid
     * by another goal; a linked refund only when its purchase is in the trip.
     */
    private fun tripEntries(start: LocalDate): List<Tx> = booked.filter { t ->
        !t.date.isBefore(start) && countsHere(t) && !Partner.isPartners(data, t) && !Goals.isGoalSpend(t) &&
            (t.refundOf == null || data.txs.firstOrNull { it.id == t.refundOf }?.date?.isBefore(start) != true)
    }

    /** Spending since travel mode was turned on (0 when it is off). */
    val tripSpent: Cents get() {
        val s = data.settings
        val start = s.travelStartDate
        if (!s.travelMode || start == null) return 0
        val since = tripEntries(start)
        return max(0, since.filter { it.kind == TxKind.OUT }.sumOf { it.myCents } - since.filter { isRefund(it) }.sumOf { it.amountCents })
    }

    /** What the running trip cost by category, biggest first; money back lowers its category (25 Dec pick 78 A). */
    fun tripParts(): List<Pair<String, Cents>> {
        val start = data.settings.travelStartDate?.takeIf { data.settings.travelMode } ?: return emptyList()
        val by = linkedMapOf<String, Cents>()
        for (t in tripEntries(start)) {
            val c = if (t.kind == TxKind.OUT) t.myCents else if (isRefund(t)) -t.amountCents else continue
            val cat = (t.categoryId ?: "other").takeIf { category(it) != null } ?: "other"
            by[cat] = (by[cat] ?: 0) + c
        }
        return by.filterValues { it > 0 }.toList().sortedByDescending { it.second }
    }

    /** The last day something was bought on the running trip. */
    fun tripLastDay(): LocalDate? = data.settings.travelStartDate?.takeIf { data.settings.travelMode }?.let { s -> tripEntries(s).filter { it.kind == TxKind.OUT }.maxOfOrNull { it.date } }

    /** Your part of [t] in [code] (all of it unless others pay a part of it). */
    private fun myPartIn(t: Tx, code: String?): Cents = amountIn(t, code).let { if (t.shares.isEmpty() || t.amountCents == 0L) it else Math.round(it.toDouble() * t.myCents / t.amountCents) }

    /** The trip currency (null = main): the trip budget is kept in it. */
    val tripCur: String? get() = data.settings.tripCurrency?.takeIf { it != main }

    /** Trip spending in the trip currency (exact for entries paid in it). */
    val tripSpentNative: Cents get() {
        val s = data.settings
        val start = s.travelStartDate
        if (!s.travelMode || start == null) return 0
        val since = tripEntries(start)
        return max(0, since.filter { it.kind == TxKind.OUT }.sumOf { myPartIn(it, tripCur) } - since.filter { isRefund(it) }.sumOf { amountIn(it, tripCur) })
    }

    /** What is left of the trip budget in the trip currency; negative when over. */
    val tripLeftNative: Cents get() = data.settings.travelBudgetCents - tripSpentNative

    /** What is left of the trip budget, in the main currency. Only meaningful with a trip budget set. */
    val tripLeft: Cents get() = toMain(tripLeftNative, tripCur)

    // ---------- months ----------

    /**
     * A category in a month. [limitCents] is the limit it had then, with what it brought along ([carriedCents], pick
     * 55 A); [billsCents] are its recurring payments when they count in the limit (pick 53 A), [billsDueCents] of them still to come.
     */
    data class CatSpend(val category: Category, val spentCents: Cents, val limitCents: Cents = category.limitCents,
        val billsCents: Cents = 0, val billsDueCents: Cents = 0, val carriedCents: Cents = 0) {
        val countedCents: Cents get() = spentCents + billsCents
        val leftCents: Cents get() = limitCents - countedCents
    }

    data class MonthStats(
        val month: YearMonth,
        val spentCents: Cents,
        val limitCents: Cents,
        val incomeCents: Cents,
        val savedCents: Cents,
        val billsCents: Cents,
        val byCategory: List<CatSpend>,
        val txCount: Int,
        /** Received money that isn't income (Tax back, Gift, Sold…), refunds left out. */
        val otherInCents: Cents = 0,
        /** Received money by money-in category, biggest first ([CatSpend.spentCents] is the amount received). */
        val inByCategory: List<CatSpend> = emptyList(),
        /** Recurring payments booked in the month. */
        val recurringCents: Cents = 0,
        /** Recurring payments still to come this month (current month only). */
        val recurringDueCents: Cents = 0,
        /** Whether recurring payments (paid and due) come off what is left ("Spend up to" with the switch on). */
        val countsRecurring: Boolean = false,
        /** Planned payments without a category paid in the month: not spending, not recurring, but gone. */
        val otherBillsCents: Cents = 0,
        /** "Keep at least", this month: what you saved out of your free money ([KeepSaving.savedFrom]); 0 otherwise. */
        val asideCents: Cents = 0,
        /** "Keep at least" and travel mode: how far the money is below what you keep, beyond what was spent this month. */
        val shortCents: Cents = 0
    ) {
        /** What the month bar stands for: left, spent and saved (28 Dec pick 6A). */
        val wholeCents: Cents get() = limitCents + asideCents
        /** The recurring part of [countedCents]. */
        val countedRecurringCents: Cents get() = if (countsRecurring) recurringCents + recurringDueCents else 0
        /** What is left of the limit for everyday money, once the month's bills are set aside. */
        val everydayLimitCents: Cents get() = max(0, limitCents - countedRecurringCents)
        /** What comes off the limit: everyday spending, plus the month's recurring payments when they count. */
        val countedCents: Cents get() = spentCents + if (countsRecurring) recurringCents + recurringDueCents else 0
        val leftCents: Cents get() = limitCents - countedCents - shortCents
        /** All money received in the month (income and other money in, refunds left out). */
        val moneyInCents: Cents get() = incomeCents + otherInCents
        /** Money in minus everyday spending and every bill paid in the month. */
        val differenceCents: Cents get() = moneyInCents - spentCents - recurringCents - otherBillsCents
        val over: Boolean get() = leftCents < 0
    }

    /** A recurring payment or received money in a month: booked ([done]) or still to come. */
    data class MonthItem(val name: String, val categoryId: String?, val amountCents: Cents, val date: LocalDate, val done: Boolean, val sourceId: String?,
        /** A shared payment: the whole price; [amountCents] is your part. */
        val fullCents: Cents = amountCents,
        /** The booked entry behind it. */
        val txId: Long? = null
    )

    private val plannedIds: Set<String> by lazy { data.planned.map { it.id }.toSet() }

    /** "Pay back" items of money you borrowed: neither the loan nor paying it back is money in or out of your month. */
    private val borrowedIds: Set<String> by lazy { data.txs.filter { it.kind == TxKind.REPAY && it.sourceId in plannedIds }.mapNotNull { it.sourceId }.toSet() }

    /**
     * The spending that stands behind a category's sum in month [m], newest first: its entries, money back, and the
     * fees and taxes of trades (as "Fee"/"Tax" lines that carry the trade's id).
     */
    fun costEntries(m: YearMonth, categoryId: String): List<Tx> {
        val txs = booked.filter { inMonth(it, m) && countsHere(it) }
        fun home(t: Tx) = t.categoryId?.takeIf { id -> data.categories.any { it.id == id && !it.isIncome } } ?: "other"
        return (txs.filter { (it.kind == TxKind.OUT && home(it) == categoryId) || (isRefund(it) && it.categoryId == categoryId) } +
            Stocks.costsAsSpending(this, txs).filter { it.categoryId == categoryId })
            .sortedWith(compareByDescending<Tx> { it.date }.thenByDescending { it.id })
    }

    /** Later payments of [r] within [m] (after today, from its next date; none while paused, once ended or for past months). */
    private fun comingIn(r: Recurring, m: YearMonth): List<LocalDate> {
        // Waiting for "Ask me first" (not booked yet): still to come, shown on today.
        val waiting = AskFirst.isWaiting(r, today) && m == curMonth
        if (m < curMonth) return emptyList()
        val start = period.start(m); val end = period.end(m)
        val out = ArrayList<LocalDate>()
        for (next in Life.dates(r).takeWhile { !it.isAfter(end) }.take(400)) {
            if (next.isAfter(today) && !next.isBefore(start)) out.add(next)
            else if (waiting && !next.isAfter(today)) out.add(today)
        }
        return out
    }

    /** Recurring payments of a month: booked ones first, then those still to come; each by date. */
    /** Spending between two days (audit 4 pick 14C): everyday spending minus refunds, and bills on their own. */
    data class SpendIn(val everyday: Cents, val bills: Cents, val billNames: List<String>)

    /**
     * The one "spent" rule for the week view, "vs last week" and the week widget (LOGIC-121, ARC-005): what you buy
     * day to day minus money back, like the month budget; recurring and planned payments (only your part) apart.
     * The partner's entries count only in shared-budget categories.
     */
    fun spendIn(from: LocalDate, to: LocalDate): SpendIn {
        val ts = booked.filter { !it.date.isBefore(from) && !it.date.isAfter(to) && countsHere(it) }
        // A trade's fee and tax are spending here too, like in the month.
        val out = ts.filter { it.kind == TxKind.OUT }.sumOf { it.myCents } + Stocks.costsAsSpending(this, ts).sumOf { it.amountCents }
        val back = ts.filter { isRefund(it) }.sumOf { it.amountCents }
        val bills = ts.filter { it.kind == TxKind.BILL }
        val billSum = bills.sumOf { it.myCents }
        return SpendIn(max(0, out - back), billSum, bills.map { it.title }.filter { it.isNotBlank() }.distinct())
    }

    fun recurringOut(m: YearMonth): List<MonthItem> {
        val recs = data.recurring.associateBy { it.id }
        // Audit 4 pick 16A: only your part of a shared payment (Spotify Family) counts; a savings plan counts the
        // same before and after it books (its move into the depot); the partner's bills only in shared categories.
        // Each payment knows its own shares, so deleting or changing the subscription never moves a past month.
        val done = booked.filter { t ->
            inMonth(t, m) && countsHere(t) &&
                ((t.kind == TxKind.BILL && t.sourceId !in plannedIds && !Loans.isExtra(t)) || (t.kind == TxKind.MOVE && recs[t.sourceId]?.stockId != null))
        }.map { MonthItem(it.title, it.categoryId ?: recs[it.sourceId]?.categoryId, it.myCents, it.date, true, it.sourceId, it.amountCents, it.id) }
        val coming = data.recurring.filter { !it.income && !it.isMove && !outside(it) }.flatMap { r -> comingIn(r, m).map { x -> Life.on(r, x).let { MonthItem(r.name, r.categoryId, yourPart(it), x, false, r.id, mainAmount(it)) } } }
        return done.sortedBy { it.date } + coming.sortedBy { it.date }
    }

    /** What was booked on [day] and counts in this budget (25 Dec pick 51 A). */
    fun dayEntries(day: LocalDate): List<Tx> = booked.filter { it.date == day && countsHere(it) }

    /** Received money of a month (refunds left out): booked first, then recurring income and dated entries still to come. */
    fun moneyInItems(m: YearMonth): List<MonthItem> {
        val recs = data.recurring.associateBy { it.id }
        val done = booked.filter { it.kind == TxKind.IN && !isRefund(it) && inMonth(it, m) && !outside(it) }
            .map { MonthItem(it.title, it.categoryId ?: recs[it.sourceId]?.categoryId, it.amountCents, it.date, true, it.sourceId, txId = it.id) }
        val coming = data.recurring.filter { it.income && !outside(it) }.flatMap { r -> comingIn(r, m).map { MonthItem(r.name, r.categoryId, mainAmount(Life.on(r, it)), it, false, r.id) } } +
            scheduled.filter { it.kind == TxKind.IN && !isRefund(it) && inMonth(it, m) && !outside(it) && it.sourceId !in recs }
                .map { MonthItem(it.title, it.categoryId, it.amountCents, it.date, false, it.sourceId, txId = it.id) }
        return done.sortedBy { it.date } + coming.sortedBy { it.date }
    }

    fun inMonth(t: Tx, m: YearMonth) = if (period.custom) period.contains(m, t.date) else t.date.year == m.year && t.date.monthValue == m.monthValue

    /** The budget month (pick 5B): the calendar month unless Settings › Budget says it starts on another day. */
    val period: BudgetPeriod by lazy { BudgetPeriod(data) }
    /** The budget month today is in. */
    val curMonth: YearMonth get() = period.monthOf(today)

    /** Money back: received money with a spending category (not Family & friends). It lowers that category's spending. */
    fun isRefund(t: Tx): Boolean = t.kind == TxKind.IN && MoneyIn.isBack(data, t.categoryId)

    /** Money that came back for each purchase (refunds linked with [Tx.refundOf]), by the purchase's id. */
    private val refundsByPurchase: Map<Long, Cents> by lazy {
        data.txs.filter { it.kind == TxKind.IN && it.refundOf != null }.groupBy { it.refundOf!! }.mapValues { (_, l) -> l.sumOf { it.amountCents } }
    }

    /** How much came back for purchase [id] so far (0 when nothing did). */
    fun refundedFor(id: Long): Cents = refundsByPurchase[id] ?: 0

    /** Purchases a refund can be for, newest first: spending that has not fully come back yet ([keep] stays in). */
    fun refundable(keep: Long? = null): List<Tx> =
        data.txs.filter { (it.kind == TxKind.OUT || it.kind == TxKind.BILL) && it.amountCents > 0 && (it.id == keep || refundedFor(it.id) < it.amountCents) }
            .sortedWith(compareByDescending<Tx> { it.date }.thenByDescending { it.id })

    /**
     * Not part of your month: from an account that isn't your money, or "Count in my budget" is off (25 Dec picks
     * 68 A, 69 A). Money back for such a purchase isn't either.
     */
    fun outside(t: Tx): Boolean = t.noBudget || t.accountId in notMineIds || (t.refundOf != null && data.txs.firstOrNull { it.id == t.refundOf }?.noBudget == true)

    /** A recurring payment or income of an account that isn't your money. */
    fun outside(r: Recurring): Boolean = r.accountId in notMineIds

    private val notMineIds: Set<String> by lazy { data.accounts.filter { it.notMine }.map { it.id }.toSet() }

    /**
     * Sharing (pick 12b B): the partner's entries in shared accounts change balances, but count in this budget only
     * in the shared-budget categories.
     */
    private fun countsHere(t: Tx): Boolean {
        if (outside(t)) return false
        val sh = data.share ?: return true
        if (t.sid == null || t.sid.startsWith(sh.me + ":")) return true
        return t.kind != TxKind.ADJ && (t.categoryId ?: "other") in sh.cats
    }

    /** The partner's spending in shared-budget categories from their own accounts (money back as a refund). */
    private fun partnerBudget(m: YearMonth): List<Tx> = data.share?.budget.orEmpty()
        // Only categories this phone still shares (audit LOGIC-114).
        .filter { b -> b.categoryId in (data.share?.cats ?: emptySet()) }
        .filter { !it.date.isAfter(today) && inMonth(Tx(-1, TxKind.OUT, 0, "", "", it.date), m) }
        .map { b -> Tx(-1, if (b.cents >= 0) TxKind.OUT else TxKind.IN, kotlin.math.abs(b.cents), "", "", b.date, b.categoryId) }

    private val statsCache = HashMap<YearMonth, MonthStats>()

    /** A month's numbers; worked out once per month for this Ledger. */
    fun monthStats(m: YearMonth): MonthStats = synchronized(statsCache) { statsCache[m] } ?: computeMonthStats(m).also { synchronized(statsCache) { statsCache[m] = it } }

    /**
     * What this month's bar shows (Home, Budget card, widgets, warnings): the month, or since a fresh start only what is
     * new ([Fresh]). What is left is always the same; the bar is then full at what was left. Bills are no part of it
     * any more: they came off before.
     */
    val barStats: MonthStats by lazy {
        val whole = monthStats(curMonth)
        val from = Fresh.of(this)
        if (from == null) whole else {
            val txs = (booked.filter { inMonth(it, curMonth) && countsHere(it) } + partnerBudget(curMonth)).filter { from.counts(it) }
            val spent = everydaySpent(txs)
            // Something from before came on top (an old entry typed later, a new bill): over by exactly that, never a limit below 0.
            val limit = max(0, spent + whole.leftCents)
            whole.copy(spentCents = limit - whole.leftCents, limitCents = limit, shortCents = 0, countsRecurring = false,
                asideCents = if (data.settings.limitMode == LimitMode.KEEP) KeepSaving.savedFrom(this, txs) else 0)
        }
    }

    /** Everyday spending in [txs], fees and taxes of trades included, minus refunds; never below 0. */
    private fun everydaySpent(txs: List<Tx>): Cents =
        max(0, txs.filter { it.kind == TxKind.OUT }.sumOf { it.myCents } + Stocks.costsAsSpending(this, txs).sumOf { it.myCents } - txs.filter { isRefund(it) }.sumOf { it.amountCents })

    /** The days the bar covers: its first day and how many. */
    private fun barDays(m: YearMonth): Pair<LocalDate, Int> {
        val first = Fresh.of(this)?.takeIf { m == curMonth }?.date ?: period.start(m)
        return first to (period.end(m).toEpochDay() - first.toEpochDay() + 1).toInt()
    }

    /** How much of the bar's days is over on [day], 0..1; [part] is how much of that day itself counts. */
    fun barTime(day: LocalDate, part: Float): Float = barDays(period.monthOf(day)).let { (first, n) -> ((day.toEpochDay() - first.toEpochDay()) + part) / n }

    private fun computeMonthStats(m: YearMonth): MonthStats {
        val txs = booked.filter { inMonth(it, m) && countsHere(it) } + partnerBudget(m)
        // A trade's fee and tax are spending (Fees & bank, Taxes paid); the trade itself is not.
        val out = txs.filter { it.kind == TxKind.OUT } + Stocks.costsAsSpending(this, txs)
        val refunds = txs.filter { isRefund(it) }
        // Received money that isn't a refund: income (Salary, Benefits) or other money in (Tax back, Gift…).
        val moneyIn = txs.filter { it.kind == TxKind.IN && !isRefund(it) }
        val rec = recurringOut(m)
        val bills = if (Limits.billsInCategories(data, m)) rec.groupBy { it.categoryId } else emptyMap()
        val byCat = data.categories.filter { !it.isIncome }.map { c ->
            val spent = out.filter { (it.categoryId ?: "other") == c.id }.sumOf { it.myCents }
            // A refund lowers the month it arrives in (audit 4 pick 15A): a row can go below 0, so rows add up to Spent.
            val carried = Limits.carried(this, c, m)
            CatSpend(c, spent - refunds.filter { it.categoryId == c.id }.sumOf { it.amountCents }, Limits.category(data, c, m) + carried,
                bills[c.id].orEmpty().sumOf { it.amountCents }, bills[c.id].orEmpty().filter { !it.done }.sumOf { it.amountCents }, carried)
        }
        // Entries whose category was removed (or is unknown) count as "Other"; entries without one already do.
        val uncategorised = out.filter { t -> t.categoryId != null && t.categoryId != "other" && data.categories.none { it.id == t.categoryId && !it.isIncome } }.sumOf { it.myCents }
        val cats = if (uncategorised > 0) byCat.map { if (it.category.id == "other") it.copy(spentCents = it.spentCents + uncategorised) else it } else byCat
        val spentAll = max(0, out.sumOf { it.myCents } - refunds.sumOf { it.amountCents })
        val limit = limitFor(m, spentAll)
        return MonthStats(
            month = m,
            spentCents = spentAll,
            limitCents = max(0, limit),
            shortCents = max(0, -limit),
            incomeCents = moneyIn.filter { MoneyIn.countsAsIncome(data, it.categoryId) }.sumOf { it.amountCents },
            otherInCents = moneyIn.filter { !MoneyIn.countsAsIncome(data, it.categoryId) }.sumOf { it.amountCents },
            inByCategory = data.categories.filter { it.isIncome || it.id in MoneyIn.IN_SPENDING }.map { c ->
                CatSpend(c, moneyIn.filter { MoneyIn.inKey(data, it.categoryId) == c.id }.sumOf { it.amountCents })
            }.filter { it.spentCents > 0 }.sortedByDescending { it.spentCents },
            savedCents = savedIn(txs),
            billsCents = txs.filter { it.kind == TxKind.BILL }.sumOf { it.amountCents },
            byCategory = cats,
            txCount = txs.size,
            recurringCents = rec.filter { it.done }.sumOf { it.amountCents },
            recurringDueCents = rec.filter { !it.done }.sumOf { it.amountCents },
            otherBillsCents = txs.filter { it.kind == TxKind.BILL && (it.sourceId in plannedIds || Loans.isExtra(it)) && it.sourceId !in borrowedIds }.sumOf { it.amountCents },
            asideCents = if (m == curMonth && data.settings.limitMode == LimitMode.KEEP && !data.settings.travelMode) KeepSaving.savedFrom(this, txs) else 0,
            countsRecurring = Limits.countsRecurring(data, m) && Limits.mode(data, m) == LimitMode.SPEND && !(data.settings.travelMode && m >= curMonth)
        )
    }

    /**
     * The limit for a month. A fixed amount, or in keep-at-least mode: what was spent plus what is left above
     * the amount you keep (for past months, measured at the month's end). Below 0 when even the money spent this month would not reach what you keep.
     */
    private fun limitFor(m: YearMonth, spent: Cents): Cents {
        val s = data.settings
        val now = curMonth
        if (s.travelMode && m >= now) return spent + keepRoomSigned()
        if (Limits.mode(data, m) == LimitMode.SPEND) return Limits.monthly(data, m)
        // Going below the amount you keep shows as being over the limit.
        return spent + if (m < now) spendableOn(period.end(m)) - Limits.keepAtLeast(data, m) else keepRoomSigned()
    }

    /** Money put aside plus money moved into a savings account, minus the reverse. */
    private fun savedIn(txs: List<Tx>): Cents {
        var s = 0L
        for (t in txs) {
            if (t.kind == TxKind.SAVE && account(t.accountId)?.savings == SavingsMode.PART) s += t.amountCents
            if (t.kind == TxKind.MOVE) {
                fun saving(a: Account?) = a != null && (a.savings == SavingsMode.WHOLE || a.kind == AccountKind.DEPOT || (a.locked && a.kind != AccountKind.CARD))
                val from = saving(account(t.accountId))
                val to = saving(account(t.toAccountId))
                if (to && !from) s += t.amountCents
                if (from && !to) s -= t.amountCents
            }
        }
        return s
    }

    /** Months that have any entries, oldest first, always including [current]. */
    fun monthsWithData(current: YearMonth): List<YearMonth> {
        val set = data.txs.map { period.monthOf(it.date) }.toMutableSet()
        set.add(current)
        return set.filter { it <= current }.sorted()
    }

    /** [markFraction]: where the "you could be here" tick stands on the month bar, bills included. */
    data class Pace(val daysLeft: Int, val expectedCents: Cents, val perDayCents: Cents, val ahead: Boolean, val fraction: Float, val markFraction: Float = fraction)

    fun pace(today: LocalDate): Pace {
        val m = period.monthOf(today)
        val (first, dim) = barDays(m)
        val day = (today.toEpochDay() - first.toEpochDay() + 1).toInt().coerceIn(1, dim)
        val stats = if (m == curMonth) barStats else monthStats(m)
        // The month's bills are set aside from day 1: only the everyday part is spread over the days.
        val expected = stats.countedRecurringCents + stats.everydayLimitCents * day / dim
        val daysLeft = dim - day + 1
        val perDay = if (stats.leftCents > 0) stats.leftCents / daysLeft else 0
        return Pace(daysLeft, expected, perDay, stats.spentCents > stats.everydayLimitCents * day / dim, day.toFloat() / dim, if (stats.limitCents > 0) (expected.toFloat() / stats.limitCents).coerceIn(0f, 1f) else 0f)
    }

    // ---------- recurring ----------

    /** One payment of a recurring payment in the main currency (converted at today's saved rate). */
    fun mainAmount(r: Recurring): Cents = toMain(r.amountCents, r.currency)

    /** What a shared payment costs you: the amount less everyone else's part. */
    fun yourPart(r: Recurring): Cents = max(0, mainAmount(r) - r.shares.sumOf { it.amountCents })

    /** Per month, and only your part of a shared one (25 Dec pick 36A), like Budget counts it. */
    fun perMonth(r: Recurring): Cents {
        val amt = yourPart(r)
        return when (r.unit) {
            RepeatUnit.WEEK -> Math.round(amt * 365.25 / 7.0 / 12.0 / r.every)
            RepeatUnit.MONTH -> Math.round(amt.toDouble() / r.every)
            RepeatUnit.YEAR -> Math.round(amt / 12.0 / r.every)
        }
    }

    /** Recurring payments (not income) per month; paused and ended ones are left out (22 Dec pick 6A). */
    val recurringPerMonth: Cents get() = data.recurring.filter { !it.income && !it.isMove && !outside(it) && Life.counts(it, today) }.sumOf { perMonth(it) }

    /** Recurring income (paychecks) per month. */
    val incomePerMonth: Cents get() = data.recurring.filter { it.income && !outside(it) && Life.counts(it, today) }.sumOf { perMonth(it) }

    fun paidSoFar(r: Recurring): Cents = booked.filter { it.sourceId == r.id && (it.kind == TxKind.BILL || it.kind == TxKind.IN || (r.isMove && it.kind == TxKind.MOVE)) }.sumOf { it.amountCents }

    /** Each booked payment (or money in) of [r], newest first (19 Dec pick 5A). */
    fun payments(r: Recurring): List<Tx> = booked.filter { it.sourceId == r.id && (it.kind == TxKind.BILL || it.kind == TxKind.IN || (r.isMove && it.kind == TxKind.MOVE)) }
        .sortedWith(compareByDescending<Tx> { it.date }.thenByDescending { it.id })

    fun daysUntil(d: LocalDate, today: LocalDate): Long = ChronoUnit.DAYS.between(today, d)
}

object Recur {
    /** The n-th payment date, counted from the start (n = 0 is the start). Keeps the day of month stable. */
    fun nth(r: Recurring, n: Long): LocalDate = when (r.unit) {
        RepeatUnit.WEEK -> r.startDate.plusWeeks(n * r.every)
        RepeatUnit.MONTH -> r.startDate.plusMonths(n * r.every)
        RepeatUnit.YEAR -> r.startDate.plusYears(n * r.every)
    }

    /** First payment date strictly after [d]. */
    fun after(r: Recurring, d: LocalDate): LocalDate {
        var n = 0L
        var x = r.startDate
        while (!x.isAfter(d) && n < 100_000) { n++; x = nth(r, n) }
        return x
    }

    fun everyText(every: Int, unit: RepeatUnit): String {
        val u = when (unit) { RepeatUnit.WEEK -> "week"; RepeatUnit.MONTH -> "month"; RepeatUnit.YEAR -> "year" }
        return if (every == 1) "every $u" else "every $every ${u}s"
    }
}
