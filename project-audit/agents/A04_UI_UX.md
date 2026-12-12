# A04 — UI/UX & Interaction Designer (round 3)

Agent: A04 · Prefix UX · Baseline 9f591de · Findings: `agents/A04_UI_UX.json` (17 findings, UX-001 … UX-017)

**How this was done.** Everything here comes from reading the source. The app can't be built or run here (Android SDK blocked), so no screen was seen. Text widths were measured with the bundled Inter font in headless Chromium (Playwright). Contrast was computed from the `ui/Theme.kt` tokens with the WCAG formula. Both scripts are in the appendix.

**Mockups.** None were built (as instructed). For each significant item, §4 describes the Current app and 2–3 options, so the design studio can draw them after cross-review.

## 1. Scope and what was inspected

| Area | Files read | Status |
|---|---|---|
| Account sheet + Free / Set aside part | ui/Sheets.kt AccountSheet, ui/SetAside.kt | INVESTIGATED |
| Goals (rows, forms, Set aside / Release / Spent) | ui/GoalsUi.kt, core Goals.kt (helpers), Ops.asideRoom/putAside | INVESTIGATED |
| + sheet (Aside, Limit, Received split, keypad) | ui/EntrySheet.kt (header, hint, aside, split, keypad, save) | INVESTIGATED (partly: currency/refund UI only skimmed) |
| Home (phone + wide two-pane, rail) | ui/HomeScreen.kt, ui/App.kt | INVESTIGATED |
| Money (Accounts / Goals / Coming up), Coming up page | ui/MoneyScreen.kt, ui/ComingUpScreen.kt, core Upcoming.kt | INVESTIGATED |
| Budget (list / chart / calendar) | ui/BudgetScreen.kt, CalendarView.kt (selectors, cell text) | INVESTIGATED (charts only skimmed) |
| Recurring | ui/RecurringScreen.kt (income/save part only) | PARTLY |
| Settings 6 rows + pages + Look presets | ui/SettingsScreen.kt | INVESTIGATED (Customise page skimmed) |
| Setup, Help/tour, lock, recovery | SetupScreen.kt (texts), Help.kt, LockScreen.kt, RecoveryScreen.kt | INVESTIGATED |
| Widget, notifications, shortcuts | res/layout/widget_left.xml, Widget.kt, BudgetAlerts.kt, Reminders.kt (texts), strings.xml | INVESTIGATED |
| German texts | ui/Tr.kt (targeted look-ups for every string discussed) | INVESTIGATED |
| Theme tokens, contrast, components, touch targets | ui/Theme.kt, ui/Components.kt, ui/Rows.kt | VERIFIED (contrast computed) |
| Categories, CashPockets, PayCards, Currencies, Calculator, LearnedWords | — | NOT DONE (CashPockets: vocabulary only) |

## 2. What works well (keep it)

- **Contrast of the base tokens is good in both themes.** Muted text on surface2 is 5.0:1 (light) and 5.9:1 (dark). Accent on accent-soft is ≥4.5:1 for all four accents in both themes. Warn on warn-soft is 5.4 and 6.4. White on TRAVEL is 5.0. The one exception is the goal colours (UX-007).
- **Touch targets are mostly fixed since round 2.** `touch48()` is used on Pill, SoftButton, IconButtonBox and the goal SmallButton. TextButtonSmall has a 48 dp minimum height. The open gaps are the 32 dp goal colour swatches, LookPreview's 40 dp (i) button and the 40 dp icon in InputField.
- **German mostly fits on a 360 dp phone.** The Segmented control measures with Inter and never breaks a word. The buttons Zurücklegen, Freigeben, Stand anpassen, Umbuchen and "1.234,56 € zurücklegen" fit with room to spare (see measurements). The two exceptions are in UX-014 and UX-015.
- **Some PR 59 surfaces are well made.** The goal Set aside dialog caps visibly, has a "Max" chip and explains why (`GoalsUi.kt:419-435`). The recovery screen has a clear recommended option and a confirm step before "Start fresh". The save-failed banner offers "Try again".
- **Round 2 UX-2 is fixed.** "See all" on Home now opens the Coming up page, which lists the same items (`HomeScreen.kt:457,518`).
- **Round 2 UX-6 is mostly fixed** (goal buttons now use `touch48`).
- **Round 2 UX-1 and UX-10 are now owner decisions** ("+ always opens a new entry").

## 3. Findings (summary; full fields in JSON)

| ID | Sev | Conf | Type | One line |
|---|---|---|---|---|
| UX-001 | MEDIUM | HIGH | DESIGN_ISSUE | Goal actions are spread over 3 surfaces with different tap results; Release is hidden in the edit form; buy goals don't show which account holds them |
| UX-002 | MEDIUM | HIGH | DESIGN_ISSUE | The account's "Release" can't reach goal money, although the "Set aside" number above it includes goal money |
| UX-003 | MEDIUM | HIGH | DEFECT | Account Set aside / Release books less than the button says, silently (EntrySheet.kt:922 vs 995) |
| UX-005 | MEDIUM | HIGH | DESIGN_ISSUE | Two vocabularies: Savings / to savings / Saved / locked / Both vs Free / Set aside |
| UX-006 | MEDIUM | HIGH | DESIGN_ISSUE | Money › Coming up shows planned and owed items twice, with 3 "+ Add" entry points |
| UX-007 | MEDIUM | HIGH | DEFECT | Goal colours on the light theme reach only 1.67–2.72:1 (round 2 UX-8 still open; worse with the Colourful style) |
| UX-008 | MEDIUM | HIGH | DEFECT | TalkBack: the Travel mode and auto-keep switches have no state; the bottom bar has no selected tab; colour swatches have no labels |
| UX-009 | MEDIUM | MEDIUM | SUSPECTED_DEFECT | The lock screen and PIN dialogs can't fit a phone in landscape (about 566 dp of content in about 310 dp) |
| UX-011 | MEDIUM | HIGH | DEFECT | Goal entries in Recent and Entries look tappable but do nothing (round 2 UX-15 still open, and now more frequent) |
| UX-004 | LOW | HIGH | DEFECT | German "Zurücklegen" (an instruction) labels the set-aside amount, next to a button with the same word |
| UX-010 | LOW | HIGH | DESIGN_ISSUE | On tablets, sheets fill the whole width and cover the rail, while goal forms are capped at 560 dp |
| UX-012 | LOW | HIGH | DEFECT | Help, hints and toasts name Settings paths and buttons that no longer exist; the Limit sheet always says "not counted" |
| UX-013 | LOW | HIGH | DESIGN_ISSUE | The goal form contradicts itself ("Keep it set aside" means "moves to Done goals") and uses jargon ("Name a part") |
| UX-014 | LOW | HIGH | DEFECT | Settings summaries are cut in German; the app-lock state is the part that's lost (220.6 dp text in 216 dp) |
| UX-015 | LOW | MEDIUM | SUSPECTED_DEFECT | Widget: the German locked text pushes the days line out |
| UX-016 | LOW | HIGH | DESIGN_ISSUE | The vague "Turn off" action on budget notifications; budget warnings share the "Payment reminders" channel |
| UX-017 | LOW | MEDIUM | DESIGN_ISSUE | Calendar: 3 stacked selectors, "Chart" used for two things, 9.5 sp amounts (round 2 UX-12/14 partly open) |

### Status of round 2 UX findings in my scope

| Old ID | Now |
|---|---|
| UX-1 | Resolved as an owner decision ("+ always opens a new entry", label "Log spending") |
| UX-2 | Fixed |
| UX-4 | Partly open, see UX-012 (`EntrySheet.kt:387`) |
| UX-6 | Mostly fixed; swatches remain, see UX-008 |
| UX-7 | Partly fixed; the gaps left are in UX-008 |
| UX-8 | Open → UX-007 |
| UX-12 | Partly open → UX-017 |
| UX-13 | Lock screen part open → UX-009; tablet width capped since PR 59, except sheets → UX-010 |
| UX-14 | 9.5 sp still there → UX-017 |
| UX-15 | Open → UX-011 |
| UX-9, UX-17 | Not re-checked (Categories not in my reading; tiles use `inkOn()`) |

## 4. Mockup-ready descriptions (for the design studio, after cross-review)

The design source is `ui/Theme.kt`: Inter, the dark palette (`bg #0E0F12`, `surface #17191D`, `surface2 #22252B`, `muted #9BA1AB`, cobalt accent `#9AA7FF`), cards with 20 dp radius and sheets with 28 dp top radius. The owner's phone is 360 dp wide, not the 390 dp in the 07 table. **I'd suggest 360×800 for the phone frames, since the project map names this device.** Mockups are dark by the owner's rule. UX-007 needs a light frame.

### Item A — One goal sheet (UX-001, UX-011, UX-013)

**Current app.**

- **Account sheet (Girokonto):** an Everyday | Savings switch, then a card with "Free to spend 1.200 €" and "Set aside 800 €", and a green bar. Below that come goal rows: a 40 dp ring with %, the name, "of 2.000 €", and the amount here. Then "+ Name a part (new goal)" and two equal buttons [Set aside] (filled) and [Release]. Tapping a goal opens "Set aside · Japan" (amount, From list with Max).
- **Money › Goals:** a 56 dp ring, the name, an Auto/Reached chip, "800 € of 2.000 €", a muted line (empty for buy goals), and the buttons [+ Set aside] [Spent]. Tapping opens the full edit form; Release sits at the bottom, under Save.

**Options.**

- **A (recommended): one Goal sheet, opened from every goal row and from goal entries in Recent.**
  - Header: ring, "800 € of 2.000 €", "in Girokonto 500 € · Tagesgeld 300 €".
  - Then 2–3 equal buttons by kind: Set aside / Release / Spent|Keep. Below them, an "Edit goal" link.
  - Trade-off: one new sheet, but the two dialogs merge.
- **B: keep both screens.**
  - Add [Release] to the GoalRow button row when money is held, and show "in Girokonto · Tagesgeld" on buy goals.
  - The account-sheet goal tap opens the edit form, as on the Goals tab.
  - Trade-off: the smallest change, but the rows stay busy.
- **C: account-sheet goal rows get a trailing ⋯ menu** (Set aside, Release, Edit).
  - Trade-off: hidden behind a menu; less discoverable.

### Item B — Set aside card in an account (UX-002, UX-003, UX-004)

**Current app.** "Free to spend 1.200 € | Set aside 800 €" (German: "Frei zum Ausgeben | Zurücklegen"), then the bar, then [Set aside] [Release]. Release only reaches the money that isn't in a goal, and it silently books less if you type too much.

**Options.**

- **A (recommended):**
  - The Set aside column reads "Set aside 800 €". Under it: "Japan 500 € · Not in a goal 300 €".
  - Release opens the sheet with "From: Not in a goal (300 €) / Japan (500 €)" pills and a "Max" chip. The button always shows the amount that will actually be booked.
  - German label: "Zurückgelegt".
  - Trade-off: one more line in the card.
- **B:** keep one number, but disable Release when the plain part is 0, with the note "All set-aside money here is in goals — tap a goal to release it". Over-typing shows the cap note used by the goal dialog.
  - Trade-off: the smallest change, but still two kinds of money behind one number.
- **C:** show "Not in a goal" as a row in the goal list with its own Release, and drop the account-level Release.
  - Trade-off: very consistent, but it changes the button pair the owner picked in mockup 03 A.

### Item C — One word for set-aside money (UX-005)

**Current app.** The + sheet, Received: "How much goes to savings?", then "To spend | To savings" and "Into: Savings in Girokonto". The Money net-worth tile says "Savings". Recent shows "Savings" entries. Budget's closed month shows "Saved". Travel mode says "savings and locked accounts".

**Options.**

- **A (recommended):** use the Free / Set aside words everywhere.
  - + sheet: "Set aside part of it?", "Free | Set aside", "Into: Girokonto (set aside) / Tagesgeld".
  - The tile becomes "Set aside". "Savings" is kept only for "Savings account".
  - Trade-off: copy changes across about 30 strings and their German.
- **B:** keep "Savings" as the umbrella word and add "(set aside)" sub-labels.
  - Trade-off: fewer edits, but still two words for one thing.

### Item D — Money › Coming up (UX-006)

**Current app.** "Coming up" with a "+ Add" pill, then "Next 30 days −420 € · +2.300 €", then the grouped date list (planned, recurring, owed). After that, "Planned one-time payments" (+ Add) repeats the planned items with a Paid button, and "Money coming to you" (+ Add) repeats owed items with Got it.

**Options.**

- **A (recommended):** one date list. Planned and owed rows carry their Paid / Got it button at the end of the row. One "+ Add" in the header.
  - Trade-off: the rows get a button; the separate section totals are lost.
- **B:** keep the sections; the date list shows only recurring payments and later-dated entries.
  - Trade-off: less change, but the date order is split.
- **C:** filter pills "All | To pay | To get" over one list.

### Item E — Goal colours on light (UX-007)

**Current app (light frame).** The Goals list with yellow, green and teal rings that barely show on white. With the Colourful style, goal amounts in Recent are drawn in the same pale colours.

**Options.**

- **A (recommended):** the deep shades on light, the pastel shades on dark, the same as categories.
- **B:** keep the colours, add a 1 dp darker outline to the ring, and never colour text (the amounts stay muted).

### Item F — Lock screen in landscape (UX-009) and sheets on tablets (UX-010)

**Current app.**

- Phone landscape (800×360): the PIN pad's bottom rows are cut off.
- Tablet 1194×834: the account sheet spans the full width over the rail.

**Options.**

- **A (recommended):**
  - Lock screen: a two-column layout in landscape (logo and dots on the left, pad on the right).
  - Sheets: capped at 560 dp and centred.
- **B:** a scrolling lock screen, and a right-side panel for the account sheet on tablets.

### Smaller items (one frame each, or text only)

- **UX-008:** no visual change (TalkBack only); no mockup needed.
- **UX-012, UX-014, UX-016:** text changes; list them on the decision page as text-only items or leave them for the action plan.
- **UX-017:** Calendar selectors (Current vs "Tiles|Bars" moved into the year header).

## 5. Flags for other specialists

- **A02:**
  - `Entry.Goal` ("Monthly savings goal", `EntrySheet.kt:252,327,378,910,926,1006`) is no longer opened from anywhere. It is dead UI kept alive by `savingsGoalCents`.
  - The `SETTINGS_ICONS` map still has "Monthly savings goal".
  - `Tr.kt:830` holds an old help answer about "Protect it in my budget"; it looks unused.
- **A03:**
  - `Ledger.upcoming` lists paused recurring payments at their resume date without any "paused" mark. Check whether that's intended.
  - `GoalSpendDialog` labels the button with `fmt.main(held)` even for a goal in a foreign currency (`GoalsUi.kt:494-495`).
- **A06:**
  - Budget warnings use the payment-reminder notification channel (UX-016).
  - The widget reads `wallet.json` on the broadcast thread (`Widget.updateFromFile`).
- **A05:** whether the two kinds of set-aside money (unnamed part vs goals) should exist at all is a product question. UX-002 only treats how to present them.

## 6. Tests and runs

- **Text widths (Playwright + bundled Inter, 1 CSS px = 1 dp at font scale 1.0):** 21 strings measured (output below). Run: `node /tmp/A04/measure.js items.json`.
- **Contrast:** WCAG formula on the `Theme.kt` tokens (results below).
- **Not run:** no core tests. My scope is UI, and the app can't be built or run.

## 7. Limitations

- Nothing was observed at runtime. Layout claims come from arithmetic on the source:
  - UX-009 (lock screen in landscape) needs a device check.
  - For UX-015 the launcher cell width varies by device, and the system font stands in for Inter in the measurement.
- **Not read in full:** CategoriesScreen, PayCards / PayApps, Currencies, Calculator, LearnedWords, CashPockets counting UI, Charts, and most of RecurringScreen.
- **Not checked:** large font scales (1.3+).
- **TalkBack:** judged from semantics modifiers; announcements were not heard.

## Appendix A — measure.js (text widths)

```js
// node measure.js items.json   (items: [{t, sp, w, avail}]; fonts copied from app/src/main/res/font to /tmp/A04)
const { chromium } = require('playwright');
const items = JSON.parse(require('fs').readFileSync(process.argv[2],'utf8'));
(async () => {
  const b = await chromium.launch(); const pg = await b.newPage();
  await pg.setContent(`<html><head><style>
  @font-face{font-family:I;src:url(file:///tmp/A04/inter_regular.ttf);font-weight:400}
  @font-face{font-family:I;src:url(file:///tmp/A04/inter_medium.ttf);font-weight:500}
  @font-face{font-family:I;src:url(file:///tmp/A04/inter_semibold.ttf);font-weight:600}
  @font-face{font-family:I;src:url(file:///tmp/A04/inter_bold.ttf);font-weight:700}
  span{font-family:I;white-space:nowrap;letter-spacing:0;font-feature-settings:"tnum"}</style></head><body>
  ${items.map((it,i)=>`<span id=s${i} style="font-size:${it.sp}px;font-weight:${it.w}">${it.t}</span><br>`).join('')}</body></html>`);
  await pg.evaluate(()=>document.fonts.ready); await pg.waitForTimeout(300);
  for (let i=0;i<items.length;i++){ const w = await pg.$eval('#s'+i, e=>e.getBoundingClientRect().width);
    console.log(w.toFixed(1), '/', items[i].avail, w>items[i].avail?'OVER':'ok', items[i].t); }
  await b.close();
})();
```

Results (selected):

| Text | Width / available | Result |
|---|---|---|
| "1 Tag vorher · 80 % / 100 % · App-Sperre aus" | 220.6 / 216 | OVER |
| "Letzte Sicherung vor 12 Tagen · Version 1.59" | 218.0 / 216 | OVER |
| "1 day before · 80 % / 100 % · app lock off" | 203.1 / 216 | ok |
| "Entsperren zum Ansehen" (22 sp bold) | 236.7 | 289 with "· 12 Tage", in about 254 |
| "Zurücklegen" (14 sp semibold) | 76.2 / 117 | ok |
| "Stand anpassen" | 93.0 / 117 | ok |
| "1.234,56 € zurücklegen" (16 sp bold) | 155.5 / 292 | ok |

## Appendix B — contrast (WCAG 2.x)

The formula is the standard relative luminance; alpha colours were blended over their real background.

| Pair | Ratio |
|---|---|
| Light goal colours on white: F472B6 / 60A5FA / 4ADE80 / FBBF24 / A78BFA / 2DD4BF | 2.65 / 2.54 / 1.74 / 1.67 / 2.72 / 1.86 |
| Dark goal colours (lerp 25 % to white) on surface | 8.45–11.91 |
| Muted on surface2 (light / dark) | 5.02 / 5.91 |
| Accent on accent-soft, light (cobalt / teal / plum / amber) | 5.82 / 5.32 / 6.38 / 5.23 |
| Accent on accent-soft, dark (cobalt / teal / plum / amber) | 5.01 / 5.90 / 4.50 / 6.37 |
| Light "Grey" money-out text on white | 3.29 (a user-chosen option; below 4.5) |
| Pill border on bg (light / dark) | 1.16 / 1.39 (unselected pills are told apart by their text only) |
