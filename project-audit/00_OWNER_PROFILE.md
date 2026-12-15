# Owner profile (round 4, Audit Pack V6 `06`)

Drafted by the orchestrator at Stage 0 from the SimpleWallet add-on (`/mnt/project-files/audit-pack/SimpleWallet-addon-V6.md`), project memory notes up to 14 Dec 2026, and PR descriptions #61-#96. Entries the owner never confirmed outright are marked `UNCONFIRMED`. Baseline: main at `16f780a` (PR #96).


### 1. Owner and reports
- Owner: patschgo (GitHub `patschgoo`). Repository: `patschgoo/SimpleWalletCalculator`.
- Owner-facing text: English, plain language, no code names or file paths. The app itself is used in German.
- Decisions come back as a pasted string from the page's "Copy my picks" button.

### 2. Environment and limits
- Audits run in Claude cloud sessions. The Android SDK cannot be downloaded there (Google's Maven hosts are blocked), so **the app cannot be built or run in the session**.
- Real builds: GitHub Actions (`build.yml`) on every push. Only `main` publishes the "latest" release; branches upload the APK as a build artifact.
- What can run here: the pure-Kotlin `:core` module (money logic, recognition) and its tests. Recipe: copy the repo, strip the Android plugins from `build.gradle.kts`, point Gradle at `maven-central.storage-download.googleapis.com` with an init script, run with `-PcoreOnly=true`.
- Realistic verification rungs (C9): core logic = rung 3; screens = rung 4 (headless render with the bundled Inter font); whole app = rung 2 only if the owner installs a CI build.
- Never touch: the release signing key and its password under `/mnt/project-files/signing/`.

### 3. Target devices
- Android phone; tablet layout with a navigation rail from 840dp wide.
- **Owner's phone: 360dp wide, density 3, font scale 1.0.** Check every screen here first, then at a larger font scale and on a wide layout.

### 4. Languages and locale
- English (code language) and German. All UI text goes through `tr()`; `trAs(id, en)` gives one spot its own German word. German entries live in `ui/Tr.kt`.
- `GermanTextTest` in core fails on any `tr()`/`trAs()` text without a German entry.
- Numbers always in German style (`12.277,50`), whatever the currency. Date style is a setting: `08.12.` / `12.08.` / `8 Dec`.
- Glossary (German terms the owner picked; do not "fix" them):

| Concept | English | German |
|---|---|---|
| Settings | Settings | Optionen (not Einstellungen) |
| Transfer between accounts | Move | Umbuchen |
| Backup | Backup | Sicherung (not Backup) |
| Recurring | Recurring | Wiederkehrend |
| Money owed to you | Owes you | Schuldet dir |
| Set money aside for a goal | Set aside / Release | Zurücklegen / Freigeben |
| Monthly goal button | Keep | Behalten |
| Tour start button | Start | Start (not "Los geht's") |
| Reminder timing | Same day / 1 day before / 3 days before | Am Tag / 1 Tag davor / 3 Tage davor |
| Paid button style | In brackets | In Klammern |

### 5. Layout and text preferences
- Buttons and pills in one row stay **equal size**. The owner dislikes rows of different sizes.
- Labels: no "…" and no word split mid-word. Prefer one line; shorter words beat smaller text when a row gets crowded.
- No lone last word on its own line.
- Helpers new UI must use: `EvenText` (wrapping text), `WholeWordText` (shrinks so no word splits), `FitLine` (amounts), `Segmented` with `fitLabels` (opt-in). There is no `FitText`, despite an old note.
- Measure text with the bundled Inter font. Inter draws about 10 % wider than the default font, and character-count guesses were wrong several times.

### 6. Mockup preferences
- **Any question or option the owner raises (even "how useful is X?") gets a mockup page, never just a text answer or a choice card** (14 Dec).
- **Polish or upgrade ideas each get their own Today-vs-New decision**, never one choice among all (14 Dec).
- Pages also have an EN/DE switch and an automatic cut-off check where text length matters (since 13-14 Dec pages).
- **Always dark mode.**
- Every option on its own phone, side by side (Today, A, B, C). Never one phone that switches with a toggle.
- "Copy my picks" button; a free-text box on every item for the owner's own option.
- Descriptive option names in Settings choices, never "Current".
- Bug fixes also get a before/after picture before merge, and each spot is labelled really broken or preventive.
- After picks, the page shows only the open items. Pages are deleted once the work is built and merged.
- No divider line above the first row of a box.

### 7. Process rules
- Mockup first for every new feature or visible change, even small tweaks. No code until the owner picks.
- Merge into `main` as soon as the build passes, without asking (the owner said so more than once). If the automatic check blocks the merge, use one decision card.
- An audit is docs-only: one PR with `project-audit/`, no app code.

### 8. Decision log (owner choices; not defects)

| ID | Decision | Audit rule |
|---|---|---|
| D-01 | Goal money stays in its account as a named set-aside and counts in the total (PR #59, replaced the PR #57 model) | Not a defect. Check that nothing counts it twice. |
| D-02 | Received money can use spending categories; only Income-type categories count as income | Not a defect |
| D-03 | Many look settings (colours, list styles, Coming up styles) | Not a defect; "too many settings" is a design question for the owner |
| D-04 | Hidden items still count in every total | Not a defect |
| D-05 | Category on/off switches only hide from +; old entries, Budget and Chart keep them | Not a defect |
| D-06 | Goal purchases count in the spending limit | Not a defect |
| D-07 | Recurring payments counted in the limit by "Count recurring payments in my limit". Default changed to ON on 14 Dec (pick 1B, PR #90), old files migrate once via `limitRec2` and Budget asks once whether to raise the limit | Not a defect |
| D-08 | Pay & loyalty cards feature; "+ follows shown currency" setting | Not defects |
| D-09 | Switching main currency adds the old one to favourites | Kept on purpose |
| D-10 | Soft currency convert: data stays in real currencies, "Show amounts in" converts on screen only | Not a defect |
| D-11 | App lock data lives outside `wallet.json` (never in backups) | Intended |
| D-12 | Declined: per-shop account memory, tips cards, "hidden = private behind lock". (CSV export was declined 10 Dec but REVERSED 14 Dec: export to Excel/CSV/PDF built in PR #92) | Do not recommend again without new evidence |
| D-13 | Changed 12 Dec 2026 (pick 1B): cash CAN be a goal source; bill counts follow goal money (Cash.follow), a short Set aside count asks which goal (Cash.goalShort) | Not a defect. A count that silently takes goal money IS a defect. |
| D-14 | 12-13 Dec (PRs #68, #69): bills and coins asked on EVERY cash flow (+, Move, Lent, payback, edits, deletes, recurring/planned into cash, goal Release/Spent). One-tap actions guess bills and say so ("I guessed the bills": Later · Change · Looks right in one row); Settings guess mode Ask right away / Only Home / Trust; learned bills per entry name; Android notification for payments booked while away; Home card can be switched off. Reverses the 9 Dec pick "adjust from last count". Old entries without bills are "not tracked", never shown as missing | Not a defect. Silent drift of counted bills IS a defect |
| D-15 | 13 Dec (PR #73): Settings › Categories as tabs "When I spend / When money comes in" with pills; stocks: Buy/Sell/Dividend on a stock page; a trade is NOT spending and NOT money in (pick 8B); dividends go into depot cash; fee and tax folded; savings plan = Move + Buy; trade price becomes stock price | Not defects |
| D-16 | 13 Dec (PR #76): Documents (passport, licence photos) encrypted on this phone only, never in backups, off by default, fingerprint every time, viewer closes after 1 min. Lost or reset phone = documents gone | Intended. Do not recommend putting them in backups without new evidence |
| D-17 | 13 Dec (PR #79): one switch locks ALL backups with a password (incl. weekly auto backups); recovery key shown once; password then preview on restore. Month review and Year review as story cards, reachable only from buttons in Budget › Chart (no Home nudges) | Not defects |
| D-18 | 13-14 Dec (PRs #79-#85): widget set and sizes are owner picks (main 2x1/3x1/4x1 strip, 5x2 buttons, rings, goals, currency, coming up, recent, cash, accounts tiles + buttons, calculator 5x2/4x3, Quick log). Owner rule: no unneeded resize sizes, no empty space, nothing cut off, German checked. Calculator and Quick log work while App lock is on; the money widgets show "Unlock to see" | Not defects. Cut-off text or empty space in a widget IS a defect |
| D-19 | 14 Dec (PR #90): a refund can be linked to the purchase it returns ("↩ X back"); Budget bar splits recurring and everyday spending, colours changeable | Not defects |
| D-20 | 14 Dec (PRs #89, #91-#93): note, tags, receipt photo and split on +; month can start on payday (default "1st of the month"); money you borrowed; contract end and price-up warnings; export Excel/CSV/PDF; bank CSV import; edit many at once; bank app notifications (OFF by default); pure black theme; wallpaper colours. Left out on purpose: bank login sync (PSD2), AI chat, cashback/insurance, web app | Not defects. Declined ideas: do not recommend again without new evidence |
| D-21 | 14 Dec (PR #94, #95): Budget calendar Week tab with "vs last week"; favourites (starred, optional fixed price) plus recent names above the amount on + | Not defects |
| D-22 | 14 Dec (PR #96): partner sharing. Pairing by QR + matching pictures in person; each sync needs both to tap; partner changes applied with a name tag; removing a partner makes a new key; transport Nearby (Bluetooth/Wi-Fi) plus optional shared folder; only picked accounts + a shared budget are shared; partner entries count in the budget only in shared categories | Not defects. Any way to sync with the wrong phone, or to read/alter a packet without the key, IS a defect |
| D-23 | 11 Dec (PR #62): grey "Free after bills still due" line on Home (spend-up-to mode only); card debt taken off Free to spend | Not defects |
| D-24 | 12 Dec (PR #67): updates install silently after a tap (PackageInstaller, no background auto check) | Not a defect |
| D-25 | 13 Dec (PRs #70-#72): Home cash-bills card above Recent; colour choices for money in and goal amounts (gold default); New goal sheet compact with pinned Save; deleted goals take their Set aside entries with them; category icons solid by default, 3D in Settings | Not defects |
| D-26 | 14 Dec (PRs #86, #87): less empty space: one-line pace, small pencil, slimmer account cards, 12 dp card gaps, two-line category rows with equal bars and a fixed "spent of limit" column, goal row "Money ▾" menu | Not defects |

### 9. Domain rules
- Total counts every account once. Credit card debt shows taken off its "paid from" account right away and is counted once in the total.
- Future-dated and planned entries never touch balances early.
- "Keep at least" budget: spendable = unlocked money − keep amount − payments still due this month.
- Rounding: everyday amounts exact or whole; balances and totals exact / 1 / 10 / 100, with "≈" when rounded; small balances are never rounded to 0.
- Foreign-currency accounts keep their own currency; totals convert at the saved rate. A typed foreign amount keeps the original in the entry. Cash accounts stay in their own currency.
- Monthly reset keeps balances and savings.

### 10. Known history and regression watchlist
- Round 2 audit 10 Dec 2026 (baseline 08828b6, PR #59): 116 findings, 6 HIGH. All picks built and merged (PRs #59, #60).
- Round 3 audit 10-11 Dec 2026 (baseline 9f591de, PR #61, now in `round3/`): 146 findings, P1 7. All 7 P1 fixed in PRs #62/#63 (PROD-104 covered by auto backup folder). Owner picks for 24 UI items built in PR #61/#62.
- Since round 3: PRs #64-#96, about 17k lines added in app/ and core/. **Nothing since PR #63 has been tested on a phone.**
- Known open gap (owner was told): month start on payday (BudgetPeriod) is not yet used by the month wrap-up, Goals or "later this month" in Coming up.
- Re-test every audit:
  - Goal money counted twice in the total, or lost when an older backup or safety copy is restored (INT-1, PROD-1).
  - "Correct balance" never counting as spending (PROD-8).
  - Refunds booked as Income and triggering payday goal filling (QA-1).
  - Put in / payday filling with no cap on the source account (LOG-1).
  - "Mark paid" hitting the wrong item (SEC-1).
  - Switching main currency keeping rates from the old base.
  - Long-use balance drift: found earlier by a multi-year simulation, so re-run it.
  - German texts wrapping or splitting a word ("Everyday" split on setup, "Zurückgelegt lassen" on two lines).

### 11. Open owner questions
- Old "Settings › X" texts in Help and in `MainActivity` may name pages that moved.
- Wording of the monthly goal button is `UNCONFIRMED` beyond "Keep / Behalten".
- Partner sharing was never tested with two phones.

---

