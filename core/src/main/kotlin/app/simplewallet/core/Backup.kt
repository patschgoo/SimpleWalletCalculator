package app.simplewallet.core

import java.time.LocalDate

/** What goes into a backup file. */
object Backup {
    /**
     * A backup without the history of single entries, for privacy. Each account keeps its balance and saved
     * part as of [today] (baked into its opening amounts), and each goal its money, so a restore shows the same money. Entries dated
     * after today stay, as do recurring payments, categories and settings. Past budget months, trip spending
     * are left out; learned shop words stay (user choice). Open planned payments and money owed stay when [keepUpcoming]
     * (a partly paid-back amount becomes what is still open); finished ones are dropped.
     */
    fun withoutHistory(d: WalletData, today: LocalDate, keepUpcoming: Boolean = true, keepLearned: Boolean = true, keepMonth: Boolean = false): WalletData {
        // With [keepMonth], balances are baked in as of the end of last month and this month's entries stay.
        // The budget month (audit 4 pick 12B, DATA-010): with a payday start it began before the 1st.
        val cut = if (keepMonth) BudgetPeriod(d).let { it.start(it.monthOf(today)) }.minusDays(1) else today
        val l = Ledger(d, cut)
        val accounts = d.accounts.map { a ->
            a.copy(
                openingCents = l.nativeCash(a.id),
                openingSavedCents = if (a.savings == SavingsMode.PART && a.kind != AccountKind.DEPOT) l.nativeSavedPart(a.id) else a.openingSavedCents
            )
        }
        // Goal money is set aside inside the accounts (already in the baked balances); each goal keeps its slice per
        // account as one GOAL entry (no balance effect), dated when money last went in, so nothing is lost (INT-1).
        val goalSlices = d.txs.filter { it.kind == TxKind.GOAL && !it.date.isAfter(cut) }.groupBy { it.sourceId to it.accountId }
            .mapNotNull { (_, ts) ->
                val net = ts.sumOf { it.amountCents }
                if (net <= 0) null else ts.maxBy { it.id }.copy(amountCents = net, date = ts.filter { it.amountCents > 0 }.maxOf { it.date }, fx = null, toFx = null)
            }
        val txs = (goalSlices + d.txs.filter { it.date.isAfter(cut) }).sortedBy { it.id }
        val keptIds = txs.map { it.id }.toSet()
        val owed = if (!keepUpcoming) emptyList() else d.owed.filter { !it.done }.mapNotNull { o ->
            // Paybacks after the cut stay as entries, so only earlier ones are taken off here (else they count twice).
            val left = o.amountCents - d.txs.filter { it.sourceId == o.id && (it.kind == TxKind.REPAY || it.kind == TxKind.IN) && !it.date.isAfter(cut) }.sumOf { it.amountCents }
            if (left > 0) o.copy(amountCents = left) else null
        }
        // A paid one whose payment is still in the file stays too, else the month takes it for a recurring payment.
        val paidIds = txs.filter { it.kind == TxKind.BILL }.mapNotNull { it.sourceId }.toSet()
        val planned = d.planned.filter { (it.done && it.id in paidIds) || (!it.done && (keepUpcoming || it.id in paidIds)) }
        val keys = owed.map { "o:${it.id}" } + planned.map { "p:${it.id}" } + keptIds.map { "t:$it" }
        return d.copy(
            accounts = accounts, txs = txs, owed = owed, planned = planned,
            hidden = d.hidden.filter { it in keys }.toSet(), trips = emptyList(), restDone = null, trash = emptyList(),
            learned = if (keepLearned) d.learned else emptyMap(),
            settings = d.settings.copy(travelStartDate = if (d.settings.travelMode) today else d.settings.travelStartDate)
        )
    }

    /** The text of a backup file, with or without the history of single entries (Settings > Your data). */
    fun text(d: WalletData, today: LocalDate): String =
        WalletJson.write(if (d.settings.backupHistory) d else withoutHistory(d, today, keepMonth = d.settings.backupMonth))

    /** A backup with its own scope: 0 everything, 1 balances + this month, 2 balances only (safety copies). */
    fun text(d: WalletData, today: LocalDate, scope: Int): String =
        WalletJson.write(if (scope == 0) d else withoutHistory(d, today, keepMonth = scope == 1))

    /** Is a new safety copy due, after the last one on [last] and copies every [everyDays] days? */
    fun safetyDue(last: LocalDate?, everyDays: Int, today: LocalDate): Boolean = when {
        last == null -> true
        everyDays >= 30 -> java.time.YearMonth.from(last) != java.time.YearMonth.from(today)
        else -> !last.plusDays(everyDays.toLong()).isAfter(today)
    }
}

/**
 * "Back up by itself": once a week a backup file (the same as Back up makes) goes into a folder you picked, and
 * only the newest [KEEP] of these files stay there. The Android side writes the file; this says when and which.
 */
object AutoBackup {
    const val EVERY_DAYS = 7
    const val KEEP = 5
    const val PREFIX = "simplewallet-auto-"

    /**
     * Is a backup due? After a good one on [lastOk], every [EVERY_DAYS] days; never tried yet: now. A failed try
     * is not repeated on the same day ([lastTry]) by itself.
     */
    fun due(lastOk: LocalDate?, lastTry: LocalDate?, today: LocalDate): Boolean {
        if (lastTry != null && !lastTry.isBefore(today) && (lastOk == null || lastOk.isBefore(lastTry))) return false
        return lastOk == null || !lastOk.plusDays(EVERY_DAYS.toLong()).isAfter(today)
    }

    /** The file name for a backup made at [at]: names sort by time. */
    fun fileName(at: java.time.LocalDateTime): String =
        PREFIX + at.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss", java.util.Locale.ROOT)) + ".json"

    /** Of the files in the folder, the automatic backups to delete so only the newest [keep] stay. Other files are never touched. */
    fun toDelete(names: List<String>, keep: Int = KEEP): List<String> =
        names.filter { it.startsWith(PREFIX) && it.endsWith(".json") }.sortedDescending().drop(keep.coerceAtLeast(1))

    /** When the next one is due, after a good one on [lastOk] (null: as soon as possible). */
    fun next(lastOk: LocalDate?): LocalDate? = lastOk?.plusDays(EVERY_DAYS.toLong())
}
