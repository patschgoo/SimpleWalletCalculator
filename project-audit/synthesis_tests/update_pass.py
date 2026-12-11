# Update pass of the synthesis (SYN), 2026-12-10, fresh context.
# Read by build_findings.py with exec(); uses D, C, P, U, R, M from there.
# 1) Verdicts for the 46 new findings of A11 (ADD), A12 (INV1), A13 (INV2), A14 (INV3).
# 2) Owner-decision check of A11's reclassification flags (memory quotes checked by SYN in
#    wallet-app-requirements.md, goals.md, cash-redesign.md, visual-fixes.md, android-build.md, project-audit.md).
# Tuple: (priority, final_status, reason, severity_final or None, type_final or None)

T = 'SYN2CheckTest'  # synthesis_tests/SYN2CheckTest.kt, run in /tmp/syn2/r: 224 tests, 0 failures

NEW = {
# ---- A11 add-on checks ----
'ADD-01': ('P2', C, 'Measured with the app\'s Inter fonts (A11 fit/measure.js); not seen on a device. Owner rule "no cut-off text" (visual-fixes.md, round 4 A4) and it is on the owner\'s phone (360 dp, German, font 1.0). S fix with trAs. Awaiting pick, decision page item 24.', None, None),
'ADD-02': ('P2', C, 'Measured (A11). Same owner rule as ADD-01; InSortedCard is shown to every user after the money-in migration. Awaiting pick, item 24.', None, None),
'ADD-03': ('P3', P, 'Measured at font scale 1.3 only (agent confidence MEDIUM; Compose line metrics may differ by a few dp). Owner uses scale 1.0 (visual-fixes.md). The shrink-before-ellipsis fix in BigButton/SoftButton also covers ADD-01/02. Awaiting pick, item 24.', None, None),
'ADD-04': ('P3', C, 'Reproduced by A11 (A11BackupTest, 3-year sim). Needs a "This month" restore during a trip; rare. S fix in Backup.withoutHistory.', None, None),
'ADD-05': ('P3', M, 'MERGED into LOGIC-014 (same cause: Ledger.recurringOut treats every BILL whose sourceId is not an open planned id as recurring; LOGIC-014 reaches it by delete, ADD-05 by a "This month" backup). The one fix (recognise recurring BILLs by recurring id) closes both. Reproduced by A11.', None, None),
'ADD-06': ('P3', C, 'Reproduced by SYN (' + T + '.add06_parseOverflow: "100000000000000000" -> -8446744073709551616) and A11. Money.kt:177 euros*100 without overflow check. Needs 18 typed digits, so P3, but the fix is one line.', None, None),
'ADD-07': ('P3', C, 'Reproduced by SYN (' + T + '.add07_hiddenOrder: hidden written as ["t:9","t:10","t:1"]) and A11. Json.kt:99. No money effect.', None, None),
'ADD-08': ('P3', C, 'Confirmed in source (SettingsScreen.kt:107, 205; CashPockets.kt:153). The pocket part extends UX-004; the reminder-summary part conflicts with owner pick F3 B (visual-fixes.md).', None, None),
# ---- A12 inventory: shell, Home, Budget, outside entry points ----
'INV1-01': ('P2', P, 'Widths computed from the Inter TTFs (agent confidence MEDIUM), not seen. Only in "Keep at least" mode in German (and EN with recurring counted). Main Budget card, S fix. Awaiting pick, decision page item 23.', None, None),
'INV1-02': ('P2', C, 'Confirmed by SYN in source: App.kt:288-291 returns before EntrySheet while locked, so `remember { Form() }` (EntrySheet.kt:210) is dropped; after unlock LaunchedEffect(e) blanks the form and the draft effect (262-264) clears EntryDraft because e.draft is false. QuickAdd.open (QuickAdd.kt:57-64) protects only draft entries. Lock is off by default, so LOW; P2 because it belongs to RC-10 (typed input lost) whose one fix covers several findings.', None, None),
'INV1-03': ('P3', C, 'Reproduced by A12 (cashAccountId = null without a cash account).', None, None),
'INV1-04': ('P3', C, 'Reproduced by A12 (wrapUpNotNowIsFinal). Cheapest fix is the label.', None, None),
'INV1-05': ('P3', C, 'Confirmed by SYN in source: Reminders.kt:157-165 stores title/body in the snooze alarm; the ACTION_SHOW branch (Reminders.kt:186) posts it without reading wallet.json; MainActivity.payNow returns silently when the item is done or gone. Fix with RC-07.', None, None),
'INV1-06': ('P3', U, 'Rests on launcher behaviour the agent recalled but could not check (confidence LOW). Needs a device.', None, None),
'INV1-07': ('P3', C, 'Confirmed from source. Extends UX-008 (RC-11).', None, None),
'INV1-08': ('P3', C, 'Confirmed from source (HomeScreen.kt:68-70, 222-224).', None, None),
# ---- A13 inventory: + sheet, Money tab, sheets ----
'INV2-01': ('P2', C, 'Reproduced by SYN (' + T + '.inv2_01_cardPositiveOwedBecomesIncome: card owes 100 EUR, typed 100 -> IN 200 EUR as income, card +100, total +200) and A13. Sheets.kt:414 shows the debt as positive, Sheets.kt:642 already negates for new cards, EntrySheet.kt:249 pre-selects the "Got money" answer. A natural input gives fake income and a wrong card. Undo exists, so DESIGN_ISSUE MEDIUM stays. Awaiting pick, decision page item 22.', None, None),
'INV2-02': ('P3', P, 'Draft path traced from source; the effect ordering is reasoned, not run (agent confidence MEDIUM). The "Make it recurring" handover is clear from source.', None, None),
'INV2-03': ('P3', C, 'Reproduced by A13 (spendingFromADepotIsAccepted).', None, None),
'INV2-04': ('P3', C, 'Confirmed from source (EntrySheet.kt fm() = plain Money.format). Small privacy gap; related PERF-12.', None, None),
'INV2-05': ('P2', C, 'Confirmed from source (CashPockets.kt:123 "Done" resets the count; GoalsUi/Sheets/RecurringScreen forms close without asking). Cash counting is a feature the owner asked for (cash-redesign.md). Part of RC-10.', None, None),
'INV2-06': ('P3', C, 'Confirmed from source (EntrySheet.kt:910-932).', None, None),
'INV2-07': ('P3', C, 'Confirmed from source (Sheets.kt:236-246). Part of RC-03 (linked entries).', None, None),
'INV2-08': ('P3', C, 'Reproduced by SYN (' + T + '.inv2_08_sharesAboveTotal: 10 EUR paid, 18 EUR owed to you) and A13.', None, None),
'INV2-09': ('P3', C, 'Confirmed from source (Ops.deleteTx removes the owed item and repayments). Undo exists. Part of RC-03.', None, None),
'INV2-10': ('P3', C, 'Confirmed from source. Extends UX-008 (RC-11).', None, None),
'INV2-11': ('P3', U, 'Window layering reasoned from Compose, not observed. Needs a device.', None, None),
'INV2-12': ('P3', P, 'Source path clear (Goals.sources excludes cash, cards, foreign accounts); the wallets that hit it are rare (agent confidence MEDIUM). Fix with item 1.', None, None),
# ---- A14 inventory: Settings and the rest ----
'INV3-01': ('P2', C, 'Confirmed by SYN in source: CategoriesScreen.kt:79-84 saves only after delay(700) inside LaunchedEffect(c.id, name); leaving the page or picking another tile cancels it; there is no save on dispose. Silent loss of typed text on the most natural path (type, tap Back). Part of RC-10.', None, None),
'INV3-02': ('P3', C, 'Confirmed from source (WalletViewModel.updateRatesNow has no liveRates check). Only currency codes leave the phone.', None, None),
'INV3-03': ('P3', C, 'Confirmed from source (Currencies.kt:93-95).', None, None),
'INV3-04': ('P2', C, 'Confirmed by SYN in source: WalletViewModel.deleteAll (452-459) makes the _before-delete copy and resets to setup; SetupScreen offers only the system file picker (line 101), which cannot see files/safety; restoreSafety is reachable only from Settings (SettingsScreen.kt:819-827). Also _before- copies are deleted after 30 days (WalletViewModel.kt:420-421). The undo path of the most destructive action is hidden. Related SYN-01, PROD-104.', None, None),
'INV3-05': ('P2', C, 'Confirmed from source (importText sets lastBackupAt; restoreSafety calls it). Silences the only reminder to make an outside backup, so it weakens the P1 fix PROD-104. S fix.', None, None),
'INV3-06': ('P3', C, 'Confirmed from source; colours computed by A14 (contrast.py).', None, None),
'INV3-07': ('P3', C, 'Computed by A14 over 360 hue/brightness pairs. Only with "Your own" accent; presets pass. Related UX-007.', None, None),
'INV3-08': ('P3', C, 'Confirmed from source (MoneyInUi.kt:83-102).', None, None),
'INV3-09': ('P3', C, 'Confirmed from source (SettingsScreen.kt:492, 501 lack pinCheck). Needs brief access to the unlocked app.', None, None),
'INV3-10': ('P3', C, 'Confirmed from source.', None, None),
'INV3-11': ('P3', P, 'Code path confirmed; lock behaviour after the outside screen not run (confidence MEDIUM). Nothing is lost.', None, None),
'INV3-12': ('P3', P, 'Semantics read from source (Components.kt:295-320); TalkBack not run. Part of RC-11.', None, None),
'INV3-13': ('P3', C, 'Confirmed from source. Extends UX-008 (RC-11).', None, None),
'INV3-14': ('P3', C, 'Sizes from source. Round 2 finding UX 6 (old numbering) partly open. Part of RC-11.', None, None),
'INV3-15': ('P2', C, 'Reproduced by SYN (' + T + '.inv3_15_deleteTaxBackMakesIncome: category becomes "income", Goals.automatic then returns payday|1|20000) and A14. Ops.kt:624-636 sends txs of any deleted money-in category to Income although the owner picked "only Salary/Benefits = income" (pick 4A, wallet-app-requirements.md) and the same function keeps refunds out of income for owed items. S fix. Part of RC-03.', None, None),
'INV3-16': ('P3', C, 'Confirmed from source (SettingsScreen.kt:745-754, 795-797). Ties to owner question Q16 (safety copy interval).', None, None),
'INV3-17': ('P3', C, 'Confirmed from source. Round 2 finding UX 17 (old numbering) still open.', None, None),
'INV3-18': ('P3', C, 'Confirmed from source (WalletViewModel.kt:562-599). Round 2 SEC-13 still open. Single-user phone, so P3.', None, None),
}
for k, v in NEW.items():
    assert k not in D, k
    D[k] = v

# ---- Owner-decision check (A11 flags). Each verdict names the memory quote that was checked. ----
def upd(i, pri=None, st=None, add='', sev=None, typ=None, reason=None):
    p0, s0, r0, sv0, t0 = D[i]
    D[i] = (pri or p0, st or s0, (reason if reason is not None else r0) + (' ' + add if add else ''), sev if sev is not None else sv0, typ if typ is not None else t0)

upd('LOGIC-020', add='Owner-decision check (A11 flag): kept as is. The agent field `type` stays DEFECT by schema design; `type_final` SUBJECTIVE is the synthesis value. Memory project-audit.md lists "goal purchase counting in limit (LOG-9)" as a user decision.')
upd('PROD-101', add='Owner-decision check (A11 flag): A11 suggested SUBJECTIVE/OPPORTUNITY; not accepted. The owner chose both budget modes (wallet-app-requirements.md, App feedback 1), and that part is not questioned. Three unlinked "what is left" numbers are a clarity cost no pick covers, so DESIGN_ISSUE MEDIUM stays. Option 3 B (Keep at least as default) questions an owner choice and is only an option. The agent field `severity` stays HIGH by schema design; `severity_final` is MEDIUM.')
upd('PROD-105', pri='P3', st=P, sev='LOW', typ='SUBJECTIVE', add='Owner-decision check (A11 flag) accepted: the 5 list-style switches, the per-screen defaults, safety copy options and the backup scope were each picked by the owner (visual-fixes.md 8 Dec "Settings choices", "Remember/reset screens picked C", round 4 A2 and B5). Recommending their removal is a preference, so SUBJECTIVE LOW, P3. The count (about 62 choices) is correct. Item 9 stays as an offer only.')
upd('UX-001', pri='P3', st=P, sev='LOW', add='Owner-decision check (A11 flag) partly accepted: goals.md says "buttons = main only ... Take out lives in the goal sheet", so "Release is in the goal form" is the owner\'s choice, and the simplest alternative (Release button on the goal row) is withdrawn. Still valid: the same goal opens different things on Goals, the account sheet and Recent. Item 1 A (one goal sheet) fits the owner rule. Severity MEDIUM->LOW, P3; item 1 stays because it also carries LOGIC-005 (P1).')
upd('UX-005', st=P, add='Owner-decision check (A11 flag) partly accepted: Everyday | Savings, Set aside / Release (pick 3A, project-audit.md) and the "Auto" tag (goals.md) are owner picks; the rename of the Auto chip is withdrawn. The leftover old words (Savings / To savings / Saved / locked) are not covered by any pick, so the finding stays P2.')
upd('PROD-106', add='Owner-decision check: its "Cash gets an optional set-aside pocket" part is withdrawn; the owner picked two cash pockets To spend / Saved (cash-redesign.md, option A).')
upd('UX-013', st=P, typ='SUBJECTIVE', add='Owner-decision check (A11 flag) accepted: "Keep it when it\'s full" is the owner\'s own wording (goals.md). Kept as SUBJECTIVE with one piece of evidence: since PR 60 "Keep" also names the Every-month button with another meaning (project-audit.md, pick 1A). Item 18 is the owner\'s call; "Today" is a fine answer.')
upd('UX-017', st=P, typ='SUBJECTIVE', add='Owner-decision check (A11 flag) accepted: List/Calendar and Tiles/Chart were owner picks (visual-fixes.md, Calendar picks). Only the 9.5 sp amount size is a legibility point outside the picks; item 14 stays as an offer.')
upd('RED-03', st=P, add='Owner-decision check (A11 flag) partly accepted: "Travel mode makes savings spendable" is an owner decision (wallet-app-requirements.md, App feedback 2), so savings-account goal money becoming spendable is by design, not a defect. Still valid and reproduced: Spent on a trip goal books the whole goal as one day of trip spending, and how goal money behaves in travel mode was never decided after pick 3A (owner question Q15).')
upd('PROD-109', pri='P3', st=R, add='REJECTED in the update pass: the owner declined exactly this ("declined per-shop account memory", wallet-app-requirements.md, bug-hunt ideas 8 Dec). A11 flag accepted.')
upd('PROD-110', add='Owner-decision check (A11 flag) accepted: the "drop the Keep my last count switch" part is withdrawn; the switch was an owner pick (cash-redesign.md, PR 51). The typed count stays as the opportunity (item 19).')
upd('SYN-02', add='Owner-decision check (A11 flag) accepted: recommendation (2) (publish only after a manual step) contradicted "always merge PRs into main right away once the build passes, don\'t ask" (android-build.md) and was removed from the recommendation.')
upd('ARC-07', add='Update pass: A11 also found that savings-account goals accept Cash as a source (Goals.kt:127, sources() excludes cash only for goals that hold money), against the owner\'s goal rule "No Cash as goal source" (goals.md). Fix in the same change.')
upd('LOGIC-014', add='ADD-05 merged here (same classification rule, reached through a "This month" backup).')
upd('UX-008', add='Update pass: INV1-07, INV2-10, INV3-12, INV3-13 and INV3-14 list the remaining TalkBack and touch-size gaps screen by screen (RC-11).')
upd('UX-004', add='ADD-08 shows the same label in a second place (CashPockets.kt:153).')
upd('SYN-03', add='Now decision page item 21 (drawn by A04 in the update pass).')
# Rejected findings get no priority.
D['PROD-109'] = (None,) + D['PROD-109'][1:]
