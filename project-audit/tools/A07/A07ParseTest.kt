package app.simplewallet.core

import org.json.JSONObject
import org.junit.Test
import java.time.LocalDate

/** A07 probes for bank notifications, locked backups and exports (real core code). */
class A07ParseTest {
    private val day = LocalDate.of(2026, 12, 14)

    @Test fun bankNotifSamples() {
        val cases = listOf(
            Triple("com.google.android.apps.walletnfcrel", "Aral Tankstelle", "23,40 € mit Visa ••1234"),
            Triple("com.google.android.apps.walletnfcrel", "Lidl", "23,40 € mit Visa ••1234"),
            Triple("de.number26.android", "Zahlung", "Du hast 45,00 € bei Shell Tankstelle bezahlt"),
            Triple("de.number26.android", "Bezahlt", "Du hast 45,00 € bei Shell Tankstelle bezahlt"),
            Triple("com.paypal.android.p2pmobile", "Tanja hat dir 20,00 € gesendet", ""),
            Triple("com.paypal.android.p2pmobile", "Geld erhalten", "Tanja hat dir 20,00 € gesendet"),
            Triple("de.dkb.portalapp", "Kartenzahlung", "-12,99 EUR Netflix"),
            Triple("com.google.android.gms", "Quick Share", "Gerät \"Zahlung 999,00 € bei Amazon\" möchte teilen"),
            Triple("de.ingdiba.bankingapp", "Neue Umsätze", "Ihr Code: 123456 für 1.250,00 €")
        )
        for ((pkg, t, x) in cases) println("[$pkg] '$t' / '$x' -> ${BankNotif.parse(pkg, t, x, day)}")
    }

    @Test fun backupLockEdges() {
        val s = BackupLock.create("secret1", iterations = 1000)
        val locked = BackupLock.lock("{\"x\":1}", s.header, s.fileKey, "2026-12-14T10:00")
        println("open ok: ${BackupLock.open(locked, "secret1")}")
        println("open with recovery: ${BackupLock.open(locked, s.recoveryKey)}")
        // A file with iter 0 in its header (damaged or crafted):
        val o = JSONObject(locked); o.getJSONObject("lock").put("iter", 0)
        val r = runCatching { BackupLock.open(o.toString(), "secret1") }
        println("iter=0 -> ${r.exceptionOrNull()?.javaClass?.name ?: "returned " + r.getOrNull()}")
        // Size gate of isLocked vs. the 20 MB picker cap
        val bigPlain = "{\"receipts\":\"" + "A".repeat(15_000_000) + "\"}"
        val bigLocked = BackupLock.lock(bigPlain, s.header, s.fileKey, "2026-12-14T10:00")
        println("plain ${bigPlain.length / 1_000_000} MB -> locked ${bigLocked.length / 1_000_000} MB (picker refuses > 20 MB); isLocked=${BackupLock.isLocked(bigLocked)}")
        // recovery key entropy
        println("recovery key bits = ${16 * Math.log(31.0) / Math.log(2.0)}")
        // PBKDF2 600k on this host
        val t0 = System.nanoTime(); BackupLock.create("secret1"); println("create() 600k x2 derive: ${(System.nanoTime() - t0) / 1_000_000} ms")
    }

    @Test fun csvNamesNotNeutralised() {
        var d = WalletData.fresh(day)
        d = d.copy(accounts = d.accounts.map { if (it.id == "k1") it.copy(name = "=HYPERLINK(\"http://x\",\"Konto\")") else it })
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 100, "=1+1", "k1", day, "groc")).first
        val n = Export.Names({ it }, { it.name }, german = true)
        val rows = Export.rows(d, null, null, true, n)
        println(String(Export.csv(rows, "EUR", n)))
    }
}
