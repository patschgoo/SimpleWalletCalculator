package app.simplewallet.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import app.simplewallet.WalletViewModel
import app.simplewallet.core.HomeShows
import app.simplewallet.core.LimitMode
import app.simplewallet.core.Money
import app.simplewallet.core.Rounding
import app.simplewallet.core.Settings
import app.simplewallet.core.ThemeMode

@Composable
fun SettingsScreen(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val d = vm.data
    val s = d.settings
    val ctx = LocalContext.current
    fun set(change: (Settings) -> Settings) = vm.update { it.copy(settings = change(it.settings)) }
    var pendingImport by remember { mutableStateOf<String?>(null) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = try { ctx.contentResolver.openInputStream(uri)?.use { input ->
                    // A real backup is far smaller; a huge file is refused instead of freezing the phone.
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(64 * 1024)
                    while (out.size() <= 20_000_000) { val n = input.read(buf); if (n < 0) break; out.write(buf, 0, n) }
                    if (out.size() > 20_000_000) null else out.toString("UTF-8")
                } } catch (e: Exception) { null }
            if (text == null) vm.showToast("Couldn't read that file") else pendingImport = text
        }
    }

    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Settings", color = p.text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))

        SectionLabel("Look")
        Card {
            Text("Theme", color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Gap(10.dp)
            Segmented(listOf(ThemeMode.SYSTEM to "System", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark"), s.theme, { t -> set { it.copy(theme = t) } })
            Gap(6.dp)
            Text("System follows your phone's light or dark mode.", color = p.muted, fontSize = 12.sp)
            Gap(16.dp)
            Text("Accent colour", color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Gap(8.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ACCENTS.forEach { a ->
                    val c = if (p.dark) a.dark else a.light
                    Box(Modifier.size(48.dp).clip(CircleShape).tap { set { it.copy(accent = a.id) } }.semanticsLabel(a.label), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(36.dp).clip(CircleShape).background(c), contentAlignment = Alignment.Center) {
                            if (s.accent == a.id) LineIcon("check", inkOn(c), 18.dp)
                        }
                    }
                }
            }
        }

        SectionLabel("What you see")
        Card {
            Text("Home shows", color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Gap(10.dp)
            Segmented(listOf(HomeShows.BOTH to "Both", HomeShows.TOTAL to "Total", HomeShows.ACCOUNTS to "Accounts"), s.homeShows, { h -> set { it.copy(homeShows = h) } })
            Gap(6.dp)
            Text("Hide single accounts from Home in each account. They still count in the total.", color = p.muted, fontSize = 12.sp)
            ToggleRow("Show money owed to you", "Off: hidden on Home and Money. Still one tap away, and counted when it arrives.", s.showOwed, { set { it.copy(showOwed = !it.showOwed) }; ui.owedPeek = false })
        }

        SectionLabel("Rounding")
        Card {
            Text("Everyday amounts", color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Gap(10.dp)
            Segmented(listOf(Rounding.EXACT to "12,49 €", Rounding.EURO to "12 €"), s.roundSmall, { r -> set { it.copy(roundSmall = r) } })
            Gap(6.dp)
            Text("Spending, lists and budgets", color = p.muted, fontSize = 12.sp)
            Gap(16.dp)
            Text("Balances and totals", color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Gap(10.dp)
            Segmented(listOf(Rounding.EXACT to "Exact", Rounding.EURO to "1 €", Rounding.TEN to "10 €", Rounding.HUNDRED to "100 €"), s.roundBig, { r -> set { it.copy(roundBig = r) } })
            Gap(6.dp)
            Text("Example: 33.284,56 € shows as ${Money.format(3_328_456, s.roundBig)} · 12,49 € as ${Money.format(1249, s.roundSmall)}", color = p.muted, fontSize = 12.sp)
        }

        SectionLabel("Money")
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                if (s.limitMode == LimitMode.KEEP) NavRow("Monthly budget", "Keep ${fmt.plain(s.keepCents)}", "You can spend what is above this", p.acc) { ui.entry = Entry.Limit }
                else NavRow("Monthly budget", "Spend ${fmt.plain(s.monthlyLimitCents)}", "Recurring payments are not counted", p.acc) { ui.entry = Entry.Limit }
                Divider()
                NavRow("Monthly savings goal", if (s.savingsGoalCents > 0) fmt.plain(s.savingsGoalCents) else "None") { ui.entry = Entry.Goal }
                Divider()
                NavRow("Categories", "${d.categories.count { !it.isIncome }}", "Pictures, colours and limits") { ui.page = Page.CATEGORIES }
                Divider()
                NavRow("Accounts", "${d.accounts.size}", "Rename, add, choose the default") { ui.page = Page.ACCOUNTS }
                Divider()
                NavRow("Recurring payments & income", "${d.recurring.size}", "Subscriptions, rent, paychecks") { openRecurring(ui, vm.data.settings) }
            }
        }

        SectionLabel("General")
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                ToggleRow("Hide amounts", "Shows •••• for your money. The eye on Home does the same.", s.hideAmounts, { set { it.copy(hideAmounts = !it.hideAmounts) } })
                Divider()
                ToggleRow("+ fits the page you're on", if (s.plusFollowsPage) "On: on Recurring + adds a recurring payment or income, on Money a planned payment or money owed. Everywhere else: spending." else "Off: + always adds spending.", s.plusFollowsPage, { set { it.copy(plusFollowsPage = !it.plusFollowsPage) } })
                Divider()
                ToggleRow("+ opens on the type you used last", if (s.plusRemembers) "On: starts on Received if you last added income, Spent if you last spent." else "Off: always starts on Spent.", s.plusRemembers, { set { it.copy(plusRemembers = !it.plusRemembers) } })
                Divider()
                ToggleRow("Recurring payments in the Budget tab", if (s.recurringInBudget) "On: listed in the Budget tab, and + there adds a recurring payment or income." else "Off: they have their own page (Money > Recurring).", s.recurringInBudget, { set { it.copy(recurringInBudget = !it.recurringInBudget) } })
                Divider()
                ToggleRow("Recognise category from text", "Type “Lidl”, “tanken” or “Amazon” and the category is picked for you. German and English. It learns when you change it.", s.recognise, { set { it.copy(recognise = !it.recognise) } })
                if (d.learned.isNotEmpty()) {
                    Divider()
                    NavRow("Forget learned words", "${d.learned.size}") { vm.update("Forgot ${d.learned.size} learned words") { it.copy(learned = emptyMap()) } }
                }
                Divider()
                val hiddenCount = d.hidden.size
                ToggleRow("Show hidden items", if (hiddenCount == 0) "Nothing is hidden. Hide single entries, planned payments or people from their row." else "$hiddenCount hidden. They always count in your totals.", ui.showHidden, { ui.showHidden = !ui.showHidden })
            }
        }

        SectionLabel("Your data")
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                NavRow("Back up", sub = "Save or send a file with everything") {
                    val f = vm.exportFile()
                    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                    val send = Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    ctx.startActivity(Intent.createChooser(send, "Back up SimpleWallet"))
                }
                Divider()
                NavRow("Restore a backup", sub = "Replaces what's in the app now") { importer.launch(arrayOf("application/json", "text/plain", "*/*")) }
            }
        }
        Text("Everything stays on your phone. Android's own backup includes it too.", color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
        val version = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName } catch (e: Exception) { "" }
        Text("SimpleWallet $version", color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
    }

    val text = pendingImport
    if (text != null) AlertDialog(
        onDismissRequest = { pendingImport = null },
        title = { Text("Restore this backup?") },
        text = { Text("Everything in the app now is replaced by the backup. You can undo right after.") },
        confirmButton = { TextButton(onClick = { if (!vm.importText(text)) vm.showToast("That file isn't a SimpleWallet backup"); pendingImport = null }) { Text("Restore") } },
        dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("Cancel") } }
    )
}
