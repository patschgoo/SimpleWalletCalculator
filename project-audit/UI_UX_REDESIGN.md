# SimpleWallet: UI/UX redesign

The current look (Inter, calm off-white background, white cards with 20 dp corners, Cobalt accent, red for money out and green for money in) is a good base, and the redesign keeps it. Most UX problems are about **structure**: too many places, words and switches for the same idea. They are not about style.

**All mockups are in dark mode** (your rule), using the app's own dark palette from `Theme.kt` (#0E0F12 background, #17191D cards, Cobalt #9AA7FF accent with dark text on it).

**How to read the mockups.**
- Each mockup is one image: **Today** (redrawn from the current code), then options **A**, **B** and so on, each on its own phone, side by side.
- A red outline marks what changed. "Suggested" marks the reviewers' pick.
- The HTML sources are in [mockups/src/](mockups/src/) and the images in [mockups/img/](mockups/img/).
- Because the app couldn't be run here, the "Today" phones are faithful redraws from the Compose code and the design tokens in `Theme.kt`, not screenshots.

## Design principles going forward

1. **One idea, one place, one word.** Each money concept ("set aside", "coming up", "owed to you") should have one home screen and one name used everywhere.
2. **+ is for logging.** The big button always does the most common thing.
3. **Defaults over settings.** A new look choice only gets added if another one goes.
4. **Show the effect before it happens.** When an action changes balances, the sheet says what the balance will be after it.
5. **Same component, same job.** One sheet style, one button set, the same layout for adding and editing.
6. **Readable by everyone.** 48 dp touch targets, 4.5:1 contrast for text, 3:1 for rings and bars, TalkBack labels on icon buttons.

## Mockups

| # | Mockup | Fixes | Options | Suggested |
|---|---|---|---|---|
| 1 | [All "coming up" money in one place](mockups/img/01-coming-up-one-place.png) | UX-2, PROD-6, CONS-2 | A: one Coming up page in date order with type labels and one "+ Add". B: a Coming up section on the Money tab | A |
| 2 | [Money tab structure](mockups/img/02-money-tab-structure.png) | PROD-12, UX-16 | A: segmented Accounts / Goals / Coming up. B: short overview with one summary row per area | A |
| 3 | [One way to save](mockups/img/03-one-way-to-save.png) | PROD-3 (UX-3), PROD-1 | A: every account shows Free and Set aside, and goals are named parts of Set aside. B: keep the features, unify the words, add ⓘ explainers | A (subjective) |
| 4 | [Fewer settings, easier to find](mockups/img/04-settings-diet.png) | PROD-4 (UX-11), ARCH-5 | A: 6 top rows plus a Look page with 3 ready-made styles. B: one list with search and "More options" | A |
| 5 | [Put in can't empty an account](mockups/img/05-goal-put-in-guard.png) | LOG-1, LOG-2 | A: show free money per account and cap it. B: warn and offer a split | A |
| 6 | [Log spending without opening the app](mockups/img/06-quick-add.png) | PROD-5 | A: 4×1 home-screen widget with +. B: long-press shortcuts plus a Quick Settings tile | A (B is cheap to add too) |
| 7 | [Budget alerts](mockups/img/07-limit-alerts.png) | PROD-10 | A: notifications at 80 % and 100 % plus Settings rows. B: the + sheet shows "After this: 38 € left" | A |
| 8 | [Confirm salary and bills](mockups/img/08-confirm-recurring.png) | PROD-9 | A: "Did Lohn arrive?" card plus an "Ask me first" switch. B: auto-book with an "auto" badge and a check list | A |
| 9 | [Recover a wallet that won't open](mockups/img/09-wallet-recovery.png) | SEC-4, SEC-3 | A: a recovery screen with choices plus a save-failed banner. B: restore silently with a toast | A |
| 10 | [Contrast and touch size](mockups/img/10-contrast-and-touch.png) | UX-6, UX-8, UX-9, CONS-6 | One "After": darker light-theme goal colours (all ≥ 4.5:1), 48 dp buttons, money out red everywhere. Includes a contrast table | After |
| 11 | [Tablet and landscape](mockups/img/11-tablet-landscape.png) | UX-13 | A: side rail and two columns, capped at 840 dp | A |
| 12 | [What + does](mockups/img/12-plus-button.png) | UX-1 | A: + always logs spending, sections get their own "+ Add". B: on Money only, + opens a small chooser | A |
| 13 | [Correct balance asks what the difference was](mockups/img/13-correct-balance.png) | PROD-8, PROD-1, RT-17 | A: the sheet shows "700 € + 300 € in goals = 1.000 €" and asks Spent it / Just correct it. B: a monthly "Check with your bank" card per account | A |
| 14 | [Refunds recognised on +](mockups/img/14-refund-received.png) | QA-1 | A: refund words pick "Refund · lowers spending in Shopping", with no goal filling. B: ask "income or money back?" once per name | A |

### Notes per mockup

1. **Coming up.**
   - Today, Home's "See all" and "3 more on the Money tab" both switch to the Money tab, which has no Coming up list. Entries saved with a later date (`l.scheduled`) are only listed on Home (HomeScreen.kt:409).
   - Option A replaces four ways to enter a future payment with one list.
2. **Money tab.** It stacks 11 blocks today, so on a phone your accounts and goals are several screens apart.
3. **Saving.** This one is subjective and a product decision. It also answers PROD-1: if goals are parts of "set aside" inside an account, app balances equal bank balances again. You chose the current goal model on 10 Dec, so this is offered as a direction to discuss, not a fix.
4. **Settings.** About 86 controls, about 37 of them looks or remembered views. Under A, nothing is lost; the look choices move behind "Customise…".
5. **Put in.** Today's phone shows the effect that the app hides: the account goes negative and the saved part is wiped (confirmed by test).
6. **Quick add.**
   - Option A is a small Glance widget.
   - Option B uses static shortcuts from a `shortcuts.xml` plus a `TileService`.
   - Neither needs new permissions.
7. **Budget alerts.** These use the existing reminder notification channel and receiver.
8. **Confirm salary.** Option A also fixes the "salary came late or was a different amount" case without editing entries afterwards.
9. **Recovery.** The safety copies and `.bak` already exist; this screen only makes them reachable.
10. **Contrast.** This mockup was redone for dark mode.
    - In dark mode the goal colours are fine (6.5 to 10.5:1 on #17191D), so the dark mockup shows the parts that are still wrong:
      - white text on recurring tiles: #E91E63 is 4.35:1 and #16A34A is 3.30:1, so use #C2185B and #15803D;
      - empty tick rings at 2.14:1 (use #737983);
      - 32 dp goal buttons (should be 48 dp);
      - the money-out colour differing between Home and Budget.
    - On the light theme the goal colours measure 1.67 to 2.72:1, below 3:1. Proposed light-theme colours, each at least 4.5:1: #DB2777, #2563EB, #15803D, #A16207, #7C3AED, #0F766E (UX-8).
11. **Tablet.** The app has no width cap today. Landscape phones also cut the lock screen and the + sheet (UX-13, Potential; needs a device check).
12. **+ button.** The behaviour comes from the "plus follows the page" setting (default on). The TalkBack label "Log spending" is wrong on those pages in any case.
13. **Correct balance.** Fixes two HIGH findings in one sheet: goal money is no longer counted twice, and forgotten spending counts against the month. Option B builds the habit of checking against the bank (RT-17).
14. **Refunds.** Core already has `Recognition.isRefund`; the sheet only needs to use it.

## UI/UX findings without a mockup

These are small enough to describe in words. Details are in [FULL_AUDIT.md](FULL_AUDIT.md).

| ID | Change |
|---|---|
| UX-4, PROD-7 | Update texts that describe removed or changed switches ("not counted", "Protect it in my budget"). CONS-1 ("Both") was rejected by the cross-check |
| UX-7 | Content descriptions for icon-only buttons, the charts and the custom switch |
| UX-12 | Budget › Calendar: one control row instead of three stacked segmented controls |
| UX-14 | Check at 130 % and 200 % font scale; nothing under 11 sp (some amounts are 9.5 sp) |
| UX-15 | Tapping a goal entry in Recent should open its goal |
| UX-17 | Categories page: tiles first, editor opens as a sheet |
| CONS-3 | Add and edit sheets use the same layout |
| CONS-4, CONS-5 | One sheet component (7 today), one button family, one way to delete, one "add" style |
| CONS-7 | Manage accounts in one place, with one way to reorder |
| CONS-8 | One way to pick a single option (segmented, pills or radio cards, chosen by number of choices) |
| CONS-9 | A type scale (for example 12 / 13 / 15 / 18 / 24 / 40) and three corner radii (12 / 16 / 20) instead of 14 sizes and 21 radii |
| PROD-15 | Remember the account per word ("Bäcker" → Bargeld) as well as the category |
| PROD-16 | Merge "Hidden items", "Hide amounts" and "Show money owed" under one Privacy row |

## Current screens reference

The UI reviewer's detailed description of every screen as it is today is in [reference/current-screens.md](reference/current-screens.md). It covers tokens, components, Home, Budget, +, Money, the sheets, Settings, Setup and the lock screen. The "Today" mockups were drawn from it.
