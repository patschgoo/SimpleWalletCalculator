package app.simplewallet.core

import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min

/** What kind of thing in the data looks off (see [Health.check]). */
enum class HealthKind {
    /** More is set aside in an account (goals and the plain part) than the account has, so its free money is below 0. */
    OVER_SET_ASIDE,
    /** Money is still set aside for a goal that was deleted. */
    LOST_GOAL_MONEY,
    /** Cash: the last count and the balance (or the set-aside part) differ although nothing was entered since. */
    CASH_COUNT,
    /** Someone owes you their part of a shared payment, but that payment was deleted. */
    OWED_ORPHAN
}

/**
 * One thing that looks off. [cents] is the amount the repair moves (main currency; cash: the counted amount in the
 * account's own currency); [other] the amount the app has now (cash only). [name] is the account's name, or for [HealthKind.OWED_ORPHAN] the
 * person's, with [note] the payment it came from.
 */
data class HealthIssue(
    val kind: HealthKind,
    val accountId: String? = null,
    val owedId: String? = null,
    val cents: Cents = 0,
    val other: Cents = 0,
    val name: String = "",
    val note: String = "",
    /** [HealthKind.CASH_COUNT]: only the set-aside part differs from the counted savings (the balance matches). */
    val savedOnly: Boolean = false
) {
    /** Stays the same while the problem does; a changed amount counts as a new problem ("Not now" is per key). */
    val key: String get() = "${kind.name}:${accountId ?: owedId}:$cents:$other"
}

/**
 * "Check my data": looks for states the money can't really be in (left by older bugs or older app versions),
 * and repairs each one on request. Nothing is changed by [check]; [repair] is one plain change (Undo in the app).
 */
object Health {
    /** Everything that looks off, accounts in their order, then money owed. */
    fun check(d: WalletData, today: LocalDate, l: Ledger = Ledger(d, today)): List<HealthIssue> {
        val out = ArrayList<HealthIssue>()
        for (a in d.accounts) {
            if (a.kind == AccountKind.CARD) continue
            // Goal money of deleted goals, still set aside here.
            val lost = lostSlices(d, l, a.id).values.sum()
            if (lost > 0) out += HealthIssue(HealthKind.LOST_GOAL_MONEY, a.id, cents = lost, name = a.name)
            val over = overSetAside(l, a)
            // Shown once: when releasing the lost money already fixes it, that one is enough.
            if (over > lost) out += HealthIssue(HealthKind.OVER_SET_ASIDE, a.id, cents = over, name = a.name)
            cashIssue(d, l, a)?.let { out += it }
        }
        for (o in d.owed) {
            if (o.done || !o.lent || o.note.isBlank()) continue
            // A normal lend has its LEND entry; a share of a payment has none, only the payment on its day.
            if (d.txs.any { it.sourceId == o.id }) continue
            // The payment is found by its id; older ones by name, also after its day or account was changed.
            val paid = if (o.txId != null) d.txs.any { it.id == o.txId } else d.txs.any { t ->
                (t.kind == TxKind.BILL || t.kind == TxKind.OUT) && kotlin.math.abs(t.date.toEpochDay() - o.since.toEpochDay()) <= 20 &&
                    (t.title == o.note || d.recurring.any { r -> r.id == t.sourceId && r.name == o.note })
            }
            if (!paid) out += HealthIssue(HealthKind.OWED_ORPHAN, owedId = o.id, cents = o.amountCents, name = o.name, note = o.note)
        }
        return out
    }

    /** Goal money set aside in [accountId] for goals that no longer exist: goal id -> amount (main currency). */
    private fun lostSlices(d: WalletData, l: Ledger, accountId: String): Map<String, Cents> {
        val ids = d.goals.map { it.id }.toSet()
        return l.booked.filter { it.kind == TxKind.GOAL && it.accountId == accountId && it.sourceId != null && it.sourceId !in ids }
            .groupBy { it.sourceId!! }.mapValues { (_, ts) -> ts.sumOf { it.amountCents } }.filterValues { it > 0 }
    }

    /** How much more is set aside in [a] than it has (0 if all is well). A depot counts only its cash. */
    private fun overSetAside(l: Ledger, a: Account): Cents {
        val inGoals = l.goalIn(a.id)
        val has = max(0, if (a.kind == AccountKind.DEPOT) l.cashBalance(a.id) else l.balance(a.id))
        val plain = if (a.savings == SavingsMode.PART && a.kind != AccountKind.DEPOT) max(0, min(l.savedPart(a.id), l.balance(a.id))) else 0
        return max(0, plain + inGoals - has)
    }

    private val MOVES_MONEY = setOf(TxKind.OUT, TxKind.IN, TxKind.MOVE, TxKind.LEND, TxKind.REPAY, TxKind.BILL)

    /**
     * Cash whose count no longer matches although nothing touched it since the count. Spending after a count is
     * normal (the count is just older), so any entry that moves money in or out of it on or after the count day
     * means "nothing to say"; so does a later correction.
     */
    private fun cashIssue(d: WalletData, l: Ledger, a: Account): HealthIssue? {
        if (a.kind != AccountKind.CASH || !a.cashCounted) return null
        val on = a.cashCountedOn ?: return null
        val touched = l.booked.any { t ->
            (t.accountId == a.id || t.toAccountId == a.id) && when {
                t.kind == TxKind.ADJ -> t.date.isAfter(on)
                t.kind in MOVES_MONEY -> !t.date.isBefore(on) && t.title != "Cash spent" && t.title != "Cash received"
                else -> false
            }
        }
        if (touched) return null
        val counted = Cash.counted(a)
        val balance = l.nativeBalance(a.id)
        if (counted != balance) return HealthIssue(HealthKind.CASH_COUNT, a.id, cents = counted, other = balance, name = a.name)
        if (a.savings == SavingsMode.PART) {
            val saved = Cash.total(a.cashSaved)
            // Goal money kept in this cash lies in the Set aside pocket too ([Cash.setCounts]).
            val part = l.nativeSavedPart(a.id) + l.nativeGoalIn(a.id)
            if (saved != part) return HealthIssue(HealthKind.CASH_COUNT, a.id, cents = saved, other = part, name = a.name, savedOnly = true)
        }
        return null
    }

    /** "Not now" on Home: these problems are not shown there again (a new or changed one is). */
    fun quiet(issues: List<HealthIssue>, ignored: Set<String>): List<HealthIssue> = issues.filter { it.key !in ignored }

    /**
     * The one-tap repair for [issue], as one change of the data:
     * - set aside too much: releases goal money in that account (latest first), then the plain set-aside part;
     * - money of a deleted goal: released in that account;
     * - cash: the balance and set-aside part follow the last count;
     * - a share of a deleted payment: the "owes you" item goes.
     * Does nothing when the problem is already gone.
     */
    fun repair(d: WalletData, issue: HealthIssue, today: LocalDate): WalletData {
        if (check(d, today).none { it.kind == issue.kind && it.accountId == issue.accountId && it.owedId == issue.owedId }) return d
        val l = Ledger(d, today)
        return when (issue.kind) {
            HealthKind.LOST_GOAL_MONEY -> {
                var out = d
                for ((goalId, cents) in lostSlices(d, l, issue.accountId!!)) {
                    out = Ops.addTx(out, Tx(0, TxKind.GOAL, -cents, Goals.INTERNAL, issue.accountId, today, sourceId = goalId)).first
                }
                out
            }
            HealthKind.OVER_SET_ASIDE -> {
                val a = l.account(issue.accountId) ?: return d
                var left = overSetAside(l, a)
                var out = d
                // Goal slices in this account: money of deleted goals first, then the one filled last.
                val ids = d.goals.map { it.id }.toSet()
                val slices = l.booked.filter { it.kind == TxKind.GOAL && it.accountId == a.id && it.sourceId != null }.groupBy { it.sourceId!! }
                    .map { (g, ts) -> Triple(g, ts.sumOf { it.amountCents }, ts.maxOf { it.id }) }.filter { it.second > 0 }
                    .sortedWith(compareBy<Triple<String, Cents, Long>>({ it.first in ids }, { -it.third }))
                for ((goalId, cents, _) in slices) {
                    if (left <= 0) break
                    val back = min(left, cents)
                    val title = d.goals.firstOrNull { it.id == goalId }?.name ?: Goals.INTERNAL
                    out = Ops.addTx(out, Tx(0, TxKind.GOAL, -back, title, a.id, today, sourceId = goalId)).first
                    left -= back
                }
                if (left > 0 && a.savings == SavingsMode.PART && a.kind != AccountKind.DEPOT) {
                    val plain = min(left, max(0, min(l.savedPart(a.id), l.balance(a.id))))
                    if (plain > 0) out = Ops.putAside(out, a.id, -l.fromMain(plain, l.curOf(a)), today)
                }
                out
            }
            HealthKind.CASH_COUNT -> {
                val a = d.accounts.firstOrNull { it.id == issue.accountId } ?: return d
                Cash.setCounts(d, a.id, a.cashSpend, a.cashSaved, today)
            }
            HealthKind.OWED_ORPHAN -> Ops.deleteOwed(d, issue.owedId!!)
        }
    }
}
