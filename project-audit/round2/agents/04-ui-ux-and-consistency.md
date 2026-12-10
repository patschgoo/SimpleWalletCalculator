# SimpleWallet: UI/UX and consistency review

Reviewer area: UI/UX (prefix UX) and Consistency (prefix CONS). Based only on reading the Compose code at HEAD 08828b6. The app was not run. All paths are relative to `app/src/main/java/app/simplewallet/ui/` unless they start with `core/`.

---

## Current screens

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

## Findings

Order: the strongest first. "Status: Suggestion" marks subjective design opinions. Everything else is an objective mismatch backed by code.

### UX-1: "+" does not log spending on the Money tab or the Recurring page (by default), and its TalkBack label says it does
- Category: UI/UX
- Priority: HIGH
- Status: Likely (code reading, high confidence)
- Confidence: high
- Files: App.kt:326-335, App.kt:352, core/src/main/kotlin/app/simplewallet/core/Model.kt:296
- Problem: `plusFollowsPage` defaults to `true`. On the Money tab the centre "+" then opens the "Add planned or owed money" form instead of the entry sheet. On the Recurring page it opens the recurring form. The button's content description is always "Log spending". The most frequent action in the app (log a coffee) depends on which tab you happen to be on.
- Why it matters: The "+" button is the app's main promise ("Add everything with +", tour card 2, Help.kt:5-8). A user on the Money tab who taps + and types 3,50 creates a *planned payment*, not spending. The budget does not move and nothing says why. TalkBack users are told something false. The Money tab and the Recurring page already have their own add buttons ("+ Add planned or owed money" at MoneyScreen.kt:280 and "+ Add a payment or money in" at RecurringScreen.kt:162), so the contextual + adds nothing there.
- Evidence: `s.plusFollowsPage && ui.page == null && ui.tab == Tab.MONEY -> ui.itemForm = ItemForm.new(acct)` (App.kt:332); `.semanticsLabel(tr("Log spending"))` (App.kt:352); `val plusFollowsPage: Boolean = true` (Model.kt:296).
- Fix: Make + always open the entry sheet. Remove the setting, or at least default it to off. If it stays, set the content description from the action ("Add planned payment" and so on).
- Benefit: One predictable main button, and one fewer setting.
- Complexity: S

### UX-2: "See all" and "N more on the Money tab" under Coming up lead to a page that does not have those items
- Category: UI/UX
- Priority: HIGH
- Status: Likely
- Confidence: high
- Files: HomeScreen.kt:394-501 (esp. 409, 440, 501), MoneyScreen.kt:156-281, core/src/main/kotlin/app/simplewallet/core/Ledger.kt:16, EntriesScreen.kt:57
- Problem: Coming up merges four sources: entries dated in the future (`l.scheduled`), recurring payments and income, planned payments, and money owed. It shows the first 6. "See all" and "N more on the Money tab" switch to the Money tab, but:
  - The Money tab has no "Coming up" list.
  - Recurring payments are only behind the Recurring card (another page).
  - Future-dated entries (`l.scheduled`) are not shown anywhere on Money. They are not in Recent either (`booked` only), nor on the Entries page (`!it.date.isAfter(vm.today)`). Only Home's top 6 and the Calendar show them.
- Why it matters: The 7th upcoming item has no list at all, and the link text promises one that doesn't exist. An entry moved to a future date while editing (EntrySheet.kt:964 `laterEdit`) can effectively disappear.
- Evidence: `TextButtonSmall(tr("See all")) { ui.go(Tab.MONEY) }` (HomeScreen.kt:440); `l.scheduled` is used only at HomeScreen.kt:409 (grep over ui/).
- Fix: Give "See all" a real "Coming up" page (the same rows, grouped by week) or open Budget › Calendar › Month. Show `scheduled` entries in it and in the Entries page.
- Benefit: Every upcoming item can be found. The link tells the truth.
- Complexity: M

### UX-3: Seven overlapping ways to "save", named with overlapping words ("saved", "savings", "put aside", "keep", "keeping", "locked", "put in")
- Category: Product improvements
- Priority: HIGH
- Status: Suggestion (subjective), with objective parts listed under Evidence
- Confidence: high
- Files: Sheets.kt:432-455 and 512-516, CashPockets.kt:90-95 and 241-243, EntrySheet.kt:690-736, RecurringScreen.kt:384-391, HomeScreen.kt:255-286, GoalsUi.kt:146-160 and 207-213, BudgetScreen.kt:128, Tr.kt:153, Tr.kt:692, Tr.kt:1462
- Problem: Money can be "saved" in these ways:
  1. The account saved part ("Put aside" / "Take out" in the account sheet).
  2. "Partly savings | All savings" on bank accounts, plus a separate "Counts for spending" switch on the same sheet. The switch can contradict the choice: an "All savings" account can be switched back to "Counts for spending".
  3. Cash pockets ("Spending | Savings | Both", "Move between pockets").
  4. The income split "How much goes to savings?" on + and "To savings each time" on recurring income.
  5. The month wrap-up "Put aside".
  6. Goals of three kinds ("Something to buy": money *leaves* the total; "Savings account"; "Every month", whose "Keep" moves it into the saved part).
  7. Payday filling into goals.

  The words collide. "Keeping" on the Budget card means the keep-at-least limit (BudgetScreen.kt:128). In goals, "keeping" means the account's saved part ("Kept money goes … as savings", "went into keeping"). German uses "Zurücklegen" for both the account "Put aside" and the goal "Keep" (Tr.kt:692, the `goal.keep` entry), and "Behalten" for the budget's "Keeping".
- Why it matters: Each feature is consistent inside itself, but together they make the user's question "where is my saved money and can I spend it?" hard to answer. Home shows a separate pink "in goals" line because goal money is not in the total, while the saved part *is* in the total. This is the opposite of "simple smart beautiful".
- Evidence: Sheets.kt:433 `Segmented(listOf(SavingsMode.PART to tr("Partly savings"), SavingsMode.WHOLE to tr("All savings"))…` together with Sheets.kt:513 `ToggleRow(tr("Counts for spending")…, !a.locked…)`; CashPockets.kt:91 `SavingsMode.PART to tr("Both")`; GoalsUi.kt:152 `trAs("goal.keep", "Keep")` … `tr("%1\$s went into keeping", …)`; BudgetScreen.kt:128 `tr("Keeping")`.
- Fix (proposal):
  - One concept, "Saved". Every account has a saved part (bank, cash, depot alike). A goal is a named label on part of the saved money, never money outside the total.
  - Replace "Partly/All savings + Counts for spending" with one choice: "Everyday | Savings".
  - Use one verb pair everywhere: "Save" / "Take out".
  - Rename the budget mode's "Keeping" to "Keep at least".
- Benefit: Fewer screens and words to learn, a total that always means the same thing, and less code.
- Complexity: L

### CONS-1: The recurring form tells you to set a bank account to "Both", but bank accounts don't have that option
- Category: Inconsistencies
- Priority: MEDIUM
- Status: Likely
- Confidence: high
- Files: RecurringScreen.kt:378-383, Sheets.kt:433, CashPockets.kt:91
- Problem: When income can't be split, the money-in form says "Nothing can be saved from Girokonto. Pick “Into: Tagesgeld”, or set Girokonto to “Both” under Money." The bank account sheet only offers "Partly savings | All savings". "Both" exists only on *cash* accounts.
- Why it matters: The instruction can't be followed. The user hunts for a missing option.
- Evidence: `tr("Nothing can be saved from %1\$s. Pick “Into: %2\$s”, or set %1\$s to “Both” under Money.", …)` (RecurringScreen.kt:380) and (381); Sheets.kt:433 labels; CashPockets.kt:91 is the only "Both".
- Fix: Use the bank label ("“Partly savings”"), or pick the label from the account kind. Better: unify the labels (see UX-3).
- Benefit: Instructions that work.
- Complexity: S

### UX-4: Several texts still say "Recurring payments are not counted" when the new switch counts them
- Category: Inconsistencies
- Priority: MEDIUM
- Status: Likely
- Confidence: high
- Files: RecurringScreen.kt:102, RecurringScreen.kt:121, EntrySheet.kt:373, SettingsScreen.kt:144-147
- Problem: PR 54 added "Count recurring payments in my limit". Three texts still state the old rule as fixed:
  - The Recurring page total card says "Booked on their day by themselves. Not part of your spending limit." (Tiles style) or "Not part of your spending limit." (Split style).
  - The limit sheet subtitle always says "How much you may spend each month. Recurring payments are not counted." The hint two lines below can say "Recurring payments are counted too."
- Why it matters: With the switch on, the same sheet contradicts itself, and the Recurring page states the opposite of what the budget does.
- Evidence: EntrySheet.kt:373 `else tr("How much you may spend each month. Recurring payments are not counted.")` vs EntrySheet.kt:360 `if (d.settings.limitCountsRecurring) tr("Now %1\$s. Recurring payments are counted too.", …)`.
- Fix: Make all three texts depend on `limitCountsRecurring` (or drop the sentence).
- Benefit: Correct explanations.
- Complexity: S

### UX-5: The Help answers describe controls that no longer exist
- Category: UI/UX
- Priority: MEDIUM
- Status: Likely
- Confidence: high
- Files: Help.kt:96, Help.kt:109, Tr.kt:830, Tr.kt:1283
- Problem:
  - "How do I add money I received?" says "For a refund, switch to “Refund” and pick the category". The + sheet has no Refund switch any more: money back is chosen by picking a spending category among the Received chips (MoneyInUi.kt:36-43).
  - "How do I save a fixed amount each month…" says "Turn on “Protect it in my budget”". The goal sheet has no such switch now: it has "Keep it when it's full" (GoalsUi.kt:258-267), and saving always sends `protect = false` (GoalsUi.kt:313).
- Why it matters: Help is the fallback for confused users, and these two answers send them to controls that are gone.
- Evidence: Help.kt:96 and 109 (English); German copies at Tr.kt:830; the "Protect it in my budget" translation (Tr.kt:1283) is now used only by Help.
- Fix: Rewrite both answers. Add a test that every quoted “…” label in FAQ answers exists as a `tr()` key used in the UI (outside Help.kt).
- Benefit: Help stays in step with the features.
- Complexity: S

### CONS-2: Four different ways (and two data types) to enter a future one-off payment
- Category: Inconsistencies
- Priority: MEDIUM
- Status: Suggestion (product), objective duplication
- Confidence: high
- Files: EntrySheet.kt:916-923, Sheets.kt:135-158, RecurringScreen.kt:339 and 459, EntrySheet.kt:964-966
- Problem: A one-off future expense can be made:
  - (a) on + with "Later, no date" or a later day, which makes a Planned item;
  - (b) on Money with "+ Add planned or owed money › I'll pay", which makes a Planned item;
  - (c) in the recurring form with Segmented "Recurring | One time", which makes a Planned item;
  - (d) by editing an entry to a future date, which makes a *scheduled transaction*, a different object with different visibility (see UX-2).

  Each path looks different:
  - (a) uses the custom keypad, a guessed category row and a "Change" summary line.
  - (b) and (c) use the system number keyboard, category pills and "No date | Pick a date" pills.
  - (c) asks for "When" with a single date pill.

  Similarly "money I'll get" can be made from + Lent (it books the lending) or from "I'll get money" (expectation only), with no explanation of the difference.
- Why it matters: More paths mean more UI to keep in step (several of the bugs fixed in PR 40 were "planned keeps category" style differences). The "One time" tab inside a *recurring* form is a contradiction in terms.
- Evidence: RecurringScreen.kt:339 `Segmented(listOf(false to tr("Recurring"), true to tr("One time"))…`; Sheets.kt:140 `Segmented(listOf(false to tr("I'll pay"), true to tr("I'll get money"))…`.
- Fix: Keep + (with the date row) as *the* way to add anything dated. Remove "One time" from the recurring form. Let the Money add box open + pre-set to "Later, no date". Store future-dated edits as Planned too, or show them with Planned.
- Benefit: One mental model, less code.
- Complexity: M

### CONS-3: Adding and editing the same entry give two different layouts
- Category: Inconsistencies
- Priority: MEDIUM
- Status: Likely
- Confidence: high
- Files: EntrySheet.kt:415, EntrySheet.kt:651-681, EntrySheet.kt:690-760, EntrySheet.kt:781-786
- Problem: A *new* spend or income uses the "light" layout:
  - the keypad is always open;
  - account and date are folded into one "From Girokonto · today · Change" row;
  - the savings split and the recurring link sit under "More options…".

  *Editing* the very same entry (`light` is only `e is Entry.New`) shows a different layout:
  - inline "When" pills and "From" pill rows with 72 dp labels;
  - a grey "Hide number pad to see all options" handle;
  - no "Change" row.

  Move and Lent always use the long layout.
- Why it matters: Users learn one screen for adding and meet another for fixing a typo. It also doubles the layout paths to test on small phones.
- Evidence: `val light = e is Entry.New && (f.kind == TxKind.OUT || f.kind == TxKind.IN)` (EntrySheet.kt:415 and again 781); `if (isNewOrEdit && !folded) { … DateRow(…) }` (EntrySheet.kt:670-674).
- Fix: Use the light layout for editing spending and income too (keep Hide / Delete at the bottom). Optionally use it for Move as well, with "From → To · today · Change".
- Benefit: One add/edit screen.
- Complexity: S

### UX-6: Touch targets below 48 dp on main goal actions and several pickers
- Category: UI/UX
- Priority: MEDIUM
- Status: Likely
- Confidence: high
- Files: GoalsUi.kt:169-175, GoalsUi.kt:99, GoalsUi.kt:290-294, Components.kt:343-346, LookPreview.kt:46, CategoriesScreen.kt:224-229
- Problem:
  - The goal buttons "+ Put in", "Keep", "Spent", "Finish", and "Back" / "Delete" in Done goals use `SmallButton` with `heightIn(min = 32.dp)` and no `touch48()`.
  - The six goal colour dots are 32 dp with 10 dp gaps.
  - `RoundIcon` (flip rate ⇄ and today's rate ↻ on +) is 40 dp.
  - The Settings (i) preview buttons are 40 dp.
  - The Spent/Received switch cells on Categories › On + are about 52 × 40 dp.

  Everything else in the app consistently uses `touch48()` or 48 dp.
- Why it matters: The 32 dp buttons are the *only* way to put money into a goal, and they sit in a FlowRow 6 dp apart. Mis-taps (e.g. "Keep" instead of "+ Put in") move money.
- Evidence: `Modifier.clip(RoundedCornerShape(10.dp))…heightIn(min = 32.dp).padding(horizontal = 11.dp, vertical = 6.dp)` (GoalsUi.kt:172); `Box(Modifier.size(40.dp)…semanticsLabel(label).tap(onClick)` (Components.kt:344).
- Fix: Add `.touch48()` (or `heightIn(min = 48.dp)`) to SmallButton, RoundIcon and the TitleInfo (i). Make the colour dots 40 dp with a 48 dp hit area.
- Benefit: Fewer mis-taps, and it meets the Android 48 dp guideline.
- Complexity: S

### UX-7: TalkBack gaps on custom controls
- Category: UI/UX
- Priority: MEDIUM
- Status: Likely
- Confidence: high
- Files: SettingsScreen.kt:729, SettingsScreen.kt:683-688, SettingsScreen.kt:691-699, SettingsScreen.kt:268-283, GoalsUi.kt:259-267, GoalsUi.kt:290-294, RecurringScreen.kt:436-444, CategoriesScreen.kt:91-100, CategoriesScreen.kt:118, CashPockets.kt:280-282, LockScreen.kt:89-94, CalendarView.kt:293-312, SetupScreen.kt:221-234
- Problem:
  - **Settings fold sections:** `semanticsLabel(title)` replaces the summary, and the expanded/collapsed state is never announced. Help cards *do* set `stateDescription` (Help.kt:142), so the pattern exists but isn't reused.
  - **Switch rows without switch semantics:** `QuickSwitch` (calculator buttons, coloured icons) and the goal row "Keep it when it's full" have no role or state. `ToggleRow` has them.
  - **Choices without a selected state:** ColourChoice, the accent circles and the Setup `ModeCard` radio.
  - **Colour swatches:** every category colour circle is announced only as "Colour". Recurring colours and goal colours have no label at all.
  - **Category picture grid:** 30+ unlabeled icons.
  - **Cash +/−:** announced as "One more" / "One less" with no denomination, 15 times in a row.
  - **PIN dots:** no state ("2 of 4 digits"), and the error slot is not a live region.
  - **Year chart canvas:** no description. The donut has one (Charts.kt:91).
- Why it matters: Each piece is small, but together they make Settings, Categories, Goals and the cash count hard to use with TalkBack.
- Evidence:
  - `Row(Modifier.fillMaxWidth().tap(onToggle).semanticsLabel(title)…` (SettingsScreen.kt:729)
  - `IconButtonBox("plus", tr("One more"), …)` (CashPockets.kt:282)
  - `.semanticsLabel(if (cc == null) tr("Your colour") else tr("Colour"))` (CategoriesScreen.kt:118)
- Fix:
  - Reuse `ToggleRow`-style semantics in QuickSwitch and the goal switch row.
  - Add `selected` and `Role.RadioButton` to the colour and mode choices, and colour names ("Green", "Pink"…).
  - Labels: "One more 50 € bill"; `stateDescription` on FoldSection; a description on the year chart.
  - PIN dots: a `contentDescription` like "2 of 4 digits", and `liveRegion` on the error.
- Benefit: The app becomes usable with a screen reader.
- Complexity: S

### UX-8: Goal colours are the dark-mode palette and too pale on the light theme
- Category: UI/UX
- Priority: MEDIUM
- Status: Likely
- Confidence: high
- Files: GoalsUi.kt:55, Theme.kt:53-57, Rows.kt:77-85, GoalsUi.kt:133-136, SettingsScreen.kt:301-306
- Problem: `GOAL_COLORS = F472B6, 60A5FA, 4ADE80, FBBF24, A78BFA, 2DD4BF` are exactly the *dark-mode* values in `DARK_CAT`. `Palette.cat()` returns the colour unchanged in light mode, so these pastel colours are drawn on white. Contrast on white: 2.65, 2.54, 1.74, 1.67, 2.72 and 1.86 to 1. They are used for:
  - the goal ring progress arc (non-text, needs 3:1)
  - the flag badges and icons of goal entries in Recent
  - goal amounts in lists when Settings › Colours › Goal amounts = "Goal colour" (text, needs 4.5:1)
  - the Done-goals dot
- Why it matters: Yellow and green goal rings and amounts are barely visible on the light theme, which is the default when the phone is light.
- Evidence: GoalsUi.kt:55 vs Theme.kt:60-65 (the same hexes appear as dark variants); contrast computed with the WCAG formula.
- Fix: Store the base (light) colours (`0xFFDB2777, 0xFF2563EB, 0xFF16A34A, 0xFFA16207, 0xFF7C3AED, 0xFF0D9488`) and let `p.cat()` lighten them in dark mode, like categories. Migrate existing goals through `DARK_CAT` reversed.
- Benefit: Readable goals in both themes, and one colour system.
- Complexity: S

### UX-9: White text on mid-tone tiles fails contrast
- Category: UI/UX
- Priority: LOW
- Status: Potential (needs device check)
- Confidence: medium
- Files: HomeScreen.kt:521-524, HomeScreen.kt:446-459, RecurringScreen.kt:3 (REC_COLORS), RecurringScreen.kt:172-178, MoneyScreen.kt:298-302, Components.kt (ProgressBar), Sheets.kt:79
- Problem:
  - `inkOn()` picks white when a simple *non-linear* luminance is ≤ 0.6. The default payment colour #E91E63 gets white text (4.35:1). The default income colour #16A34A (REC_COLORS[5]) gets white text (3.3:1). These are used for the 15 sp SemiBold name and 13 sp due text on Coming up tiles, and for the recurring detail header.
  - Unchecked radio rings and tick circles use `dash` #A5A29A on white (2.55:1).
- Why it matters: Text under 4.5:1 is below WCAG AA. This affects the default colours, not only exotic ones.
- Evidence: `if (lum > 0.6f) Color(0xFF16171A) else Color.White` (HomeScreen.kt:523); computed ratios as stated.
- Fix: Use real WCAG contrast (`androidx.compose.ui.graphics.luminance()`), and pick dark ink when white is below 4.5. Darken the income default to #137A38. Use #8A8E96 or darker for unchecked rings.
- Benefit: Readable tiles.
- Complexity: S

### UX-10: Putting money into a goal is deep in the Money tab and can't be done from +
- Category: UI/UX
- Priority: MEDIUM
- Status: Suggestion
- Confidence: medium
- Files: MoneyScreen.kt:71-156, GoalsUi.kt:146-160, GoalsUi.kt:325-373, HomeScreen.kt:83-87
- Problem: Tap counts:
  - **Log a coffee:** + → 3 → , → 5 → 0 → Add = 6 taps, with no keyboard needed. This is good.
  - **Edit a recent entry:** Home → row → change → Save changes = 3 taps.
  - **Move money:** + → Move → amount → From/To pills (scrolled above the always-open pad) → Move = about 6–7 taps.
  - **Put 50 € into a goal:**
    1. Money tab.
    2. Scroll past Net worth, the Travel row, Accounts and Pay & cards.
    3. Tap the 32 dp "+ Put in".
    4. Type in the *system* keyboard.
    5. Pick From.
    6. Put in.

    That is 5 taps plus a scroll, there is no path from + or Home, and the pink "in goals" line on Home isn't tappable.
- Why it matters: PR 57 made goals hold their own money, so Put in becomes a frequent action. It is also the only money form with the system keyboard *and* an account picker (the + sheet uses the custom keypad).
- Evidence: Money order in MoneyScreen.kt:71-156; `if (inGoals > 0 && s.homeGoals) Row(Modifier.semanticsLabel(...` has no tap (HomeScreen.kt:84).
- Fix: Move "Goals" above "Accounts" or make it a collapsible top block. Make the Home "in goals" line open the goals. Optionally add "Goal" as a Move target on + ("Move → To: Japan trip").
- Benefit: Saving becomes as quick as spending.
- Complexity: M

### UX-11: Settings sprawl: about 86 controls, 37 of them about looks and remembered views
- Category: Product improvements
- Priority: MEDIUM
- Status: Suggestion (subjective; many were requested by the user)
- Confidence: high
- Files: SettingsScreen.kt:113-603, ViewsUi.kt:72-110, LookPreview.kt:41-85
- Problem: The count of controls on the Settings tab, from the code:

  | Place | Controls |
  |---|---|
  | top card | 4 |
  | quick card | 3 |
  | Live data | 1 |
  | Currency | 14 |
  | Colours | 8 |
  | Home and lists | 14 |
  | Screens | 15 (1 + 7 defaults + 7 "Remember this" pins) |
  | Adding entries | 4 |
  | Privacy | 7 |
  | Reminders | 3 |
  | Backup | 12 |
  | About | 1 |
  | **Total** | **≈ 86** |

  About 37 are appearance or view-memory (Colours, the look styles, Dates, the two roundings, calculator buttons, Screens).
  - Every look option is settable twice: an inline Segmented control *and* an (i) preview dialog that also changes the setting (SettingsScreen.kt:131-145 vs 402-436).
  - "Show hidden items" looks like a setting but is temporary screen state (`ui.showHidden`) that resets on restart (SettingsScreen.kt:454).
  - More per-feature settings live elsewhere: the account sheet (6), the Travel card (2), Categories › On + (2 × 47), cash (2).
- Why it matters: The user asked for "few settings, moderate customisation". The Screens section alone (a meta-setting about whether other settings are remembered) needs a paragraph to explain itself.
- Evidence: line ranges above; `ToggleRow(tr("Show hidden items")…, ui.showHidden, { ui.showHidden = !ui.showHidden })` (SettingsScreen.kt:454).
- Fix (proposal):
  - Merge Screens into one switch, "Remember where I was".
  - Drop the inline Segmented controls and keep only the visual preview pickers, inside one "Look" page.
  - Remove the Money summary style, Money lists style, Paid button style and FX list style (pick the better default for each).
  - Move "Show hidden items" to the lists where hidden items are (already there as "N hidden · Show").
  - Together this removes about 25 controls.
- Benefit: A shorter Settings tab and fewer code paths.
- Complexity: M

### CONS-4: Seven different sheet and dialog implementations
- Category: Inconsistencies
- Priority: MEDIUM
- Status: Likely
- Confidence: high
- Files: Components.kt:355-385, Components.kt:535-562, EntrySheet.kt:992-1010, GoalsUi.kt:179-189, LearnedWords.kt:94, LockScreen.kt:155-191, App.kt:309-319 (and about 10 AlertDialogs)
- Problem: The implementations are:
  - **`Sheet`:** a custom overlay with a slide animation and BackHandler, radius 28, 18 dp padding, handle.
  - **`BottomChoices`:** a Dialog, radius 28, 18 dp padding, handle, no slide.
  - **`BottomPanel`:** a Dialog, radius 28, **14 dp** padding, handle.
  - **`BottomForm` (goals):** a Dialog, **radius 24**, **no handle**, the only one with max width 560 dp. Its doc comment even says "like every other form in the app".
  - **LearnedWords:** a centred radius-24 card dialog.
  - **Material `AlertDialog`:** confirms, currency list, look previews, pause, fee, no-rate, safety copies, delete-all.
  - **Full-screen PIN dialogs.**

  Animation, scrim, side padding, corner radius and the handle differ between them.
- Why it matters: The goal sheets (new in PR 57) visibly don't match the + sheet and account sheet. Fixes like the tablet width cap only reached one of them.
- Evidence: GoalsUi.kt:176-178 doc "A form that comes up from the bottom like every other form in the app" next to `RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)` and no handle (GoalsUi.kt:184-186).
- Fix: One `BottomSheetScaffold`-like component (`Sheet`) with `modal` and `stacked` variants, a 560 dp max width and a handle. Route BottomPanel, BottomChoices and BottomForm through it.
- Benefit: Consistent look and behaviour, and one place for tablet and IME fixes.
- Complexity: M

### CONS-5: Inconsistent buttons, delete actions and "add" affordances
- Category: Inconsistencies
- Priority: MEDIUM
- Status: Likely
- Confidence: high
- Files: Components.kt:114-283, GoalsUi.kt:99 and 169-175, RecurringScreen.kt:517-522 and 223-234, MoneyScreen.kt:302-304 and 275-280 and 165-169 and 108-111, PayCards.kt:118-125, Sheets.kt:182-189 and 472-475, SettingsScreen.kt:780-789, HomeScreen.kt:266-273, CategoriesScreen.kt:160-170, App.kt:314
- Problem:
  - **Button styles:** at least nine. BigButton, SoftButton, TextButtonSmall, SmallButton (goals, 32 dp, radius 10), RecButton (a SoftButton that wraps), DialogChoice, the UpdLine outlined button, ItemRow's 40 dp accSoft "Paid" capsule, and the wrap-up "Put aside" hand-built column. Pills are also used as actions ("Pick a date", "+ Add").
  - **Delete:**
    - Half-width orange in Edit entry and recurring "End".
    - Full-width orange in the planned form, goal sheet, stock and category.
    - In Done goals, "Delete" is a plain grey SmallButton without the warning colour, which breaks the rule stated in App.kt:314 ("orange only for deleting or removing").
  - **Add affordances:** six styles.
    - Dashed muted box: "+ Add planned or owed money", "+ Add a payment or money in".
    - `SlimAdd` dashed with *accent* text: Pay & cards.
    - Centred accent text inside a card: "+ Add more money in", "+ Add a stock".
    - Left accent row: "+ Cash in another currency".
    - Header text button: "+ New goal", "Edit limits".
    - Dashed "New" tile: Categories.
- Why it matters: The visual language for "primary", "destructive" and "add" isn't learnable. New features keep inventing a new variant (SmallButton came with PR 57).
- Evidence: `SmallButton(tr("Delete"), filled = false) { vm.ask(…) }` (GoalsUi.kt:99) vs `SoftButton(tr("Delete"), Modifier.fillMaxWidth(), fg = p.warn)` (Sheets.kt:182).
- Fix:
  - Define four button roles (Primary = BigButton, Secondary = SoftButton, Tertiary = text, Danger = SoftButton with warn) and one "Add row" component (the dashed SlimAdd).
  - Replace SmallButton with a compact SoftButton of 40 dp visual / 48 dp hit area.
  - Always use warn for Delete.
- Benefit: A learnable UI.
- Complexity: M

### CONS-6: Spending shows in red on Home but in black on Budget and Chart
- Category: Inconsistencies
- Priority: MEDIUM
- Status: Likely
- Confidence: high
- Files: Rows.kt:94-114, HomeScreen.kt:415, CalendarView.kt:52 and 218-219, RecurringScreen.kt:183, MoneyScreen.kt:220, BudgetScreen.kt:114, BudgetMoney.kt:51 and 131-136, Charts.kt:52 and 143, Theme.kt:109-112
- Problem: The "Money out" colour (default red #B91C1C) is applied to:
  - Recent and Entries rows
  - Coming up
  - the Recurring list
  - planned rows on Money
  - Calendar amounts

  It is *not* applied to:
  - Budget category amounts (BudgetScreen.kt:114, plain text)
  - recurring-by-category totals (BudgetMoney.kt:51)
  - the Month-sum lines "Everyday spending −…" / "Recurring paid −…" (BudgetMoney.kt:131-132, plain text, while "Money in" in the same card is green)
  - the Chart's out total and bar amounts (Charts.kt:52 and 143)

  There are two more mismatches:
  - The Month-sum "Difference" and closed-month "Saved" use `p.pos` (always green) rather than the Money-in colour setting.
  - The over-budget red (#B91C1C) and the general warning orange (#B03A0B) are two near-identical red-oranges with different meanings.
- Why it matters: The same 4,50 € coffee appears red on Home and black on Budget. Users who switched Money in to Blue still see green in Budget.
- Evidence: lines above, e.g. `SumLine(tr("Everyday spending"), "−" + fmt.small(st.spentCents), p.text)` (BudgetMoney.kt:131) next to `SumLine(tr("Money in"), "+" + fmt.small(got), p.moneyIn)` (BudgetMoney.kt:130).
- Fix: Decide on one rule: signed amounts are coloured by in/out, and plain totals stay text colour. Apply it through a single `AmountText(cents, kind)` composable. Use `moneyIn` for "good" money differences, or keep `pos` only for "saved".
- Benefit: Colour carries one meaning.
- Complexity: S

### UX-12: Budget › Calendar stacks three segmented controls and changes how the month is picked
- Category: UI/UX
- Priority: LOW
- Status: Suggestion
- Confidence: medium
- Files: BudgetScreen.kt:69-78, CalendarView.kt:58, CalendarView.kt:71-75, CalendarView.kt:244-248
- Problem:
  - In Calendar view the top month picker (in the title row) is hidden (`if (ui.budgetView != 1)`). A *different* stepper appears below a second Segmented control "Day | Month | Year".
  - In Year view a third Segmented control "Tiles | Chart" follows. "Chart" now means a different thing than the Budget "Chart" two rows above.
  - List and Chart can't go past the current month, but the Calendar stepper can go into the future.
- Why it matters: Three rows of tabs before any content on a 360 dp phone, two "Chart" labels, and month navigation that moves around.
- Evidence: BudgetScreen.kt:69 and 78; CalendarView.kt:58 and 248.
- Fix: Keep one month stepper in the title row for all three views (in Calendar › Year it steps years). Rename the year toggle "Grid | Bars", or drop it (the Chart tab already exists).
- Benefit: Calmer Budget header.
- Complexity: S

### UX-13: Landscape and tablet: no width cap on main screens, and the lock screen and + sheet don't fit in landscape
- Category: UI/UX
- Priority: LOW
- Status: Potential (needs device check)
- Confidence: medium
- Files: AndroidManifest.xml:40, LockScreen.kt:85 and 100-102 and 133, EntrySheet.kt:788 and 289, HomeScreen.kt:131-134, BudgetScreen.kt:64-67, MoneyScreen.kt:55-58, SettingsScreen.kt:107-110
- Problem: Orientation is not locked.
  - **Lock screen:** a non-scrolling Column with the logo (56 dp), title, dots, and four key rows whose height comes from the width (aspect 1.25 at up to 380 dp, about 75 dp each, plus 12 dp). That is about 500 dp in total, against roughly 330 dp of landscape height, so the bottom rows and "Forgot PIN?" are clipped. The PIN setup and check dialogs are the same.
  - **+ sheet in landscape:** the keypad (180 dp) + header + BigButton + paddings fill the height. The `weight(1f)` area holding the amount and fields shrinks to about 0, so the amount scrolls out of sight while typing.
  - **Tablets:** Home, Budget, Money and Settings have no max width. Cards and rows stretch to full tablet width, and the Home account and Coming up tiles stay 148 dp / 138 dp. Only Setup (560 dp), the goal sheets (560 dp) and the PIN pad (380 dp) are capped.
- Why it matters: Locked out (keys clipped) in landscape is serious if it happens. Tablets look like a stretched phone.
- Evidence: LockScreen.kt:133 has no `verticalScroll`; `aspectRatio(1.25f)` at 102.
- Fix: Lock to portrait (`android:screenOrientation="portrait"`) as the cheap fix, or make the lock column scroll and size keys by `min(width, height)`. Wrap tab content in `Modifier.widthIn(max = 640.dp)` centred.
- Benefit: Works in every orientation.
- Complexity: S

### UX-14: Large font sizes clip the calendar, and 9.5 sp amounts are too small
- Category: UI/UX
- Priority: LOW
- Status: Potential (needs device check)
- Confidence: medium
- Files: CalendarView.kt:151 and 160-168, Components.kt:302 (InputField fixed 48 dp), HomeScreen.kt:149, HomeScreen.kt:451
- Problem:
  - Month-calendar day cells have a fixed `height(54.dp)` holding three text lines (11 sp + 2 × 9.5 sp), with `TextOverflow.Clip`. From about 1.3× system font the second amount is cut off, and amounts like "−1.234" in a 42 dp-wide cell are cut at the right.
  - 9.5 sp is below the common 11–12 sp minimum.
  - `InputField` is a fixed 48 dp height.
  - The Home account tiles (148 dp) and Coming up tiles (138 dp) are fixed widths, so names ellipsize early at large font.
- Why it matters: Readability for anyone using a larger system font.
- Evidence: `modifier.height(54.dp)` and `num(9.5.sp, …), overflow = TextOverflow.Clip` (CalendarView.kt:151 and 167).
- Fix: Use `heightIn(min = 54.dp)`, show one amount per cell (net), use at least 11 sp, `heightIn(min = 48.dp)` on InputField, and `widthIn(min = …)` on the tiles.
- Benefit: Works with accessibility font sizes.
- Complexity: S

### CONS-7: Account management is split over two different screens, with three ways to reorder
- Category: Inconsistencies
- Priority: LOW
- Status: Likely
- Confidence: high
- Files: Sheets.kt:387-560, Sheets.kt:565-690 (AccountsScreen), PayCards.kt:331-332, PayApps.kt:277
- Problem:
  - Tapping an account on Money opens the account sheet: savings mode, Counts for spending, Show on Home, Currency, Fee, Archive. You can't rename there.
  - "Manage" opens the Accounts page: rename, default, order, remove, archive, add. You can't change the currency there.
  - Archive is in both.
  - Reordering works three ways: accounts with ↑/↓ arrow buttons in the list, loyalty cards with "Move up" / "Move down" buttons inside each card's edit sheet, and pay apps by dragging in Edit mode.
- Why it matters: The user has to remember which screen holds which property of the same object.
- Evidence: Sheets.kt:582 "Tap an account to rename it…"; Sheets.kt:619 arrows; PayCards.kt:331; PayApps.kt:277 "Drag to reorder".
- Fix: Put rename and default into the account sheet (title tap or "Edit"). Make Manage a simple sortable list (drag everywhere, or arrows everywhere).
- Benefit: One place per object.
- Complexity: M

### CONS-8: Many ways to pick one option, and goal spending ignores the category switches
- Category: Inconsistencies
- Priority: LOW
- Status: Likely
- Confidence: high
- Files: EntrySheet.kt:1013-1050, MoneyInUi.kt:36-63, GoalsUi.kt:396-404, Components.kt:535-562, GoalsUi.kt:421-437, SetupScreen.kt:221-234, LookPreview.kt:55-85
- Problem:
  - **Categories:**
    - Spending on + uses a 4-column icon grid in a bottom panel, opened from a "Change" row.
    - Received on + uses inline chips.
    - Recurring, planned and cash-difference use inline chips.
    - Goal "Spent" uses inline chips listing *all* spending categories in full colour. It ignores the on/off switches from PR 58 (`Cats.spent`/`spentOff`) and the "Coloured category icons" setting (`catColor`).
  - **Radio styles:** three. A ring with a 6 dp border (BottomChoices, FillChoice), a filled accent disc with a white dot (Setup ModeCard), and tiles with a "✓" prefix (LookPreview).
- Why it matters: Switched-off categories reappear when spending from a goal. Similar choices look different on every screen.
- Evidence: GoalsUi.kt:396 `val cats = d.categories.filter { !it.isIncome }` and 404 `Pill(c.name, cat == c.id, c.icon, p.cat(c.color))` vs MoneyInUi.kt:55 `catColor(d, c)` with `Cats.spent(...)` used elsewhere.
- Fix: Use `CatPills(d, Cats.spent(d, cat), Cats.spentOff(d, cat), …)` in GoalSpendDialog. Pick one radio style. Consider the same grid picker for all spending-category choices.
- Benefit: The switches work everywhere, and choices look the same.
- Complexity: S

### CONS-9: Two hero cards for the same number, and a type and radius scale that isn't standardised
- Category: Inconsistencies
- Priority: LOW
- Status: Suggestion
- Confidence: medium
- Files: HomeScreen.kt:296-391, BudgetScreen.kt:122-171, all ui/*.kt
- Problem:
  - "Left to spend" is drawn twice, with different designs:
    - Home: "Left to spend in December", 44/38/32 sp by length, a 10 dp bar *with* a pace marker, two stat tiles. Tap opens Budget; the pencil opens the limit.
    - Budget: "Left this month", 40 sp fit, a 12 dp bar *without* a pace marker, an inline "Spent … Limit …" line. A tap *anywhere* on the card opens the limit editor.
  - Across ui/ there are **21 distinct corner radii** (1–28 dp, plus 99) and **14 font sizes**. Text mostly uses 12/13/14/15/16 sp (counts: 13 sp ×143, 12 sp ×112, 14 sp ×79, 15 sp ×64, 16 sp ×64). Neighbouring steps 1 sp apart give little hierarchy.
  - Card padding varies: 14/16/18/20. Page gaps vary: 12/14/16.
- Why it matters: The screens feel "almost the same" rather than one system. Every new feature picks numbers again.
- Evidence: `grep -oh "RoundedCornerShape([0-9.]*\.dp)" ui/*.kt | sort | uniq -c`; HomeScreen.kt:317 vs BudgetScreen.kt:141; BudgetScreen.kt:134 `.tap { ui.entry = Entry.Limit }`.
- Fix:
  - Make one `BudgetHero` composable used on both tabs (Budget can add the Spent/Limit line).
  - Define tokens: radii 8/12/16/20/28; type 12 caption, 14 body, 16 title, 20 heading, 28/40 display; spacing 4/8/12/16/24.
- Benefit: Visual calm, and faster design work.
- Complexity: M

### UX-15: Tapping a goal entry in Recent or Entries does nothing
- Category: UI/UX
- Priority: LOW
- Status: Likely
- Confidence: high
- Files: HomeScreen.kt:209, EntriesScreen.kt:73, Rows.kt:166-167
- Problem: Rows such as "Into goal: Japan trip" show the normal ripple but the click handler is `if (t.kind != TxKind.GOAL) ui.entry = Entry.Edit(t.id)`. Nothing opens and no message appears.
- Why it matters: It feels broken, and there is no way from the entry to the goal or to undo it.
- Evidence: quoted lines.
- Fix: Open the goal's Take out sheet, or show a toast "Change goal money in Money › Goals" with an "Open" action.
- Benefit: No dead taps.
- Complexity: S

### UX-16: The Money tab is long and repeats names that mean different things elsewhere
- Category: UI/UX
- Priority: LOW
- Status: Suggestion
- Confidence: medium
- Files: MoneyScreen.kt:53-281, BudgetMoney.kt:74-115, Tr.kt:435 and 643
- Problem:
  - The Money tab has up to 11 stacked blocks (net worth, travel, accounts, pay & cards, goals, done goals, money in, recurring, planned, owed, add).
  - "Money in" names three different things:
    - Money › Money in: recurring income definitions.
    - Budget › Money in: received this month.
    - Categories › Money in: categories.
  - Paychecks are listed under Money › Money in *and* inside the Recurring card, whose subtitle says "Subscriptions, rent, paychecks".
  - "Money coming to you" is "Schuldet dir" ("owes you") in German, but the section also holds expected tax refunds that nobody "owes".
- Why it matters: It is hard to scan, and the same name for different lists confuses.
- Evidence: MoneyScreen.kt:160 `SectionLabel(tr("Money in"))` vs BudgetMoney.kt:77 `SectionLabel(tr("Money in"))`; MoneyScreen.kt:194; Tr.kt:435.
- Fix:
  - Fold Money › Money in into the Recurring page (it already lists income).
  - Rename Budget's card "Received in December".
  - German: "Kommt noch rein" / "Erwartet".
  - Consider sub-tabs or collapsible sections on Money.
- Benefit: A shorter, clearer Money tab.
- Complexity: S

### UX-17: Categories page: the editor is at the top and the tiles you tap are below it
- Category: UI/UX
- Priority: LOW
- Status: Potential (needs device check)
- Confidence: medium
- Files: CategoriesScreen.kt:60-158 and 160-200
- Problem: The edit card (name, 30-icon grid, 12 colours, limit, delete) sits above the grid of up to 30+ category tiles. Tapping a tile lower down (`.tap { sel = cat.id }`) changes the editor, which is off-screen. There is no scroll-to-top or highlight. Adding a "New" tile creates "New category" and selects it, also off-screen.
- Why it matters: It looks as if nothing happened.
- Evidence: CategoriesScreen.kt:60 `var sel by remember…`, 178 `.tap { sel = cat.id }`, no scroll state handling.
- Fix: Open the editor in a sheet when a tile is tapped (it matches every other "edit X" in the app), or scroll to the top on selection.
- Benefit: Visible feedback.
- Complexity: S

### UX-18: German: a button text is cut off and one key has two translations
- Category: UI/UX
- Priority: LOW
- Status: Potential (needs device check)
- Confidence: medium
- Files: RecurringScreen.kt:454, Components.kt:271, Tr.kt:81, Tr.kt:974
- Problem:
  - The recurring form's button "Wiederkehrende Einnahme hinzufügen" (35 characters) goes into `BigButton` with `maxLines = 1`, `overflow = Ellipsis`, 16 sp Bold. On a 360 dp phone the text area is about 290 dp, so it ends "…hinzufü…".
  - The DE `hashMapOf` has the key "On +" twice ("Auf +" at Tr.kt:81 and "Bei +" at Tr.kt:974). The later one silently wins, so the Categories tab label may not be the intended word.
  - Otherwise German strings were checked carefully in earlier passes, and no other overflow was found in Segmented or nav labels.
- Why it matters: A truncated main button looks broken.
- Evidence: quoted lines; duplicate found by parsing Tr.kt.
- Fix: "Einnahme hinzufügen" (the form title already says "New money in"), and remove one "On +" entry (use `trAs` if two words are really needed). Add a unit test for duplicate DE keys.
- Benefit: Clean German UI.
- Complexity: S

---

## Not checked / limits
- The app was not run. Everything is reconstructed from code. Font metrics, actual clipping, IME behaviour, landscape and font scaling are estimates (marked Potential).
- Contrast ratios were computed from the hex values with the WCAG formula. Alpha-blended colours (accSoft and similar) were not measured.
- Not read line by line: PayApps.kt (only its structure), Currencies.kt (RatesScreen only skimmed), LearnedWords.kt, Icons.kt. The Reminders notification UI and the Updater dialogs were not reviewed.
- Earlier fixes (PR 40 "one dialog style" for confirms, the no-lone-word / no-split-label passes, German terms) were taken as done. CONS-4 is about the bottom-sheet implementations, not the confirm dialogs.
- Dead code I noticed (not a UX finding): `Entry.Goal` is never opened (EntrySheet.kt:364 and 887). `openRecurring(ui, s)` ignores `s` (RecurringScreen.kt:70). SETTINGS_ICONS has keys for rows that no longer exist ("Monthly savings goal", "Recurring payments in the Budget tab", "Include history in backups", "Update rates now"), so the Settings icon tiles appear on some rows but not on similar rows (e.g. "Hide amounts" has one, "Show money in goals", "Pay & cards", "App lock" and "Payment reminders" don't).
