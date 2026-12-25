package app.simplewallet.core

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.min

/** Closing an account (25 Dec pick 59 A): everything still attached to it goes to another one, its history stays. */
object CloseAccount {
    data class Attached(
        /** What is on it, in its own currency (a card: what it owes, below 0). */
        val balance: Cents,
        val recurring: List<Recurring>, val planned: List<Planned>, val owed: List<Owed>, val cards: List<Account>, val goals: List<Goal>,
        /** Entries already dated in the future. */
        val ahead: Int,
        /** Shares or coins: they are sold or moved first, there is no fair way to do that by itself. */
        val stocks: Int
    ) {
        val nothing: Boolean get() = balance == 0L && recurring.isEmpty() && planned.isEmpty() && owed.isEmpty() && cards.isEmpty() && goals.isEmpty() && ahead == 0
    }

    fun attached(d: WalletData, id: String, today: LocalDate): Attached {
        val l = Ledger(d, today)
        return Attached(l.nativeBalance(id),
            d.recurring.filter { !Life.isOver(it) && (it.accountId == id || it.saveTo == id || it.moveTo == id || it.depotId == id) },
            d.planned.filter { !it.done && (it.accountId == id || it.draft?.toAccountId == id) },
            d.owed.filter { !it.done && it.accountId == id },
            d.accounts.filter { it.payFromId == id && !it.archived && it.id != id },
            d.goals.filter { !it.done && (it.accountId == id || it.payFrom == id || (Goals.heldBy(d, it)[id] ?: 0) > 0) },
            d.txs.count { it.date.isAfter(today) && (it.accountId == id || it.toAccountId == id) },
            d.accounts.firstOrNull { it.id == id }?.stocks.orEmpty().count { it.shares != 0.0 })
    }

    /** Where it can all go: open accounts; a card can't hold money or pay bills for others. */
    fun targets(d: WalletData, id: String): List<Account> = d.accounts.filter { it.id != id && !it.archived && it.kind != AccountKind.CARD && it.kind != AccountKind.DEPOT }

    fun close(d: WalletData, id: String, toId: String, today: LocalDate): WalletData {
        val a = d.accounts.firstOrNull { it.id == id } ?: return d
        val to = targets(d, id).firstOrNull { it.id == toId } ?: return d
        val at = attached(d, id, today)
        if (at.stocks > 0) return d
        var out = d
        val l = Ledger(d, today)
        // Goal money and what is just set aside are told apart before the money moves, so both stay set aside.
        val held = d.goals.map { it to (Goals.heldBy(d, it)[id] ?: 0) }.filter { it.second > 0 }
        val aside = if (a.kind == AccountKind.CARD) 0L else (l.savingsOf(id) - l.goalIn(id)).coerceAtLeast(0)
        held.forEach { (g, c) -> out = Ops.addTx(out, Tx(0, TxKind.GOAL, -c, Goals.INTERNAL, id, today, sourceId = g.id)).first }
        if (at.balance != 0L) {
            val t = Ops.nativeTx(out, TxKind.MOVE, abs(at.balance), "", id, today)
            out = Ops.addTx(out, if (at.balance > 0) t.copy(toAccountId = toId) else t.copy(accountId = toId, toAccountId = id)).first
            // A cent the exchange rate left behind.
            val rest = Ledger(out, today).nativeBalance(id)
            if (rest != 0L) out = Ops.setBalance(out, id, 0, today)
        }
        held.forEach { (g, c) -> out = Ops.addTx(out, Tx(0, TxKind.GOAL, c, Goals.INTERNAL, toId, today, sourceId = g.id)).first }
        if (aside > 0 && to.savings == SavingsMode.PART) Ledger(out, today).let { x -> out = Ops.putAside(out, toId, min(x.fromMain(aside, x.curOf(to)), Ops.asideRoom(out, toId).first).coerceAtLeast(0), today) }

        fun go(x: String) = if (x == id) toId else x
        fun goN(x: String?) = if (x == id) toId else x
        fun draft(t: Tx?) = t?.let { it.copy(accountId = go(it.accountId), toAccountId = goN(it.toAccountId)) }
        val recIds = at.recurring.map { it.id }.toSet()
        out = out.copy(
            recurring = out.recurring.map { if (it.id in recIds) it.copy(accountId = go(it.accountId), saveTo = goN(it.saveTo), moveTo = goN(it.moveTo), depotId = goN(it.depotId)) else it }
                // A standing move between the two has nowhere to go any more.
                .filterNot { it.id in recIds && it.isMove && it.moveTo == it.accountId },
            planned = out.planned.map { if (it.done) it else it.copy(accountId = go(it.accountId), draft = draft(it.draft)) }
                .filterNot { !it.done && it.kind == TxKind.MOVE && it.draft?.toAccountId == it.accountId },
            owed = out.owed.map { if (it.done) it else it.copy(accountId = go(it.accountId), draft = draft(it.draft)) },
            goals = out.goals.map { it.copy(accountId = goN(it.accountId), payFrom = goN(it.payFrom)) },
            favs = out.favs.map { it.copy(accountId = goN(it.accountId)) },
            txs = out.txs.mapNotNull { t ->
                if (!t.date.isAfter(today) || (t.accountId != id && t.toAccountId != id)) t
                else t.copy(accountId = go(t.accountId), toAccountId = goN(t.toAccountId), bills = null).takeIf { it.kind != TxKind.MOVE || it.accountId != it.toAccountId }?.let { Ops.withFx(out, it) }
            },
            accounts = out.accounts.map {
                if (it.id == id) it.copy(cashSpend = emptyMap(), cashSaved = emptyMap(), payDay = 0)
                else if (it.payFromId == id) it.copy(payFromId = toId) else it
            }
        )
        if (out.settings.defaultAccountId == id && !to.locked) out = out.copy(settings = out.settings.copy(defaultAccountId = toId))
        return Ops.setArchived(out, id, true)
    }
}

/** "Does Konto 1 still match?" once a month (25 Dec pick 60 A), so a forgotten coffee doesn't stay hidden for months. */
object BalanceCheck {
    const val DAYS = 30L

    /** The account to ask about: used since it was last checked, and that is a month ago. One at a time. */
    fun ask(d: WalletData, today: LocalDate): Account? {
        val now = d.txs.filter { !it.date.isAfter(today) }
        return d.accounts.firstOrNull { a ->
            if ((a.kind != AccountKind.BANK && a.kind != AccountKind.CARD) || a.archived || a.fromPartner || !a.askMatch) return@firstOrNull false
            val mine = now.filter { it.accountId == a.id || it.toAccountId == a.id }
            val since = a.matchedOn ?: mine.minOfOrNull { it.date } ?: return@firstOrNull false
            !since.plusDays(DAYS).isAfter(today) && mine.any { it.date.isAfter(since) }
        }
    }

    fun matches(d: WalletData, id: String, today: LocalDate): WalletData = d.copy(accounts = d.accounts.map { if (it.id == id) it.copy(matchedOn = today) else it })
    fun never(d: WalletData, id: String, ask: Boolean): WalletData = d.copy(accounts = d.accounts.map { if (it.id == id) it.copy(askMatch = ask) else it })
}

/** What you made of a bank's name once (25 Dec picks 63 A, 64 A): used for the next import and the next message. */
data class BankRule(val name: String, val categoryId: String? = null, /** It's a move to (or from) this account of yours. */ val moveTo: String? = null)

object BankRules {
    fun key(bankName: String): String = Recognition.learnKey(bankName)

    fun of(d: WalletData, bankName: String): BankRule? = d.bankRules[key(bankName)]

    fun set(d: WalletData, bankName: String, r: BankRule): WalletData =
        if (key(bankName).isEmpty()) d else d.copy(bankRules = (d.bankRules + (key(bankName) to r)).let { m -> if (m.size > 500) m.entries.drop(m.size - 500).associate { it.toPair() } else m })

    /** The rule's category, when it still exists and fits the direction. */
    fun category(d: WalletData, r: BankRule?, out: Boolean): String? =
        r?.categoryId?.takeIf { id -> d.categories.any { it.id == id && (if (out) !it.isIncome else Cats.canReceive(it)) } }

    fun move(d: WalletData, r: BankRule?, accountId: String?): BankMatch.Match? =
        d.accounts.firstOrNull { it.id == r?.moveTo && it.id != accountId && !it.archived }?.let { BankMatch.Match(BankMatch.How.MOVE, it.id, it.name) }

    /** One line of an import as you corrected it. */
    fun edit(d: WalletData, it: BankCsv.Item, r: BankRule, accountId: String): BankCsv.Item {
        val out = it.line.cents < 0
        val move = move(d, r, accountId)
        // Told that it is (or isn't) a move: that wins over what the app thought. A due bill it was matched with stays.
        val match = move ?: it.match?.takeIf { m -> m.how != BankMatch.How.MOVE }
        return it.copy(title = r.name.ifBlank { it.title }, categoryId = if (move != null) null else category(d, r, out) ?: it.categoryId, match = match)
    }
}

/** Old bank entries and today's balance (25 Dec pick 62 A). */
object OldEntries {
    /** The ticked lines from before the first entry here: today's balance already had them in it. */
    fun older(d: WalletData, items: List<BankCsv.Item>, accountId: String, picked: Set<Int>): Set<Int> {
        val first = d.txs.filter { it.accountId == accountId || it.toAccountId == accountId }.minOfOrNull { it.date }
        return picked.filter { i -> first == null || items[i].line.date.isBefore(first) }.toSet()
    }

    /** What adding [picked] changes the balance by, in the account's own currency. */
    fun effect(d: WalletData, items: List<BankCsv.Item>, accountId: String, picked: Set<Int>, today: LocalDate): Cents =
        if (picked.isEmpty()) 0 else Ledger(BankCsv.apply(d, items, accountId, picked, today).first, today).nativeBalance(accountId) - Ledger(d, today).nativeBalance(accountId)

    /** Adds [picked]; with [keep] the balance before them is moved, so the older ones don't change today's. */
    fun add(d: WalletData, items: List<BankCsv.Item>, accountId: String, picked: Set<Int>, keep: Boolean, today: LocalDate): Pair<WalletData, Int> {
        val (out, n) = BankCsv.apply(d, items, accountId, picked, today)
        if (!keep) return out to n
        val gone = effect(d, items, accountId, older(d, items, accountId, picked), today)
        if (gone == 0L) return out to n
        val aside = Ledger(d, today).nativeSavedPart(accountId)
        val kept = out.copy(accounts = out.accounts.map { if (it.id == accountId) it.copy(openingCents = it.openingCents - gone) else it })
        // What is set aside is worked out from the start: a low point in the old months must not shrink it.
        val short = aside - Ledger(kept, today).nativeSavedPart(accountId)
        return (if (short > 0) Ops.putAside(kept, accountId, min(short, Ops.asideRoom(kept, accountId).first.coerceAtLeast(0)), today) else kept) to n
    }
}
