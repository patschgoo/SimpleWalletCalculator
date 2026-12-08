package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class RefundTest {
    private val day = LocalDate.of(2026, 12, 7)

    @Test fun refundLowersCategoryAndMonthSpending() {
        var d = WalletData.fresh(day)
        d = Ops.setBalance(d, "k1", 100_000, day)
        val cat = d.categories.first { !it.isIncome }.id
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 5_000, "Shoes", "k1", day, categoryId = cat)).first
        d = Ops.addTx(d, Tx(0, TxKind.IN, 2_000, "Shoes back", "k1", day, categoryId = cat)).first
        d = Ops.addTx(d, Tx(0, TxKind.IN, 180_000, "Pay", "k1", day, categoryId = "income")).first
        val l = Ledger(d, day)
        val m = l.monthStats(YearMonth.from(day))
        assertEquals(3_000L, m.spentCents)
        assertEquals(3_000L, m.byCategory.first { it.category.id == cat }.spentCents)
        assertEquals(180_000L, m.incomeCents)
        assertEquals(100_000L - 3_000 + 180_000, l.balance("k1"))
    }
}

class MonthlyGoalTest {
    private val day = LocalDate.of(2026, 12, 7)

    @Test fun oldMonthlySavingsGoalBecomesGoal() {
        var d = WalletData.fresh(day)
        d = d.copy(settings = d.settings.copy(savingsGoalCents = 30_000))
        val back = WalletJson.read(WalletJson.write(d), day)
        assertEquals(0L, back.settings.savingsGoalCents)
        val g = back.goals.single()
        assertEquals(true, g.monthly)
        assertEquals(30_000L, g.targetCents)
        // Reading again doesn't add a second one.
        assertEquals(1, WalletJson.read(WalletJson.write(back), day).goals.size)
    }

    @Test fun monthlyGoalCountsThisMonthsSaving() {
        var d = WalletData.fresh(day)
        d = Ops.setBalance(d, "k1", 100_000, day)
        d = Goals.add(d, "Save every month", 30_000, null, null, 0, monthly = true)
        d = Ops.putAside(d, "k1", 12_000, day)
        val l = Ledger(d, day)
        val g = d.goals.single()
        assertEquals(l.monthStats(YearMonth.from(day)).savedCents, Goals.progress(l, g))
        assertEquals(l.savingsTotal, Goals.potRoom(l))
    }
}

class OptionalCashCountTest {
    private val day = LocalDate.of(2026, 12, 7)

    @Test fun spendingAfterCountKeepsBalanceWhenMovingPockets() {
        var d = Ops.finishSetup(WalletData.fresh(day), listOf(
            Ops.SetupAccount("Konto", AccountKind.BANK, SavingsMode.PART, 100_000),
            Ops.SetupAccount("Cash", AccountKind.CASH, SavingsMode.PART, 0)
        ), LimitMode.SPEND, 50_000)
        val cash = d.accounts[1].id
        d = Cash.setCounts(d, cash, mapOf(2000 to 2), mapOf(5000 to 2), day)
        assertEquals(day, d.accounts[1].cashCountedOn)
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 1_200, "Bakery", cash, day)).first
        d = Cash.move(d, cash, mapOf(5000 to 1), false, day)
        val l = Ledger(d, day)
        assertEquals(12_800L, l.balance(cash))
        assertEquals(5_000L, l.savingsOf(cash))
        assertEquals(day, WalletJson.read(WalletJson.write(d), day).accounts[1].cashCountedOn)
    }
}

class PauseSkipTest {
    private val day = LocalDate.of(2026, 12, 7)

    @Test fun skipPauseResume() {
        var d = WalletData.fresh(day)
        d = Ops.addRecurring(d, Recurring("", "Netflix", 1_299, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 11), "k1", 0))
        val id = d.recurring.single().id
        d = Ops.skipNext(d, id)
        assertEquals(LocalDate.of(2027, 1, 11), d.recurring.single().nextDate)
        d = Ops.pauseRecurring(d, id, 3, day)
        assertEquals(LocalDate.of(2027, 3, 11), d.recurring.single().nextDate)
        assertEquals(LocalDate.of(2027, 1, 11), d.recurring.single().pausedNext)
        assertEquals(LocalDate.of(2027, 1, 11), WalletJson.read(WalletJson.write(d), day).recurring.single().pausedNext)
        d = Ops.resumeRecurring(d, id, day)
        assertEquals(LocalDate.of(2027, 1, 11), d.recurring.single().nextDate)
        assertEquals(null, d.recurring.single().pausedNext)
    }
}

class ArchiveSafetyTest {
    private val day = LocalDate.of(2026, 12, 7)

    @Test fun archiveOnlyEmptyAccounts() {
        var d = WalletData.fresh(day)
        d = Ops.setBalance(d, "k1", 10_000, day)
        assertEquals(false, Ops.canArchive(d, "k1", day))
        d = Ops.setBalance(d, "k1", 0, day)
        assertEquals(true, Ops.canArchive(d, "k1", day))
        d = Ops.setArchived(d, "k1", true)
        assertEquals(true, WalletJson.read(WalletJson.write(d), day).accounts.first { it.id == "k1" }.archived)
        assertEquals(false, d.settings.defaultAccountId == "k1")
    }

    @Test fun safetyCopyTiming() {
        assertEquals(true, Backup.safetyDue(null, 7, day))
        assertEquals(false, Backup.safetyDue(day.minusDays(3), 7, day))
        assertEquals(true, Backup.safetyDue(day.minusDays(7), 7, day))
        assertEquals(false, Backup.safetyDue(day.withDayOfMonth(1), 30, day))
        assertEquals(true, Backup.safetyDue(day.minusMonths(1), 30, day))
    }
}

class TourTest {
    @Test fun tourOnlyForNewWallets() {
        val day = LocalDate.of(2026, 12, 8)
        assertEquals(false, WalletData.fresh(day).settings.tourSeen)
        val old = WalletJson.write(WalletData.fresh(day)).replace("\"tourSeen\":false,", "").replace(",\"tourSeen\":false", "")
        assertEquals(true, WalletJson.read(old, day).settings.tourSeen)
    }
}
