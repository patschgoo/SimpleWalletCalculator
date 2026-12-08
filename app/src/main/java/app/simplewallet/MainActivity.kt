package app.simplewallet

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import app.simplewallet.core.Ops
import app.simplewallet.ui.WalletApp
import app.simplewallet.ui.tr

class MainActivity : ComponentActivity() {
    private val vm: WalletViewModel by viewModels()
    private val askNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { WalletApp(vm) }
        handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /** “Mark paid” on a reminder for a planned payment. */
    private fun handle(i: Intent?) {
        val id = i?.getStringExtra(PaymentReminders.EXTRA_PAY_PLANNED) ?: return
        i.removeExtra(PaymentReminders.EXTRA_PAY_PLANNED)
        i.getStringExtra("tag")?.let { PaymentReminders.cancel(this, it) }
        val p = vm.data.planned.firstOrNull { it.id == id && !it.done } ?: return
        vm.update(tr("Marked paid: %1\$s", p.name)) { Ops.payPlanned(it, id, vm.today) }
    }

    override fun onResume() {
        super.onResume()
        vm.refreshDay()
        reminders()
    }

    /** Keeps the daily reminder check in line with Settings; asks once for permission to notify. */
    fun reminders() {
        val on = vm.data.settings.remindOn
        PaymentReminders.schedule(this, on)
        if (on && Build.VERSION.SDK_INT >= 33 && !PaymentReminders.canNotify(this)) {
            val prefs = getSharedPreferences("reminders", MODE_PRIVATE)
            if (!prefs.getBoolean("asked", false)) {
                prefs.edit().putBoolean("asked", true).apply()
                askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    /** Settings turned reminders on: ask again even if asked before (Android decides whether to show it). */
    fun askNotifyNow() {
        PaymentReminders.schedule(this, vm.data.settings.remindOn)
        if (Build.VERSION.SDK_INT >= 33 && !PaymentReminders.canNotify(this)) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
