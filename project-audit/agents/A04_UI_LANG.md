# A04 — UI/UX & Interaction Designer + Languages & Content Engineer (round 4)

Prefix `UX`. Baseline `16f780a`. Pack cards A04 + A11. Owns C1 (languages and layout) and C10 (interface inventory). The decision page is built later by the orchestrator; section 5 gives the Today state and options for each item that needs a visual choice.

## 1. What I inspected, ran and could not verify

**Read (rung 5):** `ui/App.kt` (tabs, `Page`, sheets mounted in `WalletApp`, back handling, nav and rail), `Components.kt` (Segmented, FitLabel/ButtonRow, Pill, EvenText, WholeWordText, FitLine, Sheet, BottomPanel geometry), all files added or changed since round 3 element by element (PartnerUi, EntryExtras, Trades, Documents, BackupLockUi, ReviewStory, ExportImport incl. SelectBar and CSV import, BankNotifUi, CashBills, CalendarView week view, GoalsUi Money ▾, EntrySheet refund picker, RecurringScreen contract part, Settings pages), Help/tour, `Widget.kt`, `MoreWidgets.kt`, `CalcWidget.kt`, all 24 widget layouts and 15 widget info XMLs, manifest, shortcuts, strings (values / values-de), QuickAdd, Reminders, BudgetAlerts, BillsNote, QuickTile, Theme palettes.

**Ran:**
- `GermanTextTest` in my copy `/tmp/audit-run/A04`: 1/1 green → `evidence/A04/TEST-app.simplewallet.core.GermanTextTest.xml` (rung 3).
- New `A04GlossaryTest` (owner glossary against `Tr.kt`'s German), same copy: fails with 7 hits, 1 of them a false positive → `evidence/A04/TEST-app.simplewallet.core.A04GlossaryTest.xml`, source in `tools/A04/A04GlossaryTest.kt` (rung 3 on the text table).
- Wider untranslated-string scan (`tools/A04/untranslated_scan.py`): every string literal in app sources with a space or a capital that is not a German key, minus technical contexts → `evidence/A04/untranslated-candidates.tsv` (106 rows, all brand names, currency names with their own German, language names, internal English keys stored in data and translated on display). **No user-visible English-only text found.** XML `android:text` in widgets: digits, "C", "," and "●" only. Export CSV/Excel headers and sheet names go through `tr` (core `Names`), all have German. Notification channels and titles use `tr` after `Tr.lang` is set from the wallet (`Widget.readWallet`, `Reminders`).
- Text measurement with the bundled Inter fonts in headless Chromium (Playwright): `tools/A04/make_cases.py` (134 cases, widths from source), `tools/A04/measure.js` (re-implements the app's own fit rules: Segmented equal/fit/shrink, FitLabel + ButtonRow, FlowRow packing, single lines with ellipsis/clip/autosize) → `evidence/A04/text-fit-results.md/.json` (536 results: EN/DE × font 1.0/1.3), extra single measurements in `evidence/A04/measure-extra.txt` (`tools/A04/measure_one.js`). Rung 4 for text widths; available widths come from reading the source (rung 5), and the M3 AlertDialog width is an estimate (264 dp content).
- Contrast for dark / pure black / light palettes → `evidence/A04/contrast.txt`.
- Inventory scan (`tools/A04/inventory_scan.py`) → `evidence/A04/inventory-raw.tsv` (684 element calls) feeding `evidence/A04/interface-inventory.md` (curated, with IDs, status, rung).

**Could not verify:** anything at runtime (no build, no device): real launcher fonts (Roboto/Samsung One are narrower than Inter, so widget "cut" results are upper bounds), real dialog widths, TalkBack behaviour, wide-layout rendering, emoji rendering across brands.

## 2. C1 — languages and layout (result)

- **Completeness:** complete. GermanTextTest green; the wider scan found no English-only user text. Test gap: core-side labels translated through `Names.tr` are not covered (UX-019).
- **Glossary:** 6 real slips — "Einstellungen" for the app's Settings twice, "Backups" twice, and the Settings-tab summary using "Am selben Tag / 1 Tag vorher / 3 Tage vorher" while the Reminders page uses the glossary "Am Tag / 1 Tag davor / 3 Tage davor" (UX-003). "Umbuchen", "Sicherung", "Wiederkehrend", "Schuldet dir", "Zurücklegen/Freigeben", "Behalten", "Start", "In Klammern" are used correctly elsewhere. The cash-pocket "Move" button is "Verschieben" on purpose (moving bills between pockets, not a transfer) — fine.
- **Text fit at the owner's 360 dp / 1.0 in German** (the things the owner would actually see):
  - Partner pairing picture words clipped: Sonnenblume, Regenbogen, Schmetterling (UX-001).
  - "…" on the + sheet refund rows (UX-005) and on 3 of 8 Settings-tab summaries (UX-006).
  - Recovery-key buttons shrink to 74 % (UX-004).
  - Month-start choices on two lines (UX-010); one chip alone in a row (UX-011); a title with a lone last word (UX-013); the stock gain squeezed (UX-012).
  - Everything else measured fits: all 34 Segmented controls except month start are one line and equal, review buttons, receipt viewer, guessed-bills dialog, Money ▾ hints, nav labels, partner cards, widgets at 4-5 cells (main strip, buttons, cash).
- **Font 1.3:** many controls wrap or shrink by the helpers' design; nothing splits mid-word in the app; the locked-widget message splits "Entsperren" in a 2-cell widget (UX-020).
- **References in text:** Help covers nothing from PRs #89-#96 and has one stale path (UX-002). The tour still describes the app correctly. "Recurring … not counted · change in Settings" names the right page in English (German wording is UX-003).
- **Matrix:** `evidence/A04/lang-matrix.md` (36 screens × EN/DE × 1.0/1.3, each cell with its rung).

## 3. C10 — interface inventory (result)

`evidence/A04/interface-inventory.md`: shell and states (14), tabs (17), pages (17), sheets (11), dialogs/menus/gestures (17), every element of the new features (≈ 75 entries in 17 groups), widgets (15 providers, 33 drawn layouts, 17 entries), notifications/shortcuts/tile/deep links (10), plus the raw appendix of 684 element calls. Every entry has a status: OK, a finding ID, or NC with the reason (only for screens unchanged since round 3).

**Reachability check:**
- Nothing new is orphaned: every new page or sheet has an entry point (Share: Settings row; Documents: switch → Money; export/import/bank notifications: Backup & about; reviews: Budget › Chart; trades: stock page; refund: + Received and edit purchase).
- Dead ends:
  - widget/shortcut taps are dropped silently while a restored draft is open (UX-018);
  - edit-many and unstar exist only behind undiscoverable long-presses (UX-002);
  - partner failure states give no way forward (UX-008).
- Settings with no visible effect: none found among the new switches. See-through widgets syncs to the widget prefs on the next draw (`Widget.kt:127`). Settings × surfaces in full belongs to A01 (C6).
- Correction to the project map: the manifest has **15** widget providers, not 18.

## 4. UX of the new features (judgement)

- **Discoverability:** weakest point of round 4. Twelve features have no Help answer, and two actions exist only as long-presses (UX-002). Bank-notification reading, a privacy-relevant permission, sits in "Backup & about" (UX-016).
- **Consistency with older screens:** good overall. New sheets use `Sheet`/`BottomPanel`, Segmented, SoftButton and EvenText. They also follow the wide layout (side panel) and the toast/undo pattern. Deviations: plain Rows instead of ButtonRow, and a 1.2 weight, in four new rows (UX-009); plain-Text titles (UX-013); a pill used as a checkbox ("Include hidden entries") where every other on/off uses ToggleRow (minor, not filed).
- **Too many settings (D-03):** the Settings tab grew a 7th row (Share) and Backup & about became a catch-all with ~20 rows (UX-016). This is a question for the owner, not a defect.
- **Empty and error states:**

  | Area | State | Rating | Finding |
  |---|---|---|---|
  | Documents | Keystore lost, no screen lock, camera/gallery failures | good | |
  | Auto backup | SAF folder gone | good: daily toast with "Back up now" and a red line in Settings | |
  | Bank CSV | Not a bank file | good: clear message + Close | |
  | Partner | Nearby unavailable | missing | UX-008 |
  | Partner | Shared folder gone | missing | UX-008 |
  | Partner | Key lost after restore | missing | UX-008 |

  Partner is the one area that was never tested on two phones.
- **Accessibility:**
  - Gaps: review story not stepable with TalkBack; long-press and "×" chips without labels; Money ▾ without a role (UX-014).
  - Touch targets: small controls (28-36 dp) rely on Compose's touch-target expansion. They are acceptable alone, but the split row's 36 dp remove box sits next to an input field.
  - Contrast: text passes everywhere (muted 7.5-8.1:1 on black, light muted 5.4:1). Component outlines in pure black are 1.29:1 (UX-015). Light-mode "Grey" money colour is 3.29:1 on white, below 4.5:1 for 14 sp text. That is an existing owner option (D-25), so I note it and file nothing.
  - Wallpaper accent: Material You primary tone 40 with white ink in light mode, tone 80 with dark ink in dark mode. Fine.
- **Tablet ≥ 840 dp (static):**
  - New sheets become the 430 dp side panel, and Settings pages are capped at 840 dp.
  - The review story is a full-screen dialog with no width cap, so lines run very long on tablets. Not filed: owner's device is a phone, and I could not render it.

## 5. Findings

| ID | Sev | Type | Conf | Title |
|---|---|---|---|---|
| UX-001 | MEDIUM | DEFECT | HIGH | Partner pairing picture words cut off in German |
| UX-002 | MEDIUM | DESIGN_ISSUE | HIGH | Help/tour miss all 14 Dec features; long-press actions undiscoverable |
| UX-008 | MEDIUM | DESIGN_ISSUE | MEDIUM | Partner sharing failure states (Nearby unavailable, folder gone, key lost) |
| UX-014 | MEDIUM | DESIGN_ISSUE | MEDIUM | A11y gaps: review story, long-press chips, Money ▾ |
| UX-003 | LOW | DEFECT | HIGH | Glossary slips (Einstellungen, Backups, reminder wording) |
| UX-004 | LOW | DEFECT | MEDIUM | Recovery-key buttons shrink to 74 % ("Als Datei speichern") |
| UX-005 | LOW | DEFECT | HIGH | Refund rows on + end in "…" in German |
| UX-006 | LOW | DEFECT | HIGH | Settings-tab summaries end in "…" in German |
| UX-007 | LOW | DEFECT | HIGH | "1 Einträge" / "1 entries" |
| UX-009 | LOW | DESIGN_ISSUE | HIGH | Unequal buttons in one row (4 rows) |
| UX-010 | LOW | DESIGN_ISSUE | HIGH | Month-start choices on two lines |
| UX-011 | LOW | SUBJECTIVE | HIGH | Lone chip on the last line (+ extras, export months) |
| UX-012 | LOW | SUSPECTED_DEFECT | MEDIUM | Stock gain squeezed into a narrow column |
| UX-013 | LOW | DESIGN_ISSUE | HIGH | Titles without lone-word protection |
| UX-015 | LOW | DESIGN_ISSUE | HIGH | Pure black: outlines 1.29:1 (D-20) |
| UX-016 | LOW | DESIGN_ISSUE | MEDIUM | Backup & about overloaded; bank notifications hidden there (D-03) |
| UX-017 | LOW | SUSPECTED_DEFECT | LOW | Quick log widget long names at 8 sp / "…" (D-18) |
| UX-018 | LOW | RISK | HIGH | Widget taps silently dropped while a restored draft is open |
| UX-019 | LOW | OPPORTUNITY | HIGH | GermanTextTest misses core texts and the glossary |
| UX-020 | LOW | DESIGN_ISSUE | HIGH | Font 1.3: wraps/shrinks (summary list) |

Details (evidence, root cause, verification) are in `A04_UI_LANG.json`.

### Visual choices for the decision page (Today + options, 360 dp, dark, German)

**UX-001 Partner pictures.**
- *Today:* a row of 4 grey tiles, each 68 dp wide: a 30 sp emoji above a 12 sp word. "Sonnenblume" shows as "Sonnenblu", "Schmetterling" as "Schmetterli".
- *A:* same row; the word shrinks to fit (FitLine), so "Schmetterling" drops to ≈ 10 sp.
- *B:* a 2 × 2 grid of 140 dp tiles: emoji 34 sp, word 14 sp on one line, always whole.
- *C:* row of 4 emoji only, with the 4 words listed under the row as one line ("Bär · Mond · Pilz · Eule").
- *Recommend B:* it is bigger for a side-by-side check and has room in both languages.

**UX-004 Recovery-key buttons.**
- *Today:* two equal buttons, "Kopieren" and "Als Datei speichern", both at 10.4 sp.
- *A:* "Kopieren" and "Als Datei" at 14 sp.
- *B:* two full-width buttons stacked.
- *Recommend A.*

**UX-005 Refund row.**
- *Today:* "↩ Erstattung für einen Kauf? Auswäh… ›".
- *A:* "↩ Erstattung zu einem Kauf? Wählen ›" on one line.
- *B:* two lines: "Erstattung für einen Kauf?" in bold, then "Kauf auswählen" in grey.
- *Recommend A.* For the category chip, use two lines: "Erstattung" / "senkt Ausgaben für Lebensmittel".

**UX-006 Settings-tab summary.**
- *Today:* "1.500 € im Monat · mit Wiederkehrend…" in grey on one line under "Budget".
- *A:* drop the recurring part: "1.500 € im Monat". The recurring choice stays on the Budget page.
- *B:* the summary may wrap to 2 lines (EvenText).
- *C:* shorter phrases: "1.500 € · inkl. Wiederkehrendem".
- *Recommend A,* and apply the same idea to Reminders & lock: "App-Sperre aus · 3 Tage davor".

**UX-009 Equal buttons.**
- *Today:*
  - bank card: small "Überspringen" and "Hinzufügen" pills on the right, of different widths;
  - guessed bills: "Passt" wider than the other two;
  - stock page: three buttons whose text sizes can differ.
- *A:* every row uses equal buttons with one shared text size. On the bank card the two buttons fill the card width.
- *B:* bank card buttons at equal width (100 dp each) on the right.
- *Recommend A.*

**UX-010 Month start.**
- *Today:* three pills on two lines each: "Am 1. des / Monats", "An einem / Tag", "Wenn Gehalt / kommt".
- *A:* one line each: "Am 1." · "Fester Tag" · "Zahltag".
- *B:* a radio list of 3 rows, with each row's full text and a grey explanation under it.
- *C:* keep.
- *Recommend A,* or B if the owner prefers the full wording.

**UX-011 + extras chips.**
- *Today:* three rows: Notiz · Tag · Beleg / Favorit · Immer gleicher Preis / Aufteilen.
- *A:* a 3 × 2 grid of equal chips.
- *B:* "Immer gleicher Preis" becomes a small switch under the amount, so the chips fit two rows (Notiz · Tag · Beleg / Favorit · Aufteilen).
- *C:* keep.
- *Recommend B.*

**UX-013 Titles.**
- *Today:* "Mit dem Handy von Alexandra" / "abgleichen".
- *A:* EvenText balances the title: "Mit dem Handy von" / "Alexandra abgleichen".
- *B:* shorter text: "Mit Alexandra abgleichen".
- *Recommend B for this title, and A everywhere else.*

**UX-015 Pure black outlines.**
- *Today:* unselected pills and dividers at #1E2024 on black, almost invisible.
- *A:* #3A3D44 (≈ 1.9:1).
- *B:* #5A5F69 (≈ 3:1).
- *C:* keep (owner's look).
- *Recommend A:* visible, still quiet.

**UX-016 Where bank features live.**
- *Today:* Settings › Backup & about › "Export & import" holds Export, Import from your bank and Payments from bank app notifications.
- *A:* Accounts & currency gets a new section "Von deiner Bank" with Import and Notifications. Export stays under Backup.
- *B:* a new top-level row "Bank & Export".
- *C:* keep.
- *Recommend A.*

**UX-017 Quick log tile names.**
- *Today:* "Familie & Freunde" at 8 sp or "Familie & Fr…".
- *A:* two lines at 9-11 sp ("Familie &" / "Freunde").
- *B:* only the first word ("Familie").
- *Recommend A.*

**UX-002 Help / discoverability.**
- *Today:* 40 answers; searching "Partner" finds nothing.
- *A:* 14 new answers.
- *B:* A plus a one-time hint under Recent: "Halte einen Eintrag gedrückt, um mehrere zu wählen".
- *Recommend B.*

## 6. Owner decisions checked (C7)

Each finding that touches a logged decision is filed as a cost or an implementation slip, never against the decision itself:

| Finding | Decision | What is filed |
|---|---|---|
| UX-001 | D-22 | display bug, not the picture check itself |
| UX-004 | D-17 | dialog wording/fit |
| UX-005 | D-19 | fit |
| UX-006 | D-07 | summary fit |
| UX-009 | D-14 | the row "Later · Change · Looks right" is kept; only the size differs |
| UX-010, UX-011 | D-20 | fit |
| UX-012 | D-15 | layout |
| UX-014 | D-17 | reviews reachable only from Chart stays; a11y only |
| UX-015 | D-20 | cost question |
| UX-016 | D-03 | design question |
| UX-017 | D-18 | the owner said cut-off widget text is a defect |

No declined idea is recommended again.

## 7. Flags for other agents

- **A07:**
  - `PartnerNearby` accepts any incoming connection while `partnerId == null`. Waiting state: `PartnerUi.startNearby` passes `s.partnerId`, which is null until the first sync, and `onConnectionInitiated` accepts when `partner == null`. Only the packet key protects that state; please confirm.
  - `MainActivity` runs the partner folder sync quietly on every start.
- **A12:**
  - `share` state (partnerId, shareIds) travels in backups, but the partner key does not. After a restore the UI is inconsistent (UX-008).
  - Receipts go into backups ("Backup files take it along"). Check the size and restore round-trip.
- **A01 (C6):**
  - Widget picker names follow the phone's language, not the app's.
  - QuickAdd draft guard (UX-018).
  - Notification channel names are fixed at first creation until recreated.
- **A05:**
  - Help coverage and the settings count (UX-002, UX-016).
  - The Help widget answer says "SimpleWallet buttons (4 × 2)", but its 250 dp minimum needs 5 cells on the owner's launcher.

## 8. Questions only the owner can answer

1. "…" inside labels on purpose ("Wählen…", "Anpassen…", "Mehr…"): does "no '…'" cover these, or only cut-off text?
2. Is 1.3 font scale something you ever use, or is 1.0 enough to judge fit?
3. Pure black outlines (UX-015) and moving bank features (UX-016): keep or change?
4. Partner pictures: is a 2 × 2 grid fine on the pairing screen (UX-001 B)?

## 9. Rungs reached

| Area | Rung |
|---|---|
| GermanTextTest + glossary test | 3 |
| Text widths EN/DE, 1.0/1.3, Inter, widths from source | 4 |
| Contrast | 4 (computed from palette values) |
| Everything else (inventory, reachability, a11y, error states, wide layout) | 5 |
| App or widgets in use | not reached (1-2 unavailable) |
