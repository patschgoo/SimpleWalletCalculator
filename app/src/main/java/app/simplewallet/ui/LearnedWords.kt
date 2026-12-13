package app.simplewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.simplewallet.WalletViewModel

/** Settings › Learned words: what recognition learned, grouped by category. Move or forget a word, or forget all. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun LearnedScreen(vm: WalletViewModel, ui: Ui) {
    val p = P
    val d = vm.data
    var picked by remember { mutableStateOf<String?>(null) }
    val danger = p.warnColor(app.simplewallet.core.WarnColor.RED)
    val groups = d.learned.entries.groupBy { e -> d.categories.firstOrNull { it.id == e.value } }
        .toList().sortedBy { (c, _) -> c?.let { d.categories.indexOf(it) } ?: Int.MAX_VALUE }
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        PageHeader(tr("Learned words")) { ui.page = null }
        if (d.learned.isEmpty()) {
            Card { EvenText(tr("Nothing learned yet. When you change a picked category, the word is remembered here."), color = p.muted, fontSize = 14.sp) }
            return@Column
        }
        EvenText(tr("Grouped by category. Tap a word to move or forget it."), color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp))
        Card {
            groups.forEachIndexed { i, (c, words) ->
                if (i > 0) { Gap(10.dp); Divider(); Gap(10.dp) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (c != null) Chip(catIcon(c), p.cat(c.color).copy(alpha = 0.18f), p.cat(c.color), 28.dp, 16.dp, 8.dp)
                    EvenText(c?.name ?: tr("Removed category"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text("${words.size}", color = p.muted, fontSize = 13.sp)
                }
                Gap(8.dp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    words.sortedBy { it.key }.forEach { e ->
                        Row(
                            Modifier.heightIn(min = 40.dp).clip(CircleShape).border(1.dp, p.line, CircleShape).tap { picked = e.key }.padding(start = 14.dp, end = 10.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(e.key, color = p.text, fontSize = 14.sp)
                            Text("✕", color = p.muted, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).border(1.5.dp, danger.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                .tap {
                    vm.ask(tr("Forget all %1\$s words?", d.learned.size), tr("Recognition goes back to its built-in list. Your entries keep their categories. This can't be undone."), tr("Forget all")) {
                        vm.update(tr("Forgot %1\$s learned words", d.learned.size), undoable = false) { it.copy(learned = emptyMap()) }
                    }
                },
            contentAlignment = Alignment.Center
        ) { EvenText(tr("Forget all learned words"), color = danger, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
    }
    picked?.let { w ->
        val now = d.learned[w]
        Dialog(onDismissRequest = { picked = null }) {
            Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(24.dp)).background(p.bg).verticalScroll(rememberScrollState()).padding(18.dp)) {
                Text("“$w”", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Gap(4.dp)
                EvenText(tr("Pick the category this word should mean."), color = p.muted, fontSize = 13.sp)
                Gap(12.dp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // A word for received money picks from money-in categories, a spending word from spending ones.
                    val inWord = d.categories.any { it.id == now && it.isIncome }
                    d.categories.filter { it.isIncome == inWord }.forEach { c -> Pill(c.name, c.id == now, catIcon(c), catColor(d, c)) { vm.update { it.copy(learned = it.learned + (w to c.id)) }; picked = null } }
                }
                Gap(16.dp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButtonSmall(tr("Forget this word"), danger) { vm.update(tr("Forgot “%1\$s”", w)) { it.copy(learned = it.learned - w) }; picked = null }
                    Box(Modifier.weight(1f))
                    TextButtonSmall(tr("Cancel"), p.muted) { picked = null }
                }
            }
        }
    }
}
