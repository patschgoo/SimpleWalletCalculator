# SimpleWallet: executive summary (round 2)

This is the audit of `patschgoo/SimpleWalletCalculator` at commit `08828b6` (main, 10 Dec 2026), done in two rounds by 11 reviewer reports.
- Round 1 had seven specialists: architecture, code quality, logic, UI/UX, performance, security and product.
- Round 2 added integration across features, QA and runtime testing, a cross-check that challenged all 113 round-1 findings, and an independent red team that never saw the other reports.
- The final synthesis merged duplicates, settled disagreements and re-ranked everything by real impact for one person on one phone.

The details are in [FULL_AUDIT.md](FULL_AUDIT.md) (116 findings), [FINDINGS.json](FINDINGS.json), [PROJECT_MAP.md](PROJECT_MAP.md) and [agents/](agents/).

## Overall assessment

The foundation is solid. The core money logic is pure Kotlin with 159 passing tests. QA ran a 2-year simulation of daily German use (salary, rent, subscriptions, cash, credit card, goals, a USD trip, lending, a currency switch, about 827 steps per run) and found **no** broken balances, no lost money between accounts and no JSON round-trip errors. 3,000 random file corruptions caused no crash. The released APK is signed with your private key.

The weak spots are **where features meet**. The app gained 57 PRs of features in 3 days. Each works alone, but goals, backups, balance corrections, refunds, payday filling, reminders and the Budget views make different assumptions about each other. Four reviewers independently found the same worst bug at one of these seams. The other big issue is size: about 86 settings and 7 ways to "save" go against your original wish for "few settings, simple".

No finding is CRITICAL. There are **6 HIGH, 41 MEDIUM and 69 LOW** findings.

| Area | Score (1–5) | In one line |
|---|---|---|
| Core money logic | 4 | Simulated 2 years without a balance error; bugs sit at feature seams |
| Data safety | 3.5 | Atomic saves and crash-proof loading; but some backups lose goal money |
| Security | 4 | Fine for a personal app; notification "Mark paid" can hit the wrong item |
| Architecture | 3 | Clean core, a do-everything ViewModel, 12.6k lines of untested UI with money logic inside |
| Performance | 3.5 | Fine today; whole-wallet save on the main thread grows with every month |
| UI look | 4 | Calm and consistent; small contrast and touch-size gaps |
| UX simplicity | 2.5 | Too many places and words for the same idea |
| Product fit | 3.5 | Covers your whole Notes list, plus a lot more than asked |

## The 6 HIGH findings

1. **Some backups lose goal money (INT-1).** Found independently by 4 reviewers (INT-1, RT-2, XC-1, QA) and proven by test.
   - "This month" or "Balances" backups, and safety copies that leave history out, drop the entries that hold goal money.
   - The account balances already have that money taken off, so after a restore 500 € is simply gone.
   - The default safety copy (full history) is safe.
2. **Correcting a balance to the bank double-counts goal money (PROD-1 with RT-1).** "Put in" moves money out of the account in the app, but it's still in the bank. Typing the bank figure in "Correct balance" adds it back a second time, and Net worth leaves goal money out. The goal model is your own decision from PR 57; this bug can be fixed inside it. [Mockup 13](mockups/img/13-correct-balance.png)
3. **"Correct balance" never counts as spending (PROD-8 with RT-3).** Every forgotten expense later fixed by correcting the balance still shows as money left to spend, so "Left to spend" drifts too high over the months. (Counting cash already asks "Spent it / Counted wrong".) [Mockup 13](mockups/img/13-correct-balance.png)
4. **Refunds are booked as income and fill goals (QA-1).**
   - Received money called "Rückerstattung", "Retoure", "Storno" or "Refund" gets no category, so it is booked as Income.
   - A 29,99 € refund then triggered payday filling of 200 € into a goal.
   - A refund detector already exists in core; the app just never calls it. [Mockup 14](mockups/img/14-refund-received.png)
5. **Putting money into a goal never checks the source account (LOG-1).** Payday filling runs by itself and overdrew Giro to −6.000 € in QA's test, showing only the normal "went into a goal" message. [Mockup 5](mockups/img/05-goal-put-in-guard.png)
6. **"Mark paid" on a notification can mark the wrong payment (SEC-1 with INT-10).** There are two separate causes. Two notifications share one Android intent identity, and ids are reused after "Delete all data" or a restore while old notifications stay live.

## Other important findings (MEDIUM)

- **The app disagrees with itself (INT-4, INT-8, INT-9).**
  - Home, Calendar, notifications, Budget and keep mode use five different rules for "what is still coming".
  - The month wrap-up can say "You spent 800 € of 1.000 €, 50 € over".
  - Paid planned payments without a category don't appear in Budget at all.
- **Goal seams (RT-5, INT-6, plus LOG-3 at LOW).**
  - A salary paid at month end (normal in Germany) fills the goal for the month that is ending.
  - Deleting and re-entering an income fills a goal twice.
  - After a main-currency switch, goals can't be filled at all.
- **Past changes rewrite history (RT-4, RT-7).** Entering a forgotten expense with its real date permanently cuts savings, and in "Keep at least" mode putting money aside today changes past months.
- **Silent failures (SEC-3, SEC-4, INT-5).**
  - A failed save crashes the app.
  - A failed load silently shows first-run Setup.
  - Changes that did nothing still show a success message.
- **Category guessing gaps (QA-2).** Insurance and Phone & internet have no words in the dictionary, so Telekom, Vodafone and O2 go to Home. 16 of 106 everyday German inputs got a wrong or no guess.
- **Structure (ARCH-1, ARCH-2, PERF-1).** Money logic sits in untested UI files, one class does everything, and the whole wallet is turned into JSON on the main thread for every change.

## The biggest opportunities

1. **Make "the bank is the truth" a habit (RT-17, PROD-8).** A short "Check with your bank" step per account after payday. It turns any difference into spending or a correction, so the app never drifts. [Mockup 13](mockups/img/13-correct-balance.png)
2. **Decide where goal money lives (PROD-3, RT-16).** Keeping it inside the account as a labelled "set aside" part would remove INT-1, PROD-1 and LOG-3 at the root. This changes your PR 57 choice, so it is offered as a choice, not a fix. [Mockup 3](mockups/img/03-one-way-to-save.png)
3. **One "Coming up" list (INT-4, UX-2, PROD-6)** with one rule for what counts. [Mockup 1](mockups/img/01-coming-up-one-place.png)
4. **Logging from outside the app.** A widget, shortcuts and a Quick Settings tile (PROD-5). [Mockup 6](mockups/img/06-quick-add.png)
5. **Budget alerts and a salary confirm step** (PROD-10, PROD-9). [Mockups 7](mockups/img/07-limit-alerts.png) [and 8](mockups/img/08-confirm-recurring.png)
6. **Fewer settings.** Three ready-made styles instead of about 37 look switches. This is your call, since you asked for many of them (PROD-4). [Mockup 4](mockups/img/04-settings-diet.png)

## Questions only you can answer

These come from the red team, and each changes what gets built:
1. Should goal money stay **inside** the account as set-aside money, or keep leaving the balance as it does now (PR 57)?
2. Is the **bank or the log** the truth when they differ?
3. Should the **month start on payday** instead of the 1st? This would fix RT-5 for an end-of-month salary.
4. A short **feature freeze** to fix the seams first?
5. Which half of the settings would you delete?
6. Are backups **without history** worth keeping, given what they lose (INT-1)?

## Recommendation

Fix the 6 HIGH findings and the cheap MEDIUM seams first. Most are S-sized, and each gets a regression test copied from the reviewers' proof tests. Then answer the questions above, then simplify. Keep the core and the JSON file; no rewrite is needed. The order is in [PRIORITIZED_ACTION_PLAN.md](PRIORITIZED_ACTION_PLAN.md).

## What this audit could not do

- **The app was not run.** Android SDK downloads are blocked here; QA tried 7 sources. No screen was seen running. The "Today" mockups are redrawn from the code, all in dark mode.
- **Device behaviour wasn't checked.** That covers TalkBack, alarms under Doze, Google backup restore and phone-speed timings. Those findings are marked Potential or Likely.
- **Not done at all:** a dependency CVE scan, and the GitHub secrets settings.
