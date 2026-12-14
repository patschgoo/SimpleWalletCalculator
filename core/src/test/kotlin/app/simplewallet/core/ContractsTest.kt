package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ContractsTest {
    private val today = LocalDate.of(2026, 12, 14)
    private fun rec(end: LocalDate?, n: Int = 3, u: RepeatUnit = RepeatUnit.MONTH, renew: Int = 12) =
        Recurring("r1", "Phone plan", 2500, 1, RepeatUnit.MONTH, LocalDate.of(2027, 1, 1), "k1", 0xFF3447D4, contractEnd = end, notice = n, noticeUnit = u, renewMonths = renew)

    @Test fun cancelByIsEndMinusNotice() {
        val s = Contracts.status(rec(LocalDate.of(2027, 3, 31)), today)!!
        assertEquals(LocalDate.of(2026, 12, 31), s.cancelBy)
        assertEquals(17L, s.daysLeft)
        assertEquals(s, Contracts.soon(rec(LocalDate.of(2027, 3, 31)), today))
        assertEquals(1, Contracts.toRemind(WalletData.fresh(today).copy(recurring = listOf(rec(LocalDate.of(2027, 3, 31)))), today.plusDays(5)).size)
    }

    @Test fun missedEndRollsOn() {
        val s = Contracts.status(rec(LocalDate.of(2026, 12, 20), 4, RepeatUnit.WEEK, 1), today)!!
        assertEquals(LocalDate.of(2027, 1, 20), s.end)
        assertEquals(LocalDate.of(2026, 12, 23), s.cancelBy)
    }

    @Test fun farAwayHasNoBadgeAndNoContractNothing() {
        assertNull(Contracts.soon(rec(LocalDate.of(2028, 3, 31)), today))
        assertNull(Contracts.status(rec(null), today))
    }

    @Test fun contractSurvivesSaving() {
        val d = WalletData.fresh(today).copy(recurring = listOf(rec(LocalDate.of(2027, 3, 31), 4, RepeatUnit.WEEK, 1)))
        val r = WalletJson.read(WalletJson.write(d), today).recurring.single()
        assertEquals(LocalDate.of(2027, 3, 31), r.contractEnd)
        assertEquals(4, r.notice); assertEquals(RepeatUnit.WEEK, r.noticeUnit); assertEquals(1, r.renewMonths)
    }

    @Test fun priceUpFromTheLastTwoBookings() {
        var d = WalletData.fresh(today).copy(recurring = listOf(rec(null)))
        d = Ops.addTx(d, Tx(0, TxKind.BILL, 3000, "Gym", "k1", LocalDate.of(2026, 11, 1), sourceId = "r1")).first
        assertNull(Contracts.priceRise(d, d.recurring.single(), today))
        d = Ops.addTx(d, Tx(0, TxKind.BILL, 3500, "Gym", "k1", LocalDate.of(2026, 12, 1), sourceId = "r1")).first
        assertEquals(500L, Contracts.priceRise(d, d.recurring.single(), today))
        assertNull(Contracts.priceRise(d, d.recurring.single(), LocalDate.of(2027, 6, 1)))
    }
}
