package app.simplewallet.core

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.min

/**
 * Goals. Nothing fills by itself: Put in fills a goal.
 * - Something to buy ([isBuy]) and Every month goals ([Goal.monthly]) hold their own money: Put in moves it out of
 *   an account (a GOAL entry), so it's in no balance and not in the total, only in the goal.
 *   A buy goal ends with [spend] (logged as spending, marked as from the goal). An Every month goal ends its month
 *   with [keep]: the money goes back into the keeping (saved part) of its account, and the goal asks only for
 *   the rest until the month ends ([shownTarget]). Money still in it when a month ends is kept by [monthEnd].
 * - Savings account goals ([isAccount]) follow that account's savings; Put in moves money there; [finish] puts a
 *   reached one under Done goals.
 * A goal never shows more than its target, and Put in can't go over it.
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
    fun keptThisMonth(l: Ledger, g: Goal): Cents = if (g.monthly && g.keptMonth == MonthKey.of(l.today)) g.keptCents else 0

    /** What the goal asks for now: an Every month goal only the rest after what was kept this month. */
    fun shownTarget(l: Ledger, g: Goal): Cents = if (g.monthly) max(0, g.targetCents - keptThisMonth(l, g)) else g.targetCents

    /** A savings account goal's account savings, in its own currency. */
    private fun accountSavings(l: Ledger, g: Goal): Cents {
        val id = g.accountId ?: return 0
        val a = l.account(id) ?: return 0
        if (l.curOf(a) == null) return l.savingsOf(id)
        val bal = l.nativeBalance(id)
        return when (a.savings) {
            SavingsMode.WHOLE -> max(0, bal)
            SavingsMode.PART -> max(0, min(l.nativeSavedPart(id), bal))
            SavingsMode.NONE -> 0
        }
    }

    /**
     * How far a goal is: the money in it (out of [shownTarget]), or the account's savings; never above the target.
     * An Every month goal whose month is already kept in full shows its whole target.
     */
    fun shown(l: Ledger, g: Goal): Cents = when {
        isAccount(g) -> min(accountSavings(l, g), g.targetCents)
        g.monthly && keptThisMonth(l, g) >= g.targetCents && g.targetCents > 0 -> g.targetCents
        else -> min(held(l, g), shownTarget(l, g))
    }

    /** What was saved towards a goal (an Every month goal: in it plus kept this month), capped at the target. */
    fun progress(l: Ledger, g: Goal): Cents = when {
        isAccount(g) -> min(accountSavings(l, g), g.targetCents)
        g.monthly -> min(held(l, g) + keptThisMonth(l, g), g.targetCents)
        else -> min(held(l, g), g.targetCents)
    }

    fun reached(l: Ledger, g: Goal): Boolean = g.targetCents > 0 && progress(l, g) >= g.targetCents

    /** An Every month goal whose month is kept in full: out of the list until the next month starts. */
    fun doneThisMonth(l: Ledger, g: Goal): Boolean = g.monthly && g.targetCents > 0 && keptThisMonth(l, g) >= g.targetCents

    /** How much Put in can still take. */
    fun room(l: Ledger, g: Goal): Cents = when {
        isAccount(g) -> max(0, g.targetCents - accountSavings(l, g))
        else -> max(0, shownTarget(l, g) - held(l, g))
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

    /** Accounts Put in can take money from: a goal holding money takes main-currency accounts, not cards. */
    fun sources(d: WalletData, g: Goal): List<Account> {
        // Not cash: its counted bills would no longer match.
        if (holdsMoney(g)) return d.accounts.filter { !it.archived && it.kind != AccountKind.CARD && it.kind != AccountKind.CASH && (it.currency == null || it.currency == d.settings.currency) }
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

    /** Deletes a goal; money in it goes back to the accounts it came from. */
    fun delete(d: WalletData, id: String, date: LocalDate = LocalDate.now()): WalletData {
        val g = d.goals.firstOrNull { it.id == id } ?: return d
        val out = if (holdsMoney(g)) giveBack(d, g, Long.MAX_VALUE, date, internal = false) else d
        return out.copy(goals = out.goals.filter { it.id != id })
    }

    /**
     * Put money into a goal, at most [room]. A buy or Every month goal takes it out of [fromId] (required).
     * A savings account goal moves it from [fromId] to its account (none = money already there is put aside
     * in an everyday account).
     */
    fun putIn(d: WalletData, goalId: String, amount: Cents, fromId: String?, date: LocalDate): WalletData {
        val g = d.goals.firstOrNull { it.id == goalId } ?: return d
        val a = min(amount, room(Ledger(d, date), g))
        if (a <= 0) return d
        if (holdsMoney(g)) {
            val from = fromId?.takeIf { id -> sources(d, g).any { it.id == id } } ?: return d
            return Ops.addTx(d, Tx(0, TxKind.GOAL, a, g.name, from, date, sourceId = g.id)).first
        }
        val linked = g.accountId ?: return d
        val acct = d.accounts.firstOrNull { it.id == linked } ?: return d
        var out = d
        if (fromId != null && fromId != linked) out = Ops.addTx(out, Ops.nativeTx(out, TxKind.MOVE, a, MOVED, linked, date).copy(accountId = fromId, toAccountId = linked, sourceId = g.id)).first
        if (acct.savings == SavingsMode.PART) out = Ops.putAside(out, linked, a, date)
        return out
    }

    /**
     * Takes money out of a goal. A buy or Every month goal gives it back to the accounts it came from (latest
     * first); a savings account goal's money goes to [toId] (none = stays in the account, no longer saved).
     */
    fun takeOut(d: WalletData, goalId: String, amount: Cents, toId: String?, date: LocalDate): WalletData {
        val g = d.goals.firstOrNull { it.id == goalId } ?: return d
        if (amount <= 0) return d
        if (holdsMoney(g)) return giveBack(d, g, amount, date, internal = false)
        val linked = g.accountId ?: return d
        val acct = d.accounts.firstOrNull { it.id == linked } ?: return d
        var out = d
        if (acct.savings == SavingsMode.PART) out = Ops.putAside(out, linked, -min(amount, Ops.asideRoom(out, linked).second), date)
        if (toId != null && toId != linked) out = Ops.addTx(out, Ops.nativeTx(out, TxKind.MOVE, amount, g.name, linked, date).copy(toAccountId = toId, sourceId = g.id)).first
        return out
    }

    /** Hands up to [amount] of a goal's money back to its accounts; returns the data. A pot's older share goes first. */
    private fun giveBack(d: WalletData, g: Goal, amount: Cents, date: LocalDate, internal: Boolean): WalletData {
        var left = amount
        var out = d
        if (isBuy(g) && g.potCents > 0) {
            val p = min(left, g.potCents)
            out = out.copy(goals = out.goals.map { if (it.id == g.id) it.copy(potCents = it.potCents - p) else it })
            left -= p
        }
        for ((acct, cents) in heldBy(out, g).entries.reversed()) {
            if (left <= 0) break
            val back = min(left, cents)
            out = Ops.addTx(out, Tx(0, TxKind.GOAL, -back, if (internal) INTERNAL else g.name, acct, date, sourceId = g.id)).first
            left -= back
        }
        return out
    }

    /**
     * Every month goal: moves all its money into keeping. Each part goes back to the account it came from, then
     * (when the goal names an account) on to that account, and is put aside there if it's an everyday account.
     * [forMonth] is the month it counts for (default: [date]'s); the goal then asks only for the rest that month.
     */
    fun keep(d: WalletData, goalId: String, date: LocalDate, forMonth: String = MonthKey.of(date)): WalletData {
        val g = d.goals.firstOrNull { it.id == goalId }?.takeIf { it.monthly } ?: return d
        val parts = heldBy(d, g)
        val total = parts.values.sum()
        if (total <= 0) return d
        var out = d
        val dest = g.accountId?.takeIf { id -> d.accounts.any { it.id == id && !it.archived } }
        for ((src, cents) in parts) {
            out = Ops.addTx(out, Tx(0, TxKind.GOAL, -cents, INTERNAL, src, date, sourceId = g.id)).first
            val to = dest ?: src
            if (to != src) out = Ops.addTx(out, Tx(0, TxKind.MOVE, cents, MOVED, src, date, toAccountId = to, sourceId = g.id)).first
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
        val start = YearMonth.from(today).atDay(1)
        var out = d
        val done = mutableListOf<Pair<Goal, Cents>>()
        for (g in d.goals.filter { it.monthly }) {
            val mine = out.txs.filter { it.kind == TxKind.GOAL && it.sourceId == g.id }
            val held = mine.sumOf { it.amountCents }
            if (held <= 0) continue
            val last = mine.filter { it.amountCents > 0 }.maxOfOrNull { it.date } ?: continue
            if (!last.isBefore(start)) continue
            out = keep(out, g.id, today, MonthKey.of(last))
            done += g to held
        }
        return out to done
    }

    /**
     * Buy goal: you bought it. The money is logged as spending (in [categoryId], marked as from the goal) from the
     * accounts it came from, and the goal moves to Done goals (its colour stays for the purchase's tag). A pot's
     * older share is spent from the account with most savings.
     */
    fun spend(d: WalletData, goalId: String, categoryId: String?, date: LocalDate): WalletData {
        val g = d.goals.firstOrNull { it.id == goalId }?.takeIf { isBuy(it) } ?: return d
        var out = d
        for ((src, cents) in heldBy(d, g)) {
            out = Ops.addTx(out, Tx(0, TxKind.GOAL, -cents, INTERNAL, src, date, sourceId = g.id)).first
            out = Ops.addTx(out, Tx(0, TxKind.OUT, cents, g.name, src, date, categoryId = categoryId, sourceId = spendSource(g.id))).first
        }
        if (g.potCents > 0) {
            val l = Ledger(out, date)
            val from = out.accounts.filter { it.kind != AccountKind.CARD && l.curOf(it) == null }.maxByOrNull { l.savingsOf(it.id) }
            if (from != null) out = Ops.addTx(out, Tx(0, TxKind.OUT, g.potCents, g.name, from.id, date, categoryId = categoryId, sourceId = spendSource(g.id))).first
        }
        return out.copy(goals = out.goals.map { if (it.id == g.id) it.copy(done = true, potCents = 0) else it })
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
        t.kind == TxKind.IN && t.id >= g.paySince && isIncome(d, t) && (g.payIncome == null || t.sourceId == g.payIncome)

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
        if (filled > 0) msgs += "payday|${goalsFilled.size}|$filled"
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

    /** Puts a goal under Done goals (or back). */
    fun finish(d: WalletData, goalId: String, done: Boolean = true): WalletData =
        d.copy(goals = d.goals.map { if (it.id == goalId) it.copy(done = done) else it })
}
