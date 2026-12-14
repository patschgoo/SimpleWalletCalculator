# 03 Action plan — SimpleWallet round 4

The plan is ordered by value, then dependency, then risk. "Item N" refers to the decision page (`mockups/items-spec.json`, index in `06`). Every change the user can see is **awaiting pick, item N**. Nothing visible is built before the owner picks (`07` rules). Behind-the-scenes fixes in item 21 also wait for the pick of A ("fix all") or B ("only the really broken ones").

Verification for every action: the named probe from `tools/<agent>/` becomes a core test asserting the right result and passes in CI (SYN-102). App-only parts are checked on a CI build on the owner's phone (item 30).

## P0 — before the partner's phone is paired (or keep partner sharing off until done)

| # | Action | Findings | Depends on | Outcome | Effort | Notes / verification |
|---|---|---|---|---|---|---|
| 0.1 | **Partner identity fix (RC-01).** Add a pairing generation id. Entries carry an owner and an origin. Stopping sharing becomes an explicit message. Re-pair and restore trigger a full compare handshake that never deletes what the other side did not tombstone. `Bulk.delete` and `apply` refuse `ro` and foreign-owned entries. | SEC-001, DATA-003 (+SEC-004), DATA-001, LOGIC-101; also fixes DATA-002, DATA-004 | owner pick items 1–4 | Neither phone can duplicate, delete or overwrite the other's data | L | A07PartnerSecTest, A12PartnerTest P1/P2/P3/P6 and A03 `bulkDeleteOfReadOnly…` assert. Then a two-phone run. **Awaiting pick, items 1, 2, 3, 4.** |

## P1 — high impact, mostly S–M

| # | Action | Findings | Depends on | Outcome | Effort | Notes |
|---|---|---|---|---|---|---|
| 1.1 | Only an explicit Income category counts as income. Migrate old null entries to Income once. New paths default to "Other money in". | LOGIC-102 (+DATA-007) | — | No phantom income or goal filling from imports | S | w3 asserts. Migration flag like `limitRec2`. **Awaiting pick, item 9.** |
| 1.2 | Payday filling only from this phone's own money in | LOGIC-103 (+DATA-006) | 1.1 | Partner salary leaves my goals alone | S | w3b, A12 P5. **Awaiting pick, item 6.** |
| 1.3 | Any cash balance change without exact bills creates a "count not sure" mark. The Home cash card asks. | DATA-008 (+LOGIC-107), LOGIC-108 | — | No silent drift (D-14) | M | Re-run the A12 simulation: `cashMatchesStep` must pass in all seeds. **Awaiting pick, item 18.** |
| 1.4 | One month definition (BudgetPeriod) for wrap-up, goals, review, alerts, Coming up, export, partial backups and the raise-limit prompt | LOGIC-106 (+PROD-204, ARC-009), ARC-001 (+LOGIC-105); also DATA-010, ARC-007 | owner pick item 12 | Payday month start works everywhere; one warning per month | M | ARC-001 is a one-line fix and can ship first. **Awaiting pick, item 12.** |
| 1.5 | Setup text says recurring counts and shows the result | PROD-201 | — | New installs don't open on "Over budget" | S | A05 test. **Awaiting pick, item 13.** |
| 1.6 | Restore accepts backups larger than 20 MB (stream the read), or receipts move out of the backup | SEC-002 | owner pick item 19 | A lost-phone restore works with many receipts | S–M | Test with a 30 MB locked backup. **Awaiting pick, item 19.** |
| 1.7 | Adopt the probes as tests, one per fix | SYN-102 | — | Fixes stay fixed | S | Ongoing with every action |
| 1.8 | One phone test round after P0/P1, before new features | PROD-214 | P0, P1 | App layer seen working | S (one evening) | 20-minute checklist. **Awaiting pick, item 30.** |

## P2 — worthwhile (grouped by cluster)

| Cluster | Actions | Findings | Item |
|---|---|---|---|
| RC-05 linked entries | Move the linked-entry rules from `EntrySheet.save` into core Ops; Edit many, delete and borrow use them | ARC-011, ARC-002 (+LOGIC-110), LOGIC-111, LOGIC-109, LOGIC-119, PROD-205, RED-107 | 17 (borrowed), 20, 21 |
| RC-06 spent rules | One period-stats function for week view, widgets, export, trip end and review; apply the owner's rules | LOGIC-112, LOGIC-113, LOGIC-121 (+ARC-005), RED-101, RED-102 | 14, 15, 16, 20 |
| RC-01 rest | Clock sanity on packets; converge on equal stamps; send set-aside totals; shared cash asks for bills; clear error states and picture grid | SEC-006, DATA-005, DATA-004, PROD-203 (+DATA-011), DATA-009 (+PROD-202), UX-008, UX-001 | 5, 7, 8, 21 |
| RC-03 imports | Full import list with ticks; match incoming Moves; fix the "tan" filter | SYN-101, LOGIC-104, SEC-008 | 10, 21 |
| RC-08 background | One bank-notification flag; auto backup uses readReport with a recovery guard; validate MainActivity extras and respect App lock | ARC-003, ARC-004, SEC-005 (+ARC-012) | 21 |
| RC-07 Help | 14 new Help answers plus a long-press hint | PROD-208 (+UX-002) | 22 |
| RC-09 text | Glossary fixes plus a glossary test | UX-003, UX-019 | 25 |
| Month | "This month" backups follow the month start | DATA-010 | 12 |

## P3 — optional (47 findings)

Text-fit and layout items (UX-004…UX-020: **awaiting pick, items 24, 25, 26**), Settings filing (PROD-210: **item 23**), Quick log favourites (PROD-211: **item 27**), number style (LOGIC-122: **item 28**), Play Store (PROD-209: **item 29**), bank account per app (PROD-206: **item 11**), small corrections (**item 20**), and the structural items ARC-010, ARC-013, SEC-011 and SEC-012 when those files are next touched. Full list in `02`.

## Most valuable changes (ranked by expected value)

1. **Partner identity fix (0.1).** Without it, the newest feature damages data on someone else's phone.
2. **Null category ≠ income (1.1).** It is one line plus a migration, and it closes a regressed watch item for every import.
3. **Probes as tests (1.7).** This is cheap, and it multiplies the value of every other fix.
4. **Cash "not sure" mark (1.3).** It turns the owner's most-used custom feature from silently wrong into honest.
5. **One month definition (1.4).** It removes a whole class of wrong numbers and the notification spam.
6. **Phone test round (1.8).** It is the only way to see the app layer, where most of the 17k new lines live.
7. **Backups restorable at any size (1.6).**
8. **Setup text (1.5).**
9. **Linked-entry rules in core (RC-05).** It stops Edit many, delete and partner apply from drifting apart again.
10. **One "spent" function (RC-06).**
11. **Bank import as a review list (SYN-101).**
12. **Help for the 14 Dec features (PROD-208).**

## Biggest missed opportunities (not seen by the specialists)

- **The probes themselves (SYN-102).** Every agent wrote tests that assert the right behaviour, and none proposed shipping them.
- **One "repair my data" path for the new drifts.** Health.kt (round 3 SYN-03) already finds and repairs goal states. Adding "cash count ≠ balance", "duplicate shared account" and "entries with no category in income" to the same check would let existing users fix data damaged before the fixes ship. Effort S per check.
- **Partner sharing behind an "early" label** until the two-phone test is done. That costs nothing, and it is honest.

## If I owned this project

- **Keep:** the core/app split; flag-based migrations; atomic save with recovery; the owner's layout helpers; the decision-page process; the crypto choices.
- **Change:**
  - Stop adding surfaces for one cycle. Every new feature has so far added a new way to compute an old number (month, spent, income, bills).
  - Make core the only place where money rules live. EntrySheet, Bulk, Partner.apply, BankCsv and widgets should call the same Ops and Stats functions.
  - Add a thin repository for background surfaces (RC-08).
- **Rebuild:** only partner identity (RC-01). The last-writer-wins merge is fine; the identity model under it is not.
- **Remove:** orphaned settings (ARC-013); dead code; the second bank-notification flag.
- **No rewrite.** The evidence (no total drift over three simulated years, lossless migrations) says the foundation holds.
- **Product direction:** fewer, deeper features. Partner sharing that is trustworthy is worth more than the next three widgets.
