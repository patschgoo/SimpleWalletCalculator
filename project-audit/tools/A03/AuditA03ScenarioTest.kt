package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/**
 * Round 4 audit, agent A03 (LOGIC + QA). Scenario tests against the real core code. Each test asserts the CORRECT
 * behaviour; a failing test is a finding (see project-audit/agents/A03_LOGIC.md). Every test prints what it saw.
 */
class AuditA03ScenarioTest {
    private val today = LocalDate.of(2026, 12, 14)
    private fun base(s: Settings = Settings(setupDone = true)) = WalletData.fresh(today).copy(settings = s)
    private fun log(name: String, msg: String) = println("A03[$name] $msg")
    private fun add(d: WalletData, t: Tx) = Ops.addTx(d, t)

    // ---------------------------------------------------------------- month start on payday

    /** LOGIC: budget warnings with month start 25: the 80 % note must come once, not after every save. */
    @Test fun budgetAlertSentOncePerMonthWithPaydayStart() {
        var d = base(Settings(setupDone = true, monthStart = 25, monthlyLimitCents = 10_000, limitCountsRecurring = false, budgetWarnOn = true))
        val day = LocalDate.of(2026, 12, 27) // budget month "January 2027" (25 Dec - 24 Jan)
        d = add(d, Tx(0, TxKind.OUT, 9_000, "Shop", "k1", day, categoryId = "shop")).first
        var sent = BudgetAlerts.prune(emptySet(), day)
        val r1 = BudgetAlerts.due(Ledger(d, day), day, sent)
        sent = sent + r1.marks
        // The app prunes again on the next save (app/BudgetAlerts.kt line 24), then asks again.
        val sent2 = BudgetAlerts.prune(sent, day)
        val r2 = BudgetAlerts.due(Ledger(d, day), day, sent2)
        log("alertsPayday", "first=${r1.alerts.map { it.key }} marks=${r1.marks} afterPrune=$sent2 second=${r2.alerts.map { it.key }}")
        assertEquals(1, r1.alerts.size)
        assertTrue("80 % note repeats after every save while the budget month name differs from the calendar month", r2.alerts.isEmpty())
    }

    /** Observation: wrap-up, monthly goal month, Coming up "this month" vs Budget with start day 5. */
    @Test fun paydayStartGapNumbers() {
        val s = Settings(setupDone = true, monthStart = 5, monthlyLimitCents = 50_000, limitCountsRecurring = true)
        var d = base(s).copy(lastSeenMonth = "2026-12")
        // A recurring payment on the 28th, a spend on 6 Dec and on 20 Dec.
        d = Ops.addRecurring(d, Recurring("", "Gym", 3_000, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 28), "k1", 0, categoryId = "sport"))
        d = add(d, Tx(0, TxKind.OUT, 10_000, "A", "k1", LocalDate.of(2026, 12, 6), categoryId = "groc")).first
        d = add(d, Tx(0, TxKind.OUT, 5_000, "B", "k1", LocalDate.of(2026, 12, 20), categoryId = "groc")).first
        val day = LocalDate.of(2026, 12, 20)
        val l = Ledger(d, day)
        val cur = l.curMonth
        val st = l.monthStats(cur)
        // Coming up widget's "still to pay this month" (calendar) vs Ledger.stillDueThisMonth (budget month).
        val charges = WidgetData.chargesThisMonth(WidgetData.charges(l, day), day)
        log("paydayGap", "curMonth=$cur period=${l.period.start(cur)}..${l.period.end(cur)} spent=${st.spentCents} recurringDue=${st.recurringDueCents} stillDue=${l.stillDueThisMonth()} widgetChargesThisMonth=$charges")
        // Wrap-up: the budget month "December" (5 Nov - 4 Dec) ended on 4 Dec; the app asks on 1 Jan.
        val w20 = Ops.pendingWrapUp(d, day)
        val w1 = Ops.pendingWrapUp(d.copy(lastSeenMonth = "2026-12"), LocalDate.of(2027, 1, 1))
        log("paydayGap", "wrapUp on 20 Dec=${w20?.month} ; wrapUp on 1 Jan=${w1?.month} (budget month ${w1?.month?.let { l.period.start(it) }}..${w1?.month?.let { l.period.end(it) }})")
        // Export "this month" uses calendar months.
        val n = Export.Names({ it }, { it.name }, true)
        val rows = Export.rows(d, YearMonth.from(day), YearMonth.from(day), false, n)
        log("paydayGap", "export this month rows=${rows.size} sum out=${rows.filter { it.cents < 0 }.sumOf { -it.cents }} vs Budget spent=${st.spentCents}")
        assertEquals(LocalDate.of(2026, 12, 5), l.period.start(cur))
    }

    // ---------------------------------------------------------------- recurring in limit

    /** A savings plan is not spending: before and after its booking the month's "left" must not jump. */
    @Test fun savingsPlanDoesNotJumpLeftToSpend() {
        var d = base(Settings(setupDone = true, monthlyLimitCents = 50_000))
        val (sid, d1) = Ops.newStockId(d)
        d = Ops.upsertStock(d1, "tr", Stock(sid, "ETF", 0.0, 10_000))
        d = Ops.addRecurring(d, Recurring("", "Sparplan", 10_000, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 20), "k1", 0, stockId = sid, depotId = "tr"))
        val before = Ledger(d, LocalDate.of(2026, 12, 15)).monthStats(YearMonth.of(2026, 12))
        val after0 = Ops.processRecurring(d, LocalDate.of(2026, 12, 21))
        val after = Ledger(after0, LocalDate.of(2026, 12, 21)).monthStats(YearMonth.of(2026, 12))
        log("savingsPlan", "15 Dec: recurringDue=${before.recurringDueCents} left=${before.leftCents} | 21 Dec (booked): recurring=${after.recurringCents} left=${after.leftCents} txs=${after0.txs.map { it.kind }}")
        assertEquals("left to spend jumps when the savings plan is booked", before.leftCents, after.leftCents)
    }

    /** Partner's BILL in a category that is NOT shared must not count in my recurring-in-limit (D-22). */
    @Test fun partnerBillOutsideSharedCategoriesNotCounted() {
        var d = base(Settings(setupDone = true, monthlyLimitCents = 50_000)).copy(share = ShareState(me = "aaaaaaaaaaaa", partnerId = "bbbbbbbbbbbb", cats = setOf("groc")))
        d = add(d, Tx(0, TxKind.BILL, 9_000, "Partner's gym", "k1", LocalDate.of(2026, 12, 3), categoryId = "sport", sid = "bbbbbbbbbbbb:7")).first
        d = add(d, Tx(0, TxKind.OUT, 2_000, "Partner's shoes", "k1", LocalDate.of(2026, 12, 3), categoryId = "clothes", sid = "bbbbbbbbbbbb:8")).first
        val st = Ledger(d, today).monthStats(YearMonth.of(2026, 12))
        log("partnerBill", "spent=${st.spentCents} recurring=${st.recurringCents} counted=${st.countedCents} bills=${st.billsCents}")
        assertEquals(0L, st.spentCents)
        assertEquals("partner BILL outside shared categories counts in my limit", 0L, st.recurringCents)
    }

    /** Partner's budget spending in a category I no longer share must not count here. */
    @Test fun partnerBudgetFollowsMySharedCategories() {
        val d = base(Settings(setupDone = true, monthlyLimitCents = 50_000)).copy(share = ShareState(me = "aaaaaaaaaaaa", partnerId = "bbbbbbbbbbbb", cats = emptySet(),
            budget = listOf(PartnerSpend(LocalDate.of(2026, 12, 2), "groc", 12_000))))
        val st = Ledger(d, today).monthStats(YearMonth.of(2026, 12))
        log("partnerBudget", "cats=${d.share!!.cats} spent=${st.spentCents}")
        assertEquals("partner budget list counted although groceries are not shared on this phone", 0L, st.spentCents)
    }

    /** Refund of a recurring payment (category Subscriptions) with no everyday spending: the refund is lost. */
    @Test fun refundOfRecurringPaymentLowersCounted() {
        var d = base(Settings(setupDone = true, monthlyLimitCents = 50_000))
        d = Ops.addRecurring(d, Recurring("", "Netflix", 1_799, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 1), "k1", 0, categoryId = "subs"))
        d = Ops.processRecurring(d, LocalDate.of(2026, 12, 2))
        d = add(d, Tx(0, TxKind.IN, 1_799, "Netflix refund", "k1", LocalDate.of(2026, 12, 5), categoryId = "subs")).first
        val st = Ledger(d, today).monthStats(YearMonth.of(2026, 12))
        log("refundRecurring", "spent=${st.spentCents} recurring=${st.recurringCents} counted=${st.countedCents} left=${st.leftCents}")
        assertEquals("refund of a recurring payment does not lower what counts against the limit", 0L, st.countedCents)
    }

    // ---------------------------------------------------------------- refunds and C5 category totals

    /** C5: Budget category rows must add up to the month's spent figure. */
    @Test fun categoryRowsAddUpToSpent() {
        var d = base()
        val (d1, buy) = add(d, Tx(0, TxKind.OUT, 8_000, "Jacket", "k1", LocalDate.of(2026, 11, 20), categoryId = "clothes"))
        d = add(d1, Tx(0, TxKind.IN, 8_000, "Jacket back", "k1", LocalDate.of(2026, 12, 3), categoryId = "clothes", refundOf = buy.id)).first
        d = add(d, Tx(0, TxKind.OUT, 10_000, "Food", "k1", LocalDate.of(2026, 12, 4), categoryId = "groc")).first
        val st = Ledger(d, today).monthStats(YearMonth.of(2026, 12))
        val sumCats = st.byCategory.sumOf { it.spentCents }
        val nov = Ledger(d, today).monthStats(YearMonth.of(2026, 11))
        log("catSum", "Dec spent=${st.spentCents} sum(categories)=$sumCats ; Nov spent=${nov.spentCents} ; refundedFor=${Ledger(d, today).refundedFor(buy.id)}")
        assertEquals("Budget total and its category rows disagree after a refund for last month's purchase", st.spentCents, sumCats)
    }

    /** Observation: refund bigger than the purchase, refund of a family purchase, refund of a split part. */
    @Test fun refundEdges() {
        var d = base()
        val (d1, buy) = add(d, Tx(0, TxKind.OUT, 5_000, "Gift Mama", "k1", LocalDate.of(2026, 12, 2), categoryId = "family"))
        d = add(d1, Tx(0, TxKind.IN, 7_000, "Back", "k1", LocalDate.of(2026, 12, 3), categoryId = "other", refundOf = buy.id)).first
        val l = Ledger(d, today)
        val st = l.monthStats(YearMonth.of(2026, 12))
        log("refundEdges", "refundedFor=${l.refundedFor(buy.id)} > amount ${buy.amountCents}; spent=${st.spentCents} family=${st.byCategory.first { it.category.id == "family" }.spentCents} other=${st.byCategory.first { it.category.id == "other" }.spentCents}")
        // Bulk category change of a refunded purchase: the refund keeps the old category.
        var e = base()
        val (e1, b2) = add(e, Tx(0, TxKind.OUT, 4_000, "Shoes", "k1", LocalDate.of(2026, 12, 2), categoryId = "shop"))
        e = add(e1, Tx(0, TxKind.IN, 4_000, "Shoes back", "k1", LocalDate.of(2026, 12, 3), categoryId = "shop", refundOf = b2.id)).first
        e = Bulk.setCategory(e, setOf(b2.id), "clothes").first
        val st2 = Ledger(e, today).monthStats(YearMonth.of(2026, 12))
        log("refundEdges", "after bulk category: clothes=${st2.byCategory.first { it.category.id == "clothes" }.spentCents} shop=${st2.byCategory.first { it.category.id == "shop" }.spentCents} spent=${st2.spentCents}")
    }

    // ---------------------------------------------------------------- borrowed money

    /** Deleting the "Borrowed from" entry must take its pay-back item with it (like a lend takes its owed item). */
    @Test fun deletingBorrowRemovesPayback() {
        var d = base()
        d = Ops.borrow(d, "Anna", "Pay back Anna", 50_000, "k1", today)
        val l0 = Ledger(d, today)
        log("borrow", "after borrow: total=${l0.total} spendable=${l0.spendable} stillDue=${l0.stillDueThisMonth()} freeAfterBills=${l0.freeAfterBills()} income=${l0.monthStats(YearMonth.of(2026, 12)).incomeCents} open planned=${d.planned.filter { !it.done }.map { it.name }}")
        val tx = d.txs.first { it.kind == TxKind.REPAY }
        val gone = Ops.deleteTx(d, tx.id)
        val l1 = Ledger(gone, today)
        log("borrow", "after delete: total=${l1.total} stillDue=${l1.stillDueThisMonth()} freeAfterBills=${l1.freeAfterBills()} open planned=${gone.planned.filter { !it.done }.map { it.name }}")
        assertTrue("pay-back item stays after the borrowed entry is deleted", gone.planned.none { !it.done })
    }

    // ---------------------------------------------------------------- bulk edit on linked entries

    /** Bulk "move to another account" of received money that had a savings part. */
    @Test fun bulkMoveOfIncomeKeepsSavingsPartConsistent() {
        var d = base()
        d = Ops.receive(d, Tx(0, TxKind.IN, 100_000, "Salary", "k1", LocalDate.of(2026, 12, 1), categoryId = MoneyIn.SALARY), 20_000, "k2")
        val inTx = d.txs.first { it.kind == TxKind.IN }
        val (moved, n) = Bulk.setAccount(d, setOf(inTx.id), "k3")
        val l0 = Ledger(d, today); val l1 = Ledger(moved, today)
        log("bulkIncome", "n=$n before k1=${l0.balance("k1")} k2=${l0.balance("k2")} k3=${l0.balance("k3")} | after k1=${l1.balance("k1")} k2=${l1.balance("k2")} k3=${l1.balance("k3")}")
        assertTrue("k1 goes below 0: the savings move still leaves k1 after the income moved away", l1.balance("k1") >= 0)
    }

    /** Bulk on partner (read-only) entries and on a lend. */
    @Test fun bulkOnLinkedEntriesObservations() {
        var d = base().copy(share = ShareState(me = "aaaaaaaaaaaa", partnerId = "bbbbbbbbbbbb"))
        d = add(d, Tx(0, TxKind.OUT, 1_000, "Partner thing", "k1", today, categoryId = "groc", sid = "bbbbbbbbbbbb:1", ro = true)).first
        val ro = d.txs.last()
        val (d2, n) = Bulk.setCategory(d, setOf(ro.id), "shop")
        log("bulkRo", "read-only partner entry changed by bulk category: n=$n cat=${d2.txs.first { it.id == ro.id }.categoryId}")
        var e = base()
        e = Ops.lend(e, "Max", 3_000, "k1", today)
        val lend = e.txs.first { it.kind == TxKind.LEND }
        val (e2, n2) = Bulk.setAccount(e, setOf(lend.id), "cash")
        log("bulkLend", "n=$n2 lend now in ${e2.txs.first { it.id == lend.id }.accountId}, owed item account ${e2.owed.first().accountId}")
    }

    // ---------------------------------------------------------------- cash bills

    /** Deleting cash income whose savings part stayed in the same cash: counts must match the balance again. */
    @Test fun deleteCashIncomeWithSavedPartKeepsCounts() {
        var d = base()
        d = Cash.setCounts(d, "cash", mapOf(1000 to 1), emptyMap(), LocalDate.of(2026, 12, 1)) // 10 € counted
        d = Ops.receive(d, Tx(0, TxKind.IN, 10_000, "Gift", "cash", LocalDate.of(2026, 12, 2), categoryId = "in_gift", bills = CashBills(paid = mapOf(5000 to 2))), 5_000, "cash")
        val a1 = d.accounts.first { it.id == "cash" }
        log("cashDelete", "after receive: balance=${Ledger(d, today).nativeBalance("cash")} counted=${Cash.counted(a1)} spend=${a1.cashSpend} saved=${a1.cashSaved}")
        val inTx = d.txs.first { it.kind == TxKind.IN }
        val gone = Ops.deleteTx(d, inTx.id)
        val a2 = gone.accounts.first { it.id == "cash" }
        log("cashDelete", "after delete: balance=${Ledger(gone, today).nativeBalance("cash")} counted=${Cash.counted(a2)} spend=${a2.cashSpend} saved=${a2.cashSaved}")
        assertEquals("counted bills drift from the balance after deleting cash income with a savings part", Ledger(gone, today).nativeBalance("cash"), Cash.counted(a2))
    }

    /** Partner entry into a shared counted cash account: balance changes, counts don't, nothing asks (D-14). */
    @Test fun untrackedCashEntriesAreListed() {
        var d = base()
        d = Cash.setCounts(d, "cash", mapOf(5000 to 1), emptyMap(), LocalDate.of(2026, 12, 1))
        d = add(d, Tx(0, TxKind.OUT, 2_000, "Partner bought", "cash", LocalDate.of(2026, 12, 3), categoryId = "groc", sid = "bbbbbbbbbbbb:9")).first
        val a = d.accounts.first { it.id == "cash" }
        log("cashUntracked", "balance=${Ledger(d, today).nativeBalance("cash")} counted=${Cash.counted(a)} unsure=${Cash.unsure(d, "cash").size}")
        assertTrue("a cash entry with no bills (null) silently drifts the count and is never listed", Cash.unsure(d, "cash").isNotEmpty() || Ledger(d, today).nativeBalance("cash") == Cash.counted(a))
    }

    // ---------------------------------------------------------------- stocks

    /** Delete a buy after selling everything, then delete the sale: no shares may appear from nowhere. */
    @Test fun tradeUndoOrderDoesNotCreateShares() {
        var d = base()
        val (sid, d1) = Ops.newStockId(d)
        d = Ops.upsertStock(d1, "tr", Stock(sid, "ACME", 0.0, 10_000))
        d = Ops.addTx(d, Tx(0, TxKind.MOVE, 200_000, "Top up", "k1", today, toAccountId = "tr")).first
        d = Stocks.buy(d, "tr", sid, 10.0, 10_000, 100, today, "t")
        val buy = d.txs.last()
        d = Stocks.sell(d, "tr", sid, 10.0, 110_000, 0, 0, today, "t")
        val sale = d.txs.last()
        d = Ops.deleteTx(d, buy.id)
        val mid = d.accounts.first { it.id == "tr" }.stocks.first()
        d = Ops.deleteTx(d, sale.id)
        val end = d.accounts.first { it.id == "tr" }.stocks.first()
        val l = Ledger(d, today)
        log("tradeUndo", "after delete buy: shares=${mid.shares} | after delete sale: shares=${end.shares} cost=${end.costCents} depotCash=${l.nativeCash("tr")} value=${l.balance("tr")} trades left=${d.txs.count { it.kind == TxKind.TRADE }}")
        assertEquals("shares appear although no trade is left", 0.0, end.shares, 1e-9)
    }

    /** Observation: totals with trades, dividends, sell more than held. */
    @Test fun tradesTotalsObservation() {
        var d = base()
        val (sid, d1) = Ops.newStockId(d)
        d = Ops.upsertStock(d1, "tr", Stock(sid, "ACME", 0.0, 10_000))
        d = Ops.addTx(d, Tx(0, TxKind.MOVE, 200_000, "Top up", "k1", today, toAccountId = "tr")).first
        val t0 = Ledger(d, today).total
        d = Stocks.buy(d, "tr", sid, 10.0, 10_000, 500, today, "t")
        val t1 = Ledger(d, today).total
        d = Stocks.sell(d, "tr", sid, 15.0, 150_000, 300, 200, today, "t")
        val s = d.accounts.first { it.id == "tr" }.stocks.first()
        val t2 = Ledger(d, today).total
        d = Stocks.dividend(d, "tr", sid, 1_234, "tr", today, "Div")
        val l = Ledger(d, today)
        val st = l.monthStats(YearMonth.of(2026, 12))
        log("trades", "total before=$t0 after buy=$t1 (fee 500) after sell 15 of 10 for 1500 net=$t2 shares=${s.shares} price=${s.priceCents}; depotCash=${l.nativeCash("tr")} spent(fees+tax)=${st.spentCents} otherIn=${st.otherInCents} income=${st.incomeCents}")
    }

    // ---------------------------------------------------------------- export

    /** Export sign of a buy and a sale must match money out / money in of the depot cash. */
    @Test fun exportTradeSigns() {
        var d = base()
        val (sid, d1) = Ops.newStockId(d)
        d = Ops.upsertStock(d1, "tr", Stock(sid, "ACME", 0.0, 10_000))
        d = Stocks.buy(d, "tr", sid, 1.0, 10_000, 0, today, "t")
        d = Stocks.sell(d, "tr", sid, 1.0, 12_000, 0, 0, today, "t")
        val rows = Export.rows(d, null, null, true, Export.Names({ it }, { it.name }, true))
        log("exportTrade", rows.joinToString { "${it.type}:${it.cents}" })
        val buy = rows.first { it.kind == TxKind.TRADE && d.txs.first { t -> t.kind == TxKind.TRADE }.let { true } }
        assertTrue("export shows a buy as money in", rows.filter { it.kind == TxKind.TRADE }[0].cents < 0)
        assertTrue(buy.type.isNotEmpty())
    }

    /** CSV: formula text in a category or account name must not reach Excel as a formula. */
    @Test fun exportCsvEscapesAllCells() {
        var d = base()
        d = d.copy(accounts = d.accounts.map { if (it.id == "k1") it.copy(name = "=HYPERLINK(\"http://x\",\"a\")") else it })
        d = add(d, Tx(0, TxKind.OUT, 100, "=1+1", "k1", today, categoryId = "groc")).first
        val n = Export.Names({ it }, { it.name }, true)
        val csv = String(Export.csv(Export.rows(d, null, null, true, n), "EUR", n), Charsets.UTF_8)
        log("exportCsv", csv.lines().drop(1).first())
        assertFalse("account name starting with = is written unescaped", csv.contains(";\"=HYPERLINK"))
    }

    /** C5: export totals vs Budget for a month with a refund and a trade fee. */
    @Test fun exportTotalsVsBudget() {
        var d = base()
        val (sid, d1) = Ops.newStockId(d)
        d = Ops.upsertStock(d1, "tr", Stock(sid, "ACME", 0.0, 10_000))
        d = Stocks.buy(d, "tr", sid, 1.0, 10_000, 990, LocalDate.of(2026, 12, 2), "t")
        d = add(d, Tx(0, TxKind.OUT, 5_000, "Shop", "k1", LocalDate.of(2026, 12, 3), categoryId = "shop")).first
        d = add(d, Tx(0, TxKind.IN, 1_000, "Shop back", "k1", LocalDate.of(2026, 12, 4), categoryId = "shop")).first
        d = Ops.addRecurring(d, Recurring("", "Rent", 70_000, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 1), "k1", 0, categoryId = "home"))
        d = Ops.processRecurring(d, LocalDate.of(2026, 12, 2))
        val st = Ledger(d, today).monthStats(YearMonth.of(2026, 12))
        val n = Export.Names({ it }, { it.name }, true)
        val tot = Export.totals(Export.rows(d, YearMonth.of(2026, 12), YearMonth.of(2026, 12), false, n), n)
        log("exportTotals", "Budget spent=${st.spentCents} recurring=${st.recurringCents} counted=${st.countedCents} | export out=${tot.sumOf { it.out }} in=${tot.sumOf { it.inn }} rows=${tot.map { "${it.category}:${it.out}/${it.inn}" }}")
    }

    // ---------------------------------------------------------------- bank CSV import

    /** A transfer from my savings account (booked in the app as a Move) shows in the checking CSV as +500. */
    @Test fun csvImportSkipsIncomingMove() {
        var d = base()
        d = add(d, Tx(0, TxKind.MOVE, 50_000, "To checking", "k2", LocalDate.of(2026, 12, 10), toAccountId = "k1")).first
        val csv = "Buchungstag;Beguenstigter/Zahlungspflichtiger;Verwendungszweck;Betrag\n10.12.2026;Max Muster;Umbuchung;500,00\n"
        val items = BankCsv.plan(d, BankCsv.parse(csv).lines, "k1")
        log("csvMove", items.joinToString { "${it.title} ${it.kind} ${it.categoryId} skip=${it.skip}" })
        assertEquals("incoming Move is imported again as money in", BankCsv.Skip.DUPLICATE, items.single().skip)
    }

    @Test fun csvFormats() {
        val comdirect = "\"Buchungstag\";\"Wertstellung (Valuta)\";\"Vorgang\";\"Buchungstext\";\"Umsatz in EUR\";\n\"11.12.2026\";\"11.12.2026\";\"Lastschrift / Belastung\";\"Auftraggeber: REWE Buchungstext: REWE SAGT DANKE\";\"-23,45\";\n"
        val r1 = BankCsv.parse(comdirect)
        val volks = "\"Buchungstag\";\"Valuta\";\"Auftraggeber/Zahlungsempfänger\";\"Empfänger/Zahlungspflichtiger\";\"Konto-Nr.\";\"IBAN\";\"BLZ\";\"BIC\";\"Vorgang/Verwendungszweck\";\"Kundenreferenz\";\"Währung\";\"Umsatz\";\" \"\n\"11.12.2026\";\"11.12.2026\";\"Ich\";\"REWE\";\"\";\"\";\"\";\"\";\"Einkauf\";\"\";\"EUR\";\"23,45\";\"S\"\n"
        val r2 = BankCsv.parse(volks)
        log("csvFormats", "comdirect error=${r1.error} lines=${r1.lines} | Volksbank (old, unnamed S/H column) lines=${r2.lines}")
        log("csvFormats", "amounts: '1,234'=${BankCsv.amount("1,234")} '1.234'=${BankCsv.amount("1.234")} '1,234.56'=${BankCsv.amount("1,234.56")} '12.5'=${BankCsv.amount("12.5")} '-0,99'=${BankCsv.amount("-0,99")} '1 234,56'=${BankCsv.amount("1 234,56")}")
        assertNull("comdirect file (\"Umsatz in EUR\") is not recognised", r1.error)
        assertEquals("Volksbank debit (S) imported as money in", -2_345L, r2.lines.single().cents)
    }

    // ---------------------------------------------------------------- bank notifications

    @Test fun notificationAmounts() {
        val day = today
        val de = BankNotif.parse("com.starfinanz.smob.android.sfinanzstatus", "Kartenzahlung", "Kartenzahlung über 1.234,56 € bei MediaMarkt", day)
        val en = BankNotif.parse("com.revolut.revolut", "Payment", "You paid €1,234.56 at IKEA", day)
        val whole = BankNotif.parse("de.number26.android", "Zahlung", "Du hast 12 € an Max gesendet", day)
        val refund = BankNotif.parse("de.ingdiba.bankingapp", "Gutschrift", "Erstattung 19,99 € von Zalando", day)
        val usd = BankNotif.parse("com.revolut.revolut", "Payment", "You paid $25.00 at Amazon (€23,10)", day)
        log("notif", "de=${de?.cents}/${de?.name} en=${en?.cents}/${en?.name} whole=${whole?.cents} refund=${refund?.cents}/${refund?.name} usd=${usd?.cents}")
        assertEquals(-123_456L, de!!.cents)
        assertEquals("English-format amount over 1.000 read as 1,23 €", -123_456L, en?.cents)
    }

    // ---------------------------------------------------------------- split, favourites

    @Test fun splitEdges() {
        var d = base()
        val t = Tx(0, TxKind.OUT, 3_000, "dm", "k1", today, categoryId = "shop")
        val all = Tags.addSplit(d, t, listOf("groc" to 2_000, "drug" to 1_000))
        log("split", "parts fill whole amount (rest 0): entries=${all.txs.map { "${it.categoryId}:${it.amountCents}" }}")
        val odd = Tags.addSplit(d, t.copy(amountCents = 1_001), listOf("groc" to 333, "drug" to 333))
        log("split", "1001 split: ${odd.txs.map { "${it.categoryId}:${it.amountCents}:g${it.group}" }} sum=${odd.txs.sumOf { it.amountCents }}")
        assertEquals(1_001L, odd.txs.sumOf { it.amountCents })
        assertEquals("split whose parts take the whole amount is saved as one entry, parts dropped", 3, all.txs.size)
    }

    /** Switching the main currency converts limits, planned and owed money; a favourite's fixed price too? */
    @Test fun favouritePriceAfterCurrencySwitch() {
        var d = base(Settings(setupDone = true, rates = mapOf("USD" to 1.10)))
        d = Favs.star(d, "Deutschlandticket", "transport", "k1", 5_800)
        val s = Ops.switchMainCurrency(d, "USD")
        log("favFx", "main=${s.settings.currency} fav price=${s.favs.first().amountCents} limit=${s.settings.monthlyLimitCents}")
        assertEquals("favourite fixed price stays 58 although the main currency is now USD", 6_380L, s.favs.first().amountCents)
    }

    // ---------------------------------------------------------------- week view vs week widget

    @Test fun weekViewVsWeekWidget() {
        var d = base()
        val mon = LocalDate.of(2026, 12, 14)
        d = add(d, Tx(0, TxKind.OUT, 5_000, "Shop", "k1", mon, categoryId = "shop")).first
        d = add(d, Tx(0, TxKind.IN, 2_000, "Shop back", "k1", mon, categoryId = "shop")).first
        d = add(d, Tx(0, TxKind.BILL, 1_000, "Spotify", "k1", mon, categoryId = "subs")).first
        val l = Ledger(d, mon)
        val cal = MoneyCalendar(l)
        val viewSpent = cal.sum(cal.week(mon).values.flatMap { emptyList<CalItem>() }).spent + cal.week(mon).values.sumOf { it.spent }
        val widget = WidgetData.week(l, mon).sumOf { it.second }
        log("week", "Week view 'Paid this week'=$viewSpent ; week ring widget 'This week'=$widget ; Budget spent=${l.monthStats(YearMonth.of(2026, 12)).spentCents}")
    }

    // ---------------------------------------------------------------- review vs budget

    @Test fun reviewVsBudget() {
        var d = base(Settings(setupDone = true, monthStart = 25))
        d = add(d, Tx(0, TxKind.OUT, 90_000, "TV", "k1", LocalDate.of(2026, 11, 28), categoryId = "shop")).first
        d = add(d, Tx(0, TxKind.OUT, 1_000, "Bread", "k1", LocalDate.of(2026, 12, 2), categoryId = "groc")).first
        val l = Ledger(d, LocalDate.of(2026, 12, 20))
        val dec = YearMonth.of(2026, 12)
        val r = Review.month(l, dec)
        val st = l.monthStats(dec)
        log("review", "Budget Dec (25 Nov-24 Dec) spent=${st.spentCents}; Review Dec out=${r.outCents} biggest=${r.biggest?.title}:${r.biggest?.cents}")
        assertEquals("Month review's biggest buy comes from the calendar month, not the budget month it reviews", "TV", r.biggest?.title)
    }

    // ---------------------------------------------------------------- formatting

    @Test fun formatting() {
        val eur = Currency.EUR
        val samples = listOf(
            "1234550 exact" to Money.format(1_234_550, Rounding.EXACT, eur),
            "40 euro-round" to Money.format(40, Rounding.EURO, eur),
            "-40 euro-round" to Money.format(-40, Rounding.EURO, eur),
            "1234 TEN" to Money.format(1_234, Rounding.TEN, eur),
            "123456 TEN" to Money.format(123_456, Rounding.TEN, eur),
            "123456 HUNDRED" to Money.format(123_456, Rounding.HUNDRED, eur),
            "-123456 HUNDRED" to Money.format(-123_456, Rounding.HUNDRED, eur),
            "USD 123450" to Money.format(123_450, Rounding.EXACT, Currency.of("USD")),
            "JPY 123456" to Money.format(123_456, Rounding.EXACT, Currency.of("JPY")),
            "JPY 150 (1,50 yen)" to Money.format(150, Rounding.EXACT, Currency.of("JPY")),
            "CHF 123450" to Money.format(123_450, Rounding.EXACT, Currency.of("CHF")),
            "0" to Money.format(0)
        )
        samples.forEach { (k, v) -> log("format", "$k -> '$v'") }
        assertEquals("1.234.550 €".replace("1.234.550", "12.345,50"), Money.format(1_234_550, Rounding.EXACT, eur))
    }
}
