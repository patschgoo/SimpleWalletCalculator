package app.simplewallet.core

import java.time.LocalDate
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/** SYN update pass: independent re-check of the core part of INV2-01, INV3-15, ADD-06, INV2-08, ADD-07. Scratch only. */
class SYN2CheckTest {
    private val today = LocalDate.of(2026, 12, 10)

    /** INV2-01: card owes 100 EUR; user types 100 (positive, as the card sheet shows). */
    @Test fun inv2_01_cardPositiveOwedBecomesIncome() {
        var d = WalletData.fresh(today).copy(
            accounts = listOf(Account("k1", "Giro", openingCents = 200_000), Account("c1", "Visa", AccountKind.CARD, SavingsMode.NONE, payFromId = "k1")),
            settings = Settings(setupDone = true, defaultAccountId = "k1"))
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 10_000, "Shop", "c1", today, categoryId = "other")).first
        val before = Ledger(d, today)
        val after = Ops.correctBalance(d, "c1", 10_000, today, asEntry = true)
        val la = Ledger(after, today)
        val t = after.txs.last()
        println("SYN2 INV2-01: card before=${before.nativeBalance("c1")} after=${la.nativeBalance("c1")} booked=${t.kind} ${t.amountCents} cat=${t.categoryId} total before=${before.total} after=${la.total}")
        assertEquals(TxKind.IN, t.kind); assertEquals(20_000L, t.amountCents)
    }

    /** ADD-06: Money.parse overflows on a long number. */
    @Test fun add06_parseOverflow() {
        val a = Money.parse("100000000000000000"); val b = Money.parse("92233720368547758"); val c = Money.parse("1.234,56")
        println("SYN2 ADD-06: 1e17 -> $a ; 92233720368547758 -> $b ; 1.234,56 -> $c")
        assertTrue(a != null && a < 0)
    }

    /** INV3-15: deleting a non-income money-in category moves its entries to Income. */
    @Test fun inv3_15_deleteTaxBackMakesIncome() {
        var d = Ops.finishSetup(WalletData.fresh(today), listOf(Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000)), LimitMode.SPEND, 100_000)
        val giro = d.accounts[0].id
        d = Goals.add(d, "Urlaub", 100_000, null, giro, 0)
        d = Goals.setPayday(d, d.goals[0].id, 20_000, null, null)
        d = Ops.addTx(d, Tx(0, TxKind.IN, 5_000, "Steuer", giro, today, categoryId = "in_tax")).first
        val (d1, m1) = Goals.automatic(d, today)
        val d2 = Ops.deleteCategory(d1, "in_tax")
        val (_, m3) = Goals.automatic(d2, today)
        val cat = d2.txs.first { it.title == "Steuer" }.categoryId
        println("SYN2 INV3-15: before msgs=$m1 ; after delete category=$cat msgs=$m3")
        assertEquals(MoneyIn.SALARY, cat)
        assertTrue(m3.any { it.startsWith("payday|") })
    }

    /** INV2-08: shares above the total. */
    @Test fun inv2_08_sharesAboveTotal() {
        var d = WalletData.fresh(today).copy(accounts = listOf(Account("k1", "Giro", openingCents = 10_000)), settings = Settings(setupDone = true, defaultAccountId = "k1"))
        val r = Recurring("", "Netflix", 1_000, 1, RepeatUnit.MONTH, today, "k1", 0xFF16A34A, shares = listOf(Share("Max", 900), Share("Lena", 900)))
        d = Ops.processRecurring(Ops.addRecurring(d, r), today)
        println("SYN2 INV2-08: paid 1000, owed to you ${d.owed.sumOf { it.amountCents }}")
        assertEquals(1_800L, d.owed.sumOf { it.amountCents })
    }

    /** ADD-07: hidden written unsorted. */
    @Test fun add07_hiddenOrder() {
        val d = WalletData.fresh(today).copy(hidden = linkedSetOf("t:9", "t:10", "t:1"))
        val s = WalletJson.write(d)
        val i = s.indexOf("\"hidden\"")
        println("SYN2 ADD-07: " + s.substring(i, minOf(s.length, i + 40)).replace("\n", " "))
    }
}
