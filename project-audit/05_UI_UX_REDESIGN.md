# 05 UI/UX redesign

Baseline `9f591de`. Source: A04 (UI/UX), A05 (product), A10 (sweep), and the synthesis's review of the decision page. Every statement about screens is **from source**: the app was never run. The decision page frames were rebuilt from the theme tokens and composables, not captured.

Decision page: https://claude.ai/artifact/4tX4ZGeVHawQnQ8LNMtgzT (local file `mockups/decision-page.html`, 24 items; items 21–24 were added by A04 in the update pass and render-checked). Item-to-finding map: `06_MOCKUP_INDEX.md`. **Nothing here is built before the owner's pick.**

## 1. Where the UX stands

Good, and worth keeping:
- Short daily paths (log spending: 2 taps + digits; payday and bills: 0–1 taps).
- Base colour tokens pass contrast in dark and light. Touch targets are mostly 48 dp. German fits on a 360 dp phone almost everywhere (measured with Inter).
- PR 59 surfaces done well: the goal Set aside dialog with Max and an explanation, the recovery screen, the save-failed banner with "Try again".

What costs the user most:
1. **Goal money is handled in three places that behave differently** (UX-001, UX-002, UX-011). Release for a goal hides in its edit form.
2. **Two vocabularies** for the same money: Savings / Saved / to savings vs Free / Set aside (UX-005, UX-004, LOGIC-011).
3. **Three different "what's left" numbers** with nothing linking them, and no forecast (PROD-101, PROD-102).
4. **Duplicates and dead ends**: Coming up lists planned and owed money twice (UX-006). Goal rows in Recent look tappable but do nothing (UX-011). Paying back through + leaves the debt open (PROD-103).
5. **Text drift** after the Settings rewrite (CODE-04): Help points to rows that are gone.
6. **Typed input is lost without a question** outside the + sheet (update pass, RC-10): a category name typed just before Back (INV3-01), a cash count after "Done" (INV2-05), a half-typed + entry when the lock engages (INV1-02).
7. **Cut German labels on the owner's phone** (update pass, RC-13): the recurring form's main button, the Home "money in has categories" card, the Budget top card in "Keep at least" mode (ADD-01, ADD-02, INV1-01). Measured from the app's fonts, not seen.
8. **A sign trap on credit cards** (INV2-01): Correct balance expects a minus number while the card sheet shows the debt as a plus number.

## 2. Synthesis view per decision page item

"Agree" means I would recommend the same option as A04. All 24 items address a confirmed or partly confirmed finding (items 9, 14 and 18 are now owner's-call items, because their findings became SUBJECTIVE after the owner-decision check). None is removed.

| # | Goal | Finding(s) | A04 rec. | Synthesis view |
|---|---|---|---|---|
| 1 | Goal money in one sheet | UX-001, UX-002, LOGIC-005 | A | Agree. Build it on the RC-02 core rule so the "In Girokonto … · Tagesgeld …" line can never add up to more than the balance. Owner check: A keeps Release inside the goal sheet, which matches the owner's rule "buttons = main only, Take out lives in the goal sheet"; no Release button on the goal row |
| 2 | One set of saving words | UX-005, PROD-106, UX-004 | A | Agree. Include Budget "Saved" (LOGIC-011) in the same sweep. Owner check: keep the picked words Everyday / Savings, Set aside / Release and the "Auto" tag; only the leftover old words change |
| 3 | One "what's left" number | PROD-101 | A | Agree. B changes the owner's chosen default mode; only pick B on purpose |
| 4 | Month-end forecast | PROD-102 | A | Agree. Define the formula in core first (spendable − bills still due + income still due ± planned/owed), with a test |
| 5 | + Received closes "owes you" | PROD-103 | A | Agree. P1 finding. The core link (RC-03) is needed whatever is picked |
| 6 | Backups that leave the phone | PROD-104 | B | Agree with B. "Back up now" on the reminder and true Help text are done anyway: they need no pick |
| 7 | Coming up without duplicates | UX-006 | A | Agree |
| 8 | Goal entries in Recent open something | UX-011 | A | Agree, but A only makes sense if item 1 is A. If item 1 is not A, prefer C here |
| 9 | Settings diet | PROD-105 | A | Changed in the update pass: the owner picked these options, so this is a preference (SUBJECTIVE). I would not recommend A over "keep today"; it is the owner's call |
| 10 | Setup continues with pay, rent, subscriptions | PROD-107 | A | Low value now: the only user has finished setup. Fine to answer "keep today" |
| 11 | Card debt in the account's free money | RED-01 | A | Agree. The core cap fix (P1) ships whatever is picked. The options only change what is shown |
| 12 | Trip goal and travel mode | RED-03 | A | Agree, after owner question Q15 (should goal money be spendable in travel mode?). "Savings become spendable" itself is the owner's decision |
| 13 | Budget chart compares like with like | RED-04 | A | Agree |
| 14 | Budget calendar selectors | UX-017 | A | Owner check: the selectors were owner picks; only the 9.5 sp amount size is a real problem. "Keep today" plus bigger numbers is fine |
| 15 | Lock screen in phone landscape | UX-009 | A | UX-009 is UNVERIFIED (measured from source). B (scroll) is the cheaper safe choice if the owner never uses landscape |
| 16 | Settings summaries in German | UX-014 | A | Agree |
| 17 | Budget warning notification | UX-016 | A | Agree |
| 18 | Goal form wording | UX-013 | A | Owner check: "Keep it when it's full" is the owner's own wording. The only argument for a change is that "Keep" now also names another button (PR 60). Owner's call |
| 19 | Typed cash count | PROD-110 | A | Agree. The "Keep my last count" switch stays (owner pick, PR 51) |
| 20 | Tablet sheets cover the side rail | UX-010 | A | Agree |
| 21 | "Check my data" card | SYN-03 | A | Recommend a Home card only when a problem is found, plus a row in Backup & about. Repairs must be opt-in, one tap each, with Undo |
| 22 | Credit card: Correct balance | INV2-01 | A | Recommend: on a card, the field is "Owed now" and takes a plus number (the app negates it), as the new-card dialog already does. Second best: ask "Did you mean −250 €?" when the sign is opposite. Both fix the fake income |
| 23 | Budget top card in German "Keep at least" | INV1-01 | A | Recommend the limit or keep value on its own line (or the 3-stat layout), so the spent figure always has room. Draw it at 360 dp in German with a 5-digit keep amount |
| 24 | Long German button labels | ADD-01, ADD-02, ADD-03 | A | Recommend shrink-before-"…" in the shared buttons (one fix for every row, rows stay equal) plus shorter German words where the owner prefers them. Show font scale 1.0 and 1.3 |

## 3. UX fixes with no visual choice (no item needed)

- **CODE-04 / UX-012 / PROD-111:** fix every stale "Settings › …" path and old button name in EN and DE, then add a text test (RC-08).
- **UX-003:** cap the account Set aside / Release keypad to what is possible (comes with RC-02).
- **UX-007:** darker goal colour tokens on the light theme. A token change. The owner's rule is dark-mode mockups, so there is no frame. Needs only a yes.
- **UX-008:** TalkBack on/off states, selected tab, labels on colour swatches.
- **UX-015, ARC-10, RED-05, RED-07:** copy and logic fixes with one obvious answer.

## 4. What the page was missing (closed in the update pass)

- **SYN-03 "Check my data" card** is now item 21. Items 22–24 came from the inventory and the layout check. A04 drew them and re-ran the render check (24 items, 0 errors); the synthesis agrees with A04's recommended option A on all four (`06_MOCKUP_INDEX.md`).
- **No item needed** for the other update-pass UX fixes: typed input kept (RC-10), TalkBack and touch sizes in the shared components (RC-11), wording fixes (ADD-08, INV3-16, INV3-10), the restore button on Setup after "Delete all data" (INV3-04; one obvious answer).

## 5. Design direction

Stay dark-first, with the current tokens and Inter. One glossary (Free / Set aside; account type Everyday / Savings). One hero number, plus at most one muted helper line. Goals in one sheet. Fewer settings pages. Use the 48 dp touch rule everywhere, including the colour swatches. No label is ever cut: shrink first, shorter words second, and keep buttons in a row equal (owner rule).
