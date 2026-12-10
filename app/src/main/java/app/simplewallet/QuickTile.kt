package app.simplewallet

import android.annotation.SuppressLint
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.simplewallet.core.HomeWidget
import app.simplewallet.core.Ledger
import app.simplewallet.core.Money
import app.simplewallet.core.Rounding
import app.simplewallet.ui.tr
import java.time.LocalDate

/** Quick Settings tile "Log spending": opens the + sheet from anywhere (still behind App lock). */
class QuickTile : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        // The label follows the app language; "412 € left" underneath unless amounts are hidden or the app is locked.
        Thread {
            val today = LocalDate.now()
            val d = try { Widget.readWallet(this, today) } catch (e: Exception) { null }
            val locked = getSharedPreferences("lock", MODE_PRIVATE).let { it.getBoolean("on", false) && it.getString("hash", null) != null }
            val sub = if (d == null || !d.settings.setupDone || locked || d.settings.hideAmounts) null else {
                val i = HomeWidget.info(Ledger(d, today), today)
                if (!i.limitSet || i.over) null else tr("%1\$s left", Money.format(i.leftCents, Rounding.EURO))
            }
            val label = tr("Log spending")
            Handler(Looper.getMainLooper()).post {
                val t = qsTile ?: return@post
                t.label = label
                if (Build.VERSION.SDK_INT >= 29) t.subtitle = sub
                t.state = Tile.STATE_INACTIVE
                t.updateTile()
            }
        }.start()
    }

    // Android 14+ takes a PendingIntent; the Intent version is for older phones.
    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    override fun onClick() {
        super.onClick()
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(QuickAdd.pendingIntent(this, QuickAdd.SPEND))
        else startActivityAndCollapse(QuickAdd.intent(this, QuickAdd.SPEND))
    }
}
