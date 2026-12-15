package app.simplewallet.core
import java.time.LocalDate
object A12Extras { fun apply(d0: WalletData): WalletData {
    var d = d0
    d = Ops.addTx(d, Tx(0, TxKind.OUT, 1_500, "Markt", "cash", LocalDate.of(2026, 12, 10), categoryId = "groc",
        bills = CashBills(paid = mapOf(5000 to 1), change = mapOf(2000 to 1, 1000 to 1, 500 to 1)))).first
    d = Stocks.buy(d, "tr", "s900", 2.0, 10_500, 99, LocalDate.of(2026, 11, 12), "2026-11-12T10:00")
    d = Stocks.sell(d, "tr", "s900", 1.0, 10_800, 99, 50, LocalDate.of(2026, 12, 1), "2026-12-01T10:00")
    d = Stocks.dividend(d, "tr", "s900", 345, "tr", LocalDate.of(2026, 12, 5), "Dividende")
    // A purchase and its refund, a split payment, note + tags.
    val (d1, buy) = Ops.addTx(d, Tx(0, TxKind.OUT, 8_999, "Zalando", "k1", LocalDate.of(2026, 12, 6), categoryId = "clothes", memo = "Jacke", tags = listOf("Winter")))
    d = Ops.addTx(d1, Tx(0, TxKind.IN, 8_999, "Zalando zurück", "k1", LocalDate.of(2026, 12, 12), categoryId = "clothes", refundOf = buy.id)).first
    val (d2, p1) = Ops.addTx(d, Tx(0, TxKind.OUT, 3_000, "dm + Rewe", "k1", LocalDate.of(2026, 12, 7), categoryId = "groc"))
    d = d2.copy(txs = d2.txs.map { if (it.id == p1.id) it.copy(group = p1.id) else it })
    d = Ops.addTx(d, Tx(0, TxKind.OUT, 1_200, "dm + Rewe", "k1", LocalDate.of(2026, 12, 7), categoryId = "drug", group = p1.id, tags = listOf("Haushalt", "Winter"))).first
    d = Ops.borrow(d, "Lisa", "Lisa zurückzahlen", 10_000, "k1", LocalDate.of(2026, 12, 8))
    d = d.copy(recurring = d.recurring.map { if (it.name == "Miete") it.copy(contractEnd = LocalDate.of(2027, 8, 31), notice = 3) else it },
        favs = listOf(Favourite("Deutschlandticket", "transport", "k1", 5_800), Favourite("Kaffee", "coffee", "cash", null)),
        settings = d.settings.copy(monthStart = 25, inColor = InColor.GREY, goalAmounts = GoalAmtColor.COLOR, goalAmtColor = 0L))
    return d
} }
