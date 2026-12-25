package app.simplewallet.core

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.min

/**
 * Goals. Nothing fills by itself: Set aside (Put in) fills a goal.
 * Every account has two parts, free and set aside; a goal is a named slice of an account's set-aside money, so
 * goal money always stays in its account and in the total.
 * - Something to buy ([isBuy]) and Every month goals ([Goal.monthly]) hold their own slice: setting money aside
 *   books a GOAL entry (no balance effect) that moves free money of an account into the goal's slice there.
 *   A buy goal ends with [spend] (logged as spending from that account, marked as from the goal: the balance and
 *   the slice go down together). An Every month goal ends its month with [keep]: the slice becomes the
 *   account's plain set-aside part, and the goal asks only for the rest until the month ends ([shownTarget]).
 *   Money still in it when a month ends is kept by [monthEnd]. Release ([takeOut]) makes the slice free again.
 * - Savings account goals ([isAccount]) follow that account's set-aside money; Set aside moves money there;
 *   [finish] puts a reached one under Done goals.
 * A goal never shows more than its target, Set aside can't go over it, and it never takes more than the
 * source account has free ([maxPutIn]).
 */
object Goals {
    /** Title of the GOAL entries that hand money back when it's kept or spent (not shown in Recent). */
    const val INTERNAL = "goal:internal"

    /** Title of a Put in move into a savings account goal. */
    const val MOVED = "Moved (goal)"

    /** [Tx.sourceId] of a purchase made with a buy goal's money. */
    fun spendSource(goalId: String) = "goal:$goalId"

    fun isGoalSpend(t: Tx): Boolean = t.kind == TxKind.OUT && t.sourceId?.startsWith("goal:") == true

    fun isAccount(g: Goal): Boolean = !g.monthly && g.accountId != null
    fun isBuy(g: Goal): Boolean = !g.monthly && g.accountId == null
    fun holdsMoney(g: Goal): Boolean = !isAccount(g)

    /** The currency a goal counts in: a savings account goal on an account kept in another currency counts in that. */
    fun currencyOf(l: Ledger, g: Goal): String? = if (isAccount(g)) l.curOf(l.account(g.accountId)) else null

    /** Money in a goal by the account it came from (main currency). */
    fun heldBy(d: WalletData, g: Goal): Map<String, Cents> =
        d.txs.filter { it.kind == TxKind.GOAL && it.sourceId == g.id }.groupBy { it.accountId }
            .mapValues { (_, ts) -> ts.sumOf { it.amountCents } }.filterValues { it > 0 }

    /** Money in a goal: what was put in, plus a pot's older share of savings (still in the accounts). */
    fun held(l: Ledger, g: Goal): Cents = if (!holdsMoney(g)) 0 else heldBy(l.data, g).values.sum() + if (isBuy(g)) g.potCents else 0

    /** Every month goal: what was moved into keeping this month. */
    fun keptThisMonth(l: Ledger, g: Goal): Cents = if (g.monthly && g.keptMonth == l.curMonth.toString()) g.keptCents else 0

    /** What the goal asks for now: an Every month goal only the rest after what was kept this month. */
    fun shownTarget(l: Ledger, g: Goal): Cents = if (g.monthly) max(0, g.targetCents - keptThisMonth(l, g)) else g.targetCents

    /**
     * A savings account goal's money: what is set aside in its account outside other goals, in the account's own
     * currency. Money other goals already hold there is theirs, so the same euros never count in two goals
     * (the same rule as [maxTakeOut]).
     */
    private fun accountSavings(l: Ledger, g: Goal): Cents {
        val id = g.accountId ?: return 0
        val a = l.account(id) ?: return 0
        val bal = l.nativeBalance(id)
        return when {
            a.kind == AccountKind.DEPOT || a.savings == SavingsMode.NONE -> max(0, l.nativeCash(id) - l.nativeGoalIn(id))
            a.savings == SavingsMode.WHOLE -> max(0, bal - l.nativeGoalIn(id))
            else -> max(0, min(l.nativeSavedPart(id), bal))
        }
    }

    /**
     * How much an account can give to a goal, in its own currency, without touching what is set aside there:
     * an everyday account its free money; a savings account (all set aside) or a depot what isn't in a goal yet.
     */
    fun canGive(l: Ledger, accountId: String): Cents {
        val a = l.account(accountId) ?: return 0
        // Card debt paid from this account is as good as gone (RED-01).
        val owed = l.nativeCardDebtOf(accountId)
        return if (a.kind == AccountKind.CARD) 0 else max(0, canGiveBeforeCards(l, a) + owed)
    }

    private fun canGiveBeforeCards(l: Ledger, a: Account): Cents {
        val accountId = a.id
        return when {
            a.kind == AccountKind.CARD -> 0
            a.kind == AccountKind.DEPOT || a.savings == SavingsMode.NONE -> max(0, l.nativeCash(accountId) - l.nativeGoalIn(accountId))
            a.savings == SavingsMode.WHOLE -> max(0, l.nativeBalance(accountId) - l.nativeGoalIn(accountId))
            else -> max(0, l.nativeBalance(accountId) - max(0, min(l.nativeSavedPart(accountId), l.nativeBalance(accountId))) - l.nativeGoalIn(accountId))
        }
    }

    /**
     * How far a goal is: the money in it (out of [shownTarget]), or the account's savings; never above the target.
     * An Every month goal whose month is already kept in full shows its whole target.
     */
    fun shown(l: Ledger, g: Goal): Cents = when {
        isAccount(g) -> min(accountSavings(l, g), g.targetCents)
        g.monthly && keptThisMonth(l, g) >= g.targetCents && g.targetCents > 0 -> g.targetCents
        else -> min(held(l, g) + g.partnerCents, shownTarget(l, g))
    }

    /** What this phone put towards a goal (a shared goal without the partner's part), sent to the partner (pick 6B). */
    fun ownProgress(l: Ledger, g: Goal): Cents = when {
        isAccount(g) -> accountSavings(l, g)
        g.monthly -> held(l, g) + keptThisMonth(l, g)
        else -> held(l, g)
    }

    /** What was saved towards a goal (an Every month goal: in it plus kept this month), capped at the target. */
    fun progress(l: Ledger, g: Goal): Cents = when {
        isAccount(g) -> min(accountSavings(l, g), g.targetCents)
        g.monthly -> min(held(l, g) + keptThisMonth(l, g) + g.partnerCents, g.targetCents)
        else -> min(held(l, g) + g.partnerCents, g.targetCents)
    }

    fun reached(l: Ledger, g: Goal): Boolean = g.targetCents > 0 && progress(l, g) >= g.targetCents

    /** An Every month goal whose month is kept in full: out of the list until the next month starts. */
    fun doneThisMonth(l: Ledger, g: Goal): Boolean = g.monthly && g.targetCents > 0 && keptThisMonth(l, g) >= g.targetCents

    /** How much Put in can still take. */
    fun room(l: Ledger, g: Goal): Cents = when {
        isAccount(g) -> max(0, g.targetCents - accountSavings(l, g))
        else -> max(0, shownTarget(l, g) - held(l, g) - g.partnerCents)
    }

    /** About how much a month is needed to reach the goal by its date; null without a date or when reached. */
    fun perMonth(l: Ledger, g: Goal, today: LocalDate = l.today): Cents? {
        if (g.monthly) return null
        val by = g.by ?: return null
        val left = g.targetCents - progress(l, g)
        if (left <= 0) return null
        val months = max(1L, ChronoUnit.MONTHS.between(YearMonth.from(today), YearMonth.from(by)))
        return (left + months - 1) / months
    }

    /** Accounts Set aside can take money from: a goal holding money takes main-currency accounts, not cards. */
    fun sources(d: WalletData, g: Goal): List<Account> {
        // Cash too (pick 1B): its bills move into the Set aside pocket with the money ([Cash.follow]). Not cash that is
        // only for spending, which has no Set aside pocket.
        if (holdsMoney(g)) return d.accounts.filter { !it.archived && it.kind != AccountKind.CARD && !(it.kind == AccountKind.CASH && it.savings == SavingsMode.NONE) && (it.currency == null || it.currency == d.settings.currency) }
        val target = d.accounts.firstOrNull { it.id == g.accountId } ?: return emptyList()
        return d.accounts.filter { it.id != target.id && !it.archived && it.kind != AccountKind.CARD && it.currency == target.currency }
    }

    /** True when an Every month goal can keep money in [accountId] (null = the accounts the money came from). */
    fun canProtect(d: WalletData, accountId: String?): Boolean =
        d.accounts.firstOrNull { it.id == accountId }?.let { it.savings == SavingsMode.PART && it.kind != AccountKind.CARD && it.kind != AccountKind.DEPOT } == true

    /** Kept for older data: goals no longer fill or set aside by themselves. */
    fun protectReached(d: WalletData, today: LocalDate): Pair<WalletData, List<Pair<Goal, Cents>>> = d to emptyList()

    fun add(d: WalletData, name: String, target: Cents, by: LocalDate?, accountId: String?, color: Long, monthly: Boolean = false, protect: Boolean = false): WalletData {
        val id = "g${d.nextId}"
        return d.copy(nextId = d.nextId + 1, goals = d.goals + Goal(id, name.trim(), max(0, target), if (monthly) null else by, accountId, 0, color, monthly, false))
    }

    /** The default name of the goal made from the old monthly savings goal. */
    const val MONTHLY_NAME = "Save every month"

    /** The old Budget "monthly savings goal" becomes a goal (once), so all saving targets live in Goals. */
    fun migrateMonthly(d: WalletData): WalletData {
        val old = d.settings.savingsGoalCents
        if (old <= 0) return d
        val out = if (d.goals.any { it.monthly }) d else add(d, MONTHLY_NAME, old, null, null, 0xFF22C55E, monthly = true)
        return out.copy(settings = out.settings.copy(savingsGoalCents = 0))
    }

    /**
     * Saves an edited goal. A goal that changes kind hands its money back first (a buy or Every month goal's
     * money goes back to its accounts), so no money is left in a goal that can't show it.
     */
    fun update(d: WalletData, g: Goal, date: LocalDate = LocalDate.now()): WalletData {
        val old = d.goals.firstOrNull { it.id == g.id } ?: return d
        var out = d
        if (holdsMoney(old) && (isAccount(g) || isBuy(old) != isBuy(g))) out = giveBack(out, old, Long.MAX_VALUE, date, internal = false)
        val fresh = out.goals.first { it.id == g.id }
        return out.copy(goals = out.goals.map { if (it.id == g.id) g.copy(potCents = if (isBuy(g)) fresh.potCents else 0) else it })
    }

    /**
     * Deletes a goal; money in it goes back to the accounts it came from. Its Set aside / Released entries only
     * marked money for the goal, so they go too (decision 3 A, 13 Dec); real moves and spending stay.
     */
    fun delete(d: WalletData, id: String, date: LocalDate = LocalDate.now()): WalletData {
        val g = d.goals.firstOrNull { it.id == id } ?: return d
        val out = if (holdsMoney(g)) giveBack(d, g, Long.MAX_VALUE, date, internal = false) else d
        return dropLeftovers(out.copy(goals = out.goals.filter { it.id != id }))
    }

    /** How many of a goal's Set aside / Released entries [delete] takes away (for the Delete question). */
    fun markerCount(d: WalletData, id: String): Int = d.txs.count { it.kind == TxKind.GOAL && it.sourceId == id && it.title != INTERNAL }

    /**
     * Removes the Set aside / Released entries of goals that no longer exist, where they add up to 0 in every
     * account (they mark no money any more, so no balance or set-aside part changes). Goal money still marked
     * in an account stays for "Check my data" to release.
     */
    fun dropLeftovers(d: WalletData): WalletData {
        val ids = d.goals.map { it.id }.toSet()
        val orphan = d.txs.filter { it.kind == TxKind.GOAL && it.sourceId != null && it.sourceId !in ids }
        if (orphan.isEmpty()) return d
        val gone = orphan.groupBy { it.sourceId!! }.filterValues { ts -> ts.groupBy { it.accountId }.values.all { a -> a.sumOf { it.amountCents } == 0L } }
            .values.flatten().map { it.id }.toSet()
        if (gone.isEmpty()) return d
        return d.copy(txs = d.txs.filter { it.id !in gone }, hidden = d.hidden - gone.map { "t:$it" }.toSet())
    }

    /**
     * The most Set aside can put into a goal from [fromId] now: what the goal still needs ([room]), and never more
     * than the account can give ([canGive]). A buy or Every month goal needs a source; a savings account goal
     * with no source sets aside free money already in its (everyday) account.
     */
    fun maxPutIn(d: WalletData, goalId: String, fromId: String?, date: LocalDate): Cents {
        val g = d.goals.firstOrNull { it.id == goalId } ?: return 0
        val l = Ledger(d, date)
        val room = room(l, g)
        val give = if (holdsMoney(g)) {
            val from = fromId?.takeIf { id -> sources(d, g).any { it.id == id } } ?: return 0
            canGive(l, from)
        } else {
            val linked = l.account(g.accountId) ?: return 0
            when {
                fromId != null && fromId != linked.id -> if (sources(d, g).any { it.id == fromId }) canGive(l, fromId) else 0
                linked.savings == SavingsMode.PART && linked.kind != AccountKind.DEPOT -> canGive(l, linked.id)
                else -> 0
            }
        }
        return max(0, min(room, give))
    }

    /** What Set aside really books for [amount]: capped by [maxPutIn], never below 0. */
    fun capPutIn(d: WalletData, goalId: String, amount: Cents, fromId: String?, date: LocalDate): Cents =
        max(0, min(amount, maxPutIn(d, goalId, fromId, date)))

    /**
     * Set aside money into a goal, capped by [capPutIn]. A buy or Every month goal moves free money of [fromId]
     * (required) into its slice there. A savings account goal moves it from [fromId] to its account and sets it
     * aside there (none = free money already there is set aside in an everyday account).
     */
    fun putIn(d: WalletData, goalId: String, amount: Cents, fromId: String?, date: LocalDate, pieces: Map<Int, Int>? = null): WalletData {
        val g = d.goals.firstOrNull { it.id == goalId } ?: return d
        val a = capPutIn(d, goalId, amount, fromId, date)
        if (a <= 0) return d
        val ps = pieces?.takeIf { Cash.total(it) == a }
        if (holdsMoney(g)) {
            // From cash, the bills go from To spend into Set aside.
            val out = Ops.addTx(d, Tx(0, TxKind.GOAL, a, g.name, fromId!!, date, sourceId = g.id)).first
            return Cash.follow(out, fromId, a, Cash.Pocket.SPEND, Cash.Pocket.SAVED, ps)
        }
        val linked = g.accountId ?: return d
        val acct = d.accounts.firstOrNull { it.id == linked } ?: return d
        var out = d
        val moved = fromId != null && fromId != linked
        if (moved) out = Ops.addTx(out, Ops.nativeTx(out, TxKind.MOVE, a, MOVED, linked, date).copy(accountId = fromId, toAccountId = linked, sourceId = g.id)).first
        val aside = acct.savings == SavingsMode.PART && acct.kind != AccountKind.DEPOT
        if (aside) out = Ops.putAside(out, linked, a, date)
        // Bills follow: out of a cash source's To spend; into a cash goal account's Set aside (or from its To spend).
        if (moved) out = Cash.follow(out, fromId!!, a, Cash.Pocket.SPEND, null, ps?.takeIf { out.accounts.any { x -> x.id == fromId && x.kind == AccountKind.CASH } })
        out = if (moved) Cash.follow(out, linked, a, null, Cash.Pocket.SAVED, ps?.takeIf { acct.kind == AccountKind.CASH })
        else if (aside) Cash.follow(out, linked, a, Cash.Pocket.SPEND, Cash.Pocket.SAVED, ps) else out
        return out
    }

    /**
     * The most Release can take out of a goal: a buy or Every month goal what it holds; a savings account goal the
     * money set aside in its account outside other goals (an everyday account's plain set-aside part).
     */
    fun maxTakeOut(l: Ledger, g: Goal): Cents {
        if (holdsMoney(g)) return held(l, g)
        val a = l.account(g.accountId) ?: return 0
        return when {
            a.kind == AccountKind.DEPOT || a.savings == SavingsMode.NONE -> max(0, l.nativeCash(a.id) - l.nativeGoalIn(a.id))
            a.savings == SavingsMode.WHOLE -> max(0, l.nativeBalance(a.id) - l.nativeGoalIn(a.id))
            else -> max(0, min(l.nativeSavedPart(a.id), l.nativeBalance(a.id)))
        }
    }

    /**
     * Release money from a goal (at most [maxTakeOut]). A buy or Every month goal's slice becomes free again in the
     * accounts it is in (latest first); a savings account goal's money is released there and goes to [toId]
     * (none = stays in the account, free).
     */
    fun takeOut(d: WalletData, goalId: String, amount: Cents, toId: String?, date: LocalDate, pieces: Map<Int, Int>? = null, fromId: String? = null): WalletData {
        val g = d.goals.firstOrNull { it.id == goalId } ?: return d
        val a = min(amount, maxTakeOut(Ledger(d, date), g))
        if (a <= 0) return d
        if (holdsMoney(g)) return giveBack(d, g, a, date, internal = false, pieces = pieces, fromId = fromId)
        val linked = g.accountId ?: return d
        val acct = d.accounts.firstOrNull { it.id == linked } ?: return d
        var out = d
        val aside = acct.savings == SavingsMode.PART && acct.kind != AccountKind.DEPOT
        if (aside) out = Ops.putAside(out, linked, -a, date)
        val moved = toId != null && toId != linked
        if (moved) out = Ops.addTx(out, Ops.nativeTx(out, TxKind.MOVE, a, g.name, linked, date).copy(toAccountId = toId, sourceId = g.id)).first
        // Bills follow: back to To spend in a cash goal account, or out of it; into To spend of a cash target.
        // [pieces]: the bills picked on Release (pick 6A); more than the amount brings the difference back.
        out = if (moved) Cash.follow(out, linked, a, Cash.Pocket.SAVED, null, pieces?.takeIf { Cash.total(it) == a }) else if (aside) Cash.followPicked(out, linked, a, Cash.Pocket.SAVED, Cash.Pocket.SPEND, pieces) else out
        if (moved) out = Cash.follow(out, toId!!, a, null, Cash.Pocket.SPEND)
        return out
    }

    /**
     * A trip used up to [amount] of a goal's money (travel mode, [Trip.end]): its slice shrinks without a new entry
     * in Recent, since the trip's spending is already there. Returns the data.
     */
    fun useUp(d: WalletData, goalId: String, amount: Cents, date: LocalDate): WalletData {
        val g = d.goals.firstOrNull { it.id == goalId }?.takeIf { holdsMoney(it) } ?: return d
        return if (amount <= 0) d else giveBack(d, g, amount, date, internal = true)
    }

    /** The goal of a Set aside / Released entry shown in Recent and Entries (null: not one, or the goal is gone). */
    fun ofEntry(d: WalletData, t: Tx): Goal? =
        if (t.kind != TxKind.GOAL || t.title == INTERNAL) null else d.goals.firstOrNull { it.id == t.sourceId }

    /** A goal's own entries, newest first: set-asides and releases (not internal ones) and its purchase (19 Dec pick 1A). */
    fun moves(d: WalletData, goalId: String): List<Tx> =
        d.txs.filter { (it.kind == TxKind.GOAL && it.sourceId == goalId && it.title != INTERNAL) || it.sourceId == spendSource(goalId) }
            .sortedWith(compareByDescending<Tx> { it.date }.thenByDescending { it.id })

    /**
     * Whether "Undo it" can take back a goal entry now: a Set aside only while the goal still holds that money in
     * that account; a Release only while the account can give it again and the goal has room for it.
     */
    fun canUndo(d: WalletData, t: Tx, date: LocalDate): Boolean {
        val g = ofEntry(d, t)?.takeIf { !it.done && holdsMoney(it) } ?: return false
        if (t.amountCents > 0) return (heldBy(d, g)[t.accountId] ?: 0L) >= t.amountCents
        val l = Ledger(d, date)
        return t.amountCents < 0 && canGive(l, t.accountId) >= -t.amountCents && room(l, g) >= -t.amountCents
    }

    /** "Undo it" on a goal entry: the entry goes, as if it had never been made ([canUndo] first). */
    fun undo(d: WalletData, txId: Long, date: LocalDate): WalletData {
        val t = d.txs.firstOrNull { it.id == txId } ?: return d
        return if (canUndo(d, t, date)) Ops.deleteTx(d, txId) else d
    }

    /** Hands up to [amount] of a goal's money back to its accounts; returns the data. A pot's older share goes first. */
    private fun giveBack(d: WalletData, g: Goal, amount: Cents, date: LocalDate, internal: Boolean, pieces: Map<Int, Int>? = null, fromId: String? = null): WalletData {
        // [fromId]: the account the person picked; its slice is the only one that shrinks.
        var left = if (fromId != null) min(amount, heldBy(d, g)[fromId] ?: 0) else amount
        var out = d
        if (fromId == null && isBuy(g) && g.potCents > 0) {
            val p = min(left, g.potCents)
            out = out.copy(goals = out.goals.map { if (it.id == g.id) it.copy(potCents = it.potCents - p) else it })
            left -= p
        }
        for ((acct, cents) in heldBy(out, g).entries.reversed().filter { fromId == null || it.key == fromId }) {
            if (left <= 0) break
            val back = min(left, cents)
            out = Ops.addTx(out, Tx(0, TxKind.GOAL, -back, if (internal) INTERNAL else g.name, acct, date, sourceId = g.id)).first
            // Free again: in cash its bills go back to To spend.
            out = Cash.followPicked(out, acct, back, Cash.Pocket.SAVED, Cash.Pocket.SPEND, pieces?.takeIf { back == amount })
            left -= back
        }
        return out
    }

    /**
     * Every month goal: Keep. Its slice in each account becomes that account's plain set-aside part (still set
     * aside, no longer in the goal); when the goal names another account, the money moves there first and is set
     * aside there (a savings account holds it as a whole).
     * [forMonth] is the month it counts for (default: [date]'s); the goal then asks only for the rest that month.
     */
    fun keep(d: WalletData, goalId: String, date: LocalDate, forMonth: String = MonthKey.budget(d, date)): WalletData {
        val g = d.goals.firstOrNull { it.id == goalId }?.takeIf { it.monthly } ?: return d
        val parts = heldBy(d, g)
        val total = parts.values.sum()
        if (total <= 0) return d
        var out = d
        val dest = g.accountId?.takeIf { id -> d.accounts.any { it.id == id && !it.archived } }
        for ((src, cents) in parts) {
            out = Ops.addTx(out, Tx(0, TxKind.GOAL, -cents, INTERNAL, src, date, sourceId = g.id)).first
            val to = dest ?: src
            if (to != src) {
                out = Ops.addTx(out, Tx(0, TxKind.MOVE, cents, MOVED, src, date, toAccountId = to, sourceId = g.id)).first
                // The bills leave the cash it was in, or arrive in the cash it is kept in.
                out = Cash.follow(out, src, cents, Cash.Pocket.SAVED, null)
                out = Cash.follow(out, to, cents, null, if (canProtect(out, to)) Cash.Pocket.SAVED else Cash.Pocket.SPEND)
            } else if (!canProtect(out, to)) out = Cash.follow(out, src, cents, Cash.Pocket.SAVED, Cash.Pocket.SPEND)
            if (canProtect(out, to)) out = Ops.addTx(out, Tx(0, TxKind.SAVE, cents, g.name, to, date, sourceId = g.id)).first
        }
        val kept = (if (g.keptMonth == forMonth) g.keptCents else 0) + total
        return out.copy(goals = out.goals.map { if (it.id == g.id) it.copy(keptCents = kept, keptMonth = forMonth) else it })
    }

    /**
     * Money still in an Every month goal when its month is over (put in before this month) goes into keeping
     * by itself, counted for the month it was put in. Returns the data and how much was kept per goal.
     */
    fun monthEnd(d: WalletData, today: LocalDate): Pair<WalletData, List<Pair<Goal, Cents>>> {
        // The budget month (audit 4 pick 12B): with a payday start, money put in before payday is kept then.
        val period = BudgetPeriod(d)
        val start = period.start(period.monthOf(today))
        var out = d
        val done = mutableListOf<Pair<Goal, Cents>>()
        for (g in d.goals.filter { it.monthly }) {
            val mine = out.txs.filter { it.kind == TxKind.GOAL && it.sourceId == g.id }
            val held = mine.sumOf { it.amountCents }
            if (held <= 0) continue
            val last = mine.filter { it.amountCents > 0 }.maxOfOrNull { it.date } ?: continue
            if (!last.isBefore(start)) continue
            out = keep(out, g.id, today, period.monthOf(last).toString())
            done += g to held
        }
        return out to done
    }

    /**
     * Buy goal: you bought it. The money is logged as spending (in [categoryId], marked as from the goal) from the
     * accounts it came from, and the goal moves to Done goals (its colour stays for the purchase's tag). A pot's
     * older share is spent from the account with most savings.
     */
    fun spend(d: WalletData, goalId: String, categoryId: String?, date: LocalDate, pieces: Map<Int, Int>? = null): WalletData {
        val g = d.goals.firstOrNull { it.id == goalId }?.takeIf { isBuy(it) } ?: return d
        var out = d
        for ((src, cents) in heldBy(d, g)) {
            out = Ops.addTx(out, Tx(0, TxKind.GOAL, -cents, INTERNAL, src, date, sourceId = g.id)).first
            out = Ops.addTx(out, Tx(0, TxKind.OUT, cents, g.name, src, date, categoryId = categoryId, sourceId = spendSource(g.id))).first
            // Paid in cash: the bills leave the Set aside pocket.
            // [pieces]: what you paid with (pick 6A); the change goes to To spend.
            out = Cash.followPicked(out, src, cents, Cash.Pocket.SAVED, null, pieces, changeTo = Cash.Pocket.SPEND)
        }
        if (g.potCents > 0) {
            val l = Ledger(out, date)
            val from = out.accounts.filter { it.kind != AccountKind.CARD && l.curOf(it) == null }.maxByOrNull { l.savingsOf(it.id) }
            if (from != null) out = Ops.addTx(out, Tx(0, TxKind.OUT, g.potCents, g.name, from.id, date, categoryId = categoryId, sourceId = spendSource(g.id))).first
        }
        return out.copy(goals = out.goals.map { if (it.id == g.id) it.copy(done = true, potCents = 0) else it })
    }

    /**
     * Buy goal, bought for [cents] and not for what was in it (25 Dec pick 76 A): all of its money is free again and pays
     * for it from the accounts it was in. What is left over stays free; what is missing comes from the first of them.
     */
    fun spendFor(d: WalletData, goalId: String, cents: Cents, categoryId: String?, date: LocalDate, pieces: Map<Int, Int>? = null): WalletData {
        val g = d.goals.firstOrNull { it.id == goalId && !it.done }?.takeIf { isBuy(it) } ?: return d
        val l = Ledger(d, date)
        val all = held(l, g)
        if (cents == all) return spend(d, goalId, categoryId, date, pieces)
        if (cents <= 0) return d
        val from = linkedMapOf<String, Cents>()
        var left = cents
        for ((acct, c) in heldBy(d, g)) { val x = min(left, c); if (x > 0) from[acct] = x; left -= x }
        if (left > 0) (from.keys.firstOrNull() ?: d.accounts.filter { it.kind != AccountKind.CARD && l.curOf(it) == null }.maxByOrNull { l.savingsOf(it.id) }?.id)?.let { from[it] = (from[it] ?: 0) + left }
        var out = useUp(d, goalId, all, date)
        for ((acct, c) in from) {
            out = Ops.addTx(out, Tx(0, TxKind.OUT, c, g.name, acct, date, categoryId = categoryId, sourceId = spendSource(g.id))).first
            out = Cash.followPicked(out, acct, c, Cash.Pocket.SPEND, null, pieces)
        }
        return out.copy(goals = out.goals.map { if (it.id == goalId) it.copy(done = true, potCents = 0) else it })
    }

    /** A payday amount that misses the date: when it's done instead, and the amount that makes it (null: no payday before). */
    data class Late(val doneOn: LocalDate, val enough: Cents?)

    /** Whether [pay] on each payday is enough for [left] by [by] (25 Dec pick 74 A); null when it is, or can't be told. */
    fun late(d: WalletData, left: Cents, pay: Cents, by: LocalDate, incomeId: String?, today: LocalDate): Late? {
        if (left <= 0 || pay <= 0) return null
        val n = ((left + pay - 1) / pay).takeIf { it <= 1200 }?.toInt() ?: return null
        val incomes = d.recurring.filter { it.income && !Life.isOver(it) && (incomeId == null || it.id == incomeId) }
        // Without a regular income: about once a month from now.
        val days = (if (incomes.isEmpty()) (1..n).map { today.plusMonths(it.toLong()) } else incomes.flatMap { Life.dates(it).take(n).toList() }.sorted())
        if (days.size < n) return null
        val done = days[n - 1]
        if (!done.isAfter(by)) return null
        val k = days.count { !it.isAfter(by) }
        // Rounded up to whole euros, so it's a number you would type.
        return Late(done, if (k == 0) null else (left + k - 1).div(k).let { (it + 99) / 100 * 100 })
    }

    /**
     * Buy goal, typed on + (25 Dec pick 12A): [t] is what you bought, from any account and for any price. All of the goal's
     * money is free again and pays for it; what is left over stays free, what is missing comes from the account.
     */
    fun buy(d: WalletData, goalId: String, t: Tx): WalletData {
        val g = d.goals.firstOrNull { it.id == goalId && !it.done }?.takeIf { isBuy(it) } ?: return Ops.addTx(d, t).first
        val free = useUp(d, goalId, held(Ledger(d, t.date), g), t.date)
        val out = Ops.addTx(free, t.copy(kind = TxKind.OUT, sourceId = spendSource(goalId))).first
        return out.copy(goals = out.goals.map { if (it.id == goalId) it.copy(done = true, potCents = 0) else it })
    }

    /**
     * Payday filling: sets how much a goal gets whenever [incomeId] (null = any income) arrives, taken from [fromId]
     * (null = the account the income arrives in). Only income booked from now on counts.
     */
    fun setPayday(d: WalletData, goalId: String, amount: Cents, incomeId: String?, fromId: String?): WalletData =
        d.copy(goals = d.goals.map { g ->
            if (g.id != goalId) g
            else {
                val changed = g.payCents != amount || g.payIncome != incomeId || g.payFrom != fromId
                g.copy(payCents = max(0, amount), payIncome = incomeId, payFrom = fromId, paySince = if (changed || g.paySince == 0L) d.nextId else g.paySince)
            }
        })

    /** Does this money count as payday for [g]: income (not other money in), and the goal's income if it names one. */
    private fun isPayday(d: WalletData, g: Goal, t: Tx): Boolean =
        t.kind == TxKind.IN && t.id >= g.paySince && isIncome(d, t) && (g.payIncome == null || t.sourceId == g.payIncome) &&
            !Partner.isPartners(d, t) // the partner's salary never fills this phone's goals (audit 4 pick 6)

    /**
     * Received money that counts as income (a category with [Category.asIncome]: Income, Side job, Benefits…).
     * Refunds, other money in and unknown categories never do; only very old entries without a category count.
     */
    fun isIncome(d: WalletData, t: Tx): Boolean =
        t.kind == TxKind.IN && (t.categoryId == null || d.categories.any { it.id == t.categoryId && it.isIncome && it.asIncome })

    /**
     * What goals do by themselves, in order: money left in an Every month goal from an earlier month is kept
     * ([monthEnd]); goals with payday filling get their amount from each new income; Every month goals with
     * [Goal.autoKeep] that are full go into keeping. Returns the data and short messages.
     */
    fun automatic(d: WalletData, today: LocalDate): Pair<WalletData, List<String>> {
        val msgs = mutableListOf<String>()
        val (afterMonth, kept) = monthEnd(d, today)
        var out = afterMonth
        kept.forEach { (g, c) -> msgs += "monthEnd|${g.id}|$c" }
        // Payday filling.
        var filled = 0L
        val goalsFilled = mutableSetOf<String>()
        fun fillAll() {
            for (g0 in out.goals.filter { !it.done && it.payCents > 0 }) {
                val incomes = out.txs.filter { !it.date.isAfter(today) && isPayday(out, g0, it) }.sortedBy { it.id }
                if (incomes.isEmpty()) continue
                val newSince = incomes.maxOf { it.id } + 1
                for (t in incomes) {
                    val g = out.goals.first { it.id == g0.id }
                    val from = g.payFrom?.takeIf { id -> out.accounts.any { it.id == id && !it.archived } } ?: t.accountId
                    val before = held(Ledger(out, today), g) + (if (isAccount(g)) accountSavings(Ledger(out, today), g) else 0)
                    out = putIn(out, g.id, g.payCents, from, t.date)
                    val g2 = out.goals.first { it.id == g0.id }
                    val after = held(Ledger(out, today), g2) + (if (isAccount(g2)) accountSavings(Ledger(out, today), g2) else 0)
                    if (after > before) { filled += after - before; goalsFilled += g.id }
                }
                // Later entries with smaller ids can't appear, so remember where this goal's payday reading stopped.
                out = out.copy(goals = out.goals.map { if (it.id == g0.id) it.copy(paySince = max(it.paySince, newSince)) else it })
            }
        }
        fillAll()
        // A new job takes over the goals of the one that has just ended, from its own first pay on (22 Dec pick 8A).
        Life.handOver(out).let { h -> if (h !== out) { out = h; fillAll() } }
        if (filled > 0) msgs += "payday|${goalsFilled.size}|$filled"
        // Money aside for yearly bills (25 Dec pick 34A).
        if (out.goals.any { it.billId != null }) out = fillBills(out, today)
        // Reached savings account goals that finish by themselves.
        for (g in out.goals.filter { isAccount(it) && it.autoKeep && !it.done }) {
            if (reached(Ledger(out, today), g)) { out = finish(out, g.id); msgs += "autoFinish|${g.id}|${g.targetCents}" }
        }
        // Full Every month goals that keep by themselves.
        for (g in out.goals.filter { it.monthly && it.autoKeep }) {
            val l = Ledger(out, today)
            val h = held(l, g)
            if (h > 0 && reached(l, g)) { out = keep(out, g.id, today); msgs += "autoKeep|${g.id}|$h" }
        }
        return out to msgs
    }

    /** What a goal holds in one account: its set-aside slice there, or for a savings account goal kept there its saved part. */
    fun heldIn(l: Ledger, g: Goal, accountId: String): Cents = when {
        holdsMoney(g) -> heldBy(l.data, g)[accountId] ?: 0
        g.accountId == accountId && !g.done -> accountSavings(l, g)
        else -> 0
    }

    /**
     * Count my cash found less in Set aside than the goals hold there ([Cash.goalShort]); the person says where up
     * to [amount] of it went for one goal: [spent] = bought something for it (a buy goal: logged as spending from the
     * goal, like Spent), else released (free again, e.g. moved to To spend). The bill counts are left to the count
     * being saved. Returns the data.
     */
    fun settleCashShort(d: WalletData, goalId: String, accountId: String, amount: Cents, spent: Boolean, date: LocalDate, categoryId: String? = "other"): WalletData {
        val g = d.goals.firstOrNull { it.id == goalId } ?: return d
        val a = min(amount, heldIn(Ledger(d, date), g, accountId))
        if (a <= 0) return d
        if (!holdsMoney(g)) return Ops.putAside(d, accountId, -a, date)
        var out = Ops.addTx(d, Tx(0, TxKind.GOAL, -a, if (spent) INTERNAL else g.name, accountId, date, sourceId = g.id)).first
        if (spent) out = Ops.addTx(out, Tx(0, TxKind.OUT, a, g.name, accountId, date, categoryId = categoryId, sourceId = spendSource(g.id))).first
        return out
    }

    // ---------- money aside for a yearly bill (25 Dec pick 34A) ----------

    /** A bill worth spreading: it comes every 3 months or less often, and it isn't a savings plan or a move. */
    fun canSpread(r: Recurring): Boolean = !r.income && !r.isMove && r.stockId == null && !Life.isOver(r) &&
        (r.unit == RepeatUnit.YEAR || (r.unit == RepeatUnit.MONTH && r.every >= 3) || (r.unit == RepeatUnit.WEEK && r.every >= 12))

    fun ofBill(d: WalletData, billId: String): Goal? = d.goals.firstOrNull { it.billId == billId && !it.done }

    /** Starts putting money aside for the bill [r], beginning this month (as much as its account has free). */
    fun spreadBill(d: WalletData, billId: String, today: LocalDate): WalletData {
        val r = d.recurring.firstOrNull { it.id == billId }?.takeIf(::canSpread) ?: return d
        if (ofBill(d, billId) != null) return d
        val id = "g${d.nextId}"
        val g = Goal(id, r.name, Ledger(d, today).mainAmount(Life.on(r, r.nextDate)), Life.dates(r).firstOrNull(), color = r.color, billId = r.id)
        return fillBills(d.copy(nextId = d.nextId + 1, goals = d.goals + g), today)
    }

    /** Stops it: what is in it is free again. */
    fun stopSpread(d: WalletData, billId: String, today: LocalDate): WalletData = ofBill(d, billId)?.let { delete(d, it.id, today) } ?: d

    /** How much a month it needs from [today]'s month on, so the bill is covered on its day. */
    fun billPerMonth(d: WalletData, g: Goal, today: LocalDate): Cents {
        val r = d.recurring.firstOrNull { it.id == g.billId } ?: return 0
        val l = Ledger(d, today)
        val next = Life.dates(r).firstOrNull() ?: return 0
        val month = MonthKey.budget(d, today)
        val inIt = held(l, g) - (if (g.billMonth == month) min(g.billPut, held(l, g)) else 0)
        return spread(l.mainAmount(Life.on(r, next)) - inIt, today, next)
    }

    /** The same before it is switched on. */
    fun billPerMonth(l: Ledger, r: Recurring, today: LocalDate): Cents = Life.dates(r).firstOrNull()?.let { spread(l.mainAmount(Life.on(r, it)), today, it) } ?: 0

    private fun spread(left: Cents, today: LocalDate, due: LocalDate): Cents {
        val months = max(1L, ChronoUnit.MONTHS.between(YearMonth.from(today), YearMonth.from(due)))
        return if (left <= 0) 0 else (left + months - 1) / months
    }

    /** Every month's part for each bill, from its own account; what isn't free yet follows as soon as it is. */
    fun fillBills(d: WalletData, today: LocalDate): WalletData {
        var out = d
        for (g0 in d.goals.filter { it.billId != null && !it.done }) {
            val r = out.recurring.firstOrNull { it.id == g0.billId }
            // The bill is gone or has ended: it stays as a normal goal, so its money is yours to decide about.
            if (r == null || Life.isOver(r)) { out = out.change(g0.id) { it.copy(billId = null) }; continue }
            val next = Life.dates(r).firstOrNull() ?: continue
            val want = Ledger(out, today).mainAmount(Life.on(r, next))
            out = out.change(g0.id) { it.copy(targetCents = want, by = next, name = r.name) }
            val g = out.goals.first { it.id == g0.id }
            val month = MonthKey.budget(out, today)
            val put = if (g.billMonth == month) g.billPut else 0L
            val need = billPerMonth(out, g, today) - put
            if (need <= 0) continue
            val before = held(Ledger(out, today), g)
            out = putIn(out, g.id, need, r.accountId, today)
            val got = held(Ledger(out, today), out.goals.first { it.id == g.id }) - before
            if (got > 0) out = out.change(g.id) { it.copy(billMonth = month, billPut = put + got) }
        }
        return out
    }

    private fun WalletData.change(id: String, f: (Goal) -> Goal): WalletData = copy(goals = goals.map { if (it.id == id) f(it) else it })

    /** The bill [billId] was booked with [cents]: its money is free again and pays for it; saving for the next one starts anew. */
    fun payBill(d: WalletData, billId: String, cents: Cents, date: LocalDate): WalletData {
        val g = ofBill(d, billId) ?: return d
        return useUp(d, g.id, min(cents, held(Ledger(d, date), g)), date).change(g.id) { it.copy(billMonth = null, billPut = 0) }
    }

    /** Puts a goal under Done goals (or back). */
    fun finish(d: WalletData, goalId: String, done: Boolean = true): WalletData =
        d.copy(goals = d.goals.map { if (it.id == goalId) it.copy(done = done) else it })
}
