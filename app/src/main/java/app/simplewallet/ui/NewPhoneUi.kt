package app.simplewallet.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.AutoBackupFolder
import app.simplewallet.BackupLockStore
import app.simplewallet.MainActivity
import app.simplewallet.WalletViewModel
import app.simplewallet.core.NewPhone

/** The eye in the corner of Home, Budget and Money (25 Dec pick 112 A): every amount dots, or back. */
@Composable
internal fun EyeButton(vm: WalletViewModel) {
    IconButtonBox(if (vm.data.settings.hideAmounts) "eyeOff" else "eye", tr("Hide or show amounts"), tint = P.muted) {
        vm.update { it.copy(settings = it.settings.copy(hideAmounts = !it.settings.hideAmounts)) }
    }
}

private class Moves(val name: String, val how: String, val comes: Boolean)

/** Settings › Backup & about › Moving to a new phone (25 Dec pick 115 A): what the backup file brings along and what has to be done again. */
@Composable
internal fun MovePage(vm: WalletViewModel, ui: Ui) {
    val p = P
    val s = vm.data.settings
    val ctx = LocalContext.current
    val list = listOfNotNull(
        Moves(tr("Entries, accounts, settings"), if (s.backupHistory) tr("in the backup file") else tr("without older entries · “Backups include” is not on Everything"), s.backupHistory),
        Moves(tr("Loyalty cards"), tr("in the backup file"), true),
        Moves(tr("Receipt photos"), if (s.backupReceipts) tr("in the backup file") else tr("switched off for backups"), s.backupReceipts),
        Moves(tr("Documents"), tr("photograph them again"), false),
        Moves(tr("App lock"), tr("set a new PIN"), false),
        if (BackupLockStore.isOn(ctx)) Moves(tr("Backup password"), tr("needed to open the file there, then set it again"), false) else null,
        Moves(tr("Bank messages"), tr("allow them again"), false),
        Moves(tr("Widgets"), tr("place them again"), false),
        if (s.autoBackupOn) Moves(tr("Weekly backup"), tr("pick its folder again"), false) else null,
        if (vm.data.share != null) Moves(tr("Partner's phone"), tr("pair again"), false) else null
    )
    SettingsPage(tr("Moving to a new phone"), ui) {
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                list.sortedByDescending { it.comes }.forEachIndexed { i, x ->
                    if (i > 0) Divider()
                    MoveRow(x.name, x.how, x.comes)
                }
            }
        }
        EvenText(tr("Green comes along, orange has to be done again. Make the backup here, put the file on the new phone (cable, Drive, a chat to yourself), and pick “Restore from a backup” there on the first screen."), color = p.muted, fontSize = 13.sp, lineHeight = 18.sp,
            modifier = Modifier.padding(horizontal = 4.dp))
        BigButton(tr("Make the backup now")) { vm.backupNow() }
    }
}

@Composable
private fun MoveRow(name: String, how: String, comes: Boolean, onClick: (() -> Unit)? = null) {
    val p = P
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).then(if (onClick != null) Modifier.tap(onClick) else Modifier).padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Chip(if (comes) "check" else "repeat", if (comes) p.posSoft else p.warnSoft, if (comes) p.pos else p.warn, 36.dp, 18.dp, 11.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            EvenText(name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            EvenText(how, color = p.muted, fontSize = 13.sp)
        }
        if (onClick != null) LineIcon("chevron", p.muted, 16.dp)
    }
}

/** Home on the new phone: what the old one had and this one hasn't yet. A line goes by itself once it is done. */
@Composable
internal fun NewPhoneCard(vm: WalletViewModel, ui: Ui, todo: List<String>) {
    val p = P
    Card {
        EvenText(tr("New phone: still to do"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Gap(4.dp)
        todo.forEachIndexed { i, x ->
            if (i > 0) Divider()
            when (x) {
                NewPhone.DOCS -> MoveRow(tr("Documents"), tr("photograph them again"), false) { ui.go(Tab.MONEY) }
                NewPhone.LOCK -> MoveRow(tr("App lock"), tr("set a new PIN"), false) { ui.openPage(Page.SET_PRIVACY) }
                NewPhone.BANK -> MoveRow(tr("Bank messages"), tr("allow them again"), false) { ui.openSetting("Payments from bank app notifications") }
                NewPhone.WIDGETS -> MoveRow(tr("Widgets"), tr("hold an empty spot on your home screen, then Widgets"), false)
                NewPhone.FOLDER -> MoveRow(tr("Weekly backup"), tr("pick its folder again"), false) { ui.openPage(Page.SET_BACKUP) }
                NewPhone.PARTNER -> MoveRow(tr("Partner's phone"), tr("pair again"), false) { ui.openPage(Page.SET_SHARE) }
            }
        }
        Gap(10.dp)
        SoftButton(tr("Hide this list"), Modifier.fillMaxWidth()) { vm.remember { NewPhone.drop(it, todo) } }
    }
}

/** Home on the new phone, once: backups were locked with a password on the old one (25 Dec pick 116 A). */
@Composable
internal fun BackupsLockedCard(vm: WalletViewModel) {
    val p = P
    var setup by remember { mutableStateOf(false) }
    fun done() = vm.remember { NewPhone.drop(it, listOf(NewPhone.BACKUPS)) }
    Card {
        EvenText(tr("Your backups were locked"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Gap(2.dp)
        EvenText(tr("On this phone they aren't yet. Set the password again?"), color = p.muted, fontSize = 13.sp, lineHeight = 18.sp)
        Gap(12.dp)
        ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(tr("Without lock"), Modifier.weight(1f)) { done() }
            SoftButton(tr("Set password"), Modifier.weight(1f), bg = p.acc, fg = p.accInk) { setup = true }
        }
    }
    if (setup) LockSetupDialog(vm) { ok -> setup = false; if (ok) done() }
}

/** Home: "Back up by itself" can't write its file (25 Dec pick 114 A), since when, why, and the way to repair it. */
@Composable
internal fun BackupFailedCard(vm: WalletViewModel, ui: Ui) {
    val p = P
    val ctx = LocalContext.current
    val s = vm.data.settings
    val st = vm.autoBackup
    val folder = s.autoBackupFolder?.takeIf { it.isNotBlank() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) { vm.useBackupFolder(uri); (ctx as? MainActivity)?.reminders() }
    }
    Card {
        EvenText(tr("Your backup hasn't worked since %1\$s", (st.failedSince ?: st.failedAt)?.let { dateText(it.toLocalDate(), vm.today) } ?: ""), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Gap(2.dp)
        EvenText(when (st.why) {
            AutoBackupFolder.Why.LOCK -> tr("The backup password can't be used on this phone any more. Set it again.")
            AutoBackupFolder.Why.WRITE -> tr("The file couldn't be written. Is the storage full?")
            else -> if (folder != null) tr("The folder “%1\$s” can't be found.", folder) else tr("Its folder can't be found.")
        }, color = p.muted, fontSize = 13.sp, lineHeight = 18.sp)
        Gap(12.dp)
        ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(tr("Later"), Modifier.weight(1f)) { vm.backupFailLater() }
            SoftButton(tr("Fix it"), Modifier.weight(1f), bg = p.acc, fg = p.accInk) {
                when (st.why) {
                    AutoBackupFolder.Why.LOCK -> ui.openPage(Page.SET_BACKUP)
                    AutoBackupFolder.Why.WRITE -> vm.runAutoBackup(showResult = true)
                    else -> { vm.lock.openingOwnScreen(); picker.launch(null) }
                }
            }
        }
    }
}

/** "Delete all data?" with what goes, ticked; safety copies stay unless ticked (25 Dec pick 113 A). */
@Composable
internal fun DeleteAllDialog(vm: WalletViewModel, ui: Ui, onClose: () -> Unit) {
    val p = P
    var what by remember { mutableStateOf(WalletViewModel.Wipe()) }
    var typed by remember { mutableStateOf("") }
    val word = tr("DELETE")
    val ok = typed.trim().equals(word, ignoreCase = true) && what.any
    AlertDialog(
        onDismissRequest = onClose,
        title = { EvenText(tr("Delete all data?")) },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                TickLine(tr("Entries, accounts, goals"), tr("and settings and receipt photos"), what.entries) { what = what.copy(entries = !what.entries) }
                Divider()
                TickLine(tr("Documents and cards"), null, what.vault) { what = what.copy(vault = !what.vault) }
                Divider()
                TickLine(tr("Partner connection, PIN"), if (what.entries && !what.links && vm.data.share != null) tr("The connection ends anyway: it needs your accounts.") else tr("and the backup password"), what.links) { what = what.copy(links = !what.links) }
                Divider()
                TickLine(tr("Safety copies"), if (what.copies) tr("Then nothing in the app can bring your data back.") else tr("stay, so you can get everything back"), what.copies) { what = what.copy(copies = !what.copies) }
                Gap(6.dp)
                EvenText(tr("Backup files you saved elsewhere are never deleted."), color = p.muted, fontSize = 13.sp, lineHeight = 17.sp)
                Gap(10.dp)
                InputField(typed, { typed = it }, tr("Type %1\$s", word), bg = p.bg)
            }
        },
        confirmButton = { TextButtonSmall(tr("Delete"), if (ok) p.warn else p.muted) { if (ok) { onClose(); ui.docs = null; vm.deleteAll(what) } } },
        dismissButton = { TextButtonSmall(tr("Cancel"), p.muted) { onClose() } },
        containerColor = p.surface
    )
}

@Composable
private fun TickLine(title: String, sub: String?, on: Boolean, onTap: () -> Unit) {
    val p = P
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).tap(onTap).semantics(mergeDescendants = true) { role = Role.Checkbox; toggleableState = if (on) ToggleableState.On else ToggleableState.Off }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            EvenText(title, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            if (sub != null) EvenText(sub, color = p.muted, fontSize = 12.sp, lineHeight = 16.sp)
        }
        TickBox(on)
    }
}
