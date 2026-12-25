package app.simplewallet.core

import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min

/** Money between you and other people (25 Dec picks 41 to 45): paying for everyone, getting it back, letting it go. */
object People {
    fun same(a: String, b: String): Boolean = a.trim().equals(b.trim(), true)

    // ---------- 41: you pay for everyone ----------

    /** [cents] in [n] equal parts for the others; what doesn't divide stays with you (100 for three: 33,33 each, you 33,34). */
    fun equal(cents: Cents, others: Int): Cents = if (others <= 0 || cents <= 0) 0 else cents / (others + 1)

    /** Books [t] as one payment of which [shares] belong to others: only your part is spending, theirs is owed to you. */
    fun pay(d: WalletData, t: Tx, shares: List<Share>): WalletData {
        val (d1, tx) = Ops.addTx(d, t.copy(shares = emptyList()))
        return setShares(d1, tx.id, shares)
    }

    /**
     * Who pays which part of a spending [txId]. Money owed for it follows: new people are added, amounts changed, and
     * people taken off again go unless they already paid something back.
     */
    fun setShares(d: WalletData, txId: Long, shares: List<Share>): WalletData {
        val t = d.txs.firstOrNull { it.id == txId } ?: return d
        val ok = shares.mapNotNull { s -> s.copy(name = s.name.trim()).takeIf { it.name.isNotEmpty() && it.amountCents > 0 } }
            .groupBy { it.name.lowercase() }.map { (_, l) -> Share(l.first().name, l.sumOf { it.amountCents }) }
        if (ok.sumOf { it.amountCents } > t.amountCents) return d
        val open = d.owed.filter { it.txId == txId }
        val paid = { o: Owed -> d.txs.any { it.sourceId == o.id } }
        var out = d.copy(
            txs = d.txs.map { if (it.id == txId) it.copy(shares = ok) else it },
            owed = d.owed.mapNotNull { o ->
                if (o.txId != txId) return@mapNotNull o
                val s = ok.firstOrNull { same(it.name, o.name) } ?: return@mapNotNull o.takeIf(paid)
                if (s.amountCents == o.amountCents && o.accountId == t.accountId && o.note == t.title) return@mapNotNull o
                val back = d.txs.filter { it.sourceId == o.id && (it.kind == TxKind.REPAY || it.kind == TxKind.IN) }.sumOf { it.amountCents }
                o.copy(amountCents = s.amountCents, note = t.title, done = if (s.amountCents == o.amountCents) o.done else back >= s.amountCents)
            }
        )
        for (s in ok) if (open.none { same(it.name, s.name) }) {
            val (id, d1) = with(Ops) { out.takeId() }
            out = d1.copy(owed = d1.owed + Owed("o$id", s.name, s.amountCents, t.accountId, lent = true, note = t.title, since = t.date, txId = txId))
        }
        return out
    }

    // ---------- 42, 43: one person, all items ----------

    /** One person: what they still owe you (oldest first) and what you still owe them. */
    data class Person(val name: String, val owes: List<Owed>, val youOwe: List<Ops.Borrowed>, val theirCents: Cents, val yourCents: Cents) {
        val count: Int get() = owes.size + youOwe.size
        /** Above 0: they pay you; below 0: you pay them. */
        val net: Cents get() = theirCents - yourCents
    }

    /** Everyone with something open, the biggest difference first. Deposits aren't between people: they stay on their own. */
    fun all(l: Ledger, showHidden: Boolean = true): List<Person> {
        val d = l.data
        val owes = l.openOwed.filter { it.lent && !it.deposit && l.owedLeft(it) > 0 && (showHidden || "o:${it.id}" !in d.hidden) }
        val mine = Ops.borrowedOpen(d).filter { showHidden || "p:${it.planned.id}" !in d.hidden }
        val names = (owes.map { it.name } + mine.map { it.from }).map { it.trim() }.distinctBy { it.lowercase() }
        return names.map { n ->
            val o = owes.filter { same(it.name, n) }.sortedWith(compareBy({ it.since }, { it.id }))
            val m = mine.filter { same(it.from, n) }
            Person(n, o, m, o.sumOf { l.owedLeft(it) }, m.sumOf { it.planned.amountCents })
        }.sortedWith(compareByDescending<Person> { kotlin.math.abs(it.net) }.thenBy { it.name.lowercase() })
    }

    fun of(l: Ledger, name: String): Person? = all(l).firstOrNull { same(it.name, name) }

    /**
     * Money received from someone with several things open (pick 42A): it goes to the oldest first. What is left over
     * after everything is paid is ordinary money received ([Ops.receive]).
     */
    fun paidBack(d: WalletData, name: String, t: Tx, saveCents: Cents = 0, saveTo: String? = null): WalletData {
        val who = of(Ledger(d, t.date), name) ?: return Ops.receive(d, t, saveCents, saveTo)
        var out = d
        var rest = t.amountCents
        for ((i, o) in who.owes.withIndex()) {
            if (rest <= 0) break
            val part = min(rest, Ledger(out, t.date).owedLeft(o))
            if (part <= 0) continue
            // The bills picked on + belong to the whole amount: only one entry can carry them, so they go with a single payback.
            out = Ops.settleOwed(out, o.id, t.date, part, intoAccount = t.accountId, bills = t.bills?.takeIf { i == 0 && part == t.amountCents })
            rest -= part
        }
        return if (rest > 0) Ops.receive(out, t.copy(amountCents = rest, bills = null), min(saveCents, rest), saveTo) else out
    }

    /** "Got it" on a person's row: everything both ways is done, so the account moves by exactly the difference. */
    fun settle(d: WalletData, name: String, date: LocalDate, accountId: String? = null): WalletData {
        val who = of(Ledger(d, date), name) ?: return d
        val into = accountId ?: accountOf(who)
        var out = d
        for (o in who.owes) out = Ops.settleOwed(out, o.id, date, intoAccount = into)
        for (b in who.youOwe) out = Ops.payPlanned(out, b.planned.id, date, accountId = into)
        return out
    }

    /** Where settling with [p] lands: the account of the newest open item. */
    fun accountOf(p: Person): String? = p.owes.lastOrNull()?.accountId ?: p.youOwe.lastOrNull()?.planned?.accountId

    // ---------- 44: money you never get back ----------

    enum class LetGo { GIFT, SPENT, NOT }

    const val GONE = "Not coming back: "

    /**
     * What is still open of [owedId] won't come back. The money left the account when it was lent, so no balance moves:
     * as a gift or other spending it counts as spent today, or it is only taken off the list.
     */
    fun letGo(d: WalletData, owedId: String, how: LetGo, date: LocalDate): WalletData {
        val o = d.owed.firstOrNull { it.id == owedId && !it.done } ?: return d
        val left = Ledger(d, date).owedLeft(o)
        if (how == LetGo.NOT || left <= 0) return d.copy(owed = d.owed.map { if (it.id == owedId) it.copy(done = true) else it })
        val cat = if (how == LetGo.GIFT && d.categories.any { it.id == "gifts" }) "gifts" else "other"
        val back = d.nextId
        val d1 = Ops.settleOwed(d, owedId, date, left, bills = CashBills()).let { x -> x.copy(txs = x.txs.map { if (it.id >= back && it.sourceId == owedId) it.copy(title = GONE + o.name) else it }) }
        return Ops.addTx(d1, Tx(0, TxKind.OUT, left, GONE + o.name, o.accountId, date, categoryId = cat, sourceId = owedId, bills = CashBills())).first
    }

    /** [t] is one of the two entries [letGo] made: they belong together. */
    fun isLetGo(t: Tx): Boolean = t.title.startsWith(GONE) && t.sourceId != null && (t.kind == TxKind.OUT || t.kind == TxKind.REPAY)

    // ---------- 45: lent until a day ----------

    /** Lent with a day it should be back by, and that day has passed. Parts of shared payments have no such day. */
    fun late(l: Ledger, today: LocalDate): List<Owed> = l.openOwed.filter { o ->
        o.lent && !o.deposit && o.txId == null && o.expected != null && o.expected.isAfter(o.since) && o.expected.isBefore(today) && l.owedLeft(o) > 0
    }.sortedBy { it.expected }

    /** For Home: each one until its card was answered once (a new day asks again). */
    fun lateToShow(l: Ledger, today: LocalDate): List<Owed> = late(l, today).filter { it.lateSeen != it.expected }

    fun lateSeen(d: WalletData, owedId: String): WalletData = d.copy(owed = d.owed.map { if (it.id == owedId) it.copy(lateSeen = it.expected) else it })

    /** What your part of [t] is when the others pay [shares]. */
    fun yourPart(cents: Cents, shares: List<Share>): Cents = max(0, cents - shares.sumOf { it.amountCents })
}
