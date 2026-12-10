# SimpleWallet: executive summary

Audit of `patschgoo/SimpleWalletCalculator`, commit `08828b6` (main, 10 Dec 2026), by six reviewers working in parallel: logic, security and reliability, architecture and performance, product, UI/UX and consistency, and code quality. The full list is in [FULL_AUDIT.md](FULL_AUDIT.md) and [FINDINGS.json](FINDINGS.json).

## Overall assessment

SimpleWallet does its core job well. Logging an amount takes 4 taps, categories are guessed in German and English, the money engine is a clean, pure Kotlin core with 159 passing tests, and saving is atomic with a backup copy. For an app built in four days it is unusually careful: a previous review (PR 40) already fixed many data-safety issues, and the reviewers found no CRITICAL problems.

The main risk is growth. In 58 PRs the app gained goals, cash pockets, multi-currency, travel mode, recurring income, shared subscriptions, stocks, Pay & cards and about 86 settings. Each feature works on its own, but they don't always agree with each other. Most of the bugs found are at those seams, for example goals and currency switching, shared payments and deleting, or recurring items and the Budget. The app has also moved far from the original wish for "few settings, simple, smart, beautiful".

**Scorecard (subjective, 1 to 5)**

| Area | Score | In one line |
|---|---|---|
| Core money logic | 4 | Clean and well tested; bugs sit where newer features meet older ones |
| Data safety | 4 | Atomic saves and backups; a failed save or load is still handled badly |
| Security | 3.5 | Fine for a personal app; one notification bug and a signing fallback to fix |
| Architecture | 3 | Good core, but a do-everything ViewModel and 12.6k lines of untested UI with logic inside |
| Performance | 3.5 | Fast enough today; whole-wallet save on the main thread will show with years of data |
| UI look | 4 | Calm, consistent palette and type; some contrast and touch-size gaps |
| UX simplicity | 2.5 | Too many ways to do the same thing, too many settings, a very long Money tab |
| Product fit | 3.5 | Covers every line of the old Notes list, plus a lot more than was asked |

## The biggest problems

1. **Goal "Put in" can empty an account (LOG-1, confirmed by test).** Nothing checks the source account. Putting 4.000 € into a goal from an account with 3.000 € (2.500 € of it set aside) leaves it at −1.000 € and silently wipes the saved part. [Mockup 5](mockups/img/05-goal-put-in-guard.png)
2. **A notification can mark the wrong payment paid (SEC-1).** Two Android notification actions share the same ID, so for payments created one after another, tapping one notification can book the other one as paid. The fix is about 5 lines.
3. **Everything is saved on the main thread (PERF-1), and a failed save crashes the app (SEC-3).** If the wallet can't be loaded, the app silently shows first-run Setup (SEC-4). [Mockup 9](mockups/img/09-wallet-recovery.png)
4. **Seams between features (LOG-2 to LOG-11).** These were confirmed by tests:
   - Switching the main currency breaks goals and shared payments.
   - Deleting a booked shared payment leaves the friends' debts behind.
   - A paused recurring payment drops out of Budget in the month it resumes.
   - Buying a goal counts fully against this month's limit.
   - "I'll get money" from a person is booked as Salary.
5. **Seven ways to "save" (PROD-3).** Saved part, Savings account, locked accounts, the cash Saved pocket, three kinds of goal, the income split and "Keep at least" overlap, and they use clashing words. [Mockup 3](mockups/img/03-one-way-to-save.png)
6. **Settings sprawl (PROD-4).** There are about 86 controls; about 37 only change looks or which view opens. [Mockup 4](mockups/img/04-settings-diet.png)
7. **"Coming up" is scattered (UX-2, PROD-6).** "See all" on Home leads to the Money tab, which doesn't list those items, and some (entries with a later date) can't be found anywhere. [Mockup 1](mockups/img/01-coming-up-one-place.png)
8. **No tests for the app module (ARCH-1), silent errors (CQ-4).** There are 38 catch blocks (10 empty) and no logging. Currency, fee and save logic lives in untested UI files.

## The biggest opportunities

- **Quick logging from outside the app.** A widget, app shortcuts and a Quick Settings tile protect the logging habit the whole app depends on (PROD-5, [Mockup 6](mockups/img/06-quick-add.png)).
- **One "Coming up" list.** Planned, recurring, expected and owed money in one place, in date order (Mockup 1).
- **Budget alerts.** A warning at 80 % and 100 % of the monthly limit, and the effect shown before you save (PROD-10, [Mockup 7](mockups/img/07-limit-alerts.png)).
- **Confirm salary.** "Did Lohn arrive?" instead of booking a fixed amount blindly (PROD-9, [Mockup 8](mockups/img/08-confirm-recurring.png)).
- **A shorter Money tab and Settings.** Split Money into Accounts | Goals | Coming up, and offer three ready-made styles instead of 37 look switches (Mockups 2 and 4).

## Recommendations

1. **Fix first (about 1 to 2 days of work).** LOG-1, SEC-1, SEC-2, SEC-3, PERF-1, the stale help and texts (PROD-7, UX-4, CONS-1), and the duplicate German key (CQ-2). All are small.
2. **Then fix the feature seams (LOG-2 to LOG-11)**, each with a test, before adding new features.
3. **Then simplify.** Make one decision on the saving model, one on Coming up, and one on Settings. These need your picks; the mockups show the options side by side.
4. **Keep the core and the JSON file.** No database or framework rewrite is needed. Move logic out of the UI step by step (see [ARCHITECTURE_REVIEW.md](ARCHITECTURE_REVIEW.md)).
5. **House rule going forward:** no new look setting unless one is removed, and every new feature gets a test that runs it against currency switching, delete and Undo.

## What this audit could not do

- **The app was not run.** It can't be built or run in this environment because the Android SDK download is blocked, so screens were judged from the Compose code. The "Today" mockups are redrawn from that code and are not screenshots.
- **Findings marked Potential need a phone to check.** That covers landscape, font scaling and TalkBack.
- **Not checked at all:** the GitHub secrets settings, a dependency CVE scan and the barcode scanner.
- **Logic bugs were proven with throwaway tests,** written in separate copies of the repo. None are committed.
