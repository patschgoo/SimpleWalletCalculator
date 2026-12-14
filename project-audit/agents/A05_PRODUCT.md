# A05 Product Strategist: round 4 report

Agent A05 (PROD). Baseline `16f780a` (PR #96). Findings JSON: `agents/A05_PRODUCT.json` (PROD-201 to PROD-214; round 3 used PROD-101 to PROD-111).

## 0. Verdict in five lines

1. **The product still holds together.** Most of the 14 Dec features slot into places that already existed: contracts live inside the recurring form, refunds link to a purchase, favourites and recent names fill the same + sheet, and export sits next to backup. Duplicate checks between bank notifications, CSV import and hand entry work (test 4).
2. **The cracks are where a new feature meets an old single-owner or single-month assumption:** partner sharing × cash counts / set-aside / recurring (PROD-202, PROD-203), month start × wrap-up and review (PROD-204), borrowed × the + sheet (PROD-205).
3. **First run is broken for any new user:** setup says recurring payments are not counted, but they are by default since PR #90. A user who types a limit of 800 € and rent of 900 € opens on "Over budget" (PROD-201, proven by test). This matters now because partner sharing means a second, fresh install.
4. **Daily jobs got faster, not slower.** Refunds dropped from about 5 taps plus typing to 3 taps, and favourites and recent names save typing. Cash costs one more tap (the bills question, the owner's choice D-14). The + sheet is visibly taller (PROD-212), and Home can stack up to 6 notice cards above the "what's left" card.
5. **The app is not ready for the Play Store as built:** the GitHub self-updater, the missing privacy policy and the sensitive permissions are blockers, and the screenshots are dated mock renders (PROD-209). The most valuable next step is a feature freeze and a phone test pass, not another feature (PROD-214).

## 1. What I did, and the rungs

| Area | How | Rung |
|---|---|---|
| Overlaps and contradictions between features | Source walk (EntrySheet, EntryExtras, HomeScreen, SettingsScreen, PartnerUi, BankNotifUi, Help, SetupScreen; core Partner, BudgetPeriod, Review, Ops, Goals, BankCsv, BankNotif, Favs, Contracts, Trip, Ledger) | 5 |
| Partner × cash/set-aside/recurring, month start × wrap-up/review, borrowed payback, notification × CSV × hand entry, setup limit × recurring default | `tools/A05/A05ProductTest.kt`, run in `/tmp/audit-run/A05` against the real core; output `evidence/A05/A05ProductTest-output.txt` (5 tests, all ran, 0 failures; the tests print findings, they don't assert them) | 3 |
| Tap counts | Counted from code paths, not watched on a device | 5 |
| Settings tree size | grep counts over `SettingsScreen.kt` now and at `9f591de` | 5 |
| README / store assets | Read README and `docs/store`, looked at `/mnt/project-files/store-assets/screens/01-home.png` and `02-add.png` | 5 |

Not possible here: anything on a device; text fit (estimates are flagged for A04); Play policy text (from my own knowledge, not fetched again; confidence MEDIUM).

## 2. Daily friction: taps for the 5 most frequent jobs (counted from source)

| Job | Round 3 (9f591de) | Now (16f780a) | Change |
|---|---|---|---|
| Log a card purchase (card not the default account) | + → digits → name → "Change" → card → "Done" → Add = **5 taps** + digits + letters | Same **5**. With a recent-name chip (it carries account and category): + → chip → digits → Add = **3 + digits, no letters**. With a favourite that has a fixed price: **3 taps** | Faster when the name repeats |
| Log cash with bills | + → digits → name → Change → Cash → Done → Add = **5** (bills not tracked) | **6**: the bills sheet opens pre-filled (same as last time, or a guess) → one tap to confirm; one more tap per bill when the guess is wrong. With a recent chip on Cash: **4 + digits** | +1 tap by owner decision D-14 |
| Check what's left today | **0** (Home hero) | **0**. Up to 6 notice cards can now sit above the hero (Ask first, bank notifications, wrap-up, sorted-in, missing rate, Check my data), and the cash-bills card sits under it | Same, but the hero can be pushed down |
| Pay a recurring bill | **0** automatic / **1** with Ask first; planned: **2** | Same; paid from cash adds the "I guessed the bills" check (default mode Ask) = **+1** | +1 only for cash |
| Refund | + → Received → digits → name → refund chip → category → Add ≈ **5** + digits + letters | From Recent: row → "Got money back · add refund" → Add = **3**, no typing (amount and link filled). Or + → Received → "Refund for a purchase? Pick it" → purchase → Add = **5**, no typing | Clearly better |

**Did the + sheet get heavier? Yes.** On a new Spent entry: a "Favourites and recent" label and chip row (about 60 dp) above the amount, and a chip row (Note, Tag, Receipt, Favourite, Split, plus "Same price each time" once starred) under the account line. In German ("Notiz, Tag, Beleg, Favorit, Aufteilen") I estimate the 5 chips at about 400 dp against 328 dp of room, so they wrap to two lines on the owner's 360 dp phone. A04 should measure that. A new Received entry shows "Refund for a purchase? Pick it" whenever *any* purchase exists (`Ledger.refundable()` lists every OUT entry), which is always after day one, so even a salary entry carries it. See PROD-212.

## 3. Overlaps and contradictions (the owner's list)

| Pair | Verdict | Evidence |
|---|---|---|
| Favourites vs recent names vs Quick log widget vs category guess | Four ways to prefill +. They don't contradict each other, but they overlap: recent chips use the same star icon (greyed) as real favourites; the Quick log widget offers categories, while favourites (name + account + price) are what could make home-screen logging truly one tap | EntryExtras.kt 216-250, CalcWidget.kt 39 → PROD-211 |
| Borrowed vs owes-you vs owed | Lent → `Owed` (part payments, a "count as paid back" toggle on Received, PROD-103 fixed). Borrowed → a plain undated `Planned` "Pay back X" (all or nothing, no toggle on Spent). Paying back on + counts as spending and leaves the debt open (test 3) | Ops.kt 212-216, EntrySheet.kt 900-910 → PROD-205 |
| Contracts vs recurring | **Good:** contracts are fields on a recurring payment (Contracts.kt), with a badge plus a reminder. No second model | — |
| Month review vs Budget charts vs week view | The week view is separate and fine. The month review uses budget-month totals but calendar-month "biggest buy" and goal moves (Review.kt 94) | → PROD-204 |
| Export vs backup | **Clear:** export = Excel/CSV/PDF for reading, backup = restorable file. Both sit under Backup & about, which fits | — |
| Bank notifications vs CSV import vs manual entry | **Duplicates are handled:** a notification is hidden once a typed entry matches (±1 day, any account); CSV skips a match in the same account within ±3 days (test 4: `LIDL:DUPLICATE`). The gap: "Add" on a notification always books into the default account | BankNotifUi.kt 48, 75 → PROD-206 |
| Partner sharing vs single-owner goals/cash/limit | Only entries travel. Set-aside and goal money, recurring and planned payments, and cash bills don't, so the same joint account shows different "Free" figures on the two phones, and the cash count drifts silently (test 2) | → PROD-202, PROD-203 |
| Tags vs travel mode | Two ways to group a trip, not linked. The trip total disappears when travel mode ends; a tag would keep it | → PROD-213 |

## 4. Unreachable, half-built or inconsistent

- **Month start gap (known to the owner, now made concrete):** wrap-up = calendar month (`Ops.pendingWrapUp` uses `MonthKey.of(today)` and `YearMonth.from(today).minusMonths(1)`); Goals `monthEnd` = calendar; Coming up "Later this month" = calendar; **Review.month mixes the two** (not in the known-gap list). Test 1: with month start 25, the wrap-up for "November" (25 Oct to 24 Nov) only appears on 1 Dec. The November review's "biggest buy" is a TV bought on 26 Nov, which belongs to the December budget month, and the December review shows 900 € out but no biggest buy. → PROD-204.
- **Partner sharing for cash bills or goals:** cash accounts can be shared (`PartnerUi.kt` 174 lists every account that isn't archived), but bills don't travel. → PROD-202.
- **Features only in Settings that are hard to find:** bank notifications and bank CSV import live under "Backup & about"; Documents and Pay & cards under "Accounts & currency"; the cash-bills guess mode under "Categories". Edit-many-at-once is reachable only by a long press on a Recent row, with no hint and no Help entry. → PROD-210, PROD-208.
- **Setup copy contradicts the default:** PROD-201.
- **Phantom gap on Home:** PROD-207.

## 5. Onboarding, Help, Settings

- **Setup** (3 steps) introduces none of the new features. That is fine; meeting them at the right moment matters more. But its one statement about the budget is now wrong (PROD-201).
- **Help** has 38 answers, last extended in PR #78/#88. **None** covers PR #89-#96: partner sharing, favourites, note/tag/receipt/split, borrowed, month start, contracts, export, CSV import, edit many, bank notifications, pure black. "What is the big number on Home?" still describes "Spend up to" as limit minus spending, without the recurring payments that are now counted by default. → PROD-208.
- **Settings tree:** 7 rows on the Settings tab + Hide amounts; 8 settings pages (Budget, Accounts & currency, Share with a partner, Categories, Reminders & lock, Look, Customise, Backup & about) plus 7 sub-pages (Accounts, Categories list, Rates, Calculator, Learned words, Help, Recurring). Controls in `SettingsScreen.kt`: **30 switches (23 at round 3), 24 segmented choices (21), 18 navigation rows (16), 5 quick switches, 11 colour choosers**, plus 2 switches on the partner page; the `Settings` data class has **109 fields (91)**. Navigation is still two levels deep, which is good. The problem is filing, not depth (PROD-210, D-03).

## 6. What is missing or most valuable next (respecting D-12 and the D-20 left-outs)

1. **A phone test pass and a feature freeze** (PROD-214): 33 PRs and about 17k lines since the last phone test. The interaction bugs in this report (cash drift, setup over budget, borrowed double count) are exactly what a 30-minute walk through the app would surface.
2. **Fix the seams before adding surface:** PROD-201, PROD-202, PROD-204, PROD-205 are each S-M effort.
3. **Small integrations with clear value:** remember the account per bank app (PROD-206), favourites on the Quick log widget (PROD-211), a trip tag (PROD-213).
4. **Not recommended:** bank login sync, AI chat, cashback, web app (declined, D-20); per-shop account memory (declined, D-12; recent chips now carry the account anyway, which covers most of the need).

## 7. Release readiness for the Play Store (PROD-209)

| Must be true | Today |
|---|---|
| No self-update outside Play | `Updater.kt` + `REQUEST_INSTALL_PACKAGES` + `UPDATE_PACKAGES_WITHOUT_USER_ACTION` install APKs from GitHub. Play's Device and Network Abuse policy forbids apps from Play updating themselves by other means. A Play build variant without the updater is needed (D-24 stays valid for the GitHub build) |
| Privacy policy URL | None in the repo (`docs/` has only `store/`) |
| Sensitive permissions declared | Notification listener (bank notifications) needs a prominent disclosure; `ACCESS_FINE_LOCATION` (Nearby) needs a justification or `maxSdkVersion`; camera for receipts; Data safety form (partner data leaves the phone through Nearby or a shared folder) |
| Store screenshots match the app | `/mnt/project-files/store-assets/screens/*.png` dated 13 Dec 16:53: HTML re-creations in US dollars, before PR #86-#96 (no favourites row, no chip row on +, old two-line hero tiles). Store policy expects screenshots to show the real app |
| README matches the features | README last changed at PR #88. It never mentions partner sharing, export, CSV import, bank notifications, borrowed, contracts, receipts or edit many. "15 home screen widgets" against 18 widget receivers in the manifest (the README may count kinds, not providers; check). "Your data stays yours: one wallet file… no server; goes online for three things only" needs a line on partner sharing (Nearby, shared folder) and on reading notifications |
| Tested on a phone | Not since PR #63 |

## 8. Owner questions

1. Should cash accounts be shareable with a partner at all? (PROD-202)
2. In partner sharing, should the partner see "held back" money (set-aside, goals) on a shared account, or is "only entries" intended? (PROD-203)
3. Is the Play Store a real goal? If yes, the updater has to go in that build (PROD-209).
4. Quick log widget: categories (your pick, D-18) or favourites first? (PROD-211)

## 9. Flags for other agents

- **A12/A03:** `Partner.apply` adds partner entries with `Ops.addTx` and no bills guess, so counted cash drifts (PROD-202), and set-aside amounts don't travel. Also check bulk delete × split/refund links.
- **A04:** + sheet chip row width in German at 360 dp; Home with several notices above the hero; the phantom 16 dp gap (PROD-207); recent chips use the same star icon as favourites.
- **A03:** Review.month mixes budget month and calendar month; wrap-up uses calendar months (PROD-204).
- **A07:** Play policy on self-update and the permission declarations (PROD-209).

## 10. Findings index (full fields in the JSON)

| ID | Sev | Type | Conf | Title | Decision |
|---|---|---|---|---|---|
| PROD-201 | HIGH | DEFECT | HIGH | Setup says recurring payments are not counted; a new user with rent starts "Over budget" | D-07 |
| PROD-209 | HIGH | RISK | MEDIUM | Play Store blockers: self-updater, no privacy policy, permission declarations, mock screenshots | D-24 |
| PROD-214 | HIGH | RISK | HIGH | No phone test since PR #63: freeze features, run a phone pass | — |
| PROD-202 | MEDIUM | DEFECT | HIGH | Partner sync silently breaks a shared cash account's bill count | D-22, D-14 |
| PROD-203 | MEDIUM | DESIGN_ISSUE | HIGH | Joint account: set-aside, goals and recurring don't travel, so the phones disagree on Free | D-22, D-01 |
| PROD-204 | MEDIUM | DESIGN_ISSUE | HIGH | Month start: wrap-up late; review mixes budget and calendar month | D-20 |
| PROD-205 | MEDIUM | DESIGN_ISSUE | HIGH | Borrowed: paying back on + counts as spending and leaves the debt open; no part payments | D-20 |
| PROD-206 | MEDIUM | DESIGN_ISSUE | HIGH | Bank notification "Add" always uses the default account | D-20 |
| PROD-208 | MEDIUM | DESIGN_ISSUE | HIGH | Help/README don't cover PR #89-#96; two answers are stale | — |
| PROD-210 | MEDIUM | DESIGN_ISSUE | HIGH | Settings grew (30 switches, 109 fields); features filed by build order | D-03 |
| PROD-211 | MEDIUM | OPPORTUNITY | HIGH | Quick log widget should offer favourites; recent chips use the star icon | D-18, D-21 |
| PROD-212 | MEDIUM | DESIGN_ISSUE | MEDIUM | + sheet heavier: favourites row, 5 chips, always-on refund row, sticky tag | D-21, D-20 |
| PROD-207 | LOW | DEFECT | MEDIUM | 16 dp phantom gap on Home with bank notifications on | D-26 |
| PROD-213 | LOW | OPPORTUNITY | HIGH | Trip tag: keep a trip's total after travel mode ends | — |

Round 3 items re-checked in passing: PROD-103 (Received closes owes-you) is fixed for lending, but the same gap is back for borrowing (PROD-205). PROD-104 (off-phone backup) is fixed by automatic backups. PROD-107 (setup asks salary and rent) is built, but now collides with the recurring default (PROD-201). PROD-110 (typed cash count) is built (`PieceRow onSet`). PROD-102 (forecast) is partly covered by "Free after bills still due" (D-23).
