package app.simplewallet

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.simplewallet.core.Cash
import app.simplewallet.core.Money
import app.simplewallet.core.Tx
import app.simplewallet.core.WalletData
import app.simplewallet.ui.billsText
import app.simplewallet.ui.sysTitle
import app.simplewallet.ui.tr
import java.time.LocalDate

/**
 * 13 Dec pick 2B: a cash payment the app booked by itself (recurring, while you were away) gets a note saying which
 * bills it guessed, with Looks right · Change · Later. Looks right and Change open the app (that is where your
 * wallet is changed); Later only closes the note, the entry stays on Home and in Bargeld as "to check".
 */
object BillsNote {
    const val CHANNEL = "bills"
    const val ACTION_OK = "app.simplewallet.BILLS_OK"
    const val ACTION_CHANGE = "app.simplewallet.BILLS_CHANGE"
    const val ACTION_LATER = "app.simplewallet.BILLS_LATER"
    const val EXTRA_TX = "billsTx"

    private fun tag(id: Long) = "bills:$id"

    fun post(ctx: Context, d: WalletData, t: Tx, today: LocalDate) {
        if (!PaymentReminders.canNotify(ctx)) return
        val (a, dir) = Cash.sideOf(d, t) ?: return
        val b = t.bills ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            ctx.getSystemService(NotificationManager::class.java)?.createNotificationChannel(NotificationChannel(CHANNEL, tr("Guessed bills"), NotificationManager.IMPORTANCE_DEFAULT))
        val name = sysTitle(t.title).ifBlank { a.name }
        val hide = d.settings.hideAmounts
        val amt = if (hide) "" else " " + (if (dir > 0) "+" else "−") + Money.format(Cash.nativeAmount(d, t, a), c = Cash.currencyOf(a))
        val title = tr("I guessed the bills: %1\$s", name + amt)
        val body = if (hide) tr("Tap to check them") else billsText(b, a, dir)
        val tag = tag(t.id)
        val code = tag.hashCode()
        fun open(action: String, n: Int) = PendingIntent.getActivity(ctx, code + n,
            Intent(ctx, MainActivity::class.java).setAction(action).setData(android.net.Uri.Builder().scheme("simplewallet").authority(action.substringAfterLast('.').lowercase()).appendPath(tag).build())
                .putExtra(EXTRA_TX, t.id).putExtra(IntentToken.EXTRA, IntentToken.get(ctx)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val later = PendingIntent.getBroadcast(ctx, code + 3,
            Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_LATER).setData(android.net.Uri.Builder().scheme("simplewallet").authority("billslater").appendPath(tag).build()).putExtra(EXTRA_TX, t.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val nb = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title).setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open(ACTION_CHANGE, 0)).setAutoCancel(true)
            .addAction(0, tr("Later"), later)
            .addAction(0, tr("Change"), open(ACTION_CHANGE, 1))
            .addAction(0, tr("Looks right"), open(ACTION_OK, 2))
        if (PaymentReminders.lockOn(ctx)) nb.setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_notify).setContentTitle(tr("I guessed the bills of a cash entry")).setContentText(tr("Unlock to see the amount")).build())
        try { NotificationManagerCompat.from(ctx).notify(tag, 1, nb.build()) } catch (e: SecurityException) { }
    }

    fun cancel(ctx: Context, id: Long) = NotificationManagerCompat.from(ctx).cancel(tag(id), 1)
}
