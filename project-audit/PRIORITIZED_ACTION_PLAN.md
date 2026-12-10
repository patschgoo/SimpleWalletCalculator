# SimpleWallet: prioritized action plan (round 2)

This plan is ranked by **real impact** for one person who keeps real money data on one phone, not by how easy or interesting each item is. The IDs point to [FULL_AUDIT.md](FULL_AUDIT.md).
- **Effort:** S = under half a day, M = 1 to 3 days, L = a week or more.
- **Needs your pick:** this changes how the app behaves for you, so it waits for your choice on the mockup (your rule: mockups first).
- **Testing:** every bug fix starts with a failing test copied from the reviewers' proof tests.

## Phase 1: Immediate (money correctness and data safety)

| # | Fix | Findings | Effort | Depends on |
|---|---|---|---|---|
| 1 | Backups and safety copies without history keep goal money, by writing a goal-balance entry per goal like the opening balances | INT-1 (also XC-1, RT-2) | S | – |
| 2 | Received money: call the existing `Recognition.isRefund`, book refunds as money back, and only fill payday goals from Income categories | QA-1, INT-2, PROD-2 | S | – |
| 3 | "Correct balance": show goal money in the sum, then ask "Spent it / Just correct it" (**needs your pick**, A or B in [Mockup 13](mockups/img/13-correct-balance.png)) | PROD-1, PROD-8 (also RT-1, RT-3) | S–M | – |
| 4 | Put in and payday filling: never take more than the account's free money, and say when it was capped (**pick** A or B in [Mockup 5](mockups/img/05-goal-put-in-guard.png); a plain cap is a safe default) | LOG-1, LOG-2, INT-5 | S | – |
| 5 | Notification "Mark paid": a unique intent identity per item, a receiver that isn't exported, and the item's creation time checked so a reused id can't match | SEC-1 (also INT-10), SEC-2 | S | – |
| 6 | Save: serialize in the background, catch write errors, show "Couldn't save · Try again"; load failure opens a recovery screen, not Setup | PERF-1, SEC-3, SEC-4, QA-3 ([Mockup 9](mockups/img/09-wallet-recovery.png)) | S + M | – |
| 7 | Payday filling is linked to its income entry, so deleting the income undoes it and re-entering doesn't fill twice | INT-6 (also RT-6) | M | 4 |
| 8 | Shared payments: deleting or editing the bill removes or updates the friends' owed items | LOG-5, RT-14 | S | – |

**Notes.**
- Item 6 rewrites `WalletViewModel.set()` once for PERF-1 and SEC-3 together. Do it before anything else that touches saving.
- Items 1 to 5 are independent and can run in parallel.

## Phase 2: Important (the app should agree with itself)

| # | Fix | Findings | Effort | Depends on |
|---|---|---|---|---|
| 9 | One shared "still coming" rule in core, used by Home, Calendar, notifications, Budget and keep mode | INT-4, LOG-6, LOG-15 | M | – |
| 10 | Budget totals: paid planned payments and category limits include what they should; the wrap-up "spent" and "over" use the same base | INT-7, INT-8, INT-9, LOG-8, LOG-12, UX-4 | S each | 9 (LOG-8 before UX-4) |
| 11 | Goals and Budget: goal put-ins show in "Saved" (LOG-10); can't archive an account that still feeds a goal (INT-11) | LOG-10, INT-11 | S | Phase 1 item 3 |
| 12 | Past-dated entries and keep mode don't rewrite saved parts or closed months | RT-4, RT-7 | M | – |
| 13 | Month-end salary goes to the next month's goal (**needs your pick:** "month starts on payday"?) | RT-5 | M | 7 |
| 14 | Category guess dictionary: Insurance, Phone & internet, Bahn, Amazon Prime and the other 16 misses | QA-2 | S | – |
| 15 | Reminders: a stable "today" note (INT-3); arm the daily alarm once, not on every resume (RT-9); survive a clock jump (RT-8) | INT-3, RT-8, RT-9 | S each | 5 |
| 16 | Fix outdated help and texts | PROD-7, UX-4 | S | 10 |
| 17 | CI: fail main without the signing secret; check the signer in the updater; launch the app once before publishing | SEC-5 (also ARCH-8, RT-10), QA-5, SEC-6 | S–M | – |
| 18 | Light-theme goal colours, 48 dp goal buttons, white-on-tile contrast | UX-6, UX-8, UX-9 ([Mockup 10](mockups/img/10-contrast-and-touch.png)) | S | – |

## Phase 3: Medium-term (simplify; your decisions first)

Answer the questions in the [executive summary](EXECUTIVE_SUMMARY.md#questions-only-you-can-answer) first. Each row is one PR per decision.

| # | Decision | Findings | Mockup | Effort |
|---|---|---|---|---|
| 19 | Where goal money lives: inside accounts as "set aside" (removes INT-1, PROD-1 and LOG-3 at the root) or as today | PROD-3 (also UX-3, RT-16), LOG-3, LOG-4 | [3](mockups/img/03-one-way-to-save.png) | L |
| 20 | "Check with your bank" step per account | RT-17, PROD-8 | [13](mockups/img/13-correct-balance.png) B | M |
| 21 | One Coming up list and one way to add a future item | UX-2, PROD-6 (also CONS-2), INT-4 | [1](mockups/img/01-coming-up-one-place.png) | M |
| 22 | Money tab in three parts | PROD-12 | [2](mockups/img/02-money-tab-structure.png) | M |
| 23 | Quick logging: widget, shortcuts, tile | PROD-5 | [6](mockups/img/06-quick-add.png) | M |
| 24 | Budget alerts | PROD-10 | [7](mockups/img/07-limit-alerts.png) | S–M |
| 25 | Confirm salary and bills | PROD-9 | [8](mockups/img/08-confirm-recurring.png) | M |
| 26 | Settings diet / three ready-made styles | PROD-4, ARCH-5 | [4](mockups/img/04-settings-diet.png) | M |
| 27 | What + does on the Money tab | UX-1 | [12](mockups/img/12-plus-button.png) | S |
| 28 | Refund handling on + | QA-1 follow-up | [14](mockups/img/14-refund-received.png) | S |

**Dependencies.**
- 19 decides 11, 20 and the remaining goal items.
- Do 21 before 27.
- Do 26 before adding any new look setting.
- Phase 2 item 9 is the base for 21.

## Phase 4: Long-term (structure, alongside features)

| # | Work | Findings | Effort |
|---|---|---|---|
| 29 | Move money logic out of EntrySheet and MoneyScreen into core, then add tests | ARCH-1 (also DEBT-1), CQ-1 | L, step by step |
| 30 | `WalletStore` in core; thin ViewModel; typed goal events | ARCH-2 (also CQ-10), CQ-5 | M |
| 31 | Numbered schema migrations, then remove dead fields and flags | ARCH-4 (also DEBT-3), CQ-8 (also PROD-13) | M |
| 32 | Logging and per-item error handling instead of silent catches | SEC-3 (also CQ-4, RT-15) | M |
| 33 | Tests on the phone's real JSON library, or a shared contract test | QA-4 | S |
| 34 | Back stack, Settings split, sheet and button components | ARCH-6, ARCH-5, CONS-4, CONS-5 | M each |
| 35 | Tablet and landscape layout; large-font check | UX-13, UX-14 ([Mockup 11](mockups/img/11-tablet-landscape.png)) | M |
| 36 | Everything else LOW, picked up when touching that file | see FULL_AUDIT | S each |

## Sequence

```
Week 1   Phase 1 (items 1-8)    ─ money is right, data is safe
Week 2   Phase 2 (items 9-18)   ─ the app agrees with itself
         + your answers to the 6 questions and your mockup picks
Week 3-5 Phase 3, one PR per decision
Ongoing  Phase 4: one small refactor in every feature PR that touches the area
```
