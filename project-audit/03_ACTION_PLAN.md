# 03 Action plan

Baseline `9f591de`. Priorities and ids are in `FINDINGS.json`. **Every UI change is marked "awaiting pick, decision page item N".** Nothing visible is built until the owner pastes their picks (`06_MOCKUP_INDEX.md`). Logic fixes that change no screen can start at once.

Rule for every fix below: the scratch test that reproduced the problem (A01/A02/A03/A06/A10–A14 appendices, `synthesis_tests/SYNCheckTest.kt`, `synthesis_tests/SYN2CheckTest.kt`) is turned into a regression test. Its assert flips from "today's behaviour" to "correct behaviour" in the same PR (LOGIC-022).

## Most valuable changes (ranked by expected value)

Update pass (same day): the six extra checks and the button-by-button inventory (A11–A14) added 46 findings. They add four rows to this list (6, 7, 11, 19) and extend four others (2, 4, 5, 10). Three earlier rows left the top 20: the Settings diet (PROD-105 is now SUBJECTIVE: the owner picked those options), "goal money in one place" (folded into row 3) and Coming up without duplicates (UX-006, still P2, see below).

| # | Change | Findings | Why it matters | Effort | Depends on |
|---|---|---|---|---|---|
| 1 | Give each reminder action its own Intent (action + data URI), ignore launches from history, check recovery before Mark paid, and re-read the wallet before a snoozed note is shown again | PERF-1, PERF-3, CODE-05, RED-06, INV1-05 (RC-07) | Stops Mark paid from doing nothing or booking the wrong payment. Today's main correctness bug | S | – |
| 2 | Make saving safe across updates: `CoroutineStart.ATOMIC` (or an app scope) for save, a `_before-update` safety copy when the app version changes, keep the previous APK downloadable (publishing stays automatic, owner rule) | PERF-2, SYN-01, SYN-02 | Makes every future migration mistake recoverable. Ends the last silent-loss path | S | – |
| 3 | One core "free money" rule: card debt, plain part and goal slices. Every cap and display uses it. Moves and pay-offs shrink claims and say so | RED-01, LOGIC-005, RED-02, ARC-04 (income part), ARC-07, LOGIC-009, UX-003, UX-002, ARC-12 (RC-02) | The new saving model shows wrong numbers in common cases (cards, two goals in one account). Core part needs no pick. Display: awaiting pick, decision page items 1 and 11 | M | 2 |
| 4 | Backups that leave the phone, and one restore path: "Back up now" on the reminder, true Help text, weekly backup to a picked folder; restore of the _before-delete copy from Setup; only an outside copy counts as "backed up"; one backup file that is replaced, not piled up | PROD-104, CODE-04 (backup texts), INV3-04, INV3-05, INV3-18 (RC-12) | A lost phone today can mean lost history, and the undo of "Delete all data" is hidden. Folder backup: awaiting pick, decision page item 6. The rest needs no pick | S, then M | – |
| 5 | Typed cause links. + › Received closes a matching "owes you". Delete and edit follow what an entry created and say so. Deleting a money-in category never turns refunds into income | PROD-103, ARC-04, LOGIC-012, LOGIC-014 (with ADD-05), INV3-15, INV2-07, INV2-09 (RC-03) | Removes double counting and surprise income in everyday paths. Sheet switch: awaiting pick, decision page item 5 | M | – |
| 6 | Credit card "Correct balance": accept what you owe as a plus number, or ask "Did you mean −250 €?" | INV2-01 | Typing the statement figure today books twice that amount as income and gives the card a credit. Awaiting pick, decision page item 22 | S | – |
| 7 | Never lose typed input: form state outside the composable, save pending edits when leaving, one "Discard what you typed?" for every form; the lock and quick actions keep an open + entry | INV1-02, INV2-05, INV3-01, INV2-02 (RC-10) | Category names, cash counts and half-typed entries vanish today without a question. No visual choice; the "Done" label in cash counting becomes "Cancel" or asks | S–M | – |
| 8 | "Check my data" card, run after updates and from Backup & about | SYN-03, ARC-02, ARC-06 | Finds wrong states from past bugs and migrations and repairs them with one tap. Awaiting pick, decision page item 21 | M | 3 |
| 9 | Stop swallowing daily automation errors: catch per item, tell the user once, keep the goal result even without a message | CODE-06, LOGIC-006, CODE-10 | One broken recurring item today silently stops every booking | S–M | – |
| 10 | Text sweep plus a text test: Settings paths built from row titles, old button names, duplicate German keys, Backup page wording, "Rundung", reminder summary words as picked | CODE-04, ARC-10, CODE-12, ADD-08, INV3-16, INV3-10 (RC-08) | Help sends the owner to rows that don't exist; some German words differ from the owner's picks | S | – |
| 11 | No cut labels: shrink before "…" in BigButton, SoftButton, pills and summary rows; width check for all labels | ADD-01, ADD-02, ADD-03, INV1-01, UX-014 (RC-13) | The owner's rule "no cut-off text" is broken on their own phone in German (main button of the recurring form, Home card, Budget top card). Awaiting pick, decision page items 24, 23 and 16 | S | – |
| 12 | Currency switch converts every money field. Goals keep their accounts as sources | LOGIC-004 (RC-04) | Today, after a switch, no goal can be filled and payday amounts are wrong by the rate | S | – |
| 13 | Versioned data file: app version and data version stored, migrations run once and are recorded, a note when a migration changed numbers | ARC-02, ARC-06, ARC-11 (RC-01) | Ends silent meaning changes like PR 59's | M | 2 |
| 14 | One recurring-dates generator and one `Day.open` for app, widget, tile and reminders | CODE-03, ARC-08, ARC-05, LOGIC-001, LOGIC-019 (RC-05) | Budget, Coming up, Calendar, Home and the widget agree. Past keep-mode months stop changing | M | 9 |
| 15 | One set of saving words (Free / Set aside) for the words no pick covers. Budget "Saved" includes goal set-asides | UX-005, UX-004, LOGIC-011 | One idea, one name, in EN and DE. Awaiting pick, decision page item 2 | S–M | – |
| 16 | "What's left" line in Spend mode, and the month-end forecast | PROD-101, PROD-102 | Gives the one answer the Notes list gave. Awaiting pick, decision page items 3 and 4 | S–M | 14 |
| 17 | Keep-mode budget warning fires below the floor | LOGIC-003 | The warning is silent exactly when it matters | S | – |
| 18 | Trip spending from a trip goal | RED-03 | Spent on a trip goal books the whole goal as one day of trip spending. Owner question Q15 first. Awaiting pick, decision page item 12 | M | 3 |
| 19 | Accessibility in the shared components (roles, selected/disabled states, field names, 48 dp) and readable goal colours on the light theme | UX-008, INV1-07, INV2-10, INV3-12, INV3-13, INV3-14, UX-007 (RC-11) | One component pass fixes every screen. Goal colours: token change, needs only a yes | S–M | – |
| 20 | CI signing: fail when the secret is missing, use the key only on main | PERF-9 | Closes a silent fallback | S | 2 |

### P0
None. No finding is CRITICAL, and every HIGH finding has a mitigation or a small exposure window (`02_FULL_AUDIT.md`).

### P1 (do first, one stability release)

| Finding | Action # | Expected outcome | Verification |
|---|---|---|---|
| PERF-1 | 1 | Each note's Mark paid books its own payment | JVM test of request codes or a unique data URI per action. On a device: two overdue planned payments in a row, tap each Mark paid, the right one is booked |
| PERF-2 | 2 | A queued save is written even if the scope ends | A06SaveRaceTest with ATOMIC: v2 on disk (already shown to pass by A06) |
| SYN-01 | 2 | `_before-update` copy exists after every update | Install N, then N+1: the copy has N's bytes |
| RED-01 | 3 | Set aside room = balance − card debt − claims. A pay-off never makes free negative without a note | A10 `cardDebtIsIgnoredBySetAsideCapAndFree` and SYN `setAsideCapIgnoresCardDebt` flipped |
| LOGIC-005 | 3 | Goals never show more than the account holds | A10/SYN `sameEurosInTwoGoals` flipped: sum of goals ≤ balance |
| PROD-103 | 5 | Paying back through + closes the item (core part). UI switch: awaiting pick, decision page item 5 | A05 and SYN `receivedDoesNotCloseOwed` flipped |
| PROD-104 | 4 | Reminder has "Back up now". Help says where the data is. Folder backup: awaiting pick, decision page item 6 | Reminder shows the action. Help text names Android backup state |

### P2 (quality, after P1)
Logic and structure: ARC-02, ARC-04, ARC-05, ARC-06, ARC-08, ARC-09, ARC-12, CODE-03, CODE-04, CODE-05, CODE-06, LOGIC-001, LOGIC-003, LOGIC-004, LOGIC-006, LOGIC-011, LOGIC-022, PERF-3, PERF-9, RED-02, SYN-02.
Added in the update pass (no visual choice): INV1-02, INV2-05, INV3-01 (row 7), INV3-04, INV3-05 (row 4), INV3-15 (row 5).
UI (each awaiting pick): UX-002 (decision page item 1), UX-005 (item 2), UX-006 (item 7), UX-011 (item 8), PROD-101 (item 3), PROD-102 (item 4), RED-03 (item 12), SYN-03 (item 21), INV2-01 (item 22), INV1-01 (item 23), ADD-01 and ADD-02 (item 24). UX-007 is a token change with no frame (owner rule: dark mockups), so it needs only a yes.
Implementation notes: do ARC-09 in steps (repository → service → intent router), never as a big bang. ARC-12 is the step that makes RC-02 testable. CODE-14 follows from it. RC-10 (row 7) fits into the same steps: form state moves next to the other UI state.

### P3 (optional, batch when touching the area)
ARC-07, ARC-10, ARC-11, CODE-01, CODE-07, CODE-10–14, LOGIC-009, LOGIC-010, LOGIC-012, LOGIC-014, LOGIC-015, LOGIC-017–020, UX-001 (item 1), UX-003, UX-004, UX-008, UX-009 (awaiting pick, decision page item 15), UX-010 (item 20), UX-013 (item 18), UX-014 (item 16), UX-015, UX-016 (item 17), UX-017 (item 14), PROD-105 (item 9, an offer only), PROD-107 (item 10), PROD-108, PROD-110 (item 19), PERF-4–8, PERF-10–14, RED-04 (item 13), RED-05, RED-06, RED-07.
Added in the update pass: ADD-03 (item 24), ADD-04, ADD-06, ADD-07, ADD-08, INV1-03 to INV1-08, INV2-02, INV2-03, INV2-04, INV2-06 to INV2-12, INV3-02, INV3-03, INV3-06 to INV3-14, INV3-16, INV3-17, INV3-18. Do the accessibility ones (INV1-07, INV2-10, INV3-12, INV3-13, INV3-14) together with UX-008 as row 19.

### Rejected
PROD-109 (learned words remember the account): the owner declined this on 8 Dec. See `02_FULL_AUDIT.md`.

## UI changes awaiting pick (decision page)

No UI change is built before the owner's pick. Items 21–24 were added in the update pass (drawn and render-checked by A04).

| Item | Change | Findings | Priority |
|---|---|---|---|
| 1 | Goal money in one goal sheet | LOGIC-005 (core fix in any case), UX-002, UX-001, UX-003 | P1 core / P2 display |
| 2 | One set of saving words | UX-005, PROD-106, UX-004 | P2 |
| 3 | One "what's left" number | PROD-101 | P2 |
| 4 | Month-end forecast | PROD-102 | P2 |
| 5 | + Received closes "owes you" | PROD-103 (core link in any case) | P1 |
| 6 | Backups that leave the phone | PROD-104 ("Back up now" and Help text in any case) | P1 |
| 7 | Coming up without duplicates | UX-006 | P2 |
| 8 | Goal entries in Recent open something | UX-011 | P2 |
| 9 | Settings diet (offer only; the owner picked today's options) | PROD-105 | P3 |
| 10 | Setup continues with pay, rent, subscriptions | PROD-107 | P3 |
| 11 | Card debt in the account's free money | RED-01 (core cap in any case) | P1 |
| 12 | Trip goal and travel mode (after Q15) | RED-03 | P2 |
| 13 | Budget chart compares like with like | RED-04 | P3 |
| 14 | Budget calendar selectors (only the text size is outside the owner's picks) | UX-017 | P3 |
| 15 | Lock screen in phone landscape | UX-009 | P3 |
| 16 | Settings summaries in German | UX-014 | P3 |
| 17 | Budget warning notification | UX-016 | P3 |
| 18 | Goal form wording (owner's own wording today) | UX-013 | P3 |
| 19 | Typed cash count (the "Keep my last count" switch stays) | PROD-110 | P3 |
| 20 | Tablet sheets cover the side rail | UX-010 | P3 |
| 21 | "Check my data" card | SYN-03 | P2 |
| 22 | Credit card: Correct balance with what you owe | INV2-01 | P2 |
| 23 | Budget top card in German "Keep at least" mode | INV1-01 | P2 |
| 24 | Long German button labels | ADD-01, ADD-02, ADD-03 | P2 |

## Biggest missed opportunities (not seen by the specialists)

1. **Safety around updates** (SYN-01, SYN-02). Each merge to main goes straight to the only phone. Nothing keeps the pre-update file, and the old APK is deleted. Android blocks a downgrade without wiping data. This matters more than any single bug, because it decides whether a bug can be undone.
2. **A data health check** (SYN-03). Many confirmed defects leave states that one core pass can detect. It also answers ARC-02 and ARC-06 without anyone reading the owner's file.
3. **Typed input and restore paths (found by the inventory).** Nobody had checked every button. The sweep found that typed input is lost in several forms without a question (RC-10), and that the undo of "Delete all data" is hidden (INV3-04). Both are cheap to fix and visible to the owner every day.
4. **The app layer can be tested in CI.** Everyone treated `app/` as untestable because this sandbox lacks the SDK. The GitHub runner has the SDK, so a small Robolectric smoke test (load an old file, migrate, save, reload; intent routing) is possible there (RC-09).

## If I owned this project

*This is a direction, kept separate from the work above.*

- **Keep:** the pure core, the snapshot Undo, atomic save + recovery, the German-first text system, the mockups-first process, the 4 tabs + round "+" layout, the Free / Set aside model (it is the right model; it just needs one rule in core).
- **Change:** one stability release with no new features (P1 + RC-02 + RC-07, plus the cheap update-pass fixes: card sign, typed input kept, restore from Setup). Then a three-part app layer: `WalletRepository` (one reader/writer, app scope), `WalletService` (open day, apply op + goal automation, report errors), `IntentRouter` (typed commands). The ViewModel becomes thin. Money decisions leave the composables and move to core, where they can be tested.
- **Remove:** dead settings and the dead `Entry.Goal` mode (CODE-07), the debug-key fallback in CI. I would also offer fewer list-style settings (PROD-105), but the owner picked them, so that stays the owner's call.
- **Rebuild:** nothing from scratch. A rewrite is not justified: the core is sound, and the problems sit at the seams.
- **Product:** one headline family: "Left to spend" plus one muted "free after bills" line, and a month-end forecast. Goals managed in one sheet. Backups that leave the phone by themselves. The owner should be able to trust every number without counting by hand. That trust is the product.
- **Design:** dark-first as today. One glossary. Fewer settings pages. Bigger touch targets and TalkBack states fixed once in the shared components, readable goal colours in light mode, and no cut labels in German (shrink before "…").
