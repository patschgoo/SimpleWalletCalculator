package app.simplewallet.core

import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

/** A11 check 5: every backup option, restore, compare. */
class A11BackupTest {
    val today: LocalDate = LocalDate.parse("2026-12-10")
    fun d(s: String) = LocalDate.parse(s)

    fun build(): WalletData {
        var w = WalletData.fresh(d("2026-09-01")).copy(
            accounts = listOf(
                Account("k1", "Girokonto", AccountKind.BANK, SavingsMode.PART, openingCents = 300_000, openingSavedCents = 40_000),
                Account("k2", "Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, openingCents = 900_000),
                Account("cash", "Cash", AccountKind.CASH, SavingsMode.PART, openingCents = 12_000, openingSavedCents = 5_000, cashKeepCount = false),
                Account("cc", "Visa", AccountKind.CARD, SavingsMode.NONE, payFromId = "k1", payDay = 15, locked = false),
                Account("yen", "Yen", AccountKind.CASH, SavingsMode.PART, currency = "JPY", openingCents = 1_000_000),
                Account("tr", "Depot", AccountKind.DEPOT, SavingsMode.NONE, openingCents = 10_000, stocks = listOf(Stock("s9", "ETF", 3.0, 10_000, "EUNL.DE", "XETRA", "2026-12-09T08:00")))
            ), nextId = 100, lastSeenMonth = "2026-12",
            settings = Settings(setupDone = true, rates = mapOf("JPY" to 160.0), multiCurrency = true, currencies = setOf("JPY"), language = Lang.DE, ratesTyped = mapOf("JPY" to "2026-12-01T10:00"), pinnedRates = setOf("JPY")))
        w = Ops.setPayDay(w, "cc", 15, d("2026-09-01"))
        fun add(t: Tx): Long { val (d2, tx) = Ops.addTx(w, t); w = d2; return tx.id }
        // look + warnings + safety + other newer settings
        w = w.copy(settings = applyStyle(w.settings, LookStyle.COMPACT).copy(budgetWarnOn = false, budgetWarnAt = 80, budgetWarnCats = true, safetyEvery = 30, safetyKeep = 3, safetyScope = 1,
            backupRemind = 7, dateStyle = "name", payCards = true, payApps = listOf("com.paypal.android.p2pmobile"), remindDays = 3, remindIncome = true, limitCountsRecurring = true,
            views = ViewPrefs(remember = true, pins = setOf(Views.ALL.first()), defaults = emptyMap()), roundBig = Rounding.HUNDRED, showIn = "JPY"))
        // categories: switches + an own one; learned words
        w = Cats.setOn(w, "coffee", received = false, on = true); w = Cats.setOn(w, "groc", received = true, on = true); w = Cats.setOn(w, "subs", received = false, on = false)
        w = Ops.addCategory(w, "Garten", 0xFF00AA00, "leaf").first
        w = Ops.learn(w, "Zum Ochsen", "eat")
        w = Cards.add(w, "Payback", "4006381333931", "EAN_13", 0xFF0284C7)
        // history: last months and this month
        for (m in listOf("2026-10", "2026-11", "2026-12")) for (dd in listOf(2, 6, 9)) add(Tx(0, TxKind.OUT, 2_345L + dd, "Lidl", "k1", d("$m-0$dd"), categoryId = "groc"))
        add(Tx(0, TxKind.OUT, 4_000, "Amazon", "cc", d("2026-12-03"), categoryId = "shop"))
        val hidOld = add(Tx(0, TxKind.OUT, 999, "secret old", "k1", d("2026-11-11"), categoryId = "other"))
        val hidNow = add(Tx(0, TxKind.OUT, 1_999, "secret now", "k1", d("2026-12-04"), categoryId = "other"))
        w = Ops.toggleHidden(w, "t:$hidOld"); w = Ops.toggleHidden(w, "t:$hidNow")
        w = Ops.receive(w, Tx(0, TxKind.IN, 280_000, "Lohn", "k1", d("2026-11-28"), categoryId = MoneyIn.SALARY), 20_000, "k2")
        w = Ops.putAside(w, "k1", 15_000, d("2026-11-29"))
        // recurring: waiting ask-first income, paused payment, shared payment
        w = Ops.addRecurring(w, Recurring("x", "Gehalt", 285_000, 1, RepeatUnit.MONTH, d("2026-12-01"), "k1", 0xFF16A34A, income = true, ask = true, askAgain = d("2026-12-11"), startDate = d("2026-10-01")))
        w = Ops.addRecurring(w, Recurring("x", "Gym", 3_990, 1, RepeatUnit.MONTH, d("2027-02-01"), "k1", 0xFF0EA5E9, pausedNext = d("2026-12-01"), categoryId = "sport"))
        w = Ops.addRecurring(w, Recurring("x", "Spotify", 1_799, 1, RepeatUnit.MONTH, d("2026-12-20"), "k1", 0xFF16A34A, shares = listOf(Share("Lea", 600)), categoryId = "subs"))
        // planned: one paid this month, one paid last month, one open hidden
        w = Ops.addPlanned(w, "Kfz", 41_000, "k1", d("2026-12-02")); val pNow = w.planned.last().id; w = Ops.payPlanned(w, pNow, d("2026-12-02"))
        w = Ops.addPlanned(w, "TÜV", 12_000, "k1", d("2026-11-05")); w = Ops.payPlanned(w, w.planned.last().id, d("2026-11-05"))
        w = Ops.addPlanned(w, "Für Papa", 28_000, "k1", d("2026-12-24")); w = Ops.toggleHidden(w, "p:${w.planned.last().id}")
        // owed: lend partly paid back last month and this month; expected money hidden; done lend this month
        w = Ops.lend(w, "Hans", 20_000, "k1", d("2026-10-05")); val lent = w.owed.last().id
        w = Ops.settleOwed(w, lent, d("2026-11-20"), 5_000); w = Ops.settleOwed(w, lent, d("2026-12-05"), 5_000)
        w = Ops.addOwed(w, "Finanzamt", 65_000, "k1", "Steuer", d("2026-10-10"), d("2027-03-01"), refundCat = null); w = Ops.toggleHidden(w, "o:${w.owed.last().id}")
        w = Ops.lend(w, "Max", 3_000, "k1", d("2026-12-01")); w = Ops.settleOwed(w, w.owed.last().id, d("2026-12-06"))
        // goals of every kind
        w = Goals.add(w, "Japan", 300_000, d("2027-04-01"), null, 0xFFF472B6); val gBuy = w.goals.last().id
        w = Goals.putIn(w, gBuy, 30_000, "k1", d("2026-11-03")); w = Goals.putIn(w, gBuy, 50_000, "k2", d("2026-11-04")); w = Goals.putIn(w, gBuy, 10_000, "k1", d("2026-12-03"))
        w = Goals.setPayday(w, gBuy, 10_000, null, "k1")
        w = Goals.add(w, "Monat", 20_000, null, null, 0xFF22C55E, monthly = true); val gMon = w.goals.last().id
        w = Goals.putIn(w, gMon, 12_000, "k1", d("2026-12-02")); w = Goals.keep(w, gMon, d("2026-12-03")); w = Goals.putIn(w, gMon, 3_000, "k1", d("2026-12-05"))
        w = Goals.add(w, "Notgroschen", 2_000_000, null, "k2", 0xFF7C3AED); val gAcc = w.goals.last().id
        w = Goals.putIn(w, gAcc, 25_000, "k1", d("2026-11-07"))
        w = Goals.add(w, "Rad", 10_000, null, null, 0xFF0EA5E9); val gRad = w.goals.last().id
        w = Goals.putIn(w, gRad, 10_000, "k1", d("2026-11-08")); w = Goals.spend(w, gRad, "shop", d("2026-12-07"))
        // a goal entry hidden
        w.txs.lastOrNull { it.kind == TxKind.GOAL && it.sourceId == gBuy }?.let { w = Ops.toggleHidden(w, "t:${it.id}") }
        // cash count, yen spending on a trip started this month
        w = Cash.saveCount(w, "cash", mapOf(2000 to 2, 500 to 1, 200 to 1), mapOf(5000 to 1), true, d("2026-12-01"))
        w = w.copy(settings = w.settings.copy(travelMode = true, travelStartDate = d("2026-12-05"), tripBudgetOn = true, travelBudgetCents = 15_000_000, tripCurrency = "JPY", travelSavingsStart = 900_000))
        for (dd in 5..9) add(Tx(0, TxKind.OUT, 6_250, "Ramen", "yen", d("2026-12-0$dd"), categoryId = "eat", fx = Fx("JPY", 1_000_000, 160.0)))
        w = Ops.processCards(Ops.processRecurring(w, today), today)
        return w
    }

    @Test fun backups() {
        val w = build()
        val sb = StringBuilder()
        val l = Ledger(w, today)
        sb.append("live total=${l.total} spendable=${l.spendable} tripSpent=${l.tripSpentNative} keepRoom=${l.keepRoom()}\n")
        val options = listOf(
            "Everything (history on)" to w.settings.copy(backupHistory = true),
            "This month (history off, month on)" to w.settings.copy(backupHistory = false, backupMonth = true),
            "Balances (history off, month off)" to w.settings.copy(backupHistory = false, backupMonth = false))
        for ((label, s) in options) {
            val src = w.copy(settings = s)
            val text = Backup.text(src, today)
            val r = WalletJson.readReport(text, today).let { it.data }
            val lr = Ledger(r, today); val ls = Ledger(src, today)
            sb.append("=== $label  txs ${src.txs.size} -> ${r.txs.size}\n")
            fun cmp(k: String, a: Any?, b: Any?) { if (a != b) sb.append("  DIFF $k: live=$a restored=$b\n") }
            for (a in src.accounts) { cmp("balance ${a.id}", ls.nativeBalance(a.id), lr.nativeBalance(a.id)); cmp("savedPart ${a.id}", ls.savedPart(a.id), lr.savedPart(a.id)); cmp("goalIn ${a.id}", ls.goalIn(a.id), lr.goalIn(a.id)); cmp("free ${a.id}", ls.free(a.id), lr.free(a.id)); cmp("shown ${a.id}", ls.shown(a.id), lr.shown(a.id)) }
            cmp("accounts", src.accounts.map { it.copy(openingCents = 0, openingSavedCents = 0) }, r.accounts.map { it.copy(openingCents = 0, openingSavedCents = 0) })
            cmp("total", ls.total, lr.total); cmp("spendable", ls.spendable, lr.spendable); cmp("keepRoom", ls.keepRoom(), lr.keepRoom())
            for (g in src.goals) { val rg = r.goals.first { it.id == g.id }; cmp("goal ${g.name} held", Goals.held(ls, g), Goals.held(lr, rg)); cmp("goal ${g.name} progress", Goals.progress(ls, g), Goals.progress(lr, rg)); cmp("goal ${g.name} shown", Goals.shown(ls, g), Goals.shown(lr, rg)); cmp("goal ${g.name} heldBy", Goals.heldBy(src, g), Goals.heldBy(r, rg)) }
            cmp("goals", src.goals, r.goals)
            cmp("categories", src.categories, r.categories); cmp("learned", src.learned, r.learned); cmp("recurring", src.recurring, r.recurring); cmp("cards", src.cards, r.cards)
            cmp("settings(except trip start)", src.settings.copy(travelStartDate = null), r.settings.copy(travelStartDate = null))
            cmp("settings.travelStartDate", src.settings.travelStartDate, r.settings.travelStartDate)
            cmp("tripSpentNative", ls.tripSpentNative, lr.tripSpentNative)
            cmp("hidden", src.hidden.sorted(), r.hidden.sorted())
            cmp("openOwed", ls.openOwedCents, lr.openOwedCents); cmp("openPlanned", ls.openPlannedCents, lr.openPlannedCents)
            cmp("owed open", src.owed.filter { !it.done }.map { it.id to ls.owedLeft(it) }, r.owed.filter { !it.done }.map { it.id to lr.owedLeft(it) })
            val m = YearMonth.from(today)
            val a1 = ls.monthStats(m); val a2 = lr.monthStats(m)
            cmp("month spent", a1.spentCents, a2.spentCents); cmp("month left", a1.leftCents, a2.leftCents); cmp("month income", a1.incomeCents, a2.incomeCents); cmp("month saved", a1.savedCents, a2.savedCents)
            cmp("month recurring paid", ls.recurringOut(m).map { it.name to it.amountCents }, lr.recurringOut(m).map { it.name to it.amountCents })
            cmp("waiting ask-first", AskFirst.toAsk(src, today).map { it.id }, AskFirst.toAsk(r, today).map { it.id })
            cmp("upcoming", ls.upcoming(today.plusDays(60)).size, lr.upcoming(today.plusDays(60)).size)
            // as the app restores: processRecurring/processCards then Goals.automatic
            val r2 = Ops.processCards(Ops.processRecurring(r, today), today)
            val (r3, msgs) = Goals.automatic(r2, today)
            if (msgs.isNotEmpty()) sb.append("  automatic after restore: $msgs\n")
            val s2 = Goals.automatic(Ops.processCards(Ops.processRecurring(src, today), today), today)
            cmp("after app restore total", Ledger(s2.first, today).total, Ledger(r3, today).total)
            cmp("after app restore goal held", s2.first.goals.map { Goals.held(Ledger(s2.first, today), it) }, r3.goals.map { Goals.held(Ledger(r3, today), it) })
        }
        // safety copy scopes (Backup.text with scope) == same function; confirm scope 1/2 equal the two options above
        sb.append("scope1==thisMonth option: ${Backup.text(w, today, 1) == Backup.text(w.copy(settings = w.settings.copy(backupHistory = false, backupMonth = true)), today).let { t -> Backup.text(w, today, 1).let { _ -> t } }}\n")
        File("/tmp/A11-out/backup.txt").writeText(sb.toString())
    }
}
