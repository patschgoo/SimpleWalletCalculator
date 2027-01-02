package app.simplewallet.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel

/** Something new worth knowing, in one line, and where a tap leads (25 Dec pick 91 A). */
internal class News(val title: String, val sub: String, val go: (Ui) -> Unit) {
    companion object {
        /** How many the sheet shows at most, the newest ones. */
        const val MAX = 5

        /** Oldest first; new ones go to the end and nothing is ever taken out, so counting tells what was seen. */
        val ALL = listOf(
            News("Recently deleted", "Bring back what you deleted, for 30 days") { it.go(Tab.SETTINGS); it.openPage(Page.TRASH) },
            News("Search by amount", "Recent › See all: names, amounts and filters together") { it.go(Tab.HOME); it.showEntries(EntryFilter(tr("All entries"), free = true)) },
            News("Arrange Home", "The order of its parts, and which ones you see") { it.go(Tab.HOME); it.page = Page.ARRANGE },
            News("Your order for categories", "Drag them, or let the most used come first") { it.go(Tab.SETTINGS); it.openPage(Page.CATEGORIES) },
            News("Find a setting", "The search on top of Settings jumps right to it") { it.go(Tab.SETTINGS) },
            News("Hold something for more", "Entries, accounts and planned things show a small menu. Swipe an entry to the left for Again and Delete.") { it.go(Tab.HOME) },
            News("Swipe between pages and months", "Anywhere on a page for the next one, on the month line in Budget for another month") { it.go(Tab.BUDGET) },
            News("Moving to a new phone", "What comes along in the backup and what you set up again. The new phone then shows what is left to do.") { it.page = Page.SET_BACKUP; it.openPage(Page.MOVE) },
            News("The eye on every page", "Hide all amounts from Home, Budget or Money. The prices of your favourites hide too.") { it.go(Tab.MONEY) },
            News("Your cards at the till", "Hold the app's icon and tap “My cards”, or put the new widget on your home screen") { it.go(Tab.MONEY) },
            News("Documents and receipts remind you", "Three months before a passport expires, and before you can't return something any more") { it.go(Tab.MONEY) },
            News("Nothing leaves your phone by itself", "Scanning works all on the phone, and Google gets no copy of your data unless you switch it on here") { it.go(Tab.SETTINGS); it.openPage(Page.SET_BACKUP) },
            News("Keeping more counts as saving", "Raise “Keep at least” on Budget and say that you saved it: it fills your goal, and the bar shows it in green") { it.go(Tab.BUDGET) },
            News("A fresh start in the middle of the month", "Spent a lot early on? Tap the round arrow on Budget: what is left becomes the new full bar") { it.go(Tab.BUDGET) },
            News("A payment without a date no longer counts", "It lowers what is left once it has a date or is paid. “Hold the money back” on the payment changes that.") { it.go(Tab.HOME) },
            News("What's left at the month's end can count as saved", "With “Keep at least” too: Home asks once a month, or it happens by itself.") { it.go(Tab.HOME) },
            News("A purchase can use money you set aside", "When the account has too little free, + says so, and you pick where the rest comes from.") { it.go(Tab.HOME) }
        )
    }
}

/** "New in this version": once after an update, a tap on a line leads there. */
@Composable
internal fun NewsSheet(vm: WalletViewModel, ui: Ui) {
    val p = P
    val list = News.ALL.drop(vm.newsSeen).takeLast(News.MAX).reversed()
    if (list.isEmpty()) return
    fun done() = vm.newsRead(News.ALL.size)
    BottomPanel(tr("New in this version"), ::done) {
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                list.forEachIndexed { i, n ->
                    if (i > 0) Divider()
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).tap { done(); n.go(ui) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            EvenText(tr(n.title), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            EvenText(tr(n.sub), color = p.muted, fontSize = 13.sp)
                        }
                        LineIcon("chevron", p.muted, 16.dp)
                    }
                }
            }
        }
        BigButton(tr("OK")) { done() }
    }
}
