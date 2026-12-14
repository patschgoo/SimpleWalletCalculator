# 06 Mockup index — round 4 decision page

Spec: `mockups/items-spec.json` (30 items, written by SYN). **Published page: https://claude.ai/artifact/LAcNH4NzVGaqgT43CPmphn** (source `mockups/decision-page/index.html` + scripts, also in `/mnt/project-files/mockups/audit4-14dec/`). Look rebuilt from the Compose source (ui/Theme.kt palette, bundled Inter fonts, 360x800 dp phone, framework of the 14 Dec decision pages). Render check (Playwright, Chromium, `tools/render-check.js`): 30 items, 0 JS errors, 0 cut-off texts in English and German (item 5 Today is cut on purpose, drawn with the app's own ellipsis); strip screenshots in `mockups/render-check/`.

Rules applied (owner profile §6, pack `07`):
- Dark mode, with each option on its own 360 dp phone (Today, A, B, C) and an EN/DE switch.
- A free-text box on every item, and a "Copy my picks" button.
- Exactly one recommended option per item, with descriptive option names.
- Bug fixes are labelled "Really broken today" or "Preventive". Owner questions are labelled "Your choice".
- Pure behind-the-scenes fixes are grouped in item 21. Small number corrections are grouped in item 20.

Every "Today" frame must be rebuilt from source and labelled that way, because nothing was captured on a device.

| # | Area | Item | Label | Findings | Screen | Options (rec marked ★) |
|---|---|---|---|---|---|---|
| 1 | Partner sharing | Stop sharing one account cleanly | Really broken today | SEC-001 | Settings › Share with a partner | A ★ Partner's copy disappears · B Partner keeps a frozen copy |
| 2 | Partner sharing | Pairing again keeps one account | Really broken today | DATA-003, SEC-004, UX-008 | Settings › Share with a partner | A ★ Reconnect the old account · B Remove asks what to keep |
| 3 | Partner sharing | Restoring a backup while paired | Really broken today | DATA-001, DATA-002 | dialog | A ★ Pause sharing after a restore · B Only full backups while paired |
| 4 | Partner sharing | Partner's entries can't be deleted here | Really broken today | LOGIC-101 | Entries list (Edit many) | A ★ Partner rows locked · B Delete only on this phone |
| 5 | Partner sharing | Clear pairing pictures and errors | Really broken today | UX-001, UX-008, SEC-007 | Settings › Share with a partner (pairing) | A ★ 2×2 picture grid + clear errors · B Shrinking words + clear errors |
| 6 | Partner sharing | Partner's salary and my goals | Your choice | LOGIC-103, DATA-006 | Home | A ★ Only my own pay fills my goals · B Ask each time |
| 7 | Partner sharing | Joint account: show money set aside | Your choice | PROD-203, DATA-011 | Money › account sheet (joint account) | A ★ Send set-aside totals · B Keep entries only, add a hint |
| 8 | Partner sharing | Shared cash: bills stay right | Really broken today | DATA-009, PROD-202, LOGIC-108 | Home (cash bills card) | A ★ Ask to check after partner entries · B Cash can't be shared |
| 9 | Money in and imports | Money in without a category | Really broken today | LOGIC-102, DATA-007, SYN-101 | Budget (top card) + import list | A ★ Unknown = other money in · B Ask a category per unknown line |
| 10 | Money in and imports | Bank import: see and untick lines | Really broken today | SYN-101, LOGIC-104 | Settings › Import from your bank (preview) | A ★ Full list with ticks · B Full list, no ticks |
| 11 | Money in and imports | Bank app payments: which account | Your choice | PROD-206, SEC-008 | Home (bank notification card) | A ★ Remember account per bank app · B Pick each time |
| 12 | Month and budget numbers | Month start used everywhere | Really broken today | LOGIC-106, PROD-204, ARC-009, DATA-010, ARC-001, LOGIC-105, ARC-007 | Budget › Chart › Month review | A ★ Everything follows my month · B Money follows my month, calendar views stay |
| 13 | Month and budget numbers | Setup tells the truth | Really broken today | PROD-201 | Setup step 2 | A ★ Say they count, show the result · B New installs start with recurring off |
| 14 | Month and budget numbers | One number for 'this week' | Really broken today | LOGIC-121, ARC-005 | Budget › Calendar › Week + widget 2x2 ring | A ★ Everyday spending only · B Everything paid |
| 15 | Month and budget numbers | Refund: which month it lowers | Your choice | LOGIC-113, LOGIC-123 | Budget (category rows) | A ★ Lowers the month it arrives · B Lowers the purchase's month |
| 16 | Month and budget numbers | Shared bills and savings plans | Really broken today | LOGIC-112 | Home (hero) | A ★ Your part only, plans steady · B Steady plans, full price for shared |
| 17 | Month and budget numbers | Paying back borrowed money | Really broken today | PROD-205, LOGIC-111 | + sheet Spent | A ★ Pay-back switch like lending · B Only from Coming up |
| 18 | Cash and backups | Cash count says when it's unsure | Really broken today | DATA-008, LOGIC-107, LOGIC-108, RED-106 | Home (cash bills card) | A ★ Card asks to check · B Fix quietly by guessing |
| 19 | Cash and backups | Backups with receipt photos restore | Preventive | SEC-002, DATA-014 | Settings › Backup & about | A ★ Restore any size · B Photos in their own file · C Warn near the limit |
| 20 | Fixes without new choices | Fix the wrong numbers | Really broken today | RED-101, RED-102, LOGIC-109, LOGIC-115, ARC-006, RED-103, LOGIC-114, LOGIC-120, RED-107, DATA-012, RED-105 | several (before/after pairs) | A ★ Fix all · B Fix only the really broken ones |
| 21 | Fixes without new choices | Fix the hidden bugs | Your choice | ARC-001, ARC-003, ARC-004, SEC-005, ARC-012, ARC-002, LOGIC-110, LOGIC-119, SEC-008, LOGIC-118, SEC-006, DATA-004, DATA-005, SEC-010, SEC-009, UX-018, UX-014 | list card | A ★ Fix all · B Fix only the really broken ones |
| 22 | Settings, Help and look | Help knows the new features | Preventive | PROD-208, UX-002 | Settings › Help | A ★ New answers + long-press hint · B New answers only |
| 23 | Settings, Help and look | Where bank features live | Your choice | PROD-210, UX-016 | Settings tab | A ★ 'From your bank' under Accounts · B New top row 'Bank & export' · C Keep as is |
| 24 | Settings, Help and look | A lighter + sheet | Preventive | PROD-212, UX-011, UX-005 | + sheet Spent / Received | A ★ Two chip rows, refund row fits · B 3×2 chip grid |
| 25 | Settings, Help and look | German labels fit, buttons equal | Really broken today | UX-003, UX-006, UX-007, UX-010, UX-013, UX-004, UX-009, UX-019, UX-020, PROD-207 | Settings tab + dialogs | A ★ Short words, one line, equal · B Allow two lines |
| 26 | Settings, Help and look | Pure black outlines | Your choice | UX-015 | Budget (pills) in pure black | A ★ Soft grey outlines · B Clear grey outlines |
| 27 | Ideas and questions | Quick log widget with favourites | Your choice | PROD-211, UX-017 | widget 5x2 Quick log | A ★ Favourites first · B Keep categories, fix names |
| 28 | Ideas and questions | Number style in other currencies | Your choice | LOGIC-122 | Money (accounts list) | A ★ German style everywhere · B Each currency its own style |
| 29 | Ideas and questions | Play Store or GitHub only | Your choice | PROD-209 | Settings › Backup & about (Updates) | A ★ Stay on GitHub · B Add a Play build |
| 30 | Ideas and questions | Phone test before new features | Your choice | PROD-214, SYN-102 | checklist screen | A ★ One test round now · B Test after every 5 PRs |

## Review notes for the page builder (pack 03, step 6)

- Items 1–4 are coupled: they share one fix (RC-01). If the owner picks differently on 1 and 2, the fix still works; both paths are designed.
- Item 13 option B would reverse D-07 for new installs. The page must say so (it is in the caption).
- Item 11 must state that it is per bank app, not the per-shop memory that was declined (D-12).
- Item 25 bundles several owner-rule fixes on purpose: they are all "make it obey your text rules", not separate ideas. Show the before/after spots in one frame per option.
- Items 20 and 21 are list-style frames. Each row says "Really broken" or "Preventive".
- Items 27–30 are owner questions or upgrades, each with its own Today-vs-New frame, as the owner asked.
- Amounts use German style, and the realistic names are Paul (owner) and Anna (partner).

## Findings deliberately not on the page

UX-012 (unverified), RED-104, RED-108, RED-109, PROD-213 (see `05`/`07`). The structural items ARC-008, ARC-010, ARC-011, ARC-013, SEC-003, SEC-011, SEC-012 and LOGIC-117 change nothing visible, or are unverified. They are in `03`.
