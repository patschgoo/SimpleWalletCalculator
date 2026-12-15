# 07 Feature recommendations — round 4

Main point: **fewer new features until the seams are fixed.** Round 4 found 25 reproducible core defects, and almost all of them sit where a new feature meets an old one. The recommendations below respect the decision log. Declined ideas (D-12, the D-20 left-outs) are not proposed again.

## Recommended (in order of value)

| # | Recommendation | Why | Effort | Findings | Decision page |
|---|---|---|---|---|---|
| 1 | **"Check my data" learns the new drifts**: cash count ≠ balance, a duplicated shared account, money in with no category counted as income, ghost shares | Existing users already carry damage from before the fixes. Health.kt has a check/repair framework already (round 3 SYN-03) | S per check | DATA-008, DATA-003, LOGIC-102, LOGIC-109 | after item 21 (no new screen; uses the existing Home card) |
| 2 | **Bank import as a real review list** (all lines, tick boxes, known Moves skipped) | Makes CSV import safe for a whole statement | S | SYN-101, LOGIC-104 | item 10 |
| 3 | **Favourites on the Quick log widget** (one-tap repeat buys with Undo) | The strongest of the four prefill paths, put on the fastest surface | S–M | PROD-211 | item 27 |
| 4 | **Joint account shows the partner's set-aside total** | Both phones agree on "free" without sharing goals | M | PROD-203 | item 7 |
| 5 | **Pay back borrowed money like lending** (switch on +, part payments) | Symmetry with "owes you"; removes a double count | S | PROD-205 | item 17 |
| 6 | **Remember the account per bank app** for notification entries | Notifications come from one bank app per account. This is not the declined per-shop memory | S | PROD-206 | item 11 |

## Ideas worth asking about later (P3, not on the page)

- **Trip tag** (PROD-213): travel mode adds a tag automatically, so the trip total survives after the trip ends.
- **Editable trade dates** (RED-108): buys, sales and dividends can be dated. This fixes dividends landing in the wrong year.
- **Play Store build** (PROD-209): only if the owner wants Play distribution (item 29).

## Not recommended now

- Any new surface (widgets, review cards, settings) before the P0/P1 work and one phone test round (PROD-214, item 30).
- A migration framework or a rewrite of the ViewModel (see `04`).
- Putting Documents in backups (D-16), bank login sync, AI chat, a web app (D-20).
