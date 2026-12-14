package app.simplewallet.core
import java.time.LocalDate
object A12Extras { fun apply(d0: WalletData): WalletData {
    var d = d0
    // Cash spend with bills: paid a 50, got 20+10+5 back (spend 15) -> counts follow.
    d = Ops.addTx(d, Tx(0, TxKind.OUT, 1_500, "Markt", "cash", LocalDate.of(2026, 12, 10), categoryId = "groc",
        bills = CashBills(paid = mapOf(5000 to 1), change = mapOf(2000 to 1, 1000 to 1, 500 to 1)))).first
    // A guessed one to check on Home.
    d = Ops.addTx(d, Tx(0, TxKind.OUT, 2_000, "Bäcker", "cash", LocalDate.of(2026, 12, 11), categoryId = "groc",
        bills = CashBills(paid = mapOf(2000 to 1), mark = BillsMark.GUESS))).first
    return d.copy(settings = d.settings.copy(limitCountsRecurring = false, guessMode = GuessMode.HOME))
} }
