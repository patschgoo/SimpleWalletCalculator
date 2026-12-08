package app.simplewallet.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel

/** The three tour cards: icon, title, text. */
private val TOUR = listOf(
    Triple("cash", "The big number is what you can spend", "What's left this month after your budget, payments still due and savings."),
    Triple("plus", "Tap + for everything", "Spending, money you received, moves between accounts. Type “Lidl” and the category is picked."),
    Triple("bank", "Your accounts live in Money", "Balances, savings, cash, cards and what people owe you.")
)

/** Three swipe-free cards after setup: Skip top right, Next (Start on the last) at the bottom. */
@Composable
fun TourScreen(onDone: () -> Unit) {
    val p = P
    var step by remember { mutableStateOf(0) }
    BackHandler { if (step > 0) step-- else onDone() }
    Column(Modifier.fillMaxSize().background(p.bg).windowInsetsPadding(WindowInsets.safeDrawing).padding(20.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButtonSmall(tr("Skip"), p.acc, onDone)
        }
        Spacer(Modifier.weight(1f))
        val (icon, title, body) = TOUR[step]
        Box(Modifier.align(Alignment.CenterHorizontally).size(96.dp).clip(CircleShape).background(p.accSoft), contentAlignment = Alignment.Center) {
            LineIcon(icon, p.acc, 44.dp)
        }
        Gap(28.dp)
        Text(tr(title), color = p.text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, lineHeight = 30.sp, modifier = Modifier.fillMaxWidth())
        Gap(12.dp)
        Text(tr(body), color = p.muted, fontSize = 16.sp, textAlign = TextAlign.Center, lineHeight = 22.sp, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp))
        Spacer(Modifier.weight(1f))
        Row(Modifier.align(Alignment.CenterHorizontally), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TOUR.indices.forEach { i -> Box(Modifier.size(if (i == step) 10.dp else 8.dp).clip(CircleShape).background(if (i == step) p.acc else p.line)) }
        }
        Gap(20.dp)
        BigButton(if (step < TOUR.lastIndex) tr("Next") else tr("Start")) { if (step < TOUR.lastIndex) step++ else onDone() }
    }
}

/** Questions and answers; each opens with a tap. */
private val FAQ = listOf(
    "What is “Money you can spend”?" to "What's left this month after your budget, payments still due and savings. Spend it freely.",
    "How do I add money I received?" to "Tap +, pick Received, type the amount and pick the account it went to. A refund goes back to its category.",
    "What's the difference between planned and recurring?" to "Planned is a one-time payment you know is coming. Recurring repeats by itself, like rent or Netflix, and lives in Money › Recurring.",
    "How does saving inside an account work?" to "An everyday account can hold a saved part. It still counts in your totals but not in what you can spend. Savings accounts are saved as a whole.",
    "How do I use another currency?" to "Settings › Currency: turn on other currencies on +, pick your favourites, and the app converts with a saved or live rate.",
    "How do I back up my data?" to "Settings › Backup › Back up saves a file to Downloads. Safety copies are also made on the phone by themselves.",
    "How do I count my cash?" to "Open your cash account and tap Count my cash. Saving the count sets your cash to it.",
    "How do I pause a subscription?" to "Open it in Money › Recurring and tap Pause. Skip next leaves out just one payment."
)

@Composable
fun HelpScreen(vm: WalletViewModel, ui: Ui) {
    val p = P
    var query by remember { mutableStateOf("") }
    var open by remember { mutableStateOf<Int?>(0) }
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PageHeader(tr("Help")) { ui.page = null }
        InputField(query, { query = it }, tr("Search help"), icon = "search")
        Card(onClick = { ui.page = null; ui.tourAgain = true }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Show the tour again"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                LineIcon("chevron", p.muted, 16.dp)
            }
        }
        val q = query.trim()
        val shown = FAQ.mapIndexed { i, (k, v) -> Triple(i, tr(k), tr(v)) }
            .filter { (_, k, v) -> q.isEmpty() || k.contains(q, ignoreCase = true) || v.contains(q, ignoreCase = true) }
        if (shown.isEmpty()) Text(tr("Nothing found. Try another word."), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp))
        shown.forEach { (i, k, v) ->
            val isOpen = open == i || q.isNotEmpty()
            Card(onClick = { open = if (open == i) null else i }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(k, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    LineIcon(if (isOpen) "up" else "down", p.muted, 16.dp)
                }
                if (isOpen) {
                    Gap(6.dp)
                    Text(v, color = p.muted, fontSize = 14.sp, lineHeight = 20.sp)
                }
            }
        }
    }
}
