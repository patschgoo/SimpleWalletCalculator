package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** Round 4, A03: regression watchlist (owner profile §10) and payday filling from new money-in paths. */
class AuditA03WatchlistTest {
    private val today = LocalDate.of(2026, 12, 14)
    private val dec = YearMonth.of(2026, 12)
    private fun log(name: String, msg: String) = println("A03[$name] $msg")
    private fun base(): WalletData {
        val d = WalletData.fresh(today).copy(settings = Settings(setupDone = true))
        return d.copy(accounts = d.accounts.map { if (it.id == "k1") it.copy(openingCents = 300_000) else if (it.id == "k2") it.copy(openingCents = 500_000) else it })
    }

    /** W1 (INT-1, PROD-1): goal money counted once in the total, also after a backup without history and a JSON round trip. */
    @Test fun w1_goalMoneyCountedOnce() {
        var d = base()
        val t0 = Ledger(d, today).total
        d = Goals.add(d, "Japan", 200_000, null, null, 0)
        d = Goals.putIn(d, d.goals[0].id, 100_000, "k1", today)
        val l = Ledger(d, today)
        val back = WalletJson.read(WalletJson.write(Backup.withoutHistory(d, today)), today)
        val lb = Ledger(back, today)
        log("w1", "total before=$t0 after put in=${l.total} held=${Goals.held(l, d.goals[0])} | no-history backup total=${lb.total} held=${Goals.held(lb, back.goals[0])} free k1=${l.free("k1")}/${lb.free("k1")}")
        assertEquals(t0, l.total); assertEquals(t0, lb.total)
        assertEquals(Goals.held(l, d.goals[0]), Goals.held(lb, back.goals[0]))
    }

    /** W2 (PROD-8): Correct balance with "I spent it" counts as spending. */
    @Test fun w2_correctBalanceCountsAsSpending() {
        val d = Ops.correctBalance(base(), "k1", 290_000, today, asEntry = true, categoryId = "groc")
        val st = Ledger(d, today).monthStats(dec)
        log("w2", "spent=${st.spentCents} groc=${st.byCategory.first { it.category.id == "groc" }.spentCents}")
        assertEquals(10_000L, st.spentCents)
    }

    /** W3 (QA-1): refunds are not income and don't trigger payday filling; also via bank CSV import, bank notification and partner. */
    @Test fun w3_refundsAndImportedMoneyDoNotFillPaydayGoals() {
        var d = base()
        d = Goals.add(d, "Phone", 100_000, null, null, 0)
        d = Goals.setPayday(d, d.goals[0].id, 5_000, null, null)
        // Plain refund on + (Received, Shopping).
        val r1 = Goals.automatic(Ops.receive(d, Tx(0, TxKind.IN, 2_000, "Rückerstattung Zalando", "k1", today, categoryId = "shop"), 0, null), today)
        // Bank CSV: an incoming line the app can't name (category null).
        val csv = "Buchungstag;Beguenstigter/Zahlungspflichtiger;Verwendungszweck;Betrag\n13.12.2026;XY Treuhand;Ruecklastschrift;35,00\n"
        val plan = BankCsv.plan(d, BankCsv.parse(csv).lines, "k1")
        val r2 = Goals.automatic(BankCsv.apply(d, plan, "k1").first, today)
        // Bank notification "Gutschrift 35,00 €" added from Home.
        val p = BankNotif.parse("de.ingdiba.bankingapp", "Gutschrift", "Gutschrift 35,00 € von XY Treuhand", today)!!
        val r3 = Goals.automatic(Ops.addTx(d, BankNotif.toTx(d, p, "k1")).first, today)
        log("w3", "refund fills=${r1.second} | csv line cat=${plan.single().categoryId} fills=${r2.second} | notif cat=${BankNotif.toTx(d, p, "k1").categoryId} fills=${r3.second}")
        assertTrue(r1.second.none { it.startsWith("payday") })
        assertTrue("an imported bank line with no category counts as income and fills payday goals", r2.second.none { it.startsWith("payday") })
        assertTrue("a bank notification with no category counts as income and fills payday goals", r3.second.none { it.startsWith("payday") })
    }

    /** W3b: the partner's salary into a shared account fills MY payday goal and sets money aside in the shared account. */
    @Test fun w3b_partnerSalaryFillsMyPaydayGoal() {
        var d = base().copy(share = ShareState(me = "aaaaaaaaaaaa", partnerId = "bbbbbbbbbbbb", cats = setOf("groc")))
        d = Goals.add(d, "Phone", 100_000, null, null, 0)
        d = Goals.setPayday(d, d.goals[0].id, 5_000, null, null)
        d = Ops.addTx(d, Tx(0, TxKind.IN, 250_000, "Gehalt Anna", "k1", today, categoryId = MoneyIn.SALARY, sid = "bbbbbbbbbbbb:3")).first
        val (out, msgs) = Goals.automatic(d, today)
        val st = Ledger(out, today).monthStats(dec)
        log("w3b", "msgs=$msgs held=${Goals.held(Ledger(out, today), out.goals[0])} my income this month=${st.incomeCents}")
        assertTrue("partner's salary fills my payday goal", msgs.none { it.startsWith("payday") })
    }

    /** W4 (LOG-1): Put in and payday filling never take more than the source has free. */
    @Test fun w4_putInCappedToSource() {
        var d = base()
        d = Goals.add(d, "Car", 1_000_000, null, null, 0)
        d = Goals.putIn(d, d.goals[0].id, 900_000, "k1", today)
        val l = Ledger(d, today)
        log("w4", "asked 9000, held=${Goals.held(l, d.goals[0])} free k1=${l.free("k1")}")
        assertTrue(l.free("k1") >= 0)
        assertEquals(300_000L, Goals.held(l, d.goals[0]))
    }

    /** W6: switching main currency rebases the rates (no rate kept from the old base). */
    @Test fun w6_switchMainCurrencyRebasesRates() {
        var d = base().copy(settings = Settings(setupDone = true, rates = mapOf("USD" to 1.10, "CHF" to 0.95)))
        val s = Ops.switchMainCurrency(d, "USD").settings
        log("w6", "rates after switch=${s.rates} total before=${Ledger(d, today).total} after=${Ledger(Ops.switchMainCurrency(d, "USD"), today).total}")
        assertEquals(1 / 1.10, s.rates["EUR"]!!, 1e-9)
        assertEquals(0.95 / 1.10, s.rates["CHF"]!!, 1e-9)
    }
}
