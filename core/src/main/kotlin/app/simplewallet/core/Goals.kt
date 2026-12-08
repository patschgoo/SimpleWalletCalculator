package app.simplewallet.core

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.min

/** Savings goals: a pot of your savings, or following an account. */
object Goals {
    /**
     * The currency a goal counts in: a goal following an account kept in another currency (e.g. yen cash)
     * counts, targets and fills in that currency; everything else in the main currency (null).
     */
    fun currencyOf(l: Ledger, g: Goal): String? = g.accountId?.let { l.curOf(l.account(it)) }

    /** How far a goal is, in [currencyOf]: the pot, or the linked account's savings (0 if that account is gone). */
    fun progress(l: Ledger, g: Goal): Cents {
        if (g.monthly && g.accountId != null) return max(grownThisMonth(l, g.accountId), protectedThisMonth(l, g))
        if (g.monthly) return max(0, l.monthStats(YearMonth.from(l.today)).savedCents)
        val id = g.accountId ?: return potCovered(l, g)
        val a = l.account(id) ?: return 0
        if (l.curOf(a) == null) return l.savingsOf(id)
        val bal = l.nativeBalance(id)
        return when (a.savings) {
            SavingsMode.WHOLE -> max(0, bal)
            SavingsMode.PART -> max(0, min(l.nativeSavedPart(id), bal))
            SavingsMode.NONE -> 0
        }
    }

    /** How much an account grew this month, in its own currency (0 when it shrank). */
    fun grownThisMonth(l: Ledger, accountId: String): Cents {
        val a = l.account(accountId) ?: return 0
        val start = YearMonth.from(l.today).atDay(1).minusDays(1)
        val before = a.openingCents + l.data.txs.filter { !it.date.isAfter(start) }.sumOf { l.nativeEffect(it, accountId) }
        return max(0, l.nativeCash(accountId) - before)
    }

    /** What a protecting goal already set aside this month. */
    fun protectedThisMonth(l: Ledger, g: Goal): Cents {
        val m = YearMonth.from(l.today)
        return l.booked.filter { it.kind == TxKind.SAVE && it.sourceId == g.id && it.date.year == m.year && it.date.monthValue == m.monthValue }.sumOf { it.amountCents }
    }

    /** True when the goal can protect: monthly, on an everyday + savings account. */
    fun canProtect(d: WalletData, accountId: String?): Boolean =
        d.accounts.firstOrNull { it.id == accountId }?.let { it.savings == SavingsMode.PART && it.kind != AccountKind.CARD && it.kind != AccountKind.DEPOT } == true

    /**
     * Monthly goals with "protect" that were reached this month set their target aside in their account (once a month),
     * so the money saved no longer counts as spendable. Returns the new data and what was set aside (goal, amount).
     */
    fun protectReached(d: WalletData, today: LocalDate): Pair<WalletData, List<Pair<Goal, Cents>>> {
        var out = d
        val done = mutableListOf<Pair<Goal, Cents>>()
        for (g in d.goals) {
            val id = g.accountId ?: continue
            if (!g.monthly || !g.protect || g.targetCents <= 0 || !canProtect(out, id)) continue
            val l = Ledger(out, today)
            // Once a month: a set-aside the user deleted again stays deleted.
            if (g.protectedMonth == MonthKey.of(today) || protectedThisMonth(l, g) > 0) continue
            if (grownThisMonth(l, id) < g.targetCents) continue
            val bal = l.nativeBalance(id)
            val amount = min(g.targetCents, max(0, bal - max(0, min(l.nativeSavedPart(id), bal))))
            if (amount <= 0) continue
            out = Ops.addTx(out, Ops.nativeTx(out, TxKind.SAVE, amount, g.name, id, today).copy(sourceId = g.id)).first
            out = out.copy(goals = out.goals.map { if (it.id == g.id) it.copy(protectedMonth = MonthKey.of(today)) else it })
            done += g to amount
        }
        return out to done
    }

    /**
     * What of a pot is still backed by real savings. Pots are covered in their order; when savings were spent
     * below what the pots hold, the later ones show less (the stored pot stays, so it comes back with new savings).
     */
    fun potCovered(l: Ledger, g: Goal): Cents {
        var left = max(0, l.savingsTotal)
        for (p in l.data.goals.filter { it.accountId == null && !it.monthly }) {
            val v = min(p.potCents, left)
            if (p.id == g.id) return v
            left -= v
        }
        return min(g.potCents, left)
    }

    /** How much of a pot is no longer there because the savings were spent (0 when fully covered). */
    fun potShort(l: Ledger, g: Goal): Cents = if (g.accountId != null || g.monthly) 0 else max(0, g.potCents - potCovered(l, g))

    /** Savings not given to any pot yet: what Put in can still use for pots. */
    fun potRoom(l: Ledger): Cents = max(0, l.savingsTotal - l.data.goals.filter { it.accountId == null && !it.monthly }.sumOf { it.potCents })

    /** About how much a month is needed to reach the goal by its date; null without a date or when reached. */
    fun perMonth(l: Ledger, g: Goal, today: LocalDate = l.today): Cents? {
        if (g.monthly) return null
        val by = g.by ?: return null
        val left = g.targetCents - progress(l, g)
        if (left <= 0) return null
        val months = max(1L, ChronoUnit.MONTHS.between(YearMonth.from(today), YearMonth.from(by)))
        return (left + months - 1) / months
    }

    fun add(d: WalletData, name: String, target: Cents, by: LocalDate?, accountId: String?, color: Long, monthly: Boolean = false, protect: Boolean = false): WalletData {
        val id = "g${d.nextId}"
        return d.copy(nextId = d.nextId + 1, goals = d.goals + Goal(id, name.trim(), max(0, target), if (monthly) null else by, accountId, 0, color, monthly, monthly && protect && canProtect(d, accountId)))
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

    fun update(d: WalletData, g: Goal): WalletData = d.copy(goals = d.goals.map { if (it.id == g.id) g.copy(potCents = if (g.accountId != null) 0 else g.potCents) else it })

    fun delete(d: WalletData, id: String): WalletData = d.copy(goals = d.goals.filter { it.id != id })

    /** Linked goals can be filled from these accounts: same currency as the goal's account, not a card. */
    fun sources(d: WalletData, g: Goal): List<Account> {
        val target = d.accounts.firstOrNull { it.id == g.accountId } ?: return emptyList()
        return d.accounts.filter { it.id != target.id && it.kind != AccountKind.CARD && it.currency == target.currency }
    }

    /**
     * Put money into a goal. Pot: up to [potRoom] of your savings is set aside for it (nothing moves).
     * Linked: moves [amount] (in [currencyOf]) from [fromId] to the goal's account (none = money already there),
     * and in an everyday account also puts it aside as saved.
     */
    fun putIn(d: WalletData, goalId: String, amount: Cents, fromId: String?, date: LocalDate): WalletData {
        val g = d.goals.firstOrNull { it.id == goalId } ?: return d
        if (amount <= 0) return d
        val linked = g.accountId
        if (linked == null) {
            val add = min(amount, potRoom(Ledger(d, date)))
            return d.copy(goals = d.goals.map { if (it.id == goalId) it.copy(potCents = it.potCents + add) else it })
        }
        val acct = d.accounts.firstOrNull { it.id == linked } ?: return d
        var out = d
        if (fromId != null && fromId != linked) out = Ops.addTx(out, Ops.nativeTx(out, TxKind.MOVE, amount, g.name, linked, date).copy(accountId = fromId, toAccountId = linked, sourceId = g.id)).first
        if (acct.savings == SavingsMode.PART) out = Ops.putAside(out, linked, amount, date)
        return out
    }

    /** The reverse of [putIn]; a linked goal's money goes to [toId] (none = stays in the account, no longer saved). */
    fun takeOut(d: WalletData, goalId: String, amount: Cents, toId: String?, date: LocalDate): WalletData {
        val g = d.goals.firstOrNull { it.id == goalId } ?: return d
        if (amount <= 0) return d
        val linked = g.accountId
        if (linked == null) return d.copy(goals = d.goals.map { if (it.id == goalId) it.copy(potCents = max(0, it.potCents - amount)) else it })
        val acct = d.accounts.firstOrNull { it.id == linked } ?: return d
        var out = d
        if (acct.savings == SavingsMode.PART) out = Ops.putAside(out, linked, -min(amount, Ops.asideRoom(out, linked).second), date)
        if (toId != null && toId != linked) out = Ops.addTx(out, Ops.nativeTx(out, TxKind.MOVE, amount, g.name, linked, date).copy(toAccountId = toId, sourceId = g.id)).first
        return out
    }
}
