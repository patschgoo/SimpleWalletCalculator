package app.simplewallet

import android.Manifest
import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import app.simplewallet.core.Ops
import app.simplewallet.ui.WalletApp
import app.simplewallet.ui.tr

class MainActivity : FragmentActivity() {
    private val vm: WalletViewModel by viewModels()
    private val askNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) { vm.lock.ownScreenClosed() }
    /** “Forgot PIN?”: your phone's own screen lock proves it's you; then the app lock is turned off. */
    private val confirmDevice = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK) {
            vm.lock.turnOff()
            applySecure()
            vm.showToast(tr("App lock is off. Turn it on again in Settings › Reminders & lock with a new PIN."))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        applySecure()
        // A camera photo for Documents left behind by a crash; kept while a pending camera result may still need it.
        if (savedInstanceState == null) DocVault.cleanCamera(this)
        vm.lock.onUnlock = { pendingPay?.let { pendingPay = null; payNow(it) } }
        setContent { WalletApp(vm) }
        handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onStart() {
        super.onStart()
        vm.lock.cameBack()
    }

    override fun onStop() {
        super.onStop()
        vm.lock.left()
        // Sharing (pick 12): this phone's latest goes into the shared folder, if one is set.
        try { PartnerFolder.writeOnly(this, vm) } catch (e: Exception) { }
        // The widget follows App lock and Hide amounts changed while the app was open.
        val d = vm.data; val t = vm.today
        Thread { try { Widget.update(applicationContext, d, t) } catch (e: Exception) { } }.start()
    }

    /** Blank preview in the app switcher (and no screenshots) while the app lock is on with that switch. */
    /** Screens showing a document (or its photos) that need FLAG_SECURE whatever the app lock says. */
    var secureHold = 0

    fun applySecure() {
        if (secureHold > 0 || (vm.lock.on && vm.lock.hideRecents)) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    fun canUseBiometric(): Boolean = BiometricManager.from(this).canAuthenticate(BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

    /** Android's own fingerprint/face box; it knows where the sensor is. */
    fun promptBiometric() {
        if (!vm.lock.locked || !canUseBiometric()) return
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { vm.lock.unlock() }
        })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(tr("Unlock SimpleWallet"))
            .setSubtitle(tr("Use your fingerprint"))
            .setNegativeButtonText(tr("Use PIN"))
            .setAllowedAuthenticators(BIOMETRIC_WEAK)
            .build()
        try { prompt.authenticate(info) } catch (e: Exception) { }
    }

    /** Returns false when the phone has no screen lock (the lock screen then explains it). */
    fun forgotPin(): Boolean {
        val km = getSystemService(KeyguardManager::class.java)
        @Suppress("DEPRECATION")
        val i = km?.createConfirmDeviceCredentialIntent(tr("Forgot your PIN?"), tr("Use your phone's screen lock. The app lock is then turned off; nothing is deleted."))
        if (i == null) return false
        confirmDevice.launch(i)
        return true
    }

    /** “Mark paid” on a reminder for a planned payment. */
    private fun handle(i: Intent?) {
        // Shared into the app from another one: it opens once unlocked (Shared).
        if (Shared.take(this, i)) return
        // Widget, app shortcuts, Quick Settings tile, budget notes: the app opens it once unlocked (QuickAdd).
        QuickAdd.take(this, i)
        // A note about guessed bills: Looks right keeps them, Change opens the bills (pick 2B).
        val billsTx = i?.getLongExtra(BillsNote.EXTRA_TX, -1L) ?: -1L
        // Data-changing actions only from this app's own notifications (audit SEC-005, ARC-012).
        val own = IntentToken.ok(this, i)
        if (billsTx >= 0) {
            i?.removeExtra(BillsNote.EXTRA_TX)
            if (!own) return
            BillsNote.cancel(this, billsTx)
            val t = vm.data.txs.firstOrNull { it.id == billsTx && it.bills?.mark == app.simplewallet.core.BillsMark.GUESS }
            if (t != null) {
                // Locked: "Looks right" follows the same rule as Mark paid; otherwise the bills open after unlocking.
                val locked = vm.lock.on && vm.lock.locked && !vm.lock.payUnlocked
                if (i?.action == BillsNote.ACTION_OK && !locked) vm.update(tr("Bills checked")) { app.simplewallet.core.Ops.setBills(it, t.id, t.bills!!.copy(mark = app.simplewallet.core.BillsMark.OK)) }
                else vm.billsChange = t.id
            }
            return
        }
        val id = i?.getStringExtra(PaymentReminders.EXTRA_PAY_PLANNED) ?: return
        i.removeExtra(PaymentReminders.EXTRA_PAY_PLANNED)
        if (!own) return
        i.getStringExtra("tag")?.let { PaymentReminders.cancel(this, it) }
        // Locked: it waits until the app is unlocked, unless Settings allow paying without unlocking.
        if (vm.lock.on && vm.lock.locked && !vm.lock.payUnlocked) { pendingPay = id; return }
        payNow(id)
    }

    private var pendingPay: String? = null

    private fun payNow(id: String) {
        // "Received" and "I've cancelled" carry what they are about in front of the id.
        if (id.startsWith(PaymentReminders.RECEIVED)) { received(id.removePrefix(PaymentReminders.RECEIVED)); return }
        if (id.startsWith(PaymentReminders.CANCELLED)) {
            val r = vm.data.recurring.firstOrNull { it.id == id.removePrefix(PaymentReminders.CANCELLED) } ?: return
            if (app.simplewallet.core.Contracts.status(r, vm.today) != null) vm.update(tr("%1\$s is cancelled · no more reminders", r.name)) { app.simplewallet.core.Contracts.cancelled(it, r.id, vm.today) }
            return
        }
        val p = vm.data.planned.firstOrNull { it.id == id && !it.done } ?: return
        vm.update(tr("Marked paid: %1\$s", p.name)) { Ops.payPlanned(it, id, vm.today) }
    }

    /** "Received" on a reminder (25 Dec pick 40A): books expected money, or money in that asks first, once. */
    private fun received(what: String) {
        val id = what.substringAfter(':')
        if (what.startsWith("owed:")) {
            val o = vm.data.owed.firstOrNull { it.id == id && !it.done } ?: return
            vm.update(tr("%1\$s booked", o.name)) { Ops.settleOwed(it, id, vm.today) }
        } else {
            val r = vm.data.recurring.firstOrNull { it.id == id } ?: return
            // Said yes on Home already, or tapped on an old note: its next one is still ahead, so nothing is booked twice.
            if (r.nextDate.isAfter(vm.today.plusDays(3))) { vm.showToast(tr("%1\$s is booked already", r.name)); return }
            vm.update(tr("%1\$s booked", r.name)) { app.simplewallet.core.AskFirst.arrived(it, id, minOf(vm.today, r.nextDate), vm.today) }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.refreshDay()
        // Sharing (pick 12): the partner's file from the shared folder, if one is set.
        try { PartnerFolder.sync(this, vm, quiet = true) } catch (e: Exception) { }
        // A backup was shared to an app (the share sheet tells us only when one was picked).
        getSharedPreferences("backup", MODE_PRIVATE).let { pr -> if (pr.getBoolean("shared", false)) { pr.edit().putBoolean("shared", false).apply(); vm.markBackedUp() } }
        reminders()
    }

    /** Keeps the daily reminder check in line with Settings; asks once for permission to notify. */
    fun reminders() {
        val on = vm.data.settings.remindOn
        // The daily check also makes the weekly "Back up by itself" file.
        PaymentReminders.schedule(this, on || vm.data.settings.autoBackupOn, vm.data.settings.remindAt)
        StockPrices.schedule(this, app.simplewallet.core.StockQuotes.autoSymbols(vm.data).isNotEmpty())
        // Not during first setup: the question comes once the app is set up.
        if (on && vm.data.settings.setupDone && Build.VERSION.SDK_INT >= 33 && !PaymentReminders.canNotify(this)) {
            val prefs = getSharedPreferences("reminders", MODE_PRIVATE)
            if (!prefs.getBoolean("asked", false)) {
                prefs.edit().putBoolean("asked", true).apply()
                vm.lock.openingOwnScreen()
                askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    /** The "Allow" button: Android's question if it still shows one, else this app's page in Android's settings. */
    fun openNotifySettings() {
        if (Build.VERSION.SDK_INT >= 33 && shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) { askNotifyNow(); return }
        vm.lock.openingOwnScreen()
        runCatching {
            startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName))
        }
    }

    /** Settings turned reminders on: ask again even if asked before (Android decides whether to show it). */
    fun askNotifyNow() {
        PaymentReminders.schedule(this, vm.data.settings.remindOn || vm.data.settings.autoBackupOn, vm.data.settings.remindAt)
        if (Build.VERSION.SDK_INT >= 33 && !PaymentReminders.canNotify(this)) { vm.lock.openingOwnScreen(); askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }
}
