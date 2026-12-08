package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** Which currency + starts in, and when it is locked. */
class PlusCurrencyTest {
    private val day = LocalDate.of(2026, 12, 8)

    private fun wallet(start: PlusStart = PlusStart.SHOWN, showIn: String? = "JPY"): WalletData {
        var d = Ops.finishSetup(WalletData.fresh(day), listOf(
            Ops.SetupAccount("Konto 1", AccountKind.BANK, SavingsMode.PART, 100_000),
            Ops.SetupAccount("Cash 1", AccountKind.CASH, SavingsMode.PART, 5_000),
            Ops.SetupAccount("Yen cash", AccountKind.CASH, SavingsMode.PART, 0),
            Ops.SetupAccount("Yen bank", AccountKind.BANK, SavingsMode.PART, 0)
        ), LimitMode.SPEND, 50_000)
        d = Ops.updateAccount(d, d.accounts[2].copy(currency = "JPY"))
        d = Ops.updateAccount(d, d.accounts[3].copy(currency = "JPY"))
        return d.copy(settings = d.settings.copy(rates = mapOf("JPY" to 162.0, "USD" to 1.08), showIn = showIn, plusStart = start))
    }
    private fun id(d: WalletData, name: String) = d.accounts.first { it.name == name }.id
    private fun start(d: WalletData, kind: TxKind, from: String, to: String? = null) =
        PlusCurrency.start(d, kind, id(d, from), to?.let { id(d, it) })

    @Test fun startsInShownCurrencyForABankAccount() {
        val d = wallet()
        assertEquals(PlusCurrency.Start("JPY", false), start(d, TxKind.OUT, "Konto 1"))
        assertEquals(PlusCurrency.Start("JPY", false), start(d, TxKind.LEND, "Konto 1"))
    }

    @Test fun defaultWinsOverABankAccountsOwnCurrency() {
        val d = wallet(PlusStart.MAIN)
        assertEquals(PlusCurrency.Start("EUR", false), start(d, TxKind.OUT, "Yen bank"))
    }

    @Test fun cashIsLockedToItsOwnCurrency() {
        val d = wallet()
        assertEquals(PlusCurrency.Start("JPY", true), start(d, TxKind.OUT, "Yen cash"))
        assertEquals(PlusCurrency.Start("EUR", true), start(d, TxKind.IN, "Cash 1"))
    }

    @Test fun movesUseTheFromAccountsCurrency() {
        val d = wallet()
        assertEquals(PlusCurrency.Start("EUR", true), start(d, TxKind.MOVE, "Konto 1", "Cash 1"))
        assertEquals(PlusCurrency.Start("EUR", true), start(d, TxKind.MOVE, "Konto 1", "Yen cash"))
        assertEquals(PlusCurrency.Start("JPY", true), start(d, TxKind.MOVE, "Yen cash", "Konto 1"))
        assertEquals(PlusCurrency.Start("JPY", true), start(d, TxKind.MOVE, "Yen bank", "Yen cash"))
    }

    @Test fun otherModes() {
        assertEquals("EUR", PlusCurrency.default(wallet(PlusStart.SHOWN, showIn = null).settings))
        assertEquals("EUR", PlusCurrency.default(wallet(PlusStart.MAIN).settings))
        val last = wallet(PlusStart.LAST); assertEquals("EUR", PlusCurrency.default(last.settings))
        assertEquals("USD", PlusCurrency.default(last.settings.copy(lastPicked = "USD")))
        assertEquals("USD", PlusCurrency.default(wallet(PlusStart.FIXED).settings.copy(plusFixed = "USD")))
    }

    @Test fun tripCurrencyWinsWhileTravelling() {
        val d = wallet().let { it.copy(settings = it.settings.copy(travelMode = true, tripCurrency = "USD")) }
        assertEquals(PlusCurrency.Start("USD", false), start(d, TxKind.OUT, "Konto 1"))
        assertEquals(PlusCurrency.Start("JPY", true), start(d, TxKind.OUT, "Yen cash"))
    }

    @Test fun settingsSurviveSaveAndLoad() {
        val d = wallet(PlusStart.FIXED).let { it.copy(settings = it.settings.copy(plusFixed = "USD", lastPicked = "JPY")) }
        val back = WalletJson.read(WalletJson.write(d), day)
        assertEquals(PlusStart.FIXED, back.settings.plusStart)
        assertEquals("USD", back.settings.plusFixed)
        assertEquals("JPY", back.settings.lastPicked)
    }
}
