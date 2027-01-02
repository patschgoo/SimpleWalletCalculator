package app.simplewallet.ui

import androidx.compose.foundation.layout.Spacer
import app.simplewallet.core.Typed
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.AccountKind
import app.simplewallet.core.Ledger
import app.simplewallet.core.PlusCurrency
import app.simplewallet.core.PlusStart
import androidx.compose.foundation.combinedClickable
import app.simplewallet.core.KeepSaving
import app.simplewallet.core.LimitMode
import app.simplewallet.core.Money
import app.simplewallet.core.Favourite
import app.simplewallet.core.Favs
import app.simplewallet.core.Later
import app.simplewallet.core.Ops
import app.simplewallet.core.PadSum
import app.simplewallet.core.MoneyIn
import app.simplewallet.core.Recognition
import app.simplewallet.core.SavingsMode
import app.simplewallet.core.Tx
import app.simplewallet.core.CashBills
import app.simplewallet.core.BillsMark
import app.simplewallet.core.TxKind
import app.simplewallet.core.WalletData
import java.time.LocalDate
import java.time.YearMonth

/** Everything typed into the sheet. Reset each time it opens. */
/**
 * The half-typed new entry, kept while the + sheet is open, so it survives Android closing the app: everything in the
 * form (25 Dec pick 104 A), also who it is lent to, the note, tags, photo and parts.
 */
object EntryDraft {
    private fun prefs(ctx: android.content.Context) = ctx.getSharedPreferences("draft", android.content.Context.MODE_PRIVATE)
    /** A draft from the last 6 hours. */
    fun has(ctx: android.content.Context): Boolean = prefs(ctx).getLong("time", 0L).let { it > 0 && System.currentTimeMillis() - it < 6 * 3600_000L }
    fun clear(ctx: android.content.Context) { if (prefs(ctx).contains("time")) prefs(ctx).edit().clear().apply() }
    /** Its receipt photo: no entry points to it yet, so it must not be cleaned up. */
    fun photo(ctx: android.content.Context): String? = if (has(ctx)) prefs(ctx).getString("photo", null) else null
    internal fun save(ctx: android.content.Context, f: Form) {
        fun pairs(l: List<Pair<String, String>>) = org.json.JSONArray(l.map { (a, b) -> org.json.JSONArray(listOf(a, b)) }).toString()
        prefs(ctx).edit().putLong("time", System.currentTimeMillis()).putString("kind", f.kind.name).putString("amount", f.amount).putString("note", f.note)
            .putString("cat", f.cat).putBoolean("catTouched", f.catTouched).putString("acct", f.acct).putString("to", f.to).putString("date", f.date.toString())
            .putBoolean("noDate", f.noDate).putString("inCat", f.inCat).putBoolean("inCatTouched", f.inCatTouched).putString("foreign", f.foreign).putString("rate", f.rate).putBoolean("flip", f.flip)
            .putBoolean("borrow", f.borrow).putString("memo", f.memo).putString("tags", f.tags.joinToString("\n")).putString("photo", f.photo)
            .putBoolean("careReturn", f.careReturn).putBoolean("careWarranty", f.careWarranty).putString("careDay", f.careDay?.toString())
            .putString("split", pairs(f.split)).putString("people", pairs(f.people.map { it.name to it.amount }))
            .putString("fee", f.atmFee).putBoolean("feeOff", f.feeOff).putString("save", f.save).putString("saveTo", f.saveTo).putString("bank", f.bank).putString("arrived", f.arrived)
            .putLong("refundOf", f.refundOf ?: -1L).putString("payFrom", f.payFrom).putString("stock", f.stock).putInt("parts", f.parts)
            .putString("depFrom", f.depFrom).putString("depBack", f.depBack?.toString()).putString("auto", f.auto?.toString()).putString("inBudget", f.inBudget?.toString()).putString("hold", f.hold?.toString()).putBoolean("manual", f.manual).apply()
    }
    internal fun apply(ctx: android.content.Context, f: Form, d: app.simplewallet.core.WalletData) {
        val p = prefs(ctx)
        fun day(k: String) = p.getString(k, null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        fun pairs(k: String): List<Pair<String, String>> = runCatching { org.json.JSONArray(p.getString(k, "[]")).let { a -> (0 until a.length()).map { i -> a.getJSONArray(i).let { it.getString(0) to it.getString(1) } } } }.getOrDefault(emptyList())
        p.getString("kind", null)?.let { k -> runCatching { TxKind.valueOf(k) }.getOrNull() }?.let { f.kind = it }
        f.amount = p.getString("amount", "") ?: ""; f.note = p.getString("note", "") ?: ""
        p.getString("cat", null)?.takeIf { c -> d.categories.any { it.id == c } }?.let { f.cat = it }
        f.catTouched = p.getBoolean("catTouched", false)
        p.getString("acct", null)?.takeIf { a -> d.accounts.any { it.id == a } }?.let { f.acct = it }
        p.getString("to", null)?.takeIf { a -> d.accounts.any { it.id == a } }?.let { f.to = it }
        day("date")?.let { f.date = it }
        f.noDate = p.getBoolean("noDate", false)
        p.getString("inCat", null)?.let { MoneyIn.validReceived(d, it) }?.let { f.setInCat(d, it) }
        f.inCatTouched = p.getBoolean("inCatTouched", false)
        f.foreign = p.getString("foreign", null); f.rate = p.getString("rate", "") ?: ""; f.flip = p.getBoolean("flip", false); f.manual = p.getBoolean("manual", false)
        f.borrow = p.getBoolean("borrow", false)
        f.memo = p.getString("memo", "") ?: ""; f.memoOpen = f.memo.isNotBlank()
        if (p.contains("tags")) f.tags = p.getString("tags", "").orEmpty().split('\n').filter { it.isNotBlank() }
        f.photo = p.getString("photo", null)?.takeIf { app.simplewallet.Receipts.file(ctx, it) != null }
        f.careReturn = p.getBoolean("careReturn", false); f.careWarranty = p.getBoolean("careWarranty", false); f.careDay = day("careDay")
        f.split = pairs("split").filter { (c, _) -> d.categories.any { it.id == c } }
        f.people = pairs("people").map { (n, a) -> PersonPart(n, a) }
        f.atmFee = p.getString("fee", "") ?: ""; f.atmOpen = f.atmFee.isNotEmpty(); f.feeOff = p.getBoolean("feeOff", false)
        f.save = p.getString("save", "") ?: ""; p.getString("saveTo", null)?.takeIf { a -> d.accounts.any { it.id == a } }?.let { f.saveTo = it }
        f.bank = p.getString("bank", "") ?: ""; f.arrived = p.getString("arrived", "") ?: ""
        f.refundOf = p.getLong("refundOf", -1L).takeIf { id -> d.txs.any { it.id == id } }
        f.payFrom = p.getString("payFrom", null)?.takeIf { id -> d.owed.any { it.id == id } }
        f.stock = p.getString("stock", null); f.parts = p.getInt("parts", 0)
        f.depFrom = p.getString("depFrom", "") ?: ""; f.depBack = day("depBack")
        f.auto = p.getString("auto", null)?.toBooleanStrictOrNull(); f.inBudget = p.getString("inBudget", null)?.toBooleanStrictOrNull(); f.hold = p.getString("hold", null)?.toBooleanStrictOrNull()
    }
}

internal class Form {
    /** Everything someone types or picks here, to see whether something changed. */
    fun snap(): List<Any?> = listOf(kind, amount, note, cat, inCat, acct, to, date, noDate, foreign, rate, flip, bank, arrived, memo, tags, photo, care(), split, people, borrow,
        atmFee, feeOff, save, saveTo, refundOf, payFrom, stock, parts, depFrom, depBack, auto, noBudget, inBudget, hold, limitMode) + keep.snap()
    /** How it was once the sheet had filled it in. */
    var start: List<Any?> = emptyList()
    /** Closing would lose something: a new entry with an amount, a name, a note, a photo or parts; anything else once it was changed. */
    fun typed(e: Entry): Boolean =
        if (e is Entry.New) (Money.parse(amount) ?: 0L) != 0L || note.isNotBlank() || memo.isNotBlank() || photo != null || split.isNotEmpty() || people.isNotEmpty()
        else start.isNotEmpty() && snap() != start
    /** "Birthday dinner, 64,20 €", for the question whether to keep it. */
    fun label(): String = listOfNotNull(note.trim().ifBlank { null }, (Money.parse(amount) ?: 0L).takeIf { it != 0L }?.let { Money.format(it, c = foreign?.let { c -> app.simplewallet.core.Currency.of(c) } ?: Money.currency) }).joinToString(", ")

    var kind by mutableStateOf(TxKind.OUT)
    /** Received money with a spending category: money back, it lowers that spending. Follows [inCat]. */
    var refund by mutableStateOf(false)
    /** Received money's category: a money-in one (Income, Tax back…) or a spending one it is money back for. */
    var inCat by mutableStateOf(MoneyIn.SALARY)
    /** Received money's category picked by hand: remembered for the name when saved. */
    var inCatTouched by mutableStateOf(false)
    fun setInCat(d: app.simplewallet.core.WalletData, id: String) { inCat = id; refund = MoneyIn.isBack(d, id) }
    private var typedAmount by mutableStateOf("")
    /** The amount as typed; while a sum is on the pad ("12,50+3,20") it is its total. */
    var amount: String
        get() = typedAmount
        set(v) { typedAmount = v; sum = "" }
    /** The little sum on the pad (25 Dec pick 5B), empty while a plain number is typed. */
    var sum by mutableStateOf("")
        private set
    fun key(k: Char) {
        val s = PadSum.press(sum.ifEmpty { typedAmount }, k)
        typedAmount = PadSum.total(s); sum = if (PadSum.isSum(s)) s else ""
    }
    /** Later: books itself on its day, or the app asks first; null = as chosen last time (25 Dec pick 8A). */
    var auto by mutableStateOf<Boolean?>(null)
    /** The day was changed by hand: an overdue planned payment keeps waiting until then. */
    var dayTouched by mutableStateOf(false)
    /** A planned payment that doesn't count in the budget: a bill without a category. */
    var noBudget by mutableStateOf(false)
    /** Planned: "Hold the money back" switched by hand; null = on with a date, off without one (30 Dec pick 1B). */
    var hold by mutableStateOf<Boolean?>(null)
    /** "Count in my budget" on a purchase (25 Dec pick 69 A); null: its switch isn't open. */
    var inBudget by mutableStateOf<Boolean?>(null)
    /** "Paid in instalments": in how many months, 0 when it isn't (25 Dec pick 67 A). */
    var parts by mutableStateOf(0)
    /** Received: the person paying you back, picked from who owes you ([Owed] id). */
    var payFrom by mutableStateOf<String?>(null)
    // With its first date it's held back again, without one no longer, unless switched after that.
    fun setDay(x: LocalDate) { if (noDate) hold = null; date = x; noDate = false; dayTouched = true }
    fun setNoDay() { if (!noDate) hold = null; noDate = true; dayTouched = true }
    /** Move into cash: the ATM's fee (pick 8A), folded until "+ ATM fee" is tapped. */
    var atmFee by mutableStateOf("")
    var atmOpen by mutableStateOf(false)
    /** The fee of a move is taken off what arrives, instead of coming on top (25 Dec pick 24A). */
    var feeOff by mutableStateOf(false)
    var note by mutableStateOf("")
    var cat by mutableStateOf("groc")
    var catTouched by mutableStateOf(false)
    var guess by mutableStateOf<Recognition.Guess?>(null)
    var acct by mutableStateOf("k1")
    var to by mutableStateOf("k2")
    var date by mutableStateOf(LocalDate.now())
    var limitMode by mutableStateOf(LimitMode.SPEND)
    /** Raised "Keep at least": whether it was saved, where it is and for what (28 Dec). */
    val keep = KeepPick()
    /** Part of received money that goes to savings, typed like an amount. */
    var save by mutableStateOf("")
    var saveTo by mutableStateOf<String?>(null)
    /** Received money from someone who owes you: counts as paid back (on by default, PROD-103). */
    var payback by mutableStateOf(true)
    /** Spent to someone you borrowed from: counts as paying back (on by default, audit 4 pick 17A). */
    var payOff by mutableStateOf(true)
    /** The purchase needs money that is set aside: the goal it comes from ("" = the part in no goal), [ASIDE_KEEP] to leave it, null = the first one (2 Jan pick 2B). */
    var aside by mutableStateOf<String?>(null)
    /** What the app found for the typed name ([TypedHint]): each line is on until it's switched off (25 Dec picks 10 to 15). */
    var hintOff by mutableStateOf(emptySet<String>())
    /** A deposit you get back: who has it, and when it comes back (null: no date yet). */
    var depFrom by mutableStateOf("")
    var depBack by mutableStateOf<LocalDate?>(null)
    /** Less of a deposit came back: the rest is gone (else it's still coming). */
    var depKept by mutableStateOf(false)
    /** "No, spending": your own money question is answered (pick 16A), for this name. */
    var ownNo by mutableStateOf<String?>(null)
    /** The number pad can be folded away to see every option at once. */
    var keypad by mutableStateOf(true)
    /** "Later, no date": goes to Coming up without a day. */
    var noDate by mutableStateOf(false)
    /** Spending or income typed in another currency (its code), converted with [rate]. Null: main currency. */
    var foreign by mutableStateOf<String?>(null)
    var rate by mutableStateOf("")
    var pickCurrency by mutableStateOf(false)
    /** The rate is typed the other way round: 1 $ = X €. */
    var flip by mutableStateOf(false)
    /** What the bank actually took (or paid in), in the main currency; when set, the rate is worked out from it. */
    var bank by mutableStateOf("")
    /** [foreign] was set by the app (account currency or trip currency), not picked by hand. */
    var autoSet by mutableStateOf(false)
    var rateAsk by mutableStateOf(false)
    /** The currency was picked by hand on + (kept when the account changes, unless that account locks it). */
    var manual by mutableStateOf(false)
    /** The chips were opened by holding the sign: the pick becomes the default for new entries. */
    var holdPick by mutableStateOf(false)
    /** A move typed in the main currency into an account kept in another one: what arrived there, if typed. */
    var arrived by mutableStateOf("")
    /** Correct balance: the difference was spent (or got), booked as an entry; false: just correct it. */
    var gapEntry by mutableStateOf(true)
    /** A refund linked to the purchase it came back for (14 Dec pick 3A); null: not linked. */
    var refundOf by mutableStateOf<Long?>(null)
    /** Received into a depot as Interest & dividends: the stock it came from (pick 4C shortcut). */
    var stock by mutableStateOf<String?>(null)
    /** Correct balance: the category the difference goes to (null: Other, or Income for money in). */
    var gapCat by mutableStateOf<String?>(null)
    /** Correct balance: the difference question was answered by hand (a card owing less has no answer picked first). */
    var gapPicked by mutableStateOf(false)
    /** A note of your own (pick 1B); [memoOpen] once the Note chip was tapped or the entry has one. */
    var memo by mutableStateOf("")
    var memoOpen by mutableStateOf(false)
    /** Tags (pick 6A). */
    var tags by mutableStateOf<List<String>>(emptyList())
    /** Receipt photo file name (pick 2A). */
    var photo by mutableStateOf<String?>(null)
    /** "Remind me" on the receipt (25 Dec pick 120 A): return and warranty count from the entry's day. */
    var careReturn by mutableStateOf(false)
    var careWarranty by mutableStateOf(false)
    var careDay by mutableStateOf<LocalDate?>(null)
    fun care(): app.simplewallet.core.Care? = if (photo == null) null else app.simplewallet.core.Care(
        date.takeIf { careReturn }?.let { app.simplewallet.core.Care.returnBy(it) }, date.takeIf { careWarranty }?.let { app.simplewallet.core.Care.warrantyBy(it) }, careDay).takeIf { it.any }
    fun setCare(c: app.simplewallet.core.Care?) { careReturn = c?.returnBy != null; careWarranty = c?.warrantyBy != null; careDay = c?.remindBy }
    /** Other parts of a split payment (pick 15A): category id and typed amount. */
    var split by mutableStateOf<List<Pair<String, String>>>(emptyList())
    /** Paid for several people (25 Dec pick 41A): the others, with their part or an equal one. */
    var people by mutableStateOf<List<PersonPart>>(emptyList())
    /** The Lent tab switched to "I borrowed" (pick 8A): money in that you owe back. */
    var borrow by mutableStateOf(false)
    /** The Favourite chip (pick 14C) was tapped: [fav] says star or unstar; untouched, it follows the typed name. */
    var favTouched by mutableStateOf(false)
    var fav by mutableStateOf(false)
    /** Keep the amount with the favourite; null: as the favourite already has it. */
    var favPrice by mutableStateOf<Boolean?>(null)
    fun favOn(d: WalletData): Boolean = if (favTouched) fav else Favs.find(d, note) != null
    fun favPriceOn(d: WalletData): Boolean = favPrice ?: (Favs.find(d, note)?.amountCents != null)
}

/** A favourite or recent name tapped on + (pick 14C): name, category and account; a fixed price fills the amount too. */
internal fun Form.fillFav(d: WalletData, v: Favourite) {
    note = v.name
    if (kind == TxKind.IN) v.categoryId?.let { c -> if (MoneyIn.validReceived(d, c) != null) { setInCat(d, c); inCatTouched = true; guess = null } }
    else v.categoryId?.let { cat = it; catTouched = true; guess = null }
    v.accountId?.let { acct = it; autoCur(d) }
    if (kind == TxKind.IN) return
    v.amountCents?.takeIf { foreign == null }?.let { amount = Money.toInput(it) }
}

/** The note, tags and receipt typed on +, for entries that are made elsewhere ([Ops.withExtras]). */
internal fun Form.extras(): Tx = Tx(0, kind, 0, "", acct, date, memo = memo.trim(), tags = tags, photo = photo, care = care())

/** What is still to come back for purchase [t] (all of it when nothing came back yet). */
internal fun refundLeft(l: Ledger, t: Tx, except: Long? = null): Long =
    (t.amountCents - l.data.txs.filter { it.kind == TxKind.IN && it.refundOf == t.id && it.id != except }.sumOf { it.amountCents }).coerceAtLeast(0)

/** The spending category a refund for [t] lowers: the purchase's own, or Other when that one can't take money back. */
internal fun refundCat(d: WalletData, t: Tx): String =
    t.categoryId?.takeIf { MoneyIn.isBack(d, it) } ?: "other"

/** Fills Received from a purchase (14 Dec picks 3A, 5A): name, what is left to come back, category and account. */
internal fun Form.fillRefund(l: Ledger, t: Tx) {
    val d = l.data
    kind = TxKind.IN
    // A name or amount typed before the purchase was picked stays.
    val fresh = refundOf == null || note.isBlank()
    refundOf = t.id
    if (!fresh || note.isBlank()) note = sysTitle(t.title)
    if (!fresh || (Money.parse(amount) ?: 0L) <= 0) amount = Money.toInput(refundLeft(l, t).takeIf { it > 0 } ?: t.amountCents)
    setInCat(d, refundCat(d, t)); inCatTouched = false; guess = null
    d.accounts.firstOrNull { it.id == t.accountId && !it.archived }?.let { acct = it.id }
    // The amount is in the main currency (or the account's own): a trip's currency must not be put on it.
    foreign = null; rate = ""; bank = ""; manual = true; autoSet = false
    save = ""; payback = false
}

/** Links an entry already booked to its purchase: only the link and the category it lowers change (25 Dec pick 25A). */
internal fun Form.linkRefund(l: Ledger, t: Tx) {
    refundOf = t.id
    setInCat(l.data, refundCat(l.data, t)); inCatTouched = false; guess = null
    save = ""; payback = false
}

/** Whether this entry can be typed in another currency (tap the currency sign by the amount). */
private fun Form.fxAllowed(e: Entry, d: WalletData): Boolean {
    if (e !is Entry.New && e !is Entry.Edit && e !is Entry.Later) return false
    val l = Ledger(d)
    val acctForeign = l.curOf(l.account(acct)) != null || (kind == TxKind.MOVE && l.curOf(l.account(to)) != null)
    val kept = e !is Entry.New && foreign != null
    // The € sign by the amount can always be tapped for these; Settings only shape the quick choices.
    return acctForeign || kept || kind in listOf(TxKind.OUT, TxKind.IN, TxKind.MOVE, TxKind.LEND)
}

/** The other currency the amount is typed in, if any. */
private fun Form.foreignCur(e: Entry, d: WalletData): app.simplewallet.core.CurrencyInfo? =
    foreign?.takeIf { it != Money.currency.code && fxAllowed(e, d) }?.let { app.simplewallet.core.Currency.of(it) }

/** The typed rate as "1 main = X other", whichever way round it was typed. */
private fun Form.effRate(): Double? = Money.parseRate(rate)?.let { if (flip) 1.0 / it else it }

/** The bank amount, if typed (not for corrections, which are always exact in the account's currency). */
private fun Form.bankCents(): Long? = Money.parse(bank)?.takeIf { it > 0 && kind != TxKind.ADJ && kind != TxKind.SAVE }

/**
 * What you typed, in the main currency, and the foreign amount to keep with the entry. With a bank amount the
 * rate is worked out from it; otherwise the account's card fee is added to spending.
 */
private fun Form.convert(e: Entry, d: WalletData): Pair<Long?, app.simplewallet.core.Fx?> {
    val typed = Money.parse(amount) ?: return null to null
    val c = foreignCur(e, d) ?: return typed to (arrivedFx(d, typed))
    val b = bankCents()
    if (b != null) return b to app.simplewallet.core.Fx(c.code, typed, kotlin.math.abs(typed).toDouble() / b)
    val r = effRate() ?: return null to null
    val conv = Money.convert(typed, r) ?: return null to null
    val fee = if (kind == TxKind.OUT || kind == TxKind.BILL) Ledger(d).feeFor(acct, conv, c.code) else 0L
    return (conv + fee) to app.simplewallet.core.Fx(c.code, typed, r, fee)
}

/** A move typed in the main currency into an account kept in another one, with what arrived there typed. */
private fun Form.arrivedFx(d: WalletData, typed: Long): app.simplewallet.core.Fx? {
    if (kind != TxKind.MOVE || typed == 0L) return null
    val l = Ledger(d)
    if (l.curOf(l.account(acct)) != null) return null
    val code = l.curOf(l.account(to)) ?: return null
    val got = Money.parse(arrived)?.takeIf { it > 0 } ?: return null
    return app.simplewallet.core.Fx(code, got, got.toDouble() / kotlin.math.abs(typed))
}

private fun Form.mainAmount(e: Entry, d: WalletData): Long? = convert(e, d).first

/** The four kinds that can be typed in another currency on +. */
private val FX_KINDS = listOf(TxKind.OUT, TxKind.IN, TxKind.MOVE, TxKind.LEND)

/** Where a new entry starts (Settings › "New entries start in") and whether cash or a move locks it, see [PlusCurrency]. */
private fun Form.startCur(e: Entry, d: WalletData): PlusCurrency.Start? =
    if (e is Entry.New && kind in FX_KINDS) PlusCurrency.start(d, kind, acct, to) else null

/** Sets the currency a new entry starts in; a pick by hand stays unless the account locks the currency. */
private fun Form.autoCur(d: WalletData) {
    if (kind !in FX_KINDS) return
    val st = PlusCurrency.start(d, kind, acct, to)
    if (manual && !st.locked) return
    val want = st.code.takeIf { it != d.settings.currency }
    if (foreign != want) { foreign = want; rate = want?.let { d.settings.rates[it] }?.let { rateText(it) } ?: ""; flip = false; bank = ""; arrived = "" }
    autoSet = true
    if (st.locked) manual = false
}

@Composable
fun EntrySheet(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val e = ui.entry
    val f = ui.form
    val d = vm.data
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // A buy or sale of shares opens its stock's page instead (pick 4C): there it can be deleted, which puts the shares back.
    val tradeTx = (e as? Entry.Edit)?.let { ed -> d.txs.firstOrNull { it.id == ed.txId && it.kind == TxKind.TRADE } }
    if (tradeTx != null) {
        LaunchedEffect(e) {
            ui.entry = null
            // The purchase itself opens where it can still be changed; an older one opens its stock's page.
            if (app.simplewallet.core.Stocks.canEdit(tradeTx)) ui.tradeEdit = tradeTx.id
            else tradeTx.trade?.let { r -> app.simplewallet.core.Stocks.depotOf(d, r.stockId)?.let { a -> ui.stockPage = StockRef(a.id, r.stockId) } }
        }
        return
    }
    // Fill the form whenever a new request opens the sheet.
    LaunchedEffect(e) {
        if (e == null) { ui.formFor = null; return@LaunchedEffect }
        // Back from the app lock: still filled in as it was left (25 Dec pick 104 A).
        if (ui.formFor == e) return@LaunchedEffect
        vm.refreshDay()
        val def = d.settings.defaultAccountId
        f.amount = ""; f.atmFee = ""; f.atmOpen = false; f.feeOff = false; f.note = ""; f.refund = false; f.catTouched = false; f.guess = null; f.date = vm.today
        // Received starts on Income until the name says otherwise.
        f.setInCat(d, MoneyIn.SALARY); f.inCatTouched = false
        f.cat = d.categories.firstOrNull { it.id == "other" && !it.isIncome }?.id ?: d.categories.firstOrNull { !it.isIncome }?.id ?: "other"
        f.acct = def; f.to = d.accounts.firstOrNull { it.id != def && !it.archived }?.id ?: def
        f.stock = null; f.refundOf = null; f.auto = null; f.dayTouched = false; f.noBudget = false; f.inBudget = null; f.hold = null; f.parts = 0; f.payFrom = null
        f.hintOff = emptySet(); f.depFrom = ""; f.depBack = null; f.depKept = false; f.ownNo = null
        // A saved entry, or a planned one, in the form.
        fun fill(t: Tx, copy: Boolean = false) {
            // Corrections and savings changes can be negative: keep the sign.
            f.kind = t.kind; f.amount = Money.toInput(t.amountCents, signed = t.kind == TxKind.ADJ || t.kind == TxKind.SAVE)
            f.note = if (t.kind == TxKind.LEND && (e is Entry.Edit || copy)) lentName(t.title) else sysTitle(t.title); f.acct = t.accountId; f.to = t.toAccountId ?: f.to; f.date = t.date
            // Paid in another currency: open it in that currency with its rate, so either can be changed.
            t.fx?.takeIf { it.code != d.settings.currency }?.let { fx ->
                f.foreign = fx.code; f.rate = rateText(fx.rate)
                f.amount = Money.toInput(fx.cents, signed = t.kind == TxKind.ADJ || t.kind == TxKind.SAVE)
                if (Math.round(fx.cents / fx.rate) + fx.feeCents != t.amountCents && t.kind != TxKind.ADJ && t.kind != TxKind.SAVE) f.bank = Money.toInput(t.amountCents)
            }
            if (t.kind == TxKind.IN) { f.setInCat(d, MoneyIn.validReceived(d, t.categoryId) ?: MoneyIn.SALARY); f.inCatTouched = true; f.refundOf = t.refundOf }
            if (t.kind == TxKind.OUT || t.kind == TxKind.BILL) {
                f.cat = t.categoryId ?: "other"; f.catTouched = true
                if (t.kind == TxKind.BILL && e is Entry.Edit && t.categoryId == null) f.noBudget = true
            }
            if (t.kind == TxKind.OUT && t.noBudget) f.inBudget = false
            f.memo = t.memo; f.memoOpen = t.memo.isNotBlank(); f.tags = t.tags; f.photo = t.photo; f.setCare(t.care)
            // Planned without a category: a bill that isn't counted in the budget.
            if (e is Entry.Later && t.kind == TxKind.BILL || e is Entry.Later && t.kind == TxKind.OUT && t.categoryId == null) { f.kind = TxKind.OUT; f.noBudget = true; f.catTouched = true }
        }
        f.memo = ""; f.memoOpen = false; f.photo = null; f.setCare(null); f.borrow = false; f.split = emptyList(); f.people = emptyList(); f.tags = if ((e as? Entry.New)?.kind.let { it == null || it == TxKind.OUT }) StickyTag.get(ctx, d) else emptyList()
        f.favTouched = false; f.fav = false; f.favPrice = null; f.keep.clear()
        f.keypad = true; f.noDate = false; f.foreign = null; f.rate = ""; f.pickCurrency = false; f.flip = false; f.bank = ""; f.autoSet = false; f.manual = false; f.holdPick = false; f.arrived = ""; f.payback = true; f.save = ""; f.saveTo = d.settings.lastSaveTo?.takeIf { id -> d.accounts.any { it.id == id } }
        when (e) {
            is Entry.New -> {
                f.kind = if (e.fromPlus && d.settings.plusRemembers) d.settings.lastKind else e.kind
                e.accountId?.let { f.acct = it }
                e.toAccountId?.let { f.to = it }
                f.autoCur(d)
                // Calculator widget ✓: the amount in the currency it was typed in, kept like a pick by hand.
                e.currency?.takeIf { f.kind == TxKind.OUT }?.let { code ->
                    val want = code.takeIf { it != d.settings.currency }
                    if (want != f.foreign) { f.foreign = want; f.rate = want?.let { d.settings.rates[it] }?.let { rateText(it) } ?: ""; f.flip = false }
                    f.manual = true; f.autoSet = false
                }
                e.amountCents?.let { f.amount = Money.toInput(it) }
                e.categoryId?.takeIf { id -> d.categories.any { it.id == id } }?.let { f.cat = it; f.catTouched = true }
                e.fav?.let { n -> app.simplewallet.core.Favs.all(d).firstOrNull { it.name.equals(n, true) }?.let { f.fillFav(d, it) } }
                if (e.later || e.noDay) f.noDate = true
                e.day?.let { f.date = it }
                e.photo?.let { f.photo = it }
                // Add again today: everything filled in, the day is today and nothing is linked or kept from the old one.
                e.like?.let { id -> d.txs.firstOrNull { it.id == id } }?.let { t0 ->
                    val all = app.simplewallet.core.Tags.groupOf(d, t0)
                    val t = all.first()
                    fill(t.copy(amountCents = all.sumOf { it.amountCents }, date = vm.today, refundOf = null, photo = null, care = null), copy = true)
                    f.kind = if (t.kind == TxKind.BILL) TxKind.OUT else t.kind
                    if (t.kind == TxKind.BILL) { f.cat = t.categoryId?.takeIf { c -> d.categories.any { it.id == c && !it.isIncome } } ?: "other"; f.catTouched = true }
                    if (all.size > 1) f.split = all.drop(1).map { (it.categoryId ?: "other") to Money.toInput(it.amountCents) }
                    // Today's rate; what the bank took then doesn't count now.
                    f.bank = ""; f.foreign?.let { c -> d.settings.rates[c]?.let { f.rate = rateText(it) } }
                    f.manual = true; f.payOff = false; f.payback = false
                }
                // Typed elsewhere: guess its category like while typing here.
                e.name?.takeIf { it.isNotBlank() }?.let { n ->
                    f.note = n
                    if (f.kind == TxKind.IN) guessReceived(d, f, n)
                    if (f.kind == TxKind.OUT && !f.catTouched && d.settings.recognise) Recognition.guess(n, d.learned, app.simplewallet.core.Cats.guessIds(d, received = false), Recognition.peopleOf(d))?.let { f.guess = it; f.cat = it.categoryId }
                }
                if (e.draft) EntryDraft.apply(ctx, f, d)
                e.refundOf?.let { id -> d.txs.firstOrNull { it.id == id }?.let { t -> f.fillRefund(vm.ledger, t) } }
            }
            is Entry.Edit -> {
                val t = d.txs.firstOrNull { it.id == e.txId }
                if (t == null) { ui.entry = null; return@LaunchedEffect }
                // From the partner and not changeable here (e.g. their move to an account that isn't shared).
                if (t.ro) { vm.showToast(tr("Only %1\$s can change this entry", partnerName(vm))); ui.entry = null; return@LaunchedEffect }
                fill(t)
                if (t.kind == TxKind.OUT) f.people = t.shares.map { PersonPart(it.name, Money.toInput(it.amountCents)) }
            }
            is Entry.Later -> {
                val t = Later.entryOf(d, e.id, vm.today)
                if (t == null) { ui.entry = null; return@LaunchedEffect }
                fill(t)
                val p = d.planned.firstOrNull { it.id == e.id }
                f.noDate = (if (p != null) p.date else d.owed.firstOrNull { it.id == e.id }?.expected) == null
                f.hold = p?.hold
                f.split = p?.split?.map { (c, a) -> c to Money.toInput(a) } ?: emptyList()
            }
            is Entry.SetBalance -> { f.acct = e.accountId; f.kind = TxKind.ADJ; f.gapEntry = true; f.gapCat = null; f.gapPicked = false }
            is Entry.Aside -> { f.acct = e.accountId; f.kind = TxKind.SAVE }
            Entry.Limit -> { f.kind = TxKind.OUT; f.limitMode = d.settings.limitMode }
            // Filled in with what the goal for every month still needs.
            Entry.KeepSaved -> {
                f.kind = TxKind.OUT
                val l0 = vm.ledger
                val need = f.keep.goalOf(l0)?.let { app.simplewallet.core.Goals.room(l0, it) } ?: 0L
                val fill = minOf(need, KeepSaving.maxAlready(l0, f.keep.fromId(l0, need)))
                if (fill > 0) f.amount = Money.toInput(fill)
            }
            Entry.Goal -> f.kind = TxKind.OUT
            is Entry.PayCard -> {
                f.kind = TxKind.MOVE; f.acct = e.cardId
                val owed = -vm.ledger.balance(e.cardId)
                if (owed > 0) f.amount = Money.toInput(owed)
            }
            is Entry.CategoryLimit -> f.kind = TxKind.OUT
        }
        f.start = f.snap()
        ui.formFor = e
    }
    // Keep the half-typed new entry until it's saved or closed (Android may close the app meanwhile).
    LaunchedEffect(e, ui.formFor) {
        if (e != null && ui.formFor != e) return@LaunchedEffect
        if (e !is Entry.New) { EntryDraft.clear(ctx); return@LaunchedEffect }
        androidx.compose.runtime.snapshotFlow { f.snap() }.collect { if (f.typed(e)) EntryDraft.save(ctx, f) else EntryDraft.clear(ctx) }
    }
    // Closing with something typed or changed asks first, so a stray tap doesn't lose it (25 Dec pick 106 A).
    val close = { vm.close(e != null && ui.formFor == e && f.typed(e)) { ui.entry = null } }
    Sheet(e != null, onClose = close, full = true, dim = ui.accountOpen == null && ui.recurringOpen == null) {
        if (e == null) return@Sheet
        EntryContent(vm, ui, fmt, e, f)
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ColumnScope.EntryContent(vm: WalletViewModel, ui: Ui, fmt: Fmt, e: Entry, f: Form) {
    val p = P
    val d = vm.data
    val l = vm.ledger
    val editTx = (e as? Entry.Edit)?.let { ed -> d.txs.firstOrNull { it.id == ed.txId } }
    /** A planned or expected item: the same form as a new entry, already filled in (25 Dec pick 7A). */
    val item = e as? Entry.Later
    val fresh = e is Entry.New || item != null
    val isNewOrEdit = fresh || e is Entry.Edit
    // A new entry keeps the number pad open: the rest (recurring, savings split) is in a "More options" sheet.
    val light = fresh
    // A later day: the app asks first, or the entry books itself on its day (25 Dec picks 7A, 8A).
    val plan = laterPlan(vm, e, f, editTx)
    val later = plan.later
    val asks = plan.asks
    // What the typed name probably is: a recurring or planned payment, a goal, a deposit (25 Dec picks 10 to 15).
    val hintAmt = if (e is Entry.New) f.mainAmount(e, d) ?: 0L else 0L
    val hint0 = remember(d, e, f.kind, f.note, hintAmt, f.acct, f.date, f.noDate, f.refund, f.split, f.borrow) { typedHint(vm, e, f, hintAmt) }
    val hint1 = hint0?.takeIf { it.key !in f.hintOff }
    // Kinds you can switch between. Special entries (lend, bill…) keep their kind when edited.
    val switchable = fresh || (editTx != null && editTx.kind in listOf(TxKind.OUT, TxKind.IN, TxKind.MOVE))
    LaunchedEffect(f.acct, f.to, f.kind) { if (e is Entry.New) f.autoCur(vm.data) }
    // A credit card's Correct balance asks what you owe (no sign): the app makes it minus.
    val owedMode = e is Entry.SetBalance && Ops.asksOwed(d, e.accountId)
    val amt = if (isNewOrEdit) f.mainAmount(e, d) else Money.parse(f.amount)?.let { if (owedMode) Ops.owedToBalance(it) else it }
    val foreignCur = f.foreignCur(e, d)
    val start = f.startCur(e, d)
    val locked = start?.locked == true
    // Why the currency can't be changed here (cash is real bills; a move goes out in the From account's currency).
    val lockWhy: String? = if (!locked) null else {
        val fromA = l.account(f.acct); val code = start!!.code
        when {
            f.kind != TxKind.MOVE -> tr("%1\$s only holds %2\$s", fromA?.name ?: "", code)
            (l.account(f.to)?.currency ?: d.settings.currency) == code -> tr("Both accounts hold %1\$s", code)
            else -> tr("A move is typed in what left %1\$s (%2\$s)", fromA?.name ?: "", code)
        }
    }
    // "Show amounts in" is set: the sheet compares with that currency instead of the main one (data stays in main).
    val sv = fmt.view?.takeIf { d.settings.plusFollowsShown && isNewOrEdit && f.kind in listOf(TxKind.OUT, TxKind.IN, TxKind.MOVE, TxKind.LEND, TxKind.BILL, TxKind.REPAY) }
    val svRate = sv?.let { d.settings.rates[it.code] }
    val typedShown = sv != null && foreignCur?.code == sv.code
    val mainTyped = sv != null && foreignCur == null
    // Typed in the shown currency: its saved rate is used without asking.
    LaunchedEffect(typedShown) { if (typedShown && f.effRate() == null && f.bankCents() == null) svRate?.let { f.rate = rateText(it); f.flip = false } }
    // Correcting or putting aside in an account kept in another currency is typed in that currency.
    val sheetCur: app.simplewallet.core.CurrencyInfo? = when (e) {
        is Entry.SetBalance -> l.curOf(l.account(e.accountId))
        is Entry.Aside -> l.curOf(l.account(e.accountId))
        else -> null
    }?.let { app.simplewallet.core.Currency.of(it) }
    fun fm(x: Long): String = Money.format(x, c = sheetCur ?: Money.currency)
    val validCats = d.categories.filter { !it.isIncome }
    // Correct balance: the bank figure minus the app's (in the account's currency). Not for a depot's cash.
    val gap: Long? = if (e is Entry.SetBalance && amt != null && Ops.asksAboutGap(d, e.accountId)) Ops.balanceGap(d, e.accountId, amt)?.takeIf { it != 0L } else null
    val gapSpent = gap != null && gap < 0
    // A card owing less: nothing is picked first, so nothing is booked as money in by mistake.
    val gapNeedsPick = owedMode && gap != null && gap > 0 && !f.gapPicked
    // The picked category belongs to one side: a new sign starts again from Other / Income.
    LaunchedEffect(gap?.let { it < 0 }) { if (gap != null && f.gapCat != null) f.gapCat = null }
    val gapCatShown = d.categories.firstOrNull { it.id == f.gapCat }
        ?: if (gapSpent) d.categories.firstOrNull { it.id == "other" && !it.isIncome } else d.categories.firstOrNull { it.id == MoneyIn.SALARY }

    val title: String? = when (e) {
        is Entry.SetBalance -> tr("Correct ") + (l.account(e.accountId)?.name ?: "")
        is Entry.Aside -> (if (e.takeOut) tr("Release in ") else tr("Set aside in ")) + (l.account(e.accountId)?.name ?: "")
        Entry.Limit -> tr("Monthly budget")
        Entry.KeepSaved -> tr("How much of it did you save?")
        Entry.Goal -> tr("Monthly savings goal")
        is Entry.PayCard -> tr("Pay off ") + (l.account(e.cardId)?.name ?: "card")
        is Entry.CategoryLimit -> tr("Limit for ") + (l.category(e.categoryId)?.name ?: "")
        is Entry.Edit -> if (!switchable) kindName(f.kind) else null
        else -> null
    }

    // ---- header ----
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (switchable) {
            Box(Modifier.weight(1f)) {
                Segmented(
                    listOf(TxKind.OUT to trAs("kind.spent", "Spent"), TxKind.IN to tr("Received"), TxKind.MOVE to tr("Move")) + if (fresh) listOf(TxKind.LEND to tr("Lent")) else emptyList(),
                    f.kind, { f.kind = it }, height = 40.dp, fontSize = 12.sp
                )
            }
        } else {
            Text(title ?: "", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 2)
        }
        IconButtonBox("close", tr("Close")) {
            vm.close(f.typed(e)) { ui.entry = null }
        }
    }

    // "Keep at least" typed higher than now: how much more, and whether it counts as saved (28 Dec picks 1A, 4A).
    val keepMore = if (e is Entry.Limit && f.limitMode == LimitMode.KEEP && amt != null) KeepSaving.raise(l, amt) else 0L
    val keepSource = if (e is Entry.KeepSaved) f.keep.fromId(l, amt ?: 0L) else f.keep.fromId(l, keepMore)
    val keepSaves = keepMore > 0 && keepSource != null && f.keep.isOn(l)
    val keepMax = if (e is Entry.KeepSaved) KeepSaving.maxAlready(l, keepSource) else 0L

    // Everything between the header and the keypad scrolls, so Save never gets pushed off small screens.
    // A new spend or income gives free space under the options to the number pad: taller keys, no empty gap.
    var viewH by remember { mutableStateOf(0) }
    var contentH by remember { mutableStateOf(0) }
    var padExtra by remember { mutableStateOf(0) }
    val growPad = fresh
    val maxExtra = with(androidx.compose.ui.platform.LocalDensity.current) { 130.dp.roundToPx() }
    LaunchedEffect(viewH, contentH, growPad) {
        if (viewH > 0 && contentH > 0) padExtra = if (growPad) (padExtra + viewH - contentH).coerceIn(0, maxExtra) else 0
    }
    Column(Modifier.fillMaxWidth().weight(1f).onSizeChanged { viewH = it.height }.verticalScroll(rememberScrollState()).wrapContentHeight(Alignment.Top).onSizeChanged { contentH = it.height }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
    // ---- favourites and recent names (pick 14C): only while nothing is named yet ----
    if (e is Entry.New && f.note.isBlank() && f.split.isEmpty() && f.refundOf == null) FavRow(vm, f)
    // ---- amount ----
    val hint: String? = when (e) {
        is Entry.SetBalance -> if (l.account(e.accountId)?.kind == AccountKind.DEPOT) tr("Cash in the stock account now: %1\$s. Stocks keep their own prices.", fm(l.nativeCash(e.accountId)))
            else if (owedMode) (if (l.nativeBalance(e.accountId) <= 0) tr("You owe %1\$s now. Type what your statement says you owe.", fm(l.nativeBalance(e.accountId)))
                else tr("The card holds %1\$s for you now. Type what your statement says you owe.", fm(l.nativeBalance(e.accountId))))
            else tr("Now %1\$s. Type the real balance. Use ± for an overdrawn account.", fm(l.nativeBalance(e.accountId)))
        is Entry.Aside -> { val (room, saved) = Ops.asideRoom(d, e.accountId); if (e.takeOut) tr("%1\$s set aside here, not in a goal", fm(saved)) + (l.nativeGoalIn(e.accountId).takeIf { it > 0 }?.let { " · " + tr("%1\$s is in goals: tap a goal in the account to release it", fm(it)) } ?: "") else tr("%1\$s free to set aside", fm(room)) }
        Entry.Limit -> if (f.limitMode == LimitMode.KEEP) {
            // Typed and shown with what is set aside, which is out of the free money already (28 Dec pick 5B).
            val aside = KeepSaving.aside(l)
            val keep = maxOf(amt ?: KeepSaving.shown(l), aside)
            val room = Ledger(d.copy(settings = d.settings.copy(keepCents = KeepSaving.keepFor(l, keep)))).keepRoom()
            (if (aside > 0) tr("%1\$s of it is set aside.", fmt.plain(aside)) + " " else "") + tr("Free to spend now (after cards): %1\$s. Keeping at least %2\$s leaves %3\$s to spend this month, after payments still due.", fmt.plain(l.spendable), fmt.plain(keep), fmt.plain(room))
        } else {
            val m = l.curMonth
            val past = (1..3).map { l.monthStats(m.minusMonths(it.toLong())) }.filter { it.txCount > 0 }
            val now = tr("Now %1\$s.", fmt.plain(d.settings.monthlyLimitCents))
            if (past.isEmpty()) now else {
                // The average follows the setting, so it never suggests a limit that forgets the bills.
                val every = past.sumOf { it.spentCents } / past.size
                val rec = if (d.settings.limitCountsRecurring) past.sumOf { it.recurringCents } / past.size else 0L
                now + " " + if (rec > 0) tr("Lately about %1\$s a month: %2\$s recurring + %3\$s everyday.", fmt.plain(rec + every), fmt.plain(rec), fmt.plain(every))
                    else tr("Lately about %1\$s a month.", fmt.plain(every))
            }
        }
        Entry.KeepSaved -> f.keep.goalOf(l)?.let { tr("Your goal “%1\$s” still needs %2\$s.", it.name, fmt.plain(app.simplewallet.core.Goals.room(l, it))) }
            ?: tr("You keep at least %1\$s now.", fmt.plain(d.settings.keepCents))
        Entry.Goal -> tr("Now %1\$s. 0 means no goal.", fmt.plain(d.settings.savingsGoalCents))
        is Entry.PayCard -> tr("You owe %1\$s. It's taken from %2\$s; your totals stay the same.", fmt.plain(-l.balance(e.cardId)), l.account(l.account(e.cardId)?.payFromId)?.name ?: tr("the paying account"))
        is Entry.CategoryLimit -> tr("Now %1\$s. 0 means no limit.", l.category(e.categoryId)?.limitCents?.takeIf { it > 0 }?.let { fmt.plain(it) } ?: tr("no limit"))
        else -> if (f.kind == TxKind.LEND && f.borrow) tr("Borrowing isn't income. Paying it back waits under Coming up › To pay.") else if (f.kind == TxKind.LEND) tr("Lending isn't spending. It goes to money owed to you.") else null
    }
    if (e is Entry.Limit) {
        Segmented(listOf(LimitMode.SPEND to tr("Spend up to"), LimitMode.KEEP to tr("Keep at least")), f.limitMode, { f.limitMode = it }, height = 40.dp, fontSize = 13.sp, onSheet = true)
        EvenText(
            if (f.limitMode == LimitMode.KEEP) tr("How much of your free money should always stay on your everyday accounts? Savings accounts and what you set aside are safe anyway.")
            else if (d.settings.limitCountsRecurring) tr("How much you may spend each month, bills and subscriptions included.")
            else tr("How much you may spend each month. Recurring payments are not counted."),
            color = p.muted, fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
        )
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).tap { f.keypad = true }) {
        // Shown like everywhere else (1.234,50 and a real minus), and smaller as it gets longer so the € always fits.
        val shownAmount = if (f.amount.isEmpty()) "0" else inputDisplay(f.amount)
        val bigSize = fitSize(shownAmount, 56.sp, 7)
        val cur = foreignCur ?: sheetCur ?: Money.currency
        // Tap the currency sign to type the amount in another currency (chips open underneath).
        // Cash accounts and moves lock it to the accounts' currency: the sign then only says why.
        val canPick = f.fxAllowed(e, d) && !locked
        var curMenu by remember { mutableStateOf(false) }
        val symMod = if (canPick) Modifier.touch48().clip(RoundedCornerShape(10.dp))
            .background(if (foreignCur != null || f.pickCurrency) p.accSoft else p.surface2)
            .combinedClickable(
                onClick = { f.pickCurrency = !f.pickCurrency; f.holdPick = false },
                // Hold: this entry's currency, or the one new entries start in.
                onLongClick = { if (e is Entry.New) curMenu = true }
            ).semanticsLabel(tr("Change currency")).padding(horizontal = 8.dp, vertical = 2.dp)
            else if (locked && lockWhy != null) Modifier.touch48().clip(RoundedCornerShape(10.dp)).tap { vm.showToast(lockWhy) }.padding(horizontal = 4.dp)
            else Modifier
        val symColor = if (canPick && (foreignCur != null || f.pickCurrency)) p.acc else p.muted
        val symText = cur.symbol + if (canPick) (if (f.pickCurrency) " ▴" else " ▾") else ""
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FitLine(shownAmount, num(bigSize, FontWeight.SemiBold, if (f.kind == TxKind.IN) p.moneyIn else p.text), Modifier.alignByBaseline())
            // Always after the amount (also for $ or ¥), so the tappable sign stays in one place.
            Text(symText, style = num((bigSize.value / 2).sp, FontWeight.Medium, symColor), modifier = Modifier.alignByBaseline().then(symMod))
            HoldMenu(curMenu, listOf(
                HoldItem("cash", tr("Currency of this entry")) { f.holdPick = false; f.pickCurrency = true },
                HoldItem("plus", tr("Currency for new entries")) { f.pickCurrency = true; f.holdPick = true }
            )) { curMenu = false }
            if (owedMode) Text(tr("owed"), color = p.muted, fontSize = (bigSize.value * 0.4f).sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.alignByBaseline())
        }
        if (f.sum.isNotEmpty()) Text(sumDisplay(f.sum), color = p.muted, fontSize = 14.sp, textAlign = TextAlign.Center)
        if (hint != null) Text(hint, color = p.muted, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 18.sp)
        if ((e is Entry.SetBalance && !owedMode) || (editTx != null && (editTx.kind == TxKind.ADJ || editTx.kind == TxKind.SAVE))) {
            Gap(6.dp)
            SoftButton(tr("± Plus / minus"), bg = p.surface) { f.amount = Money.press(f.amount, '-') }
        }
    }

    // ---- "Keep at least": the raise counts as saved (28 Dec picks 1A, 4A) ----
    if (keepMore > 0 && keepSource != null) KeepRaiseCard(l, f.keep, keepMore)
    else if (e is Entry.Limit && f.limitMode == LimitMode.KEEP && d.settings.limitMode == LimitMode.KEEP && !d.settings.travelMode && (amt == null || amt == KeepSaving.shown(l)) &&
        KeepSaving.maxAlready(l, keepSource) > 0) KeepAlreadyRow { ui.entry = Entry.KeepSaved }
    if (e is Entry.KeepSaved && keepSource != null) KeepPicks(l, f.keep, amt ?: 0L)

    // ---- correct balance: how the app gets to its number, and what the difference was ----
    if (e is Entry.SetBalance && gap != null) {
        val absGap = kotlin.math.abs(gap)
        val month = l.curMonth
        Card(padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EvenText(tr("In the app"), color = p.muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                val now = l.nativeBalance(e.accountId)
                Text(if (owedMode && now <= 0) tr("%1\$s owed", fm(now)) else (if (now < 0) "−" else "") + fm(now), style = num(14.sp, FontWeight.SemiBold, p.text))
            }
            // Goal money is set aside inside the account, so it is already in this number (never counted twice).
            val inGoals = l.nativeGoalIn(e.accountId)
            if (inGoals > 0) {
                Gap(2.dp)
                EvenText(tr("Includes %1\$s set aside for goals", fm(inGoals)), color = p.muted, fontSize = 12.sp)
            }
            Gap(8.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                EvenText(if (owedMode) tr("Your statement") else tr("Your bank"), color = p.muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                val diffText = when {
                    owedMode && gapSpent -> tr("%1\$s more owed", fm(absGap))
                    owedMode -> tr("%1\$s less owed", fm(absGap))
                    gapSpent -> tr("%1\$s less", fm(absGap))
                    else -> tr("%1\$s more", fm(absGap))
                }
                Text(diffText, style = num(14.sp, FontWeight.SemiBold, if (gapSpent) p.warn else p.pos))
            }
        }
        EvenText(tr("What was the %1\$s difference?", fm(absGap)), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        // What the month looks like with the difference booked as spending.
        val st = l.monthStats(month)
        val leftAfter = remember(d, amt, f.gapCat) {
            Ledger(Ops.correctBalance(d, e.accountId, amt ?: 0L, vm.today, asEntry = true, categoryId = f.gapCat), vm.today).monthStats(month).leftCents
        }
        val entrySub = when {
            !gapSpent -> tr("Counts as money in for %1\$s", monthName(month))
            st.limitCents <= 0 && d.settings.limitMode != LimitMode.KEEP -> tr("Counts as spending in %1\$s", monthName(month))
            leftAfter < 0 -> tr("Counts against %1\$s · %2\$s over budget", monthName(month), fmt.plain(-leftAfter))
            else -> tr("Counts against %1\$s · left to spend drops to %2\$s", monthName(month), fmt.plain(leftAfter))
        }
        var gapPick by remember { mutableStateOf(false) }
        GapChoice(if (gapSpent) tr("Spent it") else tr("Got money"), entrySub, f.gapEntry && !gapNeedsPick) { f.gapEntry = true; f.gapPicked = true }
        if (f.gapEntry && !gapNeedsPick) {
            // Two quick picks (Other, Groceries / Income, Gift), the one picked, then "More…" for every category.
            val quick = (if (gapSpent) listOf("other", "groc") else listOf(MoneyIn.SALARY, "in_gift"))
                .mapNotNull { id -> d.categories.firstOrNull { it.id == id && (if (gapSpent) !it.isIncome else app.simplewallet.core.Cats.canReceive(it)) } }
            val chips = (quick + listOfNotNull(gapCatShown)).distinctBy { it.id }
            androidx.compose.foundation.layout.FlowRow(Modifier.padding(start = 32.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                chips.forEach { c ->
                    val on = c.id == gapCatShown?.id
                    Pill(c.name, on, catIcon(c), if (on) p.cat(c.color) else null) { f.gapCat = c.id }
                }
                Pill(tr("More…"), false) { gapPick = true }
            }
        }
        if (gapPick) {
            val cats = if (gapSpent) app.simplewallet.core.Cats.spent(d, f.gapCat) else app.simplewallet.core.Cats.received(d, f.gapCat)
            val off = if (gapSpent) app.simplewallet.core.Cats.spentOff(d, f.gapCat) else app.simplewallet.core.Cats.receivedOff(d, f.gapCat)
            CategoryPicker(cats, gapCatShown?.id ?: "", off = off, onPick = { id -> f.gapCat = id; f.gapEntry = true; f.gapPicked = true; gapPick = false }, onClose = { gapPick = false })
        }
        GapChoice(tr("Just correct it"), if (gapSpent) tr("A fee or a mistake · not spending") else tr("A mistake · not money in"), !f.gapEntry && !gapNeedsPick) { f.gapEntry = false; f.gapPicked = true }
    }

    // ---- another currency: picked with the currency sign, booked in the main currency ----
    val favs = if (d.settings.multiCurrency) d.settings.currencies else emptySet()
    val acctCurs = listOfNotNull(l.curOf(l.account(f.acct)), if (f.kind == TxKind.MOVE) l.curOf(l.account(f.to)) else null)
    val lastCur = d.settings.lastForeign
    val others = app.simplewallet.core.Currency.ALL.filter { (it.code in favs || it.code in acctCurs || it.code == f.foreign || it.code == lastCur) && it.code != Money.currency.code }
    var allCurs by remember { mutableStateOf(false) }
    var rateOpen by remember { mutableStateOf(false) }
    // "Get live rate" saves the rate: use it here too once it arrives.
    val savedRate = f.foreign?.let { d.settings.rates[it] }
    LaunchedEffect(savedRate) { if (savedRate != null && f.rate.isBlank() && f.bank.isBlank()) { f.rate = rateText(if (f.flip) 1.0 / savedRate else savedRate) } }
    if (f.fxAllowed(e, d)) {
        val main = Money.currency
        val shown = foreignCur ?: main
        fun pickCur(code: String) {
            f.foreign = if (code == main.code) null else code
            f.rate = d.settings.rates[code]?.let { rateText(it) } ?: ""
            f.flip = false; f.bank = ""; f.arrived = ""; f.autoSet = false; f.manual = true
            f.pickCurrency = false
            if (f.holdPick) {
                f.holdPick = false
                vm.update(tr("New entries now start in %1\$s", code)) { it.copy(settings = it.settings.copy(plusStart = PlusStart.FIXED, plusFixed = code)) }
            }
        }
        if (locked && lockWhy != null && f.kind != TxKind.MOVE) Text(lockWhy, color = p.muted, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        if (f.pickCurrency && !locked) {
            if (f.holdPick) EvenText(tr("Pick the currency new entries start in"), color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            val last = lastCur?.takeIf { it != main.code }
            val order = listOf(main) + others.filter { it.code in acctCurs } + others.filter { it.code == last && it.code !in acctCurs } + others.filter { it.code != last && it.code !in acctCurs }
            androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                order.forEach { c -> Pill(curLabel(c), shown.code == c.code) { pickCur(c.code) } }
                Pill(tr("More…"), false) { allCurs = true }
            }
            // Setting the default was hidden behind holding the sign: now it's a line too.
            if (e is Entry.New && !f.holdPick && (d.settings.plusStart != PlusStart.FIXED || d.settings.plusFixed != shown.code)) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TextButtonSmall(tr("Always start in %1\$s", shown.code)) {
                    f.pickCurrency = false
                    vm.update(tr("New entries now start in %1\$s", shown.code)) { it.copy(settings = it.settings.copy(plusStart = PlusStart.FIXED, plusFixed = shown.code)) }
                }
            }
        }
        if (allCurs) CurrencyListDialog(tr("Currency"), setOf(shown.code), multi = false, first = order0(main.code, acctCurs, lastCur, favs),
            onPick = { c -> pickCur(c); allCurs = false }, onClose = { allCurs = false })
        // A fixed default set by holding the sign: a way back to the shown currency.
        if (e is Entry.New && !locked && d.settings.plusStart == PlusStart.FIXED && d.settings.plusFixed != null) {
            val shownCode = d.settings.showIn ?: main.code
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                EvenText(tr("Default: %1\$s", d.settings.plusFixed!!) + " · ", color = p.muted, fontSize = 13.sp)
                Text(tr("Back to shown (%1\$s)", shownCode), color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).tap {
                        vm.update(tr("New entries start in the shown currency again")) { it.copy(settings = it.settings.copy(plusStart = PlusStart.SHOWN)) }
                        if (!f.manual) pickCur(shownCode).also { f.manual = false }
                    }.padding(horizontal = 4.dp, vertical = 6.dp))
            }
        }
        if (typedShown) EvenText(tr("Same as the shown currency · no rate needed"), color = p.muted, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        if (foreignCur != null && !typedShown) {
            val code = foreignCur.code
            // An old rate (Settings › Currency › "Ask when my rate is older than"): + asks once what to do.
            val oldSince = if (e is Entry.New) Ops.oldRateSince(d, code, vm.today) else null
            var oldAsked by remember { mutableStateOf(setOf<String>()) }
            if (oldSince != null && code !in oldAsked && f.bank.isBlank()) {
                val months = java.time.temporal.ChronoUnit.MONTHS.between(oldSince, vm.today).coerceAtLeast(1)
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { oldAsked = oldAsked + code },
                    title = { EvenText(tr("Your %1\$s rate is from %2\$s", foreignCur.symbol, dateText(oldSince, vm.today))) },
                    text = { EvenText(if (months == 1L) tr("That's a month ago. Get today's rate or keep yours?") else tr("That's %1\$s months ago. Get today's rate or keep yours?", months)) },
                    confirmButton = { TextButtonSmall(tr("Get today's"), P.acc) {
                        oldAsked = oldAsked + code
                        vm.updateRatesNow(code) { got -> got?.get(code)?.let { r -> if (f.foreign == code) { f.rate = rateText(if (f.flip) 1.0 / r else r); f.bank = "" } } }
                    } },
                    dismissButton = { TextButtonSmall(tr("Keep mine"), P.muted) {
                        oldAsked = oldAsked + code
                        // Keeping it counts as typing it again today, so + doesn't ask again for a while.
                        d.settings.rates[code]?.let { r -> vm.remember { Ops.setRate(it, code, r, vm.nowText()) } }
                    } },
                    containerColor = P.surface
                )
            }
            val (_, fxNow) = f.convert(e, d)
            val typed = Money.parse(f.amount)
            val hasRate = f.effRate() != null || f.bankCents() != null
            // One line under the amount: what it comes to and the rate. Tap it to change the rate or type what the bank took.
            if (hasRate) {
                val r = fxNow?.rate ?: f.effRate()
                val line = listOfNotNull(
                    if (amt != null && amt != 0L) "≈ " + Money.format(amt) else null,
                    r?.let { Money.withSymbol("1") + " = " + rateText(it) + "\u00A0" + foreignCur.symbol },
                    fxNow?.feeCents?.takeIf { it > 0 }?.let { tr("incl. %1\$s card fee", Money.format(it)) }
                ).joinToString(" · ")
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).tap { rateOpen = !rateOpen }.padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Text(line, color = p.muted, fontSize = 13.sp, textAlign = TextAlign.Center)
                    EvenText("  " + if (rateOpen) tr("done") else tr("change"), color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            if (rateOpen || !hasRate) {
                // The rate as one sentence, "1 € = 162 ¥": tap the number to type; flip and today's rate beside it.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    Text((if (f.flip) Money.withSymbol("1", foreignCur) else Money.withSymbol("1")) + " =", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    InlineNumber(f.rate, { v -> f.rate = v.filter { it.isDigit() || it == ',' || it == '.' }; f.bank = "" }, label = tr("Rate, e.g. 1,08"))
                    Text(if (f.flip) main.symbol else foreignCur.symbol, color = p.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    androidx.compose.foundation.layout.Spacer(Modifier.width(2.dp))
                    // Type the rate the other way round (1 $ = 0,93 €).
                    RoundIcon("⇄", tr("Flip rate"), color = if (f.flip) p.acc else p.text) { f.rate = Money.parseRate(f.rate)?.let { rateText(1.0 / it) } ?: f.rate; f.flip = !f.flip }
                    // One-time: today's rate for this currency, also when live rates are off.
                    RoundIcon("↻", tr("Today's rate"), color = p.acc) {
                        vm.updateRatesNow(code) { got -> got?.get(code)?.let { r -> if (f.foreign == code) { f.rate = rateText(if (f.flip) 1.0 / r else r); f.bank = "" } } }
                    }
                }
                run {
                    val st = d.settings
                    val sameAsSaved = st.rates[code]?.let { r -> f.effRate()?.let { kotlin.math.abs(it - r) < 1e-6 } } == true
                    val src = if (!sameAsSaved) null else st.ratesTyped[code]?.let { tr("typed %1\$s", fetchedText(it).substringBefore(' ')) } ?: st.ratesFetched?.let { tr("fetched %1\$s", fetchedText(it)) }
                    EvenText(listOfNotNull(src, f.rate.takeIf { it.isNotBlank() }?.let { tr("tap %1\$s to change", it) }).joinToString(" · "),
                        color = p.muted, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                if (f.kind != TxKind.ADJ && f.kind != TxKind.SAVE) {
                    val bankLabel = when (f.kind) {
                        TxKind.IN, TxKind.REPAY -> tr("Bank credited")
                        TxKind.MOVE -> if (l.curOf(l.account(f.acct)) == null) tr("Taken from %1\$s", l.account(f.acct)?.name ?: "") else tr("Arrived in %1\$s", l.account(f.to)?.name ?: "")
                        else -> tr("Bank charged")
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        WholeWordText(bankLabel, color = p.muted, fontSize = 13.sp, maxLines = 2, modifier = Modifier.widthIn(max = 120.dp))
                        InputField(f.bank, { v -> f.bank = v.filter { it.isDigit() || it == ',' || it == '.' } }, tr("optional"), numeric = true, modifier = Modifier.weight(1f), bg = p.surface)
                        Text(main.symbol, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    }
                }
                // No rate yet: say so plainly; saving waits until there is one (or the bank amount).
                if (f.effRate() == null && f.bankCents() == null) NoRateNote(vm, code) { f.rateAsk = true }
                if (f.rateAsk) RateDialog(vm, code) { r -> f.rateAsk = false; r?.let { f.rate = rateText(if (f.flip) 1.0 / it else it) } }
                if (f.effRate() != null || f.bankCents() != null) Text(
                    when {
                        f.bankCents() != null && fxNow != null && typed != null -> tr("Rate worked out: %1\$s = %2\$s · booked %3\$s", Money.withSymbol("1"), rateText(fxNow.rate) + "\u00A0" + foreignCur.symbol, Money.format(amt ?: 0))
                        amt != null && amt != 0L -> tr("≈ %1\$s, booked in %2\$s", Money.format(amt), main.code) +
                            (fxNow?.feeCents?.takeIf { it > 0 }?.let { tr(" · incl. %1\$s card fee", Money.format(it)) } ?: "") +
                            (d.settings.ratesFetched?.takeIf { d.settings.rates[code]?.let { r -> f.effRate()?.let { kotlin.math.abs(it - r) < 1e-6 } } == true }?.let { tr(" · rate from %1\$s", fetchedText(it)) } ?: "")
                        else -> tr("Type the rate once: it's remembered for next time.")
                    },
                    color = p.muted, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    // A move from a main-currency account into one kept in another currency: typed in what left, with what arrived.
    val arrCode = if (isNewOrEdit && f.kind == TxKind.MOVE && foreignCur == null && l.curOf(l.account(f.acct)) == null) l.curOf(l.account(f.to)) else null
    if (arrCode != null) {
        val arrCur = app.simplewallet.core.Currency.of(arrCode)
        val toName = l.account(f.to)?.name ?: ""
        val est = Money.parse(f.amount)?.takeIf { it != 0L }?.let { t -> d.settings.rates[arrCode]?.let { r -> Math.round(kotlin.math.abs(t) * r) } }
        var arrOpen by remember { mutableStateOf(false) }
        if (!arrOpen && f.arrived.isBlank() && est != null) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).tap { arrOpen = true }.padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                EvenText(tr("Arrives ≈ %1\$s in %2\$s", Money.format(est, c = arrCur), toName), color = p.muted, fontSize = 13.sp, textAlign = TextAlign.Center)
                EvenText("  " + tr("change"), color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                WholeWordText(tr("Arrived in %1\$s", toName), color = p.muted, fontSize = 13.sp, maxLines = 2, modifier = Modifier.widthIn(max = 120.dp))
                InputField(f.arrived, { v -> f.arrived = v.filter { it.isDigit() || it == ',' || it == '.' } }, est?.let { Money.toInput(it) } ?: tr("optional"), numeric = true, modifier = Modifier.weight(1f), bg = p.surface)
                Text(arrCur.symbol, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
        }
    }

    // Typed in the main currency while amounts are shown in another: the rate to that one, for comparing.
    if (mainTyped && sv != null && svRate != null) {
        var flipView by remember { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            Text(if (!flipView) Money.withSymbol("1") + " = " + Money.withSymbol(rateText(svRate), sv) else Money.withSymbol("1", sv) + " = " + Money.withSymbol(rateText(1.0 / svRate)),
                color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Box(Modifier.semanticsLabel(tr("Flip rate"))) { Pill("⇄", flipView) { flipView = !flipView } }
        }
        EvenText(if (amt != null && amt > 0) tr("Kept as %1\$s (your main currency)", Money.format(amt)) else tr("Kept in %1\$s, your main currency", Money.currency.code),
            color = p.muted, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }

    // Switched to Received with a name already typed: sort it by that name.
    if (e !is Entry.Later && isNewOrEdit && f.kind == TxKind.IN) LaunchedEffect(Unit) { if (f.note.isNotBlank()) guessReceived(d, f, f.note) }

    // ---- what for: the name comes first, with the number pad still open ----
    // A booked bill has its category line too (25 Dec pick 26A).
    val billCat = editTx?.kind == TxKind.BILL && f.kind == TxKind.BILL
    val catShown = isNewOrEdit && (f.kind == TxKind.OUT || billCat)
    // Nothing matched (or nothing typed yet): the entry goes to Other until a category is picked.
    val otherId = validCats.firstOrNull { it.id == "other" }?.id ?: validCats.firstOrNull()?.id ?: "other"
    // A move has one note, under the accounts; an old move that carries one in its name still shows it.
    if (isNewOrEdit && (f.kind != TxKind.MOVE || (editTx != null && editTx.title.isNotBlank()))) {
        InputField(
            f.note,
            { v ->
                f.note = v
                if (f.kind == TxKind.IN && isNewOrEdit) guessReceived(d, f, v)
                else if (catShown && !f.catTouched && !billCat) {
                    val g = if (d.settings.recognise) Recognition.guess(v, d.learned, app.simplewallet.core.Cats.guessIds(d, received = false), Recognition.peopleOf(d)) else null
                    f.guess = g
                    f.cat = g?.categoryId ?: otherId
                }
            },
            if (f.kind == TxKind.LEND) tr("Who? e.g. Hans") else if (f.kind == TxKind.MOVE) tr("Note (optional)") else if (f.kind == TxKind.IN) tr("From whom? e.g. Salary, Grandma, eBay") else tr("What for? e.g. Lidl, Amazon"),
            icon = "pencil"
        )
    }
    // ---- one category, guessed from the name; tap it to pick another ----
    val ownMoney = if (e is Entry.New && f.kind == TxKind.OUT && !later && hint0 == null && f.ownNo != f.note.trim()) remember(d, f.note, f.acct) { Typed.own(d, f.note, f.acct, vm.today) } else null
    if (catShown && hint1 != TypedHint.Deposit) {
        val known = if (f.catTouched) null else hintCat(hint1)?.let { id -> validCats.firstOrNull { it.id == id } }
        val c = known ?: validCats.firstOrNull { it.id == f.cat } ?: validCats.firstOrNull { it.id == otherId }
        var pickOpen by remember { mutableStateOf(false) }
        if (c != null) {
            val col = p.cat(c.color)
            val g = f.guess
            val hint = when {
                billCat && d.recurring.any { it.id == editTx?.sourceId } -> tr("For this one, or all from now on")
                f.noBudget && later -> tr("Doesn't count in the budget")
                later -> tr("Counts in the budget once paid")
                f.catTouched || known != null -> null
                // Pick 6A: name the word that decided it.
                g != null && g.categoryId == f.cat -> if (g.learned) tr("Remembered: “%1\$s”", g.word) else if (g.person) tr("Looks like a person") else tr("Guessed from “%1\$s”", g.word)
                f.note.isNotBlank() -> tr("No match · saved as %1\$s", c.name)
                else -> null
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).tap { pickOpen = true }
                    .semanticsLabel(tr("Category: %1\$s, tap to change", c.name))
                    .padding(start = 8.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(col.copy(alpha = if (p.dark) 0.2f else 0.13f)), contentAlignment = Alignment.Center) {
                    LineIcon(if (f.noBudget) "receipt" else catIcon(c), col, 18.dp)
                }
                Column(Modifier.weight(1f)) {
                    Text(if (f.noBudget) tr("No category · a bill") else c.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (hint != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (g != null && g.categoryId == f.cat) LineIcon("sparkle", col, 11.dp)
                        Text(hint, color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Text(tr("Change"), color = p.acc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        // Pick 7A: nothing matched a typed name: your three usual categories as one-tap chips (the tap is learned on save).
        if (c != null && !f.catTouched && hint1 == null && ownMoney == null && f.note.isNotBlank() && f.cat == otherId && (f.guess == null || f.guess?.categoryId != f.cat)) {
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                app.simplewallet.core.Cats.usual(d, vm.today).forEach { u ->
                    Pill(u.name, false, catIcon(u), catColor(d, u) ?: p.cat(u.color)) { f.cat = u.id; f.catTouched = true; f.guess = null }
                }
            }
        }
        if (pickOpen) CategoryPicker(app.simplewallet.core.Cats.spent(d, f.cat), f.cat, off = app.simplewallet.core.Cats.spentOff(d, f.cat), onPick = { id -> f.cat = id; f.catTouched = true; f.noBudget = false; f.guess = null; pickOpen = false }, onClose = { pickOpen = false })
    }

    // ---- received money: one list (Income, Tax back… then the spending categories it can be money back for) ----
    if (isNewOrEdit && f.kind == TxKind.IN) {
        val g = f.guess
        val c = d.categories.firstOrNull { it.id == f.inCat }
        // A refund (money back into a spending category, e.g. "Rückerstattung Zalando"): one chip says so; tap it to pick
        // the spending category it lowers. Income is picked in the list below.
        var refundPick by remember { mutableStateOf(false) }
        var purchasePick by remember { mutableStateOf(false) }
        var inPick by remember { mutableStateOf(false) }
        val linked = f.refundOf?.takeIf { f.refund }?.let { id -> d.txs.firstOrNull { it.id == id && (it.kind == TxKind.OUT || it.kind == TxKind.BILL) } }
        // Linking later works too, e.g. for an imported refund (25 Dec pick 25A).
        val editIn = editTx != null && editTx.kind == TxKind.IN && editTx.sourceId == null && editTx.trade == null
        val back = if ((e is Entry.New || editIn) && linked == null && !purchasePick && (editIn || f.refund || !MoneyIn.countsAsIncome(d, f.inCat))) remember(d, f.note, amt, f.date) { Typed.purchase(l, f.note, amt ?: 0L, f.date) } else null
        if (linked != null) RefundLink(vm.ledger, linked, f, (e as? Entry.Edit)?.txId, fmt, onPick = { purchasePick = true }, onUnlink = { f.refundOf = null })
        // 25 Dec pick 13A: the app suggests the purchase; nothing is linked without a yes.
        else if (back != null) RefundFound(vm, back, amt ?: 0L, fmt, onOther = { purchasePick = true }) { if (editIn) f.linkRefund(vm.ledger, back) else f.fillRefund(vm.ledger, back) }
        // Only when the money isn't income (audit 4 pick 24A): a salary is never a refund.
        else if ((e is Entry.New || editIn) && hint0 == null && !(e is Entry.New && f.payback && !later && f.foreign == null && payer(vm, f) != null) && vm.ledger.refundable().isNotEmpty() && (f.refund || !app.simplewallet.core.MoneyIn.countsAsIncome(d, f.inCat))) {
            // Pick 3A: a refund can start from the purchase it came back for.
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.accSoft).tap { purchasePick = true }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LineIcon("undo", p.acc, 18.dp)
                Text(tr("Refund for a purchase? Pick it"), color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                LineIcon("chevron", p.acc, 16.dp)
            }
        }
        if (purchasePick) PurchasePicker(vm.ledger, fmt, (e as? Entry.Edit)?.txId, onClose = { purchasePick = false }) { t -> if (editIn) f.linkRefund(vm.ledger, t) else f.fillRefund(vm.ledger, t); purchasePick = false }
        if (f.refund && c != null && linked == null && hint1 !is TypedHint.Back) {
            val col = p.cat(c.color)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).tap { inPick = true }
                    .semanticsLabel(tr("Refund · lowers spending in %1\$s", c.name) + ", " + tr("Not income · tap to change"))
                    .padding(start = 8.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(col.copy(alpha = if (p.dark) 0.2f else 0.13f)), contentAlignment = Alignment.Center) {
                    LineIcon("undo", col, 18.dp)
                }
                Column(Modifier.weight(1f)) {
                    Text(tr("Refund · lowers spending in %1\$s", c.name), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(tr("Not income · tap to change"), color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                LineIcon("chevron", p.muted, 16.dp)
            }
        }
        if (refundPick) {
            val backOk = { x: app.simplewallet.core.Category -> app.simplewallet.core.Cats.canReceive(x) && x.id !in MoneyIn.IN_SPENDING }
            CategoryPicker(app.simplewallet.core.Cats.spent(d, f.inCat).filter(backOk), f.inCat, off = app.simplewallet.core.Cats.spentOff(d, f.inCat).filter(backOk),
                onPick = { id -> f.setInCat(d, id); f.inCatTouched = true; f.guess = null; refundPick = false }, onClose = { refundPick = false })
        }
        val hint = when {
            c == null -> null
            // The refund chip above already says it.
            f.refund -> null
            !f.inCatTouched && g != null && g.categoryId == f.inCat -> if (g.word.isBlank()) tr("Guessed from the name") else if (g.learned) tr("Remembered: “%1\$s”", g.word) else tr("Guessed from “%1\$s”", g.word)
            c.isIncome && c.asIncome -> tr("Counts as income")
            else -> tr("Money in, not income")
        }
        // One line like under Spent (25 Dec pick 3A); the refund line above already says it for money back.
        // A name the app doesn't know: four plain choices, remembered for next time (pick 3B).
        val typing = androidx.compose.foundation.layout.WindowInsets.isImeVisible
        val isNew = e is Entry.New && !typing && d.settings.recognise && !f.inCatTouched && g == null && linked == null && back == null && hint0 == null && f.payFrom == null && f.note.isNotBlank() && Ops.owedFor(d, f.note, vm.today) == null
        val cats = MoneyIn.receivedCats(d, f.inCat)
        // Someone who owes you pays (42A: all their items together): only money on top of that needs a category.
        val owes = if (e is Entry.New && f.foreign == null && !later && hint0 == null) payer(vm, f) else null
        val owesAll = owes?.let { payerAll(vm, it) }
        val owesLeft = owes?.let { owesAll?.theirCents ?: l.owedLeft(it) } ?: 0L
        val wholeBack = owes != null && f.payback
        if (isNew) NewNameCard(vm, f, cats, onPurchase = { if (vm.ledger.refundable().isNotEmpty()) purchasePick = true else refundPick = true }, onMore = { inPick = true })
        else if (c != null && !f.refund && hint1 !is TypedHint.Back && !(wholeBack && (amt ?: 0L) <= owesLeft)) {
            val col = p.cat(c.color)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface)
                    .semanticsLabel(tr("Category: %1\$s, tap to change", c.name)).tap { inPick = true }
                    .padding(start = 8.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(col.copy(alpha = if (p.dark) 0.2f else 0.13f)), contentAlignment = Alignment.Center) { LineIcon(catIcon(c), col, 18.dp) }
                Column(Modifier.weight(1f)) {
                    Text(c.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (hint != null) Text(hint, color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(tr("Change"), color = p.acc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        if (inPick) {
            val isIn = { x: app.simplewallet.core.Category -> x.isIncome || x.id in MoneyIn.IN_SPENDING }
            CategoryPicker(cats.filter(isIn), f.inCat, off = app.simplewallet.core.Cats.receivedOff(d, f.inCat), title = tr("Money in"),
                more = cats.filter { !isIn(it) }, moreTitle = tr("Money back · lowers spending"),
                onPick = { id -> f.setInCat(d, id); f.inCatTouched = true; f.guess = null; f.payFrom = null; inPick = false }, onClose = { inPick = false })
        }
        // Into a depot: which stock a dividend came from; a sale opens that stock's Sell sheet so the shares follow (pick 4C).
        val depotAcct = app.simplewallet.core.Stocks.depot(d, f.acct)
        val selling = f.inCat == "in_invest"
        if (e is Entry.New && depotAcct != null && depotAcct.stocks.isNotEmpty() && (selling || f.inCat == app.simplewallet.core.Stocks.DIVIDEND_CAT)) {
            EvenText(if (selling) tr("Which stock did you sell? Its shares follow.") else tr("Which stock? (optional)"), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 2.dp))
            androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                depotAcct.stocks.filter { !selling || it.shares > 0 }.forEach { st ->
                    Pill(if (selling) st.name + " · " + sharesText(st.shares) else st.name, f.stock == st.id, "trend") {
                        if (selling) { val tot = f.amount; ui.entry = null; ui.trade = tradeForm(TradeKind.SELL, depotAcct, st, total = tot) }
                        else f.stock = if (f.stock == st.id) null else st.id
                    }
                }
            }
        }
        // Typed the name of someone who owes you: count it as paid back, so it stops being expected (PROD-103).
        if (owes != null) {
            val got = amt ?: 0L
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).padding(horizontal = 14.dp)) {
                ToggleRow(if (owesAll != null) tr("%1\$s pays back all %2\$s", owesAll.name, owesAll.owes.size) else tr("%1\$s owes you %2\$s · count as paid back", owes.name, Money.format(owesLeft)),
                    if (!f.payback) tr("Booked as money in; %1\$s still owes you", owes.name)
                    else if (got > owesLeft) tr("%1\$s more than owed: that part is money in, see above", Money.format(got - owesLeft))
                    else if (owesAll != null && got in 1 until owesLeft) tr("The oldest first. %1\$s stay open.", Money.format(owesLeft - got))
                    else if (owesAll != null) owesAll.owes.take(4).joinToString(" · ") { o -> listOf(o.note.ifBlank { tr("Lent") }, java.time.format.DateTimeFormatter.ofPattern("LLL", appLocale()).format(o.since).removeSuffix("."), Money.format(l.owedLeft(o))).joinToString(" ") } + (if (owesAll.owes.size > 4) " …" else "")
                    else tr("Closes it in Coming up (part of it if less arrives)"),
                    f.payback, { f.payback = !f.payback })
            }
        }
    }
    // Spent to someone you borrowed from: count it as paying back, so it isn't spending (audit 4 pick 17A).
    if (e is Entry.New && f.kind == TxKind.OUT && f.foreign == null && !later && hint0 == null) {
        val owe = if (f.people.isNotEmpty()) null else Ops.borrowedFor(d, f.note)
        if (owe != null) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).padding(horizontal = 14.dp)) {
            ToggleRow(tr("You owe %1\$s %2\$s · count this as paying back", owe.from, Money.format(owe.planned.amountCents)),
                if (f.payOff) tr("Not spending; lowers or closes it in Coming up") else tr("Booked as spending; you still owe %1\$s", owe.from),
                f.payOff, { f.payOff = !f.payOff })
        }
    }

    if (hint0 != null) TypedCard(vm, f, hint0, amt ?: 0L, fmt)
    // 25 Dec pick 16A: paying the card, cash from the machine or moving to savings isn't spending.
    else if (ownMoney != null) OwnMoneyCard(vm, f, ownMoney)
    // It needs more than is free there: say where the rest comes from (2 Jan pick 2B).
    if (ownMoney == null) remember(d, e, f.kind, f.acct, hintAmt, f.date, f.noDate, f.parts, f.note, f.payOff, f.hintOff, f.people, f.split) { asideAsk(vm, e, f, hintAmt) }?.let { AsideCard(vm, f, it) }

    if (e is Entry.PayCard) PastDay(vm, f.date) { f.date = it }

    // ---- account and day: the same two buttons for every kind (25 Dec pick 2A) ----
    var moreOpen by remember { mutableStateOf(false) }
    if (isNewOrEdit) {
        val usable = d.accounts.filter { !it.archived || it.id == f.acct }.filter { it.kind != AccountKind.DEPOT || f.kind == TxKind.MOVE || f.kind == TxKind.IN }
        val inTo = f.kind == TxKind.IN || f.kind == TxKind.REPAY || (f.kind == TxKind.LEND && f.borrow)
        WhereWhen(vm, if (inTo) tr("To") else tr("From"), usable, f.acct, { f.acct = it },
            if (f.noDate) null else f.date, { f.setDay(it) }, onNoDate = if (plan.can) ({ f.setNoDay() }) else null,
            to = f.to, toAccounts = d.accounts.filter { it.id != f.acct && (!it.archived || it.id == f.to) }, onTo = if (f.kind == TxKind.MOVE) ({ f.to = it }) else null)
        if (later) LaterCard(vm, e, f, plan)
        if (f.kind == TxKind.MOVE) {
            EvenText(tr("Moving money between your accounts never counts as spending."), color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 2.dp))
            // What the move costs (25 Dec pick 24A; at an ATM since pick 8A): spending in Fees & bank, on top or taken off.
            if (canFee(vm, e, f) && !asks) FeeRow(vm, f, atm = atmMove(vm, e, f), cur = foreignCur, sent = amt)
        }
    }

    if (e is Entry.New && f.kind == TxKind.LEND && !f.borrow && !later) BackByRow(vm, f)

    if (isNewOrEdit && f.kind != TxKind.ADJ && f.kind != TxKind.SAVE && f.kind != TxKind.GOAL) EntryExtras(vm, e, f, amt)

    val showRec = e is Entry.New && f.kind == TxKind.IN && !f.refund && hint0 == null
    val recLink: @Composable () -> Unit = {
        EvenText(tr("Comes every month, like a paycheck? Make it recurring →"), color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).tap {
                ui.recurringForm = RecurringForm.new(f.acct, if (f.noDate) vm.today else f.date).copy(
                    income = true, name = f.note.trim(), amount = f.amount, color = REC_COLORS[5], save = f.save, category = MoneyIn.valid(vm.data, f.inCat)
                )
                ui.entry = null
            }.padding(vertical = 8.dp, horizontal = 4.dp))
    }
    if (showRec && !light) recLink()

    // ---- received money: how much goes to savings ----
    val showSplit = e is Entry.New && f.kind == TxKind.IN && !f.refund && !later && hint1 == null
    val splitUi: @Composable () -> Unit = {
        val got = amt ?: 0L
        val targets = Ops.saveTargets(d, f.acct)
        val saveTo = Ops.saveTargetFor(d, f.acct, f.saveTo)
        val saveAmt = (Money.parse(f.save) ?: 0L).coerceIn(0, got)
        if (targets.isNotEmpty()) Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.surface).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EvenText(tr("How much goes to savings?"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (got > 0) {
                val frac = (saveAmt.toFloat() / got).coerceIn(0f, 1f)
                Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(p.surface2)) {
                    if (frac < 1f) Box(Modifier.weight(1f - frac).fillMaxHeight().background(p.acc))
                    if (frac > 0f) Box(Modifier.weight(frac).fillMaxHeight().background(p.pos))
                }
                Row {
                    Column(Modifier.weight(1f)) {
                        EvenText(tr("To spend"), color = p.muted, fontSize = 12.sp)
                        Text(Money.format(got - saveAmt), style = num(18.sp, color = p.acc))
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        EvenText(tr("To savings"), color = p.muted, fontSize = 12.sp)
                        Text(Money.format(saveAmt), style = num(18.sp, color = p.pos))
                    }
                }
            }
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill(tr("None"), saveAmt == 0L) { f.save = "" }
                listOf(10, 25, 50).forEach { pct ->
                    val v = got * pct / 100
                    Pill(app.simplewallet.ui.pct(pct), got > 0 && saveAmt == v && v > 0) { f.save = if (v > 0) Money.toInput(v) else "" }
                }
                val last = d.settings.lastSaveCents
                if (last > 0) Pill(maskAmounts(tr("Last: %1\$s", Money.format(last)), d.settings.hideAmounts), saveAmt == last) { f.save = Money.toInput(last); d.settings.lastSaveTo?.let { f.saveTo = it } }
            }
            InputField(f.save, { f.save = it }, tr("Or type an amount"), numeric = true, bg = p.surface2)
            if (saveAmt > 0) AccountPills(tr("Into"), targets.map { it.id to (if (it.id == f.acct) tr("Savings in %1\$s", it.name) else it.name) }, saveTo) { f.saveTo = it }
        }
    }
    if (showSplit && !light) splitUi()

    // ---- the rest of a new income: in a sheet, so the number pad never has to hide ----
    if (light && (showRec || showSplit)) {
        val saving = (Money.parse(f.save) ?: 0L).coerceIn(0, amt ?: 0L)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).tap { moreOpen = true }.heightIn(min = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            EvenText(tr("More options…"), color = p.acc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            if (showSplit && saving > 0) EvenText("· " + tr("%1\$s to savings", Money.format(saving)), color = p.muted, fontSize = 13.sp)
        }
    }
    if (moreOpen) BottomPanel(tr("More options"), onClose = { moreOpen = false }) {
        if (showSplit) splitUi()
        if (showRec) recLink()
        SoftButton(tr("Done"), Modifier.fillMaxWidth(), bg = p.surface) { moreOpen = false }
    }

    // A cash entry shows its bills; Change (or Pick) fixes them without touching the rest of the entry.
    val billsSide = editTx?.let { app.simplewallet.core.Cash.sideOf(d, it) }
    if (editTx?.bills != null && billsSide != null) {
        var billsOpen by remember(editTx.id) { mutableStateOf(false) }
        val b = editTx.bills
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.surface).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                EvenText(when { b == null -> ""; b.mark == BillsMark.NONE -> tr("No bills yet"); b.mark == BillsMark.GUESS -> tr("Bills (guessed)"); else -> tr("Bills") }, color = p.muted, fontSize = 12.sp)
                if (b != null && b.paid.isNotEmpty()) BillChips(b, billsSide.first, billsSide.second, Modifier.padding(top = 4.dp))
            }
            TextButtonSmall(if (b?.paid?.isNotEmpty() == true) tr("Change") else tr("Pick")) { billsOpen = true }
        }
        if (billsOpen) TxBillsDialog(vm, editTx.id) { billsOpen = false }
    }
    // A planned or expected item: done today, or not needed any more.
    if (item != null) {
        val who = f.kind != TxKind.LEND || f.note.isNotBlank()
        if (asks && amt != null && amt > 0 && who) PaidButton(vm, f.kind == TxKind.IN, (when (f.kind) { TxKind.IN -> "+"; TxKind.MOVE -> ""; else -> "−" }) + Money.format(amt),
            l.account(f.acct)?.name ?: "", if (f.kind == TxKind.IN) tr("Received") else if (f.kind == TxKind.MOVE) tr("Moved") else if (f.kind == TxKind.LEND) tr("Lent") else tr("Paid")) { day ->
            if (f.kind == TxKind.MOVE && f.acct == f.to) { vm.showToast(tr("Pick two different accounts")); return@PaidButton }
            f.setDay(day)
            save(vm, ui, e, f, null, amt)
        }
        DeleteLine(bg = p.surface) {
            val nm = f.note.trim().ifBlank { tr("Entry") }
            vm.ask(tr("Delete %1\$s?", nm), null, tr("Delete")) { vm.delete(tr("%1\$s deleted", nm)) { Later.remove(it, item.id) }; ui.entry = null }
        }
    }
    if (editTx != null) {
        val key = "t:${editTx.id}"
        // Pick 5A: money came back for this purchase: Received opens filled in from it.
        if (editTx.kind == TxKind.OUT && f.kind == TxKind.OUT && refundLeft(vm.ledger, editTx) > 0) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp)).background(p.posSoft).tap { ui.entry = Entry.New(kind = TxKind.IN, refundOf = editTx.id) }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                LineIcon("undo", p.pos, 18.dp)
                WholeWordText(tr("Got money back · add refund"), color = p.pos, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
            }
        }
        // 25 Dec pick 20A: the same thing again, today.
        ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (editTx.kind in listOf(TxKind.OUT, TxKind.IN, TxKind.MOVE, TxKind.LEND, TxKind.BILL) && editTx.trade == null)
                SoftButton("↻  " + tr("Add again today"), Modifier.weight(1f), bg = p.surface, fg = p.acc) { ui.entry = Entry.New(editTx.kind.let { if (it == TxKind.BILL) TxKind.OUT else it }, like = editTx.id) }
            SoftButton(if (key in d.hidden) tr("Unhide") else tr("Hide from lists"), Modifier.weight(1f), bg = p.surface) {
                vm.update(if (key in d.hidden) tr("Showing it again") else tr("Hidden · still counted")) { Ops.toggleHidden(it, key) }
                ui.entry = null
            }
        }
        DeleteLine(bg = p.surface) { askDelete(vm, editTx) { ui.entry = null } }
    }
    }

    // ---- keypad ----
    val imeOpen = androidx.compose.foundation.layout.WindowInsets.isImeVisible
    if (!imeOpen && f.keypad && !light) Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).tap { f.keypad = false }, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(36.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(p.line))
        EvenText(tr("Hide number pad to see all options"), color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
    if (!imeOpen && (!f.keypad && !light)) SoftButton(tr("Show number pad"), Modifier.fillMaxWidth(), bg = p.surface) { f.keypad = true }
    val padGrow = with(androidx.compose.ui.platform.LocalDensity.current) { padExtra.toDp() }
    if (!imeOpen && (f.keypad || light)) BigPad(padHeight() + (if (light) padGrow else 0.dp)) { f.key(it) }

    // ---- save ----
    val ok = when (e) {
        is Entry.SetBalance -> amt != null && !gapNeedsPick
        Entry.Goal -> true
        Entry.Limit -> amt != null && (amt > 0 || (amt == 0L && f.limitMode == LimitMode.KEEP))
        is Entry.Aside, is Entry.PayCard -> amt != null && amt > 0
        Entry.KeepSaved -> amt != null && amt in 1..keepMax
        is Entry.CategoryLimit -> amt != null && amt >= 0
        else -> if (editTx != null && (editTx.kind == TxKind.ADJ || editTx.kind == TxKind.SAVE)) amt != null && amt != 0L else amt != null && amt > 0 &&
            !(f.kind == TxKind.MOVE && f.acct == f.to) &&
            !(f.kind == TxKind.LEND && f.note.isBlank()) &&
            // Split parts that use up the whole payment would be dropped (audit LOGIC-119): Save waits.
            !(f.kind == TxKind.OUT && isNewOrEdit && f.split.mapNotNull { (_, a) -> Money.parse(a)?.takeIf { it > 0 } }.let { ps -> ps.isNotEmpty() && ps.sum() >= amt }) &&
            // Paid for people: everyone has a name, and their parts fit into the payment.
            !(f.kind == TxKind.OUT && f.people.isNotEmpty() && (f.people.any { it.name.isBlank() } || f.shares(amt).sumOf { it.amountCents } > amt))
    }
    // Typed in the shown currency: the button says that amount (the main one goes underneath).
    val typedAbs = Money.parse(f.amount)?.let { kotlin.math.abs(it) }
    fun shownAmt(x: Long): String = if (typedShown && sv != null && typedAbs != null) Money.format(typedAbs, c = sv) else Money.format(x)
    val label = when {
        e is Entry.SetBalance && owedMode -> if (amt == null) tr("Type what you owe") else if (gapNeedsPick) tr("Pick what the difference was") else tr("Set to %1\$s owed", fm(amt))
        e is Entry.SetBalance -> if (amt != null) tr("Set to %1\$s", fm(amt)) else tr("Type the real balance")
        e is Entry.Aside -> if (amt != null && amt > 0) (if (e.takeOut) tr("Release %1\$s", fm(amt)) else tr("Set aside %1\$s", fm(amt))) else tr("Enter an amount")
        e is Entry.KeepSaved -> if (amt == null || amt <= 0) tr("Enter an amount") else if (amt > keepMax) tr("At most %1\$s", Money.format(keepMax)) else tr("Count %1\$s as saved", Money.format(amt))
        keepSaves -> trAs("btn.saveMoney %1\$s", "Save %1\$s").format(Money.format(KeepSaving.plan(l, keepMore, keepSource, null).saved))
        e is Entry.Limit && f.limitMode == LimitMode.KEEP -> if (amt != null && amt >= 0) tr("Keep at least %1\$s", Money.format(amt)) else tr("Enter what you want to keep")
        e is Entry.Limit -> if (amt != null && amt > 0) tr("Spend up to %1\$s a month", Money.format(amt)) else tr("Enter your monthly limit")
        e is Entry.PayCard -> if (amt != null && amt > 0) tr("Pay off %1\$s", Money.format(amt)) else tr("Enter an amount")
        e is Entry.Goal -> if (amt != null && amt > 0) tr("Set goal to %1\$s", Money.format(amt)) else tr("No goal")
        e is Entry.CategoryLimit -> if (amt != null && amt > 0) tr("Set limit to %1\$s", Money.format(amt)) else tr("No limit")
        e is Entry.Edit && amt != null && amt != 0L && !(asks && f.kind == TxKind.LEND && f.note.isBlank()) -> if (f.kind == TxKind.MOVE && f.acct == f.to) tr("Pick two different accounts") else tr("Save changes")
        amt == null && foreignCur != null && (Money.parse(f.amount) ?: 0L) != 0L -> tr("Needs a rate first")
        amt == null || amt <= 0 -> tr("Enter an amount")
        f.kind == TxKind.LEND && f.borrow -> if (f.note.isBlank()) tr("Type who you borrowed from") else tr("Borrow %1\$s", shownAmt(amt))
        f.kind == TxKind.LEND -> if (f.note.isBlank()) tr("Type who you lent it to") else tr("Lend %1\$s", shownAmt(amt))
        f.kind == TxKind.MOVE -> if (f.acct == f.to) tr("Pick two different accounts") else tr("Move %1\$s", shownAmt(amt)) + (feeTyped(vm, e, f)?.takeIf { !asks }?.let { " · " + tr("fee %1\$s", Money.format(it, c = foreignCur ?: Money.currency)) } ?: "")
        f.kind == TxKind.IN && f.refund -> tr("Add refund +%1\$s", shownAmt(amt)) + (validCats.firstOrNull { it.id == f.inCat }?.let { " · " + it.name } ?: "")
        f.kind == TxKind.IN -> tr("Add +%1\$s", shownAmt(amt))
        else -> tr("Add −%1\$s", shownAmt(amt))
    }.let { normal ->
        if (ok && amt != null && partsOn(vm, e, f)) tr("Add") + " · " + instalmentText(amt, f.parts) else
        if (ok && amt != null && hint1 != null) hintLabel(hint1, amt) ?: normal else
        // Planned: the button says what is planned and for when.
        if (!ok || amt == null || !(asks || item != null)) normal
        else {
            val money = (when (f.kind) { TxKind.IN -> "+"; TxKind.OUT -> "−"; else -> "" }) + shownAmt(amt)
            when {
                item != null && asks -> tr("Save changes")
                item != null && !later -> if (f.kind == TxKind.IN) tr("Received %1\$s", money) else tr("Paid %1\$s", money)
                f.noDate -> tr("Plan %1\$s", money)
                else -> tr("Plan %1\$s for %2\$s", money, dateText(f.date, vm.today))
            }
        }
    }
    // The other side of the comparison, small under the button: main currency, or the shown one.
    val approx = when {
        e !is Entry.New || amt == null || amt <= 0 -> null
        typedShown -> "≈ " + Money.format(amt)
        mainTyped && sv != null && svRate != null -> "≈ " + Money.format(Math.round(amt * svRate), c = sv)
        else -> null
    }
    // Correct balance: what saving does with the difference.
    val gapSub: String? = if (e !is Entry.SetBalance || gap == null || gapNeedsPick) null else {
        val signed = (if (gap < 0) "−" else "+") + fm(kotlin.math.abs(gap))
        when {
            !f.gapEntry -> tr("%1\$s just corrected", signed)
            gap < 0 -> tr("%1\$s spent · %2\$s", signed, gapCatShown?.name ?: "")
            else -> tr("%1\$s money in · %2\$s", signed, gapCatShown?.name ?: "")
        }
    }
    // Who or what goes on a small second line, so the button never wraps.
    val labelSub = when {
        e !is Entry.New || amt == null || amt <= 0 -> null
        f.kind == TxKind.LEND && f.borrow -> f.note.trim().takeIf { it.isNotEmpty() }?.let { tr("from %1\$s", it) }
        f.kind == TxKind.LEND -> f.note.trim().takeIf { it.isNotEmpty() }?.let { tr("to %1\$s", it) }
        f.kind == TxKind.OUT && f.people.isNotEmpty() -> if (f.people.any { it.name.isBlank() }) tr("Who? Type a name") else tr("your part %1\$s", Money.format(maxOf(0L, app.simplewallet.core.People.yourPart(amt, f.shares(amt)))))
        f.kind == TxKind.IN && f.payback && f.foreign == null && !later && hint0 == null && payer(vm, f) != null -> payer(vm, f)!!.let { o ->
            val open = payerAll(vm, o)?.theirCents ?: l.owedLeft(o)
            if (amt >= open) tr("%1\$s is even", o.name) else tr("%1\$s still owes %2\$s", o.name, Money.format(open - amt))
        }
        f.kind == TxKind.OUT -> validCats.firstOrNull { it.id == (hintCat(hint1)?.takeIf { !f.catTouched } ?: f.cat) }?.name
        f.kind == TxKind.IN && !f.refund -> d.categories.firstOrNull { it.id == f.inCat }?.name
        // Payday filling only reacts to income: say so when a goal has it.
        f.kind == TxKind.IN && f.refund && d.goals.any { !it.done && it.payCents > 0 } -> tr("No goal filling · only income does that")
        else -> null
    }.let { who -> listOfNotNull(approx, who).joinToString(" · ").ifEmpty { null } }
    // Cash (12 Dec picks): which bills and coins moved, asked right after Add so the count never drifts.
    val billsAsk = if (asks || item != null || amt == null || amt <= 0 || (f.kind == TxKind.LEND && f.borrow)) null else cashBillsAsk(vm, e, f, editTx, amt)
    var asking by remember(e) { mutableStateOf(false) }
    // 25 Dec picks 17B, 18A: typed twice, or a slipped comma. It only says so, saving stays one tap.
    val doubt = if (e is Entry.New && !later && hint1 == null && amt != null && amt > 0) remember(d, f.kind, f.note, amt, f.date) { doubtText(vm, f, amt) } else null
    if (doubt != null) EvenText(doubt, color = p.warn, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    // 25 Dec pick 19A: saves, and the sheet stays open for the next one with the same day and account.
    var again by remember(e) { mutableStateOf(false) }
    val done = { b: CashBills?, was: Boolean ->
        save(vm, ui, e, f, editTx, amt ?: 0, b, asked = was)
        if (again && e is Entry.New && ui.entry == null) ui.entry = Entry.New(f.kind, f.acct, f.to.takeIf { f.kind == TxKind.MOVE }, currency = (f.foreign ?: d.settings.currency).takeIf { f.manual && f.kind == TxKind.OUT },
            later = e.later, day = f.date, noDay = f.noDate, turn = e.turn + 1)
        again = false
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
    if (e is Entry.New) SoftButton(tr("Add another"), Modifier.weight(0.38f), bg = p.surface, fg = if (ok) p.acc else p.muted, height = 56.dp) {
        if (ok) { again = true; if (billsAsk != null) asking = true else done(null, false) } else vm.showToast(label)
    }
    BigButton(label, ok, Modifier.weight(0.62f), sub = if (asks) approx else if (hint1 != null && ok && amt != null && hintLabel(hint1, amt) != null) (if (f.kind == TxKind.IN) "+" else "−") + Money.format(amt) else (gapSub ?: labelSub)) {
        again = false
        if (billsAsk != null) asking = true else done(null, false)
    }
    }
    if (asking && billsAsk != null) {
        val (ca, native, dir) = billsAsk
        val sub = (if (dir > 0) tr("%1\$s into %2\$s", Money.format(native, c = app.simplewallet.core.Cash.currencyOf(ca)), ca.name) else tr("%1\$s from %2\$s", Money.format(native, c = app.simplewallet.core.Cash.currencyOf(ca)), ca.name)) +
            (f.note.trim().takeIf { it.isNotEmpty() }?.let { " · $it" } ?: "")
        CashBillsDialog(ca, native, dir, f.kind, sub, label, editTx?.bills,
            onDone = { b -> asking = false; done(b, true) },
            onSkip = { asking = false; done(if (ca.cashCounted) CashBills(mark = BillsMark.NONE) else null, true) },
            onCount = { asking = false; save(vm, ui, e, f, editTx, amt ?: 0, null, asked = true); ui.accountOpen = ca.id },
            onNever = { asking = false; vm.remember { d0 -> d0.copy(accounts = d0.accounts.map { if (it.id == ca.id) it.copy(neverCount = true) else it }) }; done(null, true) },
            onClose = { asking = false },
            same = if (editTx?.bills != null) null else app.simplewallet.core.Cash.lastSame(vm.data, ca, f.note, native, dir, editTx?.id ?: -1))
    }
}

/**
 * The cash account whose bills an entry about to be saved moves, its amount there and which way (+1 in, -1 out);
 * null when no cash is involved or an edit didn't change the money (its bills stay as they were).
 */
private fun cashBillsAsk(vm: WalletViewModel, e: Entry, f: Form, editTx: Tx?, amt: Long): Triple<app.simplewallet.core.Account, Long, Int>? {
    if (e !is Entry.New && e !is Entry.Edit) return null
    if (f.kind !in listOf(TxKind.OUT, TxKind.IN, TxKind.MOVE, TxKind.LEND, TxKind.REPAY, TxKind.BILL)) return null
    val d = vm.data
    if (editTx != null && editTx.kind == f.kind && editTx.amountCents == amt && editTx.accountId == f.acct && (f.kind != TxKind.MOVE || editTx.toAccountId == f.to)) return null
    val probe = Tx(0, f.kind, amt, "", f.acct, f.date, toAccountId = if (f.kind == TxKind.MOVE) f.to else null)
    val (a, dir) = app.simplewallet.core.Cash.sideOf(d, probe) ?: return null
    if (a.neverCount && !a.cashCounted) return null
    // A fee taken off a move: that much less arrives as cash.
    val off = if (f.feeOff) feeTyped(vm, e, f) ?: 0L else 0L
    // In the cash's own currency: what was typed when the sheet is in it, else converted.
    val code = vm.ledger.curOf(a)
    val offMain = if (off > 0 && f.foreignCur(e, d) != null && f.effRate() != null) Math.round(off / f.effRate()!!) else off
    val native = if (code == null) amt - offMain else f.foreignCur(e, d)?.takeIf { it.code == code }?.let { Money.parse(f.amount)?.minus(off) } ?: vm.ledger.fromMain(amt - offMain, code)
    return if (native > 0) Triple(a, native, dir) else null
}

private fun save(vm: WalletViewModel, ui: Ui, e: Entry, f: Form, editTx: Tx?, amt: Long, bills: CashBills? = null, asked: Boolean = false) {
    val today = vm.today
    if (e is Entry.New && f.kind != vm.data.settings.lastKind) vm.remember { it.copy(settings = it.settings.copy(lastKind = f.kind)) }
    val acctName = { d: WalletData, id: String -> d.accounts.firstOrNull { it.id == id }?.name ?: "" }
    // Amounts of an account kept in another currency are shown in it.
    val acctFm = { id: String, x: Long -> Money.format(x, c = vm.ledger.let { l -> l.curOf(l.account(id)) }?.let { app.simplewallet.core.Currency.of(it) } ?: Money.currency) }
    when (e) {
        is Entry.SetBalance -> {
            // "What was the difference?": spent it / got money books an entry in this month; "Just correct it" doesn't.
            val gap = Ops.balanceGap(vm.data, e.accountId, amt) ?: 0L
            val asEntry = f.gapEntry && gap != 0L && Ops.asksAboutGap(vm.data, e.accountId)
            val set = if (Ops.asksOwed(vm.data, e.accountId)) tr("%1\$s set to %2\$s owed", acctName(vm.data, e.accountId), acctFm(e.accountId, amt))
                else tr("%1\$s set to %2\$s", acctName(vm.data, e.accountId), acctFm(e.accountId, amt))
            val msg = when {
                !asEntry -> set
                gap < 0 -> set + " · " + tr("%1\$s spent", acctFm(e.accountId, -gap))
                else -> set + " · " + tr("%1\$s money in", acctFm(e.accountId, gap))
            }
            // It is the bank's number now, so Home needn't ask for a month (25 Dec pick 60 A).
            vm.update(msg) { app.simplewallet.core.BalanceCheck.matches(Ops.correctBalance(it, e.accountId, amt, today, asEntry, f.gapCat), e.accountId, today) }
        }
        is Entry.Aside -> {
            val (room, saved) = Ops.asideRoom(vm.data, e.accountId)
            val v = if (e.takeOut) -minOf(amt, saved) else minOf(amt, room)
            if (v == 0L) { vm.showToast(if (e.takeOut) tr("Nothing set aside here to release") else tr("No free money to set aside")); return }
            vm.update(if (v > 0) tr("Set aside %1\$s", acctFm(e.accountId, v)) else tr("Released %1\$s", acctFm(e.accountId, -v))) { Ops.putAside(it, e.accountId, v, today) }
        }
        Entry.Limit -> if (f.limitMode == LimitMode.KEEP)
        {
            val l = vm.ledger
            val more = KeepSaving.raise(l, amt)
            val from = f.keep.fromId(l, more)
            if (more > 0 && from != null && f.keep.isOn(l)) {
                val to = f.keep.toId(l); val goal = f.keep.goalOf(l)?.id
                vm.update(keepSavedText(l, f.keep, KeepSaving.plan(l, more, from, goal).saved)) { KeepSaving.saveRaise(it, amt, from, to, goal, today) }
            } else vm.update(tr("Keep at least %1\$s", Money.format(amt))) { it.copy(settings = it.settings.copy(limitMode = LimitMode.KEEP, keepCents = KeepSaving.keepFor(Ledger(it, today), amt))) }
        }
        else vm.update(tr("Spending limit set to %1\$s", Money.format(amt))) { it.copy(settings = it.settings.copy(limitMode = LimitMode.SPEND, monthlyLimitCents = amt)) }
        Entry.KeepSaved -> {
            val l = vm.ledger
            val from = f.keep.fromId(l, amt); val to = f.keep.toId(l); val goal = f.keep.goalOf(l)?.id
            vm.update(keepSavedText(l, f.keep, minOf(amt, KeepSaving.maxAlready(l, from)))) { KeepSaving.saveAlready(it, amt, from, to, goal, today) }
        }
        is Entry.CategoryLimit -> vm.update(if (amt > 0) tr("Limit set to %1\$s", Money.format(amt)) else tr("Limit removed")) { dd ->
            dd.copy(categories = dd.categories.map { if (it.id == e.categoryId) it.copy(limitCents = amt) else it })
        }
        is Entry.PayCard -> vm.update(tr("Paid %1\$s off the card", Money.format(amt))) { Ops.payCard(it, e.cardId, amt, f.date) }
        Entry.Goal -> vm.update(if (amt > 0) tr("Savings goal set to %1\$s", Money.format(amt)) else tr("Savings goal removed")) { it.copy(settings = it.settings.copy(savingsGoalCents = amt)) }
        is Entry.New, is Entry.Edit, is Entry.Later -> {
            val plan = laterPlan(vm, e, f, editTx)
            val fc = f.foreignCur(e, vm.data)
            val fx = f.convert(e, vm.data).second
            // "Last used": a currency picked by hand is where the next entry starts.
            if (e is Entry.New && f.manual) vm.remember { d0 -> d0.copy(settings = d0.settings.copy(lastPicked = fc?.code ?: d0.settings.currency)) }
            // The Favourite chip (pick 14C): starring keeps this name, category and account (and the price, if picked).
            val favName = f.note.trim()
            if (f.kind == TxKind.OUT && favName.isNotEmpty() && (f.favTouched || f.favPrice != null)) vm.remember { d0 ->
                if (f.favOn(d0)) Favs.star(d0, favName, f.cat, f.acct, if (f.favPriceOn(d0) && f.foreign == null) amt else null) else Favs.unstar(d0, favName)
            }
            val title = f.note.trim()
            // A typed rate is remembered; one worked out from the bank amount includes fees, so it isn't.
            if (fc != null && f.bankCents() == null) f.effRate()?.let { r -> vm.remember { d0 ->
                val changed = d0.settings.rates[fc.code]?.let { kotlin.math.abs(it - r) > 1e-9 } != false
                val d1 = if (changed) Ops.setRate(d0, fc.code, r, vm.nowText()) else d0
                d1.copy(settings = d1.settings.copy(lastForeign = if (f.autoSet) d1.settings.lastForeign else fc.code))
            } }
            // The choice "Ask me" / "Book it by itself" is remembered for the next entry with a later day.
            if (plan.later) f.auto?.let { a -> if (a != vm.data.settings.laterAuto) vm.remember { it.copy(settings = it.settings.copy(laterAuto = a)) } }
            if (plan.asks || (e is Entry.Later && !plan.later)) {
                saveLater(vm, e, f, editTx, amt, title, fx, done = !plan.asks)
                ui.entry = null
                return
            }
            // Planned until now, books itself on its day from here on: the item goes, the entry comes.
            val gone = { d0: WalletData -> if (e is Entry.Later) Later.remove(d0, e.id) else d0 }
            when {
                e is Entry.New && f.kind == TxKind.LEND && f.borrow ->
                    vm.update(tr("Borrowed %1\$s from %2\$s · paying it back is under Coming up", Money.format(amt), title)) { Ops.withExtras(it, Ops.borrow(it, title, tr("Pay back %1\$s", title), amt, f.acct, f.date), f.extras()) }
                e !is Entry.Edit && f.kind == TxKind.LEND ->
                    vm.update(tr("Lent %1\$s to %2\$s · added to money owed to you", Money.format(amt), title)) { Ops.withExtras(it, Ops.lend(gone(it), title, amt, f.acct, f.date, fx, bills, back = f.depBack?.takeIf { x -> x.isAfter(f.date) }), f.extras()) }
                e is Entry.Edit && editTx == null -> Unit // it was removed meanwhile (e.g. by Undo): nothing to save
                editTx != null -> vm.update(trAs("toast.saved", "Saved")) { d0 ->
                    var d1 = d0
                    // A lend keeps "Lent to <name>" (stored in English, shown translated); an unchanged app-made name stays as stored.
                    val storedTitle = when {
                        f.kind == TxKind.LEND -> Ops.lendTitle(d0, editTx.sourceId, lentName(title))
                        title == sysTitle(editTx.title) -> editTx.title
                        else -> title
                    }
                    val changed = editTx.copy(
                        kind = f.kind, amountCents = amt, title = storedTitle, accountId = f.acct, date = f.date, fx = fx,
                        categoryId = when (f.kind) { TxKind.OUT -> f.cat; TxKind.IN -> f.inCat
                            TxKind.BILL -> if (f.noBudget) null else f.cat
                            else -> editTx.categoryId?.takeIf { f.kind == editTx.kind } },
                        toAccountId = if (f.kind == TxKind.MOVE) f.to else null,
                        trade = editTx.trade?.takeIf { f.kind == TxKind.IN && f.acct == editTx.accountId },
                        refundOf = f.refundOf?.takeIf { f.kind == TxKind.IN && f.refund },
                        // Cash: the bills picked again for the new amount; an edit that changed the money without
                        // asking (no cash left in it) drops the old ones.
                        bills = if (asked) bills else if (editTx.kind == f.kind && editTx.amountCents == amt && editTx.accountId == f.acct && (f.kind != TxKind.MOVE || editTx.toAccountId == f.to)) editTx.bills else null,
                        memo = f.memo.trim(), tags = f.tags, photo = f.photo, care = f.care(),
                        noBudget = if (f.kind == TxKind.OUT) f.inBudget == false else false
                    )
                    d1 = Ops.updateTx(d1, changed)
                    // Split later (25 Dec pick 25A): the first category keeps what is left.
                    val parts = f.split.mapNotNull { (c, a) -> Money.parse(a)?.takeIf { it > 0 }?.let { c to it } }
                    // Who pays which part follows the form; no longer spending: nobody owes a part of it.
                    if (editTx.kind == TxKind.OUT && (f.people.isNotEmpty() || editTx.shares.isNotEmpty())) d1 = app.simplewallet.core.People.setShares(d1, changed.id, if (f.kind == TxKind.OUT) f.shares(amt) else emptyList())
                    if (f.kind == TxKind.OUT && fx == null && parts.isNotEmpty()) d1 = app.simplewallet.core.Tags.splitTx(d1, changed.id, parts)
                    // Received money's savings part follows the edit (amount, account, date), or goes when it's no longer income.
                    if (editTx.kind == TxKind.IN) d1 = Ops.followReceivedPart(d1, editTx.id, f.kind == TxKind.IN && !f.refund, amt, f.acct, f.date)
                    // Keep a lend and its "owes you" entry in step.
                    if (editTx.kind == TxKind.LEND && editTx.sourceId != null) {
                        d1 = d1.copy(owed = d1.owed.map { o -> if (o.id == editTx.sourceId && !o.done) o.copy(amountCents = amt, accountId = f.acct, name = lentName(title).ifBlank { o.name }) else o })
                    }
                    if (f.kind == TxKind.OUT && f.note.isNotBlank() && f.catTouched) d1 = Ops.learn(d1, f.note.trim(), f.cat)
                    if (f.kind == TxKind.IN && f.note.isNotBlank() && f.inCatTouched) d1 = Ops.learn(d1, f.note.trim(), f.inCat)
                    d1
                }.also {
                    // Another category on a booked bill (pick 26A): only this one, or the next ones too.
                    val r = vm.data.recurring.firstOrNull { it.id == editTx.sourceId }
                    val c = vm.data.categories.firstOrNull { it.id == f.cat }
                    if (f.kind == TxKind.BILL && !f.noBudget && f.cat != editTx.categoryId && c != null && r != null && r.categoryId != f.cat && !app.simplewallet.core.Life.isOver(r))
                        vm.choose(tr("%1\$s from now on too?", c.name), tr("%1\$s: this payment is in %2\$s now. The next ones can go there by themselves.", r.name, c.name), tr("All from now on"), tr("Only this one"), {}) {
                            vm.update(tr("%1\$s saved", r.name)) { d0 -> d0.copy(recurring = d0.recurring.map { if (it.id == r.id) it.copy(categoryId = c.id) else it }) }
                        }
                }
                else -> {
                    val tx = Tx(
                        0, if (f.kind == TxKind.OUT && f.noBudget && e is Entry.Later) TxKind.BILL else f.kind, amt, title, f.acct, f.date,
                        categoryId = when (f.kind) { TxKind.OUT -> f.cat.takeIf { !(f.noBudget && e is Entry.Later) }; TxKind.IN -> f.inCat; else -> null },
                        toAccountId = if (f.kind == TxKind.MOVE) f.to else null, fx = fx, bills = bills,
                        trade = f.stock?.takeIf { f.kind == TxKind.IN && f.inCat == app.simplewallet.core.Stocks.DIVIDEND_CAT && app.simplewallet.core.Stocks.stock(vm.data, f.acct, it) != null }?.let { app.simplewallet.core.Trade(it) },
                        memo = f.memo.trim(), tags = f.tags, photo = f.photo, care = f.care(),
                        refundOf = f.refundOf?.takeIf { f.kind == TxKind.IN && f.refund },
                        noBudget = f.kind == TxKind.OUT && f.inBudget == false
                    )
                    if (partsOn(vm, e, f)) {
                        val c = vm.data.categories.firstOrNull { it.id == f.cat }
                        val name = title.ifBlank { c?.name ?: tr("Instalments") }
                        vm.update(tr("%1\$s: paid in %2\$s months", name, f.parts)) { d0 ->
                            val d1 = if (title.isNotEmpty() && f.catTouched) Ops.learn(d0, title, f.cat) else d0
                            Ops.withExtras(d0, app.simplewallet.core.Instalments.start(d1, tx, name, f.parts, c?.color ?: REC_COLORS[0], today), tx)
                        }
                        ui.entry = null
                        return
                    }
                    // The line the app showed for the name was left on: booked as that, once (25 Dec picks 10 to 15).
                    val hint = typedHint(vm, e, f, amt)?.takeIf { it.key !in f.hintOff }
                    if (hint != null) { saveHint(vm, f, hint, tx); ui.entry = null; return }
                    val laterNote = if (f.date.isAfter(today)) tr(" · counts on %1\$s", dateText(f.date, today)) else ""
                    val msg = when (f.kind) {
                        TxKind.IN -> tr("Added +%1\$s", Money.format(amt))
                        TxKind.MOVE -> tr("Moved %1\$s", Money.format(amt)) + (feeTyped(vm, e, f)?.let { " · " + tr("fee %1\$s", Money.format(it, c = fc ?: Money.currency)) } ?: "")
                        else -> tr("Added −%1\$s", Money.format(amt)) + (title.takeIf { it.isNotEmpty() }?.let { " · ${it}" } ?: "")
                    } + laterNote
                    val saveTargetOk = f.kind == TxKind.IN && !f.refund && e is Entry.New
                    val saveAmt = if (saveTargetOk) (Money.parse(f.save) ?: 0L).coerceIn(0, amt) else 0L
                    val d00 = vm.data
                    // Exactly the target the sheet highlights.
                    val saveTo = if (saveAmt > 0) Ops.saveTargetFor(d00, f.acct, f.saveTo) else null
                    // Money from someone who owes you closes (or partly pays) that item.
                    val payback = if (f.kind == TxKind.IN && e is Entry.New && f.payback && fx == null && !f.date.isAfter(today)) payer(vm, f) else null
                    fun received(d0: app.simplewallet.core.WalletData, save: Long, to: String?) =
                        if (payback != null && payerAll(vm, payback) != null) app.simplewallet.core.People.paidBack(d0, payback.name, tx, save, to) else if (payback != null) Ops.receivePayback(d0, payback.id, tx, save, to) else Ops.receive(d0, tx, save, to)
                    // A category corrected by hand is remembered for the name, also when a part goes to savings.
                    fun learned(d0: app.simplewallet.core.WalletData) =
                        if (f.kind == TxKind.IN && f.note.isNotBlank() && f.inCatTouched) Ops.learn(d0, f.note.trim(), f.inCat) else d0
                    if (saveAmt > 0 && saveTo != null) {
                        vm.update(tr("Added +%1\$s · %2\$s to savings", Money.format(amt), Money.format(saveAmt)) + if (f.date.isAfter(today)) tr(" · counts on %1\$s", dateText(f.date, today)) else "") { Ops.withExtras(it, learned(received(it, saveAmt, saveTo)), tx) }
                        ui.entry = null
                        return
                    }
                    // Paying back borrowed money (pick 17A): not spending, lowers or closes "Pay back".
                    val payOff = if (f.kind == TxKind.OUT && e is Entry.New && f.payOff && fx == null && !f.date.isAfter(today) && f.split.isEmpty() && f.people.isEmpty()) Ops.borrowedFor(d00, title) else null
                    if (payOff != null) {
                        vm.update(tr("Paid back %1\$s to %2\$s", Money.format(minOf(amt, payOff.planned.amountCents)), payOff.from)) { Ops.withExtras(it, Ops.payBack(it, payOff.planned.id, amt, f.acct, f.date, tx), tx) }
                        ui.entry = null
                        return
                    }
                    // Part of it is set aside there: freed first, so the goal and the account fit together (2 Jan pick 2B).
                    val ask = asideAsk(vm, e, f, amt)
                    val part = ask?.let { f.asidePart(it) }
                    val book = { dd0: WalletData ->
                        val dd = if (ask != null && part != null) app.simplewallet.core.AsidePay.release(dd0, ask, part, minOf(f.date, today)) else dd0
                        val d0 = gone(dd)
                        val parts = f.split.mapNotNull { (c, a) -> Money.parse(a)?.takeIf { it > 0 }?.let { c to it } }
                        var d1 = if (f.kind == TxKind.IN && e !is Entry.Edit) received(d0, 0, null)
                            else if (tx.kind == TxKind.OUT && e !is Entry.Edit && parts.isNotEmpty() && fx == null) app.simplewallet.core.Tags.addSplit(d0, tx, parts)
                            else if (tx.kind == TxKind.OUT && f.people.isNotEmpty() && fx == null && e !is Entry.Edit) app.simplewallet.core.People.pay(d0, tx, f.shares(amt))
                            else feeTyped(vm, e, f)?.let { fee -> app.simplewallet.core.Cash.moveWithFee(d0, tx, fee, f.feeOff, if (atmMove(vm, e, f)) tr("ATM fee") else tr("Transfer fee")) }
                            ?: Ops.addTx(d0, tx).first
                        if (f.kind == TxKind.OUT && f.note.isNotBlank() && f.catTouched) d1 = Ops.learn(d1, f.note.trim(), f.cat)
                        if (f.kind == TxKind.IN && f.note.isNotBlank() && f.inCatTouched) d1 = Ops.learn(d1, f.note.trim(), f.inCat)
                        Ops.withExtras(dd, d1, tx)
                    }
                    // From before a fresh start: the bar stays full but shows less, so the message says why (2 Jan pick 4A).
                    val old = if (f.kind == TxKind.OUT && !f.date.isAfter(today)) app.simplewallet.core.Fresh.lateSpend(d00, book(d00), today) else null
                    vm.update(when {
                        payback != null -> msg + " · " + tr("%1\$s paid back", payback.name)
                        old != null -> tr("From before your fresh start: %1\$s less to spend, now %2\$s", Money.format(old.first), Money.format(old.second))
                        ask != null && part != null -> msg + " · " + tr("%1\$s from %2\$s", Money.format(ask.short), asideName(vm, part.goalId))
                        else -> msg
                    }, change = book)
                    // 25 Dec pick 9A: a subscription typed as spending: one question whether it comes every month.
                    if (e is Entry.New && f.kind == TxKind.OUT && !f.date.isAfter(today)) vm.data.txs.lastOrNull { it.id >= d00.nextId && it.kind == TxKind.OUT }
                        ?.takeIf { Typed.asksRecurring(vm.data, it) }?.let { ui.recAsk = it.id }
                }
            }
        }
    }
    ui.entry = null
}

/** Keypad input as the app shows amounts: "-12277,5" becomes "−12.277,5". */
fun inputDisplay(raw: String): String {
    val neg = raw.startsWith("-") || raw.startsWith("−")
    val body = raw.removePrefix("-").removePrefix("−")
    val whole = body.substringBefore(',')
    val c = Money.currency
    val dec = if (body.contains(',')) c.decimal + body.substringAfter(',') else ""
    val grouped = whole.reversed().chunked(3).joinToString(if (c.group == ' ') "\u00A0" else c.group.toString()).reversed()
    return (if (neg) "−" else "") + grouped + dec
}

/** Quick currencies first in the full list: main, the accounts' own, last used, favourites. */
private fun order0(main: String, acct: List<String>, last: String?, favs: Set<String>): List<String> =
    (listOf(main) + acct + listOfNotNull(last) + favs.sorted()).distinct()

/** A sheet that slides up from the bottom over the + sheet; tap outside to close. */
@Composable
internal fun BottomPanel(title: String, onClose: () -> Unit, /** The pencil on top. */ onEdit: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val p = P
    // Wide screens: over the + panel on the right, as wide as it.
    val side = isWideLayout()
    SheetDialog(onDismissRequest = onClose) {
        // Its own buttons stay in it, not in the form underneath.
        androidx.compose.runtime.CompositionLocalProvider(LocalFooterSlot provides null) {
        Box(Modifier.fillMaxSize().clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = onClose)
            .dialogBars(androidx.compose.foundation.layout.WindowInsetsSides.Top + androidx.compose.foundation.layout.WindowInsetsSides.Horizontal).padding(top = 24.dp).sheetArea(side),
            contentAlignment = if (side) Alignment.BottomEnd else Alignment.BottomCenter) {
            Column(
                Modifier.then(if (side) Modifier.sidePanel(tall = false) else Modifier.fillMaxWidth()).pullClose(!side, onClose).clip(sheetShape(side)).background(p.bg)
                    .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { }
                    .dialogBars(androidx.compose.foundation.layout.WindowInsetsSides.Bottom)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(Modifier.width(36.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(p.muted.copy(alpha = 0.35f)).align(Alignment.CenterHorizontally))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EvenText(title, Modifier.weight(1f).padding(horizontal = 4.dp, vertical = 6.dp).semantics { heading() }, color = p.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    if (onEdit != null) { IconButtonBox("pencil", tr("Edit"), onClick = onEdit); Spacer(Modifier.width(8.dp)) }
                    IconButtonBox("close", tr("Close"), onClick = onClose)
                }
                content()
            }
        }
        }
    }
}

/** Correct balance: one answer to "What was the difference?", a full-width choice with a short explanation. */
@Composable
private fun GapChoice(title: String, sub: String, on: Boolean, onClick: () -> Unit) {
    val p = P
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (on) p.accSoft else p.surface)
            .then(if (on) Modifier.border(1.5.dp, p.acc, RoundedCornerShape(14.dp)) else Modifier)
            .semantics(mergeDescendants = true) { selected = on; role = androidx.compose.ui.semantics.Role.RadioButton }
            .tap(onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.padding(top = 1.dp).size(20.dp).clip(androidx.compose.foundation.shape.CircleShape).border(if (on) 6.dp else 2.dp, if (on) p.acc else p.dash, androidx.compose.foundation.shape.CircleShape))
        Column(Modifier.weight(1f)) {
            Text(title, color = if (on) p.acc else p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(sub, color = p.muted, fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
}

/** Every spending category in one sheet; tap one and it closes. */
@Composable
internal fun CategoryPicker(cats: List<app.simplewallet.core.Category>, current: String, off: List<app.simplewallet.core.Category> = emptyList(),
    /** Two groups with their own headings (received money): [title] over the first one, [moreTitle] over [more]. */ title: String? = null, more: List<app.simplewallet.core.Category> = emptyList(), moreTitle: String = "",
    onPick: (String) -> Unit, onClose: () -> Unit) {
    val p = P
    val second = more
    var more by remember { mutableStateOf(false) }
    @Composable fun Grid(list: List<app.simplewallet.core.Category>, faded: Boolean) {
                list.chunked(4).forEach { rowCats ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        rowCats.forEach { c ->
                            val on = c.id == current
                            val col = p.cat(c.color)
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).tap { onPick(c.id) }.padding(vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(Modifier.size(50.dp).then(if (on) Modifier.border(2.dp, col, RoundedCornerShape(17.dp)) else Modifier).padding(3.dp)
                                    .clip(RoundedCornerShape(14.dp)).background(col.copy(alpha = if (faded) 0.08f else if (p.dark) 0.2f else 0.13f)), contentAlignment = Alignment.Center) {
                                    LineIcon(catIcon(c), if (faded) col.copy(alpha = 0.7f) else col, 22.dp)
                                }
                                WholeWordText(c.name, color = if (on) p.text else p.muted, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, minLines = 2, textAlign = TextAlign.Center)
                            }
                        }
                        repeat(4 - rowCats.size) { Box(Modifier.weight(1f)) }
                    }
                }
    }
    BottomPanel(tr("Category"), onClose) {
        if (title != null) Text("↓ $title", color = p.pos, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp))
        Grid(cats, false)
        if (second.isNotEmpty()) {
            Text("↩ $moreTitle", color = p.pos, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp))
            Grid(second, false)
        }
        if (off.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).tap { more = !more }.padding(horizontal = 6.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (more) tr("Show less") else tr("More… (%1\$s off)", off.size.toString()), color = p.acc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                LineIcon(if (more) "up" else "down", p.acc, 16.dp)
            }
            if (more) {
                EvenText(tr("Switched off · picking one uses it just for this"), color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp))
                Grid(off, true)
            }
        }
    }
}

/**
 * The purchase a refund is linked to (14 Dec pick 4B): tap to pick another, × to unlink; then "All of it" or
 * "Part of it", and a hint that the purchase will show the money that came back.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun RefundLink(l: Ledger, t: Tx, f: Form, editing: Long?, fmt: Fmt, onPick: () -> Unit, onUnlink: () -> Unit) {
    val p = P
    val c = l.category(t.categoryId) ?: l.category("other")
    val col = p.cat(c?.color ?: 0xFF64748B)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).tap(onPick)
            .semanticsLabel(tr("Refund for %1\$s", sysTitle(t.title).ifBlank { c?.name ?: "" }) + ", " + tr("tap to pick another purchase"))
            .padding(start = 8.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(col.copy(alpha = if (p.dark) 0.2f else 0.13f)), contentAlignment = Alignment.Center) {
            LineIcon("undo", col, 18.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(tr("Refund for %1\$s", sysTitle(t.title).ifBlank { c?.name ?: "" }), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(shortDate(t.date), "−" + fmt.small(t.amountCents), c?.name).joinToString(" · "), color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        SmallIconButton("close", tr("Not for this purchase")) { onUnlink() }
    }
    val left = refundLeft(l, t, editing)
    val leftText = Money.toInput(left)
    val all = left > 0 && Money.parse(f.amount) == left
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (left > 0) Pill(tr("All of it · %1\$s", fmt.small(left)), all, if (all) "check" else null) { f.amount = leftText }
        Pill(tr("Part of it"), !all) { if (all) f.amount = "" }
    }
    if (left < t.amountCents) EvenText(tr("%1\$s came back already", fmt.small(t.amountCents - left)), color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 2.dp))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(horizontal = 2.dp)) {
        LineIcon("sparkle", p.acc, 11.dp)
        val shown = Money.parse(f.amount)?.takeIf { it > 0 }?.let { it + t.amountCents - left } ?: (t.amountCents - left)
        EvenText(tr("%1\$s in Recent will show “↩ %2\$s back”", sysTitle(t.title).ifBlank { c?.name ?: "" }, fmt.small(shown.coerceAtLeast(0))), color = p.muted, fontSize = 12.sp)
    }
}

/** Pick the purchase money came back for (14 Dec pick 3A): search, then newest first. */
@Composable
private fun PurchasePicker(l: Ledger, fmt: Fmt, editing: Long?, onClose: () -> Unit, onPick: (Tx) -> Unit) {
    val p = P
    var q by remember { mutableStateOf("") }
    BottomPanel(tr("Which purchase came back?"), onClose) {
        InputField(q, { q = it }, tr("Search purchases"), icon = "search")
        val words = q.trim().lowercase().split(" ").filter { it.isNotEmpty() }
        val all = l.refundable()
        val hits = all.filter { t ->
            val hay = (sysTitle(t.title) + " " + (l.category(t.categoryId)?.name ?: "") + " " + Money.toInput(t.amountCents)).lowercase()
            words.all { it in hay }
        }.take(60)
        if (hits.isEmpty()) EvenText(if (all.isEmpty()) tr("No purchases yet.") else tr("No purchase matches."), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp))
        else EvenText(if (words.isEmpty()) tr("Recent purchases") else tr("Found %1\$s", hits.size.toString()), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 4.dp))
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) {
                hits.forEachIndexed { i, t ->
                    if (i > 0) Divider()
                    val c = l.category(t.categoryId) ?: l.category("other")
                    val col = p.cat(c?.color ?: 0xFF64748B)
                    val back = t.amountCents - refundLeft(l, t, editing)
                    Row(Modifier.fillMaxWidth().tap { onPick(t) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Chip(c?.let { catIcon(it) } ?: "grid", col.copy(alpha = if (p.dark) 0.18f else 0.12f), col, 36.dp, 18.dp, 11.dp)
                        Column(Modifier.weight(1f)) {
                            Text(sysTitle(t.title).ifBlank { c?.name ?: tr("Other") }, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(listOfNotNull(c?.name, shortDate(t.date), if (back > 0) tr("%1\$s back", fmt.small(back)) else null).joinToString(" · "), color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text("−" + fmt.small(t.amountCents), style = num(15.sp, FontWeight.SemiBold, p.text), maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

/** A new move from a bank account (in the main currency) into cash: an ATM withdrawal, which may have a fee (pick 8A). */
private fun atmMove(vm: WalletViewModel, e: Entry, f: Form): Boolean {
    if (e !is Entry.New || f.kind != TxKind.MOVE) return false
    val from = vm.data.accounts.firstOrNull { it.id == f.acct } ?: return false
    val to = vm.data.accounts.firstOrNull { it.id == f.to } ?: return false
    return to.kind == AccountKind.CASH && from.kind != AccountKind.CASH && from.kind != AccountKind.DEPOT && vm.ledger.curOf(from) == null
}

/** A new move out of an account that can pay a fee (cash and a depot's cash can't). */
private fun canFee(vm: WalletViewModel, e: Entry, f: Form): Boolean =
    e is Entry.New && f.kind == TxKind.MOVE && f.acct != f.to && vm.data.accounts.firstOrNull { it.id == f.acct }?.let { it.kind != AccountKind.DEPOT && it.kind != AccountKind.CASH } == true

/** The typed fee, in the currency the move is typed in; null when there is none (or it eats up the whole move). */
private fun feeTyped(vm: WalletViewModel, e: Entry, f: Form): Long? =
    if (!f.atmOpen || !canFee(vm, e, f)) null else Money.parse(f.atmFee)?.takeIf { it > 0 && !(f.feeOff && it >= (Money.parse(f.amount) ?: 0L)) }

/** "+ Fee" under the accounts of a move, then one line with the fee and how it counts. */
@Composable
private fun FeeRow(vm: WalletViewModel, f: Form, atm: Boolean, cur: app.simplewallet.core.CurrencyInfo?, sent: Long?) {
    val p = P
    var open by remember { mutableStateOf(false) }
    val c = cur ?: Money.currency
    val fee = Money.parse(f.atmFee)?.takeIf { it > 0 && f.atmOpen }
    if (fee == null) Text(if (atm) tr("+ ATM fee") else tr("+ Fee"), color = p.acc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).tap { open = true }.padding(horizontal = 4.dp, vertical = 8.dp))
    else Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).padding(start = 14.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        // Tap the line: on top or taken off.
        Row(Modifier.weight(1f).heightIn(min = 52.dp).tap { f.feeOff = !f.feeOff }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LineIcon("percent", p.muted, 18.dp)
            Column {
                Row {
                    Text(tr("Fee %1\$s", Money.format(fee, c = c)) + " · ", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(if (f.feeOff) tr("taken off") else tr("on top"), color = p.acc, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                val typed = Money.parse(f.amount) ?: 0L
                val toCur = Ledger(vm.data).let { l -> l.curOf(l.account(f.to)) }
                val name = { id: String -> vm.data.accounts.firstOrNull { it.id == id }?.name ?: "" }
                if (typed > 0 && sent != null) EvenText(
                    if (f.feeOff) (if (toCur == null || toCur == c.code) tr("%1\$s arrive in %2\$s", Money.format((typed - fee).coerceAtLeast(0), c = c), name(f.to)) else tr("Less arrives in %1\$s", name(f.to)))
                    else tr("%1\$s leave %2\$s", Money.format(typed + fee, c = c), name(f.acct)),
                    color = p.muted, fontSize = 12.sp)
            }
        }
        TextButtonSmall(tr("Change")) { open = true }
    }
    if (open) BottomPanel(if (atm) tr("ATM fee") else tr("Fee"), onClose = { open = false }) {
        var typed by remember { mutableStateOf(if (f.atmOpen) f.atmFee else "") }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
            Text(if (typed.isEmpty()) "0" else inputDisplay(PadSum.total(typed)), style = num(40.sp, FontWeight.SemiBold, p.text), modifier = Modifier.alignByBaseline())
            Text(c.symbol, style = num(20.sp, FontWeight.Medium, p.muted), modifier = Modifier.alignByBaseline())
        }
        Segmented(listOf(false to tr("On top"), true to tr("Taken off")), f.feeOff, { f.feeOff = it }, height = 40.dp, fontSize = 14.sp, onSheet = true)
        EvenText(if (f.feeOff) tr("Less arrives. The fee counts as spending in Fees & bank.") else tr("The whole amount arrives. The fee counts as spending in Fees & bank."), color = p.muted, fontSize = 13.sp)
        BigPad(padHeight(), c.cents, c.decimal) { k -> typed = PadSum.press(typed, k); f.atmFee = PadSum.total(typed); f.atmOpen = f.atmFee.isNotEmpty() }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (f.atmOpen) SoftButton(tr("No fee"), Modifier.weight(1f), bg = p.surface) { f.atmFee = ""; f.atmOpen = false; open = false }
            SoftButton(tr("Done"), Modifier.weight(1f), bg = p.acc, fg = p.accInk) { open = false }
        }
    }
}
