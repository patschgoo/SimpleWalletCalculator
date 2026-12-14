package app.simplewallet.core

import org.junit.Test
import java.io.File
import java.time.LocalDate

/** A12 audit: Partner.kt merge semantics as data integrity (drives the real core). Prints findings, asserts nothing. */
class A12PartnerTest {
    private val today = LocalDate.of(2026, 12, 14)
    private val out = StringBuilder()
    private fun log(s: String) { out.appendLine(s); println(s) }
    private var clock = 1_765_000_000_000L
    private fun tick(ms: Long = 60_000) = clock.also { clock += ms }

    private fun wallet(name: String) = WalletData(
        accounts = listOf(
            Account("k1", "$name Giro", AccountKind.BANK, SavingsMode.PART, openingCents = 100_000),
            Account("joint", "Gemeinsam", AccountKind.BANK, SavingsMode.PART, openingCents = 200_000),
            Account("cash", "Bar", AccountKind.CASH, SavingsMode.PART, openingCents = 5_000),
            Account("k2", "$name Spar", AccountKind.BANK, SavingsMode.WHOLE, openingCents = 300_000)
        ), categories = Defaults.categories, nextId = if (name == "A") 100 else 5000, settings = Settings(rates = mapOf("USD" to 1.08)))

    /** A shares "joint" (+ optionally cash); B joins and gets A's accounts at the first sync. */
    private fun paired(shareCash: Boolean = false): Pair<WalletData, WalletData> {
        var a = Partner.start(wallet("A"), "Pat")
        a = Partner.setAccount(a, "joint", true)
        if (shareCash) a = Cash.setCounts(Partner.setAccount(a, "cash", true), "cash", mapOf(2000 to 2, 1000 to 1), emptyMap(), today)
        var b = wallet("B").copy(accounts = wallet("B").accounts.filter { it.id != "joint" && (!shareCash || it.id != "cash") })
        b = Partner.join(b, Partner.Pairing(a.share!!.me, ByteArray(32), "Pat"), "Sam")
        return sync(a, b)
    }

    private fun sync(a0: WalletData, b0: WalletData, nowA: Long = tick(), nowB: Long = tick()): Pair<WalletData, WalletData> {
        val (a1, pa) = Partner.packet(a0, nowA, today)
        val rb = Partner.apply(b0, pa, nowB)
        check(rb.error == null) { rb.error!! }
        val (b2, pb) = Partner.packet(rb.data, nowB, today)
        val ra = Partner.apply(a1, pb, nowA + 1)
        check(ra.error == null) { ra.error!! }
        return ra.data to b2
    }

    private fun acc(d: WalletData, shareOf: WalletData, local: String): String {
        val sid = shareOf.accounts.first { it.id == local }.shareId!!
        return d.accounts.first { it.shareId == sid }.id
    }
    private fun bal(d: WalletData, id: String) = Ledger(d, today).nativeBalance(id)
    private fun state(a: WalletData, b: WalletData, local: String = "joint"): String {
        val bj = acc(b, a, local)
        return "A.$local=${bal(a, local)} (${a.txs.count { it.accountId == local || it.toAccountId == local }} entries)  B.$bj=${bal(b, bj)} (${b.txs.count { it.accountId == bj || it.toAccountId == bj }} entries)"
    }
    private fun add(d: WalletData, t: Tx) = Ops.addTx(d, t).first

    @Test fun all() {
        log("A12 partner merge checks (core Partner.kt at 16f780a)\n")
        restoreBalancesBackupDeletesPartnerHistory()
        restoreOlderFullBackupIdReuse()
        moveEntryOutOfSharedAccount()
        clockTieDiverges()
        partnerIncomeFillsMyGoal()
        unpairRepairDuplicates()
        cashBillsDriftOnPartnerEdit()
        deleteVsEdit()
        foreignCurrencyShared()
        partnerMoveFromPrivateAccount()
        File("/home/claude/repo/project-audit/evidence/A12/partner_checks.txt").writeText(out.toString())
    }

    private fun seed(a0: WalletData, b0: WalletData): Pair<WalletData, WalletData> {
        var a = a0; var b = b0
        val bj = acc(b, a, "joint")
        a = add(a, Tx(0, TxKind.OUT, 4_000, "Rewe", "joint", today.minusDays(40), categoryId = "groc"))
        a = add(a, Tx(0, TxKind.OUT, 6_000, "Miete Anteil", "joint", today.minusDays(3), categoryId = "home"))
        b = add(b, Tx(0, TxKind.OUT, 2_500, "Edeka", bj, today.minusDays(35), categoryId = "groc"))
        b = add(b, Tx(0, TxKind.OUT, 1_500, "Drogerie", bj, today.minusDays(2), categoryId = "drug"))
        return sync(a, b)
    }

    private fun restoreBalancesBackupDeletesPartnerHistory() {
        log("--- P1: A restores a 'Balances' / 'This month' backup (or safety copy) while paired")
        for (scope in listOf(2, 1)) {
            var (a, b) = paired(); val s = seed(a, b); a = s.first; b = s.second
            log("  before: ${state(a, b)}")
            val restored = WalletJson.readReport(Backup.text(a, today, scope), today).data
            log("  scope=$scope restored A: joint=${bal(restored, "joint")} entries=${restored.txs.count { it.accountId == "joint" }} share kept=${restored.share != null} stamps=${restored.share?.stamps?.size}")
            val (a2, b2) = sync(restored, b)
            log("  after next sync: ${state(a2, b2)}  B tombstones applied=${b2.share!!.gone.size}")
            log("  => B lost ${b.txs.size - b2.txs.size} entries incl. its OWN ones; joint balances now differ by ${bal(a2, "joint") - bal(b2, acc(b2, a2, "joint"))}")
        }
    }

    private fun restoreOlderFullBackupIdReuse() {
        log("\n--- P2: A restores an older 'Everything' backup, then a new private entry reuses an id the partner knows")
        var (a, b) = paired()
        val backup = Backup.text(a, today, 0)
        a = add(a, Tx(0, TxKind.OUT, 7_700, "Baumarkt (shared)", "joint", today, categoryId = "home"))
        val sharedId = a.txs.last().id
        val (a1, b1) = sync(a, b); a = a1; b = b1
        log("  A booked id=$sharedId on joint, synced. B has it: ${b.txs.any { it.sid == "${a.share!!.me}:$sharedId" }}")
        a = WalletJson.readReport(backup, today).data
        a = add(a, Tx(0, TxKind.OUT, 1_299, "Private Apotheke", "k1", today, categoryId = "health"))
        log("  after restore A books a PRIVATE entry, gets id=${a.txs.last().id} on k1 (same id as the shared one: ${a.txs.last().id == sharedId})")
        val (a2, b2) = sync(a, b)
        val t = a2.txs.first { it.id == sharedId }
        log("  after sync, A's entry $sharedId is now: '${t.title}' ${t.amountCents} on ${t.accountId}  (private entry overwritten: ${t.title != "Private Apotheke"})")
        log("  A.k1=${bal(a2, "k1")} (expected ${100_000 - 1_299}); ${state(a2, b2)}")
    }

    private fun moveEntryOutOfSharedAccount() {
        log("\n--- P3: B moves one of its entries from the shared account to its private account (edit account)")
        var (a, b) = paired(); val s = seed(a, b); a = s.first; b = s.second
        log("  before: ${state(a, b)}")
        val t = b.txs.first { it.title == "Edeka" }
        b = Ops.updateTx(b, t.copy(accountId = "k1"))
        val (a2, b2) = sync(a, b)
        log("  B right after its edit: Edeka on ${b.txs.first { it.title == "Edeka" }.accountId}, B.k1=${bal(b, "k1")}")
        log("  after: ${state(a2, b2)}; B's Edeka is now on ${b2.txs.first { it.title == "Edeka" }.accountId}, B.k1=${bal(b2, "k1")}")
        log("  A still has 'Edeka' on joint: ${a2.txs.any { it.title == "Edeka" && it.accountId == "joint" }} -> shared balances differ by ${bal(a2, "joint") - bal(b2, acc(b2, a2, "joint"))}")
        // Same for a deletion after switching an account's sharing off and on is 'just forgotten'
    }

    private fun clockTieDiverges() {
        log("\n--- P4: clock skew: A's clock ran 2h ahead when it made an entry, then was corrected; both phones edit it before the next sync")
        var (a, b) = paired()
        val ahead = clock + 2 * 3600_000L
        a = add(a, Tx(0, TxKind.OUT, 5_000, "Konzert", "joint", today, categoryId = "hobby"))
        val p = sync(a, b, nowA = ahead, nowB = tick()); a = p.first; b = p.second
        val id = a.txs.last().id
        a = Ops.updateTx(a, a.txs.first { it.id == id }.copy(amountCents = 5_500))
        val bt = b.txs.first { it.title == "Konzert" }
        b = Ops.updateTx(b, bt.copy(amountCents = 6_000))
        val (a2, b2) = sync(a, b, nowA = tick(), nowB = tick())
        val av = a2.txs.first { it.id == id }.amountCents; val bv = b2.txs.first { it.title == "Konzert" }.amountCents
        log("  after sync: A=$av B=$bv  converged=${av == bv}  stampA=${a2.share!!.stamps.values.map { it.ver }.maxOrNull()}")
        val (a3, b3) = sync(a2, b2)
        log("  after another sync: A=${a3.txs.first { it.id == id }.amountCents} B=${b3.txs.first { it.title == "Konzert" }.amountCents}")
    }

    private fun partnerIncomeFillsMyGoal() {
        log("\n--- P5: B's salary / refund lands in the shared account; A has a goal with payday filling (any income)")
        var (a, b) = paired()
        a = Goals.add(a, "Urlaub", 100_000, null, null, 0xFF22C55E)
        val g = a.goals.last().id
        a = Goals.setPayday(a, g, 20_000, null, null)
        val bj = acc(b, a, "joint")
        b = add(b, Tx(0, TxKind.IN, 250_000, "Gehalt Sam", bj, today, categoryId = MoneyIn.SALARY))
        // A custom money-back category only B has
        val (b1, cid) = Ops.addCategory(b, "Rückerstattung Arzt", 0xFF00FF00, "health", moneyIn = true, asIncome = false)
        b = add(b1, Tx(0, TxKind.IN, 8_000, "Arzt zurück", bj, today, categoryId = cid))
        val (a2, _) = sync(a, b)
        val arzt = a2.txs.first { it.title == "Arzt zurück" }
        log("  on A, partner refund category=${arzt.categoryId} isIncome=${Goals.isIncome(a2, arzt)}")
        val (a3, msgs) = Goals.automatic(a2, today)  // what vm.update -> protectGoals runs after every incoming packet
        val l = Ledger(a3, today)
        log("  Goals.automatic on A after the partner packet: msgs=$msgs goal held=${Goals.held(l, a3.goals.first { it.id == g })} joint goalIn=${l.goalIn("joint")}")
    }

    private fun unpairRepairDuplicates() {
        log("\n--- P6: unpair on both phones, pair again, share the same account again")
        var (a, b) = paired(); val s = seed(a, b); a = s.first; b = s.second
        log("  before: ${state(a, b)} B accounts=${b.accounts.size}")
        a = Partner.remove(a); b = Partner.remove(b)
        a = Partner.setAccount(Partner.start(a, "Pat"), "joint", true)
        b = Partner.join(b, Partner.Pairing(a.share!!.me, ByteArray(32), "Pat"), "Sam")
        val (a2, b2) = sync(a, b)
        log("  after re-pair: B accounts=${b2.accounts.size} (${b2.accounts.joinToString { it.name + "=" + bal(b2, it.id) }})")
        log("  B entries named Rewe: ${b2.txs.count { it.title == "Rewe" }}, A entries named Edeka: ${a2.txs.count { it.title == "Edeka" }}; B total ${Ledger(b, today).total} -> ${Ledger(b2, today).total}")
        // If B also shares its old copy of the joint account:
        val oldCopy = b2.accounts.first { it.name == "Gemeinsam" && it.shareId == null }
        val b3 = Partner.setAccount(b2, oldCopy.id, true)
        val (a4, b4) = sync(a2, b3)
        log("  B also shares its old copy: A accounts=${a4.accounts.size}, A entries named Rewe=${a4.txs.count { it.title == "Rewe" }}, A total ${Ledger(a, today).total} -> ${Ledger(a4, today).total}")
    }

    private fun cashBillsDriftOnPartnerEdit() {
        log("\n--- P7: shared cash account with counted bills; partner edits the amount of A's cash entry")
        var (a, b) = paired(shareCash = true)
        a = add(a, Tx(0, TxKind.OUT, 1_000, "Bäcker", "cash", today, categoryId = "groc", bills = CashBills(paid = mapOf(1000 to 1))))
        val p = sync(a, b); a = p.first; b = p.second
        fun line(d: WalletData) = d.accounts.first { it.id == "cash" }.let { "balance=${bal(d, "cash")} counted=${Cash.counted(it)} counts=${it.cashSpend}" }
        log("  A before: ${line(a)}")
        val bt = b.txs.first { it.title == "Bäcker" }
        b = Ops.updateTx(b, bt.copy(amountCents = 1_200))
        val (a2, _) = sync(a, b)
        log("  A after partner changed 10,00 -> 12,00: ${line(a2)}  bills on entry=${a2.txs.first { it.title == "Bäcker" }.bills}")
        val c = a2.accounts.first { it.id == "cash" }
        log("  => counted ${Cash.counted(c)} vs balance ${bal(a2, "cash")}: gap ${bal(a2, "cash") - Cash.counted(c)} (was ${bal(a, "cash") - Cash.counted(a.accounts.first { it.id == "cash" })})")
        // Partner's own new cash entry on the shared cash account
        val bc = acc(b, a2, "cash")
        val (b3) = sync(a2, b).let { it.second to 0 }
        val b4 = add(b3, Tx(0, TxKind.OUT, 2_000, "Markt (Sam)", bc, today, categoryId = "groc", bills = CashBills(paid = mapOf(2000 to 1))))
        val (a5, _) = sync(a2, b4)
        val c5 = a5.accounts.first { it.id == "cash" }
        log("  partner pays 20,00 cash from the shared cash account: A ${line(a5)} gap ${bal(a5, "cash") - Cash.counted(c5)}; entry bills=${a5.txs.first { it.title == "Markt (Sam)" }.bills}")
    }

    private fun deleteVsEdit() {
        log("\n--- P8: A deletes an entry, B edits the same entry later (newer stamp), then sync")
        var (a, b) = paired(); val s = seed(a, b); a = s.first; b = s.second
        val t = a.txs.first { it.title == "Rewe" }
        a = Ops.deleteTx(a, t.id)
        val (a1, _) = Partner.packet(a, tick(), today); a = a1    // A notes the delete
        val bt = b.txs.first { it.title == "Rewe" }
        b = Ops.updateTx(b, bt.copy(amountCents = 4_400))
        val (a2, b2) = sync(a, b)
        val (a3, b3) = sync(a2, b2)
        log("  A Rewe=${a3.txs.filter { it.title == "Rewe" }.map { it.id to it.amountCents }} B Rewe=${b3.txs.filter { it.title == "Rewe" }.map { it.sid to it.amountCents }}  ${state(a3, b3)}")
    }

    private fun foreignCurrencyShared() {
        log("\n--- P9: shared account kept in USD, the two phones have different saved USD rates")
        var a = Partner.start(wallet("A").let { w -> w.copy(accounts = w.accounts + Account("us", "USD joint", AccountKind.BANK, SavingsMode.PART, openingCents = 100_000, currency = "USD")) }, "Pat")
        a = Partner.setAccount(a, "us", true)
        var b = Partner.join(wallet("B").copy(settings = Settings(rates = mapOf("USD" to 1.20))), Partner.Pairing(a.share!!.me, ByteArray(32), "Pat"), "Sam")
        val p = sync(a, b); a = p.first; b = p.second
        a = add(a, Ops.nativeTx(a, TxKind.OUT, 5_000, "Diner $50", "us", today).copy(categoryId = "eat"))
        val p2 = sync(a, b); a = p2.first; b = p2.second
        val bu = acc(b, a, "us")
        log("  A us native=${bal(a, "us")} USD-cents, B copy native=${bal(b, bu)} USD-cents (same money, rates 1.08 vs 1.20)")
    }

    private fun partnerMoveFromPrivateAccount() {
        log("\n--- P10: B moves money from its private account into the shared one, later deletes the move")
        var (a, b) = paired()
        val bj = acc(b, a, "joint")
        b = add(b, Tx(0, TxKind.MOVE, 50_000, "Einzahlung", "k1", today, toAccountId = bj))
        val p = sync(a, b); a = p.first; b = p.second
        val adj = a.txs.first { it.title == "Einzahlung" }
        log("  on A it arrives as kind=${adj.kind} amt=${adj.amountCents} ro=${adj.ro}; ${state(a, b)}")
        b = Ops.deleteTx(b, b.txs.first { it.title == "Einzahlung" }.id)
        val p2 = sync(a, b); a = p2.first; b = p2.second
        log("  after B deletes it: ${state(a, b)}")
    }
}
