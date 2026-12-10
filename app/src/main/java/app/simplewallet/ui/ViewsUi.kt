package app.simplewallet.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.ViewPrefs
import app.simplewallet.core.Views

/**
 * A switchable view (Recurring Month/Year, Cash Bills/Coins, …) that starts how you left it or from its
 * default, as Settings › Screens says. Changes are written down so Remember can bring them back later.
 */
@Composable
fun rememberView(vm: WalletViewModel, id: String, key: Any? = null): MutableState<Int> {
    val st = remember(key) { mutableStateOf(Views.start(vm.data.settings.views, id, vm.views.get(id))) }
    return remember(st) {
        object : MutableState<Int> {
            override var value: Int
                get() = st.value
                set(v) { st.value = v; vm.views.set(id, v) }
            override fun component1(): Int = value
            override fun component2(): (Int) -> Unit = { value = it }
        }
    }
}

/** The Settings sections that start open: how you left them, or none / all. */
fun startOpenSections(vm: WalletViewModel, all: Set<String>): Set<String> {
    val p = vm.data.settings.views
    if (Views.remembers(p, Views.SETTINGS)) vm.views.getSet(OPEN_SECTIONS)?.let { return it intersect all }
    return if (Views.default(p, Views.SETTINGS) == 1) all else emptySet()
}

const val OPEN_SECTIONS = "settingsOpen"

private fun viewLabel(id: String): String = when (id) {
    Views.TAB -> tr("App opens on")
    Views.BUDGET -> tr("Budget view")
    Views.CAL -> tr("Calendar shows")
    Views.MONEY -> tr("Money tab shows")
    Views.REC_TOTAL -> tr("Recurring amounts")
    Views.REC_SORT -> tr("Recurring sorted by")
    Views.SETTINGS -> tr("Settings sections")
    else -> tr("Cash counting")
}

private fun viewChoice(id: String, v: Int): String = when (id) {
    Views.TAB -> when (v) { 1 -> tr("Budget"); 2 -> tr("Money"); else -> tr("Home") }
    Views.BUDGET -> when (v) { 1 -> tr("Calendar"); 2 -> tr("Chart"); else -> tr("List") }
    Views.CAL -> when (v) { 0 -> tr("Day"); 2 -> tr("Year"); else -> tr("Month") }
    Views.MONEY -> when (v) { 1 -> tr("Goals"); 2 -> tr("Coming up"); else -> tr("Accounts") }
    Views.REC_TOTAL -> if (v == 1) tr("Per year") else tr("Per month")
    Views.REC_SORT -> if (v == 1) tr("Price") else tr("Next payment")
    Views.SETTINGS -> if (v == 1) tr("All open") else tr("All closed")
    else -> if (v == 1) tr("Coins") else tr("Bills")
}

fun screensSummary(p: ViewPrefs): String =
    if (p.remember) tr("Remember how you left them")
    else if (p.pins.isEmpty()) tr("Start fresh")
    else tr("Start fresh · %1\$s remembered", p.pins.size)

/** Settings › Screens: one main switch, the defaults, and single views that always remember. */
@Composable
fun ColumnScope.ScreensSettings(p: ViewPrefs, set: (ViewPrefs) -> Unit) {
    val c = P
    EvenText(tr("When you come back to a screen"), color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    Gap(10.dp)
    Segmented(listOf(true to tr("Remember"), false to tr("Start fresh")), p.remember, { set(p.copy(remember = it)) })
    Gap(6.dp)
    EvenText(
        if (p.remember) tr("Views stay how you last left them, even after closing the app.")
        else tr("Views go back to the defaults below each time you leave the tab. Budget always comes back on this month."),
        color = c.muted, fontSize = 13.sp
    )
    Gap(16.dp)
    EvenText(tr("Defaults"), color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    Gap(2.dp)
    EvenText(
        if (p.remember) tr("Only used with Start fresh.") else tr("Tap “Remember this” to keep one view how you left it anyway."),
        color = c.muted, fontSize = 12.sp
    )
    Column(Modifier.alpha(if (p.remember) 0.45f else 1f)) {
        Views.ALL.forEach { id ->
            val pinned = id in p.pins
            Gap(12.dp)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(viewLabel(id), color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                if (!p.remember) Pill(if (pinned) "✓ " + tr("Remembered") else tr("Remember this"), pinned) { set(Views.togglePin(p, id)) }
            }
            Gap(6.dp)
            Column(Modifier.alpha(if (pinned && !p.remember) 0.45f else 1f).padding(bottom = 2.dp)) {
                Segmented(Views.defaultChoices(id).map { it to viewChoice(id, it) }, Views.default(p, id), { v -> set(Views.withDefault(p, id, v)) }, height = 40.dp, fontSize = 12.sp)
            }
        }
    }
}
