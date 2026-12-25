package app.simplewallet

import android.content.Context
import app.simplewallet.core.NewPhone
import app.simplewallet.core.WalletData
import java.io.File
import java.util.UUID

/** This phone's own mark, kept where no backup and no transfer to a new phone takes it, and what is in use here that doesn't come along ([NewPhone]). */
object PhoneMark {
    fun id(ctx: Context): String {
        val f = File(ctx.noBackupFilesDir, "phone")
        f.takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() }?.let { return it }
        return UUID.randomUUID().toString().also { f.writeText(it) }
    }

    fun has(ctx: Context, d: WalletData): Set<String> = setOfNotNull(
        NewPhone.DOCS.takeIf { DocVault.list(ctx).isNotEmpty() },
        NewPhone.LOCK.takeIf { ctx.getSharedPreferences("lock", Context.MODE_PRIVATE).getBoolean("on", false) },
        NewPhone.BANK.takeIf { d.settings.bankNotifs && BankNotifs.allowed(ctx) },
        NewPhone.WIDGETS.takeIf { try { Widget.anyPlaced(ctx) } catch (e: Exception) { false } },
        NewPhone.FOLDER.takeIf { d.settings.autoBackupOn && AutoBackupFolder.canWrite(ctx, d.settings.autoBackupUri) },
        NewPhone.PARTNER.takeIf { d.share != null && PartnerKeys.get(ctx) != null },
        NewPhone.BACKUPS.takeIf { BackupLockStore.isOn(ctx) }
    )
}
