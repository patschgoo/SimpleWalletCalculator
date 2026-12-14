package app.simplewallet.core

import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import kotlin.random.Random

/**
 * A12 audit C4: seeded long-run simulation driving the real core (Ops, Goals, Cash, Stocks, Partner, Bulk, BankCsv,
 * Backup, WalletJson) through ~1000 days of daily use on two phones. Invariants are checked after every day;
 * the first failure of each invariant is reported with seed and day. Run: -Da12.seed=N (default 1..5).
 */
class A12SimTest {
    class Fail(val inv: String, val day: LocalDate, val step: String, val detail: String)

    class Sim(val seed: Long, val log: StringBuilder) {
        val rnd = Random(seed)
        val start: LocalDate = LocalDate.of(2024, 3, 1)
        val end: LocalDate = LocalDate.of(2026, 12, 13)   // core uses LocalDate.now() in places: stay <= real today
        var clockA = 1_709_280_000_000L
        var clockB = clockA + 90_000            // B's clock runs 90 s ahead
        val fails = LinkedHashMap<String, Fail>()
        var lastStep = ""
        var cashUntracked = 0                    // cash entries booked without bills (by design: count is then 'not tracked')
        var events = HashMap<String, Int>()
        fun ev(k: String) { events[k] = (events[k] ?: 0) + 1 }

        lateinit var a: WalletData
        lateinit var b: WalletData
        var buyGoal = ""; var monthGoal = ""; var accGoal = ""; var cashGoal = ""

        fun setup() {
            a = WalletData(
                accounts = listOf(
                    Account("giro", "Giro", AccountKind.BANK, SavingsMode.PART, openingCents = 300_000),
                    Account("tg", "Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, openingCents = 500_000),
                    Account("cash", "Bargeld", AccountKind.CASH, SavingsMode.PART, openingCents = 10_000),
                    Account("depot", "Depot", AccountKind.DEPOT, SavingsMode.NONE, openingCents = 20_000, stocks = listOf(Stock("s1", "ETF", 10.0, 5_000))),
                    Account("card", "Visa", AccountKind.CARD, SavingsMode.NONE, payFromId = "giro", payDay = 28, paidMonth = "2024-02"),
                    Account("joint", "Gemeinsam", AccountKind.BANK, SavingsMode.PART, openingCents = 100_000)
                ), categories = Defaults.categories, nextId = 100, lastSeenMonth = "2024-03",
                settings = Settings(monthStart = 25, rates = mapOf("USD" to 1.08), limitCountsRecurring = true, defaultAccountId = "giro")
            )
            a = Cash.setCounts(a, "cash", mapOf(5000 to 1, 2000 to 2, 1000 to 1), emptyMap(), start)
            a = Ops.addRecurring(a, Recurring("", "Gehalt", 300_000, 1, RepeatUnit.MONTH, LocalDate.of(2024, 3, 25), "giro", 0, income = true, categoryId = MoneyIn.SALARY, ask = false))
            a = Ops.addRecurring(a, Recurring("", "Miete", 90_000, 1, RepeatUnit.MONTH, LocalDate.of(2024, 4, 1), "giro", 0, categoryId = "home"))
            a = Ops.addRecurring(a, Recurring("", "Spotify", 1_799, 1, RepeatUnit.MONTH, LocalDate.of(2024, 3, 15), "card", 0, categoryId = "subs"))
            a = Ops.addRecurring(a, Recurring("", "Handy", 2_000, 1, RepeatUnit.MONTH, LocalDate.of(2024, 3, 5), "joint", 0, categoryId = "tel"))
            a = Goals.add(a, "Urlaub", 400_000, null, null, 1); buyGoal = a.goals.last().id
            a = Goals.setPayday(a, buyGoal, 20_000, null, "giro")
            a = Goals.add(a, "Monat", 15_000, null, "giro", 2, monthly = true); monthGoal = a.goals.last().id
            a = Goals.add(a, "Notgroschen", 2_000_000, null, "tg", 3); accGoal = a.goals.last().id
            a = Goals.add(a, "Bar-Reserve", 5_000, null, null, 4); cashGoal = a.goals.last().id
            a = Partner.setAccount(Partner.start(a, "Pat"), "joint", true)
            b = WalletData(accounts = listOf(Account("bg", "B Giro", openingCents = 200_000)), categories = Defaults.categories, nextId = 9000, lastSeenMonth = "2024-03", settings = Settings(defaultAccountId = "bg"))
            b = Partner.join(b, Partner.Pairing(a.share!!.me, ByteArray(32), "Pat"), "Sam")
            sync(start)
        }

        fun jointB() = b.accounts.firstOrNull { it.shareId == a.accounts.first { x -> x.id == "joint" }.shareId }?.id

        fun sync(day: LocalDate) {
            lastStep = "sync"
            clockA += 1000; clockB += 1000
            val (a1, pa) = Partner.packet(a, clockA, day)
            val rb = Partner.apply(b, pa, clockB)
            require(rb.error == null) { "B apply: ${rb.error}" }
            b = Goals.automatic(rb.data, day).first
            val (b2, pb) = Partner.packet(b, clockB, day); b = b2
            val ra = Partner.apply(a1, pb, clockA + 1)
            require(ra.error == null) { "A apply: ${ra.error}" }
            a = Goals.automatic(ra.data, day).first      // what vm.update -> protectGoals does after an incoming packet
            ev("sync")
        }

        fun user(step: String, f: (WalletData) -> WalletData, day: LocalDate) {
            lastStep = step
            val before = a
            val after = f(a)
            // The app runs protectGoals (Goals.automatic) after every change (vm.update).
            a = Goals.automatic(after, day).first
            ev(step)
            cashStep(day, step, before)
        }

        fun cashBills(amount: Long, dir: Int): CashBills? = Cash.guess(a.accounts.first { it.id == "cash" }, amount, dir)

        fun dayActions(day: LocalDate) {
            clockA += 3_600_000; clockB += 3_600_000
            // App start of the day
            lastStep = "refreshDay"
            a = Goals.automatic(Ops.processCards(Ops.processRecurring(a, day), day), day).first
            if (day.dayOfMonth == 28 && Ledger(a, day).balanceOn("card", day) < 0L) fail("cardPaid", day, a.txs.filter { (it.accountId == "card" || it.toAccountId == "card") && !it.date.isBefore(day.minusDays(3)) }.map { "${it.id} ${it.kind} ${it.amountCents} ${it.date} '${it.title}' ref=${it.refundOf}" }.toString() + " ")
            if (day.dayOfMonth == 28 && false) fail("cardPaid", day, "card balance on pay day right after processCards: ${Ledger(a, day).balanceOn("card", day)}")
            Ops.pendingWrapUp(a, day)?.let { w -> a = if (rnd.nextBoolean()) Ops.applyWrapUp(a, w, day) else Ops.dismissWrapUp(a, day); ev("wrapUp") }
            b = Ops.processRecurring(b, day)
            val n = 1 + rnd.nextInt(3)
            repeat(n) {
                val r = rnd.nextInt(100)
                when {
                    r < 40 -> { val amt = 300L + rnd.nextInt(7000); val acct = listOf("giro", "giro", "card", "joint").random(rnd)
                        user("spend", { Ops.addTx(it, Tx(0, TxKind.OUT, amt, "Laden ${rnd.nextInt(50)}", acct, day, categoryId = listOf("groc", "eat", "shop", "fuel").random(rnd), tags = if (rnd.nextInt(10) == 0) listOf("Urlaub") else emptyList())).first }, day) }
                    r < 52 -> { val amt = 100L + rnd.nextInt(3000); val bills = cashBills(amt, -1)
                        if (bills != null) user("cashSpend", { Ops.addTx(it, Tx(0, TxKind.OUT, amt, "Bäcker", "cash", day, categoryId = "groc", bills = bills)).first }, day)
                        else { val w = 5_000L * (1 + rnd.nextInt(4)); user("atm", { Ops.addTx(it, Tx(0, TxKind.MOVE, w, "Automat", "giro", day, toAccountId = "cash", bills = cashBills(w, 1))).first }, day) } }
                    r < 56 -> { val p = a.txs.filter { it.kind == TxKind.OUT && it.refundOf == null && it.categoryId != null && it.accountId != "cash" && it.sid == null && it.date.isAfter(day.minusDays(40)) }.randomOrNull(rnd)
                        if (p != null) { val back = minOf(p.amountCents, Ledger(a, day).refundable().firstOrNull { it.id == p.id }?.let { p.amountCents - Ledger(a, day).refundedFor(p.id) } ?: 0L)
                            if (back > 0) user("refund", { Ops.addTx(it, Tx(0, TxKind.IN, back, "${p.title} zurück", p.accountId, day, categoryId = p.categoryId, refundOf = p.id)).first }, day) } }
                    r < 61 -> { val t = a.txs.filter { it.kind == TxKind.OUT && it.accountId != "cash" && !it.ro && it.trade == null && it.sourceId == null }.randomOrNull(rnd)
                        if (t != null) user("edit", { Ops.updateTx(it, t.copy(amountCents = t.amountCents + rnd.nextInt(-200, 200).toLong().coerceAtLeast(1 - t.amountCents))) }, day) }
                    r < 64 -> { val t = a.txs.filter { (it.kind == TxKind.OUT || it.kind == TxKind.IN) && it.trade == null && it.sourceId == null && !it.ro && !(it.accountId == "cash" && it.bills == null) }.randomOrNull(rnd)
                        if (t != null) user("delete", { Ops.deleteTx(it, t.id) }, day) }
                    r < 67 -> { val amt = 1_000L * (1 + rnd.nextInt(30)); val (f, to) = if (rnd.nextBoolean()) "giro" to "tg" else "tg" to "giro"
                        user("move", { Ops.addTx(it, Tx(0, TxKind.MOVE, amt, "Umbuchen", f, day, toAccountId = to)).first }, day) }
                    r < 69 -> { val target = Ledger(a, day).nativeBalance("giro") + rnd.nextInt(-3000, 3000)
                        user("correctBalance", { Ops.correctBalance(it, "giro", target, day, asEntry = rnd.nextBoolean()) }, day) }
                    r < 71 -> { val c = a.accounts.first { it.id == "cash" }
                        // Count the cash; sometimes a coin is missing (becomes "Cash spent")
                        val spend = c.cashSpend.toMutableMap(); if (rnd.nextBoolean()) spend.entries.firstOrNull { it.value > 0 }?.let { spend[it.key] = it.value - 1 }
                        user("cashCount", { Cash.saveCount(it, "cash", spend, c.cashSaved, true, day) }, day) }
                    r < 74 -> { val g = listOf(buyGoal, monthGoal, accGoal).random(rnd); val amt = 1_000L * (1 + rnd.nextInt(20))
                        user("goalPutIn", { Goals.putIn(it, g, amt, if (g == accGoal) "giro" else listOf("giro", "joint").random(rnd), day) }, day) }
                    r < 75 -> { val amt = 1_000L * (1 + rnd.nextInt(5)); val pieces = cashBills(amt, -1)?.takeIf { it.change.isEmpty() }?.paid
                        if (pieces != null) user("cashGoalPutIn", { Goals.putIn(it, cashGoal, amt, "cash", day, pieces) }, day) }
                    r < 77 -> { val g = listOf(buyGoal, cashGoal).random(rnd); val held = Goals.held(Ledger(a, day), a.goals.first { it.id == g })
                        if (held > 0) { val amt = minOf(held, 1_000L * (1 + rnd.nextInt(10)))
                            user("goalTakeOut", { Goals.takeOut(it, g, amt, null, day) }, day) } }
                    r < 78 -> { if (rnd.nextBoolean()) user("buy", { Stocks.buy(it, "depot", "s1", 1.0, 5_000L + rnd.nextInt(1000), 99, day, "${day}T10:00", "giro", 6_000) }, day)
                        else if ((a.accounts.first { it.id == "depot" }.stocks.firstOrNull()?.shares ?: 0.0) >= 1.0) user("sell", { Stocks.sell(it, "depot", "s1", 1.0, 5_200, 99, 30, day, "${day}T10:00") }, day) }
                    r < 79 -> user("dividend", { Stocks.dividend(it, "depot", "s1", 150, "depot", day, "Dividende") }, day)
                    r < 81 -> { if (rnd.nextBoolean()) user("lend", { Ops.lend(it, "Max", 2_000, "giro", day) }, day)
                        else a.owed.firstOrNull { !it.done }?.let { o -> user("settle", { Ops.settleOwed(it, o.id, day) }, day) } }
                    r < 82 -> { val sel = a.txs.filter { it.kind == TxKind.OUT && it.accountId == "giro" }.shuffled(rnd).take(3).map { it.id }.toSet()
                        user("bulkCategory", { Bulk.setCategory(it, sel, "other").first }, day) }
                    r < 83 -> { val sel = a.txs.filter { it.kind == TxKind.OUT && it.accountId == "giro" && it.sourceId == null }.shuffled(rnd).take(2).map { it.id }.toSet()
                        user("bulkAccount", { Bulk.setAccount(it, sel, "card").first }, day) }
                    else -> {}
                }
            }
            // Trip: two weeks in the USA with card payments typed in dollars.
            if (day == LocalDate.of(2025, 7, 1)) user("tripOn", { Ops.setTravel(it, true, day).first.copy(settings = it.settings.copy(travelMode = true, tripCurrency = "USD", travelStartDate = day)) }, day)
            if (day.isAfter(LocalDate.of(2025, 7, 1)) && day.isBefore(LocalDate.of(2025, 7, 15))) {
                val usd = 1_000L + rnd.nextInt(8_000); user("tripSpend", { Ops.addTx(it, Tx(0, TxKind.OUT, Math.round(usd / 1.08), "Diner", "card", day, categoryId = "eat", fx = Fx("USD", usd, 1.08))).first }, day)
            }
            if (day == LocalDate.of(2025, 7, 15)) user("tripOff", { Ops.setTravel(it, false, day).first }, day)
            // Partner phone: spends on the joint account, sometimes edits or deletes one, sometimes a refund.
            val jb = jointB()
            if (jb != null) {
                if (rnd.nextInt(100) < 35) { val amt = 500L + rnd.nextInt(5000); b = Ops.addTx(b, Tx(0, TxKind.OUT, amt, "Sam Einkauf", jb, day, categoryId = "groc")).first }
                if (rnd.nextInt(100) < 5) b.txs.filter { it.accountId == jb && it.kind == TxKind.OUT && !it.ro }.randomOrNull(rnd)?.let { t -> b = Ops.updateTx(b, t.copy(amountCents = t.amountCents + 100)) }
                if (rnd.nextInt(100) < 2) b.txs.filter { it.accountId == jb && (it.kind == TxKind.OUT) && !it.ro }.randomOrNull(rnd)?.let { t -> b = Ops.deleteTx(b, t.id) }
            }
            // Concurrent edit on both copies of the same shared entry between syncs.
            if (rnd.nextInt(100) < 3 && jb != null) {
                val t = a.txs.filter { it.accountId == "joint" && it.kind == TxKind.OUT && !it.ro }.randomOrNull(rnd)
                if (t != null) { val sid = t.sid ?: "${a.share!!.me}:${t.id}"
                    val tb = if (t.sid == null) b.txs.firstOrNull { it.sid == sid } else b.txs.firstOrNull { "${b.share!!.me}:${it.id}" == sid }
                    if (tb != null) { a = Ops.updateTx(a, t.copy(amountCents = t.amountCents + 11)); b = Ops.updateTx(b, tb.copy(amountCents = tb.amountCents + 22)); ev("concurrentEdit") } }
            }
            // CSV import midway: last 30 days of the Giro statement (already-booked lines must be skipped) + 3 new lines.
            if (day == LocalDate.of(2025, 9, 10)) {
                lastStep = "csvImport"
                val lines = a.txs.filter { it.accountId == "giro" && !it.date.isBefore(day.minusDays(30)) && (it.kind == TxKind.OUT || it.kind == TxKind.IN || it.kind == TxKind.BILL) }
                    .map { "${it.date.dayOfMonth.toString().padStart(2, '0')}.${it.date.monthValue.toString().padStart(2, '0')}.${it.date.year};${it.title};Kartenzahlung;${if (it.kind == TxKind.IN) "" else "-"}${it.amountCents / 100},${(it.amountCents % 100).toString().padStart(2, '0')}" } +
                    listOf("05.09.2025;Max Mustermann;Danke fürs Essen;25,00", "06.09.2025;Unbekannt GmbH;Gutschrift 4711;13,37", "07.09.2025;Bäckerei Schmidt;Kartenzahlung;-4,20")
                val csv = "Buchungstag;Beguenstigter/Zahlungspflichtiger;Verwendungszweck;Betrag\n" + lines.joinToString("\n")
                val parsed = BankCsv.parse(csv)
                val plan = BankCsv.plan(a, parsed.lines, "giro")
                val before = a
                val held0 = Goals.held(Ledger(a, day), a.goals.first { it.id == buyGoal })
                user("csvImport", { BankCsv.apply(it, plan, "giro").first }, day)
                val added = a.txs.filter { t -> before.txs.none { it.id == t.id } }
                log.appendLine("  [seed $seed] CSV import $day: ${parsed.lines.size} lines, planned new=${plan.count { it.skip == BankCsv.Skip.NONE }}, dup=${plan.count { it.skip == BankCsv.Skip.DUPLICATE }}, recurring=${plan.count { it.skip == BankCsv.Skip.RECURRING }}; added: ${added.filter { it.kind != TxKind.GOAL }.joinToString { "${it.kind} ${it.amountCents} '${it.title}' cat=${it.categoryId}" }}; buy-goal held ${held0} -> ${Goals.held(Ledger(a, day), a.goals.first { it.id == buyGoal })} (payday fills from import: ${added.count { it.kind == TxKind.GOAL }})")
            }
            // Backup + restore midway (Everything), like Settings › Restore: read, then recurring/cards booked.
            if (day == LocalDate.of(2025, 12, 31)) {
                lastStep = "backupRestore"
                val m0 = A12Metrics.of(a, day).toString()
                val r = WalletJson.readReport(Backup.text(a, day, 0), day)
                a = Ops.processCards(Ops.processRecurring(r.data, day), day)
                val m1 = A12Metrics.of(a, day).toString()
                if (m0 != m1 || r.skipped > 0) run {
                    val j0 = org.json.JSONObject(m0); val j1 = org.json.JSONObject(m1); val dd = mutableListOf<String>()
                    fun df(p: String, x: Any?, y: Any?) { if (x is org.json.JSONObject && y is org.json.JSONObject) (x.keySet() + y.keySet()).forEach { k -> df("$p.$k", x.opt(k), y.opt(k)) } else if (x.toString() != y.toString()) dd += "$p: $x -> $y" }
                    df("", j0, j1)
                    val booked = a.txs.filter { t -> r.data.txs.none { it.id == t.id } }.map { "${it.kind} ${it.amountCents} '${it.title}' ${it.date}" }
                    val sameData = r.data == a
                    if (dd.isEmpty() && r.skipped == 0) return@run
                    fail("restoreSame", day, "skipped=${r.skipped} diffs=$dd; entries booked by the import path: $booked; WalletData equal before import-path processing=${WalletJson.write(r.data) == WalletJson.write(WalletJson.read(Backup.text(r.data, day, 0), day))}")
                }
                ev("backupRestore")
            }
            if (day.dayOfMonth % 3 == 0) sync(day)
        }

        fun untracked(d: WalletData) = d.txs.filter { t -> Cash.sides(d, t).isNotEmpty() && (t.bills == null || t.bills.missing) && t.kind != TxKind.SAVE && t.kind != TxKind.GOAL && t.title != "Cash spent" && t.title != "Cash received" }
        fun cashStep(day: LocalDate, step: String, before: WalletData) {
            if ("cashMatchesStep" in fails || untracked(a).isNotEmpty()) return
            val c = a.accounts.first { it.id == "cash" }; val bal = Ledger(a, day).nativeBalance("cash")
            if (Cash.counted(c) != bal) {
                val c0 = before.accounts.first { it.id == "cash" }
                fails["cashMatchesStep"] = Fail("cashMatchesStep", day, step, "before: counted ${Cash.counted(c0)} bal ${Ledger(before, day).nativeBalance("cash")} spend=${c0.cashSpend} saved=${c0.cashSaved}; after: counted ${Cash.counted(c)} bal $bal spend=${c.cashSpend} saved=${c.cashSaved}; new/changed cash txs: ${a.txs.filter { t -> before.txs.none { it == t } && Cash.sides(a, t).isNotEmpty() || (t.kind == TxKind.GOAL && t.accountId == "cash" && before.txs.none { it.id == t.id }) }.map { "${it.kind} ${it.amountCents} '${it.title}' ${it.bills}" }}")
            }
        }

        fun fail(inv: String, day: LocalDate, detail: String) {
            if (inv !in fails) fails[inv] = Fail(inv, day, lastStep, detail)
        }

        fun check(day: LocalDate) {
            val l = Ledger(a, day)
            // I1 total = sum of accounts; total = openings + external flows + stock value (MOVE/SAVE/GOAL are neutral).
            val sum = a.accounts.sumOf { l.balance(it.id) }
            if (l.total != sum) fail("totalIsSum", day, "total ${l.total} sum ${sum}")
            val booked = a.txs.filter { !it.date.isAfter(day) }
            val ext = booked.sumOf { t -> when (t.kind) { TxKind.OUT, TxKind.BILL, TxKind.LEND -> -t.amountCents; TxKind.IN, TxKind.REPAY, TxKind.ADJ, TxKind.TRADE -> t.amountCents; else -> 0L } }
            val expect = a.accounts.sumOf { it.openingCents } + ext + a.accounts.sumOf { acc -> acc.stocks.sumOf { it.valueCents } }
            if (l.totalOn(day) != expect) fail("noDrift", day, "totalOn ${l.totalOn(day)} vs openings+flows+stocks $expect")
            // I2 goal money counted once
            val heldSum = a.goals.filter { Goals.holdsMoney(it) }.sumOf { Goals.held(l, it) - (if (Goals.isBuy(it)) it.potCents else 0) }
            val inAccounts = a.accounts.sumOf { l.goalIn(it.id) }
            if (heldSum != inAccounts) fail("goalOnce", day, "goals hold $heldSum, accounts mark $inAccounts")
            a.accounts.filter { it.kind != AccountKind.CARD }.forEach { acc -> if (l.goalIn(acc.id) > maxOf(0, l.balance(acc.id))) fail("goalWithinAccount", day, "${acc.id}: goal ${l.goalIn(acc.id)} > balance ${l.balance(acc.id)}") }
            // I3 ids unique
            val ids = a.txs.map { it.id }
            if (ids.size != ids.toSet().size) fail("txIdsUnique", day, "dupes ${ids.groupBy { it }.filter { it.value.size > 1 }.keys}")
            val others = a.goals.map { it.id } + a.owed.map { it.id } + a.planned.map { it.id } + a.recurring.map { it.id }
            if (others.size != others.toSet().size) fail("idsUnique", day, "dupes")
            if ((ids.maxOrNull() ?: 0) >= a.nextId) fail("nextId", day, "nextId ${a.nextId} <= max ${ids.maxOrNull()}")
            // I4 cash counts never negative, and equal the cash balance while every cash entry has bills
            val c = a.accounts.first { it.id == "cash" }
            if ((c.cashSpend.values + c.cashSaved.values).any { it < 0 }) fail("cashNonNegative", day, "${c.cashSpend}")
            val untracked = untracked(a)
            val cb = l.nativeBalance("cash")
            if (untracked.isEmpty() && Cash.counted(c) != cb) fail("cashMatches", day, "counted ${Cash.counted(c)} balance $cb (spend ${c.cashSpend} saved ${c.cashSaved}) last=${a.txs.filter { Cash.sides(a, it).isNotEmpty() }.takeLast(3).map { "${it.kind} ${it.amountCents} ${it.bills}" }}")
            if (untracked.isNotEmpty() && "cashUntracked" !in fails) fails["cashUntracked"] = Fail("cashUntracked(info)", day, lastStep, untracked.take(3).map { "${it.kind} ${it.title} ${it.amountCents} ${it.bills}" }.toString())
            // I5 card paid off in full on its pay day
            val card = a.accounts.first { it.id == "card" }
            val due = YearMonth.from(day).atDay(28)

            // I6 dates in range
            if (a.txs.any { it.date.year !in 2024..2027 }) fail("dates", day, "out of range")
        }

        fun checkPartner(day: LocalDate) {
            val jb = jointB() ?: return
            val la = Ledger(a, day); val lb = Ledger(b, day)
            val ea = a.txs.filter { (it.accountId == "joint" || it.toAccountId == "joint") && it.kind != TxKind.GOAL && it.kind != TxKind.SAVE }.map { Triple(it.title, it.amountCents, it.date) }.sortedBy { it.toString() }
            val eb = b.txs.filter { (it.accountId == jb || it.toAccountId == jb) && it.kind != TxKind.GOAL && it.kind != TxKind.SAVE }.map { Triple(it.title, it.amountCents, it.date) }.sortedBy { it.toString() }
            if (la.nativeBalance("joint") != lb.nativeBalance(jb) || ea.map { it.first to it.third } != eb.map { it.first to it.third })
                fail("partnerConverged", day, "joint A=${la.nativeBalance("joint")} (${ea.size}) B=${lb.nativeBalance(jb)} (${eb.size}); A-only=${(ea - eb.toSet()).take(4)} B-only=${(eb - ea.toSet()).take(4)}")
        }

        fun run(): List<Fail> {
            setup()
            var day = start
            var maxMs = 0L
            while (!day.isAfter(end)) {
                val t0 = System.nanoTime()
                try { dayActions(day) } catch (e: Exception) { fail("noCrash", day, "${e.javaClass.simpleName}: ${e.message} at ${e.stackTrace.take(3)}") }
                maxMs = maxOf(maxMs, (System.nanoTime() - t0) / 1_000_000)
                check(day)
                if (day.dayOfMonth % 3 == 0) checkPartner(day)
                day = day.plusDays(1)
            }
            // Final: save -> load -> save idempotent on both phones
            for ((n, d) in listOf("A" to a, "B" to b)) { val w = WalletJson.write(d); val d2 = WalletJson.read(w, end); val w2 = WalletJson.write(d2)
                if (w2 != w) { val o1 = org.json.JSONObject(w); val o2 = org.json.JSONObject(w2)
                    val keys = o1.keySet().filter { o1.get(it).toString() != o2.opt(it).toString() }
                    val txd = if ("txs" in keys) (0 until o1.getJSONArray("txs").length()).map { o1.getJSONArray("txs").getJSONObject(it).toString() }.toSet().let { s1 -> val s2 = (0 until o2.getJSONArray("txs").length()).map { o2.getJSONArray("txs").getJSONObject(it).toString() }.toSet(); "only-before=${(s1 - s2).take(2)} only-after=${(s2 - s1).take(2)}" } else ""
                    fail("idempotent$n", end, "re-save differs in $keys (data equal=${d == d2}) $txd") } }
            log.appendLine("  [seed $seed] end: A txs=${a.txs.size} B txs=${b.txs.size} total=${Ledger(a, end).total} cash=${Ledger(a, end).nativeBalance("cash")} counted=${Cash.counted(a.accounts.first { it.id == "cash" })} goals=${a.goals.map { it.name + ":" + Goals.held(Ledger(a, end), it) }} slowest day ${maxMs} ms, events=${events.toSortedMap()}")
            return fails.values.toList()
        }
    }

    @Test fun simulate() {
        val seeds = System.getProperty("a12.seed")?.split(",")?.map { it.trim().toLong() } ?: listOf(1L, 2L, 3L, 4L, 5L)
        val log = StringBuilder("A12 C4 long-run simulation, core at 16f780a, days 2024-03-01..2026-12-13, seeds $seeds\n")
        for (s in seeds) {
            val fails = Sim(s, log).run()
            log.appendLine("seed $s: " + (if (fails.isEmpty()) "ALL INVARIANTS HELD" else "${fails.size} invariant(s) broke"))
            fails.forEach { log.appendLine("   FIRST ${it.inv} on ${it.day} after step '${it.step}': ${it.detail}") }
        }
        println(log)
        File("/home/claude/repo/project-audit/evidence/A12/c4_simulation.txt").writeText(log.toString())
    }
}
