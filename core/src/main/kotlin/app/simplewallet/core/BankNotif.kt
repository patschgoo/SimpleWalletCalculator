package app.simplewallet.core

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * Payments read from your banking app's notifications (14 Dec pick 11A). Only notes of known banking and wallet
 * apps, and of apps the user added (15 Dec pick 8A), are read; nothing is booked by itself: each one waits on Home
 * with Add / Skip. Amounts in any currency the app knows. Stays on the phone.
 */
object BankNotif {
    /** [cur] is the currency the notification named, when it isn't the main one (null = main). */
    data class Pending(val key: String, val app: String, val cents: Cents, val name: String, val date: LocalDate, val cur: String? = null) {
        val out get() = cents < 0
    }

    /** Package → name shown on Home. German banks stay for everyone (15 Dec note on pick 8A); [INTL] adds banks elsewhere. */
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

    /** Big banks outside Germany (15 Dec pick 8A). Any other app can be added by the user ([parse]'s appName). */
    val INTL = mapOf(
        // Austria, Switzerland
        "at.erstebank.george" to "George", "at.bawag.mbanking" to "BAWAG", "com.raiffeisen.rmb" to "Raiffeisen",
        "ch.ubs.mobilebanking" to "UBS", "com.postfinance.mobile" to "PostFinance",
        // United Kingdom, Ireland
        "com.barclays.android.barclaysmobilebanking" to "Barclays", "co.uk.getmondo" to "Monzo", "com.starlingbank.android" to "Starling",
        "uk.co.hsbc.hsbcukmobilebanking" to "HSBC", "com.grppl.android.shell.CMBlloydsTSB73" to "Lloyds", "com.rbs.mobile.android.natwest" to "NatWest",
        "uk.co.santander.santanderUK" to "Santander", "com.aib.mobilebanking" to "AIB",
        // United States, Canada
        "com.chase.sig.android" to "Chase", "com.infonow.bofa" to "Bank of America", "com.wf.wellsfargomobile" to "Wells Fargo",
        "com.konylabs.capitalone" to "Capital One", "com.citi.citimobile" to "Citi", "com.venmo" to "Venmo", "com.squareup.cash" to "Cash App",
        "com.td" to "TD", "com.rbc.mobile.android" to "RBC",
        // France, Belgium, Netherlands
        "net.bnpparibas.mescomptes" to "BNP Paribas", "com.boursorama.android.clients" to "Boursorama", "fr.creditagricole.androidapp" to "Crédit Agricole",
        "mobi.societegenerale.mobile.lappli" to "Société Générale", "com.lcl.mobile" to "LCL", "fr.lapostebank.android" to "La Banque Postale",
        "com.ing.mobile" to "ING", "nl.rabomobiel" to "Rabobank", "com.abnamro.nl.mobile.payments" to "ABN AMRO", "be.belfius.directmobile.android" to "Belfius",
        // Spain, Portugal, Italy
        "es.bancosantander.apps" to "Santander", "com.bbva.bbvacontigo" to "BBVA", "es.lacaixa.mobile.android.newwapicon" to "CaixaBank",
        "com.latuabancaperandroid" to "Intesa Sanpaolo", "it.poste.postebanking" to "BancoPosta", "com.millenniumbcp.android" to "Millennium",
        // Poland, Turkey, Nordics
        "pl.pkobp.iko" to "PKO BP", "pl.mbank" to "mBank", "com.garanti.cepsubesi" to "Garanti BBVA", "com.ziraat.ziraatmobil" to "Ziraat",
        "com.isbank.isbankmobil" to "İşbank", "dk.danskebank.mobilebank" to "Danske Bank", "se.swedbank.mobil" to "Swedbank", "com.nordea.mobilebank" to "Nordea",
        // Wallets
        "com.samsung.android.spay" to "Samsung Wallet", "com.imaginecurve.curve.prd" to "Curve"
    )

    /** The name of a known app (German or elsewhere); null for other apps. */
    fun known(pkg: String): String? = APPS[pkg] ?: INTL[pkg]

    // A currency sign or code next to the amount: "€", "$", "£", "CHF", "zł", "kr"… (15 Dec pick 8A). Longest first so
    // "A$" wins over "$"; one-letter signs ("R") are left out, they'd match words.
    private val SIGNS: List<Pair<String, String>> by lazy {
        val all = Currency.ALL
        (all.map { it.symbol to it.code } + all.map { it.code to it.code } + listOf("US$" to "USD", "£" to "GBP", "Fr." to "CHF"))
            .filter { it.first.length > 1 || !it.first[0].isLetter() }.distinctBy { it.first }.sortedByDescending { it.first.length }
    }
    private val SIGN by lazy { SIGNS.joinToString("|") { Regex.escape(it.first) } }
    // "1.234,56 €", "€1,234.56", "$12" and whole amounts ("12 €") next to a currency sign (audit LOGIC-118).
    private val AMOUNT by lazy { Regex("""([+\-−]?)\s*($SIGN)?\s*(\d{1,3}(?:[.,\s']\d{3})+(?:[.,]\d{2})?|\d+(?:[.,]\d{2})?)\s*($SIGN)?(?![\p{L}])""") }
    private val IN_WORDS = listOf("eingang", "gutschrift", "erhalten", "empfangen", "received", "geld eingegangen", "zahlungseingang", "refund", "erstattung", "you got", "hat dir",
        "deposit", "credited", "sent you", "paid you", "reçu", "virement reçu", "remboursement", "recibido", "ingreso", "abono", "ricevuto", "accredito", "otrzymano", "wpływ", "gelen", "alındı")
    private val NAME_AFTER = Regex("""(?i)\b(?:bei|an|at|to|von|from|für|chez|à|de|en|da|presso)\s+([^\d€${'$'}£,.:;!?()]{2,40})""")

    /** Reads one notification; null when it has no money amount (logins, TANs, ads). */
    fun parse(pkg: String, title: String, text: String, date: LocalDate, appName: String? = null, main: String = Money.currency.code): Pending? {
        val app = appName ?: known(pkg) ?: return null
        val all = "$title\n$text"
        val low = all.lowercase()
        // Whole words for tan/login/code, so "Tankstelle", "Tanja" or "Codecademy" still count (audit SEC-008).
        if (listOf("tan\\b", "anmeld", "login\\b", "code\\b", "passwort", "password").any { w -> Regex("\\b$w").containsMatchIn(low) } && !low.contains("zahlung") && !low.contains("payment")) return null
        // Needs a currency sign or word next to the number, so dates and card digits aren't taken for money.
        val m = AMOUNT.findAll(all).firstOrNull { it.groupValues[2].isNotEmpty() || it.groupValues[4].isNotEmpty() } ?: return null
        val cents = BankCsv.amount(m.groupValues[3].replace(" ", "").replace("'", "")) ?: return null
        val cur = currencyOf(m.groupValues[2].ifEmpty { m.groupValues[4] }, main)
        if (cents <= 0 || cents > 100_000_00) return null
        val sign = m.groupValues[1]
        val incoming = sign == "+" || (sign.isEmpty() && IN_WORDS.any { low.contains(it) })
        val name = when {
            // Google Wallet: the shop is the title ("Lidl", "€23.40 with Visa ••1234").
            app == "Google Wallet" || app == "Google Pay" || app == "Samsung Wallet" -> title
            else -> NAME_AFTER.find(text)?.groupValues?.get(1) ?: NAME_AFTER.find(title)?.groupValues?.get(1) ?: title.takeIf { AMOUNT.find(it) == null && it.isNotBlank() } ?: app
        }.replace(Regex("(?i)\\s+(erhalten|gesendet|überwiesen|bezahlt|received|sent|paid)\\s*$"), "").trim().trim('.', ',', ':', '-').take(40).ifBlank { app }
        val signed = if (incoming) cents else -cents
        return Pending("$pkg|$date|$signed|${name.lowercase()}", app, signed, name, date, cur.takeIf { it != main })
    }

    /** The currency a sign stands for; a sign the main currency uses ("$" for Canadian dollars, "kr") means the main one. */
    fun currencyOf(sign: String, main: String): String {
        val m = Currency.of(main)
        if (sign == m.symbol || sign == m.code || (sign == "$" && m.symbol.endsWith("$")) || (sign == "kr" && m.symbol.startsWith("kr"))) return main
        return SIGNS.firstOrNull { it.first == sign }?.second ?: main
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
        val abs = Math.abs(p.cents)
        // Another currency: worked out in the main one with the saved rate (kept on the entry like on +).
        val rate = p.cur?.takeIf { it != d.settings.currency }?.let { d.settings.rates[it] }
        val main = rate?.let { Money.convert(abs, it) }
        return Tx(0, if (p.out) TxKind.OUT else TxKind.IN, main ?: abs, p.name, accountId, p.date, cat, fx = if (main != null) Fx(p.cur!!, abs, rate) else null)
    }

    /** Adds [p] as an entry in [accountId]; unknown money in becomes other money in (audit 4 pick 9A). */
    fun add(d: WalletData, p: Pending, accountId: String): WalletData {
        val d1 = if (!p.out) MoneyIn.otherIn(d).first else d
        return Ops.addTx(d1, toTx(d1, p, accountId)).first
    }

    fun write(list: List<Pending>): String = JSONArray(list.map { JSONObject().put("key", it.key).put("app", it.app).put("cents", it.cents).put("name", it.name).put("date", it.date.toString()).putOpt("cur", it.cur) }).toString()

    fun read(text: String?): List<Pending> = runCatching {
        val a = JSONArray(text ?: return emptyList())
        (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { o -> runCatching { Pending(o.getString("key"), o.getString("app"), o.getLong("cents"), o.getString("name"), LocalDate.parse(o.getString("date")), o.optString("cur").takeIf { it.length == 3 }) }.getOrNull() } }
    }.getOrDefault(emptyList())

    /** Adds one, without doubles, keeping the newest 50. */
    fun add(list: List<Pending>, p: Pending): List<Pending> = (list.filter { it.key != p.key } + p).takeLast(50)
}
