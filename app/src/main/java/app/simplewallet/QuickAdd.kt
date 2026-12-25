package app.simplewallet

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.simplewallet.core.HomeWidget
import app.simplewallet.core.TxKind
import app.simplewallet.core.WalletData
import app.simplewallet.ui.Entry
import app.simplewallet.ui.Page
import app.simplewallet.ui.Tab
import app.simplewallet.ui.Ui
import app.simplewallet.ui.tr
import java.time.LocalDate

/**
 * Ways in from outside the app: the home-screen widget, app-icon shortcuts, the Quick Settings tile and the
 * buttons on budget warnings. Each opens MainActivity with [EXTRA]; the app opens what was asked for once it
 * is unlocked (App lock still applies).
 */
object QuickAdd {
    const val EXTRA = "quickAdd"
    /** Spent, from the default account. */
    const val SPEND = "spend"
    /** Spent, from the cash account. */
    const val CASH = "cash"
    /** Received money. */
    const val RECEIVED = "received"
    /** The normal + sheet (the widget's +). */
    const val PLUS = "plus"
    /** The Budget tab (the widget's number, "Open Budget" on a warning). */
    const val BUDGET = "budget"
    /** "Turn off" on a budget warning. */
    const val WARN_OFF = "warnOff"
    /** The extra widgets (13 Dec): Home, Money, the currency calculator, Coming up. */
    const val HOME = "home"
    const val MONEY = "money"
    const val CALC = "calc"
    const val COMING = "coming"
    /** A move between accounts (accounts widget). */
    const val MOVE = "move"
    /** The loyalty card used last, at full brightness (app icon › My cards, 25 Dec pick 118 A). */
    const val CARDS = "cards"
    /** That card (cards widget, 118 B). */
    fun card(id: String) = "card:$id"
    /** A goal's sheet (goals widget, Set aside). */
    fun goal(id: String) = "goal:$id"
    /** An entry, opened to edit (recent entries widget). */
    fun edit(id: Long) = "edit:$id"
    /** + on Spent with [cents] typed in [code] (calculator widget ✓; 0 = only the currency). */
    fun log(cents: Long, code: String) = "log:$cents:$code"
    /** + on Spent with a category picked (Quick log widget). */
    fun cat(id: String) = "cat:$id"
    /** Quick log favourite (audit 4 pick 27A): with a price it books at once (Undo), else + opens filled in. */
    fun fav(name: String) = "fav:$name"
    /** An account's sheet (cash widget). */
    fun account(id: String) = "account:$id"
    /** Count my cash of that account (cash widgets, Count). */
    fun count(id: String) = "count:$id"

    /** Exactly the thing a reminder is about (25 Dec pick 40A): "recurring", "planned" or "owed", else an entry. */
    fun item(source: String, id: String) = "item:$source:$id"
    /** A move filled in, for an account that is short (pick 39): in the currency both accounts are kept in. */
    fun fill(from: String, to: String, cents: Long) = "fill:$cents:$from:$to"

    /** What the app opens next time it is shown unlocked. */
    var pending by mutableStateOf<String?>(null)

    fun intent(ctx: Context, action: String, tag: String? = null): Intent =
        Intent(ctx, MainActivity::class.java).setAction("app.simplewallet.QUICK_$action").putExtra(EXTRA, action).putExtra("tag", tag).putExtra(IntentToken.EXTRA, IntentToken.get(ctx))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    fun pendingIntent(ctx: Context, action: String, tag: String? = null): PendingIntent =
        PendingIntent.getActivity(ctx, (action + (tag ?: "")).hashCode(), intent(ctx, action, tag), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** From MainActivity: remembers the request (and closes the note it came from). */
    fun take(ctx: Context, i: Intent?) {
        val a = i?.getStringExtra(EXTRA) ?: return
        i.removeExtra(EXTRA)
        // Turning budget warnings off changes data: only from this app's own notification (audit SEC-005).
        if (a == WARN_OFF && !IntentToken.ok(ctx, i)) return
        i.getStringExtra("tag")?.let { PaymentReminders.cancel(ctx, it); i.removeExtra("tag") }
        // Booking a favourite straight away only from this app's own widget; any other sender just opens + filled in.
        pending = if (a.startsWith("fav:") && IntentToken.ok(ctx, i)) "favbook:" + a.removePrefix("fav:") else a
    }

    /**
     * From App.kt, once unlocked: opens the + sheet in the right mode, or Budget. Something half typed is never thrown
     * away without asking (25 Dec pick 105 A).
     */
    fun open(action: String, ui: Ui, vm: WalletViewModel) {
        val books = action.startsWith("favbook:") && app.simplewallet.core.Favs.book(vm.data, action.removePrefix("favbook:"), vm.today) != null
        // Nothing opens: what is typed stays as it is.
        if (action == WARN_OFF || books) { run(action, ui, vm); return }
        if (!ui.typing()) { ui.closeSheets(); run(action, ui, vm); return }
        val new = action in setOf(SPEND, CASH, RECEIVED, PLUS, MOVE) || listOf("log:", "cat:", "fav", "fill:").any { action.startsWith(it) }
        vm.confirm = WalletViewModel.Confirm(tr("You were still typing"), if (ui.entry != null) ui.form.label().ifBlank { null } else null, tr("Keep typing"), {},
            if (new) tr("Start new") else tr("Discard"), { ui.closeSheets(); run(action, ui, vm) }, safe = true)
    }

    private fun run(action: String, ui: Ui, vm: WalletViewModel) {
        when (action) {
            SPEND -> ui.entry = Entry.New(kind = TxKind.OUT)
            CASH -> ui.entry = Entry.New(kind = TxKind.OUT, accountId = HomeWidget.cashAccountId(vm.data))
            RECEIVED -> ui.entry = Entry.New(kind = TxKind.IN)
            PLUS -> ui.entry = Entry.New(fromPlus = true)
            BUDGET -> ui.go(Tab.BUDGET)
            WARN_OFF -> vm.update(tr("Budget warnings are off")) { it.copy(settings = it.settings.copy(budgetWarnOn = false)) }
            MOVE -> ui.entry = Entry.New(kind = TxKind.MOVE)
            HOME -> ui.go(Tab.HOME)
            MONEY -> ui.go(Tab.MONEY)
            CALC -> { ui.go(Tab.MONEY); ui.openPage(Page.CALC) }
            CARDS -> {
                val last = CardUse.last(vm.getApplication(), vm.data.cards)
                if (last != null) ui.cardShow = last.id
                else { ui.go(Tab.MONEY); vm.showToast(tr("No cards yet. Settings › “Accounts & currency” › “Pay & cards” shows them in Money.")) }
            }
            COMING -> { ui.go(Tab.HOME); ui.openPage(Page.COMING) }
            else -> when {
                action.startsWith("goal:") -> action.removePrefix("goal:").takeIf { id -> vm.data.goals.any { it.id == id } }?.let { ui.goalSheet = it }
                action.startsWith("card:") -> action.removePrefix("card:").takeIf { id -> vm.data.cards.any { it.id == id } }?.let { ui.cardShow = it }
                action.startsWith("edit:") -> action.removePrefix("edit:").toLongOrNull()?.takeIf { id -> vm.data.txs.any { it.id == id } }?.let { ui.entry = Entry.Edit(it) }
                action.startsWith("item:") -> action.split(':', limit = 3).takeIf { it.size == 3 }?.let { (_, source, id) -> openItem(source, id, ui, vm) }
                action.startsWith("fill:") -> action.split(':').takeIf { it.size == 4 }?.let { (_, c, from, to) ->
                    val ids = vm.data.accounts.map { it.id }
                    if (from in ids && to in ids) ui.entry = Entry.New(kind = TxKind.MOVE, accountId = from, toAccountId = to, amountCents = c.toLongOrNull()?.takeIf { it > 0 })
                }
                action.startsWith("log:") -> action.split(':').takeIf { it.size == 3 }?.let { (_, c, code) ->
                    ui.entry = Entry.New(kind = TxKind.OUT, amountCents = c.toLongOrNull()?.takeIf { it > 0 }, currency = code)
                }
                action.startsWith("cat:") -> action.removePrefix("cat:").takeIf { id -> vm.data.categories.any { it.id == id } }?.let { id ->
                    ui.entry = Entry.New(kind = TxKind.OUT, categoryId = id)
                }
                action.startsWith("favbook:") -> action.removePrefix("favbook:").let { n ->
                    val booked = app.simplewallet.core.Favs.book(vm.data, n, vm.today)
                    if (booked == null) ui.entry = Entry.New(kind = TxKind.OUT, fav = n)
                    else vm.update(tr("Logged %1\$s", n + " · " + app.simplewallet.core.Money.format(booked.second.amountCents))) { d ->
                        app.simplewallet.core.Favs.book(d, n, vm.today)?.first ?: d
                    }
                }
                action.startsWith("fav:") -> ui.entry = Entry.New(kind = TxKind.OUT, fav = action.removePrefix("fav:"))
                action.startsWith("count:") -> action.removePrefix("count:").takeIf { id -> vm.data.accounts.any { it.id == id } }?.let { ui.countCash = it; ui.accountOpen = it }
                action.startsWith("account:") -> action.removePrefix("account:").takeIf { id -> vm.data.accounts.any { it.id == id } }?.let { ui.accountOpen = it }
            }
        }
    }

    /** Paid, deleted or booked since the note came: Coming up, where it was, opens instead. */
    private fun openItem(source: String, id: String, ui: Ui, vm: WalletViewModel) {
        val d = vm.data
        when {
            source == "recurring" && d.recurring.any { it.id == id } -> ui.recurringOpen = id
            source == "planned" && d.planned.any { it.id == id && !it.done } -> ui.entry = Entry.Later(id)
            source == "owed" && d.owed.any { it.id == id && !it.done } -> d.owed.first { it.id == id }.let { if (it.lent) ui.itemForm = app.simplewallet.ui.ItemForm.edit(it) else ui.entry = Entry.Later(id) }
            source != "recurring" && source != "planned" && source != "owed" && d.txs.any { it.id == id.toLongOrNull() } -> ui.entry = Entry.Edit(id.toLong())
            else -> { ui.go(Tab.HOME); ui.openPage(Page.COMING) }
        }
    }

    /** After every saved change (off the main thread): the widget follows, and budget warnings are checked. */
    fun saved(ctx: Context, d: WalletData, today: LocalDate) {
        try { Widget.update(ctx, d, today) } catch (e: Exception) { }
        try { BudgetWarnings.check(ctx, d, today) } catch (e: Exception) { }
    }
}
