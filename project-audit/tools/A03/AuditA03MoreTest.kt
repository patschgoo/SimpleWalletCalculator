package app.simplewallet.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** Round 4 audit, agent A03: more scenarios (partner × bulk, cash savings part, limit modes). */
class AuditA03MoreTest {
    private val today = LocalDate.of(2026, 12, 14)
    private var clock = 5_000_000L
    private fun now() = ++clock * 1000
    private fun log(name: String, msg: String) = println("A03[$name] $msg")

    private fun pair(): Pair<WalletData, WalletData> {
        val key = Partner.newKey()
        var paul = Partner.start(WalletData.fresh(today), "Paul")
        paul = Partner.setAccount(paul, "k1", true)
        val p = Partner.parsePair(Partner.pairText(paul.share!!, key))!!
        return paul to Partner.join(WalletData.fresh(today), p, "Anna")
    }

    private fun sync(a: WalletData, b: WalletData): Pair<WalletData, WalletData> {
        val (a1, pa) = Partner.packet(a, now(), today)
        val (b1, pb) = Partner.packet(b, now(), today)
        return Partner.apply(a1, pb, now()).data to Partner.apply(b1, pa, now()).data
    }

    /** A read-only entry (the partner's lend from the shared account) deleted here by Edit many: the partner's real lend must stay. */
    @Test fun bulkDeleteOfReadOnlyEntryDoesNotDeletePartnersLend() {
        var (paul, anna) = pair()
        paul = Ops.lend(paul, "Max", 5_000, "k1", today)
        sync(paul, anna).let { paul = it.first; anna = it.second }
        val ro = anna.txs.single { it.ro }
        log("roDelete", "Anna sees ${ro.kind} ${ro.amountCents} ro=${ro.ro}")
        anna = Bulk.delete(anna, setOf(ro.id)).first
        sync(paul, anna).let { paul = it.first; anna = it.second }
        log("roDelete", "Paul after sync: lends=${paul.txs.count { it.kind == TxKind.LEND }} owed=${paul.owed.size} k1=${Ledger(paul, today).balance("k1")}")
        assertEquals("deleting a read-only partner entry with Edit many deletes the partner's own lend on their phone", 1, paul.txs.count { it.kind == TxKind.LEND })
    }

    /** Partner spending into a shared counted cash account: the count drifts silently (D-14). */
    @Test fun partnerEntryIntoSharedCountedCash() {
        val key = Partner.newKey()
        var paul = Partner.start(WalletData.fresh(today), "Paul")
        paul = Partner.setAccount(paul, "cash", true)
        val anna0 = Partner.join(WalletData.fresh(today), Partner.parsePair(Partner.pairText(paul.share!!, key))!!, "Anna")
        paul = Cash.setCounts(paul, "cash", mapOf(5000 to 1), emptyMap(), today.minusDays(1))
        var anna = anna0
        sync(paul, anna).let { paul = it.first; anna = it.second }
        val jc = anna.accounts.first { it.shareId != null }
        anna = Ops.addTx(anna, Tx(0, TxKind.OUT, 2_000, "Bäcker", jc.id, today, "eat")).first
        sync(paul, anna).let { paul = it.first; anna = it.second }
        val a = paul.accounts.first { it.id == "cash" }
        log("sharedCash", "Paul cash balance=${Ledger(paul, today).nativeBalance("cash")} counted=${Cash.counted(a)} unsure=${Cash.unsure(paul, "cash").size}")
        assertTrue("partner cash entry changes the balance but not the count, and nothing asks for bills", Cash.unsure(paul, "cash").isNotEmpty() || Ledger(paul, today).nativeBalance("cash") == Cash.counted(a))
    }

    /** Cash income with a savings part moved to a bank account: the move out of cash has no bills, the count drifts. */
    @Test fun cashIncomeSavedToBankKeepsCount() {
        var d = WalletData.fresh(today).copy(settings = Settings(setupDone = true))
        d = Cash.setCounts(d, "cash", mapOf(1000 to 1), emptyMap(), today.minusDays(1))
        d = Ops.receive(d, Tx(0, TxKind.IN, 10_000, "Gift", "cash", today, categoryId = "in_gift", bills = CashBills(paid = mapOf(5000 to 2))), 5_000, "k2")
        val a = d.accounts.first { it.id == "cash" }
        log("cashSaveToBank", "balance=${Ledger(d, today).nativeBalance("cash")} counted=${Cash.counted(a)} unsure=${Cash.unsure(d, "cash").size} move bills=${d.txs.first { it.kind == TxKind.MOVE }.bills}")
        assertTrue(Cash.unsure(d, "cash").isNotEmpty() || Ledger(d, today).nativeBalance("cash") == Cash.counted(a))
    }

    /** Observation: recurring in limit vs shared payments, travel mode, keep mode, older file without the switch. */
    @Test fun limitModesObservation() {
        var d = WalletData.fresh(today).copy(settings = Settings(setupDone = true, monthlyLimitCents = 50_000))
        d = d.copy(accounts = d.accounts.map { if (it.id == "k1") it.copy(openingCents = 300_000) else it })
        d = Ops.addRecurring(d, Recurring("", "Spotify Family", 1_800, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 20), "k1", 0, categoryId = "subs", shares = listOf(Share("Lena", 600), Share("Tom", 600))))
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 10_000, "Food", "k1", LocalDate.of(2026, 12, 3), categoryId = "groc")).first
        val l = Ledger(d, today)
        val st = l.monthStats(YearMonth.of(2026, 12))
        log("limits", "SPEND: spent=${st.spentCents} recurringDue=${st.recurringDueCents} (your part ${l.yourPart(d.recurring.first())}) left=${st.leftCents} stillDue=${l.stillDueThisMonth()}")
        val travel = Ops.setTravel(d, true, today).first
        val lt = Ledger(travel, today); val stt = lt.monthStats(YearMonth.of(2026, 12))
        log("limits", "TRAVEL: counts=${stt.countsRecurring} limit=${stt.limitCents} left=${stt.leftCents} travelSpendable=${lt.travelSpendable}")
        val keep = d.copy(settings = d.settings.copy(limitMode = LimitMode.KEEP, keepCents = 100_000))
        val lk = Ledger(keep, today); val stk = lk.monthStats(YearMonth.of(2026, 12))
        log("limits", "KEEP: counts=${stk.countsRecurring} limit=${stk.limitCents} left=${stk.leftCents} keepRoom=${lk.keepRoom()} spendable=${lk.spendable}")
        // A file from before the switch existed at all (no limitRec, no limitRec2).
        val o = JSONObject(WalletJson.write(d)); val s = o.getJSONObject("settings"); s.remove("limitRec"); s.remove("limitRec2"); s.remove("limitRecAsk")
        val read = WalletJson.read(o.toString(), today).settings
        log("limits", "old file without the switch: counts=${read.limitCountsRecurring} ask=${read.limitRecAsk}")
    }

    /** Keep at least: borrowed money is not mine, so spendable minus the pay-back should stay the same. */
    @Test fun borrowInKeepMode() {
        var d = WalletData.fresh(today).copy(settings = Settings(setupDone = true, limitMode = LimitMode.KEEP, keepCents = 50_000))
        d = d.copy(accounts = d.accounts.map { if (it.id == "k1") it.copy(openingCents = 100_000) else it })
        val r0 = Ledger(d, today).keepRoom()
        val b = Ops.borrow(d, "Anna", "Pay back Anna", 30_000, "k1", today)
        val l = Ledger(b, today)
        log("borrowKeep", "keepRoom before=$r0 after borrowing 300=${l.keepRoom()} total=${l.total} openOwed=${l.openOwedCents} afterAll=${l.afterAll(true)}")
        assertEquals(r0, l.keepRoom())
    }

    /** Monthly goal kept on 26 Dec with month start 25 asks again on 1 Jan, inside the same budget month. */
    @Test fun monthlyGoalWithPaydayStart() {
        var d = WalletData.fresh(today).copy(settings = Settings(setupDone = true, monthStart = 25))
        d = d.copy(accounts = d.accounts.map { if (it.id == "k1") it.copy(openingCents = 300_000) else it })
        d = d.copy(goals = listOf(Goal("g1", "Save", 20_000, monthly = true, accountId = "k1")))
        val d26 = LocalDate.of(2026, 12, 26)
        d = Goals.putIn(d, "g1", 20_000, "k1", d26)
        d = Goals.keep(d, "g1", d26)
        val g = d.goals.first()
        val l26 = Ledger(d, d26); val l1 = Ledger(d, LocalDate.of(2027, 1, 1))
        log("goalPayday", "budget month on 26 Dec=${l26.curMonth}, on 1 Jan=${l1.curMonth}; doneThisMonth 26 Dec=${Goals.doneThisMonth(l26, g)} 1 Jan=${Goals.doneThisMonth(l1, g)} room 1 Jan=${Goals.room(l1, g)}")
        assertEquals(l26.curMonth, l1.curMonth)
        assertEquals("monthly goal asks again inside the same budget month", Goals.doneThisMonth(l26, g), Goals.doneThisMonth(l1, g))
    }
}
