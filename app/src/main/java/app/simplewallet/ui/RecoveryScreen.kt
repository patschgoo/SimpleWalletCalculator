package app.simplewallet.ui

import androidx.compose.foundation.layout.heightIn
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import app.simplewallet.Recovery
import app.simplewallet.WalletViewModel

/**
 * Shown instead of setup when the wallet couldn't be opened: the data is still on the phone, and the newest
 * good safety copy is the first choice. Nothing is saved until one of the choices is picked.
 */
@Composable
fun RecoveryScreen(vm: WalletViewModel, rec: Recovery) {
    val p = P
    val ctx = LocalContext.current
    var freshAsk by remember { mutableStateOf(false) }
    val restore = rememberBackupPicker(vm) { t, _ -> if (!vm.recoverWith(t)) vm.showToast(tr("That file isn't a SimpleWallet backup")) }
    val copy = rec.copy
    // "14:02" for a copy from today, else with its date.
    val copyWhen = copy?.let { c ->
        val time = app.simplewallet.core.Region.time(c.at.toLocalTime())
        if (c.at.toLocalDate() == vm.today) time else dateText(c.at.toLocalDate(), vm.today) + " " + time
    }

    Box(Modifier.fillMaxSize().background(p.bg), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxSize().windowInsetsPadding(WindowInsets.systemBars)
                .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(p.warnSoft), contentAlignment = Alignment.Center) {
                Text("!", color = p.warn, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.padding(horizontal = 6.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                EvenText(tr("Your wallet couldn't be opened"), color = p.text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, lineHeight = 30.sp)
                EvenText(
                    if (rec.skipped > 0) tr("Your data is still on this phone. %1\$s entries in the newest file couldn't be read, maybe after the last update. Pick what to do:", rec.skipped)
                    else tr("Your data is still on this phone. The newest file couldn't be read, maybe after the last update. Pick what to do:"),
                    color = p.muted, fontSize = 14.sp, lineHeight = 20.sp
                )
            }
            if (copy != null && copyWhen != null) RecoveryOption("undo", p.accSoft, p.acc, sub = dayLabel(copy.at.toLocalDate(), vm.today) + " · " +
                tr("%1\$s accounts", copy.accounts) + " · " + tr("%1\$s entries", String.format(appLocale(), "%,d", copy.entries)), highlighted = true,
                title = {
                    Text(buildAnnotatedString {
                        append(tr("Use the copy from %1\$s", copyWhen))
                        append(" ")
                        withStyle(SpanStyle(color = p.acc)) { append(tr("(recommended)")) }
                    }, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }) {
                if (!vm.recoverFromCopy()) vm.showToast(tr("This copy couldn't be read"))
            }
            RecoveryOption("receipt", p.surface2, p.text, title = { RecoveryTitle(tr("Restore a backup file"), p.text) },
                sub = tr("Pick a file you saved or sent earlier"), chevron = true) { restore() }
            if (rec.broken != null) RecoveryOption("share", p.surface2, p.text, title = { RecoveryTitle(tr("Send me the broken file"), p.text) },
                sub = tr("Share it so the problem can be fixed"), chevron = true) {
                val f = vm.brokenForSharing()
                if (f == null) vm.showToast(tr("Couldn't read that file"))
                else {
                    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                    val send = Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    vm.lock.openingOwnScreen()
                    ctx.startActivity(Intent.createChooser(send, tr("Send the broken file")))
                }
            }
            // Only when part of it could be read: carry on without the entries that couldn't.
            if (rec.skipped > 0) RecoveryOption("check", p.surface2, p.text, title = { RecoveryTitle(tr("Open it anyway"), p.text) },
                sub = tr("Without the %1\$s entries that couldn't be read", rec.skipped), chevron = true) { vm.recoverOpenAnyway() }
            RecoveryOption("repeat", p.surface2, p.warn, title = { RecoveryTitle(trAs("recover.fresh", "Start fresh"), p.warn) },
                sub = tr("Asks again before it does anything. The broken file is kept.")) { freshAsk = true }
            if (copyWhen != null) EvenText(tr("Changes after %1\$s may be missing. They are in the broken file, kept under Settings › Backup & about.", copyWhen),
                color = p.muted, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
    if (freshAsk) androidx.compose.material3.AlertDialog(
        onDismissRequest = { freshAsk = false },
        title = { EvenText(tr("Start with an empty wallet?")) },
        text = { EvenText(tr("Setup opens and the app starts empty. The broken file is kept, so it can still be restored later."), color = p.muted, fontSize = 14.sp) },
        confirmButton = { TextButtonSmall(trAs("recover.fresh", "Start fresh"), p.warn) { freshAsk = false; vm.recoverFresh() } },
        dismissButton = { TextButtonSmall(tr("Cancel"), p.muted) { freshAsk = false } },
        containerColor = p.surface
    )
}

@Composable
private fun RecoveryTitle(text: String, color: Color) {
    Text(text, color = color, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
}

/** One choice on the recovery screen: icon, title, a line under it; the recommended one has an accent edge. */
@Composable
private fun RecoveryOption(
    icon: String, iconBg: Color, iconTint: Color, title: @Composable () -> Unit, sub: String,
    highlighted: Boolean = false, chevron: Boolean = false, onClick: () -> Unit
) {
    val p = P
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(p.surface)
            .border(if (highlighted) 2.dp else 1.dp, if (highlighted) p.acc else if (p.dark) p.edge else p.line, shape)
            .tap(onClick).padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Chip(icon, iconBg, iconTint, 38.dp, 20.dp, 12.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            title()
            EvenText(sub, color = p.muted, fontSize = 13.sp)
        }
        if (chevron) LineIcon("chevron", p.muted, 16.dp)
    }
}

/** A save that failed (e.g. phone storage full): stays at the top until a save works. Try again saves now. */
@Composable
fun SaveFailedBanner(vm: WalletViewModel) {
    val p = P
    Row(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(start = 16.dp, end = 16.dp, top = 8.dp)
            .clip(RoundedCornerShape(16.dp)).background(p.warnSoft).padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("⚠", color = p.warn, fontSize = 18.sp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            EvenText(tr("Couldn't save the last change"), color = p.warn, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            EvenText(tr("Phone storage may be full."), color = p.warn, fontSize = 12.sp)
        }
        Box(Modifier.touch48().heightIn(min = 40.dp).clip(RoundedCornerShape(12.dp)).background(p.warn).tap { vm.retrySave() }.padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center) {
            Text(trAs("save.retry", "Try again"), color = inkOn(p.warn), fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}
