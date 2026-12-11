# A12 — Button-by-button inventory: app shell, Home, Budget, outside entry points

Agent A12 · prefix INV1 · audit_version 5 · baseline 9f591de · read-only, **from source** (the app cannot be built or run here; nothing below was seen on a screen).

Scope (app/src/main/java/app/simplewallet/): `ui/App.kt`, `ui/HomeScreen.kt`, `ui/BudgetScreen.kt`, `ui/BudgetMoney.kt`, `ui/Charts.kt`, `ui/CalendarView.kt`, `ui/ComingUpScreen.kt`, `ui/AskFirstUi.kt`, `ui/RecoveryScreen.kt`, `ui/LockScreen.kt`, `ui/Help.kt`, `ui/SetupScreen.kt`, `MainActivity.kt`, `QuickAdd.kt`, `Widget.kt`, `QuickTile.kt`, `Reminders.kt`, `BudgetAlerts.kt`, `AppLock.kt`, `Updater.kt` (+ its row in `SettingsScreen.kt:951-997`), `res/layout/widget_left.xml`, `res/xml/{widget_left_info,shortcuts}.xml`, `res/values(-de|-night)` widget/shortcut strings and colours, notification actions.

Followed outside scope (and why): `ui/Components.kt` (what `tap`, `Pill`, `Segmented`, `Sheet`, `TextButtonSmall`, `ToggleRow` do for size and TalkBack), `ui/EntrySheet.kt:207-270` (how the + sheet reacts to a new `ui.entry`), `WalletViewModel.kt` (`update`, `remember`, toasts, recovery functions), core `Ops`, `AskFirst`, `HomeWidget`, `Calendar`, `Ledger` (targets of the buttons).

## Method

1. Read every composable in scope top to bottom; listed every interactive element, every screen/sheet/dialog/menu, back handling, empty/error states.
2. Followed each handler to the vm/core function and checked arguments (ids, month, account), the toast/Undo path (`WalletViewModel.update` keeps a whole-data snapshot; Undo = `set(before)`), guards, rotation (`MainActivity` handles config changes itself, so `Ui` survives rotation; process death only restores `EntryDraft` and `rememberSaveable` values).
3. Labels: every `tr()`/`trAs()` string in the scope files was looked up in the `DE` map of `ui/Tr.kt` with a script (400 calls, 0 missing; the map's later duplicate keys win, as in `hashMapOf`). Script: `/tmp/A12-scripts/trcheck.py` (appendix A).
4. Fit: widths measured from the app's own Inter TTFs (`res/font/inter_*.ttf`, fontTools advance widths, tabular figures where `num()` is used) at font scale 1.0 on the owner's 360 dp phone. Script: `/tmp/A12-scripts/w.py` (appendix A). This is a model of Compose text measuring, not a screenshot.
5. Core behaviour behind two buttons was run in a JVM scratch test (appendix B, 2/2 pass).

Legend for the Result column: **OK** = traced, nothing wrong found; **INV1-nn** = new finding below; other ids = existing finding (FINDINGS.json / A11) re-checked against today's code and still true; *note* = small remark, not worth a finding.

## (a) Inventory

### 1. App shell — `ui/App.kt`

| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| Recovery gate (locked → LockScreen, else RecoveryScreen + toast) | App.kt:270-278 | `vm.recovery` | OK | — |
| Setup gate | App.kt:279-286 | `SetupScreen` | OK (quick actions wait until set up) | — |
| Lock gate: nothing drawn while locked | App.kt:288-291 | `LockScreen` | **INV1-02** (every sheet leaves composition; the + sheet's typed form is lost) | — |
| Tour gate / replay from Help | App.kt:293-296 | `vm.remember{tourSeen}` / `ui.tourAgain=false` | OK | — |
| Quick-action consumer (widget/tile/shortcut/notification) | App.kt:298-299 | `QuickAdd.open` | **INV1-02**, **INV1-03** | — |
| Side rail (≥840 dp) | App.kt:303-305, 417-438 | `ui.go(tab)` | OK (M3 NavigationRailItem announces selected) | Start / Budget / Geld / Optionen |
| Page router (16 pages) | App.kt:311-334 | page composables | OK | — |
| Bottom nav item ×4 | App.kt:386-397, 454-463 | `ui.go(tab)` | UX-008 (no selected state for TalkBack; still true: plain `tap`, no `selected` semantics) | Home/Start, Budget, Money/Geld, Settings/Optionen (fit: 53 dp needed of 69 dp) |
| Round + (bottom bar) | App.kt:388-395 | `plus()` → `Entry.New(fromPlus=true)` | OK (56 dp, label "Log spending") | Log spending / Ausgabe erfassen |
| Round + (rail) | App.kt:423-428 | same | OK | same |
| Bottom bar hidden while keyboard open | App.kt:338 | `isImeVisible` | OK | — |
| Back: page → previous page/tab; tab → Home; Home → leaves app | App.kt:341-342, 105-112 | `ui.page=null` (pops `pageParents`) | OK (sheets register later `BackHandler`s and win) | — |
| Toast bar (tap to dismiss) | App.kt:466-493 | `vm.dismissToast` | OK (48 dp, top while a sheet is open) | — |
| Toast action button | App.kt:480-484 | `go()` | OK | — |
| Toast Undo | App.kt:485-489 | `vm.undoToast()` → `set(before)` | OK (any later `update`/`remember` withdraws Undo, WalletViewModel.kt:509, 539) | Undo / Rückgängig |
| Confirm dialog Yes / Cancel | App.kt:356-366 | `q.action()` | OK (warn colour via DANGER_WORDS in both languages) | Cancel / Abbrechen |
| Save-failed banner "Try again" | RecoveryScreen.kt:152-169 | `vm.retrySave()` | OK (48 dp) | Try again / Nochmal versuchen |
| Masked amounts in toasts | App.kt:175-191, 479 | `maskAmounts` | OK | — |

### 2. Home — `ui/HomeScreen.kt`

| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| Currency calculator chip (if on) | HomeScreen.kt:108-118 | `ui.page = CALC` | OK (touch48, labelled) | Currency calculator / Währungsrechner |
| Eye (hide/show amounts) | HomeScreen.kt:119-121 | `vm.update{hideAmounts=!…}` | **INV1-07** (no on/off state for TalkBack); *note*: an update without message also withdraws a pending Undo | Hide or show amounts / Beträge aus- oder einblenden |
| Ask-first cards | HomeScreen.kt:125 | see §3 | — | — |
| Wrap-up "Set aside" | HomeScreen.kt:295-303 | `Ops.applyWrapUp(d, w, today)` → `putAside(defaultAccount)` | PROD-108 (only default account) ; amount/toast right; 48 dp, equal width with partner | Set aside / Zurücklegen (86 dp of 144 dp) |
| Wrap-up "Not now" / "Got it" | HomeScreen.kt:304-306 | `Ops.dismissWrapUp` | **INV1-04** ("Not now" closes it for good) | Not now / Später; Got it / Verstanden |
| "Received money now has categories": Undo / See them / Got it | HomeScreen.kt:262-280 | `MoneyIn.undo` / `showEntries(txIds)` / `inSorted = {}` | ADD-02 (German cut) ; logic OK | Rückgängig / Ansehen / Verstanden |
| Missing-rate banner → Set rates | HomeScreen.kt:131-136 | `ui.page = RATES` | OK | Set rates / Kurse festlegen |
| Hero card (tap → Budget tab) | HomeScreen.kt:354 | `ui.go(BUDGET)` | OK ; meaning of the number: PROD-101 | Left to spend in %s / Noch übrig im %s |
| Hero pencil | HomeScreen.kt:360 | `ui.entry = Entry.Limit` | OK (40 dp drawn, 48 dp target) | Change the limit / Limit ändern |
| Hero "Turn off" travel | HomeScreen.kt:358-359 | `askEndTrip` → confirm → `Ops.setTravel(false)` | OK (same function as Money's switch, MoneyScreen.kt:536-545) | Turn off / Ausschalten |
| Trip / Month pills | HomeScreen.kt:347-352 | local `showMonth` (rememberSaveable) | OK ; trip numbers RED-03 | Trip € / Reise €, Month € / Monat € |
| Account cards: tap / hold | HomeScreen.kt:141-155 | `ui.accountOpen=a.id` / `ui.page=ACCOUNTS` | OK (archived and hidden-from-Home filtered); *note*: long-press has no TalkBack label | — |
| Recent "See all" | HomeScreen.kt:162 | `ui.showAllRecent=true` | OK | See all / Alle ansehen |
| Recent search field | HomeScreen.kt:167 | `ui.query` (title + category + account) | OK (no clear button; query kept when leaving Home) | Search, e.g. Amazon or Fuel |
| Recent category pills (All + used) | HomeScreen.kt:171-174 | `ui.recentCat` | OK (Pill semantics selected) | All / Alle |
| Recent row | HomeScreen.kt:205 | `ui.entry = Entry.Edit(t.id)` (not for GOAL) | UX-011 (goal rows look tappable, do nothing) | — |
| Recent empty state | HomeScreen.kt:177-189 | text | **INV1-08** ("Everything here is hidden." when nothing is hidden) | — |
| "Show less" | HomeScreen.kt:218-220 | resets query + category | OK | Show less / Weniger |
| "N hidden · Show" / "Hide the N again" | HomeScreen.kt:222-224 | `ui.showHidden` (shared with Settings, Money, Entries, Coming up) | **INV1-08** (count includes future-dated entries that Show can't reveal) | %s hidden · Show / %s ausgeblendet · Zeigen |
| Coming up "See all" / "See all N" | HomeScreen.kt:457, 518 | `ui.page = COMING` | ARC-08 (own list; N ≠ page) | See all / Alle ansehen |
| Coming up row (3 styles) — entry / recurring / planned / owed | HomeScreen.kt:426-442, 462-516 | `Entry.Edit` / `recurringOpen` / `ItemForm.edit` | OK ids right; CODE-03 (paused recurring shown) ; *note*: "· tap to mark done" sub-texts (l. 421-422) are never drawn in any style (DATES shows only due/account), so dead text | — |
| Month summary card + "Open" (wide only) | HomeScreen.kt:524-543 | `budgetMonth=null; go(BUDGET)` | OK (same `monthStats` base as Budget's "so far" card) | Open / Öffnen |
| Recurring card | HomeScreen.kt:555-587 | `openRecurring` → `Page.RECURRING` | OK | Recurring payments / Wiederkehrende Zahlungen |
| Two-column layout (wide) | HomeScreen.kt:238-243 | — | OK | — |

### 3. Ask-first cards — `ui/AskFirstUi.kt`

| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| "Yes, 1.800,00 €" | AskFirstUi.kt:68-70 | `AskFirst.confirm(d, r.id, today)` | OK (books once on its due day, moves nextDate; Undo snapshot) | Yes, %s / Ja, %s (116 dp, fits) |
| "Different amount" | AskFirstUi.kt:73 | opens dialog | OK (ADD-03 at 1.3×) | Anderer Betrag (104 of ~116 dp) |
| "Not yet" | AskFirstUi.kt:74-76 | `AskFirst.notYet` → askAgain = tomorrow | OK | Noch nicht |
| "N more waiting" | AskFirstUi.kt:40-42 | local `all` | OK | %s weitere warten |
| Dialog amount field | AskFirstUi.kt:94-95 | digits , . only; `Money.parse` | ADD-06 (no length limit) ; foreign-currency symbol shown | Amount in % s |
| Dialog "Book it" | AskFirstUi.kt:99-107 | `AskFirst.confirm(..., c)` only if > 0 | OK (greyed but still tappable, no-op) | Book it / Buchen |
| Dialog Cancel / outside tap | AskFirstUi.kt:90, 108 | close | OK | Abbrechen |

### 4. Coming up page — `ui/ComingUpScreen.kt` (also Money › Coming up)

| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| Back | ComingUpScreen.kt:58 | `ui.page = null` | OK | Back / Zurück |
| "+ Add" pill → menu | ComingUpScreen.kt:65-87 | DropdownMenu | **INV1-07** (Pill(on=true) announced as "selected") ; UX-006 (two Add patterns) | + Add / + Hinzufügen |
| Menu: Planned payment | :73 | `ItemForm.new(defaultAccount)` | OK | Geplante Zahlung · Ich zahle |
| Menu: Expected money | :74 | `ItemForm.new(..).copy(owed=true)` | OK | Erwartetes Geld · Ich bekomme |
| Menu: Recurring | :75 | `RecurringForm.new(acct, today)` | OK | Wiederkehrend · jeden Monat… |
| Menu: Owed to you | :76 | `Entry.New(LEND)` (+ sheet) | OK (same path as + › Lent) | Schuldet dir · Ich habe verliehen |
| Row tap by kind | ComingUpScreen.kt:152-159 | Edit / recurringOpen / ItemForm.edit (planned or owed) | OK (looks up current object by id, no stale capture) | — |
| Empty state | :98-101 | text | OK | — |
| Hidden items | :97 | `ui.showHidden` | *note*: follows the app-wide Show hidden switch; Home's card always hides them (ARC-08) | — |

### 5. Budget › List — `ui/BudgetScreen.kt`, `ui/BudgetMoney.kt`

| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| Month ‹ › (List and Chart only) | BudgetScreen.kt:69-73 | `ui.budgetMonth = months[idx∓1]` | OK range-guarded; **INV1-07** (at the ends still an action, only alpha 0.3, no disabled state) | Earlier month / Früherer Monat |
| List / Chart / Calendar segmented | BudgetScreen.kt:78 | `ui.budgetView` (remembered per Settings › Screens) | OK (Role.Tab + selected) ; UX-017 ("Chart" twice) | Liste / Diagramm / Kalender |
| Closed month card (Spent/Limit/Saved) | BudgetScreen.kt:88-102 | `monthStats(month)` | ARC-03 / LOGIC-001 ("today's limit"), LOGIC-011 (Saved) | %s is closed · read only / %s ist abgeschlossen |
| Closed month category row | BudgetScreen.kt:110 | `showEntries(category, month)` | OK (right month range) | — |
| Limit card (tap) + pencil | BudgetScreen.kt:131-139 | `ui.entry = Entry.Limit` | OK | Change the limit / Limit ändern |
| "Spent … / Limit|Keep at least …" line | BudgetScreen.kt:146-153 | text | **INV1-01** (German Keep mode: spent amount gets no width; recurring-counted text clipped) | Spent / Ausgegeben; Keep at least / Mindestens behalten |
| 3-stat line when Every-month goals exist | BudgetScreen.kt:154-160 | `Goals.progress` | OK (FitLine shrinks; labels wrap by word) | Diesen Monat gespart |
| "Recurring … not counted · change in Settings" | BudgetScreen.kt:163-170 | text | UX-012 (path wording) | — |
| "Edit limits" | BudgetScreen.kt:173 | `ui.page = CATEGORIES` | OK | Limits bearbeiten |
| Category bar row | BudgetScreen.kt:182 | `showEntries(cat, month)` | OK | — |
| Recurring-by-category rows | BudgetMoney.kt:57 | `openRecurring` | OK ; LOGIC-016/018 (contents) | ↻ Wiederkehrend · … |
| Money in "All" | BudgetMoney.kt:77; BudgetScreen.kt:60 | `showEntries(txIds IN, !refund, month)` | OK (same filter as the card) | All / Alle |
| Money in rows | BudgetMoney.kt:103-115 | not tappable | *note* (Out rows are tappable, In rows are not) ; LOGIC-019 | — |
| Month sum card | BudgetMoney.kt:122-143 | text | OK (same base as Home's wide card) ; *note*: says "so far" for closed months too | %s so far / %s bisher |
| Back on Budget tab | App.kt:342 | → Home; leaving resets month (Ui.leftBudget) | OK | — |

### 6. Budget › Chart — `ui/Charts.kt`

| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| Out donut + compare line | Charts.kt:54-58, 93-127 | `monthStats(m)` vs `m-1` | RED-04 (partial month vs full month) ; donut has a TalkBack summary | Geld raus |
| Recurring bar row | Charts.kt:60 | `openRecurring` | OK | Wiederkehrend ↻ |
| Category bar rows (this and last month only) | Charts.kt:62-65 | `showEntries(cat, m)` | OK (for "only last month" rows the list for month m is empty by construction — *note*) | — |
| In donut + bars | Charts.kt:70-87 | not tappable | *note* (inconsistent with Out) | Geld rein |
| Empty states | Charts.kt:51-53, 76-79 | text | OK | — |

### 7. Budget › Calendar — `ui/CalendarView.kt`

| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| Day / Month / Year segmented | CalendarView.kt:58 | `ui.calMode` | OK | Tag / Monat / Jahr |
| Step ‹ › (day, month, year) | CalendarView.kt:67-77, 114-115, 185, 247 | `calDay/calMonth/calYear ±1` | OK (unbounded; calMonth is the shared Budget month) | Früher / Später |
| Day cell (tap toggles pick) | CalendarView.kt:147-170 | `ui.calPicked` | UX-017 (9.5 sp) ; **INV1-07** (42 dp wide; English TalkBack date "Monday 3. December") | — |
| Picked day "See entries" | CalendarView.kt:141, 203 | `showEntries(day)` | OK (only when booked items exist) | Einträge ansehen |
| Day view "See entries" | CalendarView.kt:188 | same | OK | — |
| Day list rows | CalendarView.kt:206-233 | not tappable | *note* (planned/recurring items can't be opened from the calendar) | — |
| Year Tiles / Chart | CalendarView.kt:248 | `ui.calYearChart` | UX-017 | Kacheln / Diagramm |
| Month tile → Month view | CalendarView.kt:254-256 | `calMonth=m; calMode=1` | OK | — |
| Year chart, Highest / Average | CalendarView.kt:261-268 | text | OK (always 12 months, `maxOf` safe) | — |

### 8. Recovery — `ui/RecoveryScreen.kt`

| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| "Use the copy from …" (recommended) | RecoveryScreen.kt:79-89 | `vm.recoverFromCopy()` → `recoverWith` → `importText(fromSetup=true)` | OK (Undo removed) ; *note*: toast then says "Backup restored" for a safety copy | Kopie von %s verwenden (empfohlen) |
| Restore a backup file | :90-91 | picker → `recoverWith` | OK (20 MB cap) | Sicherungsdatei wiederherstellen |
| Send me the broken file | :92-102 | `brokenForSharing` → share sheet (lock grace set) | OK | Defekte Datei senden |
| Open it anyway (partial) | :104-105 | `recoverOpenAnyway` | OK | Trotzdem öffnen |
| Start fresh → dialog → Start fresh / Cancel | :106-119 | `recoverFresh` | OK (asks first; warn colour) | Neu anfangen |
| "kept under Settings › Backup" | :108 | text | CODE-04 family (row is now "Backup & about"); PERF-10 | Optionen › Sicherung |
| While locked | App.kt:272 | LockScreen first | OK | — |

### 9. Lock — `ui/LockScreen.kt`, `AppLock.kt`, `MainActivity.kt`

| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| Digit keys 0-9 | LockScreen.kt:106-111 | `lock.tryPin` at 4 digits | OK (lockout respected; 5 wrong → 30 s … 15 min) ; UX-009 (landscape) ; PERF-13 | — |
| Delete key | LockScreen.kt:105 | drop last digit | OK (labelled) | Delete / Löschen |
| Fingerprint key + auto prompt | LockScreen.kt:104, 130; MainActivity.kt:70-82 | `BiometricPrompt` → `lock.unlock()` | OK ; *note*: dots don't announce how many digits are typed | Use fingerprint / Fingerabdruck nutzen |
| "Forgot PIN?" | LockScreen.kt:149; MainActivity.kt:85-92 | device credential → `lock.turnOff()` | OK ; toast path CODE-04 | PIN vergessen? |
| No screen lock note | LockScreen.kt:146-148 | text | OK | — |
| PIN setup dialog (twice, Cancel) | LockScreen.kt:155-171 | `onDone(pin)` | OK | Wähle eine 4-stellige PIN |
| PIN check dialog (Cancel) | LockScreen.kt:175-194 | `lock.checkPin` (keeps locked state; `onUnlock` only replays a pending Mark paid, which is cleared after use) | OK | Um die App-Sperre zu ändern |
| Lock/unlock lifecycle | MainActivity.kt:48-59; AppLock.kt:101-113 | `left()` / `cameBack()` | OK ; **INV1-02** (what locking does to an open + sheet) | — |
| Pending "Mark paid" while locked | MainActivity.kt:95-111 | waits for `onUnlock` unless "pay without unlocking" | OK (I could not show a bypass; see limitations) ; PERF-1, PERF-3, CODE-05 still open | — |

### 10. Help and tour — `ui/Help.kt`

| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| Tour Skip | Help.kt:67 | `onDone` (tourSeen) | OK | Überspringen |
| Tour pager swipe / Next / Start | Help.kt:69, 89 | pager / `onDone` | OK (step dots announced "Step n of 3") | Weiter / Start |
| Tour Back | Help.kt:64 | previous card; on card 1 = done for good | OK (same as Skip) | — |
| Help back | Help.kt:125 | `ui.page = null` (returns to Settings page via stack) | OK | — |
| Help search | Help.kt:126-130 | filters EN or DE text | OK | Hilfe durchsuchen |
| FAQ card ×17 (expand/collapse) | Help.kt:131-144 | local set | OK (Role.Button + Expanded/Collapsed) ; texts: CODE-04 / UX-012 / PROD-111 / PROD-104 | — |
| "Show the tour again" | Help.kt:146-152 | `ui.tourAgain = true` | OK (comes back to Help) | Rundgang noch einmal ansehen |

### 11. Setup — `ui/SetupScreen.kt`

| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| English / Deutsch | SetupScreen.kt:122-124 | `vm.update(undoable=false){language + category names}` | OK | — |
| Main currency pill → list dialog | :127-131 | `settings.currency = code` | OK ; **INV1-07** (Pill(on=true) "selected") | Hauptwährung |
| Restore from a backup | :135-146 | picker → `importText(fromSetup=true)` | OK | Sicherung laden |
| Number of accounts − / + | :154-158 | remove last row / add (max 12) | OK ; *note*: − removes the last row even if filled, no confirm | Ein Konto weniger / mehr |
| Row remove × | :171 | `rows.removeAt(i)` | OK (labelled with row number) | Konto %s entfernen |
| Row name field | :173 | auto name unless typed | OK | (oder eigener Name) |
| Row type segmented (5) | :174 | `r.type` | OK (fitLabels) ; ADD-03 at 1.3× | Alltag … |
| Row balance field | :176-177 | `Money.parse`, card → negative | OK (inline error) ; ADD-06 | — |
| Next | :183 | step 1 if names, amounts ok and a non-card account | OK | Weiter |
| Spend up to / Keep at least cards | :187-194, 221-235 | local `mode` | **INV1-07** (radio state not exposed) ; PROD-101 / PROD-107 | Höchstens ausgeben / Mindestens behalten |
| Amount field + hint | :195-206 | `Money.parse` | OK | — |
| Back / Start | :208-214 | `step=0` / `Ops.finishSetup` | OK (equal width 56 dp) | Zurück / Start |
| System Back on step 2 | :99 | `step = 0` | OK | — |
| Rotation / process death | :87-97 | rememberSaveable incl. rows | OK | — |

### 12. Outside entry points — widget, tile, shortcuts, notifications

| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| Widget body tap | Widget.kt:92 | `QUICK_budget` → `ui.go(BUDGET)` after unlock | OK ; PERF-12 (title under lock), UX-015 (DE fit), ARC-05 (numbers from file, no travel/trip view) | Noch übrig im %s |
| Widget + | Widget.kt:91-93; widget_left.xml:66-73 | `QUICK_plus` → `Entry.New(fromPlus=true)` | OK (48 dp, labelled) ; **INV1-02** when another entry is open | New entry / Neuer Eintrag |
| Widget colours | values(-night)/colors.xml | system night mode, not the app's theme setting | *note* | — |
| Quick Settings tile tap | QuickTile.kt:46-51 | `QUICK_spend` → `Entry.New(OUT)` | **INV1-02** (replaces an open + entry without asking) ; PERF-6 | Ausgabe erfassen |
| Tile subtitle "412 € left" | QuickTile.kt:22-41 | `HomeWidget.info` | OK (hidden when locked/hidden) ; ARC-05 | %s übrig |
| Shortcut "Log spending" | shortcuts.xml:4-15 | `quickAdd=spend` | **INV1-06** (static shortcut start resets the app) | Ausgabe erfassen |
| Shortcut "Log cash" | shortcuts.xml:16-27; QuickAdd.kt:62 | `Entry.New(OUT, cashAccountId)` | **INV1-03** (no cash account → bank account, silently) ; INV1-06 | Bargeld erfassen |
| Shortcut "Received money" | shortcuts.xml:28-39 | `Entry.New(IN)` | OK ; INV1-06 | Geld erhalten |
| Reminder note tap | Reminders.kt:137, 143 | opens app | OK | — |
| Reminder "Mark paid" | Reminders.kt:146-150; MainActivity.kt:95-111 | `Ops.payPlanned(id)` with toast + Undo | PERF-1 (request code collision), PERF-3, CODE-05, RED-06 | Als bezahlt markieren |
| Reminder "Snooze 3 h" | Reminders.kt:151, 157-165, 186 | alarm → `show()` again | **INV1-05** (re-shown without checking it is still open) | In 3 Std. erinnern |
| Reminder texts | Reminders.kt:106-124 | — | ARC-10 (ask-first "booked on its day") | — |
| Budget warning tap / "Open Budget" | BudgetAlerts.kt:181-182 | `QUICK_budget` | OK | Budget öffnen |
| Budget warning "Turn off" | BudgetAlerts.kt:183; QuickAdd.kt:66 | `budgetWarnOn=false` with Undo, after unlock | UX-016 (vague, shared channel) ; LOGIC-003 | Ausschalten |
| Notification permission ask | MainActivity.kt:122-141 | once after setup + tour | OK | — |

### 13. Updater row (Settings › Backup & about) — `Updater.kt`, `SettingsScreen.kt:951-997`

| Element | file:line | Calls | Result | EN / DE |
|---|---|---|---|---|
| Check / Try again | SettingsScreen.kt:958-961, 976 | `updater.check()` | OK (no double start) ; PERF-9 (trust chain) | Prüfen |
| Install (available) | :961 | `download(onReady = install)` | OK (https-only redirects, size check) | Installieren |
| Cancel download | :965 | `updater.cancel()` | OK (file deleted, back to Available) | Abbrechen |
| Install (ready / needs permission) | :974-975; Updater.kt:84-101 | installer / "Install unknown apps" | OK ; *note*: no `lock.openingOwnScreen()` before these system screens, so coming back after > 60 s asks for the PIN; MB always German number style | — |

**Counts:** 13 inventory groups covering 22 screens/surfaces (app shell, Home, ask-first cards + dialog, Coming up page, Budget List, Chart, Calendar day/month/year, Recovery + dialog, Lock screen, PIN setup dialog, PIN check dialog, biometric prompt, tour, Help, Setup step 1, step 2, currency dialog, widget, tile, shortcuts, two notification kinds, updater row). **143 element rows** checked (repeated items such as the 17 FAQ cards, 4 nav items, 10 digit keys and 3 Coming-up styles are one row each but were all traced): **94 OK**, **18 rows carrying a new INV1 finding**, **31 rows where an existing finding is still open** (rows with both count under INV1). *Notes* are attached to OK rows and are not findings.

## (b) Findings

All from source; app runtime BLOCKED. Severity and confidence per pack 00.

### INV1-01 — Budget top card: in German "Keep at least" mode the Spent amount gets no room (LOW, confidence MEDIUM)

`BudgetScreen.kt:149-153` draws one Row: `EvenText("Spent ")`, the spent amount with `weight(1f)` + `maxLines=1, softWrap=false`, then `"$limitLabel "` and the limit value without weight. Compose measures the unweighted children first and gives the weighted one what is left. Measured with the app's Inter fonts at 360 dp (card content width 360 − 32 − 36 = 292 dp):

| Case | Fixed parts | Left for the spent amount | Needed |
|---|---|---|---|
| DE, Keep at least 30.000,00 € | 87.8 + 142.0 + 85.4 = 315 dp | 0 dp (and the keep amount itself only gets 62 dp, so it wraps) | 76 dp |
| DE, Keep at least 0,00 € | 87.8 + 142.0 + ~47 | ~15 dp | 76 dp |
| EN, Spend up to 800 €, recurring counted, "1.234,56 € + 456,78 € ↻" | 42.5 + 35.5 + 62.8 | 151 dp | 172 dp (cut) |
| EN, Keep at least 30.000,00 € | 42.5 + 89.9 + 85.4 | 74 dp | 76 dp (cut) |

Consequence: in German Keep-at-least mode (no Every-month goals) the "Ausgegeben" figure on Budget's main card is not visible at all; in English the counted-recurring part is cut. Not covered by ADD-02/ADD-03 (those are other screens / 1.3× scale). Fix: use the same 3-`Stat` layout as the goals branch (it already uses `FitLine`), or put the limit on its own line; simplest: give the limit text `weight` too and `FitLine` both. Verify: Compose preview at 360 dp in DE with `limitMode = KEEP, keepCents = 3_000_000`.

### INV1-02 — A half-typed + entry is lost without asking when App lock engages or a quick action arrives (LOW, confidence HIGH)

Two app-level paths throw away what is typed in the + sheet, bypassing the sheet's own "Discard what you typed?" question (`EntrySheet.kt:266-268`) and the `EntryDraft` safety net:
1. **App lock.** `App.kt:288-291` returns early while locked, so `EntrySheet` (and every sheet) leaves composition; its `val f = remember { Form() }` (`EntrySheet.kt:210`) is gone. `ui` survives (`App.kt:251`), so after unlocking the same `Entry.New` re-enters: a fresh `Form`, `LaunchedEffect(e)` blanks it (`:214-222`), and since `e.draft` is false the draft is not applied; the next `LaunchedEffect` sees amount 0 and calls `EntryDraft.clear` (`:262-264`). Typical: type 23,50, switch to the bank app to check, come back after the lock delay (60 s default) → PIN → empty sheet.
2. **Quick actions.** `QuickAdd.open` (`QuickAdd.kt:57-64`) only protects a restored draft (`draft == true`). With the + sheet open on `Entry.New(fromPlus = true)` and something typed, the Quick Settings tile sets `Entry.New(kind = OUT)` (a different value), the "Received money" path `Entry.New(IN)`, and an open `Entry.Edit` is replaced the same way → `LaunchedEffect(e)` resets the form silently. (The widget + sets an equal value, so it keeps the form.)

Fix: keep `Form` in `Ui` (like `recurringForm`/`itemForm`) or key a `rememberSaveable` to the request; in `QuickAdd.open`, treat any open entry with typed content like a draft (keep it, or ask). Simplest: before the lock gate, call `EntryDraft.save` and open the sheet with `draft = true` after unlock. Related: owner decision "+ always opens a new entry" (not questioned: the problem is losing typed input without the usual question).

### INV1-03 — "Log cash" shortcut without a cash account logs spending from the bank account, silently (LOW, confidence HIGH)

`HomeWidget.cashAccountId` returns null when there is no non-archived cash account (`HomeWidget.kt:27-30`; scratch test `logCashWithoutCashAccountFallsBackToNull` prints `null, default = a1`). `QuickAdd.kt:62` passes it as `Entry.New(accountId = null)`, and `EntrySheet.kt:226` then keeps `f.acct = defaultAccountId`. The static shortcut is always shown (`shortcuts.xml:16-27`, `enabled="true"`). Setup lets you create a wallet without cash (`SetupScreen.kt:95`). Result: "Bargeld erfassen" opens a normal bank spending with nothing saying so. Fix: when null, open the + sheet on the account picker or show a toast "No cash account yet"; or disable the shortcut with `ShortcutManagerCompat.disableShortcuts` when there is no cash account.

### INV1-04 — Month wrap-up "Not now" closes the card for good (LOW, confidence HIGH)

`HomeScreen.kt:304-306` runs `Ops.dismissWrapUp`, which sets `lastSeenMonth` to this month (`Ops.kt:681`). `pendingWrapUp` then returns null for the rest of the month (scratch test `wrapUpNotNowIsFinal`: `today=null in 5 days=null`; only next month's own wrap-up appears). "Not now" / "Später" promises a later chance at "Set aside"; there is none. Fix: rename to "No thanks" / "Nein danke" (cheapest), or store a snooze date. Related PROD-108.

### INV1-05 — A snoozed reminder comes back after 3 h even if it was paid or deleted meanwhile (LOW, confidence HIGH)

`PaymentReminders.snooze` (`Reminders.kt:157-165`) stores title/body/planned id in an alarm; `ACTION_SHOW` (`:186`) calls `show()` directly without reading the wallet. A planned payment marked paid (in the app or via Mark paid on another note), deleted, or changed in amount still reappears with the old title and amount. Its "Mark paid" then does nothing visible (`MainActivity.kt:109` returns when the payment is done or gone, no toast). Fix: in `ACTION_SHOW`, re-read the wallet and post only if the item is still due/open (rebuild the text from current data); simplest: check `planned.none { it.id == id && !it.done }` → drop.

### INV1-06 — App-icon shortcuts restart the app instead of opening the + sheet in place (LOW, confidence LOW)

Static shortcuts from `shortcuts.xml` are started by the launcher; per Android's shortcut documentation (as I recall it, not verified here) the system adds `FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_CLEAR_TASK` to manifest shortcuts. The manifest (`AndroidManifest.xml:36-47`) has no launchMode/taskAffinity that changes that. If so, an open app is finished and recreated: a new `WalletViewModel` (fresh `AppLock`, `locked = on`, so the PIN is asked even seconds after leaving), every open page/sheet is gone, a restored draft wins over the shortcut (`QuickAdd.kt:59`), and a queued save may be dropped as in PERF-2. The widget, tile and notifications use `SINGLE_TOP` intents (`QuickAdd.kt:41-43`) and keep the running app, so the same action behaves differently by entry point. Verify on a device: open a page, leave, use the shortcut, check whether the page and lock state survive. Fix if confirmed: publish the three as dynamic shortcuts (`ShortcutManagerCompat.setDynamicShortcuts`) with `SINGLE_TOP` intents. Related PERF-2, CODE-05.

### INV1-07 — TalkBack misses state on several controls in Home, Budget, Setup and Coming up (LOW, confidence HIGH)

Beyond UX-008: (a) Setup "Spend up to / Keep at least" cards are radio choices drawn as `Card(onClick)` with no `selected`/`Role.RadioButton` (`SetupScreen.kt:221-235`); (b) action pills drawn with `Pill(text, on = true)` get `semantics { selected = true }` (`Components.kt:250`), so "+ Add" (`ComingUpScreen.kt:69`, also `RecurringScreen.kt:66`) and Setup's currency pill (`SetupScreen.kt:127`) are read as "selected"; (c) Home's eye button has a fixed label "Hide or show amounts" and no on/off state (`HomeScreen.kt:119`); (d) Budget's month arrows at the first/current month stay clickable no-ops with alpha 0.3 and no disabled state (`BudgetScreen.kt:70-72`); (e) calendar day cells are about 42 dp wide (`CalendarView.kt:127-133`, 7 cells in 312 dp) and their spoken date uses the pattern `"EEEE d. MMMM"` in English ("Monday 3. December", `CalendarView.kt:154`). Fix: `Modifier.selectable(selected, role = RadioButton)` for (a); a separate `ActionPill` without `selected` for (b); `stateDescription` for (c); `semantics { disabled() }` for (d); `"EEEE, d MMMM"` for English in (e). Related UX-008.

### INV1-08 — Home Recent: "Everything here is hidden." and the hidden counter are wrong when entries are future-dated (LOW, confidence HIGH)

`sortedTxs` lists only booked entries (`HomeScreen.kt:68-70` → `Ledger.booked`, `Ledger.kt:13`) and drops internal goal moves. The empty text picks "Everything here is hidden." whenever `d.txs` is not empty (`HomeScreen.kt:180-185`), so a wallet whose only entries are dated later (or internal goal moves) is told they are hidden, with no Show button. The counter `hiddenTx` counts all hidden `d.txs` (`:91`), including future-dated ones that "Show" can't bring into Recent (they are in Coming up). Fix: compute both from `l.booked` (and say "Nothing booked yet · N dated later" when only scheduled entries exist).

## Existing findings re-checked in this scope (still open, evidence from today's code)

UX-008 (App.kt:454-462 NavItem has no selected semantics), UX-009 (LockScreen.kt:133 Column without scroll), UX-011 (HomeScreen.kt:205), UX-012/CODE-04/PROD-111 (MainActivity.kt:30 "Settings › Privacy"; also RecoveryScreen.kt:108 says "Settings › Backup", row is "Backup & about" — small extension), UX-015 (Widget.kt:78, "Entsperren zum Ansehen" 272 dp at 22 sp), UX-016 (BudgetAlerts.kt:176-183), UX-017 (CalendarView.kt:167), ARC-05 (Widget/QuickTile read the file; HomeWidget.info ignores travel/trip, unlike Home's hero), ARC-08 (HomeScreen.kt:411-446), ARC-10 (Reminders.kt:120), CODE-03 (HomeScreen.kt:433), CODE-05 (MainActivity.kt:95-100 only removes extras from the in-memory intent), PERF-1 (Reminders.kt:136/147 `code` and `code+1`), PERF-3 (MainActivity.kt:95-111, no caller check), PERF-12 (Widget.kt:75-76), PERF-13 (AppLock.kt), RED-03, RED-04 (Charts.kt:38-49), RED-06, PROD-101, PROD-108, ADD-02, ADD-03, ADD-06, LOGIC-001/003/011/016/018/019. Nothing in scope looked fixed that a previous finding claimed open.

Checked and **not** filed: (1) "Mark paid" bypassing App lock via `onNewIntent` arriving before `onStart` — on Android 9+ the transaction executor cycles a stopped activity to STARTED before delivering `NewIntentItem`, so `cameBack()` locks first; not shown. (2) Home "December in Budget" vs Budget "December so far" — same base (`moneyInItems` done == `monthStats.moneyIn`), consistent. (3) Calendar year chart `maxOf` — `MoneyCalendar.months` always returns 12 months.

## Flags for other specialists

- UI/UX (A04): INV1-01 and the 3-stat variant are a good candidate for a Budget card mockup at 360 dp in German; INV1-07 adds to the TalkBack list.
- Android/background (A06): INV1-06 needs a device check of the static-shortcut flags; INV1-05 (snooze) sits next to PERF-1.
- Code (A02): INV1-02 is a state-ownership problem (sheet form state in a composable `remember` instead of `Ui`), same family as CODE-11.

## Tests and runs

- `trcheck.py`: 400 `tr()/trAs()` calls in scope, 0 without German; no duplicate-key conflict in scope strings.
- `w.py`: text widths from `res/font/inter_*.ttf` (table in INV1-01 and several "fits" notes).
- Core scratch test `A12InventoryTest` (2 tests) in `/tmp/A12-run`: **2/2 passed** (`tests="2" failures="0" errors="0"`).

## Limitations

App runtime BLOCKED: no screenshots, no TalkBack run, no device for intents/shortcuts/notifications. Text fit is modelled from font metrics (no hyphenation, no EvenText shrinking, font scale 1.0). INV1-06 rests on Android behaviour I could not check here (confidence LOW). Rotation is handled by `configChanges`, so only process death was considered for state loss.

## Appendix A — scripts (in /tmp/A12-scripts/, re-runnable)

`trcheck.py` (run with `python3 -I trcheck.py ui/App.kt …` from any dir; reads `ui/Tr.kt` from the repo, parses only the `DE` map, later duplicates win):

```python
import re,sys
base='/home/claude/SimpleWalletCalculator/app/src/main/java/app/simplewallet/'
tr=open(base+'ui/Tr.kt',encoding='utf-8').read(); tr=tr[tr.index('private val DE'):]
pair=re.compile(r'"((?:[^"\\]|\\.)*)"\s+to\s+"((?:[^"\\]|\\.)*)"')
DE={};DUP={}
for a,b in pair.findall(tr):
    if a in DE and DE[a]!=b: DUP[a]=(DE[a],b)
    DE[a]=b
call=re.compile(r'\btr\(\s*"((?:[^"\\]|\\.)*)"')
for f in sys.argv[1:]:
    src=open(base+f,encoding='utf-8').read()
    for m in call.finditer(src):
        k=m.group(1); print(f, src[:m.start()].count('\n')+1, k, '=>', DE.get(k,'!!MISSING'), DUP.get(k,''))
```

`w.py` (needs fontTools: `pip install --target /tmp/A12-scripts/pylib fonttools`; input lines `text|sp|weight|tnum`):

```python
import sys; sys.path.insert(0,'/tmp/A12-scripts/pylib')
from fontTools.ttLib import TTFont
F='/home/claude/SimpleWalletCalculator/app/src/main/res/font/inter_%s.ttf'
def width(text,sp,w='regular',tnum=False):
    f=TTFont(F%w); cmap=f.getBestCmap(); hm=f['hmtx'].metrics; upm=f['head'].unitsPerEm; names=set(f.getGlyphOrder()); tot=0
    for ch in text:
        g=cmap.get(ord(ch)) or cmap.get(ord('?'))
        if tnum and ch.isdigit() and g+'.tf' in names: g+='.tf'
        tot+=hm[g][0]
    return tot/upm*sp
```

## Appendix B — scratch core test (`core/src/test/kotlin/app/simplewallet/core/A12InventoryTest.kt`)

Run: `rm -rf /tmp/A12-run && cp -r /home/claude/SimpleWalletCalculator /tmp/A12-run && cd /tmp/A12-run && sed -i '/com.android.application/d;/kotlin.android/d;/plugin.compose/d' build.gradle.kts && timeout 580 /opt/gradle/bin/gradle --no-daemon -q -I /tmp/coretest/init.gradle -PcoreOnly=true :core:test --tests 'app.simplewallet.core.A12InventoryTest'`

```kotlin
package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class A12InventoryTest {
    private val day = LocalDate.of(2026, 12, 10)

    private fun setUp(accounts: List<Ops.SetupAccount>): WalletData {
        val f = WalletData.fresh(day.minusMonths(1))
        val d = Ops.finishSetup(f.copy(settings = f.settings.copy(setupDone = true)), accounts, LimitMode.SPEND, 80_000)
        return d.copy(lastSeenMonth = MonthKey.of(day.minusMonths(1)))
    }

    @Test fun logCashWithoutCashAccountFallsBackToNull() {
        val d = setUp(listOf(Ops.SetupAccount("Konto", AccountKind.BANK, SavingsMode.PART, 100_000)))
        println("A12 cashAccountId(no cash) = " + HomeWidget.cashAccountId(d) + ", default = " + d.settings.defaultAccountId)
        assertNull(HomeWidget.cashAccountId(d))
    }

    @Test fun wrapUpNotNowIsFinal() {
        val d = setUp(listOf(Ops.SetupAccount("Konto", AccountKind.BANK, SavingsMode.PART, 100_000)))
        assertNotNull(Ops.pendingWrapUp(d, day))
        val after = Ops.dismissWrapUp(d, day)
        println("A12 wrap-up after Not now: today=" + Ops.pendingWrapUp(after, day) + " in 5 days=" + Ops.pendingWrapUp(after, day.plusDays(5)) + " next month=" + (Ops.pendingWrapUp(after, day.plusMonths(1)) != null))
        assertNull(Ops.pendingWrapUp(after, day.plusDays(5)))
        assertEquals(true, Ops.pendingWrapUp(after, day.plusMonths(1)) != null)
    }
}
```

Output: `A12 cashAccountId(no cash) = null, default = a1` · `A12 wrap-up after Not now: today=null in 5 days=null next month=true` · 2 tests, 0 failures.
