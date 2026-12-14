# Interface inventory (C10) — SimpleWallet at 16f780a

Agent A04 (UI/UX + Languages). Built from source: `ui/App.kt` (tabs, `Page` enum, sheets mounted in `WalletApp`), `SettingsScreen.kt` (`SET_*` pages), `EntrySheet.kt` (`Entry` modes), every file in `ui/`, `Widget.kt`, `MoreWidgets.kt`, `CalcWidget.kt`, `res/layout`, `res/xml`, `AndroidManifest.xml`, `QuickAdd.kt`, `Reminders.kt`, `BudgetAlerts.kt`, `BillsNote.kt`, `QuickTile.kt`.

**Status:** `OK` = source read, nothing found (rung 5 unless noted) · `UX-nnn` = finding · `NC` = not checked, with reason.
**Rung:** 4 = German/English labels measured with the bundled Inter font in headless Chromium against widths read from source (`text-fit-results.md`); 5 = source only. Nothing here was seen in the running app (the app can't be built here).
**Priority:** everything added since round 3 (`git diff 9f591de HEAD -- app`) is checked element by element (sections H-I). Older screens are listed at screen level; their individual controls are in the raw appendix (`inventory-raw.tsv`, 684 rows with file:line) and are covered by the parent entry, or `NC` where stated.

Note on counts: the manifest declares **15** widget providers (not 18 as the map says): WalletWidget, WalletBigWidget, WalletRingWidget, SmallRingWidget, CatRingWidget, WeekRingWidget, GoalsWidget, CalcWidget, QuickLogWidget, CurrencyWidget, ComingWidget, RecentWidget, CashWidget, AccountsWidget, AccountsButtonsWidget. With their size variants they give 33 drawn layouts (section I).

## A. App shell, states and navigation

| ID | Element | Where | Status | Rung |
|---|---|---|---|---|
| SH-01 | Bottom nav: Home · Budget · (+) · Money · Settings | App.kt BottomNav | OK at 1.0 (Optionen 61/69 dp); UX-020 at 1.3 ("Optionen" ellipsized by 0.3 dp) | 4 |
| SH-02 | Round + (Log spending), on every tab/page | App.kt `plus()` | OK (content description "Log spending") | 5 |
| SH-03 | Side rail ≥ 840 dp (+ on top, same 4 tabs); pages capped 840 dp; sheets as 430 dp side panel | App.kt SideRail, Components.kt Sheet | OK (static); new sheets use `Sheet`/`BottomPanel` so they follow | 5 |
| SH-04 | Back: selection → page stack → tab → Home | App.kt BackHandler | OK | 5 |
| SH-05 | Toast bar with Undo / action (top while a sheet is open) | App.kt ToastBar | OK; text maxLines 4 + ellipsis | 5 |
| SH-06 | Confirm dialog (`vm.confirm`), danger words orange | App.kt | OK (DE danger words present) | 5 |
| SH-07 | Selection bar (edit many) replaces nav | ExportImport.kt SelectBar | see EI-01..05 | 5 |
| SH-08 | Save-failed banner | App.kt SaveFailedBanner | OK | 5 |
| ST-01 | First start: Setup screen (language, accounts, restore) | SetupScreen.kt | NC in detail (unchanged since round 3; round 3 covered it) | 5 |
| ST-02 | Tour (3 cards, Skip, Next/Start), replay from Help | Help.kt TourScreen | OK; tour text still true; does not mention new features (UX-002) | 5 |
| ST-03 | App lock screen (PIN, biometric) | LockScreen.kt | NC in detail (unchanged) | 5 |
| ST-04 | Recovery screen (wallet can't be read) | RecoveryScreen.kt | NC in detail (unchanged) | 5 |
| ST-05 | Restored half-typed draft reopens + | App.kt / EntryDraft | UX-018 (widget taps ignored while it is open) | 5 |
| ST-06 | Locked state on widgets: "Unlock to see"; calculator and Quick log stay usable | MoreWidgets.draw | OK (D-18); German message wraps with a lone word in a 2-cell widget (UX-020) | 4 |

## B. Tabs

| ID | Element | Status | Rung |
|---|---|---|---|
| HM-01 | Home: hero (left to spend), eye toggle, pace line, Free after bills line | NC in detail (older; round 3) | 5 |
| HM-02 | Home: "Check my data" card | OK | 5 |
| HM-03 | Home: cash bills to check card (Looks right / Change / Pick) | OK; rows equal (UnsureRow) | 4 |
| HM-04 | Home: bank-app payments card (Skip / Add, "and N more") | UX-009 (unequal buttons) | 4 |
| HM-05 | Home: Recent (category chips, tag filter, See all, long-press to select) | UX-002 (long-press undiscoverable) | 5 |
| HM-06 | Home: wide layout two columns | OK (static) | 5 |
| BU-01 | Budget: List · Chart · Calendar segmented | OK EN/DE 1.0 and 1.3 | 4 |
| BU-02 | Budget list: limits, split bar recurring/everyday, "Recurring X not counted · change in Settings" line | UX-003 (DE says "Einstellungen") | 4 |
| BU-03 | Budget › Chart: donut, month compare, Month review / Year review buttons | OK at 1.0 (Monatsrückblick 114/128 dp); 85 % at 1.3 (UX-020) | 4 |
| BU-04 | Budget › Calendar: Day · Week · Month · Year | OK EN/DE | 4 |
| BU-05 | Week view (new, PR #94): week strip, "vs last week" line, ‹ › with labels "Earlier"/"Later" | OK (labels translated, semantics on days) | 5 |
| BU-06 | Edit limits / category limit sheet | NC in detail (older) | 5 |
| MO-01 | Money: Accounts · Goals · Coming up (fitLabels) | OK EN/DE | 4 |
| MO-02 | Account cards → AccountSheet | NC in detail (older) | 5 |
| MO-03 | Goals list rows with "Money ▾" menu (new, PR #87) | see GM-01..03 | 4 |
| MO-04 | Pay & cards area (pay apps row, loyalty cards) | NC in detail (PR #61-era, unchanged) | 5 |
| MO-05 | Documents area (when switched on) | see DC-01..08 | 5 |
| MO-06 | Trip / travel mode card | NC in detail (older) | 5 |
| SE-01 | Settings tab: ? (Help), 7 group rows with one-line summaries, Hide amounts | UX-006 (German summaries end in "…") | 4 |

## C. Pages (`Page` enum)

| ID | Page | Reached from | Status | Rung |
|---|---|---|---|---|
| PG-01 | RECURRING | Money › Coming up › Recurring | NC in detail (older); contract badges see CT-01 | 5 |
| PG-02 | CATEGORIES | Settings › Categories › Categories | OK (direction tabs fit, fitLabels) | 4 |
| PG-03 | ACCOUNTS | Settings › Accounts & currency › Accounts | NC (older) | 5 |
| PG-04 | RATES | Settings › Accounts & currency › Exchange rates | NC (older) | 5 |
| PG-05 | CALC | Settings › Accounts & currency, Money, calculator widget, QuickAdd `calc` | NC (older) | 5 |
| PG-06 | ENTRIES | account, category, day, See all | long-press select: UX-002 | 5 |
| PG-07 | HELP | Settings › ?, Backup & about › Help | UX-002 (missing features, one stale path) | 5 |
| PG-08 | LEARNED | Settings › Categories › Learned words | OK | 5 |
| PG-09 | COMING | Home, Coming up widget, QuickAdd `coming` | NC (older) | 5 |
| PG-10 | SET_BUDGET | Settings › Budget | UX-010 ("My month starts" wraps to 2 lines, new PR #91) | 4 |
| PG-11 | SET_ACCOUNTS | Settings › Accounts & currency (Pay & cards, Documents switches) | OK (segmented fit) | 4 |
| PG-12 | SET_CATEGORIES | Settings › Categories (adding entries, bills guess mode, Cash bills on Home) | OK; IA note in UX-016 | 4 |
| PG-13 | SET_PRIVACY | Settings › Reminders & lock | OK at 1.0; 2 lines at 1.3 (UX-020) | 4 |
| PG-14 | SET_LOOK | Settings › Look (theme, Pure black, language, style, Wallpaper colours, Remember where I was, Customise…) | OK; contrast UX-015 | 4 |
| PG-15 | SET_CUSTOMISE | Look › Customise… | OK at 1.0 | 4 |
| PG-16 | SET_BACKUP | Settings › Backup & about | UX-016 (overloaded; bank notifications here) | 5 |
| PG-17 | SET_SHARE (new, PR #96) | Settings › Share with a partner | see PT-01..14 | 4 |

## D. Sheets and panels mounted in App.kt

| ID | Sheet | Status | Rung |
|---|---|---|---|
| SS-01 | EntrySheet modes: New (Spent/Received/Move/Lent; fromPlus, draft, amount+currency from calculator, category from Quick log, refundOf), Edit, SetBalance, Aside, Limit, CategoryLimit, Goal, PayCard | new parts see EX-, RF-, BR-; older modes NC in detail | 4/5 |
| SS-02 | AccountSheet | NC (older) | 5 |
| SS-03 | RecurringDetailSheet / RecurringFormSheet (contract end, notice, renew) | CT-01..03 | 4 |
| SS-04 | ItemFormSheet (owed: "I'll pay / I'll get money") | OK 1.0; 2 lines at 1.3 | 4 |
| SS-05 | StockPageSheet, TradeSheet, StockFormSheet (new) | TR-01..06 | 4 |
| SS-06 | GoalSheet (from widget/list) | NC (older) | 5 |
| SS-07 | CardFormSheet, PayAppSheet, CardShowScreen | NC (unchanged) | 5 |
| SS-08 | DocFormSheet, DocShowScreen (new) | DC-01..08 | 5 |
| SS-09 | GuessedBillsHost dialogs (new) | CB-01..07 | 4 |
| SS-10 | BottomPanel (generic small panel; title plain Text 18 sp) | UX-013 | 4 |
| SS-11 | BottomChoices (radio list) | OK | 5 |

## E-G. Dialogs, menus, gestures (whole app)

| ID | Element | Status | Rung |
|---|---|---|---|
| DL-01 | Confirm dialog (generic) | OK | 5 |
| DL-02 | Currency list / rate / picked list dialogs (Currencies.kt) | NC (older) | 5 |
| DL-03 | Other amount (AskFirstUi), Look info, Accent picker | NC (older) | 5 |
| DL-04 | Learned word dialog, recurring end dialog, account delete dialog | NC (older) | 5 |
| DL-05 | Settings: language switch, folder pick dialogs (3), safety-copy list | NC (older) | 5 |
| DL-06 | Cash pockets settle / save dialogs | NC (PR #65-#69 era; logic for A03) | 5 |
| DL-07 | Backup lock: set-up, change password, unlock (new) | BL-01..05 | 4 |
| DL-08 | I guessed the bills / I moved these bills (new) | CB-03, CB-04 | 4 |
| DL-09 | PIN set-up / PIN check (SheetDialog) | NC (older) | 5 |
| MN-01 | Coming up "+ Add" dropdown | NC (older) | 5 |
| MN-02 | Goal "Money ▾" dropdown (new) | GM-01..03 | 4 |
| GS-01 | Long-press entry row → selection (Home Recent, Entries) | UX-002 | 5 |
| GS-02 | Long-press favourite chip → unstar | UX-002, UX-014 | 5 |
| GS-03 | Long-press currency sign on + → make default | NC (older; Help mentions it) | 5 |
| GS-04 | Long-press Coming up row / Home category tiles | NC (older) | 5 |
| GS-05 | Swipe: tour pager, pay-app reorder drag, card show swipe | NC (older) | 5 |
| GS-06 | Review story tap zones (left third back, rest forward) | UX-014 | 5 |

## H. Features added since round 3 (element level)

### Cash bills on every entry (PRs #65, #68-#70)
| ID | Element | Status | Rung |
|---|---|---|---|
| CB-01 | Bills form: "Count your cash once first" (Count my cash now / Skip, add without bills) | OK (texts translated, EvenText) | 5 |
| CB-02 | Bills form: piece rows, + Coins, Change back + Change, status line, Skip I'll count later, Save "Your count stays right" | OK at 1.0 (status line plain Text, wraps) | 5 |
| CB-03 | "I guessed the bills" dialog: Later · Change · Looks right | OK fit (DE Später/Ändern/Passt); UX-009 (weight 1.2 makes the row unequal) | 4 |
| CB-04 | "I moved these bills" dialog (goal moves) | OK | 5 |
| CB-05 | Home / cash account "to check" rows (Looks right / Change / Pick) | OK | 4 |
| CB-06 | Notification "I guessed the bills: …" with Later / Change / Looks right; private public version when locked | OK (tr, lock-safe) | 5 |
| CB-07 | Settings › Categories: guess mode Ask me · Only Home · Trust it; Cash bills on Home switch | OK 1.0; 2 lines EN at 1.3 | 4 |

### Stocks and trades (PR #73)
| TR-01 | Stock page header + value + gain line | UX-012 (gain squeezed beside the text) | 4 |
| TR-02 | Buy · Sell · Dividend row | OK 1.0; UX-009 (plain Row; sizes differ at 1.3) | 4 |
| TR-03 | Sell with no shares → toast | OK | 5 |
| TR-04 | Trade sheet: shares, price ("Getting the price…"), "Moves X from Y first", fee and tax, Buy/Sell button | OK (static) | 5 |
| TR-05 | Dividend sheet: Cash in depot pill, Add +X | OK (static) | 5 |
| TR-06 | History rows (delete restores shares and cash) | OK (static) | 5 |
### Documents (PR #76)
| DC-01 | Settings switch "Documents" | OK; text says "Never in backups" (DE "Nie in Backups": UX-003) | 5 |
| DC-02 | Money › Documents list, + Add document | OK | 5 |
| DC-03 | Add document sheet: type pills, front/back photo, camera/gallery, Save on this phone | OK; errors toasted (camera, gallery, read, lock) | 5 |
| DC-04 | Unlock with biometric/PIN every time | OK | 5 |
| DC-05 | Viewer: front/back tabs, One more minute, closes after 1 min, Delete | OK (semantics roles present) | 5 |
| DC-06 | No screen lock → message | OK | 5 |
| DC-07 | Keystore key lost → "can't be opened anymore … Delete it and add it again" | OK (error state exists) | 5 |
| DC-08 | Wide layout | OK (full-screen) | 5 |
### Locked backups (PR #79)
| BL-01 | Switch "Lock backups with a password" | OK | 5 |
| BL-02 | Set-up dialog: password ×2, recovery key, Copy / Save as file, "I saved it · Turn on" | UX-004 ("Als Datei speichern" shrinks the row to 74 %; ellipsis at 1.3) | 4 |
| BL-03 | Change password dialog | OK | 5 |
| BL-04 | Unlock-on-restore dialog (password or recovery key) | OK | 5 |
| BL-05 | Weekly auto backups locked too; failure toast "Automatic backup didn't work" + Back up now | OK (error state exists) | 5 |
### Month / year review (PR #79)
| RV-01 | Budget › Chart buttons | OK 1.0 | 4 |
| RV-02 | Story cards (progress bar, Close, tap zones) | UX-014 (TalkBack can't step through) | 5 |
| RV-03 | Wide layout: full-screen dialog, no width cap | NC (not rendered); likely very wide lines on tablets | 5 |
### + sheet extras (PRs #89, #95)
| EX-01 | Chips: Note · Tag · Receipt · Favourite · Same price each time · Split | UX-011 (3 rows, lone "Aufteilen") | 4 |
| EX-02 | Note field (300 chars) | OK | 5 |
| EX-03 | Tag panel: new tag, known tags, sticky tag, remove "×" on chip | UX-014 ("×" has no label) | 5 |
| EX-04 | Receipt panel: Take a photo / Pick from Gallery; viewer Remove photo / Done; missing photo message | OK (fit 100/146 dp) | 4 |
| EX-05 | Split: rows with category pick, amount, remove (36 dp box), + Split again, over-amount warning | OK (remove box relies on Compose touch-target expansion) | 5 |
| EX-06 | Favourites and recent chips above the amount; hold to unstar | UX-002, UX-014 | 5 |
| EX-07 | Lent tab: I lent / I borrowed (borrowed, PR #91) | OK EN/DE | 4 |
### Refund link (PR #90)
| RF-01 | Received: "Refund for a purchase? Pick it" row | UX-005 (German cut with "…" at 1.0) | 4 |
| RF-02 | Purchase picker | OK (static) | 5 |
| RF-03 | Linked refund card ("↩ X back"), unlink | OK (static) | 5 |
| RF-04 | Refund category chip "Refund · lowers spending in X" | UX-005 (cut in EN and DE) | 4 |
| RF-05 | Edit purchase: "Got money back · add refund" | OK 1.0 (259/270 dp), cut at 1.3 | 4 |
### Month start, borrowed, contracts (PR #91)
| MS-01 | Settings › Budget › My month starts: 1st of the month · On a day · When pay arrives | UX-010 | 4 |
| BR-01 | Borrowed entries in lists ("Borrowed from X", "borrowed, not income") | OK (translated via sysTitle) | 5 |
| CT-01 | Recurring form: contract end pill, notice, renew 1 month / 12 months, "Cancel by …" line | OK EN/DE | 4 |
| CT-02 | Recurring cards: Cancel by / Price up badges | OK | 5 |
| CT-03 | Contract notification (only with Payment reminders on — the form says so) | OK | 5 |
### Export / import / edit many (PR #92)
| EI-01 | Selection bar: Clear, "N selected", sums, Category, Account, Delete | UX-007 (plural "1 Einträge") | 5 |
| EI-02 | Bulk Category picker / Move to account panel | OK | 5 |
| EI-03 | Export panel: months pills, Format Excel · CSV · PDF report, Include hidden, Export N entries | UX-011 (lone "Wählen…"), UX-007 | 4 |
| EI-04 | Export files: CSV/Excel headers and sheet names via tr (core Names); PDF via tr | OK (all have German); test gap UX-019 | 3/5 |
| EI-05 | Bank CSV import panel: account pills, found/new/duplicates, list, Add N entries; parse error message + Close | OK (error state exists) | 5 |
### Bank notifications, theme (PR #93)
| BN-01 | Settings switch "Payments from bank app notifications" → Android access screen | UX-016 (placement under Backup & about) | 5 |
| BN-02 | Home card, Skip/Add | UX-009 | 4 |
| TH-01 | Pure black | UX-015 | 4 (contrast computed) |
| TH-02 | Wallpaper colours (Android 12+) | OK (accent from Material You; contrast fine) | 5 |
### Goal "Money ▾" (PR #87)
| GM-01 | Money ▾ button (30 dp high, plain Row) | UX-014 (no button role) | 5 |
| GM-02 | Menu items with hint line (maxLines 1) | OK: all German hints fit (max 164/220 dp) | 4 |
| GM-03 | Auto / Reached chips beside the name | OK (name ellipsizes — user content) | 5 |
### Partner sharing (PR #96)
| PT-01 | Not paired: intro, Your name, Show my QR code (disabled until a name), Scan the other phone's code | OK | 5 |
| PT-02 | Scanner unavailable → "The scanner isn't available." | OK | 5 |
| PT-03 | Waiting: QR code, 4 pictures, Sync now, Cancel pairing | UX-001 (picture words clipped) | 4 |
| PT-04 | Code scanned panel: same 4 pictures? They don't match / They match | UX-001; UX-009 (plain Row, EN 1.3 sizes differ) | 4 |
| PT-05 | Paired card "Alexandra's phone", last synced | OK | 4 |
| PT-06 | How the phones talk: Nearby + Sync now | OK fit | 4 |
| PT-07 | Nearby permissions denied → toast | OK | 5 |
| PT-08 | Bluetooth off → toast with Settings action | OK | 5 |
| PT-09 | Nearby start failure / timeout / lost | UX-008 (start failure and "lost" give the same "try again" text) | 5 |
| PT-10 | Shared folder switch + picker | UX-008 (failures on start are silent; no last-sync line) | 5 |
| PT-11 | What X sees: per-account switches | OK | 5 |
| PT-12 | Shared budget: category pills | UX-015 (outlines in pure black) | 4 |
| PT-13 | Remove X's phone panel | UX-013 (title wraps with lone word in DE at 1.3) | 4 |
| PT-14 | Partner key missing (restore on new phone, Keystore reset) | UX-008 (Settings row says paired, page shows first-time pairing, nothing explains) | 5 |
| PT-15 | Sync panel "Mit dem Handy von X abgleichen" | UX-013 (lone "abgleichen" at 1.0) | 4 |

## I. Widgets (15 providers, 33 drawn layouts)

Owner launcher: 2 cells ≈ 100 dp, 4 ≈ 215, 5 ≈ 272, 2 rows ≈ 150 dp. Widgets draw with the launcher's system font (`sans-serif` / Roboto), not Inter; Inter (≈ 10 % wider) is used as an upper bound, so a "fits" is reliable and a "cut" is a likely-cut.

| ID | Provider (min size) | Size variants (SizeF) | Status | Rung |
|---|---|---|---|---|
| WG-01 | WalletWidget (250×40, resize ≥110) | 100×40 small · 150×40 small+days · 200×40 left strip | OK at 1.0 (DE title autosizes to ≈10 sp at 2 cells); cut at 1.3 | 4 |
| WG-02 | WalletBigWidget (250×110, resize ≥250) | one layout: Spend · Cash · Received | OK at 272 dp; needs 5 cells on owner's launcher (min 250 > 4 cells 215) | 4 |
| WG-03 | WalletRingWidget (250×110, fixed) | ring + Spend + | OK (static) | 5 |
| WG-04 | SmallRingWidget (90×110, fixed) | small ring, days | OK (static) | 5 |
| WG-05 | CatRingWidget (250×110) | 220×110 | NC text fit (category names user data) | 5 |
| WG-06 | WeekRingWidget (250×110) | 220×110 | OK (static) | 5 |
| WG-07 | GoalsWidget (250×110, resize 90×40-…×170) | 90×40 strip · 90×110 one · 180×40 strip+Set aside · 260×40 strip+icon · 150×110 list · 200×110 list+ | OK (static; "Zurücklegen" button wrap_content) | 5 |
| WG-08 | CalcWidget (250×110, resize 200×110-…×250) | 200×110 wide 1 pill · 250×110 wide 3 pills · 200×190 tall | OK (digits; "," decimal key German style) | 5 |
| WG-09 | QuickLogWidget (250×40, resize ≥200) | 200×40 three tiles · 250×40 four tiles | UX-017 (long category names at the 8 sp floor / "…") | 4 |
| WG-10 | CurrencyWidget (250×110, resize 200×40-…×170) | 200×40 strip · 260×40 strip+example · 200×110 converter or trip | OK (static) | 5 |
| WG-11 | ComingWidget (250×110, resize 200×40-…×250) | 200×40 next · 200×110 three · 200×200 week | OK (static) | 5 |
| WG-12 | RecentWidget (250×110, resize ≥220) | 220×110 | OK (static) | 5 |
| WG-13 | CashWidget (180×40, resize ≥90) | 90×40 small · 150×40 strip · wider strip with Count ("Zählen") | OK at 1.0 ("In deinem Geldbeutel" autosizes to ≈9.8 sp) | 4 |
| WG-14 | AccountsWidget (250×110) | 220×110 tiles | NC text fit (account names user data) | 5 |
| WG-15 | AccountsButtonsWidget (250×110) | 220×110 total, spendable, accounts, Move/Cash | OK (static) | 5 |
| WG-16 | Every money widget: locked ("Unlock to see") and empty ("Open the app to start", "No goals yet", …) | 40×40 message | UX-020 (DE message wraps with lone word in 2 cells) | 4 |
| WG-17 | Widget picker names/descriptions (values / values-de strings.xml) | — | OK (follow the phone's language, not the app's; German present) | 5 |

## J. Notifications, shortcuts, tile, deep links

| ID | Element | Status | Rung |
|---|---|---|---|
| NT-01 | Payment reminder (channel "Payment reminders"), Mark paid action, lock-safe public version | NC in detail (older; A01/A07) | 5 |
| NT-02 | Not marked paid yet (weekly) | NC (older) | 5 |
| NT-03 | Contract "Cancel X by …?" (new) | OK | 5 |
| NT-04 | Budget warning 80/100 %, Open Budget / Turn off | OK | 5 |
| NT-05 | Guessed bills (channel "Guessed bills") | OK | 5 |
| NT-06 | Channels named with tr() at creation | OK (renamed on next create) | 5 |
| SC-01 | App shortcuts: Log spending · Log cash · Received money (values-de present) | OK | 5 |
| QT-01 | Quick Settings tile "Log spending" + "X left" | OK (follows app language via readWallet) | 5 |
| QA-01 | QuickAdd actions: spend, cash, received, plus, budget, warnOff, home, money, calc, coming, move, goal:, edit:, log:, cat:, account: | OK; UX-018 (ignored while a draft is open) | 5 |

## K. Raw element appendix

`inventory-raw.tsv` lists every element call found in `ui/*.kt` (684 rows: 197 buttons, 132 messages/toasts, 87 pills, 51 segmented, 46 toggles, 35 headers, 33 nav rows, 30 icon buttons, 26 dialogs, 19 sheets, 15 long-press, 7 swipe, 4 menus, 2 choice lists), with file, line, composable, English and German label. Raw row *n* has ID `RAW-n` (line number in the file minus 1). Rows in the files of section H were read one by one; rows in older files are covered by their parent screen entry above or are `NC` with the reason given there.
