package app.simplewallet

import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.app.backup.FullBackupDataOutput
import android.content.Context
import android.os.Build
import android.os.ParcelFileDescriptor

/**
 * Android's own backup. A copy to your Google account is only made when you switched it on (Settings › Backup & about);
 * copying straight from phone to phone while setting up a new one always works.
 */
class WalletBackupAgent : BackupAgent() {
    override fun onFullBackup(data: FullBackupDataOutput) {
        val phoneToPhone = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && data.transportFlags and FLAG_DEVICE_TO_DEVICE_TRANSFER != 0
        if (phoneToPhone || GoogleBackup.on(this)) super.onFullBackup(data)
    }

    // Only for the old key/value backups, which the app doesn't use (fullBackupOnly in the manifest).
    override fun onBackup(oldState: ParcelFileDescriptor?, data: BackupDataOutput?, newState: ParcelFileDescriptor?) {}
    override fun onRestore(data: BackupDataInput?, appVersionCode: Int, newState: ParcelFileDescriptor?) {}
}

/** The switch for the copy in the Google account; off unless you turn it on. Kept on this phone only. */
object GoogleBackup {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("app", Context.MODE_PRIVATE)
    fun on(ctx: Context): Boolean = prefs(ctx).getBoolean("googleBackup", false)
    fun set(ctx: Context, on: Boolean) { prefs(ctx).edit().putBoolean("googleBackup", on).apply() }
}
