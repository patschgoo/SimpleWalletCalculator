package app.simplewallet.core

import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** A05 (product) probes: each prints what a user would see; assertions are kept loose on purpose. */
class A05ProductTest {
    private val log = StringBuilder()
    private fun p(s: String) { println("A05 $s"); log.append(s).append('\n') }

    // ---------- 1. month start on payday vs wrap-up / review / goals ----------
    @Test fun monthStartGap() {
        val nov28 = LocalDate.of(2026, 11, 28)
        var d = WalletData.fresh(nov28).copy(settings = Settings(setupDone = true, monthStart = 25, monthlyLimitCents = 100000))
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 30000, "Oct27 shop", "k1", LocalDate.of(2026, 10, 27), "groc")).first
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 20000, "Nov20 shop", "k1", LocalDate.of(2026, 11, 20), "groc")).first
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 90000, "Nov26 TV", "k1", LocalDate.of(2026, 11, 26), "other")).first
        val l = Ledger(d, nov28)
        p("monthStart=25 today=$nov28 curMonth=${l.curMonth} period=${l.period.start(l.curMonth)}..${l.period.end(l.curMonth)} left=${l.monthStats(l.curMonth).let { it.limitCents - it.spentCents }}")
        p("wrapUp on $nov28 (budget month already turned on 25 Nov) = ${Ops.pendingWrapUp(d, nov28)}")
        val dec1 = LocalDate.of(2026, 12, 1)
        val w = Ops.pendingWrapUp(d, dec1)
        p("wrapUp on $dec1: month=${w?.month} spent=${w?.stats?.spentCents} leftover=${w?.leftover}  (budget Nov = ${BudgetPeriod(d).start(YearMonth.of(2026,11))}..${BudgetPeriod(d).end(YearMonth.of(2026,11))})")
        val lDec = Ledger(d, LocalDate.of(2026, 12, 2))
        val rNov = Review.month(lDec, YearMonth.of(2026, 11))
        p("Review Nov: out=${rNov.outCents} (budget-month stats) biggest=${rNov.biggest?.title} ${rNov.biggest?.cents} on ${rNov.biggest?.date}  <- calendar month 1-30 Nov")
        val rDec = Review.month(lDec, YearMonth.of(2026, 12))
        p("Review Dec (budget month 25 Nov-24 Dec): out=${rDec.outCents} biggest=${rDec.biggest}")
    }

    // ---------- 2. partner sharing x cash bills, set-aside, recurring ----------
    private var clock = 1_000_000L
    private fun now() = ++clock * 1000
    @Test fun partnerSingleOwnerAssumptions() {
        val today = LocalDate.of(2026, 12, 14)
        val key = Partner.newKey()
        var paul = Partner.start(WalletData.fresh(today).copy(settings = Settings(setupDone = true)), "Paul")
        // Paul counts his cash: 2 x 20 EUR + 1 x 10 EUR, and sets aside 100 EUR in Konto 1.
        paul = Cash.setCounts(paul, "cash", mapOf(2000 to 2, 1000 to 1), emptyMap(), today)
        paul = Ops.addTx(paul, Tx(0, TxKind.IN, 200000, "Lohn", "k1", today, MoneyIn.SALARY)).first
        paul = Ops.putAside(paul, "k1", 50000, today)
        paul = Partner.setAccount(paul, "cash", true)
        paul = Partner.setAccount(paul, "k1", true)
        paul = paul.copy(recurring = paul.recurring + Recurring("r1", "Miete", 90000, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 28), "k1", 0xFF00AA00))
        val pr = Partner.parsePair(Partner.pairText(paul.share!!, key))!!
        var anna = Partner.join(WalletData.fresh(today).copy(settings = Settings(setupDone = true)), pr, "Anna")
        fun sync() {
            val (a1, pa) = Partner.packet(paul, now(), today); val (b1, pb) = Partner.packet(anna, now(), today)
            paul = Partner.apply(a1, pb, now()).data; anna = Partner.apply(b1, pa, now()).data
        }
        sync()
        val lp = Ledger(paul, today); val la = Ledger(anna, today)
        val ak1 = anna.accounts.first { it.shareId == paul.accounts.first { it.id == "k1" }.shareId }
        val acash = anna.accounts.first { it.shareId == paul.accounts.first { it.id == "cash" }.shareId }
        p("Konto 1 shared: Paul balance=${lp.balance("k1")} free=${lp.free("k1")} setAside=${lp.savedPart("k1")} | Anna balance=${la.balance(ak1.id)} free=${la.free(ak1.id)} setAside=${la.savedPart(ak1.id)}")
        p("Rent recurring on shared Konto 1: Paul stillDue=${lp.stillDueThisMonth()} | Anna stillDue=${la.stillDueThisMonth()} recurring on Anna=${anna.recurring.size}")
        p("Cash shared: Paul balance=${lp.balance("cash")} counted=${Cash.counted(paul.accounts.first { it.id == "cash" })} | Anna balance=${la.balance(acash.id)} counted=${Cash.counted(acash)} cashCounted=${acash.cashCounted}")
        // Anna spends 20 EUR from the shared cash (she has no counts, so no bills are asked).
        anna = Ops.addTx(anna, Tx(0, TxKind.OUT, 2000, "Bäcker", acash.id, today, "groc")).first
        sync()
        val c = paul.accounts.first { it.id == "cash" }
        val bt = paul.txs.first { it.title == "Bäcker" }
        p("After Anna's 20 EUR from shared cash: Paul cash balance=${Ledger(paul, today).balance("cash")} counted pockets=${Cash.counted(c)} entry.bills=${bt.bills} inUnsure=${Cash.unsure(paul).any { it.id == bt.id }}")
    }

    // ---------- 3. borrowed: paying back the natural way ----------
    @Test fun borrowedPaidBackOnPlus() {
        val today = LocalDate.of(2026, 12, 14)
        var d = WalletData.fresh(today).copy(settings = Settings(setupDone = true, monthlyLimitCents = 100000))
        d = Ops.addTx(d, Tx(0, TxKind.IN, 200000, "Lohn", "k1", LocalDate.of(2026, 12, 1), MoneyIn.SALARY)).first
        val l0 = Ledger(d, today)
        p("before: spent=${l0.monthStats(l0.curMonth).spentCents} freeAfterBills=${l0.freeAfterBills()} afterAll=${l0.afterAll(true)}")
        d = Ops.borrow(d, "Hans", "Pay back Hans", 30000, "k1", today)
        val l1 = Ledger(d, today)
        p("borrowed 300 from Hans: spent=${l1.monthStats(l1.curMonth).spentCents} freeAfterBills=${l1.freeAfterBills()} afterAll=${l1.afterAll(true)} openPlanned=${l1.openPlanned.map { it.name }}")
        // Natural path: + Spent "Hans" 300 (the + sheet has no 'you owe Hans' toggle for spending).
        val g = Recognition.guess("Hans", d.learned, Cats.guessIds(d, received = false), Recognition.peopleOf(d))
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 30000, "Hans", "k1", today, g?.categoryId ?: "other")).first
        val l2 = Ledger(d, today)
        p("paid back via + Spent 'Hans' (guess=${g?.categoryId} person=${g?.person}): spent=${l2.monthStats(l2.curMonth).spentCents} freeAfterBills=${l2.freeAfterBills()} afterAll=${l2.afterAll(true)} openPlanned=${l2.openPlanned.map { it.name }}")
        // Intended path: Coming up > Pay back Hans > Mark paid
        var d3 = Ops.borrow(Ops.addTx(WalletData.fresh(today).copy(settings = Settings(setupDone = true, monthlyLimitCents = 100000)), Tx(0, TxKind.IN, 200000, "Lohn", "k1", LocalDate.of(2026, 12, 1), MoneyIn.SALARY)).first, "Hans", "Pay back Hans", 30000, "k1", today)
        d3 = Ops.payPlanned(d3, d3.planned.first().id, today)
        val l3 = Ledger(d3, today)
        p("paid back via Coming up Mark paid: spent=${l3.monthStats(l3.curMonth).spentCents} freeAfterBills=${l3.freeAfterBills()} afterAll=${l3.afterAll(true)} openPlanned=${l3.openPlanned.map { it.name }}")
    }

    // ---------- 4. bank notification vs CSV vs hand entry ----------
    @Test fun notifThenCsvThenHand() {
        val today = LocalDate.of(2026, 12, 14)
        var d = WalletData.fresh(today).copy(settings = Settings(setupDone = true))
        val n = BankNotif.parse("de.dkb.portalapp", "Zahlung", "Kartenzahlung 23,40 € bei Lidl", today)!!
        p("notif parsed: $n alreadyIn(empty)=${BankNotif.alreadyIn(d, n)}")
        d = Ops.addTx(d, BankNotif.toTx(d, n, "k1")).first
        val csv = "Buchungstag;Beguenstigter/Zahlungspflichtiger;Verwendungszweck;Betrag (EUR)\n14.12.2026;LIDL SAGT DANKE;Kartenzahlung;-23,40\n13.12.2026;REWE;Kartenzahlung;-12,00\n"
        val r = BankCsv.parse(csv)
        val plan = BankCsv.plan(d, r.lines, "k1")
        p("csv plan after notif entry: " + plan.joinToString { "${it.title}:${it.skip}" })
        // Hand-typed in cash, bank notification for a card top-up the same amount in another account
        var e = WalletData.fresh(today).copy(settings = Settings(setupDone = true))
        e = Ops.addTx(e, Tx(0, TxKind.OUT, 2340, "Lidl", "cash", today, "groc")).first
        p("notif after hand entry in CASH (not the bank account): alreadyIn=${BankNotif.alreadyIn(e, n)}")
        val plan2 = BankCsv.plan(e, r.lines, "k1")
        p("csv into Konto 1 after hand entry in cash: " + plan2.joinToString { "${it.title}:${it.skip}" })
    }

    // ---------- 5. setup says recurring is not counted, but the default counts it ----------
    @Test fun setupLimitWithRent() {
        val today = LocalDate.of(2026, 12, 3)
        val d0 = WalletData.fresh(today)
        val d = Ops.finishSetup(d0, listOf(Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 250000)), LimitMode.SPEND, 80000,
            listOf(Ops.SetupMonthly("Lohn", 240000, 27, true), Ops.SetupMonthly("Miete", 90000, 5, false), Ops.SetupMonthly("Netflix", 1399, 15, false)), today)
        val l = Ledger(d, today)
        val st = l.monthStats(l.curMonth)
        p("setup typed 'Spend up to 800' (screen says recurring NOT counted) + rent 900 + Netflix 13,99: limitCountsRecurring=${d.settings.limitCountsRecurring} limit=${st.limitCents} counted=${st.countedCents} left=${st.leftCents} over=${st.over} limitRecAsk=${d.settings.limitRecAsk}")
    }
}
