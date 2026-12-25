package app.simplewallet.ui

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.BackupLockStore
import app.simplewallet.WalletViewModel
import app.simplewallet.core.BackupLock
import app.simplewallet.core.BackupPreview
import app.simplewallet.core.WalletJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A password box with a show/hide eye. */
@Composable
fun PasswordField(value: String, onChange: (String) -> Unit, placeholder: String) {
    val p = P
    var show by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp)).background(p.bg).padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text(placeholder, color = p.muted, fontSize = 16.sp, maxLines = 1)
            BasicTextField(
                value = value, onValueChange = onChange, singleLine = true,
                textStyle = TextStyle(color = p.text, fontSize = 16.sp, fontFamily = Inter),
                cursorBrush = SolidColor(p.acc),
                visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                modifier = Modifier.fillMaxWidth()
            )
        }
        IconButtonBox("eye", if (show) tr("Hide password") else tr("Show password"), bg = androidx.compose.ui.graphics.Color.Transparent, tint = if (show) p.acc else p.muted) { show = !show }
    }
}

/** Copies a secret: marked sensitive so Android 13+ doesn't show it in the clipboard preview. */
private fun copySecret(ctx: Context, text: String) {
    val cm = ctx.getSystemService(ClipboardManager::class.java) ?: return
    val clip = ClipData.newPlainText("SimpleWallet", text)
    if (Build.VERSION.SDK_INT >= 33) clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    cm.setPrimaryClip(clip)
}

/**
 * Settings › Backup & about: "Lock backups with a password" (13 Dec picks 7A, 8B). One switch for every backup
 * file, the weekly one too. [on] is the lock's state, kept by the page.
 */
@Composable
fun BackupLockCard(vm: WalletViewModel, on: Boolean, onChanged: (Boolean) -> Unit) {
    val p = P
    val ctx = LocalContext.current
    var setup by remember { mutableStateOf(false) }
    var change by remember { mutableStateOf(false) }
    Card(padding = 0.dp) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            ToggleRow(tr("Lock backups with a password"),
                if (on) tr("Every backup file, the weekly ones too, can only be opened with your password or recovery key. Documents are never in it.") else tr("Off: anyone who has a backup file can read everything in it."), on, {
                    if (!on) setup = true
                    else vm.ask(tr("Stop locking backups?"), tr("New backup files can be read by anyone who has them. Files you already made stay locked."), tr("Stop locking"), danger = false) {
                        BackupLockStore.turnOff(ctx); onChanged(false); vm.showToast(tr("Backups are no longer locked"))
                    }
                })
            if (on) {
                Divider()
                NavRow(tr("Change backup password"), sub = tr("For new backup files. Your recovery key stays the same.")) { change = true }
            }
        }
    }
    if (setup) LockSetupDialog(vm, onDone = { ok -> setup = false; if (ok) onChanged(true) })
    if (change) ChangePasswordDialog(vm) { change = false }
}

/** Turning the lock on: password twice, and the recovery key shown once with Copy and Save as file (8B). */
@Composable
internal fun LockSetupDialog(vm: WalletViewModel, onDone: (Boolean) -> Unit) {
    val p = P
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val key = remember { BackupLock.newRecoveryKey() }
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val keyFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            val ok = try { ctx.contentResolver.openOutputStream(uri)?.use { it.write((tr("SimpleWallet recovery key for locked backups:") + "\n" + key + "\n").toByteArray()) } != null } catch (e: Exception) { false }
            if (ok) saved = true
            vm.showToast(if (ok) tr("Recovery key saved") else tr("Couldn't save the file"))
        }
    }
    val good = BackupLock.goodPassword(pw) && pw == pw2
    AlertDialog(
        onDismissRequest = { if (!busy) onDone(false) },
        title = { EvenText(tr("Lock backups with a password")) },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PasswordField(pw, { pw = it }, tr("Password (at least 8 characters)"))
                PasswordField(pw2, { pw2 = it }, tr("Same password again"))
                if (pw2.isNotEmpty() && pw != pw2) EvenText(tr("The two passwords are not the same."), color = p.warn, fontSize = 13.sp)
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.bg).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EvenText(tr("Your recovery key"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    EvenText(tr("Opens your backups if you forget the password. Shown only now: copy it or save it somewhere safe, not only on this phone."), color = p.muted, fontSize = 13.sp, lineHeight = 17.sp)
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(p.surface2).padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text(key, style = num(17.sp, FontWeight.Bold, p.acc))
                    }
                    ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SoftButton(tr("Copy"), Modifier.weight(1f), height = 40.dp) { copySecret(ctx, key); saved = true; vm.showToast(tr("Recovery key copied")) }
                        SoftButton(tr("Save as file"), Modifier.weight(1f), height = 40.dp) { vm.lock.openingOwnScreen(); keyFile.launch("simplewallet-recovery-key.txt") }
                    }
                }
                EvenText(tr("Nobody can open a locked backup without the password or the recovery key, not even us."), color = p.muted, fontSize = 12.sp, lineHeight = 16.sp)
            }
        },
        confirmButton = {
            TextButtonSmall(if (busy) tr("Locking…") else tr("I saved it · Turn on"), if (good && saved && !busy) p.acc else p.muted) {
                if (!good) { vm.showToast(tr("Type the same password twice, at least 8 characters")); return@TextButtonSmall }
                if (!saved) { vm.showToast(tr("Copy or save your recovery key first")); return@TextButtonSmall }
                if (busy) return@TextButtonSmall
                busy = true
                scope.launch {
                    val ok = withContext(Dispatchers.Default) { BackupLockStore.turnOn(ctx.applicationContext, pw, key) }
                    busy = false
                    vm.showToast(if (ok) tr("Backups are locked with your password") else tr("Couldn't turn the lock on"))
                    onDone(ok)
                }
            }
        },
        dismissButton = { TextButtonSmall(tr("Cancel"), p.muted) { if (!busy) onDone(false) } },
        containerColor = p.surface
    )
}

@Composable
private fun ChangePasswordDialog(vm: WalletViewModel, onDone: () -> Unit) {
    val p = P
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val good = BackupLock.goodPassword(pw) && pw == pw2
    AlertDialog(
        onDismissRequest = { if (!busy) onDone() },
        title = { EvenText(tr("Change backup password")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PasswordField(pw, { pw = it }, tr("New password (at least 8 characters)"))
                PasswordField(pw2, { pw2 = it }, tr("Same password again"))
                EvenText(tr("Files you already made still open with the old password. Your recovery key opens all of them."), color = p.muted, fontSize = 13.sp, lineHeight = 17.sp)
            }
        },
        confirmButton = {
            TextButtonSmall(if (busy) tr("Saving…") else tr("Change"), if (good && !busy) p.acc else p.muted) {
                if (!good || busy) return@TextButtonSmall
                busy = true
                scope.launch {
                    val ok = withContext(Dispatchers.Default) { BackupLockStore.changePassword(ctx.applicationContext, pw) }
                    busy = false
                    vm.showToast(if (ok) tr("Backup password changed") else tr("Couldn't change the password"))
                    onDone()
                }
            }
        },
        dismissButton = { TextButtonSmall(tr("Cancel"), p.muted) { if (!busy) onDone() } },
        containerColor = p.surface
    )
}

/** A locked file picked under Restore: asks for the password or the recovery key (9B), then hands on the wallet text. */
@Composable
fun UnlockBackupDialog(locked: String, onOpened: (String) -> Unit, onCancel: () -> Unit) {
    val p = P
    val scope = rememberCoroutineScope()
    var pw by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var wrong by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onCancel() },
        title = { EvenText(tr("This backup is locked")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PasswordField(pw, { pw = it; wrong = false }, tr("Password"))
                EvenText(if (wrong) tr("That password or recovery key doesn't open this file.") else tr("Forgot it? Type your recovery key instead."),
                    color = if (wrong) p.warn else p.muted, fontSize = 13.sp, lineHeight = 17.sp)
            }
        },
        confirmButton = {
            TextButtonSmall(if (busy) tr("Opening…") else tr("Unlock"), if (pw.isNotEmpty() && !busy) p.acc else p.muted) {
                if (pw.isEmpty() || busy) return@TextButtonSmall
                busy = true
                scope.launch {
                    val text = withContext(Dispatchers.Default) { try { BackupLock.open(locked, pw) } catch (e: Exception) { null } }
                    busy = false
                    if (text == null) wrong = true else onOpened(text)
                }
            }
        },
        dismissButton = { TextButtonSmall(tr("Cancel"), p.muted) { if (!busy) onCancel() } },
        containerColor = p.surface
    )
}

/** What a backup holds, before it replaces the app's data (9B): lock, when made, accounts and total, entries and goals. */
@Composable
fun BackupPreviewBox(vm: WalletViewModel, text: String, made: String?, fmt: Fmt) {
    val p = P
    val info = remember(text) {
        try { BackupPreview.of(WalletJson.read(text, vm.today), vm.today) } catch (e: Exception) { null }
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.bg).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        @Composable fun line(icon: String, s: String, c: androidx.compose.ui.graphics.Color = p.text) =
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LineIcon(icon, c, 16.dp); EvenText(s, color = c, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        if (made != null) line("lock", tr("Unlocked with your password"), p.pos)
        made?.let { m -> runCatching { java.time.LocalDateTime.parse(m) }.getOrNull() }?.let { t ->
            line("calendar", tr("Made %1\$s, %2\$s", dateText(t.toLocalDate(), vm.today), app.simplewallet.core.Region.time(t.toLocalTime())))
        }
        if (info != null) {
            line("nav_money", tr("%1\$s accounts · %2\$s", info.accounts, fmt.plain(info.netCents)))
            line("book", tr("%1\$s entries · %2\$s goals", info.entries, info.goals))
        }
        line("shield", tr("Documents: never in backups"), p.muted)
    }
}
