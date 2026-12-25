package app.simplewallet.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * One setting that can be found: its [label] as it stands on its [page] (English; tr() gives the others), the page it is
 * reached through, if any, and more texts to search in ([also], texts of the app too, so they are found in every language).
 */
internal class SettingAt(val label: String, val page: Page, val via: Page? = null, val also: List<String> = emptyList()) {
    /** "Look › Customise". */
    val place: String get() = listOfNotNull(via, page.takeIf { it in NAMES || via == null }).mapNotNull { NAMES[it] }.joinToString(" › ") { tr(it).trimEnd('…') }.ifEmpty { tr("Settings") }

    private companion object {
        val NAMES = mapOf(Page.SET_BUDGET to "Budget", Page.SET_ACCOUNTS to "Accounts & currency", Page.SET_SHARE to "Share with a partner", Page.SET_CATEGORIES to "Categories",
            Page.SET_PRIVACY to "Reminders & lock", Page.SET_LOOK to "Look", Page.SET_CUSTOMISE to "Customise…", Page.SET_BACKUP to "Backup & about")
    }
}

/** Every setting and where it is (25 Dec pick 89 A). A new setting belongs in here too. */
internal object SettingsIndex {
    private fun on(page: Page, vararg labels: String) = labels.map { l -> l.split('|').let { SettingAt(it[0], page, also = it.drop(1)) } }
    private fun via(via: Page, page: Page, vararg labels: String) = labels.map { l -> l.split('|').let { SettingAt(it[0], page, via, it.drop(1)) } }

    val ALL: List<SettingAt> =
        on(Page.SET_BUDGET, "Monthly budget|Monthly limit|Keep at least", "Count recurring payments in my limit", "What's left at the month's end", "My month starts|Payday|Dates") +
        on(Page.SET_ACCOUNTS, "Accounts|Account", "Pay & cards|Loyalty cards", "Documents|Passport", "Cash bills on Home|Cash bills", "When the app guesses bills|Cash bills",
            "Import from your bank|A CSV file from your banking app or website", "Payments from bank app notifications|Notifications", "Go online for rates and prices|Live data|Stocks|Exchange rates", "Main currency|Currency", "Show amounts in|Currency",
            "New entries start in|Currency", "Favourite currencies on +|Currency", "Exchange rates|Currency", "Currency calculator|Exchange rates") +
        on(Page.SET_SHARE, "Share with a partner|partner|Sync now") +
        on(Page.SET_CATEGORIES, "Recognise category from text", "Learned words", "+ opens on the type you used last") +
        via(Page.SET_CATEGORIES, Page.CATEGORIES, "Categories|Pictures, colours and limits|Most used first|Sort") +
        on(Page.SET_PRIVACY, "Payment reminders|Notifications|Reminders", "Also money you expect|Reminders", "Warn me about my budget|Notifications|Monthly limit", "App lock|PIN|Fingerprint or face|Password",
            "Hide content in recent apps|PIN", "Amounts in reminders on the lock screen|Hide amounts") +
        on(Page.SET_LOOK, "Theme|Dark|Light|Dark theme", "Pure black|Dark", "Language", "Country", "Numbers", "Week starts on|Calendar", "Clock|What time", "Rounding|Exact|Everyday amounts", "Style|Calm|Compact|Colourful",
            "Accent colour|Colour", "Wallpaper colours|Colour", "Remember where I was") +
        via(Page.SET_LOOK, Page.SET_CUSTOMISE, "Colours|Money in|Money out|Goal amounts|Budget bar", "Category icons|Picture", "See-through widgets|Widgets", "Show money owed to you", "Coming up on Home",
            "Recurring total", "Money summary", "Money lists", "“Paid” button", "Dates|Date style", "Show hidden items|Hidden", "Show account in Recent", "When a screen starts fresh") +
        via(Page.SET_LOOK, Page.ARRANGE, "Arrange Home|The order of its parts, and which ones you see") +
        on(Page.SET_BACKUP, "Back up by itself|Backup", "Lock backups with a password|Password|Backup", "Backups include|Backup", "Receipt photos in backups|Photo|Receipt", "Copy in my Google account|Backup", "Back up|Backup", "Restore a backup|Backup", "Moving to a new phone|Backup|Documents",
            "Remind me to back up|Backup|Reminders", "Export entries|Excel, CSV or a PDF report", "Safety copies on this phone|Backup", "Restore an earlier copy|Backup", "Recently deleted|Deleted today|Bring back",
            "Delete all data", "Check my data", "Check for updates|New in this version") +
        on(Page.HELP, "Help|Show the tour again")

    fun of(label: String): SettingAt? = ALL.firstOrNull { it.label == label }

    /** The ones that fit [q]: first by their name, then by what they are about. */
    fun find(q: String): List<SettingAt> {
        val t = q.trim()
        if (t.isEmpty()) return emptyList()
        val name = ALL.filter { tr(it.label).contains(t, true) }
        return name + ALL.filter { x -> x !in name && (x.also.any { tr(it).contains(t, true) } || x.place.contains(t, true)) }
    }
}

/** What the search on top of Settings found; a tap jumps right to the setting. */
@Composable
internal fun SettingHits(ui: Ui, query: String, icons: Map<String, String>) {
    val p = P
    val hits = SettingsIndex.find(query)
    if (hits.isEmpty()) { EvenText(tr("Nothing found. Try another word."), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp)); return }
    Card(padding = 0.dp) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            hits.forEachIndexed { i, x ->
                if (i > 0) Divider()
                Row(Modifier.fillMaxWidth().tap { ui.openSetting(x.label) }.padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Chip(icons[tr(x.label)] ?: PAGE_ICONS[x.via ?: x.page] ?: "sparkle", p.accSoft, p.acc, 36.dp, 18.dp, 10.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        EvenText(tr(x.label), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        EvenText(x.place, color = p.muted, fontSize = 12.sp)
                    }
                    LineIcon("chevron", p.muted, 16.dp)
                }
            }
        }
    }
}

private val PAGE_ICONS = mapOf(Page.SET_BUDGET to "nav_budget", Page.SET_ACCOUNTS to "bank", Page.SET_SHARE to "user", Page.SET_CATEGORIES to "grid", Page.SET_PRIVACY to "calendar", Page.SET_LOOK to "sparkle", Page.SET_BACKUP to "down")
