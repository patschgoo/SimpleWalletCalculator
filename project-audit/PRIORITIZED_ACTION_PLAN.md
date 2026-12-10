# SimpleWallet: prioritized action plan

This plan puts the [findings](FULL_AUDIT.md) in order of work. Effort uses the findings' own scale: S = under half a day, M = 1 to 3 days, L = a week or more. "Needs your pick" marks items that change how the app works for you. Those have mockups and should not be built before you choose (your rule: mockups first).

## Phase 1: Immediate fixes (bugs and safety, all S)

Do these first. They are small, can each ship as their own PR, and none needs a design decision.

| # | Finding | What to do | Effort |
|---|---|---|---|
| 1 | LOG-1 | Put in: never take more than the source account's free money (cap or warn; **needs your pick** between A and B in [Mockup 5](mockups/img/05-goal-put-in-guard.png); a plain cap is a safe default) | S |
| 2 | LOG-2 | Cap "Take out" of a savings-account goal at its balance; fix the "Already there" amount | S |
| 3 | SEC-1 | Give the notification "open" and "Mark paid" intents a distinct action or data URI | S |
| 4 | SEC-2 | Only accept `payPlanned` from our own PendingIntent (a secret token), and drop it after use | S |
| 5 | SEC-3, PERF-1 | Serialize on the background thread; catch write errors and show "Couldn't save · Try again" | S |
| 6 | PROD-2 | "I'll get money" from a person: book the payback as a payback, not Salary | S |
| 7 | PROD-7, UX-4, CONS-1 | Fix help and form texts that describe removed or changed switches | S |
| 8 | UX-1 (label part) | TalkBack label of + should say what + really does on that page | S |
| 9 | CQ-2 | Remove the duplicate German key ("On +" and "1 income"); make GermanTextTest fail on duplicates | S |
| 10 | ARCH-8, SEC-5, SEC-7 | CI: fail a main build when the signing secret is missing; sign branch builds with the debug key only | S |
| 11 | SEC-8, SEC-9, SEC-10 | Clamp typed amounts, reject newer-format or absurd backups, sanity-check live prices and rates | S |

**Dependencies.** Do 5 before 6 to 11, because it changes the save path they all use. Do 10 before the next release.

## Phase 2: Important improvements (feature seams, mostly S, each with a test)

| # | Finding | What to do | Effort |
|---|---|---|---|
| 12 | LOG-3, LOG-4 | Convert goal targets, payday amounts and shared parts when the main currency changes | M |
| 13 | LOG-5, LOG-7, LOG-14 | Deleting linked entries (shared payment, paid planned, goal purchase) also undoes their side effects | S each |
| 14 | LOG-6 | A paused recurring that resumes this month counts in Budget and in the limit | S |
| 15 | LOG-8 | "Count recurring in limit": skip savings plans from locked accounts; count only your own share | S |
| 16 | LOG-9, LOG-10 | Goal purchases and put-ins in Budget. **Needs your pick:** should buying a saved-up goal count against this month's limit? | S |
| 17 | LOG-11 | Deleting a category moves its entries to a category of the same direction | S |
| 18 | LOG-13 | Payday filling: handle cash and foreign accounts, or tell you why it skipped | S |
| 19 | SEC-4 | Load failure: show a recovery screen instead of Setup ([Mockup 9](mockups/img/09-wallet-recovery.png)) | M |
| 20 | CQ-4 | Replace empty catches with a small logger plus a visible message where you would lose something | M |
| 21 | ARCH-3 | Set `Money.currency`, `Tr.lang` and `Dates.style` in one side effect, not during drawing | S |
| 22 | PERF-3, PERF-4, PERF-6 | One day refresh at start; `remember` Home lists; read only settings in receivers | S |
| 23 | UX-6, UX-8, UX-9, CONS-6 | 48 dp goal buttons, stronger light-theme goal colours, one money-out colour ([Mockup 10](mockups/img/10-contrast-and-touch.png)) | S |
| 24 | UX-7 | TalkBack labels for icon-only buttons and charts | S |
| 25 | UX-2 | Make "See all" under Coming up lead to a list that has the items (interim fix before Phase 3, item 30) | S |

**Dependencies.** Items 12 to 18 each start with a failing test copied from the reviewers' throwaway tests. Item 25 is a stop-gap; item 30 replaces it.

## Phase 3: Medium-term (simplify; these need your picks first)

| # | Finding | Decision to make | Mockup | Effort |
|---|---|---|---|---|
| 26 | PROD-3, PROD-1 | One saving model: Free and Set aside per account, with goals as named parts of Set aside, so app balances match the bank again | [3](mockups/img/03-one-way-to-save.png) | L |
| 27 | PROD-4, ARCH-5 | Settings diet: 6 top rows plus 3 ready-made styles | [4](mockups/img/04-settings-diet.png) | M |
| 28 | PROD-12 | Money tab split into Accounts / Goals / Coming up, or a short overview | [2](mockups/img/02-money-tab-structure.png) | M |
| 29 | PROD-5 | Widget, app shortcuts and Quick Settings tile | [6](mockups/img/06-quick-add.png) | M |
| 30 | PROD-6, CONS-2, UX-2 | One Coming up list with one way to add a future item | [1](mockups/img/01-coming-up-one-place.png) | M |
| 31 | PROD-10 | Budget alerts at 80 % and 100 %, and the effect shown on + | [7](mockups/img/07-limit-alerts.png) | S–M |
| 32 | PROD-9 | "Did Lohn arrive?" confirm step for recurring income | [8](mockups/img/08-confirm-recurring.png) | M |
| 33 | UX-1 | What + does on the Money tab | [12](mockups/img/12-plus-button.png) | S |
| 34 | UX-10, PROD-17 | Put in a goal from + and from the month wrap-up | (part of 3) | S |
| 35 | CONS-3, CONS-4, CONS-5 | One sheet component, one button set, the same layout for add and edit | – | M |

**Dependencies.**
- Do 26 before 34, because the wrap-up and + need the new model.
- Do 30 before 33, because + on the Money tab depends on where future items live.
- Do 27 before adding any new look option.
- Do 26 after Phase 2, because the seam fixes add the tests that keep the migration safe.

## Phase 4: Long-term (structure and polish)

| # | Finding | What to do | Effort |
|---|---|---|---|
| 36 | ARCH-1, CQ-1 | Move money logic out of EntrySheet and MoneyScreen into core (`EntryMath`, `Ops.saveEntry`), and split the 600-line composables | L (step by step) |
| 37 | ARCH-2 | A `WalletStore` in core; the ViewModel becomes a thin adapter | M |
| 38 | ARCH-4 | Numbered schema migrations; remove `cats3` / `moneyIn2` style flags | M |
| 39 | ARCH-6 | A saveable back stack instead of about 30 nullable flags | M |
| 40 | CQ-5, CQ-6, CQ-9, CQ-11 | Typed ids and events, system titles as codes, one hide-amounts path, one file reader | M |
| 41 | PROD-11 | CSV export of a month or a year | S |
| 42 | PROD-14, PROD-13, PROD-16, PROD-18 | Decide whether to keep Pay & cards and the calculator buttons; remove dead settings | S–M |
| 43 | UX-13, UX-14 | Width cap and two panes on tablets and in landscape; check large fonts | M |
| 44 | ARCH-9, PERF-2, PERF-5, PERF-7, PERF-8, CQ-12, DEBT-4 | Lint in CI, baseline profile, smaller performance and duplication clean-ups | S each |
| 45 | SEC-11 to SEC-14 | Hide amounts in the app switcher and on the lock screen by default, a stronger PIN option, encrypted backups | S–M |

## Suggested sequence

```
Phase 1 (1-2 days) ─► Phase 2 (about 1 week) ─► your picks on Mockups 1-4, 6-8, 12
                                                  │
                                                  ├─► Phase 3 (2-3 weeks, one PR per decision)
                                                  └─► Phase 4 runs alongside, one small refactor PR per feature touched
```
