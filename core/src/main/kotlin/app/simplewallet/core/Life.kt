package app.simplewallet.core

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * How long a recurring payment or income runs (22 Dec picks): an end after a month you choose, a pause that can
 * start later or stay open until you restart it, and restarting one that has ended. An ended one stays in
 * [WalletData.recurring] (so its history keeps its name and shares) but is never due again.
 *
 * [dates] is the one rule for "when is it due next": everything that looks ahead goes through it.
 */
object Life {
    /** Days before the last payment that Home and the reminder speak up. */
    const val HEADS_UP_DAYS = 14L

    /** Its last payment is behind it. */
    fun isOver(r: Recurring): Boolean = r.endDate != null && r.nextDate.isAfter(r.endDate)

    /** Paused with no restart date, and the pause has reached its next payment. */
    fun isOpenPause(r: Recurring): Boolean = r.pausedNext != null && r.pauseFrom != null && r.pauseUntil == null

    fun isPaused(r: Recurring, today: LocalDate): Boolean = !isOver(r) && r.pausedNext != null &&
        (r.pauseFrom == null || !r.pauseFrom.isAfter(today)) && (isOpenPause(r) || r.nextDate.isAfter(today))

    /** A pause you planned that hasn't begun yet: the day it starts. */
    fun plannedPause(r: Recurring, today: LocalDate): LocalDate? = r.pauseFrom?.takeIf { !isOver(r) && it.isAfter(today) }

    /** Every day it is still due, from its next date on: stops at the end, leaves out a pause. */
    fun dates(r: Recurring): Sequence<LocalDate> = sequence {
        if (isOpenPause(r)) return@sequence
        // A pause that already moved the next date on (pausedNext set) needs no more skipping.
        val from = r.pauseFrom.takeIf { r.pausedNext == null }
        var x = r.nextDate
        var n = 0
        while (n++ < 10_000) {
            if (r.endDate != null && x.isAfter(r.endDate)) return@sequence
            if (from != null && !x.isBefore(from)) {
                val until = r.pauseUntil ?: return@sequence
                if (x.isBefore(until)) { x = Recur.after(r, x); continue }
            }
            yield(x)
            x = Recur.after(r, x)
        }
    }

    /** The last payment, when an end is set and one is still to come. */
    fun last(r: Recurring): LocalDate? = if (r.endDate == null) null else dates(r).lastOrNull()

    /** [r] without any pause (its next date is left alone). */
    fun noPause(r: Recurring): Recurring = r.copy(pausedNext = null, pauseFrom = null, pauseUntil = null)

    /** Once the next date falls into the planned pause, moves it to the first one after it (an open pause keeps it). */
    fun settle(r: Recurring): Recurring {
        val from = r.pauseFrom ?: return r
        if (r.pausedNext != null || r.nextDate.isBefore(from)) return r
        return r.copy(nextDate = r.pauseUntil?.let { firstFrom(r, r.nextDate, it) } ?: r.nextDate, pausedNext = r.nextDate)
    }

    /** [r] as it is on [day]: the new amount once it is due (25 Dec pick 28B). */
    fun on(r: Recurring, day: LocalDate): Recurring = if (r.laterFrom == null || day.isBefore(r.laterFrom)) r else r.copy(amountCents = r.laterCents, laterFrom = null, laterCents = 0)

    /** "New amount later": [cents] from [month]'s first day on (null = no change planned). */
    fun setLater(d: WalletData, id: String, month: YearMonth?, cents: Cents): WalletData =
        d.change(id) { if (month == null || cents <= 0) it.copy(laterFrom = null, laterCents = 0) else it.copy(laterFrom = month.atDay(1), laterCents = cents) }

    /** Still free today (a trial, 25 Dec pick 33A). */
    fun isFree(r: Recurring, today: LocalDate): Boolean = r.freeUntil != null && !today.isAfter(r.freeUntil) && !isOver(r)

    /** Trials that start to cost within [TRIAL_DAYS]: the reminder asks whether to keep them. */
    const val TRIAL_DAYS = 3L
    fun trialsEnding(d: WalletData, today: LocalDate): List<Recurring> = d.recurring.filter { r ->
        isFree(r, today) && !isPaused(r, today) && ChronoUnit.DAYS.between(today, r.freeUntil!!.plusDays(1)) <= TRIAL_DAYS
    }

    /** [r] after its payment of [day] was booked: the next date, and a pause that is over is forgotten. */
    fun booked(r: Recurring, day: LocalDate): Recurring {
        val done = r.pausedNext != null || (r.pauseUntil != null && !day.isBefore(r.pauseUntil))
        val next = Recur.after(r, day)
        // The new amount becomes the amount once it is next.
        return settle(on((if (done) noPause(r) else r).copy(nextDate = next), next))
    }

    private fun firstFrom(r: Recurring, start: LocalDate, day: LocalDate): LocalDate {
        var x = start
        var guard = 0
        while (x.isBefore(day) && guard++ < 10_000) x = Recur.after(r, x)
        return x
    }

    private fun WalletData.change(id: String, f: (Recurring) -> Recurring): WalletData =
        copy(recurring = recurring.map { if (it.id == id) f(it) else it })

    // ---------- pause ----------

    /** [r] paused from [from] for [months] (null = until you restart it). Replaces a pause it already had. */
    fun paused(r: Recurring, from: LocalDate, months: Int?, today: LocalDate): Recurring {
        val next = r.pausedNext ?: r.nextDate
        // Paused now while one still waits for "Ask me first": that one falls into the pause too.
        val start = if (from.isAfter(today)) from else minOf(from, next)
        return settle(noPause(r).copy(nextDate = next, pauseFrom = start, pauseUntil = months?.let { from.plusMonths(it.toLong()) }))
    }

    fun pause(d: WalletData, id: String, from: LocalDate, months: Int?, today: LocalDate): WalletData = d.change(id) { paused(it, from, months, today) }

    /** Ends a pause (or drops a planned one): it goes on with its first date from [today] on. */
    fun resume(d: WalletData, id: String, today: LocalDate): WalletData = d.change(id) { r ->
        noPause(r).copy(nextDate = r.pausedNext?.let { firstFrom(r, it, today) } ?: r.nextDate)
    }

    // ---------- end and restart ----------

    /** The last month it runs in (null = no end). */
    fun setEnd(d: WalletData, id: String, month: YearMonth?): WalletData =
        d.change(id) { it.copy(endDate = month?.atEndOfMonth(), endSeen = null) }

    /** Ends it now: nothing more is booked, also not one still waiting for "Ask me first". */
    fun endNow(d: WalletData, id: String, today: LocalDate): WalletData = d.change(id) { r ->
        val before = minOf(today, r.nextDate).minusDays(1)
        noPause(r).copy(endDate = before, askAgain = null)
    }

    /** Starts an ended one again on [first] (a day already past: the next one from today on). */
    fun restart(d: WalletData, id: String, first: LocalDate, today: LocalDate): WalletData = Ops.processRecurring(d.change(id) { r ->
        val fresh = noPause(r).copy(startDate = first, nextDate = first, endDate = null, endSeen = null, askAgain = null)
        fresh.copy(nextDate = firstFrom(fresh, first, today))
    }, today)

    /** What follows an ending one starts on this day: the first date after its last payment, never before today. */
    fun nextStart(r: Recurring, today: LocalDate): LocalDate {
        val after = last(r)?.let { Recur.after(r, it) } ?: r.nextDate
        return firstFrom(r, after, today)
    }

    /**
     * Goal amounts typed for a new income that follows another one wait in [Recurring.takeGoals], so the old salary
     * keeps filling the goals up to its last one. They move over once the old one has ended (or is gone);
     * [Goals.automatic] does it after the old one's last filling, and goes on with the new one's.
     */
    fun handOver(d: WalletData): WalletData {
        var out = d
        for (r in d.recurring) {
            if (r.takeGoals.isEmpty()) continue
            val old = d.recurring.firstOrNull { it.id == r.follows }
            if (old != null && !isOver(old)) continue
            // paySince stays, so nothing the goal already got is counted twice.
            out = out.copy(goals = out.goals.map { g ->
                val cents = r.takeGoals[g.id]
                if (cents == null || g.done) g
                else g.copy(payCents = cents, payIncome = r.id.takeIf { cents > 0 }, payFrom = g.payFrom.takeIf { cents > 0 }, paySince = if (g.paySince == 0L) 1L else g.paySince)
            }).change(r.id) { it.copy(takeGoals = emptyMap()) }
        }
        return out
    }

    // ---------- heads-up ----------

    data class Ending(val rec: Recurring, val last: LocalDate)

    /** Those whose last payment comes within [HEADS_UP_DAYS], soonest first. */
    fun endingSoon(d: WalletData, today: LocalDate): List<Ending> = d.recurring
        .filter { it.endDate != null && !isOver(it) && !isPaused(it, today) }
        .mapNotNull { r -> last(r)?.takeIf { ChronoUnit.DAYS.between(today, it) in 0..HEADS_UP_DAYS }?.let { Ending(r, it) } }
        .sortedBy { it.last }

    /** The ones Home still shows: not put away with OK for this end date. */
    fun headsUp(d: WalletData, today: LocalDate): List<Ending> = endingSoon(d, today).filter { it.rec.endSeen != it.rec.endDate }

    fun seen(d: WalletData, id: String): WalletData = d.change(id) { it.copy(endSeen = it.endDate) }

    /** What goes into goals each time [r] arrives. */
    fun goalsFrom(d: WalletData, r: Recurring): Cents = if (!r.income) 0L else d.goals.filter { !it.done && it.payIncome == r.id }.sumOf { it.payCents }

    // ---------- totals ----------

    /** Counts in "per month" today: not ended, not paused, and one that follows another only from its first month. */
    fun counts(r: Recurring, today: LocalDate): Boolean = !isOver(r) && !isPaused(r, today) &&
        (r.follows == null || !YearMonth.from(r.startDate).isAfter(YearMonth.from(today))) &&
        (r.freeUntil == null || !YearMonth.from(r.nextDate).isAfter(YearMonth.from(today)) || today.isAfter(r.freeUntil))

    /** Whether it still runs in a later month [m]. */
    fun countsIn(r: Recurring, m: YearMonth): Boolean {
        if (isOver(r) || (r.endDate != null && m.atDay(1).isAfter(r.endDate))) return false
        if (r.follows != null && YearMonth.from(r.startDate).isAfter(m)) return false
        if (r.freeUntil != null && YearMonth.from(r.freeUntil.plusDays(1)).isAfter(m)) return false
        if (r.pausedNext == null && r.pauseFrom == null) return true
        if (r.pauseFrom != null && YearMonth.from(r.pauseFrom).isAfter(m)) return true
        val back = if (r.pauseFrom != null && r.pauseUntil == null) return false else if (r.pausedNext != null) r.nextDate else r.pauseUntil ?: return true
        return !m.isBefore(YearMonth.from(back))
    }

    /** From [month] on, this much comes in and goes out per month. */
    data class Change(val month: YearMonth, val inCents: Cents, val outCents: Cents)

    /** The first month within a year in which the monthly totals differ from today's (null = nothing changes). */
    fun nextChange(l: Ledger, today: LocalDate): Change? {
        for (i in 1L..12L) {
            val m = YearMonth.from(today).plusMonths(i)
            val on = l.data.recurring.filter { countsIn(it, m) }
            // A price that changes later in the month counts from that month on.
            fun per(r: Recurring) = l.perMonth(on(r, m.atEndOfMonth()))
            val c = Change(m, on.filter { it.income }.sumOf(::per), on.filter { !it.income && !it.isMove }.sumOf(::per))
            if (c.inCents != l.incomePerMonth || c.outCents != l.recurringPerMonth) return c
        }
        return null
    }
}
