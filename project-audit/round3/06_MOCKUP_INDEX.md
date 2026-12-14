# 06 Mockup index (draft by A04, finalized by the synthesis)

Published link: https://claude.ai/artifact/4tX4ZGeVHawQnQ8LNMtgzT (slug 1f7cdfcb-390b-4de2-abb5-92e6b8e5f418)

- Page: `project-audit/mockups/decision-page.html` (title "SimpleWallet audit round 3: decisions"), self-contained HTML (about 139 KB, 24 items) plus `mockups/fonts/` (4 Inter TTF files, loaded with relative `@font-face`). No network requests.
- Render-check screenshots: `project-audit/mockups/render-check/` (96 item shots for 24 items + 1 copy-fallback shot; replaced in the second pass).
- Baseline: commit 9f591de. Prepared by A04 (UI/UX & Interaction Designer), design-studio stage.
- Every "Current app" ("Today") frame was **rebuilt from source** (each item's context line names the files). The app could not be built or run here (Android SDK blocked), so no frame is a capture and nothing was seen on a device.
- Decision string: the page's "Copy my decisions" gives e.g. `1: A, 2: keep today, 4: see note, notes: 1) text; 4) text`. Item numbers below map that string to findings.
- Saved picks live in the browser's localStorage under `sw-audit3-decisions-v1` (new key, does not clash with round 2's page). The 24-item page still loads a state saved by the 20-item page: items 1–20 keep their numbers and picks, items 21–24 start empty (tested, see render check).

## Items

| # | Item | Finding IDs | Options (one line each) | Rec. |
|---|---|---|---|---|
| 1 | Goal money in the account sheet | UX-001, UX-002, LOGIC-005 | Today: goal tap opens a Set aside dialog, account Release only frees the 300 € not in a goal, goal Release hides in the edit form. A: one goal sheet from every goal row, showing where the money is, with Set aside / Release / Spent in one row. B: account Release asks "from where" (Not in a goal / each goal, Max chip). C: "Not in a goal" becomes its own row with Release; account-level Release goes. | **A** |
| 2 | One set of saving words | UX-005, PROD-106 (also UX-004) | Today: savings / to savings / Saved / Savings tile next to Free / Set aside (DE Ersparnisse / Gespart / Zurücklegen). A: Free / Set aside everywhere, "Savings" only for the account type (DE Frei / Zurückgelegt, about 30 strings). B: keep "Savings", add "(set aside)". | **A** |
| 3 | One "what's left" number | PROD-101 (red team: MEDIUM, SUBJECTIVE/OPPORTUNITY) | Today: Left to spend 551,70 € ignores set-aside money; other numbers elsewhere. A: one muted line under the hero, "Free after bills still due: 1.698,91 €". B: make "Keep at least" the default so the hero follows free money. C: the Set aside sheet explains it doesn't change Left to spend. | **A** |
| 4 | Month-end forecast | PROD-102 (red team: MEDIUM) | Today: Coming up shows Next 30 days −808,98 € · +2.152 € but no result. A: "End of December ≈ 2.867,21 €" plus one explaining line on Coming up. B: the same line in Money's net worth card. | **A** |
| 5 | Payback through + Received closes "owes you" | PROD-103 | Today: + › Received › Lena 40 € leaves "Lena owes you" open (double count). A: switch in the sheet "Lena owes you 40 € · count this as paid back" (on), button says it closes the item. B: message bar afterwards "she still owes you 40 € · Close it". | **A** |
| 6 | Backups that leave the phone | PROD-104 (touches UX-012/PROD-111: stale "Settings › Backup" path) | Today: reminder message with old path and no button. A: "Back up now" action on the message. B: "Back up by itself" weekly to a picked (synced) folder, page states whether Android backup is on. C: Home card after 12 days with Back up now / Not now. | **B** |
| 7 | Money › Coming up without duplicates | UX-006 | Today: date list, then planned and owed items again in their own sections, three + Add. A: one date list, rows carry Paid / Got it, one + Add. B: keep sections, date list only recurring and dated entries. C: one list with All / To pay / To get pills. | **A** |
| 8 | Goal entries in Recent open something | UX-011 | Today: tap does nothing. A: opens item 1's goal sheet with "This entry … · Undo it". B: small entry sheet (Release this 500 € / Open goal). C: make the row plainly not tappable. | **A** |
| 9 | Settings diet | PROD-105 | Today: Customise has 5 list-style switches and 7 per-screen defaults. A: Customise keeps colours, Home shows, money owed, dates, account in Recent; screen defaults become one "Remember where I was". B: no Customise page; Look gets Colours and Dates rows. | **A** |
| 10 | Setup continues with pay, rent, subscriptions | PROD-107 | Today: setup ends after step 2 (budget mode). A: optional step 3 with pay and rows for rent/subscriptions, Skip always there. B: tap chips for what you pay, then type amounts. C: "Finish setting up" card on Home. | **A** |
| 11 | Card debt counts in the account's free money | RED-01 | Today: Free to spend 1.540,50 € although 500 € goes to Visa. A: Free is after the card (1.040,50 € "after 500 € for Visa"), bar shows card part, Set aside capped. B: numbers stay, warning line. C: only the Set aside sheet caps and explains. | **A** |
| 12 | Trip goal and travel mode | RED-03 | Today: "Savings become spendable until you end it"; Japan trip stays locked, Notgroschen becomes spendable. A: start dialog lets you pick which set-aside money the trip uses (Japan trip on, used as trip budget). B: "Spent" on a trip goal while travelling offers "Use it as the trip budget". | **A** |
| 13 | Budget chart compares like with like | RED-04 | Today: December so far vs all of November ("595,15 € less", green). A: compare with 1–10 Nov ("68,20 € more"). B: no coloured difference until the month ends. | **A** |
| 14 | Budget calendar selectors | UX-017 | Today: three selector rows, "Chart" twice. A: Tiles / Bars becomes an icon switch in the year header. B: only rename the third row to Tiles / Bars. | **A** |
| 15 | Lock screen in phone landscape (800 × 360) | UX-009 | Today: one column, keys below row 1–2 and "Forgot PIN?" off screen. A: two columns (logo, dots, Forgot PIN? left; shorter pad right). B: same column, scrolls. | **A** |
| 16 | Settings summaries in German | UX-014 | Today: summaries cut with "…", lock state lost. A: most important first and shorter ("App-Sperre aus · 1 Tag vorher · 80/100 %", "Gesichert vor 12 Tagen · Version 1.59"). B: allow two lines. | **A** |
| 17 | Budget warning notification | UX-016 | Today: "Turn off" (Ausschalten), one channel "Payment reminders" for both. A: "Stop budget warnings" (Budget-Warnungen aus) plus own channel "Budget warnings". B: "Not this month" (Diesen Monat nicht) plus own channel. | **A** |
| 18 | Goal form wording | UX-013 | Today: "Keep it set aside when it's full" (means: moves to Done), payday and colours always open. A: "Finish by itself when reached" (Von selbst abschließen, wenn erreicht), payday and colour under "More options", "+ New goal in this account". B: only the new switch wording. | **A** |
| 19 | Typed cash count | PROD-110 | Today: − count + per bill/coin. A: tap the count to type it; − / + stay. B: hold + to add 10. | **A** |
| 20 | Tablet: sheets cover the side rail (1280 × 800) | UX-010 | Today: full-width account sheet over the rail. A: sheets capped at 560 dp and centred, like goal forms. B: floating side panel on the right. | **A** |
| 21 | "Check my data" report | SYN-03 (finds states from RED-01, RED-02, LOGIC-005, ARC-04, ARC-07, ARC-02) | Today: nothing checks the data (Home rebuilt from source). A: Home card only when a problem is found ("2 things in your data look off", See them / Not now), same list with one-tap repairs as a row in Backup & about. B: only the "Check my data" row and report in Backup & about. C: message bar after an update ("… look off · Check"). Sample problems are made up. | **A** |
| 22 | Correct balance on a credit card | INV2-01 | Today: Visa sheet says "You owe 250 €", Correct balance asks a signed number; typing 250 shows "Your bank 500 € more", "Got money" preselected, Save books +500 € money in · Income. A: on cards the field asks what you owe ("owed", no ± button), the app negates it; 280 → "30 € more owed", Spent it. B: keep signed input, ask "Did you mean −250 €?" when the sign is opposite to the card balance. C: no preselected answer on cards plus clearer hint. | **A** |
| 23 | Budget card in German "Keep at least" mode (360 dp, German frames) | INV1-01 | Today: one line "Ausgegeben [amount] Mindestens behalten 1.000 €"; the spent amount (62 dp) gets about 6 dp. A: two small stats, label above number, like the every-month-goals layout. B: two lines. C: shrink the whole line to fit (about 11 sp). | **A** |
| 24 | Long German button labels (German frames, normal and 130 % text) | ADD-01, ADD-02, ADD-03 | Today: "Rückgän…", "Verstan…" on the Home card, "Wiederkehrende Einnahme hinzuf…", at 130 % "Geschuldetes Geld hinz…". A: shrink to fit (down to 80 %, like WholeWordText; one shared size and less side padding per row). B: shorter German words ("Einnahme hinzufügen", "Forderung eintragen"; Home card "Verstanden" becomes a × so two equal buttons fit). C: two-line labels with split words. Every option keeps buttons in one row at equal widths (owner rule). | **A** |

No item was dropped: A10 rejected none of the HIGH/MEDIUM UI/product findings used here (PROD-101 and PROD-102 were reclassified to MEDIUM, item 3 carries the "SUBJECTIVE/OPPORTUNITY" note in its context line).

Confirmed findings with no item, and why (no sensible visual choice; the fix is behaviour, copy or tokens):
- UX-003 (Set aside / Release book less than the button says): the fix is to cap the keypad/button to the possible amount; items 1 A and 11 A/C show the capped style.
- UX-004 (German "Zurücklegen" as amount label): folded into item 2 A ("Zurückgelegt").
- UX-007 (goal colours fail contrast on the light theme): token change; owner rule is dark-mode mockups, so no light frames.
- UX-008 (TalkBack states): semantics only, nothing visible.
- UX-012 / PROD-111 (stale Settings paths in help/hints/toasts): string fixes; item 6 shows the toast case.
- UX-015 (German widget locked state), PROD-108, PROD-109, RED-02, RED-05, RED-06, RED-07: logic or copy fixes with one obvious answer; no options to choose between.
- LOGIC-005 has no visual choice of its own; it is listed under item 1 because option A's "In Girokonto … · Tagesgeld …" line makes the double count visible.

## Look: source of fonts and colours

- Font: Inter (regular, medium, semibold, bold) copied from `app/src/main/res/font/` into `project-audit/mockups/fonts/`.
- Colours: `ui/Theme.kt` dark scheme with the default cobalt accent (bg #0E0F12, surface #17191D, surface2 #22252B, line #2A2D34, text #F1F2F4, muted #9BA1AB, accent #9AA7FF, positive #4ADE80, warning #FB923C). Money in / out use the Settings defaults (green #4ADE80, red #F87171).
- Shapes and sizes: `Components.kt` (cards radius 20, sheet top radius 28, goal BottomForm radius 24 and max width 560, Segmented, Pill, SoftButton, BigButton), `App.kt` (bottom bar 64 dp with the round + button, SideRail, CappedWidth 840), `Rows.kt`, `HomeScreen.kt` (hero size rule: 44 / 38 / 32 sp by text length). Icons from the app's own vector paths (`Icons.kt`).
- Numbers: German format as in `Money.format` (cents only when not whole: "800 €", "1.234,56 €"); English UI dates ("12 Dec"). Sample data: Girokonto 2.340,50 €, Tagesgeld 8.200 €, Bargeld 186,40 €, Trade Republic 4.512,30 €, salary (Lohn) 1.800 €, Netflix 12,99 €, Spend up to 800 €; today Thu 10 Dec 2026.
- Red change marks: #ff3b30, line width kept at 3 screen px at every zoom.

## Device sizes

| Frame | Size (dp) | Items |
|---|---|---|
| Phone | 360 × 800 | 1, 3–14, 16–19, 21–23 |
| Phone, three screens side by side (one option = one frame) | 3 × 360 × 800 | 2, 24 |
| Phone landscape | 800 × 360 | 15 |
| Tablet landscape | 1280 × 800 | 20 |

Deviation from the `07` device table: phone frames are 360 × 800 instead of 390 × 844, because the owner asked for the true size of their phone. The page scales frames with CSS `zoom` to the column width; the browser render check used 390 px wide windows as `07` asks.

## Render check (07), second pass by A04 on 2026-12-10 (24 items)

Re-run in full after adding items 21–24 and the synthesis' context notes; the old screenshots were deleted and replaced. Same tool and method as the first run below (headless Chromium via Playwright, file URL, deviceScaleFactor 1, widths 1400 and 390 px, viewport heights 1100 / 1200 for the captures, sticky bar hidden only for the screenshots).

Results (all clean):
- 96 item screenshots (`desktop-|phone-itemNN-strip|compare.png`, NN = 01–24) + `phone-copy-fallback.png`.
- JavaScript console errors / page errors: none at either width.
- Fonts: Inter 400, 500, 600, 700 loaded.
- Zoom: 249 frames, every screen's drawn width equals device width × zoom.
- Red marks: 297 marks, none outside its screen, none under a bottom bar.
- No horizontal page scroll; no overflowing item text; every compare pane shows its selected version at both widths.
- Choose row: nothing pre-selected, 24 rows show "(recommended)".
- Copy format with items above 20: picks 1 A, 2 Today, 22 A, 24 C plus notes on 1, 4 and 23 gave `1: A, 2: keep today, 4: see note, 22: A, 23: see note, 24: C, notes: 1) A, but keep the Release button; 4) show both numbers; 23) B on the closed month too` in the page and the clipboard; counter "6 of 24 picked", "18/24 left"; the open-items popover lists 21 and the rest; picks survive a reload; Clear needs two taps; the fallback box appears when the clipboard is blocked.
- Old saved state: a 20-entry state (1 A, 7 Today, note on 20) loads into the 24-item page as `1: A, 7: keep today, 20: see note, notes: 20) old note`, "3 of 24 picked".
- Item 24 label check: in "Current app" exactly the four labels named in ADD-01/02 are cut (Rückgängig, Verstanden, Wiederkehrende Einnahme hinzufügen, Geschuldetes Geld hinzufügen at 130 %); in A, B and C none is cut. Item 23: the spent amount is drawn 6 dp wide in "Current app", 62 dp in A/B/C.
- Fixed during this pass: a squeezed scrolled sheet (item 24 middle screen), a pill row running off the screen (item 24, 130 % frame), touching text in item 23 C.

Build scripts: `/tmp/a04v2/` (build.sh concatenates p1.html + p2a…p6.js; new items in p4b.js; checks: audit.js, ovf.js, carcheck.js, navck.js, copytest.js, cutck.js, shots.js). Scratch location, not part of the audit files.

## Render check (07), first run by A04 on 2026-12-10 (20 items, superseded)

Tool: headless Chromium through Playwright (`chromium.launch()` without options), file URL, deviceScaleFactor 1. Widths 1400 px (desktop) and 390 px (phone). For each of the 20 items: the strip and the compare view, 80 screenshots in `mockups/render-check/` (`desktop-itemNN-strip.png`, `desktop-itemNN-compare.png`, `phone-itemNN-…`). The sticky bar was hidden only for the screenshots. Viewport heights were 1100 / 1200 px for the captures: element shots taller than the window make Playwright resize it, which caught a carousel mid-snap in the picture. A separate test at 390 × 844 confirmed the carousels stay aligned after real height and width changes.

Results of the last run (all clean):
- JavaScript console errors / page errors: none (both widths).
- Fonts: Inter 400, 500, 600, 700 loaded from `mockups/fonts/`.
- Zoom: 201 frames, every screen's drawn width equals its device width × zoom (no broken scaling).
- Red marks: 225 marks, none outside its screen, none hidden behind the bottom bar (checked by script, then by eye in the screenshots).
- Text overflow: none in item texts; no horizontal page scroll at either width; compare slides and their texts sit inside their carousels.
- Compare carousels: every pane shows the selected version (scroll position checked at both widths).
- Choose row: nothing pre-selected; all 20 rows show "(recommended)" on one option.
- Copy format: picks 1 A, 2 Today, a note on 4 and a note on 1 gave `1: A, 2: keep today, 4: see note, notes: 1) A, but keep the Release button; 4) show both numbers` in both the page and the clipboard; counter "3 of 20 picked", "17/20 left"; the note hint says the note wins; the button says "Copied". Picks survive a reload (localStorage). Clear needs two taps ("Tap again to clear all"). With no clipboard API the fallback box appears holding the text (`render-check/phone-copy-fallback.png`).

Fixed during the check (earlier runs): marks clipped by screen edges (items 7, 10, 15, 20), a mark hidden under the bottom bar (items 7, 9), sheets squeezed or cut at the top (items 1, 18), the hero amount not following the app's size rule (item 3 B), inline marks breaking lines (item 2), sheet content clipping marks (items 3 C, 5 A, 11 C).

Limits: frames are rebuilt from source, not captured; layout details (exact line breaks, Compose spacing) may differ slightly on a device. Item 15's 566 dp pad height and item 16's text widths come from source measurements, not from a device.


## Synthesis review (final)

Reviewed by SYN on 2026-12-10 against `07 — MOCKUP RULES` and the final finding statuses in `FINDINGS.json`.

**Items kept:** all 20. Each one maps to a finding that is CONFIRMED or PARTIALLY_CONFIRMED. UX-009 (item 15) is UNVERIFIED, but it is plausible from source measurement, so it stays as a choice. No finding behind an item was rejected, so **no item was removed**.

**Rule check:**
- One page, 20 items, one item per recommendation.
- Today frame first, recommended option tagged. Nothing is pre-picked (re-checked: "0 of 20 picked").
- Red marks, compare view, Choose row, notes, sticky bar and copy format are as specified (A04's check).
- Deviations, both accepted:
  - Phone frames are 360 × 800 instead of 390 × 844 (the owner asked for their real phone size).
  - There is no folder of "before" captures: no capture of the running app is possible here, so frames are rebuilt from source tokens, and this file names the source.

**Independent re-check by the synthesis (page unchanged):**
- Headless Chromium (Playwright from `/opt/node22`) at 1400 and 390 px: 20 items, 4 Inter fonts loaded, 0 console/page errors, no sideways scroll.
- I also viewed the screenshots of items 1 and 3 by eye.
- The page was not edited, so A04's 80-shot render check stays valid.

**Picks that depend on each other:**
- Item 8 A needs item 1 A. If item 1 is not A, item 8 C is the better choice.
- Item 11: the core fix for RED-01 (Set aside capped after card debt) is built whatever is picked. The options only change the display.
- Item 6: the "Back up now" action on the reminder and true Help text are built whatever is picked. The options are about automatic backup.
- Item 5: the core link between + Received and the open owed item is built in any case. The options only change how it is offered.

**Required page changes (for A04 or the implementation phase; the synthesis did not rebuild the page):**
1. Add **item 21 "Check my data" card** (SYN-03). Today: nothing. A: a Home card only when a problem is found ("Girokonto: 500 € more set aside than is there · Release 500 €"). B: only a row in Backup & about. Re-run the render check afterwards.
2. Item 6 context line: add "Back up now and the Help text are fixed in any case".
3. Item 8 context line: add "Option A needs item 1 A".
4. Item 11 context line: add "The cap is fixed in core in any case; this item is only about what is shown".
5. Item 10: add "Low value now: setup is already done" to the context line (keep the item).

**Owner picks:** none yet. When the owner pastes the decision string (e.g. `1: A, 2: keep today, …`), record it here and in `03_ACTION_PLAN.md`.

## Second pass by A04 (2026-12-10)

- Synthesis "required page changes" 1–5 are done: item 21 added (with option C as a message bar), and the notes are in the context lines of items 6 ("Back up now on the reminder and the right Help text are fixed in any case"), 8 ("Option A needs item 1 A; if item 1 is not A, C is the better choice"), 10 ("Low value now: your own setup is already done") and 11 ("The cap is fixed in core in any case; this item is only about what is shown").
- Items 22–24 added from the inventory and add-on checks (INV2-01, INV1-01, ADD-01/02/03).
- Items 1–20 keep their numbers, options and frames; only the four context lines above changed. The localStorage key is unchanged.
- Render check re-run in full (section above). The page is not republished by A04; the orchestrator republishes.


## Synthesis notes for items 21–24 (update pass, SYN, 2026-12-10)

Reviewed against `07 — MOCKUP RULES` and the final statuses in `FINDINGS.json`. Item numbers 21–24 are fixed.

| # | Finding status | Synthesis view |
|---|---|---|
| 21 "Check my data" | SYN-03: CONFIRMED opportunity, P2 | Agree with A (card only when something is found, same list in Backup & about). Each repair must be opt-in, one tap, with Undo. Build the core `Health.check` first; it doubles as the test oracle (LOGIC-022). The sample problems on the page are made up, as the item says |
| 22 Correct balance on a card | INV2-01: CONFIRMED, P2. Reproduced by the synthesis (`SYN2CheckTest.inv2_01_…`: typed 100 on a card owing 100 → +200 € booked as income) | Agree with A: it matches what the new-card dialog already does (Sheets.kt:642), so the app gets one rule for card amounts. B is the fallback if the owner prefers signed numbers. C alone does not stop the wrong entry |
| 23 Budget card, German "Keep at least" | INV1-01: PARTIALLY_CONFIRMED (measured from the font files, not seen), P2 | Agree with A (two small stats, like the goals layout). It is the same layout the app already uses when Every-month goals exist, so it adds no new pattern |
| 24 Long German button labels | ADD-01, ADD-02: CONFIRMED, P2; ADD-03: PARTIALLY_CONFIRMED (font scale 1.3), P3 | Agree with A: one shared fix in the button components keeps rows equal (owner rule) and also covers ADD-03 and future labels (RC-13). B (shorter words) is fine for single spots if the owner prefers words; it can be combined with A. Avoid C (split words) |

**Render check:** A04's second pass (24 items, 96 shots, 0 errors) covers 21–24. The synthesis did not rebuild the page; Gate 7 is taken from A04's run plus the file check in `09_TESTING_AND_VERIFICATION.md` §5.

**Owner-decision check on items 1–20 (update pass; A04's table is unchanged, these notes are the synthesis view):**
- Item 9 (Settings diet): PROD-105 is now SUBJECTIVE. The owner picked today's options, so "keep today" is a fully valid answer; the synthesis no longer recommends A over it.
- Item 14 (calendar selectors): UX-017 is now SUBJECTIVE except the 9.5 sp amount size.
- Item 18 (goal form wording): UX-013 is now SUBJECTIVE; "Keep it when it's full" is the owner's own wording.
- Item 1: option A keeps Release inside the goal sheet, which matches the owner's rule. A note asking for a Release button on the goal row would go against that earlier rule.
- Item 19: the "Keep my last count" switch stays in every option (owner pick, PR 51).
- Item 12: depends on owner question Q15 (goal money in travel mode).
