package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Setup step 3: pay, rent and subscriptions typed during setup become monthly Recurring items. */
class SetupMonthlyTest {
    private val today = LocalDate.of(2026, 12, 11)
    private val accounts = listOf(
        Ops.SetupAccount("Girokonto", AccountKind.BANK, SavingsMode.PART, 150_000),
        Ops.SetupAccount("  ", AccountKind.CASH, SavingsMode.PART, 0),
        Ops.SetupAccount("Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, 800_000),
        Ops.SetupAccount("Visa", AccountKind.CARD, SavingsMode.NONE, -20_000)
    )

    private fun setUp(monthly: List<Ops.SetupMonthly>) =
        Ops.finishSetup(WalletData.fresh(today), accounts, LimitMode.SPEND, 80_000, monthly, today)

    @Test
    fun stepThreeCreatesMonthlyRecurring() {
        val d = setUp(listOf(
            Ops.SetupMonthly("Lohn", 180_000, 28, income = true, accountIndex = 2),
            Ops.SetupMonthly("Miete", 65_000, 1, income = false),
            Ops.SetupMonthly(" Netflix ", 1_299, 15, income = false),
            Ops.SetupMonthly("Spotify", 1_099, 11, income = false)
        ))
        val giro = d.accounts.first { it.name == "Girokonto" }.id
        val tagesgeld = d.accounts.first { it.name == "Tagesgeld" }.id
        assertEquals(4, d.recurring.size)
        d.recurring.forEach { assertEquals(1, it.every); assertEquals(RepeatUnit.MONTH, it.unit) }

        val pay = d.recurring.first { it.name == "Lohn" }
        assertTrue(pay.income)
        assertTrue(pay.ask)
        assertEquals(180_000L, pay.amountCents)
        assertEquals(tagesgeld, pay.accountId)
        assertEquals(LocalDate.of(2026, 12, 28), pay.nextDate)
        assertTrue(d.categories.any { it.id == pay.categoryId && it.isIncome })

        val rent = d.recurring.first { it.name == "Miete" }
        assertFalse(rent.income)
        assertFalse(rent.ask)
        assertEquals(giro, rent.accountId)
        assertEquals(LocalDate.of(2027, 1, 1), rent.nextDate)

        assertEquals(LocalDate.of(2026, 12, 15), d.recurring.first { it.name == "Netflix" }.nextDate)
        // Due today: the balance typed now already has it, so the first one is next month.
        assertEquals(LocalDate.of(2027, 1, 11), d.recurring.first { it.name == "Spotify" }.nextDate)
        // Nothing booked yet, so the typed balances stay as they are.
        assertTrue(d.txs.isEmpty())
        // Ids stay unique.
        assertEquals(d.recurring.size, d.recurring.map { it.id }.toSet().size)
        assertTrue(d.recurring.none { r -> d.accounts.any { it.id == r.id } })
    }

    @Test
    fun the31stStaysOnTheLastDays() {
        val d = setUp(listOf(Ops.SetupMonthly("Rate", 10_000, 31, income = false)))
        val r = d.recurring.single()
        assertEquals(LocalDate.of(2026, 12, 31), r.nextDate)
        assertEquals(LocalDate.of(2027, 1, 31), Recur.after(r, r.nextDate))
        assertEquals(LocalDate.of(2027, 2, 28), Recur.after(r, LocalDate.of(2027, 1, 31)))
        assertEquals(LocalDate.of(2027, 3, 31), Recur.after(r, LocalDate.of(2027, 2, 28)))
    }

    @Test
    fun emptyOrBadRowsAndCardsAreSkippedOrRedirected() {
        val d = setUp(listOf(
            Ops.SetupMonthly("", 5_000, 3, income = false),
            Ops.SetupMonthly("Gym", 0, 3, income = false),
            Ops.SetupMonthly("Phone", 2_000, 5, income = false, accountIndex = 3)
        ))
        val r = d.recurring.single()
        assertEquals("Phone", r.name)
        // A card can't be picked for setup rows: it falls back to the everyday account.
        assertEquals(d.settings.defaultAccountId, r.accountId)
    }

    @Test
    fun skipKeepsSetupAsBefore() {
        val d = setUp(emptyList())
        assertTrue(d.recurring.isEmpty())
        assertTrue(d.settings.setupDone)
        assertEquals(3, d.accounts.size)
    }
}
