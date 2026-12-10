# Current screens (as of commit 08828b6)

Reconstructed from the Compose code by the UI/UX reviewer; the app was not run. Used as the source for the "Today" phones in the mockups.


This part is a faithful "before" description for a designer. Default settings are assumed: light theme, accent Cobalt, Money in = Green, Money out = Red, Coming up = Tiles, Money summary = Tiles, Money lists = Buttons, "Paid" button = Two lines, Home shows = Both, English labels (German in brackets where useful).

### Design tokens (Theme.kt, Components.kt)

**Font.** Inter (Regular/Medium/SemiBold/Bold) everywhere. Amounts use tabular figures (`num()` = Inter + `tnum`). The base body size is 16 sp with no letter spacing.

**Light palette (Theme.kt:90-98)**

| Token | Hex |
|---|---|
| bg | #F6F6F3 |
| surface (cards) | #FFFFFF |
| surface2 (tiles, fields on cards, segmented track) | #EEEEE9 |
| line (dividers) | #E6E5E0 |
| text | #15171A |
| muted | #61656D |
| pos (green) | #137A38; posSoft is the same at 12 % |
| warn (orange, used for delete and warnings) | #B03A0B |
| warnSoft / overBg | #FCEEE6 |
| track | #E1E0DA |
| dash | #A5A29A |
| accent (Cobalt) | #3447D4; accSoft = 12 %; accInk = white |
| scrim | black 45 % |

Colours chosen in Settings:
- Money out "Red": #B91C1C (this is the default, Model.kt:314).
- Money in "Green": #137A38. "Blue": #1D4ED8.
- Over budget and minus "Red": #B91C1C. "Grey": #8A8E96.
- Travel colour: #B45309.

**Dark palette (Theme.kt:79-87)**

| Token | Hex |
|---|---|
| bg | #0E0F12 |
| surface | #17191D |
| surface2 | #22252B |
| line | #2A2D34 |
| text | #F1F2F4 |
| muted | #9BA1AB |
| pos | #4ADE80 |
| warn | #FB923C |
| track | #30343C |
| accent (Cobalt) | #9AA7FF, with accInk #0E0F12 |
| red | #F87171 |

In dark mode every Card also gets a 1 dp white-7 % border.

**Other accents:**
- Teal: #0D6B63 (dark mode #2DD4BF)
- Plum: #9D174D (dark mode #F472B6)
- Amber: #9A4A06 (dark mode #FBBF24)
- Custom: HSL picker

**Components**

- **Card:** white, corner radius 20, padding 16 (14 / 18 / 20 in some places), no shadow, full width.
- **SectionLabel:** 15 sp SemiBold text, 4 dp side inset, 8 dp top. An optional accent text button on the right.
- **Segmented control:** track surface2, radius 12, 4 dp inner padding. Equal pills with radius 9 and min height 44 (40 or 36 in some places). Selected pill: accSoft fill with accent text. Others: muted text. Labels are 13 sp SemiBold.
- **Pill (chip):** 36 dp tall, capsule. Off: 1 dp `line` outline. On: accSoft fill with accent text. 13 sp SemiBold. Optional 16 dp icon.
- **BigButton:** min 56 dp, radius 16, accent fill, white 16 sp Bold, optional 12 sp sub line. Disabled: surface2 with muted text.
- **SoftButton:** 48 dp, radius 12, surface2, 14 sp SemiBold text.
- **TextButtonSmall:** accent 14 sp SemiBold, 48 dp tall hit area.
- **IconButtonBox:** 48 dp, radius 14, white, 20 dp line icon.
- **Chip (icon tile):** 40 dp, radius 12, tinted background at 12 % of the category colour, 20 dp icon in that colour.
- **InputField:** 48 dp fixed height, radius 14, white (or surface2 on cards), 16 sp, optional 18 dp muted icon.
- **Switch:** custom, 48 × 28. On: accent. Off: #7B808A. White 22 dp knob.
- **ToggleRow / NavRow:** 12 dp vertical padding. Label 16 sp Medium, sub 12–13 sp muted, then the switch or a chevron and value. In Settings only, some rows get a 36 dp surface2 icon tile in front.
- **Sheet:** slides up over a scrim. Top corners radius 28. Background = page bg. 18 dp side padding. 36 × 4 dp handle. 12 dp gaps between items.
- **SheetHeader:** optional 48 dp accSoft icon tile, title 18 sp SemiBold, sub 13 sp, close button (48 dp white box with ×).
- **Bottom nav (App.kt:337-360):**
  - 1 dp top line, then a 64 dp row on bg.
  - Four items: Home, Budget, Money, Settings (DE: Start, Budget, Geld, Optionen). Each is a 22 dp line icon over a 12 sp label. Active: accent + SemiBold. Inactive: muted.
  - In the middle: a 56 dp accent circle "+", raised 8 dp, 6 dp accent shadow, white 26 dp plus.
- **Toast:** dark capsule (text-colour background, bg-colour text), radius 14, 14 sp SemiBold. It sits 88 dp above the bottom, or at the top when a sheet is open. Optional "Undo" / action text in Bold.
- **Confirm dialog:** Material AlertDialog on white. Grey "Cancel". Orange confirm for delete/remove/end words, otherwise accent.

**Number format.** EUR German style: `1.234,56 €` with a non-breaking space before €. The minus is a real "−". Lists use "−4,50 €" and "+1.200,00 €". Rounding options: Exact or whole €, and for totals also 10 € and 100 €. Hide amounts shows `•••• €`.

### Home (HomeScreen.kt)

A LazyColumn with 16 dp side padding and 16 dp between blocks, top to bottom:

1. **Header row** (no screen title).
   - Left: "Total balance" (13 sp Medium muted), then the total at 30 sp Medium, shrinking to fit.
   - Optional small pink (#DB2777) line: target icon + "1.234,00 €" at 11 sp (money in goals).
   - Right: an optional calculator capsule "€ → $" (surface2, 13 sp SemiBold), then the eye button (48 dp white box, muted eye / eye-off).
   - With "Home shows: Accounts" the month name at 24 sp SemiBold replaces the total.
2. **Optional cards.**
   - Month wrap-up card: "November is done" 17 sp SemiBold, two muted lines. Buttons: green-soft "Put aside / 123,00 €" (two lines) and grey "Not now".
   - "Received money now has categories" card with Undo / See them / Got it.
   - Orange-soft warning row: "⚠ No rate for USD yet" … "Set rates".
3. **Hero card** (padding 20). The whole card opens Budget.
   - Row: "Left to spend in December" (14 sp Medium muted) and a 40 dp pencil box (surface2).
   - Amount: 44 sp SemiBold (38 sp or 32 sp when longer). After it, "of 1.000,00 €" in 15 sp muted on the baseline.
   - 10 dp capsule bar: track #E1E0DA, accent fill = share left. A 2 × 16 dp dark pace tick shows where you should be today.
   - Two surface2 tiles (radius 14): "≈ 23,50 €" (16 sp SemiBold) over "a day" (12 sp muted), and "12 days" over "left in the month".
   - Optional 12–13 sp muted note ("Faster than planned").
   - Over budget: the label "Over budget in December" turns red, the amount is red with "−", the bar becomes an empty 2 dp red outline, and the first tile reads "0,00 € / a day left".
   - Travel mode: an orange "Turn off" capsule replaces the pencil. With a trip budget, two pills "✈ Trip ¥" / "Month €" sit above the card.
4. **Account tiles.** A horizontally scrolling row running edge to edge, of 148 dp-wide cards (radius 20, padding 14). Each has a 32 dp surface2 icon tile, the name (13 sp Medium muted) and the balance (18 sp SemiBold, red when below 0). Tap opens the account. Long-press opens Manage accounts.
5. **Recent.**
   - Header "Recent" (15 sp SemiBold) with "See all" on the right.
   - One white card (radius 20) built from rows. Day headers (12 sp SemiBold muted: "Today", "Yesterday", "08.12.") with 1 dp dividers between rows.
   - Each row is min 52 dp: a 34 dp round tinted category icon, the title (15 sp Medium), and the amount on the right (15 sp SemiBold). Spending is red "−4,50 €", money in is green "+…", moves and corrections are muted.
   - Shows 5 rows. Footer: "2 hidden · Show".
   - "See all" expands it in place: a search field "Search, e.g. Amazon or Fuel", a row of category pills, the full list, then "Show less".
6. **Coming up.**
   - Header "Coming up" with "See all" (goes to the Money tab).
   - A horizontal row of up to 6 tiles, 138 dp wide, radius 18:
     - Planned and dated items are white tiles.
     - Recurring items are filled with the payment's own colour (default pink #E91E63, green #16A34A for income) with white or dark text.
     - Inside each tile: "In 3 days" (13 sp SemiBold), an 18 dp gap, the name (15 sp SemiBold), and the amount (18 sp Bold, red or green on white tiles).
   - Under the row: "3 more on the Money tab" in accent 13 sp.
   - Empty state: a card with "Nothing coming up. Pick a later day or “Later, no date” when you add something with +."
7. **Recurring card.**
   - A 40 dp repeat icon tile, then "Recurring payments" (16 sp Medium).
   - Next line: "312,40 €" (SemiBold) followed by " a month" (13 sp muted). Then "8 payments · 1 income".
   - A chevron on the right. Under it, up to 8 overlapping 22 dp coloured dots.

### Budget (BudgetScreen.kt, BudgetMoney.kt, Charts.kt, CalendarView.kt)

**Top of the page** (16 dp padding, 16 dp gaps):
- Title "Budget" at 24 sp SemiBold. To its right, a white capsule month picker: "‹" (48 dp), "December" (13 sp SemiBold, 112 dp wide), "›" (48 dp). The picker is hidden in the Calendar view.
- Below: Segmented "List | Chart | Calendar".

**List, current month**
- **Hero card** (padding 18, radius 20). Tapping anywhere opens the limit sheet.
  - "Left this month" (14 sp muted) and a 40 dp pencil.
  - Amount at 40 sp SemiBold.
  - 12 dp accent bar.
  - A line "Spent 412,30 €" … "Limit 1.000,00 €" (14 sp; labels muted, values SemiBold).
  - With monthly goals, this line becomes three stats instead: Spent | Saved this month "x of y" | Limit.
  - A 12 sp muted note: "Recurring 312,40 € not counted · change in Settings".
  - Over budget: overSoft fill, 1.5 dp red border, label "Over budget by", red amount, red outline bar.
- **"Spending by category"** with "Edit limits" in accent. One card of rows:
  - 40 dp tinted icon tile, name 16 sp Medium, optional 7 dp red "near limit" dot.
  - An 8 dp bar in the category colour showing the share left.
  - "120,00 € left · 80,00 € of 200,00 €" at 13 sp.
  - Categories without a limit show the amount on the right and "No limit".
- **Recurring block** (inside the same card, after a divider):
  - "↻ Recurring · not in your limit" (13 sp SemiBold muted) and "Paid 200,00 € · still due 112,40 €" (12 sp).
  - One row per category: 36 dp icon, name with a small "↻" capsule, then one 12 sp line per payment ("Netflix · Paid 01.12. · 12,99 €"), and the total on the right (at 60 % when nothing is paid yet).
- **"Money in"** with "All". A card with:
  - "Received +2.400,00 €" (green) … "Expected +200,00 €".
  - A 6 dp two-tone green bar.
  - Rows: 36 dp icon, name, "Salary · Got it 01.12." (12 sp), "+2.400,00 €" in green. Expected rows are at 70 %.
- **"December so far"** card. 14 sp lines:
  - Money in +… (green)
  - Everyday spending −… (plain text colour)
  - Recurring paid −… (plain)
  - divider
  - Difference ± (green #137A38 or red)
  - 12 sp note "With what's still expected and due: …"

**List, past month**
- Card "November is closed · read only", then three stats Spent / Limit / Saved (green), "Stayed 88,00 € under the limit" (green 14 sp SemiBold), and a 12 sp muted line.
- A card of spent categories (36 dp icon, name, amount).
- The Money in card and the month-sum card, as above.

**Chart**
- Section "Money out". Donut card:
  - 112 dp ring with an 18 dp stroke: category colours plus a grey recurring slice, on a surface2 track.
  - On the right: "1.234,56 €" (22 sp SemiBold), "out in December" (13 sp), "x everyday · y recurring" (12 sp), and "45,00 € less than November" (13 sp SemiBold, green or red).
- Section "December vs. November". A card of rows:
  - 18 dp coloured icon, name (15 sp), amount (15 sp SemiBold), difference (13 sp green or red).
  - Two 7 dp bars: this month in colour, the month before in grey.
  - Footer: "Coloured = December, grey = November."
- Section "Money in": the same layout, with a green total.

**Calendar**
- A second Segmented control: "Day | Month | Year".
- **Month view:**
  - Stepper "‹ December ›" (16 sp SemiBold).
  - Card (padding 8) with weekday letters "Mo Tu We …" (11 sp muted) and a 7-column grid of 54 dp-tall cells (radius 8, surface2). Today has a 2 dp accent border; the picked day has an accSoft fill.
  - Each cell: the day number (11 sp SemiBold) and up to two 9.5 sp amounts ("−45" red, "+2.400" green, faded for what is still coming).
  - Legend: 8 dp dots with 11 sp labels "spent · in · to pay · coming in".
  - The picked day's list card.
  - Totals card: "Paid so far, bills too" / "Received", then "Still to pay" / "Still coming in".
- **Day view:** stepper "Tue 09.12." with "Today" under it, a list card (40 dp icons, 15 sp names, signed amounts), and "See entries".
- **Year view:**
  - Stepper "2026" with "Spent …" under it, then a third Segmented "Tiles | Chart".
  - Tiles: a 4 × 3 grid of radius-14 tiles ("Dec" 12 sp muted, "−1.234" 13 sp red, the coming amount 12 sp faded, "+2.400" 12 sp green). The current month has accSoft fill and an accent border.
  - Chart: a 150 dp bar chart with 12 red bars plus faded stacks, narrow month initials, and a "Highest / Average month" card. Then the legend and totals.

### + entry sheet (EntrySheet.kt)

A full-height sheet: radius 28, page bg, 18 dp sides.

**New spending or money in (the "light" layout):**
1. Handle. Header row: Segmented "Spent | Received | Move | Lent" (40 dp, 12 sp) and a close box (48 dp white, ×).
2. **Amount:** "0" at 56 sp SemiBold, shrinking as it grows. Received amounts are green. After it, the currency sign at half size in a surface2 radius-10 chip ("€ ▾", muted). Tapping the sign opens a centred row of currency pills ("EUR €", …, "More…").
3. **Name field:** white, radius 14, pencil icon, "What for? e.g. Lidl, Amazon".
4. **Category (spending):** one white radius-14 row with a 34 dp tinted icon box, the category name (15 sp SemiBold), a 12 sp hint with a sparkle ("Guessed from the name" / "No match · saved as Other"), and "Change" in accent. "Change" opens a "Category" bottom panel: a 4-column grid of 50 dp tinted rounded squares with 11 sp names, and "More… (n off)".
   **Received** shows instead a hint line plus a FlowRow of category pills.
5. **Summary row:** white radius 14, "From Girokonto · today" (14 sp) and "Change". It opens an "Account and date" panel with From pills, When pills (Today | Yesterday | Other day | Later, no date) and "Done".
6. **Received only:** a centred link "More options… · 100,00 € to savings". It opens a panel with:
   - the savings-split card: "How much goes to savings?", a two-tone accent/green bar, "To spend" / "To savings" at 18 sp, pills None | 10 % | 25 % | 50 % | Last: …, "Or type an amount", and Into pills
   - the link "Comes every month, like a paycheck? Make it recurring →"
7. **Keypad:** 4 × 3 white keys (radius 16, 6 dp gaps), digits 24 sp Medium, a decimal comma and a backspace icon. 224 dp tall (180 dp on screens under 720 dp), growing by up to 130 dp to fill free space.
8. **BigButton** "Add −4,50 €" with a sub line showing the category ("Coffee & snacks"). Disabled state: grey "Enter an amount".
   For a later day: "Add to Coming up · −4,50 €" plus a 12 sp explanation.

**Move, Lent and any Edit** (not "light"):
- The same header and amount.
- A Note / "Who? e.g. Hans" field.
- A "When" row and "From" / "To" pill rows, each with a 72 dp label on the left.
- A 12 sp hint, then a grey handle "▬ Hide number pad to see all options", the keypad, and the button ("Move 50,00 €", "Save changes").
- Edit also has "Hide from lists" and "Delete" (orange text) side by side.
- Special sheets reuse this layout with a title instead of the Segmented: "Monthly budget" (with Segmented "Spend up to | Keep at least"), "Correct Girokonto", "Put aside in …", "Pay off Visa", "Limit for Groceries".

### Money (MoneyScreen.kt, GoalsUi.kt, PayCards.kt, Sheets.kt, CashPockets.kt, RecurringScreen.kt)

The page has 16 dp gaps. Top to bottom:

1. "Money" at 24 sp SemiBold.
2. When travelling, the Travel card comes first.
3. **Net-worth card** (padding 18):
   - "Net worth today" (14 sp muted), the amount at 40 sp SemiBold, then "Accounts, cash and stocks. Money owed to you counts when it arrives." (13 sp muted).
   - Two surface2 tiles: "Savings" (green 16 sp) and "Stocks".
   - A surface2 strip "After planned & owed" with the amount in accent 16 sp.
   - Split-bar style instead: a 14 dp multi-colour bar and a list of accounts with percentages.
4. **Travel row:** white, radius 14, "✈ Travel mode · off" … "Start trip ›" in accent.
5. **"Accounts"** with "Manage". A card of rows:
   - 40 dp surface2 icon, name (16 sp Medium), optional lock icon, balance on the right (16 sp SemiBold).
   - A 13 sp muted sub line: "Everyday account", "1.200,00 € saved · 300,00 € free", "In your wallet", "Credit card · paid from Girokonto on the 1st".
   - Last row: "+ Cash in another currency" (accent 15 sp SemiBold).
6. **Pay & cards** (off by default):
   - An app-icon row and an Edit button.
   - A loyalty-card stack: 46 dp strips, the last card 112 dp, white text on the card's colour, "Tap to show".
   - A dashed accent bar "+ Add card".
7. **"Goals"** with "+ New goal". A card of goal rows:
   - A 56 dp ring (6 dp stroke in the goal's pastel colour) with "45%" inside.
   - Name (16 sp Medium) with optional 11 sp capsules "Auto" (accent) and "Reached" (green).
   - "450,00 € of 1.000,00 €" (14 sp Medium) and "Tagesgeld · ≈ 90,00 € a month · + 50,00 € on payday" (12 sp).
   - A FlowRow of small radius-10 buttons (32 dp, 12.5 sp): "+ Put in" (accent filled), "Keep", "Spent", "Finish".
   - Empty state: a card "Saving for something? Add a goal and put money in: …".
   - Below: "Done goals (2)" with "Show".
8. **"Money in"** with "+2.400,00 € a month" in green. A card of rows: icon, name, "Salary · Monthly · 01.01.", "+2.400,00 €" in green. Last: a centred "+ Add more money in".
9. **"Recurring" card:** repeat icon, "312,40 € a month", "Subscriptions, rent, paychecks", chevron.
10. **"Planned one-time payments"** card. Rows:
    - 40 dp grey gift icon, name (16 sp), "Planned for 15.12." (13 sp).
    - A line with "−49,99 €" (red 16 sp), a 48 dp eye-off, and a 40 dp accSoft capsule "Paid".
11. **"Money coming to you"** card: the same rows with green user or receipt icons, "Anna owes you", "Lent 02.12. from Girokonto", "+50,00 €" in green, and a "Got it" button.
12. A dashed (1.5 dp `dash`) radius-14 box "+ Add planned or owed money" (muted 14 sp SemiBold).

**Account sheet**
- SheetHeader with a 48 dp accSoft icon and the sub line.
- Balance at 40 sp Medium. "See entries".
- Notes about card debt and currency rates.
- Bank accounts: Segmented "Partly savings | All savings".
- Accounts with a saved part: a card with "Saved in this account" (20 sp green) and "Free to use" (20 sp), and buttons "Put aside" (green-soft) | "Take out".
- Credit cards: "Paid from" pills, "Pay off card", and day pills "Off, On the 1st … 28th".
- Depots: cash row, stock rows, "+ Add a stock".
- Cash accounts: the cash block (below).
- "Correct balance" | "Move money", then the "Archive account" row.
- A card with "Counts for spending" (switch), "Show on Home" (switch), "Currency ›", "Fee on other currencies ›".

**Cash block (inside the cash account sheet)**
- **Normal view:**
  - "This cash is for" with Segmented "Spending | Savings | Both".
  - "To spend 120,00 € · Saved 50,00 €".
  - Switch "Keep my last count".
  - A white row "Count my cash" / "Bills and coins" with the sub "Counted 170,00 € · matches your cash" and an accSoft "Adjust" chip.
- **Counting view:**
  - Header "Count my cash" (18 sp) with "Done".
  - A white strip: Count | Your cash | "✓ Matches" (green) or "12,00 € less" (orange).
  - Two pocket cards (radius 18, 2 dp border, accent border when selected): "To spend" / "Saved", the total at 22 sp, "3 bills · 5 coins".
  - "Count: to spend" with Segmented "Bills | Coins".
  - A card of piece rows: a 58 × 32 tinted badge ("50 €" in the bill's colour; a rectangle for bills, a capsule for coins), "= 100,00 €", the change since last count ("+1" in accent), then "−" (40 dp), the count, "+" (40 dp).
  - "Bills in this pocket …", BigButton "Save count · cash is 170,00 €", "Move between pockets" (accSoft).
  - When the count differs: a dialog "12,00 € less than your cash. What was it?" with category pills and three buttons "Spent it | Counted wrong | Go back".

**Goal sheet (BottomForm, radius 24, no handle, max 560 dp)**
1. SheetHeader "New goal".
2. Name field, then "Target amount (€)" field (system keyboard).
3. "By (optional)" with "Pick a date".
4. "How it fills": three radio cards ("Something to buy" / "Savings account" / "Every month"), each with a 12 sp explanation.
5. Account pills, or "Keep it in" pills.
6. "Keep it when it's full" with a switch.
7. "On payday, put in" amount field, then "When this arrives" pills and "From" pills.
8. Six 32 dp colour circles.
9. "Save", "Take out", "Delete" (orange).

The Put in / Take out sheet has: an amount field, From pills, a 12 sp explanation, and a "Put in" button.

**Other Money sheets**
- **Planned / owed form:**
  - Segmented "I'll pay | I'll get money".
  - Name field and amount field (system keyboard).
  - From pills, category pills, "When: No date | Pick a date".
  - "Add planned payment".
  - When editing: "Mark as paid" with the sub line "takes 49,99 € off Girokonto now", and "Delete".
- **Recurring page:**
  - Back button with "Recurring" at 22 sp.
  - Total card: Segmented "Month | Year", "Per month", 32 sp total, green "Money in: +…" and "Booked on their day by themselves. Not part of your spending limit.".
  - "Sort" with pills "Next payment | Price".
  - Rows as tinted cards (radius 20; surface blended 13 % with the item colour): a 42 dp colour square with a letter or icon, name (16 sp SemiBold), sub (13 sp), amount (17 sp), and an "in 5 days" capsule.
  - A dashed "+ Add a payment or money in".
- **Recurring detail sheet:**
  - A big radius-22 card in the item colour: name (20 sp), amount (34 sp Medium), "Every month · 12,99 € a month".
  - A detail list card.
  - Grey "Skip next | Pause", then "End" (orange) | "Edit" (accSoft).

### Settings (SettingsScreen.kt) and its sub-pages

**Top**
- "Settings" at 24 sp, with a 32 dp accent-outlined "?" circle (opens Help) on the right.
- **Card 1** (rows with 36 dp surface2 icon tiles):
  - "Monthly budget", with the value "1.000,00 €" in accent and the sub "Spend up to this · recurring not counted"
  - "Count recurring payments in my limit" (switch)
  - "Categories" with "47 ›"
  - "Accounts" with "4 ›"
- **Card 2:**
  - "Language" with Segmented English | Deutsch
  - "Theme" with System | Light | Dark, and a 12 sp note
  - "Hide amounts" (switch)

**Ten fold-out cards** (closed by default). Each header has a 40 dp accSoft icon tile, a 16 sp SemiBold title, a 12 sp one-line summary and a chevron:
- **Live data** (Off): one switch.
- **Currency** (EUR · …):
  - main-currency pills with Edit
  - "Show amounts in" pills
  - "New entries start in Shown ▾" (bottom radio list)
  - "Favourite currencies on +" (switch); "On +" pills
  - "Also for recurring payments"
  - "In lists, entries in another currency show" (i) with Segmented
  - "Exchange rates ›"
  - "Ask when my rate is older than" with Segmented
  - "Currency calculator ›"
  - "Button on Travel card" (i) and "Button on Home" (i), each with a switch
- **Colours** (Cobalt · Green / Red):
  - five 48 dp accent circles
  - Money in: three 48 dp sample tiles
  - Money out: three
  - Goal amounts: two
  - Over budget: three
  - Minus and card debt: three
  - "Coloured account icons" (i) and "Coloured category icons" (i), each with a switch
- **Home and lists** (Both · Tiles · exact):
  - Home shows (i) with Segmented
  - Show money owed to you (switch)
  - Show money in goals (switch)
  - Pay & cards (switch)
  - Coming up on Home (i) with Segmented
  - Recurring total (i) with Segmented
  - Money summary (i) with Segmented
  - Money lists (i) with Segmented
  - "Paid" button (i) with Segmented
  - Dates (Segmented "08.12. | 12.08. | 8 Dec")
  - Show account in Recent (switch)
  - Everyday amounts (Segmented)
  - Balances and totals (Segmented)
  - Show hidden items (switch)
- **Screens:**
  - Segmented "Remember | Start fresh"
  - seven views, each with a "Remember this" pill and a Segmented default
- **Adding entries:**
  - "+ fits the page you're on"
  - "+ opens on the type you used last"
  - "Recognise category from text"
  - "Learned words ›"
- **Privacy:**
  - App lock
  - Fingerprint or face
  - Lock after (Segmented)
  - Amounts in reminders on the lock screen
  - Mark paid without unlocking
  - Hide content in recent apps
  - Change PIN
- **Reminders:**
  - Payment reminders (switch)
  - How early (Segmented)
  - Also money you expect
- **Backup:**
  - Backups include (Segmented)
  - Back up / Save backup elsewhere / Send a backup / Restore a backup
  - last-backup line
  - Remind me to back up (Segmented)
  - Safety copies (switch), How often, Keep, What
  - Restore an earlier copy
  - Delete all data (red value)
- **About:** a privacy note, the update row (title, sub, 48 dp "Check" button), and a centred "SimpleWallet · Version · Made by patschgo" (accent).

**Sub-pages.** All have a 48 dp back box and a 22 sp title.
- **Categories:**
  - Segmented "Spending | Money in | On +".
  - An editor card at the top:
    - 48 dp icon and name field
    - "Picture": a 6-column grid of 44 dp cells
    - "Colour": 40 dp circles, 6 per row
    - "Monthly limit · tap to type", the value (18 sp accent) with −/+ buttons (40 dp)
    - "Delete category" (orange)
  - Under it, a 3-column grid of radius-18 white category tiles (36 dp icon, 12 sp name, 11 sp limit) plus a dashed "New" tile.
  - "On +" shows two cards of rows with Spent and Received switch columns.
- **Accounts:**
  - An explanation, then a list card: accSoft icon, name, kind, and ↑ ↓ (36 dp). Tapping a row opens an inline editor with Cancel / Save name / Make default / Archive / Remove.
  - "Archived".
  - "Add an account" card: name, Segmented Bank | Cash | Depot | Card, balance field with a currency pill, BigButton "Add account".
- **Exchange rates, Currency calculator, Learned words:**
  - Calculator: "USD $ ▾" | "⇄" | "EUR € ▾" buttons, the amount at 40 sp, an accent 26 sp result, a fold-out price list, and a 232 dp keypad.
  - Learned words: cards of word pills grouped by category.
- **Help:** a search field, collapsible question cards (15 sp Medium question, 14 sp muted answer), and "Show the tour again".

### Setup / onboarding (SetupScreen.kt, Help.kt TourScreen)

**Setup step 1** (max width 560, 20 dp padding):
1. "Step 1 of 2" (accent 13 sp SemiBold).
2. Segmented English | Deutsch. "Main currency" with a pill "EUR €".
3. "Which accounts do you have?" (26 sp SemiBold) and a 15 sp muted intro.
4. Card "Restore from a backup" (36 dp accSoft up-arrow tile, chevron).
5. Card "Number of accounts" with −, the count (22 sp), + (40 dp).
6. One card per account:
   - icon tile, auto name ("Account", 16 sp SemiBold), × (36 dp)
   - name field (surface2) "Account (or type a name)"
   - Segmented "Everyday | Savings | Cash | Stocks | Card" (36 dp, 11 sp)
   - a 12 sp description
   - field "Balance now, e.g. 1.240,50"
7. "All together: 3.240,50 €" (15 sp SemiBold) and BigButton "Next".

**Setup step 2:**
1. "How do you want to budget?" (26 sp) and "Pick one. You can switch any time in Settings."
2. Two cards, each with a 22 dp custom radio (filled accent with a white 8 dp dot): "Spend up to" / "Keep at least", with 13 sp descriptions.
3. Amount field, a hint line, then "Back" (grey 56 dp) | "Start".

**Tour.** Three swipe pages:
- "Skip" in accent at the top right.
- A 96 dp accSoft circle with a 44 dp icon.
- The title at 24 sp SemiBold, centred, and the body at 16 sp muted.
- Pager dots (10 / 8 dp).
- BigButton "Next" (or "Start" on the last page).

### Lock screen (LockScreen.kt)

On the page background:
1. A spacer, then a 56 dp accent rounded square (radius 16) with a white bank icon.
2. "Enter your PIN" (18 sp SemiBold) and "Or use your fingerprint" (13 sp muted).
3. Four 14 dp dots, 16 dp apart (filled text colour, or a 1.5 dp muted outline).
4. A 28 dp slot for "Wrong PIN" (red 13 sp).
5. A 3 × 4 keypad in a column of max 380 dp. Keys are surface2, radius 20, aspect 1.25, digits 24 sp Medium. A fingerprint line drawing (accent) sits bottom-left and a backspace icon bottom-right, both without a background.
6. Spacer, then "Forgot PIN?" (muted).

PIN setup and PIN check are the same pad in a full-screen dialog with "Cancel" at the top left.

---

