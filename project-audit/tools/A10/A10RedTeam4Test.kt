package app.simplewallet.core

import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/**
 * A10 red-team probes, audit round 4 (baseline 16f780a). Each test drives the real core code and PRINTS what it
 * sees; lines starting "RED-" are the evidence quoted in project-audit/agents/A10_RED_TEAM.md.
 */
class A10RedTeam4Test {
    private val day = LocalDate.of(2026, 12, 10)
    private var clock = 2_000_000L
    private fun now() = ++clock * 1000

    private fun setUp(): WalletData = Ops.finishSetup(
        WalletData.fresh(day),
        listOf(
            Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000),
            Ops.SetupAccount("Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, 820_000)
        ),
        LimitMode.SPEND, 80_000
    )

    /** Trip end takes spending that was already paid from ANOTHER goal (Spent) out of the trip goal a second time. */
    @Test fun tripEndTakesGoalPurchaseTwice() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Goals.add(d, "Japan trip", 200_000, null, null, 0)
        d = Goals.add(d, "Kamera", 50_000, null, null, 0)
        val japan = d.goals[0].id; val kamera = d.goals[1].id
        d = Goals.putIn(d, japan, 80_000, giro, day)
        d = Goals.putIn(d, kamera, 50_000, giro, day)
        val freeBefore = Ledger(d, day).free(giro)
        d = Trip.start(d, setOf(Trip.goalKey(japan)), day)
        // During the trip: the camera goal is bought (Goals.spend: goal money pays, nothing from free money).
        d = Goals.spend(d, kamera, "shop", day)
        val l = Ledger(d, day)
        println("RED-T1 during trip: tripSpent=${l.tripSpent} tripLeft=${l.tripLeft} japanHeld=${Goals.held(l, d.goals.first { it.id == japan })}")
        val (after, used) = Trip.end(d, day)
        val la = Ledger(after, day)
        println("RED-T1 after end: used=$used japanHeld=${Goals.held(la, after.goals.first { it.id == japan })} free before=$freeBefore free after=${la.free(giro)} balance=${la.balance(giro)}")
    }

    /** Trip end takes the PARTNER's spending in a shared account out of my trip goal. */
    @Test fun tripEndTakesPartnersSpending() {
        val key = Partner.newKey()
        var paul = Partner.start(WalletData.fresh(day), "Paul")
        paul = Ops.setBalance(paul, "k1", 300_000, day)
        paul = Partner.setAccount(paul, "k1", true)
        var anna = Partner.join(WalletData.fresh(day), Partner.parsePair(Partner.pairText(paul.share!!, key))!!, "Anna")
        fun sync() {
            val (a1, pa) = Partner.packet(paul, now(), day)
            val (b1, pb) = Partner.packet(anna, now(), day)
            paul = Partner.apply(a1, pb, now()).data
            anna = Partner.apply(b1, pa, now()).data
        }
        sync()
        paul = Goals.add(paul, "Urlaub", 200_000, null, null, 0)
        val g = paul.goals.last().id
        paul = Goals.putIn(paul, g, 100_000, "k1", day)
        paul = Trip.start(paul, setOf(Trip.goalKey(g)), day)
        // Anna (at home) pays the groceries from the joint account; it syncs to Paul.
        val joint = anna.accounts.first { it.shareId != null }.id
        anna = Ops.addTx(anna, Tx(0, TxKind.OUT, 40_000, "Rewe Wocheneinkauf", joint, day, "groc")).first
        sync()
        val l = Ledger(paul, day)
        println("RED-T2 paul trip: tripSpent=${l.tripSpent} (Paul himself spent 0) txs=${paul.txs.filter { it.kind == TxKind.OUT }.map { it.title + "/" + it.sid }}")
        val (after, used) = Trip.end(paul, day)
        println("RED-T2 after end: used=$used UrlaubHeld=${Goals.held(Ledger(after, day), after.goals.first { it.id == g })} (was 100000)")
    }

    /** Year review: net worth by month uses TODAY's stock value for every month, so buys made this year look like losses. */
    @Test fun yearReviewWorthWithStockBuy() {
        var d = WalletData.fresh(LocalDate.of(2026, 1, 1))
        d = d.copy(settings = d.settings.copy(setupDone = true))
        d = Ops.updateAccount(d, d.accounts.first { it.id == "tr" }.copy(openingCents = 1_000_000, stocks = listOf(Stock("s1", "ETF", 0.0, 10_000))))
        val oct = LocalDate.of(2026, 10, 5)
        d = Stocks.buy(d, "tr", "s1", 50.0, 10_000, 0, oct, "2026-10-05T10:00")
        val l = Ledger(d, day)
        val y = Review.year(l, 2026)
        println("RED-T3 worthStart=${y.worthStart} worthByMonth=${y.worthByMonth} grew=${y.grewCents} (nothing was gained or lost: 500,00 cash became 500,00 of ETF at the same price)")
    }

    /** Month review: the biggest buy can be the partner's entry that this phone doesn't count (category not shared). */
    @Test fun monthReviewBiggestIsPartnersUncountedEntry() {
        val key = Partner.newKey()
        var paul = Partner.start(WalletData.fresh(day), "Paul")
        paul = Partner.setAccount(paul, "k1", true)
        var anna = Partner.join(WalletData.fresh(day), Partner.parsePair(Partner.pairText(paul.share!!, key))!!, "Anna")
        fun sync() {
            val (a1, pa) = Partner.packet(paul, now(), day)
            val (b1, pb) = Partner.packet(anna, now(), day)
            paul = Partner.apply(a1, pb, now()).data
            anna = Partner.apply(b1, pa, now()).data
        }
        sync()
        paul = Ops.addTx(paul, Tx(0, TxKind.OUT, 2_000, "Bäcker", "k1", day, "groc")).first
        val joint = anna.accounts.first { it.shareId != null }.id
        anna = Ops.addTx(anna, Tx(0, TxKind.OUT, 89_900, "Annas Laptop", joint, day, "shop")).first
        sync()
        val l = Ledger(paul, day)
        val st = l.monthStats(YearMonth.from(day))
        val m = Review.month(l, YearMonth.from(day))
        println("RED-T4 paul shared cats=${paul.share?.cats} spent=${st.spentCents} reviewOut=${m.outCents} biggest=${m.biggest?.title}/${m.biggest?.cents}")
    }

    /** Year review "under the limit in X of Y months" judges every past month with TODAY's limit and recurring rule. */
    @Test fun yearReviewUsesTodaysLimitForPastMonths() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = d.copy(settings = d.settings.copy(limitCountsRecurring = false))
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 50_000, "Supermarkt", giro, LocalDate.of(2026, 3, 10), "groc")).first
        d = Ops.addTx(d, Tx(0, TxKind.BILL, 70_000, "Miete", giro, LocalDate.of(2026, 3, 1), "rent")).first
        val off = Review.year(Ledger(d, day), 2026)
        val on = Review.year(Ledger(d.copy(settings = d.settings.copy(limitCountsRecurring = true)), day), 2026)
        println("RED-T5 March 2026, limit 800: recurring off -> under ${off.underMonths}/${off.limitMonths}; after 14 Dec default flip -> under ${on.underMonths}/${on.limitMonths}")
    }

    /** Contract term end drifts to the 28th after a February roll-over; and 'cancel by' with renew 1 month. */
    @Test fun contractEndDrift() {
        val r = Recurring("r1", "Handy", 2_999, 1, RepeatUnit.MONTH, day, "k1", 0, contractEnd = LocalDate.of(2026, 1, 31), notice = 0, noticeUnit = RepeatUnit.WEEK, renewMonths = 1)
        for (t in listOf(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 3, 1), LocalDate.of(2026, 4, 1)))
            println("RED-T6 today=$t status=${Contracts.status(r, t)}")
    }

    /** Price up on an "ask me first" payment with a variable amount. */
    @Test fun priceUpOnVariableBill() {
        var d = setUp()
        val giro = d.accounts[0].id
        val r = Recurring("r1", "Strom", 9_000, 1, RepeatUnit.MONTH, day, giro, 0, ask = true)
        d = d.copy(recurring = listOf(r))
        d = Ops.addTx(d, Tx(0, TxKind.BILL, 8_700, "Strom", giro, LocalDate.of(2026, 10, 1), sourceId = "r1")).first
        d = Ops.addTx(d, Tx(0, TxKind.BILL, 9_100, "Strom", giro, LocalDate.of(2026, 11, 1), sourceId = "r1")).first
        println("RED-T7 priceRise=${Contracts.priceRise(d, r, day)}")
    }
}
