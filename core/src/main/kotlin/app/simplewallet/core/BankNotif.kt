package app.simplewallet.core

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * Payments read from your banking app's notifications (14 Dec pick 11A). Only notes of known banking and wallet
 * apps are read, nothing is booked by itself: each one waits on Home with Add / Skip. Stays on the phone.
 */
object BankNotif {
    data class Pending(val key: String, val app: String, val cents: Cents, val name: String, val date: LocalDate) {
        val out get() = cents < 0
    }

    /** Package → name shown on Home. */
    val APPS = mapOf(
        "com.starfinanz.smob.android.sfinanzstatus" to "Sparkasse",
        "com.starfinanz.mobile.android.pushtan" to "Sparkasse",
        "de.ingdiba.bankingapp" to "ING",
        "de.dkb.portalapp" to "DKB",
        "de.number26.android" to "N26",
        "de.comdirect.android" to "comdirect",
        "de.commerzbanking.mobil" to "Commerzbank",
        "com.db.pwcc.dbmobile" to "Deutsche Bank",
        "de.postbank.finanzassistent" to "Postbank",
        "de.fiduciagad.android.vrbanking" to "VR Banking",
        "de.consorsbank" to "Consorsbank",
        "de.c24.banking" to "C24",
        "com.bunq.android" to "bunq",
        "com.revolut.revolut" to "Revolut",
        "com.transferwise.android" to "Wise",
        "de.traderepublic.app" to "Trade Republic",
        "com.paypal.android.p2pmobile" to "PayPal",
        "com.google.android.apps.walletnfcrel" to "Google Wallet",
        "com.google.android.gms" to "Google Pay"
    )

    // "1.234,56 €", "€1,234.56" and whole euros ("12 €") next to a currency sign (audit LOGIC-118).
    private val AMOUNT = Regex("""([+\-−]?)\s*(?:€|EUR)?\s*(\d{1,3}(?:[.,\s]\d{3})+(?:[.,]\d{2})?|\d+(?:[.,]\d{2})?)\s*(?:€|EUR)?""")
    private val IN_WORDS = listOf("eingang", "gutschrift", "erhalten", "empfangen", "received", "geld eingegangen", "zahlungseingang", "refund", "erstattung", "you got", "hat dir")
    private val NAME_AFTER = Regex("""(?i)\b(?:bei|an|at|to|von|from|für)\s+([^\d€,.:;!?()]{2,40})""")

    /** Reads one notification; null when it has no money amount (logins, TANs, ads). */
    fun parse(pkg: String, title: String, text: String, date: LocalDate): Pending? {
        val app = APPS[pkg] ?: return null
        val all = "$title\n$text"
        val low = all.lowercase()
        // Whole words for tan/login/code, so "Tankstelle", "Tanja" or "Codecademy" still count (audit SEC-008).
        if (listOf("tan\\b", "anmeld", "login\\b", "code\\b", "passwort", "password").any { w -> Regex("\\b$w").containsMatchIn(low) } && !low.contains("zahlung") && !low.contains("payment")) return null
        // Needs a currency sign or word next to the number, so dates and card digits aren't taken for money.
        val m = AMOUNT.findAll(all).firstOrNull { it.value.contains('€') || it.value.contains("EUR") } ?: return null
        val cents = BankCsv.amount(m.groupValues[2].replace(" ", "")) ?: return null
        if (cents <= 0 || cents > 100_000_00) return null
        val sign = m.groupValues[1]
        val incoming = sign == "+" || (sign.isEmpty() && IN_WORDS.any { low.contains(it) })
        val name = when {
            // Google Wallet: the shop is the title ("Lidl", "€23.40 with Visa ••1234").
            app == "Google Wallet" || app == "Google Pay" -> title
            else -> NAME_AFTER.find(text)?.groupValues?.get(1) ?: NAME_AFTER.find(title)?.groupValues?.get(1) ?: title.takeIf { AMOUNT.find(it) == null && it.isNotBlank() } ?: app
        }.replace(Regex("(?i)\\s+(erhalten|gesendet|überwiesen|bezahlt|received|sent|paid)\\s*$"), "").trim().trim('.', ',', ':', '-').take(40).ifBlank { app }
        val signed = if (incoming) cents else -cents
        return Pending("$pkg|$date|$signed|${name.lowercase()}", app, signed, name, date)
    }

    /** Already typed (same amount, a day either side): not asked about. */
    fun alreadyIn(d: WalletData, p: Pending): Boolean = d.txs.any { t ->
        t.amountCents == Math.abs(p.cents) && Math.abs(t.date.toEpochDay() - p.date.toEpochDay()) <= 1 &&
            (if (p.out) t.kind in setOf(TxKind.OUT, TxKind.BILL, TxKind.LEND, TxKind.MOVE) else t.kind in setOf(TxKind.IN, TxKind.REPAY, TxKind.MOVE))
    }

    /** The entry it becomes, with a guessed category. */
    fun toTx(d: WalletData, p: Pending, accountId: String): Tx {
        val cat = if (p.out) Recognition.guess(p.name, d.learned, Cats.guessIds(d, received = false), Recognition.peopleOf(d))?.categoryId ?: "other"
            else MoneyIn.guessReceived(d, p.name)?.categoryId ?: MoneyIn.OTHER_IN
        return Tx(0, if (p.out) TxKind.OUT else TxKind.IN, Math.abs(p.cents), p.name, accountId, p.date, cat)
    }

    /** Adds [p] as an entry in [accountId]; unknown money in becomes other money in (audit 4 pick 9A). */
    fun add(d: WalletData, p: Pending, accountId: String): WalletData {
        val d1 = if (!p.out) MoneyIn.otherIn(d).first else d
        return Ops.addTx(d1, toTx(d1, p, accountId)).first
    }

    fun write(list: List<Pending>): String = JSONArray(list.map { JSONObject().put("key", it.key).put("app", it.app).put("cents", it.cents).put("name", it.name).put("date", it.date.toString()) }).toString()

    fun read(text: String?): List<Pending> = runCatching {
        val a = JSONArray(text ?: return emptyList())
        (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { o -> runCatching { Pending(o.getString("key"), o.getString("app"), o.getLong("cents"), o.getString("name"), LocalDate.parse(o.getString("date"))) }.getOrNull() } }
    }.getOrDefault(emptyList())

    /** Adds one, without doubles, keeping the newest 50. */
    fun add(list: List<Pending>, p: Pending): List<Pending> = (list.filter { it.key != p.key } + p).takeLast(50)
}
