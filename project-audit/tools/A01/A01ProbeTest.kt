package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Audit round 4, agent A01: integration probes. Each test PRINTS what it finds and asserts the observed behaviour. */
class A01ProbeTest {
    private val day = LocalDate.of(2026, 12, 20)

    private fun setUp(d0: LocalDate = day, limit: Cents = 100_000): WalletData = Ops.finishSetup(
        WalletData.fresh(d0),
        listOf(
            Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000),
            Ops.SetupAccount("Zweit", AccountKind.BANK, SavingsMode.PART, 100_000),
            Ops.SetupAccount("Bargeld", AccountKind.CASH, SavingsMode.PART, 5_000)
        ),
        LimitMode.SPEND, limit
    )

    /** ARC: BudgetWarnings.check (app) = prune(stored) -> due -> store(sent + marks). Replayed here for 3 saves. */
    private fun replayWarnings(d: WalletData, today: LocalDate, saves: Int): List<Int> {
        var stored = emptySet<String>()
        val posted = ArrayList<Int>()
        repeat(saves) {
            val sent = BudgetAlerts.prune(stored, today)
            val r = BudgetAlerts.due(Ledger(d, today), today, sent)
            if (r.marks.isNotEmpty()) { stored = sent + r.marks; posted += r.alerts.size } else posted += 0
        }
        return posted
    }

    @Test fun budgetWarningOncePerMonthWithCalendarMonth() {
        val d = Ops.addTx(setUp(), Tx(0, TxKind.OUT, 85_000, "x", "k1", day)).first
        val posted = replayWarnings(d, day, 3)
        println("A01 calendar month: alerts posted per save = $posted")
        assertEquals(listOf(1, 0, 0), posted)
    }

    @Test fun budgetWarningRepeatsOnEverySaveWhenMonthStartsOn25() {
        val today = LocalDate.of(2026, 12, 27)
        var d = setUp(today)
        d = d.copy(settings = d.settings.copy(monthStart = 25, limitCountsRecurring = false))
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 85_000, "x", d.accounts[0].id, today)).first
        val l = Ledger(d, today)
        println("A01 month start 25: period month of $today = ${l.period.monthOf(today)}, prune keeps only '${java.time.YearMonth.from(today)}|' keys")
        val posted = replayWarnings(d, today, 3)
        println("A01 month start 25: alerts posted per save = $posted")
        assertEquals(listOf(1, 1, 1), posted)
    }

    @Test fun weekWidgetAndCalendarWeekDisagree() {
        val mon = LocalDate.of(2026, 12, 14)
        val today = LocalDate.of(2026, 12, 16)
        var d = setUp(LocalDate.of(2026, 12, 1))
        val acct = d.accounts[0].id
        val spendCat = d.categories.first { !it.isIncome && it.id != "other" }.id
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 5_000, "Groceries", acct, mon, categoryId = spendCat)).first
        // A recurring payment booked on Tuesday (kind BILL) and a refund on Wednesday.
        d = Ops.addTx(d, Tx(0, TxKind.BILL, 3_000, "Phone", acct, mon.plusDays(1), categoryId = "other")).first
        val refundCat = spendCat
        d = Ops.addTx(d, Tx(0, TxKind.IN, 1_000, "Return", acct, today, categoryId = refundCat)).first
        val l = Ledger(d, today)
        val widget = WidgetData.week(l, today).sumOf { it.second }
        val cal = MoneyCalendar(l)
        val calWeek = cal.week(cal.weekStart(today)).values.fold(CalSum()) { a, b -> a + b }
        println("A01 week: refund isRefund=${l.isRefund(d.txs.last())}")
        println("A01 week: This-week widget spent = $widget; Budget calendar Week spent = ${calWeek.spent}, received = ${calWeek.received}")
        assertTrue(widget != calWeek.spent)
    }

    @Test fun bulkAccountChangeLeavesIncomeSavingsPartBehind() {
        var d = setUp()
        val a = d.accounts[0].id; val b = d.accounts[1].id
        d = Ops.receive(d, Tx(0, TxKind.IN, 200_000, "Salary", a, day, categoryId = MoneyIn.SALARY), 50_000, a)
        val inTx = d.txs.first { it.kind == TxKind.IN && it.title == "Salary" }
        val part = d.txs.first { it.sourceId == "in:${inTx.id}" }
        println("A01 bulk: income ${inTx.id} on $a with part ${part.kind} ${part.amountCents} on ${part.accountId}")
        // Single edit path (EntrySheet): updateTx + followReceivedPart.
        val single = Ops.followReceivedPart(Ops.updateTx(d, inTx.copy(accountId = b)), inTx.id, true, inTx.amountCents, b, inTx.date)
        // Bulk path (Edit many at once › Account).
        val (bulk, n) = Bulk.setAccount(d, setOf(inTx.id), b)
        val ls = Ledger(single, day); val lb = Ledger(bulk, day)
        val sPart = single.txs.first { it.sourceId == "in:${inTx.id}" }
        val bPart = bulk.txs.first { it.sourceId == "in:${inTx.id}" }
        println("A01 bulk: single edit -> part on ${sPart.accountId}; savedPart A=${ls.savedPart(a)} B=${ls.savedPart(b)}; free A=${ls.free(a)} B=${ls.free(b)}")
        println("A01 bulk: bulk edit (n=$n) -> part on ${bPart.accountId}; savedPart A=${lb.savedPart(a)} B=${lb.savedPart(b)}; free A=${lb.free(a)} B=${lb.free(b)}")
        assertEquals(b, sPart.accountId)
        assertEquals(a, bPart.accountId)
    }

    @Test fun partlyBrokenFileReadsSilentlyForBackgroundJobs() {
        val d = Ops.addTx(setUp(), Tx(0, TxKind.OUT, 1_234, "Coffee", "k1", day)).first
        val text = WalletJson.write(d)
        // Damage one entry: make its date unreadable.
        val broken = text.replaceFirst(Regex("\"date\":\"2026-12-20\""), "\"date\":\"not-a-date\"")
        assertTrue(broken != text)
        val r = WalletJson.readReport(broken, day)
        val silent = WalletJson.read(broken, day)
        println("A01 broken: readReport.skipped=${r.skipped}, txs original=${d.txs.size}, read()=${silent.txs.size} (what Widget/Reminders/AutoBackupFolder.fromFile use)")
        assertTrue(r.skipped > 0)
        assertEquals(r.data.txs.size, silent.txs.size)
        // AutoBackup rotation keeps only 5 automatic files.
        val names = (1..6).map { AutoBackup.fileName(java.time.LocalDateTime.of(2026, 11, it, 9, 0)) }
        println("A01 broken: rotation deletes ${AutoBackup.toDelete(names)} of $names")
    }
}
