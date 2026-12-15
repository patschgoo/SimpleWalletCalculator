package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * SYN (final synthesis) independent re-checks of the most important findings. Each assert states TODAY's
 * behaviour at 9f591de, so a passing test = the problem is reproduced.
 */
class SYNCheckTest {
    private val day = LocalDate.of(2026, 12, 10)

    private fun setUp(card: Boolean = false): WalletData = Ops.finishSetup(
        WalletData.fresh(day),
        listOfNotNull(
            Ops.SetupAccount("Girokonto", AccountKind.BANK, SavingsMode.PART, 234_050),
            Ops.SetupAccount("Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, 820_000),
            if (card) Ops.SetupAccount("Visa", AccountKind.CARD, SavingsMode.NONE, 0) else null
        ),
        LimitMode.SPEND, 80_000
    )

    // PERF-1: request code of "open" for p13 equals "Mark paid" (code + 1) for p12 (Reminders.kt:136,146).
    @Test fun perf1_requestCodesCollide() {
        var hits = 0
        for (n in 1..99) if ("overdue:p${n + 1}".hashCode() == "overdue:p$n".hashCode() + 1) hits++
        println("SYN|PERF-1 colliding neighbour pairs among p1..p100: $hits of 99")
        assertEquals("overdue:p12".hashCode() + 1, "overdue:p13".hashCode())
    }

    // ARC-01 / LOGIC-004 / CODE-02: after a main-currency switch, payday amount is not converted and no account
    // can feed a goal any more (all old accounts are now "kept in" the old currency).
    @Test fun currencySwitch_goalsCannotBeFilledAndPaydayNotConverted() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = d.copy(settings = d.settings.copy(rates = mapOf("CHF" to 0.94)))
        d = Goals.add(d, "Laptop", 100_000, null, null, 0)
        val g = d.goals.last().id
        d = Goals.setPayday(d, g, 10_000, null, giro)
        val before = Goals.sources(d, d.goals.last()).size
        val sw = Ops.switchMainCurrency(d, "CHF")
        val after = Goals.sources(sw, sw.goals.last()).size
        println("SYN|ARC-01 sources before=$before after=$after payCents=${sw.goals.last().payCents} target=${sw.goals.last().targetCents}")
        assertEquals(10_000L, sw.goals.last().payCents)   // 100 EUR became 100 CHF without conversion... only by luck close; JPY would be 100 JPY
        assertEquals(0, after)                             // nothing can be set aside for the goal any more
        assertTrue(before > 0)
    }

    // ARC-06 / LOGIC-002: a locked cash account is unlocked by the migration on load.
    @Test fun lockedCashUnlockedOnLoad() {
        var d = setUp()
        d = d.copy(accounts = d.accounts + Account("a900", "Notfall-Bargeld", AccountKind.CASH, SavingsMode.NONE, openingCents = 30_000, locked = true), nextId = d.nextId + 1)
        val before = Ledger(d, day).spendable
        val r = WalletJson.read(WalletJson.write(d), day)
        val after = Ledger(r, day).spendable
        println("SYN|ARC-06 locked after load=${r.accounts.first { it.id == "a900" }.locked} spendable $before -> $after")
        assertEquals(30_000L, after - before)
    }

    // PROD-103: money paid back via + Received leaves "owes you" open.
    @Test fun receivedDoesNotCloseOwed() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.lend(d, "Lena", 4_000, giro, day.minusDays(5))
        d = Ops.receive(d, Tx(0, TxKind.IN, 4_000, "Lena", giro, day), 0, null)
        val l = Ledger(d, day)
        println("SYN|PROD-103 open owed=${l.openOwed.map { it.name }} openOwedCents=${l.openOwedCents}")
        assertEquals(1, l.openOwed.size)
    }

    // RED-01: Set aside cap ignores what the card paid from this account owes.
    @Test fun setAsideCapIgnoresCardDebt() {
        var d = setUp(card = true)
        val giro = d.accounts[0].id
        val visa = d.accounts[2].id
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 50_000, "Flug", visa, day.minusDays(2), categoryId = "travel")).first
        val room = Ops.asideRoom(d, giro).first
        d = Ops.putAside(d, giro, room, day)
        d = Ops.payCard(d, visa, 50_000, day)
        val l = Ledger(d, day)
        println("SYN|RED-01 room=$room free after pay-off=${l.free(giro)} setAside after=${l.savingsOf(giro)} spendable=${l.spendable}")
        assertEquals(234_050L, room)                 // cap = whole balance although Visa owes 500 from it
        assertEquals(184_050L, l.savingsOf(giro))    // plain set-aside money silently shrank by the card pay-off
        // (with a goal Set aside instead, free goes to -500: see A10 cardDebtIsIgnoredBySetAsideCapAndFree)
    }

    // LOGIC-005: a savings-account goal counts money already set aside for a slice goal in the same account.
    @Test fun sameEurosInTwoGoals() {
        var d = setUp()
        val tg = d.accounts[1].id
        d = Goals.add(d, "Notgroschen", 1_000_000, null, tg, 0)
        d = Goals.add(d, "Auto", 300_000, null, null, 0)
        d = Goals.putIn(d, d.goals[1].id, 300_000, tg, day)
        val l = Ledger(d, day)
        val shown = d.goals.sumOf { Goals.shown(l, it) }
        println("SYN|LOGIC-005 goals shown=$shown account=${l.balance(tg)}")
        assertTrue(shown > l.balance(tg))
    }
}
