package app.simplewallet.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.core.Region
import app.simplewallet.core.Settings

/** "🇩🇪 Germany", in the app language. */
fun countryLabel(code: String): String = (Region.flag(code) + " " + Region.name(code, appLocale())).trim()

/**
 * The country row (15 Dec pick 1A): guessed from the phone, shown in setup and Settings › Look, changeable.
 * Country rules (the German tax helpers) follow it.
 */
@Composable
fun CountryRow(s: Settings, onPick: (String) -> Unit) {
    val p = P
    var open by remember { mutableStateOf(false) }
    val code = Region.country(s)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            EvenText(tr("Country"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("Country")))
            EvenText(if (s.country == null) tr("From your phone · for tax helpers") else tr("For tax helpers"), color = p.muted, fontSize = 12.sp)
        }
        Pill(if (code.isBlank()) tr("Choose…") else countryLabel(code), true) { open = true }
    }
    if (open) CountryListDialog(code, onPick = { onPick(it); open = false }, onClose = { open = false })
}

@Composable
fun CountryListDialog(selected: String, onPick: (String) -> Unit, onClose: () -> Unit) {
    val p = P
    var query by remember { mutableStateOf("") }
    val loc = appLocale()
    val all = remember(loc) { Region.ALL.sortedBy { Region.name(it, loc) } }
    val ordered = Region.COMMON + all.filter { it !in Region.COMMON }
    val q = query.trim()
    val shown = ordered.filter { q.isBlank() || it.equals(q, true) || Region.name(it, loc).contains(q, true) || Region.name(it, java.util.Locale.ENGLISH).contains(q, true) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(tr("Where do you live?")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                EvenText(tr("Tax helpers like the German Sparerpauschbetrag only show for their country."), color = p.muted, fontSize = 13.sp)
                InputField(query, { query = it }, tr("Search, e.g. France"), icon = "search", bg = p.surface2)
                Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                    shown.forEachIndexed { i, c ->
                        if (i > 0) Divider()
                        Row(Modifier.fillMaxWidth().tap { onPick(c) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(countryLabel(c), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            if (c == selected) Text("✓", color = p.acc, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButtonSmall(tr("Cancel"), P.muted, onClose) },
        containerColor = P.surface
    )
}

/** Numbers, first day of the week and clock (picks 5C and 7B). Each starts like the phone. */
@Composable
fun RegionFormats(s: Settings, set: ((Settings) -> Settings) -> Unit) {
    val p = P
    EvenText(tr("Numbers"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("Numbers")))
    Gap(10.dp)
    Segmented(listOf("de" to "1.240,50", "en" to "1,240.50", "space" to "1 240,50"), Region.numStyle(s), { v -> set { it.copy(numStyle = v) } })
    Gap(14.dp)
    EvenText(tr("Week starts on"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("Week starts on")))
    Gap(10.dp)
    Segmented(listOf(java.time.DayOfWeek.MONDAY to tr("Monday"), java.time.DayOfWeek.SUNDAY to tr("Sunday")), Region.weekStart(s), { v -> set { it.copy(weekStart = if (v == java.time.DayOfWeek.SUNDAY) "sun" else "mon") } })
    Gap(14.dp)
    EvenText(tr("Clock"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("Clock")))
    Gap(10.dp)
    Segmented(listOf(true to "15:40", false to "3:40 PM"), Region.clock24(s), { v -> set { it.copy(clock24 = v) } })
    Gap(6.dp)
    EvenText(tr("Each starts like your phone."), color = p.muted, fontSize = 12.sp)
}

/** Sets money, week and clock from [s]; the phone's own 24-hour setting is read from [ctx]. */
fun applyRegion(ctx: android.content.Context?, s: Settings) {
    if (ctx != null) Region.phone24 = android.text.format.DateFormat.is24HourFormat(ctx)
    Region.phone = java.util.Locale.getDefault()
    Region.apply(s)
}

/** The app language as pills that wrap: eight languages don't fit one row (15 Dec pick 13A). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun LangPicker(now: app.simplewallet.core.Lang, onPick: (app.simplewallet.core.Lang) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LANGS.forEach { (l, name) -> Pill(name, l == now) { onPick(l) } }
    }
}
