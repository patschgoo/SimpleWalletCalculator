package app.simplewallet.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import kotlinx.coroutines.launch

/** The three tour cards: icon, title, text (English; tr() gives the German). */
private val TOUR = listOf(
    Triple("cash", "The big number is yours to spend", "It's what's left of your budget this month. It goes down each time you add spending."),
    Triple("plus", "Add everything with +", "Spending, money you received, moving money between accounts. Type “Lidl” and the category picks itself. Tap the currency sign for another currency."),
    Triple("bank", "All your money is in Money", "Accounts, savings, cash, cards and what people owe you. Questions later? Tap ? in Settings.")
)

/** Three cards after setup that swipe, with Next (Start on the last). Skip top right, except on the last card. */
@Composable
fun TourScreen(onDone: () -> Unit) {
    val p = P
    val pager = rememberPagerState(pageCount = { TOUR.size })
    val scope = rememberCoroutineScope()
    val step = pager.currentPage
    val last = step == TOUR.lastIndex
    BackHandler { if (step > 0) scope.launch { pager.animateScrollToPage(step - 1) } else onDone() }
    Column(Modifier.fillMaxSize().background(p.bg).windowInsetsPadding(WindowInsets.safeDrawing).padding(20.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            if (!last) TextButtonSmall(tr("Skip"), p.acc, onDone)
        }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { page ->
            val (icon, title, body) = TOUR[page]
            // Scrolls on small phones or with large text, so nothing is cut off.
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Box(Modifier.size(96.dp).clip(CircleShape).background(p.accSoft).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
                    LineIcon(icon, p.acc, 44.dp)
                }
                Gap(28.dp)
                EvenText(tr(title), color = p.text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, lineHeight = 30.sp,
                    modifier = Modifier.fillMaxWidth().semantics { heading(); liveRegion = LiveRegionMode.Polite })
                Gap(12.dp)
                // A fixed minimum height, so the icon doesn't jump between cards.
                EvenText(tr(body), color = p.muted, fontSize = 16.sp, textAlign = TextAlign.Center, lineHeight = 22.sp, modifier = Modifier.fillMaxWidth().heightIn(min = 66.dp).padding(horizontal = 8.dp))
            }
        }
        Row(Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp).clearAndSetSemantics { contentDescription = tr("Step %1\$s of %2\$s", step + 1, TOUR.size) },
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TOUR.indices.forEach { i -> Box(Modifier.size(if (i == step) 10.dp else 8.dp).clip(CircleShape).background(if (i == step) p.acc else p.line)) }
        }
        Gap(20.dp)
        BigButton(if (!last) trAs("btn.next", "Next") else tr("Start")) { if (!last) scope.launch { pager.animateScrollToPage(step + 1) } else onDone() }
    }
}

/** Questions and answers (English; tr() gives the German). Each opens with a tap. */
private val FAQ = listOf(
    "What is the big number on Home?" to "What you can still spend this month. With “Spend up to” it's your limit minus what you spent and minus recurring payments. With “Keep at least” it's your money minus what you keep and payments still due. Savings are never in it.",
    "How do I add money I received?" to "Tap +, pick “Received”, type the amount and pick the account. For a refund, tap Change on the category line and pick one under “Money back”: it lowers what you spent there. Pick a later day, or “No date yet”, when the money is still on its way: it waits in “Coming up” until you tap Received.",
    "How do I change or delete an entry?" to "Tap the entry, change it and save, or tap “Delete”. Right after, “Undo” brings it back. Later you find it for 30 days in Settings › “Backup & about” › “Recently deleted”.",
    "How do I change my budget?" to "On Budget, tap the pencil on the top card. There you also switch between “Spend up to” and “Keep at least”.",
    "Where do I see what I spent per category?" to "On Budget, pick “Chart” at the top: a ring of this month’s spending and each category next to the month before. “List” shows your limits, “Calendar” past and coming money by day. Use ‹ › for other months.",
    "I lent someone money. How do I add that?" to "Tap +, pick “Lent” and type the name. It isn't spending: you see it in Money until you get it back. If they pay back part, tap the row and add what came back.",
    "Where is my data? Who can see it?" to "In this app on your phone, and in the backup files you make. “Back up by itself” puts one in a folder you pick every week; a synced folder (Nextcloud, Drive) takes it off the phone. A copy in your Google account is only made if you switch it on under “Backup”. You can lock the app with a PIN in Settings › “Reminders & lock”.",
    "What's the difference between planned and recurring?" to "Planned is a one-time payment that is still coming: tap + and pick a later day. Recurring repeats by itself, like rent or Netflix, and is in Money › “Recurring”.",
    "How does saving inside an account work?" to "Every account has two parts: free (to spend) and set aside. Set-aside money stays yours and in your total, it just isn't counted as money to spend. A goal is a named part of what is set aside. A savings account is set aside as a whole. Tap a goal to see where its money is and to set aside, release or spend it.",
    "How do I use another currency?" to "On +, tap the currency sign next to the amount and pick a currency (“More…” shows all). The line under the amount shows what it comes to in your main currency: tap it to change the rate. Settings › “Currency” › “New entries start in” sets where + starts (main, shown, last used or one you choose); holding the sign on + makes a currency the default. Cash accounts always use their own currency, and a move is typed in the currency of the From account.",
    "How do I back up my data?" to "Settings › “Backup & about” › “Back up” saves a file to Downloads. Switch on “Back up by itself” there and pick a folder: a backup goes in every week, and the newest 5 are kept. The app also makes safety copies on the phone by itself.",
    "How do I count my cash?" to "In Money, tap your cash and then “Count my cash”. Saving the count sets your cash to what you counted. After that, every cash entry asks which bills and coins you used and works out the change, so the count stays right. “Skip, I'll count later” leaves it for later.",
    "How do I pause a subscription?" to "Open it in Money › “Recurring” and tap “Pause”: from now or a later month, for a set time or until you restart it. “Skip next” leaves out just one payment. “End” stops it now or after a month you pick; you can restart it under “Ended”.",
    "How do I move to a new phone?" to "Settings › “Backup & about” › “Back up”, and put the file on the new phone (or use the newest file in your “Back up by itself” folder). There, tap “Restore from a backup” on the first screen. “Moving to a new phone” there shows what comes along and what you set up again.",
    "How do I save a fixed amount each month in one account?" to "Money › “Goals” › “+ Add”, pick “Every month” and the account to keep it in. Set money aside for it; once it's full, “Keep” leaves it set aside in the account and the goal starts again next month.",
    "How do I see or change what the app learned?" to "Settings › “Categories” › “Learned words” lists each word under its category. Tap a word to give it another category or forget it. “Forget all learned words” asks first.",
    "What is travel mode?" to "A switch in Money (Trip). When you start a trip, you tick which set-aside money it may use, like a “Japan trip” goal: that money counts as spendable and becomes the trip budget, the rest stays protected. The trip budget is in the trip's currency. If there is no rate for that currency yet, the app asks: “Later”, “Type it in” or “Load online”. Ending the trip asks first; its spending then comes out of the money it used.",
    "Why does the app say “I guessed the bills”?" to "When a payment is booked from cash without you, like a recurring payment or a goal, the app picks the bills itself and asks you to check them: “Later”, “Change” or “Looks right”. What you leave for later waits on Home and in your cash account. Settings › “Categories” sets whether it asks right away; “Cash bills on Home” there hides the Home card.",
    "How do I buy or sell shares?" to "In Money, tap your stock account and then the stock. Its page shows what it is worth, your gain, and “Buy”, “Sell” and “Dividend”. Buying takes the money from the account's cash, selling puts it back (fee and tax go under “+ Fee and tax”), and a dividend goes into the account's cash. Deleting one from the history puts the shares and the cash back.",
    "How do I set up a savings plan?" to "Money › “Recurring”, add a payment and under “Savings plan: buys a stock” pick the stock. Each time, the money moves to that stock account and buys the stock at its latest price. It isn't spending.",
    "How do I hide a category from +?" to "Settings › “Categories” › “Categories”. It looks just like +: “When I spend” and “When money comes in” show the categories + offers. Tap one to hide or show it there; old entries and Budget keep it.",
    "How do I keep my passport or licence in the app?" to "Switch on Settings › “Accounts & currency” › “Documents”, then tap “+ Add” next to “Documents” in Money and take a photo of the front (and back). The photos are locked with your fingerprint, face or phone PIN and kept only on this phone: never in backups, the cloud or your Gallery. If the phone is lost or reset, they are gone. With an expiry date, a reminder comes 3 months before. To change a document, open it and tap the pencil.",
    "How do I update the app?" to "Settings › “Backup & about” › “Check for updates”. It checks only when you tap. If there is a new version, one tap downloads and installs it by itself, and your data stays.",
    "How do I set a limit for a category?" to "On Budget, tap “Edit limits” and then the category, and type its monthly limit. A dot warns you when it gets close. Settings › “Reminders & lock” › “Also for category limits” sends a warning too.",
    "How do goals fill on payday?" to "Open the goal (or add one in Money › “Goals”), tap “More options” and type an amount under “On payday, set aside”. Each time your pay arrives, that much is set aside for the goal. Bought the thing? Tap “Spent”: it's marked as from the goal and stays out of your monthly budget.",
    "How do credit cards work?" to "Add the card under Settings › “Accounts & currency” › “Accounts”. What you spend with it comes off the account that pays the card right away, so your numbers are never too high. When you pay the bill, tap the card in Money and then “Pay off card”.",
    "My balance doesn't match my bank. What now?" to "In Money, tap the account and then “Correct balance”. Type the real figure and say what the difference was, so it lands in the right place.",
    "How do I move money to savings every month?" to "Money › “Recurring” › + Add, then pick “Move” at the top: from, to, amount and day. It only changes accounts and never counts as spending.",
    "How do I put money aside for a yearly bill?" to "Open the payment in Money › “Recurring” and switch on “Put aside … a month”. The app sets a part aside every month and uses it when the bill is booked. It works for bills that come every 3 months or less often.",
    "What if a recurring price goes up?" to "Open the payment, tap the pencil and then “+ New amount later”: type the new amount and the month it starts. What is booked already keeps its old amount. When Home asks about a payment, “Different amount” also lets you pick “From now on”.",
    "How do I share a recurring payment?" to "Open it in Money › “Recurring”, tap “More options” and add the people under “Shared with”. Only your part counts in your totals.",
    "How do I lock the app?" to "Settings › “Reminders & lock” › “App lock”: a 4-digit PIN, plus “Fingerprint or face” if you like. “Hide content in recent apps” hides your numbers in the app switcher.",
    "How do I get reminders?" to "Settings › “Reminders & lock”. “Payment reminders” tells you some days before a payment is due, and “Also money you expect” adds money coming in. “Warn me about my budget” tells you at 80 % and 100 % of your budget.",
    "How do I hide all amounts?" to "Tap the eye on Home, Budget or Money, or switch on Settings › “Hide amounts”. Every amount shows as dots until you switch it off.",
    "How do I change how the app looks?" to "Settings › “Look”: theme (System, Light or Dark), “Pure black”, language, a ready-made style and your accent colour, or “Wallpaper colours” to take it from your wallpaper. “Customise…” sets each part on its own: category icons (solid or 3D pictures), Coming up, totals, colours, dates and more.",
    "How do I add the widget?" to "Hold an empty spot on your home screen, pick Widgets and drag SimpleWallet there. It shows what's left to spend, a bar for the month (the tick is today) and a + button. Pull it small for just the amount. “SimpleWallet buttons” (4 × 2) adds Spend, Cash and Received buttons, and “SimpleWallet ring” is a widget with a ring of what's left and the amount per day. More widgets: small ring, categories and week (rings), goals, currency, coming up, recent, cash and accounts (as tiles, or with total, spendable and Move and Cash buttons), a currency calculator with its own keypad (✓ starts the entry with the amount) and Quick log (your most used categories, one tap starts an entry). Goals, currency, coming up and the calculator change their look as you resize them. There is also a Quick Settings tile, and holding the app icon shows shortcuts. Goals show in their own colours, and Settings › “Look” › “Customise…” › “See-through widgets” lets your wallpaper show behind them.",
    "How do I see how my month or year went?" to "Budget › “Chart” › “Month review” or “Year review”. Tap through the cards: what came in and went out, your top categories against a usual month, the biggest buy, goals and your limit. The year review also shows how your money grew. It is worked out on the phone; nothing leaves it.",
    "Can I lock my backup files with a password?" to "Yes: Settings › “Backup & about” › “Lock backups with a password”. Then every backup file, the weekly one too, only opens with your password or the recovery key you get once when you switch it on. Keep that key somewhere safe: without both, nobody can open the file, not even us. To restore, pick the file as usual and type the password. Documents are never in any backup.",
    "What is Pay & cards?" to "Switch it on under Settings › “Accounts & currency” › “Pay & cards”. Money then shows buttons that open your pay apps, and your loyalty cards (“+ Add”), shown as a barcode at the till. Faster at the till: hold the app’s icon and tap “My cards” for the one you used last, or put the “My cards” widget on your home screen.",
    "Something in my numbers looks wrong." to "Settings › “Backup & about” › “Check my data” looks for numbers that can't be right, like goals holding more than their account has, and offers repairs. “Restore an earlier copy” goes back to one of the safety copies on the phone.",
    // Audit 4 pick 22A: newer features.
    "How do I share with my partner?" to "Settings › “Share with a partner”. Pair once side by side: one phone shows a QR code, the other scans it and both check the same 4 pictures. Then pick which accounts and budget categories are shared. When you're together, both tap “Sync now”; a shared folder works when you're apart. Your partner's entries show their name.",
    "What are favourites?" to "On +, tap the star chip to keep a name as a favourite, with its category, account and (with “Same price each time”) its price. Favourites and your recent names sit above the amount; one tap fills them in. Hold a favourite and tap “Remove star” to take it off.",
    "How do I split one payment into categories?" to "On +, type the whole amount, then tap “Split” and add a part for each other category. What is left stays in the first category. The parts must leave something for it.",
    "How do I note money I borrowed?" to "On +, pick “Lent” and switch it to “I borrowed”. It isn't income; paying it back waits under Coming up › To pay. When you pay the person back on + (Spent, their name), it counts as paying back, also in parts.",
    "Can my month start on payday?" to "Yes: Settings › Budget › “My month starts”: on the 1st, a fixed day, or when your pay arrives. Your budget, wrap-up, goals, reviews and warnings follow that month; the calendar and the export keep calendar months and say so.",
    "How do I export my entries?" to "Settings › “Backup & about” › “Export entries”: Excel, CSV or a PDF report, for a month, a year or everything.",
    "How do I import from my bank?" to "Settings › “Accounts & currency” › “From your bank” › “Import from your bank”: pick the CSV file from your banking app or website. Every line has a tick; ones already in the app are unticked. The same place can read payments from your bank app's notifications.",
    "How do I change or delete many entries at once?" to "Hold an entry in a list and tap “Select several”, then tap more. The bar at the bottom changes the category or account of all of them, or deletes them. Entries from your partner that you can't change here show a lock.",
    "Do recurring payments count in my limit?" to "Yes, unless you switch off Settings › Budget › “Count recurring payments in my limit”. The bar on Budget then shows them apart: recurring paid, recurring still due (striped) and everyday spending. Turning it on offers to raise your limit by the month's recurring payments.",
    "How do I add a refund for something I bought?" to "On +, pick “Received” and tap “Refund for a purchase? Pick it”, then find the purchase. Take all of it or part of it back; the purchase then shows “↩ … back” in Recent. From the purchase itself, tap it and then “Got money back · add refund”.",
    "How do I add a note, tag or receipt photo?" to "On +, tap “Note”, “Tag” or “Receipt” under the account. A receipt can be a new photo or one from your gallery; tap “Receipt ✓” to see it again. Backups carry receipt photos too, unless you switch off Settings › “Backup & about” › “Receipt photos in backups”. “Remind me” on a receipt tells you before the days to return it or the warranty run out.",
    "How do I see my week?" to "Budget › “Calendar” › “Week”: what you paid this week against last week. Bills such as rent sit on their own line, so the everyday number stays clear.",
    "How do I keep track of a contract?" to "Open the payment in Money › “Recurring”, tap “More options” and fill in “Contract (optional)”: when it ends and the notice period. The card then shows “Cancel by” with the last day to cancel, and a reminder comes 2 weeks before (with payment reminders on). When the price goes up, the card shows “Price up”.",
    "Can my partner and I save for one goal?" to "Yes, once your phones are paired: open the goal and switch on “With” and your partner's name. Both phones see the goal and both can set aside for it; each one's money stays in their own accounts.",
    "How do I add a dividend with tax taken off?" to "On the stock's page, tap “Dividend” and type what arrived. “+ Tax withheld” adds the tax that was taken off: it goes to Taxes paid and counts as spending. Switch on “Buy more …” to buy more of the stock with it right away. The page also guesses the next dividend from last year's; it shows in Coming up when it's due.",
    "What do I do after a stock split?" to "On the stock's page, tap ⋮ › “Stock split” and type how many shares one old share became, e.g. 4. For a reverse split (4 old shares become 1) type 4:1. Shares and price change; what you paid stays the same.",
    "Where do I see my tax-free allowance?" to "In Money, tap your stock account: “Tax-free allowance” shows how much of it this year's dividends, interest and gains from sales used. In Germany it starts at 1,000 (2,000 for a married couple); elsewhere tap “+ Tax-free amount” to add your country’s own. Tap it to change the amount; 0 hides it.",
    "How do I add money from an ATM with a fee?" to "On +, pick “Move” from your bank to your cash and tap “+ ATM fee”. The fee comes off your bank too and counts as spending in Fees & bank; only the money itself goes into your cash. If your cash wasn't counted for two weeks, Home asks “Count your cash?”.",
    "Can I use the app without internet?" to "Yes. Switch off Settings › “Accounts & currency” › “Go online for rates and prices” and the app never goes online for exchange rates or stock prices; you type them yourself. It checks for updates only when you tap.",
    "How do I add crypto?" to "Money › “Accounts” › “+ Add” › “Crypto”. Pick “Crypto (money + coins)” for an exchange, with its money and your coins, or “Own crypto wallet” for coins only. Then add your coins by name or ticker. Nothing logs in to the exchange. Crypto counts in your net worth, but the account starts locked, so it isn't money to spend.",
    "How do I send, swap or add a staking reward?" to "Tap the coin in your crypto account. “Send” moves coins to another of your accounts or to someone else, with the network fee. “⋮” has “Swap for another coin”, “Reward (staking, airdrop)” and “Price alert”. Each one keeps the coins and the money right.",
    "Where do coin prices come from?" to "From Yahoo Finance, and from CoinGecko for coins Yahoo doesn't have. Only the coin's name is sent. Settings › “Accounts & currency” › “Coin prices”: “By themselves” (when you open the app, at most every 15 minutes, and each morning), “When I tap ↻”, or “Typed by me”, which works without internet.",
    "How is crypto taxed?" to "The app shows tax rules only for Germany (set your country in Settings › “Look”). There, coins held over a year are tax-free when sold, first bought, first sold, and gains from coins sold within a year are tax-free below 1,000 € a year. The coin's page shows what is tax-free now. Elsewhere the app keeps every buy and sell with its price for your tax return.",
    "How do I change the language, country or number style?" to "Settings › “Look”: “Language” (eight languages), “Country”, “Numbers” (1,234.50, 1.234,50 or 1 234,50), “Week starts on” and “Clock” (12 or 24 hours). All of them start like your phone. The country only turns on tax helpers that belong to it, such as the German tax-free allowance and crypto tax.",
    "My bank's app or file isn't known. What now?" to "For notifications: Settings › “Accounts & currency” › “Payments from bank app notifications” › “+ Add an app”, and pick your banking app. Payments in any currency are read. For a bank file the app doesn't know, it asks “Which column is what?”: pick the date, the amount and the name, and the import goes on as usual."
)

/** The seven topics (25 Dec pick 90 A): name, picture, and their questions by place in [FAQ]. */
private val TOPICS = listOf(
    Triple("Budget and limit", "nav_budget", listOf(0, 3, 48, 23, 44, 4, 51, 36, 16)),
    Triple("Entries, refunds, splitting", "receipt", listOf(1, 2, 49, 42, 50, 47, 41, 5, 43, 20, 15)),
    Triple("Recurring payments", "repeat", listOf(7, 12, 29, 27, 28, 30, 52)),
    Triple("Goals and saving", "flag", listOf(8, 24, 14, 53)),
    Triple("Cash, accounts, currencies", "cash", listOf(26, 11, 17, 57, 25, 9, 46, 64, 38, 21)),
    Triple("Stocks and crypto", "trend", listOf(18, 19, 54, 55, 56, 59, 60, 61, 62)),
    Triple("Backup, lock, sharing, look", "lock", listOf(10, 13, 6, 37, 31, 33, 32, 40, 45, 39, 34, 63, 35, 22, 58))
)

/** The setting an answer talks about ([SettingsIndex]): it gets "Open this setting". */
private val OPENS = mapOf(0 to "Monthly budget", 3 to "Monthly budget", 6 to "Back up by itself", 9 to "New entries start in", 10 to "Back up", 13 to "Back up", 15 to "Learned words", 17 to "When the app guesses bills",
    20 to "Categories", 21 to "Documents", 22 to "Check for updates", 23 to "Categories", 25 to "Accounts", 31 to "App lock", 32 to "Payment reminders", 34 to "Theme", 35 to "See-through widgets", 37 to "Lock backups with a password",
    38 to "Pay & cards", 39 to "Check my data", 40 to "Share with a partner", 44 to "My month starts", 45 to "Export entries", 46 to "Import from your bank", 48 to "Count recurring payments in my limit", 50 to "Receipt photos in backups",
    58 to "Go online for rates and prices", 61 to "Go online for rates and prices", 63 to "Language", 64 to "Payments from bank app notifications")

@Composable
fun HelpScreen(vm: WalletViewModel, ui: Ui) {
    val p = P
    var query by rememberSaveable { mutableStateOf("") }
    // Open answers; while searching, a single match opens by itself.
    var open by rememberSaveable { mutableStateOf(setOf<Int>()) }
    var topic by rememberSaveable { mutableStateOf(-1) }
    val q = query.trim()
    fun back() { if (topic >= 0 && q.isEmpty()) topic = -1 else ui.page = null }
    if (topic >= 0 && q.isEmpty()) BackHandler { back() }
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PageHeader(if (topic >= 0 && q.isEmpty()) tr(TOPICS[topic].first) else tr("Help")) { back() }
        if (topic < 0 || q.isNotEmpty()) InputField(query, { query = it }, tr("Search help"), icon = "search")
        if (q.isEmpty() && topic < 0) Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                TOPICS.forEachIndexed { i, (name, icon, _) ->
                    if (i > 0) Divider()
                    Row(Modifier.fillMaxWidth().tap { topic = i; open = emptySet() }.padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Chip(icon, p.accSoft, p.acc, 36.dp, 18.dp, 10.dp)
                        EvenText(tr(name), Modifier.weight(1f), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        LineIcon("chevron", p.muted, 16.dp)
                    }
                }
            }
        }
        val shown = if (q.isEmpty()) (if (topic < 0) emptyList() else TOPICS[topic].third.map { i -> Triple(i, tr(FAQ[i].first), tr(FAQ[i].second)) })
            else FAQ.mapIndexed { i, (k, v) -> Triple(i, tr(k), tr(v)) }.filter { (_, k, v) -> k.contains(q, ignoreCase = true) || v.contains(q, ignoreCase = true) }
        if (q.isNotEmpty() && shown.isEmpty()) EvenText(tr("Nothing found. Try another word."), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp))
        shown.forEach { (i, k, v) ->
            val isOpen = i in open || (q.isNotEmpty() && shown.size == 1)
            val state = if (isOpen) tr("Expanded") else tr("Collapsed")
            Card(Modifier.semantics { role = Role.Button; stateDescription = state }, onClick = { open = if (i in open) open - i else open + i }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(k, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    LineIcon(if (isOpen) "up" else "down", p.muted, 16.dp)
                }
                if (isOpen) {
                    Gap(6.dp)
                    Text(v, color = p.muted, fontSize = 14.sp, lineHeight = 20.sp)
                    OPENS[i]?.let { l -> Gap(10.dp); SoftButton(tr("Open this setting"), Modifier.fillMaxWidth(), fg = p.acc) { ui.openSetting(l) } }
                }
            }
        }
        // After the topics; the replayed tour comes back here.
        if (topic < 0 && q.isEmpty()) Card(Modifier.semantics { role = Role.Button }, onClick = { ui.tourAgain = true }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LineIcon("sparkle", p.acc, 20.dp)
                EvenText(tr("Show the tour again"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                LineIcon("chevron", p.muted, 16.dp)
            }
        }
    }
}
