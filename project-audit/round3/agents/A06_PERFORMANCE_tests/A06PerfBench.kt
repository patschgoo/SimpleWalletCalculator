package app.simplewallet.core

import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import kotlin.random.Random

/**
 * A06 (round 3) scratch benchmark: synthetic 3-year wallets, timing of the pure-Kotlin work the app does
 * per change (save path), per screen (Home/Budget), per background job (reminders, widget, tile) and on load.
 * JVM desktop numbers; a mid-range phone is typically several times slower (ART, slower cores).
 */
class A06PerfBench {
    private val today = LocalDate.of(2026, 12, 10)

    fun wallet(perDay: Int, keep: Boolean = false, seed: Int = 1): WalletData {
        val rnd = Random(seed)
        var d = Ops.finishSetup(
            WalletData.fresh(today),
            listOf(
                Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000),
                Ops.SetupAccount("Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, 820_000),
                Ops.SetupAccount("Bargeld", AccountKind.CASH, SavingsMode.PART, 20_000),
                Ops.SetupAccount("Zweitkonto", AccountKind.BANK, SavingsMode.PART, 50_000),
                Ops.SetupAccount("Depot", AccountKind.DEPOT, SavingsMode.NONE, 0)
            ),
            if (keep) LimitMode.KEEP else LimitMode.SPEND, if (keep) 100_000 else 150_000
        )
        // A USD account, as a traveller would have.
        d = d.copy(accounts = d.accounts + Account("a900", "USD Konto", AccountKind.BANK, SavingsMode.PART, 40_000, currency = "USD"),
            settings = d.settings.copy(rates = mapOf("USD" to 1.08), currencies = setOf("USD"), multiCurrency = true))
        val giro = d.accounts[0].id; val tg = d.accounts[1].id; val cash = d.accounts[2].id
        val accts = d.accounts.filter { it.kind != AccountKind.DEPOT }.map { it.id }
        val spendCats = d.categories.filter { !it.isIncome }.map { it.id }
        val shops = listOf("REWE", "Aldi", "Edeka", "Lidl", "Amazon", "DM", "Tankstelle", "Bäcker", "Apotheke", "Kino", "Restaurant", "Spotify", "Bahn", "Mediamarkt")
        d = Goals.add(d, "Laptop", 150_000, null, null, 0xFF22C55E)
        d = Goals.add(d, "Urlaub", 300_000, null, null, 0xFF22C55E)
        d = Goals.add(d, "Every month", 20_000, null, null, 0xFF22C55E, monthly = true)
        val goalIds = d.goals.map { it.id }
        val txs = ArrayList<Tx>()
        var id = 10_000L
        var day = today.minusYears(3)
        while (!day.isAfter(today)) {
            repeat(perDay) {
                val a = if (rnd.nextInt(5) == 0) cash else accts[rnd.nextInt(accts.size)]
                txs += Tx(id++, TxKind.OUT, 100L + rnd.nextLong(8_000), shops[rnd.nextInt(shops.size)] + " " + rnd.nextInt(100), a, day, categoryId = spendCats[rnd.nextInt(spendCats.size)])
            }
            if (day.dayOfMonth == 1) {
                txs += Tx(id++, TxKind.IN, 320_000, "Lohn", giro, day, categoryId = MoneyIn.SALARY)
                repeat(10) { k -> txs += Tx(id++, TxKind.BILL, 1_000L + k * 2_000, "Abo $k", giro, day, sourceId = "r$k") }
                txs += Tx(id++, TxKind.MOVE, 50_000, "Sparen", giro, day, toAccountId = tg)
                txs += Tx(id++, TxKind.SAVE, 10_000, "Rücklage", giro, day)
                goalIds.forEachIndexed { gi, g -> txs += Tx(id++, TxKind.GOAL, 5_000L + gi * 1_000, "Goal", giro, day, sourceId = g) }
            }
            if (day.dayOfWeek.value == 5) txs += Tx(id++, TxKind.MOVE, 10_000, "Abheben", giro, day, toAccountId = cash)
            day = day.plusDays(1)
        }
        // Some future-dated entries, recurring, planned, owed, learned words, hidden items.
        repeat(10) { k -> txs += Tx(id++, TxKind.OUT, 5_000, "Später $k", giro, today.plusDays(k + 2L), categoryId = spendCats[0]) }
        val recs = (0 until 15).map { k -> Recurring("r$k", "Abo $k", 1_000L + k * 2_000, 1, RepeatUnit.MONTH, YearMonth.from(today).plusMonths(1).atDay(1), giro, 0xFF3447D4) } +
            Recurring("r99", "Lohn", 320_000, 1, RepeatUnit.MONTH, YearMonth.from(today).plusMonths(1).atDay(1), giro, 0xFF3447D4, income = true, categoryId = MoneyIn.SALARY)
        val planned = (0 until 20).map { k -> Planned("p${k + 1}", "Geschenk $k", 2_000, today.plusDays(k.toLong()), giro, done = k < 10) }
        val owed = (0 until 20).map { k -> Owed("o${k + 1}", "Freund $k", 3_000, giro, lent = true, since = today.minusDays(k * 10L), done = k < 10) }
        val learned = (0 until 300).associate { "wort$it" to spendCats[it % spendCats.size] }
        val hidden = txs.filter { rnd.nextInt(200) == 0 }.map { "t:${it.id}" }.toSet()
        // A payday goal (reads income every change).
        val goals = d.goals.mapIndexed { i, g -> if (i == 2) g.copy(payCents = 20_000, paySince = id) else g }
        return d.copy(txs = txs, recurring = recs, planned = planned, owed = owed, learned = learned, hidden = hidden, goals = goals, nextId = id + 1, lastSeenMonth = MonthKey.of(today))
    }

    private fun ms(ns: Long) = "%.2f ms".format(ns / 1e6)

    /** First run (cold-ish) and median of [reps] after warm-up. */
    private fun <T> bench(label: String, reps: Int = 30, f: () -> T): T {
        val t0 = System.nanoTime(); val r = f(); val first = System.nanoTime() - t0
        repeat(5) { f() }
        val xs = (0 until reps).map { val s = System.nanoTime(); f(); System.nanoTime() - s }.sorted()
        println("BENCH | %-58s | first %10s | median %10s | p90 %10s".format(label, ms(first), ms(xs[xs.size / 2]), ms(xs[(xs.size * 9) / 10])))
        return r
    }

    private fun sortedTxs(l: Ledger, showHidden: Boolean): List<Tx> =
        l.booked.filter { (showHidden || "t:${it.id}" !in l.data.hidden) && !(it.kind == TxKind.GOAL && it.title == Goals.INTERNAL) }
            .sortedWith(compareByDescending<Tx> { it.date }.thenByDescending { it.id })

    private fun run(perDay: Int, keep: Boolean) {
        val d0 = wallet(perDay, keep)
        val tag = "${d0.txs.size} txs${if (keep) " KEEP" else ""}"
        println("BENCH ===== wallet: $tag")
        val json = bench("[$tag] WalletJson.write (every save)") { WalletJson.write(d0) }
        println("BENCH | [$tag] wallet.json size: ${json.length} chars, ${json.toByteArray().size} bytes")
        bench("[$tag] WalletJson.readReport (load, tile, widget, reminder)") { WalletJson.readReport(json, today) }
        bench("[$tag] org.json parse only (ReminderReceiver.onReceive, main thread)") { org.json.JSONObject(json).optJSONObject("settings")?.optString("language") }
        val d = WalletJson.read(json, today)
        bench("[$tag] new Ledger + total + spendable") { val l = Ledger(d, today); l.total + l.spendable }
        bench("[$tag] new Ledger + monthStats(current)") { Ledger(d, today).monthStats(YearMonth.from(today)) }
        bench("[$tag] new Ledger + monthStats(previous)") { Ledger(d, today).monthStats(YearMonth.from(today).minusMonths(1)) }
        bench("[$tag] new Ledger + monthStats x 12 past months", reps = 10) { val l = Ledger(d, today); (1..12).map { l.monthStats(YearMonth.from(today).minusMonths(it.toLong())) } }
        bench("[$tag] QuickAdd.saved core: HomeWidget.info + BudgetAlerts.due (2 Ledgers)") {
            HomeWidget.info(Ledger(d, today), today); BudgetAlerts.due(Ledger(d, today), today, emptySet())
        }
        bench("[$tag] Reminders.check core (2 Ledgers: due + overdue)") { Reminders.due(Ledger(d, today), today); Reminders.overdue(Ledger(d, today), today) }
        val l = Ledger(d, today)
        bench("[$tag] Home: sortedTxs (filter+sort all booked) per recomposition") { sortedTxs(l, false) }
        bench("[$tag] Home: hiddenTx count (string per tx) per recomposition") { d.txs.count { "t:${it.id}" in d.hidden } }
        bench("[$tag] Home: search filter 'rewe' over sorted list") { sortedTxs(l, false).filter { t -> (t.title + " " + (l.category(t.categoryId)?.name ?: "") + " " + (l.account(t.accountId)?.name ?: "")).lowercase().contains("rewe") } }
        val dWrap = d.copy(lastSeenMonth = MonthKey.of(today.minusMonths(1)))
        bench("[$tag] Home: Ops.pendingWrapUp while wrap-up open (own Ledger)") { Ops.pendingWrapUp(dWrap, today) }
        bench("[$tag] refreshDay core: processRecurring+processCards+Goals.automatic") { Goals.automatic(Ops.processCards(Ops.processRecurring(d, today), today), today) }
        val giro = d.accounts[0].id
        bench("[$tag] vm.update core: addTx + Goals.automatic + equals") {
            val (after, _) = Goals.automatic(Ops.addTx(d, Tx(0, TxKind.OUT, 1234, "REWE", giro, today, categoryId = "food")).first, today)
            after == d
        }
        bench("[$tag] save path total: update core + WalletJson.write + saved()") {
            val (after, _) = Goals.automatic(Ops.addTx(d, Tx(0, TxKind.OUT, 1234, "REWE", giro, today, categoryId = "food")).first, today)
            WalletJson.write(after); HomeWidget.info(Ledger(after, today), today); BudgetAlerts.due(Ledger(after, today), today, emptySet())
        }
        bench("[$tag] Backup.text scope 1 (safety copy, balances + month)", reps = 10) { Backup.text(d, today, 1) }
    }

    @Test fun benchmarks() {
        run(5, false)
        run(5, true)
        run(15, false)
        run(15, true)
    }
}
