package app.simplewallet.core

import org.junit.Test
import java.io.File
import java.time.LocalDate

/** A11 migration check: builds rich data with THIS version's core and writes wallet.json + a summary. */
class A11GenTest {
    val today: LocalDate = LocalDate.parse("2026-11-20")
    fun d(s: String) = LocalDate.parse(s)

    @Test fun generate() {
        val ver = System.getProperty("a11.ver") ?: File("/tmp/A11-gen/current").readText().trim()
        var w = WalletData.fresh(d("2026-09-01"))
        // Accounts of every kind
        val k1 = Account("k1", "Girokonto", AccountKind.BANK, SavingsMode.PART, openingCents = 250_000, openingSavedCents = 50_000)
        val k2 = Account("k2", "Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, openingCents = 1_000_000)
        val k3 = Account("k3", "Unlocked savings", AccountKind.BANK, SavingsMode.PART, openingCents = 80_000, openingSavedCents = 80_000, locked = true)
        val cash = Account("cash", "Cash 1", AccountKind.CASH, SavingsMode.PART, openingCents = 18_500, openingSavedCents = 5_000)
        val tr = Account("tr", "Trade Republic", AccountKind.DEPOT, SavingsMode.NONE, openingCents = 120_000,
            stocks = listOf(Stock("s1", "MSCI World", 12.5, 9_850)))
        val card = Account("cc", "Visa", AccountKind.CARD, SavingsMode.NONE, payFromId = "k1", payDay = 15, locked = false)
        val hiddenAcct = Account("k4", "Hidden Konto", AccountKind.BANK, SavingsMode.PART, openingCents = 4_200, showOnHome = false)
        w = w.copy(accounts = listOf(k1, k2, k3, cash, tr, card, hiddenAcct), nextId = 100, lastSeenMonth = "2026-11")
//@1234
        w = w.copy(accounts = w.accounts + Account("yen", "Yen cash", AccountKind.CASH, SavingsMode.PART, openingCents = 3_000_000, currency = "JPY") +
//@1234
            Account("usd", "US bank", AccountKind.BANK, SavingsMode.PART, openingCents = 50_000, currency = "USD", feePercent = 1.5) +
//@1234
            Account("old", "Closed", AccountKind.BANK, SavingsMode.PART, archived = true))
        // Settings that differ from the defaults
        w = w.copy(settings = w.settings.copy(setupDone = true, theme = ThemeMode.DARK, accent = "custom", language = Lang.DE, roundBig = Rounding.TEN,
            roundSmall = Rounding.EURO, monthlyLimitCents = 180_000, hideAmounts = false, homeShows = HomeShows.TOTAL, showOwed = false,
            comingStyle = ComingStyle.DATES, moneySummaryStyle = MoneySummaryStyle.SPLIT, inColor = InColor.BLUE, outColor = OutColor.GREY,
            backupHistory = false, defaultAccountId = "k1", savingsGoalCents = 20_000, travelMode = false
//@1234
            , rates = mapOf("JPY" to 162.0, "USD" to 1.08), multiCurrency = true, currencies = setOf("JPY", "USD"), fxStyle = FxStyle.BADGE, showIn = null
//@1234
            , dateStyle = "dmy", remindDays = 3, safetyKeep = 12, safetyEvery = 30
//@12
            , payCards = true, payApps = listOf("com.google.android.apps.walletnfcrel"), limitCountsRecurring = true
            ))
        fun add(t: Tx): Long { val (d2, tx) = Ops.addTx(w, t); w = d2; return tx.id }
        // Everyday spending over three months
        var day = d("2026-09-02"); var n = 0
        val cats = listOf("groc", "eat", "fuel", "shop", "other")
        while (!day.isAfter(today)) {
            val c = cats[n % cats.size]
            add(Tx(0, TxKind.OUT, 1_250L + (n * 731L) % 6_000, "Lidl $n", if (n % 4 == 0) "cash" else "k1", day, categoryId = c))
            if (n % 6 == 0) add(Tx(0, TxKind.OUT, 3_999, "Amazon $n", "cc", day, categoryId = "shop"))
            day = day.plusDays(2); n++
        }
        // Income with a savings split (to savings account)
        for (m in listOf("2026-09-28", "2026-10-28")) w = Ops.receive(w, Tx(0, TxKind.IN, 280_000, "Lohn", "k1", d(m)), 30_000, "k2")
        // Recurring: rent, Netflix (shared on newer), salary
        w = Ops.addRecurring(w, Recurring("r1", "Miete", 95_000, 1, RepeatUnit.MONTH, d("2026-09-03"), "k1", 0xFF3447D4, startDate = d("2026-09-03")))
        w = Ops.addRecurring(w, Recurring("r2", "Netflix", 1_799, 1, RepeatUnit.MONTH, d("2026-09-10"), "k1", 0xFFE11D48, startDate = d("2026-09-10")
//@12
            , categoryId = "subs", shares = listOf(Share("Hans", 600))
            ))
        w = Ops.addRecurring(w, Recurring("r3", "Gehalt", 285_000, 1, RepeatUnit.MONTH, d("2026-11-28"), "k1", 0xFF16A34A, startDate = d("2026-11-28"), income = true, saveCents = 20_000, saveTo = "k2"))
        w = Ops.processRecurring(w, today)
        // Moves, lend + partial payback, owed, planned
        add(Tx(0, TxKind.MOVE, 40_000, "To Tagesgeld", "k1", d("2026-10-01"), toAccountId = "k2"))
        w = Ops.lend(w, "Hans", 20_000, "k1", d("2026-10-05"))
        val lendId = w.owed.last().id
        w = Ops.settleOwed(w, lendId, d("2026-10-20"), 5_000)
        w = Ops.addOwed(w, "Steuer", 65_000, "k1", "Finanzamt", d("2026-10-10"), d("2027-03-01"))
        val owedHidden = w.owed.last().id
        w = Ops.addPlanned(w, "Für Papa", 28_000, "k1", d("2026-12-24"))
        val planHidden = w.planned.last().id
        w = Ops.addPlanned(w, "Kfz-Versicherung", 41_000, "k1", d("2026-11-02"))
        w = Ops.payPlanned(w, w.planned.last().id, d("2026-11-02"))
        w = Ops.addPlanned(w, "Someday", 9_900, "k1", null)
        // Put aside / take out, correction
        w = Ops.putAside(w, "k1", 25_000, d("2026-10-02"))
        w = Ops.putAside(w, "k1", -5_000, d("2026-10-15"))
        w = Ops.setBalance(w, "k4", 5_000, d("2026-10-03"))
        // Cash counts (saved pocket + spend pocket)
        w = Cash.setCounts(w, "cash", mapOf(5000 to 1, 2000 to 2, 1000 to 1, 200 to 3), mapOf(5000 to 1), d("2026-11-01"))
        // Card: pay off by hand once
        w = Ops.payCard(w, "cc", 3_999, d("2026-10-16"))
//@1234
        // Foreign currency: spending in yen cash and dollars from the euro account (fee)
//@1234
        add(Tx(0, TxKind.OUT, 9_259, "Ramen ¥1.500", "yen", d("2026-11-10"), categoryId = "eat", fx = Fx("JPY", 150_000, 162.0)))
//@1234
        add(Tx(0, TxKind.OUT, 2_000, "Diner \$21,60", "k1", d("2026-11-11"), categoryId = "eat", fx = Fx("USD", 2_160, 1.08, 30)))
//@1234
        add(Tx(0, TxKind.MOVE, 10_000, "To USD", "k1", d("2026-11-12"), toAccountId = "usd"))
        // Hidden items
        val hiddenTx = add(Tx(0, TxKind.OUT, 4_500, "Geschenk secret", "k1", d("2026-11-05"), categoryId = "other"))
        w = Ops.toggleHidden(w, "t:$hiddenTx"); w = Ops.toggleHidden(w, "o:$owedHidden"); w = Ops.toggleHidden(w, "p:$planHidden")
        // Learned words
        w = Ops.learn(w, "Bäckerei Müller", "groc"); w = Ops.learn(w, "Zum Ochsen", "eat")
        // Stocks via depot purchase-ish move
        add(Tx(0, TxKind.MOVE, 20_000, "Sparplan", "k1", d("2026-11-03"), toAccountId = "tr"))
//@1
        // ---- Goals (PR 57 model: money leaves the account into the goal) ----
//@1
        w = Goals.add(w, "Japan", 300_000, d("2027-04-01"), null, 0xFFF472B6); val gBuy = w.goals.last().id
//@1
        w = Goals.putIn(w, gBuy, 60_000, "k1", d("2026-10-03")); w = Goals.putIn(w, gBuy, 20_000, "k2", d("2026-10-04"))
//@1
        w = Goals.add(w, "Fahrrad", 50_000, null, null, 0xFF22C55E); val gBike = w.goals.last().id
//@1
        w = Goals.putIn(w, gBike, 50_000, "k1", d("2026-10-06")); w = Goals.spend(w, gBike, "shop", d("2026-10-30"))
//@1
        w = Goals.add(w, "Monatlich", 30_000, null, "k2", 0xFF0EA5E9, monthly = true); val gMon = w.goals.last().id
//@1
        w = Goals.putIn(w, gMon, 10_000, "k1", d("2026-10-25"))
//@1
        w = Goals.putIn(w, gMon, 12_000, "k1", d("2026-11-05")); w = Goals.keep(w, gMon, d("2026-11-06"))
//@1
        w = Goals.putIn(w, gMon, 8_000, "k1", d("2026-11-15"))
//@1
        w = Goals.add(w, "Notgroschen", 1_500_000, null, "k2", 0xFF7C3AED); val gAcc = w.goals.last().id
//@1
        w = Goals.putIn(w, gAcc, 15_000, "k1", d("2026-11-07"))
//@1
        w = Goals.setPayday(w, gBuy, 10_000, null, "k1")
//@1
        w = Goals.automatic(w, today).first
//@1
        // A correction AFTER goal money left the account (old model): the user typed the real bank balance
//@1
        val wl = Ledger(w, today); val bankReal = wl.balance("k1") + Goals.heldBy(w, w.goals.first { it.id == gBuy })["k1"]!!
//@1
        w = Ops.setBalance(w, "k3", 80_000, d("2026-11-18"))
//@23
        // ---- Goals (PR 23/37 model: pot = share of savings, or following an account) ----
//@23
        w = Goals.add(w, "Japan", 300_000, d("2027-04-01"), null, 0xFFF472B6); val gPot = w.goals.last().id
//@23
        w = Goals.putIn(w, gPot, 60_000, null, d("2026-10-03"))
//@23
        w = Goals.add(w, "Notgroschen", 1_500_000, null, "k2", 0xFF7C3AED); val gAcc = w.goals.last().id
//@23
        w = Goals.putIn(w, gAcc, 15_000, "k1", d("2026-11-07"))
//@23
        w = Goals.add(w, "Monatlich k1", 30_000, null, "k1", 0xFF0EA5E9, monthly = true, protect = true)
//@4
        w = Goals.add(w, "Japan", 300_000, d("2027-04-01"), null, 0xFFF472B6); val gPot = w.goals.last().id
//@4
        w = Goals.putIn(w, gPot, 60_000, null, d("2026-10-03"))
//@4
        w = Goals.add(w, "Notgroschen", 1_500_000, null, "k2", 0xFF7C3AED); val gAcc = w.goals.last().id
//@4
        w = Goals.putIn(w, gAcc, 15_000, "k1", d("2026-11-07"))
        w = Ops.processCards(w, today)
        w = w.copy(settings = w.settings.copy(travelMode = true, travelSavingsStart = 10_000, travelStartDate = d("2026-11-14")))
        // Write + summary
        val json = WalletJson.write(w)
        File("/tmp/A11-mig/v$ver.json").writeText(json)
        val l = Ledger(w, today)
        val sb = StringBuilder()
        for (a in w.accounts) sb.append("acct ${a.id} balance=${l.balance(a.id)} saved=${l.savedPart(a.id)} savings=${l.savingsOf(a.id)} locked=${a.locked} savings_mode=${a.savings}\n")
        sb.append("total ${l.total}\nspendable ${l.spendable}\nsavingsTotal ${l.savingsTotal}\nopenOwed ${l.openOwedCents}\nopenPlanned ${l.openPlannedCents}\n")
        sb.append("txs ${w.txs.size}\nhidden ${w.hidden.sorted()}\nlearned ${w.learned}\nrecurring ${w.recurring.size}\nplanned ${w.planned.size}\nowed ${w.owed.size}\n")
//@1234
        for (g in w.goals) sb.append("goal ${g.id} ${g.name} progress=${Goals.progress(l, g)} pot=${g.potCents}\n")
//@1
        for (g in w.goals) sb.append("goalheld ${g.id} ${Goals.held(l, g)}\n")
        File("/tmp/A11-mig/v$ver.summary.txt").writeText(sb.toString())
    }
}
