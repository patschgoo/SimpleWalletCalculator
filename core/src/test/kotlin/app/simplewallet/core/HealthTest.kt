package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** "Check my data" (SYN-03): Health.check finds money states that can't be right; Health.repair fixes one each. */
class HealthTest {
    private val day = LocalDate.of(2026, 12, 1)

    private fun wallet(): WalletData = Ops.finishSetup(
        WalletData.fresh(day.minusDays(10)),
        listOf(Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000), Ops.SetupAccount("Bargeld", AccountKind.CASH, SavingsMode.NONE, 0)),
        LimitMode.SPEND, 100_000
    )

    private fun giro(d: WalletData) = d.accounts.first { it.name == "Giro" }.id
    private fun cash(d: WalletData) = d.accounts.first { it.kind == AccountKind.CASH }.id

    private fun withGoal(d: WalletData, cents: Cents): Pair<WalletData, String> {
        val d1 = Goals.add(d, "Japan", 500_000, null, null, 0xFFF472B6)
        val g = d1.goals.last().id
        return Goals.putIn(d1, g, cents, giro(d1), day.minusDays(5)) to g
    }

    @Test fun cleanWalletHasNothing() {
        val (d, _) = withGoal(wallet(), 100_000)
        assertEquals(emptyList<HealthIssue>(), Health.check(d, day))
    }

    @Test fun goalsAboveTheBalanceAreFoundAndReleased() {
        val (d0, g) = withGoal(wallet(), 300_000)
        // Spending the goal's money as if it were free (older bug paths): free money goes below 0.
        val d = Ops.addTx(d0, Tx(0, TxKind.OUT, 50_000, "Rent", giro(d0), day.minusDays(2))).first
        assertEquals(-50_000L, Ledger(d, day).free(giro(d)))
        val issues = Health.check(d, day)
        assertEquals(1, issues.size)
        val i = issues[0]
        assertEquals(HealthKind.OVER_SET_ASIDE, i.kind)
        assertEquals(50_000L, i.cents)
        assertEquals("Giro", i.name)
        val fixed = Health.repair(d, i, day)
        val l = Ledger(fixed, day)
        assertEquals(0L, l.free(giro(fixed)))
        assertEquals(250_000L, Goals.held(l, fixed.goals.first { it.id == g }))
        assertEquals(250_000L, l.balance(giro(fixed)))
        assertTrue(Health.check(fixed, day).isEmpty())
        // Repairing again changes nothing.
        assertEquals(fixed, Health.repair(fixed, i, day))
    }

    @Test fun moneyOfADeletedGoalIsFoundAndReleased() {
        val (d0, _) = withGoal(wallet(), 100_000)
        // An older version deleted the goal but left its money set aside.
        val d = d0.copy(goals = emptyList())
        assertEquals(100_000L, Ledger(d, day).goalIn(giro(d)))
        val issues = Health.check(d, day)
        assertEquals(listOf(HealthKind.LOST_GOAL_MONEY), issues.map { it.kind })
        assertEquals(100_000L, issues[0].cents)
        val fixed = Health.repair(d, issues[0], day)
        assertEquals(0L, Ledger(fixed, day).goalIn(giro(fixed)))
        assertEquals(300_000L, Ledger(fixed, day).free(giro(fixed)))
        assertTrue(Health.check(fixed, day).isEmpty())
    }

    @Test fun deletedGoalMoneyAboveTheBalanceIsOneProblem() {
        val (d0, _) = withGoal(wallet(), 300_000)
        val d = Ops.addTx(d0.copy(goals = emptyList()), Tx(0, TxKind.OUT, 50_000, "Rent", giro(d0), day.minusDays(2))).first
        // Releasing the lost money fixes both, so only that one is listed.
        assertEquals(listOf(HealthKind.LOST_GOAL_MONEY), Health.check(d, day).map { it.kind })
        val fixed = Health.repair(d, Health.check(d, day)[0], day)
        assertTrue(Health.check(fixed, day).isEmpty())
    }

    @Test fun cashCountNotMatchingTheBalance() {
        val w = wallet()
        val c = cash(w)
        // 20 € spent, then counted: 2 × 50 € (the count sets the balance to 100 €).
        val spent = Ops.addTx(w, Tx(0, TxKind.OUT, 2_000, "Bakery", c, day.minusDays(3))).first
        val counted = Cash.setCounts(spent, c, mapOf(5000 to 2), emptyMap(), day.minusDays(2))
        assertEquals(10_000L, Ledger(counted, day).nativeBalance(c))
        assertTrue(Health.check(counted, day).isEmpty())
        // Spending after the count is normal: the count is just older.
        val later = Ops.addTx(counted, Tx(0, TxKind.OUT, 1_000, "Coffee", c, day.minusDays(1))).first
        assertTrue(Health.check(later, day).isEmpty())
        // The bakery entry from before the count is deleted: the balance moves, nothing new was entered.
        val bakery = counted.txs.first { it.title == "Bakery" }.id
        val d = Ops.deleteTx(counted, bakery)
        val issues = Health.check(d, day)
        assertEquals(1, issues.size)
        assertEquals(HealthKind.CASH_COUNT, issues[0].kind)
        assertEquals(10_000L, issues[0].cents)
        assertEquals(12_000L, issues[0].other)
        val fixed = Health.repair(d, issues[0], day)
        assertEquals(10_000L, Ledger(fixed, day).nativeBalance(c))
        assertTrue(Health.check(fixed, day).isEmpty())
    }

    @Test fun shareOfADeletedPaymentIsFoundAndClosed() {
        val w = wallet()
        val r = Recurring("sp", "Spotify", 1_799, 1, RepeatUnit.MONTH, day.minusDays(1), giro(w), 0, shares = listOf(Share("Max", 450)))
        val booked = Ops.processRecurring(w.copy(recurring = listOf(r)), day)
        val owed = booked.owed.single()
        assertEquals("Max", owed.name)
        assertTrue(Health.check(booked, day).isEmpty())
        // Money lent the normal way is never flagged.
        assertTrue(Health.check(Ops.lend(booked, "Lena", 4_000, giro(booked), day.minusDays(1)), day).isEmpty())
        val bill = booked.txs.first { it.kind == TxKind.BILL }.id
        val d = Ops.deleteTx(booked, bill)
        val issues = Health.check(d, day)
        assertEquals(listOf(HealthKind.OWED_ORPHAN), issues.map { it.kind })
        assertEquals("Max", issues[0].name)
        assertEquals("Spotify", issues[0].note)
        assertEquals(450L, issues[0].cents)
        val fixed = Health.repair(d, issues[0], day)
        assertTrue(fixed.owed.isEmpty())
        assertTrue(Health.check(fixed, day).isEmpty())
    }

    @Test fun notNowHidesOnlyWhatWasThere() {
        val (d0, _) = withGoal(wallet(), 300_000)
        val d = Ops.addTx(d0, Tx(0, TxKind.OUT, 50_000, "Rent", giro(d0), day.minusDays(2))).first
        val issues = Health.check(d, day)
        val ignored = issues.map { it.key }.toSet()
        assertTrue(Health.quiet(issues, ignored).isEmpty())
        // More goes missing: the amount changes, so it counts as new and shows again.
        val worse = Ops.addTx(d, Tx(0, TxKind.OUT, 10_000, "Food", giro(d), day.minusDays(1))).first
        assertEquals(1, Health.quiet(Health.check(worse, day), ignored).size)
    }

    @Test fun newSettingsSurviveTheFile() {
        val w = wallet()
        val s = w.settings.copy(autoBackupOn = true, autoBackupUri = "content://x/tree/primary%3ASW", autoBackupFolder = "Nextcloud › SimpleWallet", healthIgnored = setOf("CASH_COUNT:cash:1:2"))
        val back = WalletJson.read(WalletJson.write(w.copy(settings = s)), day).settings
        assertEquals(true, back.autoBackupOn)
        assertEquals(s.autoBackupUri, back.autoBackupUri)
        assertEquals(s.autoBackupFolder, back.autoBackupFolder)
        assertEquals(s.healthIgnored, back.healthIgnored)
        // Older files: off, nothing picked.
        val old = WalletJson.read(WalletJson.write(w), day).settings
        assertEquals(false, old.autoBackupOn)
        assertEquals(null, old.autoBackupUri)
        assertTrue(old.healthIgnored.isEmpty())
    }

    @Test fun autoBackupWeeklyAndKeepsTheNewest() {
        val today = LocalDate.of(2026, 12, 14)
        assertTrue(AutoBackup.due(null, null, today))
        assertTrue(!AutoBackup.due(LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 8), today))
        assertTrue(AutoBackup.due(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 7), today))
        // Failed today: not again by itself until tomorrow.
        assertTrue(!AutoBackup.due(LocalDate.of(2026, 12, 1), today, today))
        assertTrue(AutoBackup.due(LocalDate.of(2026, 12, 1), today.minusDays(1), today))
        assertEquals(LocalDate.of(2026, 12, 21), AutoBackup.next(today))
        assertEquals("simplewallet-auto-2026-12-14_061005.json", AutoBackup.fileName(java.time.LocalDateTime.of(2026, 12, 14, 6, 10, 5)))
        val names = (1..7).map { "simplewallet-auto-2026-12-0${it}_060000.json" } + "simplewallet-backup-2026-12-01.json" + "notes.txt"
        assertEquals(listOf("simplewallet-auto-2026-12-02_060000.json", "simplewallet-auto-2026-12-01_060000.json"), AutoBackup.toDelete(names))
    }
}
