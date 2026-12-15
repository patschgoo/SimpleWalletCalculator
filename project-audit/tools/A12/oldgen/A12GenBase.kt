package app.simplewallet.core

import java.time.LocalDate

/** A12 audit: builds a rich wallet with the API every version since 9f591de has (old writer runs it). */
object A12GenBase {
    val TODAY: LocalDate = LocalDate.of(2026, 12, 14)

    fun build(): WalletData {
        val t0 = LocalDate.of(2026, 9, 1)
        var d = WalletData(
            accounts = listOf(
                Account("k1", "Giro", AccountKind.BANK, SavingsMode.PART, openingCents = 250_000, openingSavedCents = 50_000),
                Account("k2", "Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, openingCents = 1_000_000),
                Account("cash", "Bargeld", AccountKind.CASH, SavingsMode.PART, openingCents = 18_000),
                Account("tr", "Depot", AccountKind.DEPOT, SavingsMode.NONE, openingCents = 50_000,
                    stocks = listOf(Stock("s900", "MSCI World", 12.5, 10_000))),
                Account("cc", "Visa", AccountKind.CARD, SavingsMode.NONE, payFromId = "k1", payDay = 25),
                Account("usd", "US Konto", AccountKind.BANK, SavingsMode.PART, openingCents = 100_000, currency = "USD"),
                Account("old", "Altes Konto", AccountKind.BANK, SavingsMode.PART, archived = true, showOnHome = false)
            ),
            categories = Defaults.categories,
            settings = Settings(currency = "EUR", rates = mapOf("USD" to 1.08, "CHF" to 0.94), multiCurrency = true, currencies = setOf("USD", "CHF"),
                language = Lang.DE, monthlyLimitCents = 120_000),
            lastSeenMonth = "2026-12", nextId = 1000
        )
        // Counted cash: 18 000 = 1x100 + 1x50 + 1x20 + 1x10 (spend), cash saved part 0.
        d = Cash.setCounts(d, "cash", mapOf(10000 to 1, 5000 to 1, 2000 to 1, 1000 to 1), emptyMap(), t0)
        var day = t0
        var n = 0
        while (!day.isAfter(TODAY)) {
            n++
            if (n % 3 == 0) d = Ops.addTx(d, Tx(0, TxKind.OUT, 1_000L + (n * 37) % 5_000, "Rewe $n", "k1", day, categoryId = "groc")).first
            if (n % 7 == 0) d = Ops.addTx(d, Tx(0, TxKind.OUT, 2_500L + n, "Tanken", "cc", day, categoryId = "fuel")).first
            if (n % 11 == 0) d = Ops.addTx(d, Tx(0, TxKind.OUT, 400, "Kaffee", "cash", day, categoryId = "coffee")).first
            if (day.dayOfMonth == 1) d = Ops.addTx(d, Tx(0, TxKind.IN, 320_000, "Gehalt", "k1", day, categoryId = MoneyIn.SALARY)).first
            if (day.dayOfMonth == 2) d = Ops.addTx(d, Tx(0, TxKind.MOVE, 30_000, "Sparen", "k1", day, toAccountId = "k2")).first
            day = day.plusDays(1)
        }
        // Foreign spend typed in USD on a EUR account, and spend on the USD account.
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 4_630, "Amazon US", "k1", LocalDate.of(2026, 11, 20), categoryId = "shop", fx = Fx("USD", 5_000, 1.08))).first
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 9_259, "Diner", "usd", LocalDate.of(2026, 12, 3), categoryId = "eat")).first
        // Lent, partly paid back; money owed; planned paid and open.
        d = Ops.lend(d, "Max", 5_000, "k1", LocalDate.of(2026, 10, 5))
        val lent = d.owed.last().id
        d = Ops.settleOwed(d, lent, LocalDate.of(2026, 11, 5), 2_000)
        d = Ops.addOwed(d, "Steuer zurück", 45_000, "k1", "", LocalDate.of(2026, 10, 1), LocalDate.of(2027, 3, 1))
        d = Ops.addPlanned(d, "Geschenk Papa", 6_000, "k1", LocalDate.of(2026, 12, 20), "gifts")
        d = Ops.addPlanned(d, "Fahrrad", 30_000, "k1", LocalDate.of(2026, 11, 10))
        d = Ops.payPlanned(d, d.planned.last().id, LocalDate.of(2026, 11, 10))
        // Balance corrections and a plain set-aside.
        d = Ops.setBalance(d, "k2", Ledger(d, TODAY).nativeBalance("k2") + 1_234, LocalDate.of(2026, 11, 30))
        d = Ops.putAside(d, "k1", 10_000, LocalDate.of(2026, 12, 2))
        // Goals: buy goal (from Giro and cash), every-month goal on Giro, savings-account goal on Tagesgeld.
        d = Goals.add(d, "Urlaub", 200_000, LocalDate.of(2027, 6, 1), null, 0xFF22C55E)
        val buy = d.goals.last().id
        d = Goals.putIn(d, buy, 40_000, "k1", LocalDate.of(2026, 11, 3))
        d = Goals.putIn(d, buy, 5_000, "cash", LocalDate.of(2026, 12, 4))
        d = Goals.add(d, "Monatlich", 20_000, null, "k1", 0xFF3B82F6, monthly = true)
        val monthly = d.goals.last().id
        d = Goals.putIn(d, monthly, 15_000, "k1", LocalDate.of(2026, 12, 5))
        d = Goals.add(d, "Notgroschen", 1_500_000, null, "k2", 0xFFF59E0B)
        d = Goals.add(d, "Kamera", 50_000, null, null, 0xFFEF4444)
        val cam = d.goals.last().id
        d = Goals.putIn(d, cam, 50_000, "k1", LocalDate.of(2026, 10, 10))
        d = Goals.spend(d, cam, "shop", LocalDate.of(2026, 10, 20))
        // Recurring: rent, paused gym, income with savings part, Spotify shared.
        d = Ops.addRecurring(d, Recurring("", "Miete", 95_000, 1, RepeatUnit.MONTH, LocalDate.of(2026, 9, 3), "k1", 0xFF64748B, categoryId = "home"))
        d = Ops.addRecurring(d, Recurring("", "Spotify", 1_799, 1, RepeatUnit.MONTH, LocalDate.of(2026, 9, 15), "cc", 0xFF22C55E, categoryId = "subs", shares = listOf(Share("Anna", 600))))
        d = Ops.addRecurring(d, Recurring("", "Gym", 3_000, 1, RepeatUnit.MONTH, LocalDate.of(2027, 2, 1), "k1", 0xFF000000, pausedNext = LocalDate.of(2026, 12, 1)))
        d = Ops.addRecurring(d, Recurring("", "Netflix USD", 1_599, 1, RepeatUnit.MONTH, LocalDate.of(2026, 10, 9), "k1", 0xFFFF0000, currency = "USD", categoryId = "subs"))
        d = Ops.processRecurring(d, TODAY)
        d = Ops.processCards(d, TODAY)
        // Hidden entry and a hidden owed item.
        d = d.copy(hidden = setOf("t:${d.txs[3].id}", "o:$lent"), learned = mapOf("rewe" to "groc"))
        return d
    }
}
