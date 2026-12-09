package app.simplewallet

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Android calls this when an app was picked in the "Send a backup" share sheet; cancelling doesn't count. */
class BackupSharedReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        ctx.getSharedPreferences("backup", Context.MODE_PRIVATE).edit().putBoolean("shared", true).apply()
    }
}
