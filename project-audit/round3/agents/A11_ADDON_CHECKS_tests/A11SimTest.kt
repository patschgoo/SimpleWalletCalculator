package app.simplewallet.core

import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * A11 check 4 (+ part of 5): three years of everyday use with today's core, seeded random.
 * Every day: app-like automation, user actions with expected balance changes, JSON write/read, invariants.
 */
class A11SimTest {
    val rnd = java.util.Random(20261210)
    val out = StringBuilder()
    val firstSeen = LinkedHashMap<String, String>()   // anomaly kind -> first day + detail
    val counts = HashMap<String, Int>()
    fun anomaly(kind: String, day: LocalDate, detail: String) {
        counts[kind] = (counts[kind] ?: 0) + 1
        if (kind !in firstSeen) firstSeen[kind] = "$day: $detail"
    }

    // Independent recomputation of an account's native balance (written here, not copied from Ledger)
    fun native(d: WalletData, t: Tx, a: Account): Long {
        val cur = a.currency?.takeIf { it != d.settings.currency } ?: return t.amountCents
        if (t.fx?.code == cur) return t.fx!!.cents
        if (t.toFx?.code == cur) return t.toFx!!.cents
        val r = d.settings.rates[cur] ?: return t.amountCents
        return Math.round(t.amountCents * r)
    }
    fun myBal(d: WalletData, id: String, today: LocalDate): Long {
        val a = d.accounts.first { it.id == id }
        var b = a.openingCents
        for (t in d.txs) {
            if (t.date.isAfter(today)) continue
            when (t.kind) {
                TxKind.OUT, TxKind.BILL, TxKind.LEND -> if (t.accountId == id) b -= native(d, t, a)
                TxKind.IN, TxKind.REPAY, TxKind.ADJ -> if (t.accountId == id) b += native(d, t, a)
                TxKind.MOVE -> { if (t.accountId == id) b -= native(d, t, a); if (t.toAccountId == id) b += native(d, t, a) }
                else -> Unit
            }
        }
        return b
    }

    lateinit var w: WalletData
    var today: LocalDate = LocalDate.parse("2023-12-01")
    fun l() = Ledger(w, today)
    fun nb(id: String) = l().nativeBalance(id)
    val ids = listOf("k1", "k2", "cash", "cc", "tr", "yen")
    fun snapshot(): Map<String, Long> { val l = l(); return ids.associateWith { l.nativeCash(it) } }

    /** Runs a user action like vm.update: change, then Goals.automatic (kept only when it has a message). */
    fun act(name: String, expected: Map<String, Long>, change: (WalletData) -> WalletData) {
        val before = snapshot()
        val beforeData = w
        val changed = change(w)
        val (auto, msgs) = Goals.automatic(changed, today)
        val autoDelta = if (msgs.isEmpty()) emptyMap() else { val l0 = Ledger(changed, today); val l1 = Ledger(auto, today); ids.associateWith { l1.nativeCash(it) - l0.nativeCash(it) } }
        w = if (msgs.isEmpty()) changed else auto
        val after = snapshot()
        for (id in ids) {
            val got = after.getValue(id) - before.getValue(id) - (autoDelta[id] ?: 0)
            val want = expected[id] ?: 0
            if (got != want) anomaly("action-delta:$name", today, "$id changed by $got, expected $want")
        }
        lastUndo = before
        lastBefore = beforeData
        if ((expected["k1"] ?: 0) < 0) k1Out = true
    }
    var lastBefore: WalletData? = null
    var k1Out = false
    var prevFree = 0L
    var lastUndo: Map<String, Long>? = null

    fun greedy(target: Long): Map<Int, Int> {
        val pieces = (Currency.EUR.bills + Currency.EUR.coins).sortedDescending()
        var left = target; val m = HashMap<Int, Int>()
        for (p in pieces) { val n = (left / p).toInt(); if (n > 0) { m[p] = n; left -= n.toLong() * p } }
        require(left == 0L)
        return m
    }

    @Test fun simulate() {
        val t0 = System.currentTimeMillis()
        w = WalletData.fresh(today).copy(
            accounts = listOf(
                Account("k1", "Girokonto", AccountKind.BANK, SavingsMode.PART, openingCents = 300_000, openingSavedCents = 50_000),
                Account("k2", "Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, openingCents = 800_000),
                Account("cash", "Cash", AccountKind.CASH, SavingsMode.PART, openingCents = 20_000, openingSavedCents = 5_000, cashSpend = greedy(15_000), cashSaved = mapOf(5000 to 1)),
                Account("cc", "Visa", AccountKind.CARD, SavingsMode.NONE, payFromId = "k1", payDay = 5, locked = false),
                Account("tr", "Depot", AccountKind.DEPOT, SavingsMode.NONE, openingCents = 50_000, stocks = listOf(Stock("s1", "ETF", 10.0, 10_000))),
                Account("yen", "Yen cash", AccountKind.CASH, SavingsMode.PART, currency = "JPY")
            ), nextId = 10,
            settings = Settings(setupDone = true, rates = mapOf("JPY" to 160.0), multiCurrency = true, currencies = setOf("JPY"), monthlyLimitCents = 150_000, language = Lang.DE))
        w = Ops.setPayDay(w, "cc", 5, today)
        // Recurring: rent, Netflix shared, yearly insurance (ask first), salary (ask first in some months)
        w = Ops.addRecurring(w, Recurring("x", "Miete", 95_000, 1, RepeatUnit.MONTH, LocalDate.parse("2023-12-01"), "k1", 0xFF3447D4, categoryId = "home"))
        w = Ops.addRecurring(w, Recurring("x", "Netflix", 1_799, 1, RepeatUnit.MONTH, LocalDate.parse("2023-12-10"), "k1", 0xFFE11D48, categoryId = "subs", shares = listOf(Share("Hans", 600))))
        w = Ops.addRecurring(w, Recurring("x", "Haftpflicht", 8_900, 1, RepeatUnit.YEAR, LocalDate.parse("2024-02-15"), "k1", 0xFF2563EB, categoryId = "ins", ask = true))
        w = Ops.addRecurring(w, Recurring("x", "Gehalt", 280_000, 1, RepeatUnit.MONTH, LocalDate.parse("2023-12-28"), "k1", 0xFF16A34A, income = true, saveCents = 20_000, saveTo = "k2", ask = true))
        val salary = w.recurring.last().id
        val insurance = w.recurring.first { it.name == "Haftpflicht" }.id
        // Goals of every kind
        w = Goals.add(w, "Japan", 200_000, LocalDate.parse("2024-04-01"), null, 0xFFF472B6); var gBuy = w.goals.last().id
        w = Goals.setPayday(w, gBuy, 10_000, null, "k1")
        w = Goals.add(w, "Monat", 20_000, null, null, 0xFF22C55E, monthly = true); val gMon = w.goals.last().id
        w = Goals.add(w, "Monat Tagesgeld", 15_000, null, "k2", 0xFF0EA5E9, monthly = true); val gMon2 = w.goals.last().id
        w = w.copy(goals = w.goals.map { if (it.id == gMon2) it.copy(autoKeep = true) else it })
        w = Goals.add(w, "Notgroschen", 2_000_000, null, "k2", 0xFF7C3AED); val gAcc = w.goals.last().id
        w = w.copy(goals = w.goals.map { if (it.id == gAcc) it.copy(autoKeep = true) else it })
        val trips = listOf("2024-04-10", "2024-10-05", "2025-04-12", "2025-10-04", "2026-04-11").map { LocalDate.parse(it) }
        val cats = listOf("groc", "groc", "groc", "eat", "fuel", "shop", "transport", "health", "other", "clothes")
        var prevMonth = YearMonth.from(today)
        var days = 0
        val end = LocalDate.parse("2026-11-30")
        val backupDiffs = LinkedHashMap<String, String>()
        while (!today.isAfter(end)) {
            days++
            k1Out = false
            // ---- refreshDay: recurring + cards, then goal automation (kept only with a message) ----
            val beforeAuto = w
            val booked = Ops.processCards(Ops.processRecurring(w, today), today)
            val (auto, msgs) = Goals.automatic(booked, today)
            w = if (msgs.isEmpty()) booked else auto
            // check automation amounts: each new BILL equals its recurring amount; card pay-offs equal the debt on the due day
            val newTx = w.txs.filter { t -> beforeAuto.txs.none { it.id == t.id } }
            if (newTx.any { it.accountId == "k1" && it.kind in listOf(TxKind.BILL, TxKind.OUT, TxKind.MOVE, TxKind.LEND) }) k1Out = true
            for (t in newTx) {
                if (t.kind == TxKind.BILL) { val r = w.recurring.firstOrNull { it.id == t.sourceId }; if (r != null && r.amountCents != t.amountCents) anomaly("bill-amount", today, "${t.title} ${t.amountCents} vs ${r.amountCents}") }
                if (t.kind == TxKind.MOVE && t.toAccountId == "cc") { val debt = -Ledger(beforeAuto, today).balanceOn("cc", t.date); if (debt != t.amountCents) anomaly("card-payoff", today, "paid ${t.amountCents} debt $debt") }
            }
            // month wrap-up: apply (put leftover aside) or dismiss
            Ops.pendingWrapUp(w, today)?.let { wu -> act("wrapup", emptyMap()) { if (rnd.nextBoolean()) Ops.applyWrapUp(it, wu, today) else Ops.dismissWrapUp(it, today) } }
            val onTrip = w.settings.travelMode
            // ---- Ask first ----
            for (wt in AskFirst.toAsk(w, today)) {
                val r = wt.rec
                val late = rnd.nextInt(4) == 0
                if (late) { w = AskFirst.notYet(w, r.id, today); continue }
                val amt = if (r.income && rnd.nextInt(10) == 0) r.amountCents + 1_234 else r.amountCents
                val exp = if (r.income) mapOf("k1" to amt - r.saveCents.coerceAtMost(amt), "k2" to r.saveCents.coerceAtMost(amt)) else mapOf(r.accountId to -amt)
                act("confirm-${if (r.income) "income" else "payment"}", exp) { AskFirst.confirm(it, r.id, today, amt) }
            }
            // ---- everyday spending ----
            repeat(rnd.nextInt(3)) {
                val c = cats[rnd.nextInt(cats.size)]
                val amt = 150L + rnd.nextInt(7_000)
                if (onTrip) {
                    val yenNative = (amt * 160 / 100) * 100   // whole yen
                    if (nb("yen") >= yenNative) { val rate = w.settings.rates["JPY"]!!; act("spend-yen", mapOf("yen" to -yenNative)) { Ops.addTx(it, Tx(0, TxKind.OUT, Math.round(yenNative / rate), "Konbini", "yen", today, categoryId = c, fx = Fx("JPY", yenNative, rate))).first } }
                } else {
                    val acct = when (rnd.nextInt(10)) { 0, 1 -> "cash"; 2, 3 -> "cc"; else -> "k1" }
                    if (acct == "cash" && nb("cash") - 5_000 < amt) return@repeat
                    act("spend-$acct", mapOf(acct to -amt)) { Ops.addTx(it, Tx(0, TxKind.OUT, amt, "Kauf", acct, today, categoryId = c)).first.let { d -> Ops.learn(d, "Laden ${rnd.nextInt(30)}", c) } }
                }
            }
            // refund now and then (money back in a spending category)
            if (rnd.nextInt(40) == 0) { val amt = 500L + rnd.nextInt(3000); act("refund", mapOf("k1" to amt)) { Ops.addTx(it, Tx(0, TxKind.IN, amt, "Rückerstattung", "k1", today, categoryId = listOf("clothes", "travel", "shop")[rnd.nextInt(3)])).first } }
            // weekly cash withdrawal, monthly cash count with a little lost
            if (today.dayOfWeek.value == 6 && !onTrip) act("withdraw", mapOf("k1" to -10_000L, "cash" to 10_000L)) { Ops.addTx(it, Tx(0, TxKind.MOVE, 10_000, "Abheben", "k1", today, toAccountId = "cash")).first }
            if (today.dayOfMonth == 20) {
                val bal = nb("cash"); val lost = min(rnd.nextInt(900).toLong(), max(0, bal - 5_000)); val target = bal - lost
                if (target >= 5_000) act("cash-count", mapOf("cash" to -lost)) { Cash.saveCount(it, "cash", greedy(target - 5_000), mapOf(5000 to 1), true, today, "other") }
            }
            // set aside / release in the everyday account (capped like the UI)
            if (rnd.nextInt(15) == 0) { val room = Ops.asideRoom(w, "k1").first; val x = min(room, 1_000L + rnd.nextInt(20_000)); if (x > 0) act("set-aside", emptyMap()) { Ops.putAside(it, "k1", x, today) } }
            if (rnd.nextInt(25) == 0) { val saved = Ops.asideRoom(w, "k1").second; val x = min(saved, 1_000L + rnd.nextInt(10_000)); if (x > 0) act("release", emptyMap()) { Ops.putAside(it, "k1", -x, today) } }
            // goals: monthly put in + Keep, account goal put in, release from the buy goal
            if (today.dayOfMonth == 3) {
                val heldBefore = Goals.held(l(), w.goals.first { it.id == gMon }); val cap = Goals.maxPutIn(w, gMon, "k1", today)
                act("goal-putin-monthly", emptyMap()) { Goals.putIn(it, gMon, 12_000, "k1", today) }
                val heldAfter = Goals.held(l(), w.goals.first { it.id == gMon })
                if (heldAfter - heldBefore != min(12_000L, cap)) anomaly("putin-cap", today, "booked ${heldAfter - heldBefore} cap $cap")
            }
            if (today.dayOfMonth == 4) act("goal-putin-monthly2", Goals.capPutIn(w, gMon2, 15_000, "k1", today).let { emptyMap<String, Long>() }) { Goals.putIn(it, gMon2, 15_000, "k1", today) }
            if (today.dayOfMonth == 25 && rnd.nextBoolean()) {
                val l0 = l(); val g = w.goals.first { it.id == gMon }
                act("goal-keep", emptyMap()) { Goals.keep(it, gMon, today) }
            }
            if (today.dayOfMonth == 7) { val x = Goals.capPutIn(w, gAcc, 20_000, "k1", today); act("goal-putin-account", mapOf("k1" to -x, "k2" to x)) { Goals.putIn(it, gAcc, 20_000, "k1", today) } }
            if (rnd.nextInt(60) == 0) { val g = w.goals.first { it.id == gBuy }; val x = min(5_000L, Goals.maxTakeOut(l(), g)); if (x > 0) act("goal-release", emptyMap()) { Goals.takeOut(it, gBuy, 5_000, null, today) } }
            // trips: spend the buy goal, travel mode, money to yen cash
            if (today in trips) {
                val g = w.goals.first { it.id == gBuy }; val held = Goals.heldBy(w, g)
                act("goal-spend", held.mapValues { -it.value }) { Goals.spend(it, gBuy, "travel", today) }
                act("travel-on", emptyMap()) { Ops.setTravel(it, true, today).first.let { d -> d.copy(settings = d.settings.copy(tripCurrency = "JPY")) } }
                val rate = w.settings.rates["JPY"]!!
                act("to-yen", mapOf("k1" to -60_000L, "yen" to Math.round(60_000 * rate))) { Ops.addTx(it, Tx(0, TxKind.MOVE, 60_000, "Yen", "k1", today, toAccountId = "yen")).first }
                act("new-buy-goal", emptyMap()) { Goals.add(it, "Trip ${today.year}", 200_000, today.plusMonths(6), null, 0xFFF472B6).let { d -> Goals.setPayday(d, d.goals.last().id, 10_000, null, "k1") } }
                gBuy = w.goals.last().id
            }
            if (trips.any { it.plusDays(10) == today }) act("travel-off", emptyMap()) { Ops.setTravel(it, false, today).first.copy(settings = it.settings.copy(travelMode = false, tripCurrency = null)) }
            // rate moves once a month
            if (today.dayOfMonth == 1) w = Ops.setRate(w, "JPY", 150.0 + rnd.nextInt(25), "${today}T09:00")
            // lend + paybacks; Hans pays his Netflix share
            if (rnd.nextInt(45) == 0) act("lend", mapOf("k1" to -5_000L)) { Ops.lend(it, "Hans", 5_000, "k1", today) }
            w.owed.filter { !it.done && it.since.isBefore(today.minusDays(10)) }.firstOrNull()?.let { o -> if (rnd.nextInt(8) == 0) { val left = l().owedLeft(o); val pay = if (rnd.nextBoolean()) left else left / 2
                if (pay > 0) act("payback", mapOf(o.accountId to pay)) { Ops.settleOwed(it, o.id, today, pay) } } }
            // planned payments
            if (rnd.nextInt(30) == 0) act("planned-add", emptyMap()) { Ops.addPlanned(it, "Geschenk", 3_000L + rnd.nextInt(10_000), "k1", today.plusDays(rnd.nextInt(20).toLong())) }
            w.planned.filter { !it.done && it.date != null && !it.date!!.isAfter(today) }.forEach { p -> act("planned-pay", mapOf("k1" to -p.amountCents)) { Ops.payPlanned(it, p.id, today) } }
            // edits and deletes of recent spending
            if (rnd.nextInt(12) == 0) w.txs.lastOrNull { it.kind == TxKind.OUT && it.sourceId == null && it.fx == null && it.title == "Kauf" }?.let { t ->
                val n = max(100L, t.amountCents + rnd.nextInt(2000) - 1000); act("edit", mapOf(t.accountId to (t.amountCents - n))) { Ops.updateTx(it, t.copy(amountCents = n)) } }
            if (rnd.nextInt(20) == 0) w.txs.lastOrNull { it.kind == TxKind.OUT && it.sourceId == null && it.fx == null && it.title == "Kauf" }?.let { t ->
                act("delete", mapOf(t.accountId to t.amountCents)) { Ops.deleteTx(it, t.id) } }
            // hide an entry sometimes
            if (rnd.nextInt(50) == 0) w.txs.lastOrNull()?.let { t -> w = Ops.toggleHidden(w, "t:${t.id}") }
            // correction now and then: the bank shows 7,77 less (unlogged spending)
            if (rnd.nextInt(90) == 0) { val cur = nb("k1"); act("correct", mapOf("k1" to -777L)) { Ops.correctBalance(it, "k1", cur - 777, today, asEntry = true, categoryId = "other") } }
            // undo (like the toast): back to the data before the last action
            if (rnd.nextInt(40) == 0 && lastBefore != null) { w = lastBefore!!; lastBefore = null; counts["undo"] = (counts["undo"] ?: 0) + 1 }

            // ---- JSON write/read every day; continue with what was read (like the app after a restart) ----
            val text = WalletJson.write(w)
            val back = WalletJson.read(text, today)
            if (back != w) {
                val what = listOfNotNull("accounts".takeIf { back.accounts != w.accounts }, "txs".takeIf { back.txs != w.txs }, "settings".takeIf { back.settings != w.settings },
                    "goals".takeIf { back.goals != w.goals }, "recurring".takeIf { back.recurring != w.recurring }, "owed".takeIf { back.owed != w.owed }, "planned".takeIf { back.planned != w.planned },
                    "categories".takeIf { back.categories != w.categories }, "nextId".takeIf { back.nextId != w.nextId }, "hidden".takeIf { back.hidden != w.hidden }, "learned".takeIf { back.learned != w.learned })
                anomaly("json-roundtrip", today, what.joinToString())
            }
            val text2 = WalletJson.write(back)
            if (text2 != text) { val a = org.json.JSONObject(text); val b = org.json.JSONObject(text2); anomaly("json-text-roundtrip", today, "differs in: " + a.keySet().filter { a.get(it).toString() != b.get(it).toString() }.joinToString() + " hidden=" + a.get("hidden") + " vs " + b.get("hidden")) }
            w = back

            // ---- invariants ----
            val l = l()
            if (l.total != w.accounts.sumOf { l.balance(it.id) }) anomaly("total-sum", today, "")
            for (a in w.accounts) {
                val mine = myBal(w, a.id, today); val led = l.nativeCash(a.id)
                if (mine != led) anomaly("ledger-vs-recompute:${a.id}", today, "ledger $led mine $mine")
                if (a.kind == AccountKind.CARD) continue
                val free = l.free(a.id); val set = l.savingsOf(a.id); val bal = l.balance(a.id)
                if (free + set != bal) anomaly("free+setaside!=balance:${a.id}", today, "free $free set $set bal $bal")
                if (l.goalIn(a.id) > max(0, bal)) anomaly("goal-money>balance:${a.id}", today, "goalIn ${l.goalIn(a.id)} bal $bal")
                if (a.id == "k1") { if (free < 0 && prevFree >= 0 && !k1Out) anomaly("free-went-negative-without-k1-outflow", today, "free $free goalIn ${l.goalIn("k1")} saved ${l.savedPart("k1")} txs today: " + w.txs.filter { it.date == today && (it.accountId == "k1" || it.toAccountId == "k1") }.joinToString { "${it.kind} ${it.amountCents} ${it.title}" }); if (free < 0 && prevFree >= 0 && k1Out && "neg-free-example" !in firstSeen) anomaly("neg-free-example", today, w.txs.filter { it.date == today && (it.accountId == "k1" || it.toAccountId == "k1") }.joinToString { "${it.kind} ${it.amountCents} ${it.title}" } + " | free $free goalIn ${l.goalIn("k1")}"); prevFree = free }
                if (a.savings == SavingsMode.PART && free < 0) anomaly("negative-free:${a.id}", today, "free $free bal $bal saved ${l.savedPart(a.id)} goalIn ${l.goalIn(a.id)}")
            }
            for (g in w.goals) { val s = Goals.shown(l, g); if (s > g.targetCents || s < 0) anomaly("goal-shown-range", today, "${g.name} $s") }
            // goal slices per account never above what is set aside there
            val ms = l.monthStats(YearMonth.from(today))
            val sumCats = ms.byCategory.sumOf { it.spentCents }
            if (sumCats != ms.spentCents) anomaly("month-cats!=spent", today, "cats $sumCats spent ${ms.spentCents}")
            val m = YearMonth.from(today)
            val myOut = w.txs.filter { !it.date.isAfter(today) && l.inMonth(it, m) && it.kind == TxKind.OUT }.sumOf { it.amountCents }
            val myBack = w.txs.filter { !it.date.isAfter(today) && l.inMonth(it, m) && l.isRefund(it) }.sumOf { it.amountCents }
            if (max(0, myOut - myBack) != ms.spentCents) anomaly("month-spent-recompute", today, "mine ${max(0, myOut - myBack)} stats ${ms.spentCents}")

            // ---- backups: every Sunday, each option; compare what a restore would show ----
            if (today.dayOfWeek.value == 7) {
                for ((label, scope) in listOf("everything" to 0, "thisMonth" to 1, "balances" to 2)) {
                    val r = WalletJson.read(Backup.text(w, today, scope), today)
                    val lr = Ledger(r, today)
                    fun diff(k: String, a: Any?, b: Any?) { if (a != b) { val key = "$label:$k"; if (key !in backupDiffs) backupDiffs[key] = "$today: live=$a restored=$b" ; counts["backup-$key"] = (counts["backup-$key"] ?: 0) + 1 } }
                    for (a in w.accounts) { diff("balance:${a.id}", l.balance(a.id), lr.balance(a.id)); diff("savedPart:${a.id}", l.savedPart(a.id), lr.savedPart(a.id)); diff("goalIn:${a.id}", l.goalIn(a.id), lr.goalIn(a.id)); diff("free:${a.id}", l.free(a.id), lr.free(a.id)) }
                    diff("total", l.total, lr.total); diff("spendable", l.spendable, lr.spendable); diff("openOwed", l.openOwedCents, lr.openOwedCents); diff("openPlanned", l.openPlannedCents, lr.openPlannedCents)
                    for (g in w.goals) { val rg = r.goals.firstOrNull { it.id == g.id }; diff("goal:${g.name}:progress", Goals.progress(l, g), rg?.let { Goals.progress(lr, it) }); diff("goal:${g.name}:held", Goals.held(l, g), rg?.let { Goals.held(lr, it) }) }
                    diff("goals", w.goals, r.goals); diff("recurring", w.recurring, r.recurring); diff("categories", w.categories, r.categories); diff("learned", w.learned, r.learned)
                    diff("settings", w.settings.copy(travelStartDate = null), r.settings.copy(travelStartDate = null)); diff("cards", w.cards, r.cards)
                    diff("hidden(open items)", w.hidden.filter { it.startsWith("o:") || it.startsWith("p:") }.filter { k -> (w.owed.any { "o:${it.id}" == k && !it.done }) || (w.planned.any { "p:${it.id}" == k && !it.done }) }.toSet(),
                        r.hidden.filter { it.startsWith("o:") || it.startsWith("p:") }.toSet())
                    val mNow = YearMonth.from(today)
                    diff("monthStats.spent", l.monthStats(mNow).spentCents, lr.monthStats(mNow).spentCents)
                    diff("monthStats.income", l.monthStats(mNow).incomeCents, lr.monthStats(mNow).incomeCents)
                    diff("monthStats.saved", l.monthStats(mNow).savedCents, lr.monthStats(mNow).savedCents)
                    diff("tripSpent", l.tripSpent, lr.tripSpent)
                    diff("waitingAskFirst", AskFirst.waiting(w, today).map { it.id }, AskFirst.waiting(r, today).map { it.id })
                    // restore idempotence: backup of the restored data again
                    val r2 = WalletJson.read(Backup.text(r, today, scope), today)
                    if (WalletJson.write(r2) != WalletJson.write(r) && scope == 0) anomaly("backup-twice", today, label)
                }
                // once a year really restore a balances-only safety copy and live on with it
                if (today.monthValue == 6 && today.dayOfMonth <= 7) { w = WalletJson.read(Backup.text(w, today, 2), today); anomaly("info:restored-balances-only", today, "continued from a scope 2 copy") }
            }
            if (YearMonth.from(today) != prevMonth) prevMonth = YearMonth.from(today)
            today = today.plusDays(1)
        }
        val l = l()
        out.append("days=$days txs=${w.txs.size} goals=${w.goals.size} owed=${w.owed.size} ms=${System.currentTimeMillis() - t0}\n")
        out.append("end: total=${l.total} spendable=${l.spendable} " + w.accounts.joinToString { "${it.id}=${l.nativeCash(it.id)}/saved ${l.savedPart(it.id)}/goal ${l.goalIn(it.id)}/free ${l.free(it.id)}" } + "\n")
        for (g in w.goals) out.append("goal ${g.name} held=${Goals.held(l, g)} progress=${Goals.progress(l, g)} done=${g.done} kept=${g.keptCents}/${g.keptMonth}\n")
        out.append("undo=${counts["undo"]}\n--- anomalies (first day, count) ---\n")
        for ((k, v) in firstSeen) out.append("$k x${counts[k]}: $v\n")
        out.append("--- backup/restore differences (first day, count) ---\n")
        for ((k, v) in backupDiffs) out.append("$k x${counts["backup-$k"]}: $v\n")
        File("/tmp/A11-out/sim.txt").writeText(out.toString())
    }
}
