# SimpleWallet: feature recommendations

Product view: what to add, change, merge or remove. Most of this is **subjective** (your call). Items that are bugs are in [FULL_AUDIT.md](FULL_AUDIT.md).

## Original wish list vs. what the app does today

| Your Notes list / wish | In the app | Verdict |
|---|---|---|
| Log amount + what for | + sheet, keypad, category guessed live | Strong, the best part |
| Categories with icons | Spending and money-in categories, switches per direction | Done, but each category carries 5 flags (PROD-18) |
| Balance per account + total | Home tiles, Total, Net worth | Done; goal put-ins now make balances differ from the bank (PROD-1) |
| Spending limit vs savings | Spend up to / Keep at least / count recurring switch | Done |
| Monthly reset keeping balances | Month wrap-up card | Done |
| Savings target ("Ready") | Goals ×3, saved part, Savings accounts, locked, cash Saved pocket, income split, Put aside | Overbuilt (PROD-3) |
| Upcoming dated expenses, expected money, debts | Planned, Expected, Owed, Lent, dated entries | Done, but spread over 3 places (PROD-6) |
| ~40 € subscriptions, ~1.800 € salary | Recurring page | Strong; salary is booked without confirming (PROD-9) |
| Cash by bills and coins | Two pockets with counts | Done |
| Trade Republic cash + shares | Stocks account with live prices | Done |
| Light/dark | Theme setting | Done |
| **Few settings** | About 86 controls | **Not met** (PROD-4) |

## Features to add

| Priority | Feature | Why | Finding | Mockup |
|---|---|---|---|---|
| MEDIUM | Home-screen widget, app shortcuts and Quick Settings tile for logging | The data is only as good as the logging habit, and today every log starts by finding and opening the app | PROD-5 | [6](mockups/img/06-quick-add.png) |
| MEDIUM | Budget alerts at 80 % and 100 % (and category limits) | The app knows you're about to go over, but only says so when you open Budget | PROD-10 | [7](mockups/img/07-limit-alerts.png) |
| MEDIUM | "Did your salary arrive?" confirm step | Late or different salaries make the app wrong until you find and edit the entry | PROD-9 | [8](mockups/img/08-confirm-recurring.png) |
| MEDIUM | Recovery screen when the wallet can't be opened | Today a failed load silently shows first-run Setup | SEC-4 | [9](mockups/img/09-wallet-recovery.png) |
| LOW | CSV export (month or year) | Your data can only leave the app as the app's own backup format | PROD-11 | – |
| LOW | Remember the account per word ("Bäcker" → Bargeld) | Saves 3 taps on every cash purchase | PROD-15 | – |
| LOW | Month-end review in 3 steps: spent vs limit, leftover into a goal or savings, "check balances with your bank" | Replaces your old monthly Notes rewrite; today Put aside only reaches the default account's saved part | PROD-17 | – |
| LOW | Tablet and landscape layout | Nothing caps the width today | UX-13 | [11](mockups/img/11-tablet-landscape.png) |

| HIGH | Refund recognition on + (the detector exists in core but is unused) | Refunds are booked as income and trigger payday goal filling | QA-1 | [14](mockups/img/14-refund-received.png) |
| HIGH | "Correct balance" asks whether the difference was spending | Forgotten expenses fixed by correction never count as spending | PROD-8, RT-3 | [13](mockups/img/13-correct-balance.png) |
| MEDIUM | "Check with your bank" step per account after payday | Stops slow drift between app and bank; makes the bank the truth | RT-17 | [13](mockups/img/13-correct-balance.png) B |
| MEDIUM | Option "month starts on payday" | A salary on the 30th belongs to next month's budget and goals | RT-5 | – |
| MEDIUM | Fuller category dictionary (Insurance, Phone & internet, Bahn, Prime…) | 16 of 106 everyday German inputs got a wrong or no guess | QA-2 | – |

Checked and already present, so not recommended: search, year view, Undo, backups, app lock, reminders.

## Features to change or merge

1. **One saving model (PROD-3, PROD-1).**
   - Every account shows *Free* and *Set aside*, and goals are named parts of *Set aside*.
   - App balances then always equal bank balances.
   - Locked accounts and the cash Saved pocket fit the same idea.
   - This changes the goal model you picked on 10 Dec, so it is a proposal to discuss. [Mockup 3](mockups/img/03-one-way-to-save.png)
2. **One "Coming up" list (PROD-6, UX-2).**
   - Planned, expected, owed to you, recurring and entries with a later date go in one list in date order, created from one place.
   - "I'll get money" from a person is currently booked as Salary when it arrives (PROD-2). A single model removes that kind of mix-up.
   - [Mockup 1](mockups/img/01-coming-up-one-place.png)
3. **Money tab in three parts (PROD-12): Accounts, Goals and Coming up.** [Mockup 2](mockups/img/02-money-tab-structure.png)
4. **Settings diet (PROD-4).**
   - 6 top rows plus 3 ready-made styles; the rest goes behind "Customise…".
   - House rule: no new look setting unless one goes. [Mockup 4](mockups/img/04-settings-diet.png)
5. **"Correct balance" and "Count my cash" should behave alike (PROD-8).** Both should ask whether the difference was spending or a correction.
6. **One privacy row (PROD-16).** Hide amounts, Hidden items and Show money owed go together.
7. **Put in from + and from the month wrap-up (UX-10, PROD-17).**

## Features to consider removing or hiding

These are subjective. The cross-check confirmed that each was added at your request (it marked them "User decision"), so nothing should go without your OK.

| Feature | Why question it | Lighter option |
|---|---|---|
| Pay & cards (wallet-app launcher, loyalty barcodes) | Outside the money-tracking job; adds manifest queries and a dependency | Keep, but off by default (it already is) and out of the Money tab's main list |
| Currency calculator buttons on Home and the Travel card | A third entry point for currency maths | Keep only inside the + sheet's currency row |
| Live Yahoo stock prices | Unofficial API that can break or be blocked at any time | Keep, with a clear "price from dd.MM." label and a manual fallback (exists) |
| Settings › Screens (remember or reset each view) | Settings about settings | One switch, "Remember where I was" |
| Dead settings and paths: `Entry.Goal`, `Goal.protect`, `recurringInBudget`, `fxLent`, `fxMove` | No longer reachable or used | Remove with the schema-migration step (PROD-13) |

## Bigger product directions

These are the reviewers' proposals, in suggested order:

1. **Bank-true balances.** App balance always equals bank balance, with an occasional "Check with bank" prompt. This is the basis of trust.
2. **One Coming up timeline.** Each item has a date, an amount in or out, an optional person, and "auto-book" or "ask me".
3. **Simple by default.** About 15 visible choices; multi-currency controls appear only after a second currency is used.
4. **Logging-first.** Widget, shortcuts, remembered accounts and budget nudges.
5. **Month-end ritual.** A guided 30-second review that feeds goals and checks balances.
