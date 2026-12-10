# 08 Root-cause analysis

Baseline `9f591de`. The clusters are also in `FINDINGS.json` › `clusters`. Each cluster lists its symptoms, why it exists, the fundamental fix, and which single fixes it makes unnecessary. Sources: the A01 §5 proposals (RC-A…E), the A10 RC-RED-A, the cross-review list, and the synthesis's own reading.

## RC-01 The data file has no version; migrations change meaning silently and ship at once

- **Symptoms:** ARC-02 (with LOGIC-021), ARC-06 (with LOGIC-002), ARC-11, PERF-14, SYN-01, SYN-02.
- **Where:** `Json.kt:273` (migrations on every read), `"version":1` never read, `WalletViewModel.load`, `build.yml` (release on every main merge).
- **Why it exists:** a single-user app grew by small PRs. Migrations were written as "make the data look right on load", which works until a change alters what stored entries *mean* (PR 59 did).
- **Fundamental fix:** store the app version and a data version. Run each migration once and record it. Take a `_before-update` safety copy first. Show a short note when money numbers changed. Keep the previous APK downloadable.
- **Makes unnecessary:** separate repair code per past migration, and guessing which model wrote a file.

## RC-02 Set-aside claims are not one core rule

- **Symptoms:** RED-01, RED-02, LOGIC-005, LOGIC-007, ARC-07 (with LOGIC-008), LOGIC-009, UX-002, UX-003, ARC-12 (with CODE-09), and the opportunity SYN-03.
- **Where:** `Ledger.free/savingsOf` (Ledger.kt:165-185) ignore card debt. `Ops.asideRoom` (Ops.kt:222). Savings-account goals measure all set-aside money. The UI recomputes caps in `SetAside.kt`, `GoalsUi.kt` and `EntrySheet`.
- **Why it exists:** PR 59 changed where goal money lives (into accounts as claims). The invariant "claims ≤ what is there" was added as caps in some paths only. Operations written before PR 59 (moves, card pay-off, archive, income delete, cash count) don't know about claims.
- **Fundamental fix:** one `free(account)` = balance − card debt paid from it − plain part − goal slices (savings-account goals count only unclaimed money), used by every cap and display. Each balance-changing operation shrinks claims above the new balance and says so. Move the UI maths into core.
- **Makes unnecessary:** separate cap patches per dialog, per-screen recomputation, special archive checks.
- **Verified by the synthesis:** `SYNCheckTest.setAsideCapIgnoresCardDebt` and `sameEurosInTwoGoals`.

## RC-03 Derived entries have no typed link to their cause

- **Symptoms:** ARC-04 (with LOGIC-013, LOGIC-007), LOGIC-012, LOGIC-014 (with ADD-05), PROD-103. Update pass: INV2-07 (editing a paid planned item or a settled lend changes the item but not its booked entry), INV2-09 (delete does not say what else goes with it), INV3-15 (deleting a money-in category turns refunds into income and fills payday goals; reproduced by SYN).
- **Why it exists:** `sourceId` carries six kinds of link without a type. Delete and edit follow only the links they know.
- **Fundamental fix:** a typed cause link. Delete/edit follow it and ask once. + Received matches open owed items by person.
- **Makes unnecessary:** per-feature cleanup code on delete.

## RC-04 No list of money fields

- **Symptoms:** LOGIC-004 (with ARC-01, CODE-02).
- **Why it exists:** `switchMainCurrency` enumerates fields by hand (Ops.kt:436-480). New fields (payday amount, shares, Every-month goal in an account) were never added.
- **Fundamental fix:** one registry and a reflective test that fails when a new money field is not converted. Let goals keep their accounts as sources after a switch.

## RC-05 "Now" values used for history; each screen walks dates itself

- **Symptoms:** LOGIC-001 (with ARC-03), CODE-03 (with LOGIC-016), ARC-08, ARC-05, LOGIC-019, LOGIC-010.
- **Why it exists:** after PR 59, GOAL entries have no dated balance effect, but past keep-mode months still subtract today's claims. The recurring-date loop was copied five times; PR 59 added one more in `Upcoming.kt`.
- **Fundamental fix:** `Recur.occurrences(r, from, to)`, read functions with an as-of date, and one pure `Day.open(d, today)` used by app, widget, tile and reminders.

## RC-06 No application layer

- **Symptoms:** ARC-09, ARC-05 (with CODE-08), PERF-6, PERF-4, LOGIC-006, CODE-06, PERF-2, CODE-10, RED-06.
- **Why it exists:** the ViewModel was the natural home in a small app. Each new surface (widget, tile, recovery) added one more reader or special case.
- **Fundamental fix:** `WalletRepository` (app scope, one reader/writer) + `WalletService` (open day, apply op with goal automation, return errors). See `04_ARCHITECTURE_REVIEW.md` §4.
- **Makes unnecessary:** 7 readers, the `protectGoals` special case, catch-all blocks, and the PERF-2 workaround once the scope is app-wide.

## RC-07 Commands arrive as loose extras on one Intent shape

- **Symptoms:** PERF-1, PERF-3, CODE-05, RED-06. Update pass: INV1-05 (a snoozed reminder comes back with old text after the item was paid; the alarm carries the text, nothing re-reads the wallet), INV1-06 (app-icon shortcuts may restart the app; needs a device).
- **Why it exists:** `Reminders.show` builds every PendingIntent from the same `Intent(ctx, MainActivity)` with request codes `hash` and `hash + 1`. Android treats intents that differ only in extras as one.
- **Fundamental fix:** an intent router. Each command gets its own action and data URI, is ignored when launched from history or during recovery, and Mark paid goes through a non-exported component.
- **Verified by the synthesis:** `SYNCheckTest.perf1_requestCodesCollide` (89 of 99 neighbouring ids collide). Source: `Reminders.kt:136,146`, `MainActivity.kt:95-111`.

## RC-08 Texts drift after redesigns because nothing checks them

- **Symptoms:** CODE-04 (with UX-012, PROD-111), UX-005 (with PROD-106), UX-004, UX-013, ARC-10, CODE-12. Update pass: ADD-08 ("Runden", reminder summary words differ from the picked pills), INV3-16 (Backup page texts describe the old switches), INV3-10 ("Change PIN" says "App lock is on").
- **Fundamental fix:** build Settings paths from the row titles. Add a text test for unknown paths, old button names and duplicate keys. Use one glossary.

## RC-09 The app layer is unrun and untested, and money logic lives there

- **Symptoms:** LOGIC-022, SYN-02, ARC-12, CODE-14, UX-009, UX-015.
- **Why it exists:** the sandbox has no Android SDK, so agents can't run `app/`. CI builds but runs only core tests.
- **Fundamental fix:** move money decisions into core. Keep the reproducing tests as regression tests. Add a small Robolectric smoke test on the GitHub runner, which has the SDK. Stage releases.

## Clusters added in the update pass (A11–A14)

## RC-10 Typed input has no owner

- **Symptoms:** INV1-02 (+ entry lost when App lock engages or a quick action arrives), INV2-05 (cash count "Done" throws the count away; goal, planned and recurring forms close without asking), INV3-01 (category name lost within 0.7 s of typing), INV2-02 (picked currency lost on draft restore), CODE-11.
- **Where:** `EntrySheet.kt:210` (`remember { Form() }`), `App.kt:288-291` (lock gate returns before the sheet), `CategoriesScreen.kt:79-84` (delayed save in a `LaunchedEffect`), `CashPockets.kt:123`, `QuickAdd.kt:57-64`.
- **Why it exists:** each form was built as a self-contained composable. Compose drops `remember` state when the composable leaves the screen, and only the + sheet got a draft store and a "Discard what you typed?" guard.
- **Fundamental fix:** form state owned by `Ui`/ViewModel (or `rememberSaveable` keyed to the request); save pending edits on dispose; one shared discard guard for every form; quick actions and the lock gate keep an open form.
- **Makes unnecessary:** the delayed save in Categories, per-form close handlers, the draft special case for the lock gate.

## RC-11 Accessibility gaps come from the shared components

- **Symptoms:** UX-008, INV1-07, INV2-10, INV3-12, INV3-13, INV3-14.
- **Where:** `Components.kt` (Pill, BigButton, SoftButton, InputField, RoundIcon, Segmented), `SetupScreen.kt` ModeCard, colour swatches.
- **Why it exists:** the components draw state (colour, tick, greyed text) but do not tell TalkBack, and some are 40–44 dp. Every screen that uses them inherits this.
- **Fundamental fix:** add role, selected, disabled and stateDescription semantics and `touch48()` in the shared components once; an ActionPill for actions; the placeholder as the text field's name. Then one TalkBack pass on a device.
- **Makes unnecessary:** screen-by-screen semantics patches.

## RC-12 Backups and safety copies are separate flows

- **Symptoms:** PROD-104, INV3-04 (the _before-delete copy can only be restored after setup), INV3-05 (an in-app restore counts as "backed up today"), INV3-18 (plain files pile up in Downloads), ADD-04 ("This month" backup moves the trip start), ARC-11, SYN-01.
- **Why it exists:** backup file, safety copies, the scopes, the reminder and Delete all data were added in different PRs, each with its own idea of "backed up" and its own restore path.
- **Fundamental fix:** one backup service: one list of all copies with one Restore screen (reachable from Settings and from Setup); "backed up" means a copy outside the app; scopes defined and tested in core; outside files replace the previous one.
- **Makes unnecessary:** a separate restore button on Setup, per-scope patches, `lastBackupAt` special cases.

## RC-13 Fixed-width labels have no shrink rule

- **Symptoms:** ADD-01, ADD-02, ADD-03, INV1-01, UX-014.
- **Where:** `Components.kt` BigButton/SoftButton (`maxLines = 1`, ellipsis), `BudgetScreen.kt:146-153`, Settings summary rows.
- **Why it exists:** the shrink helpers (WholeWordText, FitLine, Segmented fitLabels) were added for specific spots after earlier owner complaints, but the main buttons and summary rows were never switched over. German words are 20–40 % longer.
- **Fundamental fix:** shrink to about 80 % before any ellipsis in BigButton, SoftButton, equal pills and summary rows (rows stay equal, owner rule). Run A11's Inter width script (`agents/A11_ADDON_CHECKS_tests/fit/`) over all DE and EN labels at font scale 1.0 and 1.3 before a release.
- **Makes unnecessary:** one-by-one shorter words for every cut label.

## Order

RC-07 and the save/update part of RC-01 first (small, stop harm). Then RC-02 (largest number of wrong numbers). Then RC-06 → RC-05 (structure that makes the rest cheap). RC-03, RC-04 and RC-08 can run in parallel at any time. Update pass: RC-10 and RC-13 are small, cheap and visible to the owner (do them with the next UI change); RC-12 goes with the PROD-104 backup work; RC-11 is one component pass plus a device check.
