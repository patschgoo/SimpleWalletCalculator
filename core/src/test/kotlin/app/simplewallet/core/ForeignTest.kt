package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Accounts kept in another currency, amounts and rates kept with entries, recurring payments in another currency. */
class ForeignTest {
    private val day = LocalDate.of(2026, 12, 8)

    private fun wallet(): Pair<WalletData, String> {
        var d = Ops.finishSetup(WalletData.fresh(day), listOf(
            Ops.SetupAccount("Konto", AccountKind.BANK, SavingsMode.PART, 214_000),
            Ops.SetupAccount("Travel cash", AccountKind.CASH, SavingsMode.PART, 0)
        ), LimitMode.SPEND, 50_000)
        val usd = d.accounts[1].id
        d = d.copy(settings = d.settings.copy(rates = mapOf("USD" to 1.08)))
        d = Ops.updateAccount(d, d.accounts[1].copy(currency = "USD", openingCents = 14_000))
        return d to usd
    }

    @Test fun accountInDollarsCountsConvertedInTotal() {
        val (d, usd) = wallet()
        val l = Ledger(d, day)
        assertEquals(14_000L, l.nativeBalance(usd))
        assertEquals(12_963L, l.balance(usd))
        assertEquals(214_000L + 12_963L, l.total)
    }

    @Test fun spendingFromDollarAccountIsExactInDollars() {
        var (d, usd) = wallet()
        // Typed $20 at 1,08: booked 18,52 € for the budget, the account loses exactly $20.
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 1_852, "Lunch", usd, day, "eat", fx = Fx("USD", 2_000, 1.08))).first
        val l = Ledger(d, day)
        assertEquals(12_000L, l.nativeBalance(usd))
        assertEquals(1_852L, l.monthStats(java.time.YearMonth.from(day)).spentCents)
    }

    @Test fun entryWithoutFxGetsOneForDollarAccount() {
        var (d, usd) = wallet()
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 1_000, "Snack", usd, day)).first
        val t = d.txs.last()
        assertEquals("USD", t.fx?.code)
        assertEquals(1_080L, t.fx?.cents)
        assertEquals(14_000L - 1_080L, Ledger(d, day).nativeBalance(usd))
    }

    @Test fun moveBetweenEuroAndDollarAccounts() {
        var (d, usd) = wallet()
        val eur = d.accounts[0].id
        // 100 € sent, $105 arrived (the exchange took a cut).
        d = Ops.addTx(d, Tx(0, TxKind.MOVE, 10_000, "", eur, day, toAccountId = usd, fx = Fx("USD", 10_500, 1.05))).first
        val l = Ledger(d, day)
        assertEquals(204_000L, l.nativeBalance(eur))
        assertEquals(24_500L, l.nativeBalance(usd))
    }

    @Test fun setBalanceAndPutAsideWorkInAccountCurrency() {
        var (d, usd) = wallet()
        d = Ops.setBalance(d, usd, 20_000, day)
        assertEquals(20_000L, Ledger(d, day).nativeBalance(usd))
        d = Ops.putAside(d, usd, 5_000, day)
        val l = Ledger(d, day)
        assertEquals(5_000L, l.nativeSavedPart(usd))
        assertEquals(Math.round(5_000 / 1.08), l.savingsOf(usd))
        assertEquals(15_000L to 5_000L, Ops.asideRoom(d, usd))
    }

    @Test fun cashCountInDollars() {
        var (d, usd) = wallet()
        d = Cash.setCounts(d, usd, mapOf(2000 to 5, 1000 to 2), mapOf(500 to 4), day)
        val l = Ledger(d, day)
        assertEquals(14_000L, l.nativeBalance(usd))
        assertEquals(2_000L, l.nativeSavedPart(usd))
        assertEquals("USD", Cash.currencyOf(d.accounts[1]).code)
    }

    @Test fun recurringInDollarsIsConvertedWhenBooked() {
        var (d, _) = wallet()
        val eur = d.accounts[0].id
        d = Ops.addRecurring(d, Recurring("", "ChatApp", 2_000, 1, RepeatUnit.MONTH, day, eur, 0xFF000000, currency = "USD"))
        assertEquals(1_852L, Ledger(d, day).perMonth(d.recurring[0]))
        d = Ops.processRecurring(d, day)
        val bill = d.txs.single { it.kind == TxKind.BILL }
        assertEquals(1_852L, bill.amountCents)
        assertEquals(Fx("USD", 2_000, 1.08), bill.fx)
    }

    @Test fun jsonKeepsFxAndCurrencies() {
        var (d, usd) = wallet()
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 1_852, "Lunch", usd, day, "eat", fx = Fx("USD", 2_000, 1.08))).first
        d = Ops.addRecurring(d, Recurring("", "ChatApp", 2_000, 1, RepeatUnit.MONTH, day.plusDays(3), d.accounts[0].id, 0xFF000000, currency = "GBP"))
        d = d.copy(settings = d.settings.copy(fxMove = false, tripCurrency = "THB"))
        val back = WalletJson.read(WalletJson.write(d), day)
        assertEquals(Fx("USD", 2_000, 1.08), back.txs.last().fx)
        assertEquals("USD", back.accounts[1].currency)
        assertEquals("GBP", back.recurring[0].currency)
        assertEquals(false, back.settings.fxMove)
        assertEquals(false, back.settings.fxLent)
        assertEquals("THB", back.settings.tripCurrency)
    }

    @Test fun backupWithoutHistoryKeepsDollarBalance() {
        var (d, usd) = wallet()
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 1_852, "Lunch", usd, day, "eat", fx = Fx("USD", 2_000, 1.08))).first
        val b = Backup.withoutHistory(d, day)
        assertEquals(12_000L, Ledger(b, day).nativeBalance(usd))
    }

    @Test fun rebaseRatesWhenMainCurrencyChanges() {
        // 1 € = 1,08 $ and 0,86 £. Switching to $: 1 $ = 0,7963 £ and 1 $ = 0,9259 €.
        val r = Currency.rebase(mapOf("USD" to 1.08, "GBP" to 0.86), "EUR", "USD")
        assertEquals(0.86 / 1.08, r.getValue("GBP"), 1e-9)
        assertEquals(1 / 1.08, r.getValue("EUR"), 1e-9)
        assertNull(r["USD"])
        assertTrue(Currency.rebase(mapOf("GBP" to 0.86), "EUR", "USD").isEmpty())
    }

    @Test fun allEcbCurrenciesKnown() {
        for (c in listOf("CZK", "HUF", "DKK", "NOK", "THB", "AUD", "CAD", "ZAR", "KRW", "ISK")) assertTrue(c, Currency.known(c))
        assertEquals(30, Currency.ALL.size)
        assertEquals(Currency.ALL.size, Currency.ALL.map { it.code }.toSet().size)
        assertNotNull(Currency.of("HUF").takeIf { !it.cents })
    }

    @Test fun totalOnMatchesForMixedAccounts() {
        val (d, _) = wallet()
        val l = Ledger(d, day)
        assertEquals(l.total, l.totalOn(day))
    }
}

class FeeTest {
    private val day = LocalDate.of(2026, 12, 8)

    @Test fun feeAddedToForeignRecurringButNotInAccountCurrency() {
        var d = Ops.finishSetup(WalletData.fresh(day), listOf(Ops.SetupAccount("Konto", AccountKind.BANK, SavingsMode.PART, 100_000)), LimitMode.SPEND, 50_000)
        d = d.copy(settings = d.settings.copy(rates = mapOf("USD" to 1.08)))
        d = Ops.updateAccount(d, d.accounts[0].copy(feePercent = 1.75))
        val k = d.accounts[0].id
        val l = Ledger(d, day)
        assertEquals(32L, l.feeFor(k, 1_852, "USD"))
        assertEquals(0L, l.feeFor(k, 1_852, null))
        d = Ops.addRecurring(d, Recurring("", "ChatApp", 2_000, 1, RepeatUnit.MONTH, day, k, 0xFF000000, currency = "USD"))
        d = Ops.processRecurring(d, day)
        val bill = d.txs.single { it.kind == TxKind.BILL }
        assertEquals(1_884L, bill.amountCents)
        assertEquals(32L, bill.fx?.feeCents)
        val back = WalletJson.read(WalletJson.write(d), day)
        assertEquals(1.75, back.accounts[0].feePercent, 1e-9)
        assertEquals(32L, back.txs.single { it.kind == TxKind.BILL }.fx?.feeCents)
    }
}

class SwitchMainTest {
    @Test fun switchingKeepsRatesRight() {
        val day = LocalDate.of(2026, 12, 8)
        var d = WalletData.fresh(day)
        d = d.copy(settings = d.settings.copy(rates = mapOf("USD" to 1.08, "GBP" to 0.86), currencies = setOf("USD", "GBP"), tripCurrency = "USD"))
        d = Ops.switchMainCurrency(d, "USD")
        assertEquals("USD", d.settings.currency)
        assertEquals(setOf("GBP", "EUR"), d.settings.currencies)
        assertEquals(0.86 / 1.08, d.settings.rates.getValue("GBP"), 1e-9)
        assertNull(d.settings.tripCurrency)
        assertEquals(FxStyle.BOTH, WalletJson.read(WalletJson.write(d), day).settings.fxStyle)
    }

    @Test fun noRateKeepsRates() {
        val day = LocalDate.of(2026, 12, 8)
        var d = WalletData.fresh(day)
        d = d.copy(settings = d.settings.copy(rates = mapOf("USD" to 1.08)))
        val after = Ops.switchMainCurrency(d, "JPY")
        assertEquals("EUR", after.settings.currency)
        assertEquals(mapOf("USD" to 1.08), after.settings.rates)
    }
}

class RatesTest {
    private val day = LocalDate.of(2026, 12, 8)

    @Test fun typedPinnedAndFetched() {
        var d = WalletData.fresh(day)
        d = Ops.setRate(d, "USD", 1.10, "2026-12-08T12:00", pin = true)
        d = Ops.setRate(d, "GBP", 0.9, "2026-12-08T12:00")
        d = Ops.applyFetched(d, mapOf("USD" to 1.08, "GBP" to 0.86, "EUR" to 1.0), "2026-12-08", "2026-12-08T13:00")
        assertEquals(1.10, d.settings.rates.getValue("USD"), 1e-9)
        assertEquals(0.86, d.settings.rates.getValue("GBP"), 1e-9)
        assertEquals(setOf("USD"), d.settings.ratesTyped.keys)
        assertNull(d.settings.rates["EUR"])
        val back = WalletJson.read(WalletJson.write(d.copy(settings = d.settings.copy(overColor = WarnColor.RED))), day).settings
        assertEquals(setOf("USD"), back.pinnedRates)
        assertEquals(WarnColor.RED, back.overColor)
        assertEquals(false, back.fxLent)
    }

    @Test fun missingRatesListsUsedCurrenciesWithoutRate() {
        var d = WalletData.fresh(day)
        d = d.copy(settings = d.settings.copy(multiCurrency = true, currencies = setOf("USD", "CZK"), rates = mapOf("USD" to 1.08)))
        d = Ops.updateAccount(d, d.accounts[0].copy(currency = "THB"))
        assertEquals(listOf("CZK", "THB"), Ops.missingRates(d))
    }
}

class CalcTest {
    @Test fun convertsBetweenAnyTwoCurrencies() {
        val d = WalletData(accounts = emptyList(), categories = emptyList(), settings = Settings(currency = "EUR", rates = mapOf("THB" to 40.0, "USD" to 1.25)))
        assertEquals(3125L, Ops.convertBetween(d, 125000, "THB", "EUR"))
        assertEquals(125000L, Ops.convertBetween(d, 3125, "EUR", "THB"))
        assertEquals(3906L, Ops.convertBetween(d, 125000, "THB", "USD"))
        assertEquals(null, Ops.convertBetween(d, 100, "GBP", "EUR"))
        assertEquals(500L, Ops.convertBetween(d, 500, "EUR", "EUR"))
    }
}

class ShowInTest {
    @Test fun showInSurvivesJsonAndMainSwitch() {
        val day = LocalDate.of(2026, 12, 8)
        var d = WalletData.fresh(day)
        d = d.copy(settings = d.settings.copy(rates = mapOf("JPY" to 174.31), showIn = "JPY"))
        assertEquals("JPY", WalletJson.read(WalletJson.write(d), day).settings.showIn)
        d = Ops.addAccount(d, "Cash ¥", AccountKind.CASH, SavingsMode.PART, "JPY")
        assertEquals("JPY", d.accounts.last().currency)
        assertNull(Ops.switchMainCurrency(d, "JPY").settings.showIn)
    }
}

class SwitchConvertTest {
    private val day = LocalDate.of(2026, 12, 8)

    @Test fun switchingKeepsEveryBalance() {
        var d = WalletData.fresh(day)
        d = d.copy(settings = d.settings.copy(rates = mapOf("USD" to 1.10, "GBP" to 0.85)))
        val euro = d.accounts[0].id
        d = Ops.addAccount(d, "Dollars", AccountKind.BANK, SavingsMode.PART, "USD")
        val usd = d.accounts.last().id
        d = Ops.addAccount(d, "Pounds", AccountKind.BANK, SavingsMode.PART, "GBP")
        val gbp = d.accounts.last().id
        d = Ops.addTx(d, Tx(0, TxKind.IN, 100_000, "Pay", euro, day)).first
        d = Ops.addTx(d, Tx(0, TxKind.MOVE, 10_000, "Change", euro, day, toAccountId = usd)).first
        d = Ops.addTx(d, Tx(0, TxKind.MOVE, 5_000, "Swap", usd, day, toAccountId = gbp)).first
        val before = Ledger(d).let { l -> d.accounts.associate { it.id to l.nativeBalance(it.id) } }
        // Rates change later: the pound side of the swap must not drift.
        val moved = d.copy(settings = d.settings.copy(rates = mapOf("USD" to 1.30, "GBP" to 0.70)))
        assertEquals(before[gbp], Ledger(moved).nativeBalance(gbp))
        d = Ops.switchMainCurrency(d, "USD")
        assertEquals("USD", d.settings.currency)
        assertEquals("EUR", d.accounts.first { it.id == euro }.currency)
        assertNull(d.accounts.first { it.id == usd }.currency)
        val l = Ledger(d)
        d.accounts.forEach { assertEquals(it.name, before[it.id], l.nativeBalance(it.id)) }
        assertEquals(110_000L, d.settings.monthlyLimitCents)
    }

    @Test fun foreignAccountWithoutRateIsLeftOutOfTotals() {
        var d = WalletData.fresh(day)
        d = Ops.addAccount(d, "Yen cash", AccountKind.CASH, SavingsMode.PART, "JPY")
        val id = d.accounts.last().id
        d = d.copy(accounts = d.accounts.map { if (it.id == id) it.copy(openingCents = 1_000_000) else it })
        assertEquals(0L, Ledger(d).balance(id))
    }
}
