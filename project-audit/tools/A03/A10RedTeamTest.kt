package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** A10 red team scratch checks (round 3). Each test prints "A10|" lines; asserts document the observed behaviour. */
class A10RedTeamTest {
    private val day = LocalDate.of(2026, 12, 10)

    private fun setUp(mode: LimitMode = LimitMode.SPEND, amount: Cents = 100_000, card: Boolean = false): WalletData = Ops.finishSetup(
        WalletData.fresh(day),
        listOfNotNull(
            Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000),
            Ops.SetupAccount("Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, 820_000),
            if (card) Ops.SetupAccount("Visa", AccountKind.CARD, SavingsMode.NONE, 0) else null
        ),
        mode, amount
    )

    // ---------- D1 / ARC-02: re-run of the old-correction double count ----------
    @Test fun d1_oldCorrectionCountsGoalMoneyTwice() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Goals.add(d, "Laptop", 100_000, null, null, 0)
        val g = d.goals[0].id
        // PR 57 build: GOAL took 50.000 out of Giro (shown 250.000); user corrected to the bank's 300.000 -> ADJ +50.000.
        d = Ops.addTx(d, Tx(0, TxKind.GOAL, 50_000, "Laptop", giro, day.minusDays(1), sourceId = g)).first
        d = Ops.addTx(d, Tx(0, TxKind.ADJ, 50_000, "Balance corrected", giro, day.minusDays(1))).first
        val l = Ledger(WalletJson.read(WalletJson.write(d), day), day)
        println("A10|D1 giro=${l.balance(giro)} free=${l.free(giro)} goalIn=${l.goalIn(giro)} (bank says 300000)")
        assertEquals(350_000L, l.balance(giro))
    }

    // ---------- PERF-1: which planned ids collide ----------
    @Test fun perf1_collidingPlannedIds() {
        val ids = (1..200).map { "p$it" }
        val open = ids.associateBy { "overdue:$it".hashCode() }
        val pairs = ids.mapNotNull { id -> open["overdue:$id".hashCode() + 1]?.let { other -> id to other } }
        println("A10|PERF-1 overdue pairs (pay of first == open of second) among p1..p200: ${pairs.size}, e.g. ${pairs.take(6)}")
        // Due-day notes: tag planned:<id>:<date>. Same id on the next day only (an edited date), so no cross-id clash expected.
        val due = (1..200).flatMap { n -> (1..28).map { dd -> "planned:p$n:2026-12-${dd.toString().padStart(2, '0')}" } }
        val codes = due.groupBy { it.hashCode() }
        val cross = due.mapNotNull { t -> codes[t.hashCode() + 1]?.firstOrNull { o -> o.split(':')[1] != t.split(':')[1] }?.let { t to it } }
        println("A10|PERF-1 due-note cross-id clashes: ${cross.size} ${cross.take(3)}")
        assertTrue(pairs.isNotEmpty())
    }

    // ---------- NEW: card debt x Set aside cap ----------
    @Test fun cardDebtIsIgnoredBySetAsideCapAndFree() {
        var d = setUp(card = true)
        val giro = d.accounts[0].id
        val visa = d.accounts[2].id
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 50_000, "Flug", visa, day.minusDays(2), categoryId = "travel")).first
        val l0 = Ledger(d, day)
        val room = Ops.asideRoom(d, giro).first
        d = Goals.add(d, "Japan trip", 300_000, null, null, 0)
        val g = d.goals[0].id
        val maxGoal = Goals.maxPutIn(d, g, giro, day)
        println("A10|CARD before: giro balance=${l0.balance(giro)} shown(after card)=${l0.shown(giro)} free=${l0.free(giro)} spendable=${l0.spendable} asideRoom=$room maxPutIn=$maxGoal")
        d = Goals.putIn(d, g, 300_000, giro, day)
        d = Ops.payCard(d, visa, 50_000, day)
        val l1 = Ledger(d, day)
        println("A10|CARD after put-in 3000 + pay-off: giro balance=${l1.balance(giro)} goalIn=${l1.goalIn(giro)} free=${l1.free(giro)} spendable=${l1.spendable} held=${Goals.held(l1, d.goals[0])}")
        assertEquals(300_000L, room)       // ignores the 500 the card owes
        assertEquals(-50_000L, l1.free(giro))
    }

    // ---------- NEW: travel mode x goals ----------
    @Test fun travelModeLeavesTripGoalOutAndSpentHitsTripAtOnce() {
        var d = setUp(LimitMode.SPEND, 100_000)
        val giro = d.accounts[0].id
        val tg = d.accounts[1].id
        d = Goals.add(d, "Japan trip", 200_000, null, null, 0)
        val japan = d.goals[0].id
        d = Goals.putIn(d, japan, 200_000, giro, day.minusDays(30))
        d = Goals.add(d, "Notgroschen", 820_000, null, tg, 0)   // savings account goal on Tagesgeld
        d = Ops.setTravel(d, true, day, 150_000).first
        d = d.copy(settings = d.settings.copy(tripBudgetOn = true))
        val l = Ledger(d, day)
        println("A10|TRAVEL spendable=${l.travelSpendable} (giro 300000 incl. 200000 Japan goal, Tagesgeld 820000 = savings-account goal 'Notgroschen') left=${l.monthStats(YearMonth.from(day)).leftCents}")
        // Paying for the trip with the goal: "Spent" books one OUT for the whole goal today.
        d = Goals.spend(d, japan, "travel", day)
        val l2 = Ledger(d, day)
        println("A10|TRAVEL after Spent: tripSpent=${l2.tripSpent} tripLeft=${l2.tripLeft} travelSpendable=${l2.travelSpendable} monthSpent=${l2.monthStats(YearMonth.from(day)).spentCents}")
        val (_, used) = Ops.setTravel(d, false, day)
        println("A10|TRAVEL end trip: 'of it from savings' = $used")
        assertEquals(920_000L, l.travelSpendable)   // 300000 - 200000 + 820000: savings-account goal money spendable, buy goal money not
        assertEquals(200_000L, l2.tripSpent)
    }

    // ---------- Recognition / Names sweep ----------
    @Test fun recognitionSweep() {
        val d = WalletData.fresh(day)
        val valid = d.categories.map { it.id }.toSet()
        val samples = listOf("Jack & Jones", "Fritz-Kola", "Ben & Jerry's", "Beitrag Jan", "Vereinsbeitrag Jan", "Max Bahr", "Tim Hortons", "Paul Hewitt",
            "Lisa Wohnung Kaution", "Hugo Boss", "Leo Tankstelle", "Emma Matratze", "Mila Cafe", "Peek & Cloppenburg", "Tchibo", "Pizza mit Hans",
            "Überweisung Mama", "PayPal an Lena", "Aldi Süd", "dm Drogerie", "Arzt Rechnung", "Kino mit Tom", "Tom Tailor", "Edeka Nina",
            "Rossmann", "Apotheke", "Netflix Abo", "Strom Vattenfall", "Bäcker", "Uber Eats", "Lieferando", "Wolt", "Dönerladen", "Bio Company", "Spotify Familie",
            "Geschenk Oma", "Miete Januar", "Lotto", "Tierarzt Luna", "Hund Luna Futter", "Zoe Kleid", "Kaufland", "Primark", "Action", "Müller Drogerie", "Rewe to go")
        for (s in samples) {
            val g = Recognition.guess(s, emptyMap(), valid)
            println("A10|REC '" + s + "' -> " + (g?.let { it.categoryId + " (" + it.word + (if (it.person) ", person" else "") + ")" } ?: "none"))
        }
    }

    // ---------- re-tests of weak MEDIUMs ----------
    @Test fun logic003_keepModeFarBelowFloorNoWarning() {
        var d = setUp(LimitMode.KEEP, 400_000)
        d = d.copy(settings = d.settings.copy(budgetWarnOn = true))
        val giro = d.accounts[0].id
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 5_000, "Rewe", giro, day, categoryId = "groc")).first
        val l = Ledger(d, day)
        val st = l.monthStats(YearMonth.from(day))
        val r = BudgetAlerts.due(l, day, emptySet())
        println("A10|LOGIC-003 limit=${st.limitCents} counted=${st.countedCents} over=${st.over} alerts=${r.alerts.size}")
        assertEquals(0, r.alerts.size)
    }

    @Test fun logic018_countRecurringIncludesSavingsPlanFromLockedAccount() {
        var d = setUp(LimitMode.SPEND, 100_000)
        val tg = d.accounts[1].id
        d = d.copy(settings = d.settings.copy(limitCountsRecurring = true))
        d = Ops.addRecurring(d, Recurring("", "ETF Sparplan", 20_000, 1, RepeatUnit.MONTH, day.plusDays(5), tg, 0xFF000000))
        val st = Ledger(d, day).monthStats(YearMonth.from(day))
        println("A10|LOGIC-018 counted=${st.countedCents} recurringDue=${st.recurringDueCents} left=${st.leftCents}")
    }

    @Test fun logic005_twoGoalsSameEuros() {
        var d = setUp()
        val tg = d.accounts[1].id
        d = Goals.add(d, "Notgroschen", 1_000_000, null, tg, 0)
        d = Goals.add(d, "Auto", 300_000, null, null, 0)
        d = Goals.putIn(d, d.goals[1].id, 300_000, tg, day)
        val l = Ledger(d, day)
        println("A10|LOGIC-005 shown: ${d.goals.map { it.name + "=" + Goals.shown(l, it) }} tagesgeld=${l.balance(tg)}")
        assertEquals(1_120_000L, d.goals.sumOf { Goals.shown(l, it) })
    }

    // ---------- NEW: archive x goal money ----------
    @Test fun archivedEmptyAccountKeepsGoalSliceAndDragsSpendable() {
        var d = Ops.finishSetup(WalletData.fresh(day), listOf(
            Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000),
            Ops.SetupAccount("Konto 2", AccountKind.BANK, SavingsMode.PART, 100_000)), LimitMode.KEEP, 0)
        val giro = d.accounts[0].id
        val k2 = d.accounts[1].id
        d = Goals.add(d, "Sofa", 100_000, null, null, 0)
        d = Goals.putIn(d, d.goals[0].id, 100_000, k2, day.minusDays(3))
        // Konto 2 is emptied (moved to Giro), e.g. the user closes that bank account.
        d = Ops.addTx(d, Tx(0, TxKind.MOVE, 100_000, "Umzug", k2, day.minusDays(1), toAccountId = giro)).first
        val can = Ops.canArchive(d, k2, day)
        if (can) d = Ops.setArchived(d, k2, true)
        val l = Ledger(d, day)
        println("A10|ARCHIVE canArchive=$can k2 balance=${l.balance(k2)} goalIn(k2)=${l.goalIn(k2)} free(k2)=${l.free(k2)} spendable=${l.spendable} (Giro 400000 all free) goalHeld=${Goals.held(l, d.goals[0])} sources=${Goals.sources(d, d.goals[0]).map { it.name }}")
    }
}
