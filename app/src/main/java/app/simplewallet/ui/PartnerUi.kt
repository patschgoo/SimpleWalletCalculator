package app.simplewallet.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.PartnerFolder
import app.simplewallet.PartnerKeys
import app.simplewallet.PartnerNearby
import app.simplewallet.PartnerSync
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Partner
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter

/** The partner's name, or "your partner" before it is known. */
internal fun partnerName(vm: WalletViewModel): String = vm.data.share?.partnerName?.ifBlank { null } ?: tr("your partner")

/**
 * Settings › Share with a partner (14 Dec picks 12a C, 12b B, safety 1C 2A 3A 4A): pair once in person (QR code +
 * the same 4 pictures), sync Nearby when both tap Sync now, a shared folder if wanted, then what is shared.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsSharePage(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val d = vm.data
    val ctx = LocalContext.current
    val st = d.share
    val key = remember(st?.me) { PartnerKeys.get(ctx) }
    var myName by remember { mutableStateOf(st?.myName ?: "") }
    var scanned by remember { mutableStateOf<Partner.Pairing?>(null) }
    var syncing by remember { mutableStateOf<PartnerNearby?>(null) }
    var removeAsk by remember { mutableStateOf(false) }

    fun startNearby() {
        if (!PartnerNearby.bluetoothOn(ctx)) {
            vm.showToast(tr("Turn on Bluetooth on both phones"), action = tr("Settings") to { vm.lock.openingOwnScreen(); ctx.startActivity(PartnerNearby.bluetoothSettings()) })
            return
        }
        val s = vm.data.share ?: return
        val out = PartnerSync.outgoing(ctx, vm) ?: return
        var n: PartnerNearby? = null
        n = PartnerNearby(ctx, s.me, s.partnerId, out,
            onIncoming = { bytes -> PartnerSync.incoming(ctx, vm, bytes, quiet = false) != null },
            onDone = { ok, why ->
                if (syncing === n) syncing = null
                if (ok) PartnerFolder.sync(ctx, vm, quiet = true)
                else when (why) {
                    "cancel" -> Unit
                    "key" -> vm.showToast(tr("That phone isn't paired with this one"))
                    "timeout" -> vm.showToast(tr("%1\$s's phone didn't answer. Both phones tap Sync now, close together.", partnerName(vm)))
                    else -> vm.showToast(tr("Sync didn't work. Try again, close together."))
                }
            })
        syncing = n
        n.start()
    }
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res.values.all { it }) startNearby() else vm.showToast(tr("Nearby sync needs the Nearby devices permission"))
    }
    fun syncNow() { if (PartnerNearby.allowed(ctx)) startNearby() else { vm.lock.openingOwnScreen(); perms.launch(PartnerNearby.permissions()) } }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null && app.simplewallet.AutoBackupFolder.keep(ctx, uri)) {
            PartnerKeys.setFolder(ctx, uri.toString())
            vm.showToast(tr("Shared folder: %1\$s", app.simplewallet.AutoBackupFolder.folderName(ctx, uri)))
            PartnerFolder.sync(ctx, vm, quiet = false)
        }
    }
    DisposableEffect(Unit) { onDispose { syncing?.stop() } }

    SettingsPage(tr("Share with a partner"), ui) {
        if (st == null || key == null) {
            // ---- not paired: pair once, in person ----
            SpacedCard {
                EvenText(tr("Share some accounts and a budget with one other phone, e.g. your partner's. Pair once, side by side: one phone shows a QR code, the other scans it."),
                    color = p.text, fontSize = 14.sp)
                InputField(myName, { myName = it.take(30) }, tr("Your name, e.g. Paul"), icon = "user")
                BigButton(tr("Show my QR code"), enabled = myName.isNotBlank()) {
                    val k = Partner.newKey()
                    PartnerKeys.save(ctx, k)
                    vm.remember { Partner.start(Partner.remove(it), myName) }
                }
                SoftButton(tr("Scan the other phone's code"), Modifier.fillMaxWidth(), bg = p.accSoft, fg = p.acc) {
                    if (myName.isBlank()) { vm.showToast(tr("Type your name first")); return@SoftButton }
                    try {
                        vm.lock.openingOwnScreen()
                        com.google.mlkit.vision.codescanner.GmsBarcodeScanning.getClient(ctx).startScan()
                            .addOnSuccessListener { b ->
                                val pr = b.rawValue?.let { Partner.parsePair(it) }
                                if (pr == null) vm.showToast(tr("That isn't a SimpleWallet pairing code")) else scanned = pr
                            }
                            .addOnFailureListener { vm.showToast(tr("The scanner isn't available.")) }
                    } catch (_: Exception) { vm.showToast(tr("The scanner isn't available.")) }
                }
            }
            EvenText(tr("Nothing is shared until you switch it on. Entries travel locked with a key only the two phones have."), color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
        } else if (st.partnerId == null) {
            // ---- waiting: this phone's QR code and the pictures the other one must show ----
            SpacedCard {
                EvenText(tr("Scan this with the other phone."), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                QrCode(Partner.pairText(st, key), Modifier.fillMaxWidth().widthIn(max = 260.dp).align(Alignment.CenterHorizontally))
                EvenText(tr("Then it shows these 4 pictures. Only if they match, tap Sync now on both phones."), color = p.muted, fontSize = 13.sp)
                Pictures(key)
                BigButton(tr("Sync now")) { syncNow() }
            }
            TextButtonSmall(tr("Cancel pairing"), color = p.warn) { PartnerKeys.forget(ctx); vm.remember { Partner.remove(it) } }
        } else {
            // ---- paired ----
            val name = partnerName(vm)
            val last = if (st.lastSync == 0L) tr("Not synced yet") else tr("Last synced %1\$s", syncTime(st.lastSync, vm.today))
            Card {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Chip("user", p.accSoft, p.acc, 44.dp, 22.dp, 14.dp)
                    Column(Modifier.weight(1f)) {
                        Text(tr("%1\$s's phone", name), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(last, color = p.muted, fontSize = 12.sp)
                    }
                }
            }
            SectionLabel(tr("How the phones talk"))
            Card {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("Nearby"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        EvenText(tr("When you're together: both tap Sync now. Wi-Fi or Bluetooth, no internet."), color = p.muted, fontSize = 12.sp)
                    }
                    SoftButton(tr("Sync now"), bg = p.acc, fg = p.accInk, height = 40.dp) { syncNow() }
                }
                Divider()
                val folder = PartnerFolder.uri(ctx)
                ToggleRow(tr("Shared folder"), folder?.let { app.simplewallet.AutoBackupFolder.folderName(ctx, it) }
                    ?: tr("When you're apart: a locked file in a folder you both open, e.g. Nextcloud. Optional."), folder != null, {
                    if (folder != null) { app.simplewallet.AutoBackupFolder.release(ctx, folder.toString()); PartnerKeys.setFolder(ctx, null); vm.remember { it } }
                    else { vm.lock.openingOwnScreen(); folderPicker.launch(null) }
                })
            }
            SectionLabel(tr("What %1\$s sees", name))
            Card(padding = 0.dp) {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    d.accounts.filter { !it.archived }.forEachIndexed { i, a ->
                        if (i > 0) Divider()
                        ToggleRow(a.name, if (a.shareId != null) tr("Shared") else tr("Only on this phone"), a.shareId != null, {
                            vm.update(if (a.shareId == null) tr("%1\$s shared with %2\$s", a.name, name) else tr("%1\$s only on this phone now", a.name), undoable = false) { Partner.setAccount(it, a.id, a.shareId == null) }
                        })
                    }
                }
            }
            SectionLabel(tr("Shared budget"))
            SpacedCard {
                EvenText(tr("%1\$s's spending in these categories counts in your budget too, and yours in theirs.", name), color = p.muted, fontSize = 12.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    d.categories.filter { !it.isIncome }.forEach { c ->
                        val on = c.id in st.cats
                        Pill(c.name, on, catIcon(c), if (on) null else p.cat(c.color)) { vm.remember { Partner.setCategory(it, c.id, !on) } }
                    }
                }
            }
            EvenText(tr("Off = stays only on your phone. %1\$s's entries show with their name; change or delete one like your own and the change goes back.", name),
                color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
            SoftButton(tr("Remove %1\$s's phone", name), Modifier.fillMaxWidth(), fg = p.warn) { removeAsk = true }
        }
    }

    // ---- after scanning: the same 4 pictures? (pick 1C) ----
    scanned?.let { pr ->
        BottomPanel(tr("Code scanned"), onClose = { scanned = null }) {
            EvenText(tr("Does %1\$s's phone show the same 4 pictures?", pr.name.ifBlank { tr("the other") }), color = p.text, fontSize = 15.sp)
            Pictures(pr.key)
            EvenText(tr("Different pictures mean the code isn't from that phone. Then nothing is paired."), color = p.muted, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftButton(tr("They don't match"), Modifier.weight(1f), fg = p.warn) { scanned = null; vm.showToast(tr("Not paired")) }
                SoftButton(tr("They match"), Modifier.weight(1f), bg = p.acc, fg = p.accInk) {
                    PartnerKeys.save(ctx, pr.key)
                    vm.update(tr("Paired with %1\$s · now both tap Sync now", pr.name.ifBlank { tr("the other phone") }), undoable = false) { Partner.join(Partner.remove(it), pr, myName) }
                    scanned = null
                }
            }
        }
    }

    // ---- Nearby: waiting for the other phone (pick 2A) ----
    syncing?.let { n ->
        BottomPanel(tr("Sync with %1\$s's phone", partnerName(vm)), onClose = { n.stop() }) {
            Text(tr("Nearby · Wi-Fi or Bluetooth"), color = p.muted, fontSize = 13.sp)
            EvenText(tr("Waiting for %1\$s to tap Sync now…", partnerName(vm)), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            EvenText(tr("Both phones must say yes. Nothing happens in your pocket."), color = p.muted, fontSize = 13.sp)
            SoftButton(tr("Cancel"), Modifier.fillMaxWidth()) { n.stop() }
        }
    }

    // ---- remove the partner's phone (pick 4A) ----
    if (removeAsk) BottomPanel(tr("Remove %1\$s's phone", partnerName(vm)), onClose = { removeAsk = false }) {
        EvenText(tr("Makes a new key next time. That phone gets nothing new and can't send anything. What it has already stays on it, and %1\$s's entries stay here as yours.", partnerName(vm)),
            color = p.text, fontSize = 14.sp)
        SoftButton(tr("Remove"), Modifier.fillMaxWidth(), bg = p.warn, fg = Color.White) {
            val n = partnerName(vm)
            PartnerKeys.forget(ctx)
            vm.update(tr("%1\$s's phone removed", n), undoable = false) { Partner.remove(it) }
            removeAsk = false
        }
    }
}

private fun syncTime(ms: Long, today: java.time.LocalDate): String {
    val t = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime()
    val hm = "%02d:%02d".format(t.hour, t.minute)
    return when (t.toLocalDate()) {
        today -> tr("today %1\$s", hm)
        today.minusDays(1) -> tr("yesterday %1\$s", hm)
        else -> dateText(t.toLocalDate(), today) + " " + hm
    }
}

@Composable
private fun SpacedCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Card { Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), content = content) }
}

/** The 4 pictures from the key (pick 1C): the same on both phones only when both have the same key. */
@Composable
private fun Pictures(key: ByteArray) {
    val p = P
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Partner.pictures(key).forEach { i ->
            val (emoji, word) = Partner.PICTURES[i]
            Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(p.surface2).padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(emoji, fontSize = 30.sp)
                Text(tr(word), color = p.text, fontSize = 12.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 1)
            }
        }
    }
}

/** A QR code drawn black on white. */
@Composable
private fun QrCode(text: String, modifier: Modifier) {
    val m: BitMatrix = remember(text) { QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0)) }
    Box(modifier.aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(Color.White).padding(14.dp)) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(1f)) {
            val cw = size.width / m.width
            val ch = size.height / m.height
            for (y in 0 until m.height) {
                var x = 0
                while (x < m.width) {
                    if (!m.get(x, y)) { x++; continue }
                    val s = x
                    while (x < m.width && m.get(x, y)) x++
                    drawRect(Color.Black, Offset(s * cw, y * ch), Size((x - s) * cw + 0.5f, ch + 0.5f))
                }
            }
        }
    }
}
