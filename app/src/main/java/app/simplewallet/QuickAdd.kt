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

    /** What the app opens next time it is shown unlocked. */
    var pending by mutableStateOf<String?>(null)

    fun intent(ctx: Context, action: String, tag: String? = null): Intent =
        Intent(ctx, MainActivity::class.java).setAction("app.simplewallet.QUICK_$action").putExtra(EXTRA, action).putExtra("tag", tag)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    fun pendingIntent(ctx: Context, action: String, tag: String? = null): PendingIntent =
        PendingIntent.getActivity(ctx, (action + (tag ?: "")).hashCode(), intent(ctx, action, tag), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** From MainActivity: remembers the request (and closes the note it came from). */
    fun take(ctx: Context, i: Intent?) {
        val a = i?.getStringExtra(EXTRA) ?: return
        i.removeExtra(EXTRA)
        i.getStringExtra("tag")?.let { PaymentReminders.cancel(ctx, it); i.removeExtra("tag") }
        pending = a
    }

    /** From App.kt, once unlocked: opens the + sheet in the right mode, or Budget. */
    fun open(action: String, ui: Ui, vm: WalletViewModel) {
        // A half-typed entry that came back after Android closed the app is kept, not replaced.
        val draftOpen = (ui.entry as? Entry.New)?.draft == true
        when (action) {
            SPEND -> if (!draftOpen) ui.entry = Entry.New(kind = TxKind.OUT)
            CASH -> if (!draftOpen) ui.entry = Entry.New(kind = TxKind.OUT, accountId = HomeWidget.cashAccountId(vm.data))
            RECEIVED -> if (!draftOpen) ui.entry = Entry.New(kind = TxKind.IN)
            PLUS -> if (!draftOpen) ui.entry = Entry.New(fromPlus = true)
            BUDGET -> ui.go(Tab.BUDGET)
            WARN_OFF -> vm.update(tr("Budget warnings are off")) { it.copy(settings = it.settings.copy(budgetWarnOn = false)) }
        }
    }

    /** After every saved change (off the main thread): the widget follows, and budget warnings are checked. */
    fun saved(ctx: Context, d: WalletData, today: LocalDate) {
        try { Widget.update(ctx, d, today) } catch (e: Exception) { }
        try { BudgetWarnings.check(ctx, d, today) } catch (e: Exception) { }
    }
}
