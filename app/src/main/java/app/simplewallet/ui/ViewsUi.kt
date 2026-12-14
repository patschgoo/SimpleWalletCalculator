package app.simplewallet.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
 * default, as Settings › Look › "Remember where I was" says. Changes are written down so Remember can bring them back later.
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
    Views.CAL -> when (v) { 0 -> tr("Day"); 2 -> tr("Year"); 3 -> tr("Week"); else -> tr("Month") }
    Views.MONEY -> when (v) { 1 -> tr("Goals"); 2 -> tr("Coming up"); else -> tr("Accounts") }
    Views.REC_TOTAL -> if (v == 1) tr("Per year") else tr("Per month")
    Views.REC_SORT -> if (v == 1) tr("Price") else tr("Next payment")
    Views.SETTINGS -> if (v == 1) tr("All open") else tr("All closed")
    else -> if (v == 1) tr("Coins") else tr("Bills")
}

/** Settings › Look: the one-line note under "Remember where I was". */
fun rememberNote(p: ViewPrefs): String =
    if (p.remember) tr("On: every screen comes back how you left it, even after closing the app.")
    else tr("Off: the app opens fresh on %1\$s.", viewChoice(Views.TAB, Views.default(p, Views.TAB)))

/**
 * Settings › Look › Customise: where each view starts while "Remember where I was" is off. (Settings itself has
 * no open or closed sections any more, so its default isn't offered.)
 */
@Composable
fun ColumnScope.ViewDefaults(p: ViewPrefs, set: (ViewPrefs) -> Unit) {
    val c = P
    EvenText(
        if (p.remember) tr("Only used while “Remember where I was” is off.") else tr("Where each screen starts when you come back to it."),
        color = c.muted, fontSize = 12.sp
    )
    Column(Modifier.alpha(if (p.remember) 0.45f else 1f)) {
        Views.ALL.filter { it != Views.SETTINGS }.forEach { id ->
            Gap(12.dp)
            Text(viewLabel(id), color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Gap(6.dp)
            Segmented(Views.defaultChoices(id).map { it to viewChoice(id, it) }, Views.default(p, id), { v -> set(Views.withDefault(p, id, v)) }, height = 40.dp, fontSize = 12.sp)
        }
    }
}
