# 05 UI/UX review and redesign direction — round 4

Sources: A04 (UI, languages, C1, C10 inventory), A05 (product, tap counts), red team, and SYN. Rung: text fit at rung 4 (Inter font in headless Chromium), everything else at rung 5. Nothing was seen on a phone. The decision page items are listed in `06` and specified in `mockups/items-spec.json`.

## Verdict

The new features look and behave like the old ones. They use the same sheets, segmented controls, toasts with Undo, and wide-layout side panels, and German is complete. The UX costs of round 4 come from **growth**, not from style:
1. features no one can find (Help, long-presses, bank features filed under Backup);
2. a heavier + sheet;
3. small German cuts that break the owner's own rules;
4. a partner flow that is fine when it works and silent when it doesn't.

## Daily jobs (A05, counted from code)

| Job | Round 3 | Now | Comment |
|---|---|---|---|
| Card purchase, repeat name | 5 taps + typing | 3 taps + digits (recent chip) | Better |
| Cash with bills | 5 | 6 (bills confirm, D-14) | The owner's choice |
| What's left today | 0 | 0, but up to 6 notice cards can sit above the hero | Watch this |
| Refund | ≈5 + typing | 3, no typing | Clearly better |

## Problems by theme and the direction for each

| Theme | Findings | Direction | Item |
|---|---|---|---|
| Discoverability | PROD-208, UX-002 | Help answers for the 14 Dec features and a one-time long-press hint | 22 |
| Settings filing (D-03) | PROD-210, UX-016 | File by purpose: a "From your bank" section under Accounts. The owner decides | 23 |
| + sheet weight | PROD-212, UX-011, UX-005 | Two chip rows; the refund row only on non-income categories and on one line | 24 |
| Owner text rules in German | UX-003, 004, 006, 007, 009, 010, 013, 020, PROD-207 | Glossary words, short one-line labels, equal buttons; a test enforces them (UX-019) | 25 |
| Partner flow | UX-001, UX-008, plus the P0 behaviour | 2×2 picture grid; each error names the next step; the dialogs for unshare, re-pair and restore say what happens on the other phone | 1–5 |
| Honest numbers | RC-02/04/06 findings | The screens keep their look, but the numbers become right or say they are unsure (cash card) | 12–18, 20 |
| Pure black contrast | UX-015 | Outlines at about 1.9:1 | 26 |
| Accessibility | UX-014 | TalkBack labels for the review story, chips and Money ▾ | 21 |

## Rules for the redesign (owner profile §5–6)

- Dark mode. Every option is drawn on its own 360 dp phone, side by side (Today, A, B, C). EN/DE switch.
- Equal-size buttons in a row. No "…". No word split mid-word. No lone last word.
- Use `EvenText`, `WholeWordText`, `FitLine` and `Segmented(fitLabels)`.
- Measure with Inter. A04's measurements are in `evidence/A04/text-fit-results.md`.
- Bug fixes are shown as before/after and labelled "Really broken today" or "Preventive".

## What not to redesign

- Home hero, Budget layout, the goal row "Money ▾", the widgets set (D-18, D-26). No finding asks for it.
- Declined ideas: per-shop account memory, tips cards, bank login sync, AI chat (D-12, D-20). Item 11 (account per *bank app*) is not the declined per-shop memory, and the item says so.

## Not on the decision page, with reasons

- UX-012 (stock gain squeezed): unverified. Measure it first.
- UX-017: folded into item 27 option B.
- RED-109 (split lost abroad): wait for the owner's pick on item 24.
- RED-108 (trade dates): an owner idea for later (`07`).
- RED-104: low impact; no change recommended now.
- PROD-213 (trip tag): an idea (`07`).
