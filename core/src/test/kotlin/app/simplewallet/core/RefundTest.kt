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
