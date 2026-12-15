# C6 — Settings × surfaces matrix (A01, round 4, baseline 16f780a)

Rung: 5 (source only) for every app surface; rung 3 where a core function decides the value (marked "core-tested").
Legend: **Y** honoured · **N** not honoured · **n/a** surface shows nothing the setting affects · **≠** honoured differently (see note) · finding id where it is a problem.

Surfaces: Home · Budget (bar, categories, Charts) · Calendar (Month / Week / Year) · Review stories · Main widgets (strip 2×1/3×1/4×1, buttons 5×2, ring, small ring) · More widgets (category ring, week ring, goals, currency, coming up, recent, cash, accounts ×2) · Calculator + Quick log widgets · Quick Settings tile · App shortcuts (spend/cash/received) · Payment reminders (due + overdue) · BillsNote ("I guessed the bills") · Budget warnings · Contract notice · Exports (Excel/CSV/PDF) · Tablet (≥840 dp rail).

Tablet: every in-app screen is the same composable with `CappedWidth` + `SideRail` (App.kt 336-387), so the tablet column equals the in-app column for every setting below. Not repeated per row.

| Setting (default fresh / upgrade) | Home | Budget + Charts | Calendar M/W/Y | Review | Main widgets | More widgets | Calc + Quick log | Tile | Shortcuts | Reminders | BillsNote | Budget warning | Contract notice | Exports |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| **Hide amounts** (off / off) | Y (Fmt) | Y (Fmt) — **N** in "Count recurring in your limit?" dialog → ARC-007 | Y (Fmt.short) | Y (Fmt) | Y (`Shown.amount` ••••, no per-day line) | Y (`Ctx.money`, goals list shows % only) | n/a (no wallet amounts) | Y (no subtitle) | n/a | Y (`amountText` empty) | Y ("Tap to check them") | Y (days only) | n/a (no amount) | N — by design (an export is the data); PDF uses raw `Money.format` |
| **App lock** (off; prefs, D-11) | LockScreen | LockScreen | LockScreen | LockScreen | Y "Unlock to see" (prefs `lock`) | Y "Unlock to see" | works while locked (D-18) | Y (no subtitle) | Y (QuickAdd.pending waits for unlock) | Y public version w/o amount unless "notifyAmounts" | Y public version | Y public version | ≠ title with contract name visible on lock screen (no amount) | in-app only |
| ↳ actions while locked | – | – | – | – | – | – | Quick log/calc open + after unlock | opens + after unlock | after unlock | "Mark paid" waits unless `payUnlocked` | **"Looks right" books without unlock** → ARC-012 | "Turn off" waits for unlock | – | – |
| **Show amounts in** (none; D-10) | Y (Fmt.view, "≈") | Y | Y (Fmt.short converts) | Y | **N** main currency | **N** main currency | n/a | **N** | n/a | **N** | ≠ account's own currency | **N** | n/a | N — by design (real currencies) |
| **Date style** (null → DE "08.12.", EN "8 Dec") | Y (`Dates.style`) | Y | Y | Y | n/a | **≠** Coming-up list uses global `Dates.style`, default "dmy" when the process was started by the widget/alarm → ARC-006 | n/a | n/a | n/a | Y (explicit `Dates.of(settings)`) | n/a | n/a | Y (explicit) | ≠ own fixed formats (DE dd.MM.yyyy, EN ISO) — reasonable |
| **Rounding** small/big (exact/exact) | Y | Y | ≠ `Fmt.short` always whole units | Y | ≠ fixed whole euros | ≠ fixed EXACT or EURO per field | n/a | ≠ EURO | n/a | ≠ EXACT | ≠ EXACT | ≠ EURO | n/a | exact (right for data) |
| **Colours**: in/out, over/minus, accent, goal amount colour | Y (palette) | Y (bar colours `barRecColor`/`barSpentColor`) | Y | Y | ≠ fixed `widget_acc` / `widget_over` resources | ≠ category + goal colours Y (catArgb, PR 85); in/out/accent N | ≠ fixed | n/a | n/a | n/a | n/a | n/a | n/a | n/a |
| **See-through widgets** (off) | n/a | n/a | n/a | n/a | Y (`Widget.look`) | Y (`MoreWidgets.put` → look) | Y | n/a | n/a | n/a | n/a | n/a | n/a | n/a |
| **Theme** (system) + **pure black** (off) | Y | Y | Y | Y | ≠ follows the **phone's** night mode (values-night), not the app's Light/Dark choice; black N | same | same | system | n/a | system | system | system | system | n/a |
| **Language** | Y | Y | Y | Y | Y (`Tr.lang` from file) | Y | Y (calc cache `lang`) | Y | ≠ static shortcut labels follow phone locale (res/values-de) | Y (`ReminderReceiver` reads language) | Y | Y | Y | Y (Names) |
| **Month start** / "when pay arrives" (1st / 1st) | Y (Ledger.period) | Y; **≠** raise-limit dialog uses `YearMonth.from(today)` → ARC-007 | ≠ calendar months (Month/Year), Mon-Sun week — reads as a calendar, acceptable | **≠** month card mixes budget-month totals with calendar-month "biggest buy"/goal moves → ARC-009 | Y (HomeWidget uses period, core) | Y category ring; **≠** Coming-up "this month" total calendar month (known gap) | n/a | Y | n/a | n/a | n/a | **N** marks pruned by calendar month → warning repeats on every save (core-tested) → ARC-001 | n/a | ≠ totals by calendar month |
| **Count recurring in limit** (on / migrated once via `limitRec2`, D-07) | Y (`countedCents`) | Y (split bar) | n/a (calendar shows BILL as spent always) | Y (`countedCents`) | Y (HomeWidget → countedCents) | Y category ring uses spentCents (everyday only) ≠ ring of main widget; week ring ignores BILL (ARC-005) | n/a | Y | n/a | n/a | n/a | Y (countedCents) | n/a | n/a |
| **Bank notifications** (off; two stores) | ≠ Home card follows `settings.bankNotifs` | – | – | – | – | – | – | – | – | – | – | – | – | – |
| ↳ listener | follows prefs `banknotifs/on` — can disagree with the setting after Delete all / restore → ARC-003 | | | | | | | | | | | | | |
| **Category on/off on +** (D-05) | n/a | keeps them (D-05) | keeps | keeps | n/a | n/a | Quick log Y (`onSpent` filter, core) | n/a | n/a | n/a | n/a | n/a | n/a | n/a |
| **Hidden entries** (D-04 count everywhere) | hidden from list | counted | counted | counted | counted | Recent widget hides them (Y) | n/a | counted | n/a | n/a | n/a | counted | n/a | option "include hidden" |
| **Travel mode** | Y | Y | n/a | n/a | Y (limit via keepRoom) | Y currency widget shows trip budget | calc uses trip currency first | Y | n/a | n/a | n/a | off in travel (BudgetAlerts.due) | n/a | n/a |

## Per-setting checks (C6 step 2)

| Setting | Fresh default | Upgrade default | Findable | Description accurate | Still used |
|---|---|---|---|---|---|
| hideAmounts | off | off | Settings › Privacy + eye on Home | "Shows •••• for your money" — not quite (ARC-007, Show-amounts dialog) | yes |
| App lock | off | off | Settings › Privacy | yes | yes (prefs) |
| showIn | none | none | Settings › Currency | yes ("on screen only" — widgets/notifications not converted, ARC-008) | yes |
| dateStyle | language default | null → language default | Settings › Look | yes in app | yes |
| roundSmall/roundBig | exact | exact | Settings › Look | app only (ARC-008) | yes |
| widgetClear | off | off | Settings › Look | yes | yes (mirrored into prefs `widgetlook` on each draw) |
| blackTheme | off | off | Settings › Look | app only | yes |
| monthStart / monthStartPay | 1 / off | 1 / off | Settings › Budget | partly (known gap + ARC-001/007/009) | yes |
| limitCountsRecurring | on | migrated once (`limitRec2`) | Settings › Budget | yes | yes |
| bankNotifs | off | off | Settings › Backup & about › Export & import | yes, but two stores (ARC-003) | yes |
| **recurringInBudget, homeGoals, plusFollowsPage, fxLent, fxMove, plusMoreOpen** | written | written | not shown anywhere | – | **no** — read and written only by Json.kt (round 3 CODE-07 still open; recurringInBudget is the replaced predecessor of limitCountsRecurring) → ARC-013 |

## How each cell was established
All cells: source reading at 16f780a (Widget.kt, MoreWidgets.kt, CalcWidget.kt, QuickTile.kt, Reminders.kt, BillsNote.kt, BudgetAlerts.kt (app + core), ui/App.kt `Fmt`/`maskAmounts`, ui/Rows.kt `Dates`, ui/ExportImport.kt, core/HomeWidget.kt, WidgetData.kt, Calendar.kt, Review.kt). Budget-warning and week-ring rows are additionally core-tested (`tools/A01/A01ProbeTest.kt`, output in `evidence/A01/probe-test-output.txt`). Nothing was seen on a device.
