package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** Decision 11 A (RED-01): what a card paid from an account owes comes off its free money and set-aside room. */
class CardFreeTest {
    private val day = LocalDate.of(2026, 12, 11)

    private fun setUp(owed: Long): WalletData {
        var d = Ops.finishSetup(
            WalletData.fresh(day),
            listOf(Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 204_000)),
            LimitMode.SPEND, 100_000
        )
        d = Ops.addAccount(d, "Visa", AccountKind.CARD, SavingsMode.NONE)
        val giro = d.accounts[0].id
        d = d.copy(accounts = d.accounts.map { if (it.kind == AccountKind.CARD) it.copy(payFromId = giro) else it })
        return Ops.setBalance(d, d.accounts.last().id, -owed, day)
    }

    @Test fun cardDebtComesOffFreeAndSetAsideRoom() {
        val d = setUp(50_000)
        val giro = d.accounts[0].id
        val l = Ledger(d, day)
        assertEquals(204_000L, l.balance(giro))
        assertEquals(154_000L, l.freeAfterCards(giro))
        assertEquals(154_000L, l.shown(giro))
        assertEquals(154_000L to 0L, Ops.asideRoom(d, giro))
    }

    @Test fun setAsideCanNoLongerGoNegativeAfterPayOff() {
        var d = setUp(50_000)
        val giro = d.accounts[0].id
        val (room, _) = Ops.asideRoom(d, giro)
        d = Ops.putAside(d, giro, room, day)
        d = Ops.payCard(d, d.accounts.last().id, 50_000, day)
        val l = Ledger(d, day)
        assertEquals(0L, l.free(giro))
        assertEquals(0L, l.freeAfterCards(giro))
    }

    @Test fun debtBiggerThanFreeLeavesNothingToSetAside() {
        val d = setUp(300_000)
        assertEquals(0L to 0L, Ops.asideRoom(d, d.accounts[0].id))
    }

    @Test fun freeAfterBillsIsSpendableAfterCards() {
        val d = setUp(50_000)
        val l = Ledger(d, day)
        assertEquals(l.spendable - l.stillDueThisMonth(), l.freeAfterBills())
        assertEquals(154_000L - l.stillDueThisMonth(), l.freeAfterBills())
    }
}
