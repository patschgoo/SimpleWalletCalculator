package app.simplewallet.core

/**
 * Guesses a category from what the user typed ("Lidl", "tanken", "Amazon").
 * Shop names and words in all 8 app languages (see [RecognitionWords]). Learned corrections win over the built-in list.
 */
object Recognition {
    data class Guess(val categoryId: String, val word: String, val learned: Boolean, /** A person's name decided it ("Hans"). */ val person: Boolean = false,
        /** Refund words decided it ("Rückerstattung Zalando"): money back into [categoryId], a spending category. */ val refund: Boolean = false,
        /** A word one letter off decided it ("Mcdonals"); [word] is the known word (pick 5A). */ val typo: Boolean = false)

    private val WORDS: Map<String, String> = mapOf(
        // Narrower categories first: they win while switched on; when off, the broader one below catches the word.
        "coffee" to "starbucks tchibo balzac coffeefellows einstein cafe kaffee coffee espresso cappuccino latte snack snacks kiosk spaeti baecker baeckerei backshop kamps bakery croissant",
        "drug" to "dm rossmann budni drogerie drugstore zahnpasta shampoo",
        "beauty" to "friseur frisoer haircut barber barbershop nagelstudio nails kosmetik kosmetikerin beauty douglas flaconi sephora waxing",
        "sport" to "gym fitness fitnessstudio mcfit fitx cleverfit johnreed urbansportsclub sportverein verein decathlon schwimmbad hallenbad klettern boulder yoga sport",
        "edu" to "schule uni universitaet semesterbeitrag semesterticket studium kurs kurse nachhilfe udemy coursera sprachkurs volkshochschule vhs fahrschule course school tuition schoolbooks",
        "kids" to "kita kindergarten krippe windeln pampers spielzeug mytoys babysitter kinder kind kids toys",
        "gifts" to "geschenk geschenke geburtstagsgeschenk weihnachtsgeschenk mitbringsel present presents",
        "donate" to "spende spenden donation donate unicef caritas diakonie wikipedia betterplace",
        "fees" to "gebuehr gebuehren kontofuehrung kontogebuehr kontofuehrungsgebuehr bankgebuehr dispo dispozinsen mahngebuehr jahresgebuehr fee fees",
        "taxpaid" to "kfzsteuer hundesteuer steuernachzahlung nachzahlung grundsteuer",
        "car" to "werkstatt tuev inspektion reifen reifenwechsel oelwechsel kfz atu autoteile autowaesche waschanlage carwash parken parkhaus parking parkticket bussgeld strafzettel garage autoversicherung",
        "transport" to "bahn db deutschebahn flixbus flixtrain bvg mvv hvv rmv vbb vrr kvb deutschlandticket fahrkarte bus tram ubahn sbahn taxi uber bolt freenow lime tier voi nextbike train metro",
        "travel" to "hotel booking airbnb hostel urlaub reise flug fluege lufthansa ryanair eurowings easyjet condor tui expedia check24 ferienwohnung trip holiday vacation flight flights",
        "hobby" to "kino cinema cinemaxx uci theater konzert eventim ticketmaster museum freizeitpark zoo bowling escaperoom hobby basteln instrument festival",
        "pets" to "fressnapf futterhaus zooplus tierarzt tieraerztin hundefutter katzenfutter katzenstreu hundeschule hund katze pet pets vet petfood",
        "groc" to "jerrys reis nudeln lidl aldi rewe edeka netto penny kaufland norma globus tegut marktkauf famila combi nahkauf denns alnatura bioladen biomarkt billa hofer migros coop flink gorillas getir picnic knuspr supermarkt einkauf einkaufen lebensmittel wocheneinkauf markt wochenmarkt obst gemuese milch brot getraenke getraenkemarkt trinkgut grocery groceries supermarket food tesco sainsbury asda waitrose walmart costco",
        "eat" to "hansimglueck peterpane doener doner kebab doenerbude restaurant pizza pizzeria pasta burger mcdonalds mcd mces bk burgerking kfc subway dominos vapiano nordsee sushi asia thai inder italiener grieche imbiss pommes currywurst essen mittag mittagessen abendessen fruehstueck brunch mensa kantine cafe kaffee coffee starbucks tchibo cafeteria baecker baeckerei backshop kamps bakery eis eisdiele bubble lieferando wolt ubereats deliveroo takeaway lunch dinner breakfast kneipe bier cocktail drinks",
        "fuel" to "tanken tanke tankstelle getankt aral shell esso jet totalenergies omv avia agip eni westfalen benzin diesel sprit e10 e5 adblue fuel petrol ladesaeule ionity enbw tesla supercharger charging carwash waschanlage autowaesche",
        "shop" to "otto amazon amzn ebay temu shein aliexpress kleinanzeigen vinted mediamarkt saturn cyberport alternate notebooksbilliger galaxus applestore conrad tedi thalia hugendubel douglas flaconi tkmaxx kik woolworth butlers paypal klarna bestellt bestellung paket order shopping kauf gekauft",
        "clothes" to "tomtailor marcopolo jackwolfskin ernstingsfamily ernstings zalando aboutyou zara h&m c&a uniqlo nike adidas puma snipes footlocker deichmann asos bershka pullandbear esprit jackjones tommy hollister kleidung hose jeans shirt tshirt pulli pullover hoodie jacke mantel schuhe sneaker kleid socken unterwaesche clothes shoes jacket",
        "games" to "steam playstation psn ps5 ps4 xbox gamepass nintendo switch eshop epicgames eneba instantgaming mmoga g2a riot valorant fortnite vbucks robux roblox minecraft ingame lootbox battlepass spiel spiele game games gaming gamestop",
        "subs" to "netflix spotify disney disneyplus abo abos abonnement subscription prime primevideo dazn wow skyticket sky youtube ytpremium applemusic icloud googleone chatgpt openai claude patreon twitch crunchyroll paramount joyn rtl audible kindle",
        "family" to "mama papa mutter vater eltern oma opa bruder schwester tante onkel cousin familie family mum mom dad parents grandma grandpa geschenk geschenke geburtstag weihnachten gift present birthday",
        "home" to "miete nebenkosten ikea jysk poco xxxlutz moemax obi hornbach bauhaus toom hagebau baumarkt strom stadtwerke vattenfall eon wasser heizung internet vodafone telekom o2 1und1 rundfunk gez moebel wohnung haushalt putzmittel furniture hardware",
        "health" to "apotheke docmorris shopapotheke arzt aerztin zahnarzt praxis krankenhaus physio optiker fielmann apollo brille kontaktlinsen dm rossmann budni drogerie medikament medizin tabletten pharmacy doctor dentist medicine gym fitness mcfit fitx cleverfit urbansportsclub",
        "other" to "kino cinema cinemaxx uci theater konzert eventim ticketmaster friseur frisoer haircut barber parken parkhaus parking bahn db deutschebahn flixbus flixtrain bvg mvv hvv deutschlandticket ticket fahrkarte bus taxi uber bolt freenow lime sixt bussgeld post dhl hermes porto spende donation"
    )

    /** Received money: what it was (German and English). Keys are the built-in money-in category ids. */
    private val IN_WORDS: Map<String, String> = mapOf(
        "in_side" to "nebenjob minijob aushilfe werkstudent ferienjob freelance freiberuflich honorar sidejob gig",
        "in_bonus" to "bonus praemie weihnachtsgeld urlaubsgeld ueberstunden overtime provision sonderzahlung inflationspraemie",
        "in_invest" to "aktie aktien etf etfs wertpapier wertpapiere depotverkauf krypto bitcoin crypto shares stocks",
        "in_reward" to "cashback payback punkte reward rewards kwk werbepraemie freundschaftswerbung referral shoop",
        "in_dep" to "pfand pfandbon leergut kaution deposit",
        "in_rent" to "mieteinnahme mieteinnahmen untermiete untermieter mieter rent",
        "in_work" to "spesen reisekosten auslagen kilometergeld fahrtkosten expenses",
        "in_pocket" to "taschengeld pocketmoney",
        "in_win" to "gewinn gewonnen lotto lottery gewinnspiel casino wette bet winnings",
        "income" to "lohn gehalt gehaltszahlung lohnzahlung verdienst arbeit arbeitgeber minijob nebenjob aushilfe werkstudent ferienjob honorar provision trinkgeld tips tip salary paycheck paycheque payday payroll wage wages pay job freelance invoice overtime ueberstunden",
        "in_ben" to "kindergeld bafoeg wohngeld elterngeld buergergeld arbeitslosengeld alg krankengeld rente pension unterhalt stipendium jobcenter arbeitsagentur familienkasse rentenversicherung benefit benefits allowance scholarship grant",
        "in_tax" to "steuer steuern steuererstattung steuerrueckzahlung kirchensteuer lohnsteuer einkommensteuer lohnsteuerjahresausgleich finanzamt elster steuererklaerung tax taxes taxrefund hmrc irs",
        "in_gift" to "geschenk geschenkt geburtstag weihnachten taschengeld ostern hochzeit gift gifts present birthday christmas xmas",
        "in_sold" to "verkauft verkauf verkaufen kleinanzeigen vinted momox rebuy wirkaufens flohmarkt sold sale sell selling",
        "in_int" to "zinsen zins zinsgutschrift dividende dividenden ausschuettung tagesgeld festgeld interest dividend dividends"
    )

    private val IN_LIST: List<Pair<String, String>> =
        (IN_WORDS.keys + RecognitionWords.IN_MORE.keys).distinct().flatMap { cat ->
            ((IN_WORDS[cat] ?: "") + " " + (RecognitionWords.IN_MORE[cat] ?: "")).split(' ').map { normalise(it) }.filter { it.isNotBlank() }.distinct().map { it to cat }
        }

    /** Words that make received money a refund of spending. */
    private val REFUND_WORDS = RecognitionWords.REFUND_MORE + listOf("erstattung", "rueckerstattung", "refund", "refunded", "retoure", "ruecksendung", "zurueck", "storno", "return", "returned", "erstattet", "gutschrift", "stornierung", "rueckzahlung", "returns")

    /**
     * The money-in category for received money ("Kirchensteuer" -> Tax back, "Lohn" -> Salary). Learned
     * corrections first. Any word ending in "steuer" is tax.
     */
    fun guessIn(text: String, learned: Map<String, String>, validIds: Set<String>): Guess? {
        val n = normalise(text)
        if (n.isEmpty()) return null
        val parts = n.split(Regex("[^a-z0-9&]+")).filter { it.isNotEmpty() }
        val joined = parts.joinToString("")
        val words = (if (parts.size > 2) listOf(joined) else emptyList()) + parts.zipWithNext { a, b -> a + b } + parts
        learned[n]?.let { if (it in validIds) return Guess(it, text.trim(), true) }
        for (w in words) learned[w]?.let { if (it in validIds) return Guess(it, shown(text, w), true) }
        learnedInside(parts, learned, validIds)?.let { return it }
        for (w in words) for ((k, cat) in IN_LIST) if (cat in validIds && w == k) return Guess(cat, shown(text, w), false)
        if ("in_tax" in validIds) parts.firstOrNull { it.length > 6 && (it.endsWith("steuer") || it.startsWith("steuer")) }?.let { return Guess("in_tax", shown(text, it), false) }
        for (w in words) for ((k, cat) in IN_LIST) if (cat in validIds && k.length >= 5 && w.startsWith(k)) return Guess(cat, shown(text, w), false)
        return null
    }

    /** True when received money's name says it is money back for something bought ("Amazon Rückerstattung"). */
    fun isRefund(text: String): Boolean = refundWords(text).isNotEmpty()

    /** "Gutschrift" is also what banks call any money coming in: it only makes a refund when nothing else says what it is. */
    const val WEAK_REFUND = "gutschrift"

    /** The refund words in received money's name ("Amazon Rückerstattung" -> rueckerstattung). */
    fun refundWords(text: String): List<String> {
        val parts = normalise(text).split(Regex("[^a-z0-9&]+")).filter { it.isNotEmpty() }
        return REFUND_WORDS.filter { w -> parts.any { p -> p == w || (w.length >= 6 && (p.startsWith(w) || p.endsWith(w))) } }
    }

    private val PROVIDERS = setOf("paypal", "klarna")

    /** Words whose ends or near-spellings must not decide: social contributions are not an Insurance bill. */
    private val NEVER = setOf("rentenversicherung", "sozialversicherung", "arbeitslosenversicherung", "sozialversicherungsbeitrag")

    private val BANKS = listOf("sparkasse", "volksbank", "raiffeisen", "postbank", "commerzbank", "deutschebank", "ing", "dkb", "comdirect", "n26", "ueberweisung", "dauerauftrag", "sparplan", "sparen",
        "transfer", "virement", "transferencia", "bonifico", "przelew", "havale", "overboeking")

    /**
     * Big chains and words outside Germany (15 Dec pick 10A): US, UK, Ireland, France, Spain, Italy, Austria,
     * Switzerland, Netherlands, Belgium, Poland, Portugal, Turkey, Nordics. Same keys as [WORDS], added after its words.
     */
    private val INTL: Map<String, String> = mapOf(
        "coffee" to "dunkin costa pret caffenero timhortons cafeteria tabac boulangerie panaderia panificio",
        "drug" to "superdrug walgreens cvs riteaid watsons hebe kruidvat etos bipa muller",
        "beauty" to "ulta coiffeur peluqueria parrucchiere kapper fryzjer kuafor",
        "sport" to "planetfitness puregym anytimefitness basicfit lafitness equinox decathlon intersport",
        "edu" to "university tuition textbooks",
        "kids" to "toysrus smyths kidstuff",
        "donate" to "redcross croixrouge oxfam savethechildren",
        "car" to "jiffylube autozone halfords norauto feuvert midas pepboys",
        "transport" to "mta tfl oyster ratp navigo sncf renfe trenitalia italo ovchipkaart sbb oebb amtrak greyhound lyft cabify blablacar metrobus",
        "travel" to "marriott hilton hyatt ibis skyscanner vueling iberia klm airfrance britishairways southwest wizzair",
        "hobby" to "amc odeon cineworld pathe gaumont cinesa",
        "pets" to "petco petsmart petsathome zooplus maxizoo",
        "groc" to "walmart kroger safeway costco target traderjoes wholefoods publix aldi heb meijer albertsons wegmans foodlion tesco sainsburys asda morrisons waitrose coop iceland ocado carrefour leclerc auchan intermarche monoprix franprix lidl mercadona eroski alcampo esselunga conad coop spar billa merkur hofer migros denner albertheijn jumbo delhaize colruyt biedronka zabka auchan pingodoce continente a101 migros ica coop rema kiwi netto grocery groceries supermarket supermarche supermercado supermercato",
        "eat" to "chipotle wendys tacobell chickfila dominos pizzahut papajohns fiveguys shakeshack panera nandos greggs wagamama pret telepizza ubereats doordash grubhub deliveroo justeat glovo thuisbezorgd lieferando takeaway restaurante ristorante trattoria brasserie",
        "fuel" to "chevron exxon bp texaco sunoco valero citgo speedway wawa sheetz esso repsol cepsa galp q8 tamoil statoil circlek okq8 orlen gasoline",
        "shop" to "bestbuy homedepot lowes walmart target argos currys johnlewis fnac darty boulanger elcorteingles mediaworld unieuro bol coolblue allegro trendyol hepsiburada etsy",
        "clothes" to "gap oldnavy primark nextclothing marksandspencer kiabi primark lefties ovs zalando",
        "subs" to "hulu hbo paramount peacock appletv",
        "home" to "rent mortgage utilities electricity verizon att tmobile comcast xfinity spectrum bt sky virgin edf engie sfr bouygues movistar endesa iberdrola enel vodafone homebase wilko leroymerlin castorama bricodepot",
        "health" to "pharmacy chemist pharmacie farmacia apteka eczane dentist dentiste dentista hospital clinic",
    )

    /** A known word, the category it points to, and whether it is only a dish or product word (pick 3A). */
    private class Key(val key: String, val cat: String, val item: Boolean)

    /** Older words that name a dish or food rather than a shop or place: shop names beat them ("Pizza Lidl"). */
    private val OLD_ITEMS = ("pizza pasta burger doener doner kebab sushi pommes currywurst eis bubble croissant snack snacks espresso cappuccino latte kaffee coffee " +
        "reis nudeln obst gemuese milch brot getraenke food bier cocktail drinks zahnpasta shampoo hundefutter katzenfutter katzenstreu windeln spielzeug " +
        "hose jeans shirt tshirt pulli pullover hoodie jacke mantel schuhe sneaker kleid socken unterwaesche clothes shoes jacket").split(' ').toSet()

    private val KEYS: List<Key> = run {
        val cats = (WORDS.keys + RecognitionWords.MORE.keys + RecognitionWords.ITEMS.keys).distinct()
        val seen = HashSet<Pair<String, String>>()
        cats.flatMap { cat ->
            val strong = (WORDS[cat] ?: "") + " " + (INTL[cat] ?: "") + " " + (RecognitionWords.MORE[cat] ?: "")
            strong.split(' ').map { normalise(it) }.filter { it.isNotBlank() }.map { Key(it, cat, it in OLD_ITEMS) } +
                (RecognitionWords.ITEMS[cat] ?: "").split(' ').map { normalise(it) }.filter { it.isNotBlank() }.map { Key(it, cat, true) }
        }.filter { seen.add(it.key to it.cat) }
    }

    private val LIST: List<Pair<String, String>> = KEYS.map { it.key to it.cat }

    /** How many built-in words it knows (spending and received). */
    val size: Int get() = KEYS.map { it.key }.toSet().size + IN_LIST.map { it.first }.toSet().size

    fun normalise(text: String): String = text.lowercase().replace("\u0307", "")
        .replace("œ", "oe").replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss")
        .replace("é", "e").replace("è", "e").replace("à", "a")
        // Other languages' letters (15 Dec pick 10A): "Café" and "Cafe", "Ziraat" and "Zıraat" match alike.
        .let { t -> buildString { for (c in t) append(when (c) { 'á', 'â', 'ã', 'å' -> 'a'; 'ê', 'ë', 'ę' -> 'e'; 'í', 'î', 'ï', 'ì', 'ı' -> 'i'; 'ó', 'ô', 'õ', 'ø', 'ò' -> 'o'; 'ú', 'û', 'ù' -> 'u'
            'ñ', 'ń' -> 'n'; 'ç', 'ć' -> 'c'; 'ş', 'ś' -> 's'; 'ğ' -> 'g'; 'ł' -> 'l'; 'ż', 'ź' -> 'z'; 'ą' -> 'a'; else -> c }) } }
        .replace(Regex("[’'.\\-]"), "")
        .trim()

    /** The key a correction is stored under. */
    fun learnKey(text: String): String = normalise(text)

    /** The category people's names go to. */
    const val PEOPLE = "family"

    /**
     * Names you already use for people: whoever you lent money to (their first word), so rare names
     * that are not in the built-in list are known too.
     */
    fun peopleOf(d: WalletData): Set<String> = d.owed.filter { it.lent }
        .mapNotNull { o -> normalise(o.name).split(Regex("[^a-z0-9]+")).firstOrNull { it.isNotEmpty() } }
        .filter { it.length >= 3 && LIST.none { (k, _) -> k == it } }
        .toSet()

    fun guess(text: String, learned: Map<String, String>, validIds: Set<String>, people: Set<String> = emptySet()): Guess? {
        val n = normalise(text)
        if (n.isEmpty()) return null
        val parts = n.split(Regex("[^a-z0-9&]+")).filter { it.isNotEmpty() }
        // "apple music" -> also try "applemusic"
        // "Hans im Glück" -> also try "hansimglueck"
        val joined = parts.joinToString("")
        val words = (if (parts.size > 2) listOf(joined) else emptyList()) + parts.zipWithNext { a, b -> a + b } + parts
        learned[n]?.let { if (it in validIds) return Guess(it, text.trim(), true) }
        for (w in words) learned[w]?.let { if (it in validIds) return Guess(it, shown(text, w), true) }
        // Pick 8A: a name you taught ("Bella Napoli") is found inside longer text ("Bella Napoli Sonntag").
        learnedInside(parts, learned, validIds)?.let { return it }
        val keys = KEYS.filter { it.cat in validIds }
        // Payment services (PayPal, Klarna) only decide when nothing else in the text does.
        var provider: Guess? = null
        // Pick 3A: a shop, restaurant or place word beats a dish or product word, whatever the order ("Pizza Lidl" = Groceries).
        var item: Guess? = null
        for (w in words) for (k in keys) {
            if (w != k.key) continue
            if (k.key in PROVIDERS) { if (provider == null) provider = Guess(k.cat, shown(text, w), false) }
            else if (k.item) { if (item == null) item = Guess(k.cat, shown(text, w), false) }
            else return Guess(k.cat, shown(text, w), false)
        }
        item?.let { return it }
        // Bank names and transfers say nothing about what the money was for.
        val bank = parts.any { p -> BANKS.any { b -> if (b.length < 5) p == b else p.startsWith(b) } }
        if (!bank) {
            // Joined words: the end names the thing ("Hähnchendöner", "Kinderpizza"; pick 4A), else the start ("Dönerteller").
            // Only for known words of 5+ letters, and the rest of the word must be 3+ letters, so short words don't swallow others.
            var partItem: Guess? = null
            for (w in words) for (k in keys) {
                if (k.key.length < 5 || k.key in PROVIDERS || w in NEVER || w.length < k.key.length + 3 || !w.endsWith(k.key)) continue
                if (!k.item) return Guess(k.cat, shown(text, w), false)
                if (partItem == null) partItem = Guess(k.cat, shown(text, w), false)
            }
            for (w in words) for (k in keys) {
                if (k.key.length < 5 || k.key in PROVIDERS || !w.startsWith(k.key)) continue
                if (!k.item) return partItem ?: Guess(k.cat, shown(text, w), false)
                if (partItem == null) partItem = Guess(k.cat, shown(text, w), false)
            }
            partItem?.let { return it }
        }
        // A person's name only decides when no shop or word did ("Pizza mit Hans" stays Eating out),
        // but it beats a payment service or a bank ("PayPal an Hans", "Überweisung Mama").
        if (PEOPLE in validIds) for (p in parts) {
            if (p.length >= 3 && (p in Names.ALL || p in people)) return Guess(PEOPLE, p, false, person = true)
        }
        if (bank) return null
        // Pick 5A: one wrong, missing, extra or swapped letter ("Mcdonals", "Restaurnat"). Only words of 7+ letters:
        // at 6, surnames and plain words land one letter from a shop ("Müller" / Muller, "Roller" / router).
        if (provider == null) for (p in parts) {
            if (p.length < 7 || p in NEVER) continue
            for (k in keys) if (k.key.length >= 7 && k.key !in PROVIDERS && oneOff(p, k.key)) return Guess(k.cat, k.key, false, typo = true)
        }
        return provider
    }

    /** A remembered name found as whole words inside the text, longest first (pick 8A). */
    private fun learnedInside(parts: List<String>, learned: Map<String, String>, validIds: Set<String>): Guess? {
        if (parts.size < 2) return null
        val text = " " + parts.joinToString(" ") + " "
        return learned.entries.asSequence()
            .filter { (k, v) -> v in validIds && k.contains(' ') }
            .map { (k, v) -> k.split(Regex("[^a-z0-9&]+")).filter { it.isNotEmpty() }.joinToString(" ") to v }
            .filter { (k, _) -> k.contains(' ') && text.contains(" $k ") }
            .maxByOrNull { it.first.length }
            ?.let { (k, v) -> Guess(v, k, true) }
    }

    /** True when [a] and [b] differ by one letter changed, added, dropped, or two neighbours swapped. */
    internal fun oneOff(a: String, b: String): Boolean {
        if (a == b) return false
        val la = a.length; val lb = b.length
        if (kotlin.math.abs(la - lb) > 1) return false
        if (la == lb) {
            val diff = a.indices.filter { a[it] != b[it] }
            return diff.size == 1 || (diff.size == 2 && diff[1] == diff[0] + 1 && a[diff[0]] == b[diff[1]] && a[diff[1]] == b[diff[0]])
        }
        val (s, l) = if (la < lb) a to b else b to a
        var i = 0
        while (i < s.length && s[i] == l[i]) i++
        return s.substring(i) == l.substring(i + 1)
    }

    /**
     * The words as typed for a matched key ("haehnchendoener" -> "Hähnchendöner", "pizzahut" -> "Pizza Hut"), so the
     * hint can say which word decided (pick 6A). Falls back to the key.
     */
    fun shown(text: String, key: String): String {
        val toks = text.trim().split(Regex("\\s+|[,;:/()+!?\"]+")).filter { it.isNotBlank() }
        val norm = toks.map { normalise(it).replace(Regex("[^a-z0-9&]+"), "") }
        for (i in toks.indices) {
            var acc = ""
            for (j in i until toks.size) {
                acc += norm[j]
                if (acc == key) return toks.subList(i, j + 1).joinToString(" ").trim('"', '“', '”', '„')
                if (acc.length >= key.length) break
            }
        }
        return key
    }

    /** Built-in guess only, ignoring what was learned. */
    fun builtIn(text: String, validIds: Set<String>): Guess? = guess(text, emptyMap(), validIds)
}
