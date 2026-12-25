package app.simplewallet.core

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * One account won't cover a bill (25 Dec pick 39): Home adds all accounts together, but the rent leaves one of them.
 * Looks [DAYS] days ahead, day by day, at what is due from and into each account; what comes in before counts.
 */
object Shortage {
    const val DAYS = 7L

    /** On [date], [accountId] would be [missingCents] below zero once [name] is paid (all in the account's own currency). */
    data class Short(val accountId: String, val name: String, val date: LocalDate, val needCents: Cents, val hasCents: Cents, val missingCents: Cents,
        /** Where the money can come from: the account with the most free money that can give all of it; null = none can. */ val fromId: String?,
        /** The recurring or planned payment, when it is one. */ val source: String = "", val sourceId: String = "")

    private class Move(val date: LocalDate, val name: String, val cents: Cents, val source: String = "", val id: String = "")

    /** The first bill each account can't pay within [days], soonest first. An account already below zero is left out: that is shown elsewhere. */
    fun find(l: Ledger, today: LocalDate = l.today, days: Long = DAYS): List<Short> = l.data.accounts
        .filter { !it.archived && (it.kind == AccountKind.BANK) && l.hasRate(it.currency) }
        .mapNotNull { a -> shortOf(l, a, today, days) }.sortedBy { it.date }

    private fun shortOf(l: Ledger, a: Account, today: LocalDate, days: Long): Short? {
        var have = l.nativeBalance(a.id)
        if (have < 0) return null
        val code = l.curOf(a)
        for ((day, all) in moves(l, a, today, today.plusDays(days)).groupBy { it.date }.toSortedMap()) {
            // What comes in on the same day counts first; the biggest bill is the one to name.
            have += all.filter { it.cents > 0 }.sumOf { it.cents }
            for (m in all.filter { it.cents < 0 }.sortedBy { -it.cents }) {
                if (have + m.cents < 0) {
                    val missing = -(have + all.filter { it.cents < 0 }.sortedBy { -it.cents }.dropWhile { it !== m }.sumOf { it.cents })
                    val from = l.data.accounts.filter { b -> b.id != a.id && !b.archived && l.curOf(b) == code && (b.kind == AccountKind.BANK) }
                        .map { it to spare(l, it, today, days) }.filter { it.second >= missing }
                        // Everyday money before savings, then the one with the most.
                        .maxWithOrNull(compareBy({ it.first.savings != SavingsMode.WHOLE }, { it.second }))?.first?.id
                    return Short(a.id, m.name, day, -m.cents, have, missing, from, m.source, m.id)
                }
                have += m.cents
            }
        }
        return null
    }

    /** What an account can give away and still pay its own bills in that time. */
    private fun spare(l: Ledger, a: Account, today: LocalDate, days: Long): Cents {
        val room = Goals.canGive(l, a.id)
        var run = l.nativeBalance(a.id); var low = run
        for ((_, ms) in moves(l, a, today, today.plusDays(days)).groupBy { it.date }.toSortedMap()) { run += ms.sumOf { it.cents }; low = minOf(low, run) }
        return maxOf(0, minOf(room, low))
    }

    /** What is due out of (minus) and into (plus) [a] from [today] to [to], in its own currency. */
    private fun moves(l: Ledger, a: Account, today: LocalDate, to: LocalDate): List<Move> {
        val d = l.data
        val code = l.curOf(a)
        val out = ArrayList<Move>()
        fun add(day: LocalDate, name: String, main: Cents, source: String = "", id: String = "") { if (main != 0L) out += Move(maxOf(day, today), name, l.fromMain(main, code), source, id) }
        for (r in d.recurring) {
            if (r.accountId != a.id && r.moveTo != a.id) continue
            val waiting = AskFirst.isWaiting(r, today)
            for (x in Life.dates(r).takeWhile { !it.isAfter(to) }.take(60)) {
                if (!x.isAfter(today) && !waiting) continue
                val c = l.mainAmount(Life.on(r, x))
                if (r.accountId == a.id) add(x, r.name, if (r.income) c else -c, "recurring", r.id)
                if (r.moveTo == a.id) add(x, r.name, c)
            }
        }
        for (p in l.openPlanned) {
            val x = p.date ?: continue
            if (x.isAfter(to)) continue
            if (p.accountId == a.id) add(x, p.name, -p.amountCents, "planned", p.id)
            if (p.kind == TxKind.MOVE && p.draft?.toAccountId == a.id) add(x, p.name, p.amountCents)
        }
        // Money expected on a day; what friends owe isn't sure enough to count on.
        for (o in l.openOwed) if (!o.lent && o.accountId == a.id && o.expected != null && !o.expected.isAfter(to) && !o.expected.isBefore(today)) add(o.expected, o.name, l.owedLeft(o))
        for (t in l.scheduled) {
            if (t.date.isAfter(to)) continue
            if (t.accountId == a.id) when (t.kind) {
                TxKind.OUT, TxKind.BILL, TxKind.LEND, TxKind.MOVE -> add(t.date, t.title, -t.amountCents)
                TxKind.IN, TxKind.REPAY -> add(t.date, t.title, t.amountCents)
                else -> {}
            }
            if (t.kind == TxKind.MOVE && t.toAccountId == a.id) add(t.date, t.title, t.amountCents)
        }
        // Cards paid off by themselves from here.
        for (c in d.accounts.filter { it.kind == AccountKind.CARD && it.payDay > 0 && !it.archived && it.payFromId == a.id }) {
            val m = YearMonth.from(today)
            val day = listOf(m, m.plusMonths(1)).map { it.atDay(minOf(c.payDay, it.lengthOfMonth())) }.first { it.isAfter(today) }
            val owed = CardBill.of(d, c, today)?.cents ?: 0
            if (!day.isAfter(to) && owed > 0) add(day, c.name, -owed, "card", c.id)
        }
        return out
    }

    private fun key(s: Short) = "${s.accountId}|${s.date}"

    /** The ones Home shows: not put off with "Later" (until tomorrow, or for good on the last day). */
    fun toShow(l: Ledger, today: LocalDate = l.today): List<Short> = find(l, today).filter { s ->
        l.data.settings.shortLater.none { k -> k.substringBeforeLast('|') == key(s) && runCatching { LocalDate.parse(k.substringAfterLast('|')).isAfter(today) }.getOrDefault(false) }
    }

    /** "Later": asks again the day after tomorrow at most, so it isn't forgotten before the bill. */
    fun later(d: WalletData, s: Short, today: LocalDate): WalletData {
        val again = today.plusDays(if (ChronoUnit.DAYS.between(today, s.date) > 3) 2 else 1)
        val kept = d.settings.shortLater.filter { k -> k.substringBeforeLast('|') != key(s) && runCatching { !LocalDate.parse(k.substringAfterLast('|')).isBefore(today) }.getOrDefault(false) }
        return d.copy(settings = d.settings.copy(shortLater = kept + "${key(s)}|$again"))
    }
}
