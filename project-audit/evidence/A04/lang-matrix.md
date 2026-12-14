# C1 languages × screens matrix (A04)

Languages: English (code language), German (owner's daily language). Device: 360 dp, density 3, font scale 1.0 (owner) and 1.3; wide layout ≥ 840 dp checked from source only.
How checked: **R4** = labels of that screen measured with bundled Inter in headless Chromium against widths from source (`text-fit-results.md`, `measure-extra.txt`); **R5** = source read only (translation present, helper used); **—** = not checked (older screen unchanged since round 3, no new text). Nothing was seen in the running app (rung 1-2 not available).
Translation completeness for every screen: `GermanTextTest` green (1/1, `TEST-app.simplewallet.core.GermanTextTest.xml`) plus A04's wider scan (`untranslated-candidates.tsv`): no user-visible English-only string found outside brand/currency names.

| Screen | EN 1.0 | DE 1.0 | EN 1.3 | DE 1.3 | Notes |
|---|---|---|---|---|---|
| Bottom nav / rail | R4 OK | R4 OK | R4 OK | R4 "Optionen" … by 0.3 dp (UX-020) | |
| Settings tab (group rows) | R4 1 of 8 summaries … | R4 3 of 8 summaries … (UX-006) | R4 all … | R4 all … | |
| Settings › Budget (month start) | R4 2 lines (UX-010) | R4 2 lines (UX-010) | R4 2 lines | R4 3 of 3 on 2 lines | |
| Settings › Accounts & currency | R4 OK | R4 OK | R4 OK | R4 OK | |
| Settings › Categories (+ bills guess) | R4 OK | R4 OK | R4 "Only Home" 2 lines | R4 OK | |
| Settings › Reminders & lock | R4 OK | R4 OK; summary wording ≠ glossary (UX-003) | R4 2 lines | R4 2 lines | |
| Settings › Look / Customise | R4 OK | R4 OK; "Einstellungs-Bereiche" (UX-003) | R4 OK | R4 OK | |
| Settings › Backup & about | R4 OK | R4 OK | R4 unequal (Everything/This month/Balances) | R4 unequal + 91 % | |
| Settings › Share with a partner | R4 OK | R4 picture words clipped (UX-001), sync title lone word (UX-013) | R4 clipped | R4 clipped | new |
| Lock backups dialog | R4 OK | R4 buttons 74 % (UX-004) | R4 97 % | R4 "…" (UX-004) | new |
| Budget top + Chart review buttons | R4 OK | R4 OK | R4 OK | R4 85 % | |
| Budget › Calendar (Day/Week/Month/Year, week view) | R4 OK | R4 OK | R4 OK | R4 OK | new week view |
| Budget list "Recurring … not counted" line | R5 OK | R5 glossary (UX-003) | R5 | R5 | |
| Money top (Accounts/Goals/Coming up) | R4 OK | R4 OK | R4 OK | R4 OK | |
| Goals list + Money ▾ menu | R4 OK | R4 OK | R4 OK | R4 OK | new menu |
| New goal sheet (To buy/Savings account/Every month) | R4 unequal | R4 OK | R4 unequal 91 % | R4 unequal 92 % | |
| + sheet: kind, limit Spend up to/Keep at least | R4 OK | R4 OK | R4 OK | R4 2 lines | |
| + sheet extras chips | R4 3 rows, lone pill (UX-011) | R4 3 rows, lone pill | R4 3 rows | R4 3 rows, lone | new |
| + sheet Lent: I lent / I borrowed | R4 OK | R4 OK | R4 OK | R4 OK | new |
| + Received refund rows | R4 chip … | R4 row and chip … (UX-005) | R4 … | R4 … | new |
| Receipt viewer / tag panel | R4 OK | R4 OK | R4 OK | R4 OK | new |
| Stock page / trade sheets | R4 gain line squeezed (UX-012) | R4 same | R4 sizes differ (UX-009) | R4 sizes differ | new |
| Cash bills form + guessed-bills dialogs | R4 OK | R4 OK | R4 "Looks right" 2 lines | R4 OK | new |
| Home bank-notification card | R4 unequal buttons (UX-009) | R4 unequal | R4 | R4 | new |
| Export panel | R4 2 rows | R4 lone "Wählen…" (UX-011) | R4 OK | R4 OK | new |
| Bank CSV import panel | R5 OK | R5 OK | — | — | new |
| Selection bar (edit many) | R5 plural (UX-007) | R5 plural (UX-007) | — | — | new |
| Documents list / add / viewer | R5 OK | R5 "Backups" (UX-003) | — | — | new |
| Review stories | R5 OK | R5 OK | — | — | new |
| Recurring form contract part | R4 OK | R4 OK | R4 OK | R4 OK | new |
| Help + tour | R5 stale/missing (UX-002) | R5 same (German mirrors English) | — | — | |
| Widgets (main, buttons, cash, quick log, locked) | R4 quick log long names (UX-017) | R4 quick log, locked message (UX-017, UX-020) | R4 several cut | R4 several cut | Inter = upper bound, real font Roboto |
| Notifications (reminder, budget, bills, contract) | R5 OK | R5 OK | — | — | |
| Widget picker names, shortcuts, tile | R5 OK | R5 OK (values-de) | — | — | follow phone language |
| Export files (CSV/Excel/PDF) | R5 OK | R5 OK (headers via tr) | n/a | n/a | |
| Setup, lock, recovery, older sheets (accounts, recurring detail, pay & cards, rates, calculator) | — | — | — | — | unchanged since round 3; round 3 C1 covered them |
| Wide layout ≥ 840 dp | R5: new sheets use Sheet/BottomPanel → 430 dp side panel; review story full width (not capped) | same | — | — | |
