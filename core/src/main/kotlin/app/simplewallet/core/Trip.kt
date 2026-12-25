package app.simplewallet.core

import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min

/**
 * Which set-aside money a trip uses (decision 12 A). Starting a trip lists the set-aside money: each goal with
 * money and "Set aside, not in a goal". What you tick counts as spendable while you travel and becomes the trip
 * budget; the rest stays protected. When the trip ends, its spending comes out of the ticked money (goal money
 * first), so free money is where it was before the trip.
 * Trips started before this choice ([Settings.tripUses] null) keep the old rule: all savings, no goal money.
 */
object Trip {
    /** On the trip's last day and after it: Home asks whether you're back (25 Dec pick 77 A). */
    fun asksBack(d: WalletData, today: LocalDate): Boolean = d.settings.travelMode && d.settings.tripUntil?.let { !today.isBefore(it) } == true

    /** What the ending trip leaves behind; null when nothing was spent. */
    private fun record(d: WalletData, today: LocalDate): PastTrip? {
        val s = d.settings
        val from = s.travelStartDate?.takeIf { s.travelMode } ?: return null
        val l = Ledger(d, today)
        if (l.tripSpent <= 0) return null
        // Ended days later: the trip went until its last day, unless something was bought after it.
        val to = s.tripUntil?.takeIf { it.isBefore(today) && !it.isBefore(from) }?.let { maxOf(it, l.tripLastDay() ?: it) } ?: today
        val name = s.tripName.ifBlank { used(l).mapNotNull { it.goal }.singleOrNull()?.name ?: "" }
        return PastTrip("t${d.nextId}", name, from, maxOf(from, to), l.tripSpent, l.tripParts())
    }

    fun rename(d: WalletData, id: String, name: String): WalletData = d.copy(trips = d.trips.map { if (it.id == id) it.copy(name = name.trim()) else it })

    fun delete(d: WalletData, id: String): WalletData = d.copy(trips = d.trips.filter { it.id != id })

    /** Key of "Set aside, not in a goal". A goal's key is "goal:<id>". */
    const val PLAIN = "plain"

    fun goalKey(goalId: String) = "goal:$goalId"

    /**
     * One kind of set-aside money: a goal ([goal]) or the money set aside outside goals ([goal] null), with how
     * much it is (main currency) and which accounts it is in.
     */
    data class Source(val key: String, val goal: Goal?, val cents: Cents, val accountIds: List<String>)

    /** Words that make a goal look like money for a trip: such goals are ticked when a trip starts. */
    private val TRIP_WORDS = listOf("trip", "travel", "holiday", "vacation", "journey", "reise", "urlaub", "ferien")

    /** Set-aside money in an account outside goals (main currency): a savings account's money not in a goal, or an everyday account's set-aside part. */
    fun plainIn(l: Ledger, a: Account): Cents = when {
        a.kind == AccountKind.CARD || a.kind == AccountKind.DEPOT || a.notMine -> 0
        a.savings == SavingsMode.WHOLE -> max(0, l.balance(a.id) - l.goalIn(a.id))
        a.savings == SavingsMode.PART -> max(0, min(l.savedPart(a.id), l.balance(a.id)))
        else -> 0
    }

    /**
     * The set-aside money a trip can use, in the order shown: each open goal with money (a goal holding its own
     * slice, or a savings account goal with its account's set-aside money), then "Set aside, not in a goal".
     */
    fun sources(l: Ledger): List<Source> {
        val d = l.data
        val out = mutableListOf<Source>()
        val claimed = mutableSetOf<String>()
        for (g in d.goals.filter { !it.done }) {
            if (Goals.holdsMoney(g)) {
                val by = Goals.heldBy(d, g)
                val c = by.values.sum()
                if (c > 0) out += Source(goalKey(g.id), g, c, by.keys.toList())
            } else {
                val a = l.account(g.accountId) ?: continue
                // Two savings account goals on one account share its money: the first one shows it.
                if (!claimed.add(a.id)) continue
                val c = plainIn(l, a)
                if (c > 0) out += Source(goalKey(g.id), g, c, listOf(a.id))
            }
        }
        val rest = d.accounts.filter { it.id !in claimed }.map { it to plainIn(l, it) }.filter { it.second > 0 }
        if (rest.isNotEmpty()) out += Source(PLAIN, null, rest.sumOf { it.second }, rest.map { it.first.id })
        return out
    }

    /** Ticked when the start dialog opens: goals named like a trip ("Japan trip", "Urlaub"). Everything else stays protected. */
    fun defaultOn(s: Source): Boolean {
        val n = s.goal?.takeIf { Goals.holdsMoney(it) }?.name?.lowercase() ?: return false
        return TRIP_WORDS.any { it in n }
    }

    /** The trip budget the ticked money makes (main currency). */
    fun budgetFor(l: Ledger, keys: Set<String>): Cents = sources(l).filter { it.key in keys }.sumOf { it.cents }

    /**
     * Starts a trip that uses the set-aside money in [keys]. Trip spending starts at 0. When the ticked money is
     * more than 0 it becomes the trip budget (in the trip currency) and the trip budget switch turns on.
     */
    fun start(d: WalletData, keys: Set<String>, today: LocalDate, until: LocalDate? = null, name: String = ""): WalletData {
        val l = Ledger(d, today)
        val picked = sources(l).filter { it.key in keys }
        val sum = picked.sumOf { it.cents }
        val on = Ops.setTravel(d, true, today).first
        val s = on.settings.copy(tripUntil = until?.takeIf { !it.isBefore(today) }, tripName = name.trim())
        return on.copy(settings = if (sum > 0) s.copy(tripUses = picked.map { it.key }, travelBudgetCents = l.fromMain(sum, l.tripCur), tripBudgetOn = true)
            else s.copy(tripUses = picked.map { it.key }))
    }

    /** The money in travel mode with picked set-aside money: free money everywhere, plus what the trip uses. */
    fun spendable(l: Ledger, keys: Collection<String>): Cents {
        val base = l.mine.sumOf { a ->
            when (a.kind) {
                AccountKind.CARD -> l.balance(a.id)
                AccountKind.DEPOT -> l.cashBalance(a.id) - l.goalIn(a.id)
                else -> l.balance(a.id) - l.goalIn(a.id) - plainIn(l, a)
            }
        }
        return base + sources(l).filter { it.key in keys }.sumOf { it.cents }
    }

    /** The goals and money the running trip uses, by name ("Japan trip", or null for set-aside money not in a goal). */
    fun used(l: Ledger): List<Source> {
        val keys = l.data.settings.tripUses ?: return emptyList()
        return sources(l).filter { it.key in keys }
    }

    /**
     * Ends the trip. Its spending comes out of the money it used, in the order shown: goal money first, then
     * set-aside parts of everyday accounts (a savings account's money stays where it is: move it yourself).
     * Returns the data and how much of the trip's spending came out of set-aside money.
     * A trip from before the choice ends as it used to ([Ops.setTravel]).
     */
    fun end(d: WalletData, today: LocalDate): Pair<WalletData, Cents> {
        // Every trip is kept (25 Dec pick 78 A).
        val past = record(d, today)
        val (out, used) = close(d, today)
        val clean = out.copy(settings = out.settings.copy(tripUntil = null, tripName = ""))
        if (past == null) return clean to used
        return clean.copy(trips = listOf(past.copy(id = "t${clean.nextId}")) + clean.trips, nextId = clean.nextId + 1) to used
    }

    private fun close(d: WalletData, today: LocalDate): Pair<WalletData, Cents> {
        if (d.settings.tripUses == null || !d.settings.travelMode) return Ops.setTravel(d, false, today)
        val l = Ledger(d, today)
        var left = l.tripSpent
        var out = d
        for (s in used(l)) {
            if (left <= 0) break
            val g = s.goal
            if (g != null && Goals.holdsMoney(g)) {
                val take = min(left, s.cents)
                out = Goals.useUp(out, g.id, take, today)
                left -= take
            } else {
                for (id in s.accountIds) {
                    if (left <= 0) break
                    val a = l.account(id) ?: continue
                    if (a.savings != SavingsMode.PART || a.kind == AccountKind.DEPOT || l.curOf(a) != null) continue
                    val take = min(left, plainIn(Ledger(out, today), a))
                    if (take <= 0) continue
                    out = Ops.putAside(out, id, -take, today)
                    left -= take
                }
            }
        }
        val used = l.tripSpent - left
        return out.copy(settings = out.settings.copy(travelMode = false, tripUses = null)) to used
    }
}

/** A trip that is over (25 Dec pick 78 A): its days and what it cost, by category ([parts]: category id to money). */
data class PastTrip(val id: String, val name: String, val from: LocalDate, val to: LocalDate, val cents: Cents, val parts: List<Pair<String, Cents>>) {
    val days: Int get() = (java.time.temporal.ChronoUnit.DAYS.between(from, to) + 1).toInt().coerceAtLeast(1)
    val perDay: Cents get() = cents / days
}
