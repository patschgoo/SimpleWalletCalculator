import json, glob, os
os.chdir('/home/claude/SimpleWalletCalculator/project-audit')
F = []
for f in sorted(glob.glob('agents/*.json')):
    F += json.load(open(f))['findings']
byid = {x['id']: x for x in F}

ITEMS = {1:['UX-001','UX-002','LOGIC-005','UX-003'],2:['UX-005','PROD-106','UX-004'],3:['PROD-101'],4:['PROD-102'],5:['PROD-103'],
 6:['PROD-104'],7:['UX-006'],8:['UX-011'],9:['PROD-105'],10:['PROD-107'],11:['RED-01','UX-003'],12:['RED-03'],13:['RED-04'],
 14:['UX-017'],15:['UX-009'],16:['UX-014'],17:['UX-016'],18:['UX-013'],19:['PROD-110'],20:['UX-010'],
 21:['SYN-03'],22:['INV2-01'],23:['INV1-01'],24:['ADD-01','ADD-02','ADD-03']}
item_of = {}
for n, ids in ITEMS.items():
    for i in ids: item_of.setdefault(i, []).append(n)

C, P, U, R, M = 'CONFIRMED', 'PARTIALLY_CONFIRMED', 'UNVERIFIED', 'REJECTED', 'MERGED'
# id: (priority, status, reason, severity_final or None, type_final or None)
D = {
'ARC-01': ('P2', M, 'MERGED into LOGIC-004 (same currency-switch defect; LOGIC-004 also covers that no account can feed goals afterwards). Reproduced by A01, A02, A03 and SYN.', None, None),
'ARC-02': ('P2', P, 'Mechanism reproduced (A01, A03, A10). Severity lowered HIGH->MEDIUM, type DEFECT->RISK: such data can only exist if PR 57 build was installed, goal money put in and the balance corrected inside the ~4 h between the PR 57 and PR 59 merges on 10 Dec (A10 git history). The lasting problem is the missing format version (cluster RC-01). LOGIC-021 merged here.', 'MEDIUM', 'RISK'),
'ARC-03': ('P2', M, 'MERGED into LOGIC-001 (same keep-at-least history defect, both reproduced).', None, None),
'ARC-04': ('P2', C, 'Reproduced by A01 (two tests) and A03. Canonical for the income->payday-fill and shared-bill->owed parts; LOGIC-007 and LOGIC-013 merged here.', None, None),
'ARC-05': ('P2', C, 'Core part reproduced (A01 widgetFromFileDiffersFromAppUntilAppIsOpened); app part from source. CODE-08 merged here (same readers).', None, None),
'ARC-06': ('P2', C, 'Reproduced by A01, A03 and SYN (spendable +300 EUR after load, lock gone). LOGIC-002 merged here. The lost lock cannot be restored from the file after the first save, so the fix also needs a check note.', None, None),
'ARC-07': ('P3', C, 'Reproduced (A01, A03). Rare path (Every-month goal kept in cash). LOGIC-008 merged here.', None, None),
'ARC-08': ('P2', C, 'Confirmed from source (HomeScreen builds its own list next to Ledger.upcoming). Part of RC-05.', None, None),
'ARC-09': ('P2', C, 'Structural; confirmed from source. Do in steps (repository first), not as a rewrite.', None, None),
'ARC-10': ('P3', C, 'Confirmed: Reminders.kt:120 text for every non-income recurring item.', None, None),
'ARC-11': ('P3', C, 'Confirmed from source; low impact for one user.', None, None),
'ARC-12': ('P2', C, 'Confirmed from source (EntrySheet, SetAside, GoalsUi compute caps and splits). CODE-09 merged here. Moving this logic to core is what makes RC-02 testable.', None, None),
'CODE-01': ('P3', C, 'Reproduced by A02; red team lowered to LOW: needs Goals.automatic to change the goal while its edit sheet is open.', 'LOW', None),
'CODE-02': ('P2', M, 'MERGED into LOGIC-004.', None, None),
'CODE-03': ('P2', C, 'Reproduced (A02PauseTest). LOGIC-016 merged here. Fundamental fix is RC-05 (one occurrences generator).', None, None),
'CODE-04': ('P2', C, 'Confirmed: Help.kt:101/104/105/109/110, WalletViewModel.kt:441-442, MainActivity.kt:30 etc. UX-012 and PROD-111 merged here.', None, None),
'CODE-05': ('P2', P, 'Code path confirmed (no savedInstanceState / LAUNCHED_FROM_HISTORY check in MainActivity.onCreate); re-delivery after process death is Android behaviour, not run here. Fix together with PERF-1/PERF-3.', None, None),
'CODE-06': ('P2', C, 'Confirmed: WalletViewModel.kt:388 catch-all returns old data; protectGoals swallows too. No bad item is known today, so P2 not P1.', None, None),
'CODE-07': ('P3', C, 'Confirmed by scans.', None, None),
'CODE-08': ('P2', M, 'MERGED into ARC-05 (same wallet.json readers; one reader fixes both).', None, None),
'CODE-09': ('P2', M, 'MERGED into ARC-12.', None, None),
'CODE-10': ('P3', C, 'Confirmed from source.', None, None),
'CODE-11': ('P3', P, 'Patterns confirmed in source; no wrong behaviour shown.', None, None),
'CODE-12': ('P3', C, 'Confirmed by scan.', None, None),
'CODE-13': ('P3', C, 'Confirmed by grep.', None, None),
'CODE-14': ('P3', C, 'Confirmed. Do it as a side effect of ARC-12 (moving save() logic to core), not as its own refactor.', None, None),
'LOGIC-001': ('P2', C, 'Reproduced (A01, A03). Canonical; ARC-03 merged here. Matters only in Keep-at-least mode.', None, None),
'LOGIC-002': ('P2', M, 'MERGED into ARC-06.', None, None),
'LOGIC-003': ('P2', C, 'Reproduced (A03, A10 logic003 test: alerts=0 when far below the floor).', None, None),
'LOGIC-004': ('P2', C, 'Canonical for the currency-switch group. SYN reproduced: goal sources 2 -> 0 after switch, payCents unchanged (Ops.kt:480 converts only goals without accountId and never payCents or shares). Rare action for this owner, so P2.', None, None),
'LOGIC-005': ('P1', C, 'Reproduced by A03, A10 and SYN (goals show 11.200 EUR on an 8.200 EUR account). Wrong numbers in the new saving model. Part of RC-02.', None, None),
'LOGIC-006': ('P2', C, 'Confirmed in source: WalletViewModel.protectGoals returns the input data when there is no message (line 516).', None, None),
'LOGIC-007': ('P2', M, 'MERGED into ARC-04 (income side).', None, None),
'LOGIC-008': ('P3', M, 'MERGED into ARC-07.', None, None),
'LOGIC-009': ('P3', C, 'Reproduced by A03.', None, None),
'LOGIC-010': ('P3', P, 'Behaviour reproduced; whether it is wrong is an owner question (10_UNRESOLVED_QUESTIONS Q3).', None, None),
'LOGIC-011': ('P2', C, 'Confirmed (Ledger savedIn ignores GOAL). Under the PR 59 model goal money is set-aside money, so this is an inconsistency; wording tied to decision page item 2. Owner question Q2 only about the label.', None, None),
'LOGIC-012': ('P3', C, 'Reproduced (A03).', None, None),
'LOGIC-013': ('P2', M, 'MERGED into ARC-04 (shared-bill side).', None, None),
'LOGIC-014': ('P3', C, 'Reproduced (A03).', None, None),
'LOGIC-015': ('P3', C, 'Reproduced (A03).', None, None),
'LOGIC-016': ('P2', M, 'MERGED into CODE-03.', None, None),
'LOGIC-017': ('P3', C, 'Reproduced (A03).', None, None),
'LOGIC-018': ('P3', C, 'Reproduced (A03, A10). Only with "Count recurring payments in my limit" on, which is off by default.', None, None),
'LOGIC-019': ('P3', C, 'Reproduced (A03).', None, None),
'LOGIC-020': ('P3', P, 'Behaviour confirmed (Goals.spend books an OUT). Round 2 recorded LOG-9 as "User decision (kept for the record)" (round2/FINDINGS.json), so type changed DEFECT->SUBJECTIVE. Owner question Q4.', 'LOW', 'SUBJECTIVE'),
'LOGIC-021': ('P2', M, 'MERGED into ARC-02 (same double count; A10 found LOGIC-021 framing as RISK closer to the truth, kept on ARC-02 as severity_final MEDIUM RISK).', None, None),
'LOGIC-022': ('P2', C, 'Confirmed by test inventory. It is the enabler for every P1/P2 logic fix: each fix lands with the scratch test turned into a regression test.', None, None),
'UX-001': ('P2', C, 'Confirmed from source (GoalsUi, SetAside). UI change: awaiting pick, decision page item 1.', None, None),
'UX-002': ('P2', C, 'Confirmed from source. Awaiting pick, item 1.', None, None),
'UX-003': ('P3', C, 'Confirmed (EntrySheet.kt:920-923 vs 993-996); red team lowered to LOW because the hint line and toast state the real amount. Fix with item 1 / item 11.', 'LOW', None),
'UX-004': ('P3', C, 'Confirmed in Tr.kt. Folded into item 2 (A: "Zurückgelegt").', None, None),
'UX-005': ('P2', C, 'Confirmed. PROD-106 merged here. Awaiting pick, item 2.', None, None),
'UX-006': ('P2', C, 'Confirmed from source. Awaiting pick, item 7.', None, None),
'UX-007': ('P2', C, 'Contrast computed from Theme.kt tokens (1.67-2.72:1). Token change, no pick needed beyond owner OK on colours.', None, None),
'UX-008': ('P3', C, 'Confirmed from source. Real but low value for a single sighted owner; cheap to fix together with UX-007.', None, None),
'UX-009': ('P3', U, 'From source measurement only (566 dp content in ~310 dp); not seen on a device. Awaiting pick, item 15.', None, None),
'UX-010': ('P3', C, 'Confirmed from source. Awaiting pick, item 20.', None, None),
'UX-011': ('P2', C, 'Confirmed from source; every Set aside now creates such rows. Awaiting pick, item 8 (depends on item 1).', None, None),
'UX-012': ('P2', M, 'MERGED into CODE-04.', None, None),
'UX-013': ('P3', C, 'Confirmed. Awaiting pick, item 18.', None, None),
'UX-014': ('P3', C, 'Measured with Inter in Chromium (220.6 dp in 216 dp). Awaiting pick, item 16.', None, None),
'UX-015': ('P3', U, 'Suspected from layout XML and text width; not seen on a device.', None, None),
'UX-016': ('P3', C, 'Confirmed from source. Awaiting pick, item 17.', None, None),
'UX-017': ('P3', C, 'Confirmed from source. Awaiting pick, item 14.', None, None),
'PROD-101': ('P2', P, 'Behaviour confirmed (Ledger.limitFor SPEND returns the fixed limit). Not a defect: a spending cap is not meant to move when money is set aside, and the owner chose both modes. The valid part is three unlinked "what is left" numbers. Severity HIGH->MEDIUM (red team). Awaiting pick, item 3.', 'MEDIUM', None),
'PROD-102': ('P2', C, 'Absence confirmed (no month-end projection in ui/). Value lowered HIGH->MEDIUM: the Notes "Ready" line was a cash-out-today figure that Money already shows. Awaiting pick, item 4.', 'MEDIUM', None),
'PROD-103': ('P1', C, 'Reproduced by A05 and SYN (Lena still owes 40 EUR after + Received from Lena). Common daily path, double count in Coming up and After planned & owed. UI change: awaiting pick, item 5.', None, None),
'PROD-104': ('P1', C, 'Confirmed: Help.kt:101 says data is "Only in this app on your phone"; reminder toast has no action and names a removed path (WalletViewModel.kt:441-442); no SAF folder export. Biggest real-loss risk for a one-phone app. Awaiting pick, item 6; the "Back up now" action and the Help fix need no pick.', None, None),
'PROD-105': ('P2', C, 'Counted by script. Awaiting pick, item 9.', None, None),
'PROD-106': ('P2', M, 'MERGED into UX-005.', None, None),
'PROD-107': ('P3', C, 'Absence confirmed. Low value now: the only user has finished setup already. Awaiting pick, item 10.', 'LOW', None),
'PROD-108': ('P3', C, 'Reproduced (A05 wrapUp test).', None, None),
'PROD-109': ('P3', C, 'Confirmed (Ops.learn stores only the category).', None, None),
'PROD-110': ('P3', C, 'Confirmed. Awaiting pick, item 19.', None, None),
'PROD-111': ('P2', M, 'MERGED into CODE-04.', None, None),
'PERF-1': ('P1', C, 'Confirmed by SYN in source (Reminders.kt:136 open uses code, :146 Mark paid uses code+1, same Intent filter, FLAG_UPDATE_CURRENT) and by test: 89 of 99 neighbour ids p1..p100 collide. Normal posting order makes Mark paid of p(n) do nothing; a later re-post makes the tap on p(n+1) book p(n). Toast + 5 s Undo limit the harm, so HIGH stays but not P0.', None, None),
'PERF-2': ('P1', C, 'Code confirmed (WalletViewModel.kt:474 launch with default start; NonCancellable is inside the body). Reproduced on coroutines 1.6.4/1.7.3/1.9.0 (A06, A10). Rare on Android 12+, but a one-line fix of a silent data loss.', None, None),
'PERF-3': ('P2', P, 'Mechanism confirmed in source; needs a hostile app on the phone. Red team lowered to LOW. Fix together with PERF-1 (same intents).', 'LOW', None),
'PERF-4': ('P3', C, 'Measured relative costs; small for today\'s data size.', None, None),
'PERF-5': ('P3', P, 'Patterns confirmed; cost small today.', None, None),
'PERF-6': ('P3', C, 'Confirmed; solved by the single reader of ARC-05/RC-06.', None, None),
'PERF-7': ('P3', C, 'Measured (A06 bench).', None, None),
'PERF-8': ('P3', C, 'Confirmed from manifest/backup rules.', None, None),
'PERF-9': ('P2', P, 'Workflow facts confirmed (build.yml). Owner set the private key since 1.0.35 (memory, via A10), so the live risk is a silent fallback if the secret disappears and key use on claude/** branches. Severity MEDIUM->LOW; still P2 because the fix is S.', 'LOW', None),
'PERF-10': ('P3', C, 'Confirmed from source.', None, None),
'PERF-11': ('P3', C, 'Confirmed from source.', None, None),
'PERF-12': ('P3', C, 'Confirmed from source.', None, None),
'PERF-13': ('P3', C, 'Confirmed from source; acceptable for a personal app.', None, None),
'PERF-14': ('P3', C, 'Confirmed from source.', None, None),
'RED-01': ('P1', C, 'Reproduced by A10 and SYN: Set aside room = whole balance while the card owes 500 EUR from it; after pay-off the plain set-aside part silently shrinks by 500 (SYN) or free goes to -500 with a goal (A10). Hits every user with a card. Part of RC-02; display choice awaiting pick, item 11, but the core cap fix needs no pick.', None, None),
'RED-02': ('P2', C, 'Reproduced by A10 (canArchive=true with goal slice on an emptied account). Part of RC-02.', None, None),
'RED-03': ('P2', C, 'Reproduced by A10 (trip budget 1.500 -> -500 at once). Awaiting pick, item 12.', None, None),
'RED-04': ('P3', C, 'Confirmed from source. Awaiting pick, item 13.', None, None),
'RED-05': ('P3', C, 'Verified by a 46-input sweep (A10).', None, None),
'RED-06': ('P3', P, 'Code path confirmed (payNow does not check recovery); runtime not seen.', None, None),
'RED-07': ('P3', C, 'Confirmed from source.', None, None),
}
SYN = [
 {"id":"SYN-01","agent":"SYN","title":"No safety copy is taken before an app update or before load-time migrations rewrite the file",
  "type":"RISK","severity":"MEDIUM","confidence":"HIGH",
  "locations":[{"path":"core/src/main/kotlin/app/simplewallet/core/Json.kt","symbol":"readReport","lines":"269-273"},
               {"path":"app/src/main/java/app/simplewallet/WalletViewModel.kt","symbol":"load / makeSafetyCopy / writeAtomically","lines":"110-134, 161, 405-424, 428, 453, 492-497, 609"}],
  "evidence":"Json.kt:273 runs Saving.migrate(Goals.migrateMonthly(...)) on every read. load() (WalletViewModel.kt:110-134) makes no copy before the migrated data is saved. Labelled safety copies exist only for _before-restore and _before-delete (lines 161, 428, 453, 609). writeAtomically copies the old file to wallet.json.bak on every save, so the pre-update file survives only until the second save. ARC-06 (lock lost) and ARC-02 (meaning change) both happened through this path; SYN test lockedCashUnlockedOnLoad shows a migration changing money numbers on load.",
  "problem":"When an update changes how data is read (PR 59 did), the original file is gone after two saves. If the new reading is wrong, nothing can bring back the old state except a weekly safety copy by chance.",
  "root_cause":"Migrations are flags in code that run on every load; the app does not know which app version wrote the file (RC-01).",
  "recommendation":"On load, compare the stored app versionCode with the running one; if different (or if any migration changed the data), write safety copy copy-<date>_before-update-<old version>.json before the first save, keep it 90 days, and show it in Backup & about. Simplest: always copy wallet.json to _before-update when versionCode changes.",
  "expected_benefit":"Every future migration mistake becomes recoverable with one tap. Protects the only user's history.",
  "effort":"S","regression_risk":"Low: one extra file write per update; storage use.",
  "verification":"Install build N, add data, install build N+1: a _before-update copy exists with build N's bytes. Unit-test the version compare in core.",
  "related":["ARC-02","ARC-06","ARC-11","SYN-02","RC-01"],"mockups":[]},
 {"id":"SYN-02","agent":"SYN","title":"Every merge to main ships at once to the only user, with no device run and no way back",
  "type":"RISK","severity":"MEDIUM","confidence":"HIGH",
  "locations":[{"path":".github/workflows/build.yml","symbol":"Publish as the latest release","lines":"end of file"},
               {"path":"app/build.gradle.kts","symbol":"versionCode = buildNumber","lines":"20-21"}],
  "evidence":"build.yml runs only ':core:test :app:assembleRelease' (no app tests exist), then on main does 'gh release delete latest --yes --cleanup-tag' and creates a new 'latest'. The in-app updater installs 'latest'. versionCode = run number, so Android refuses a downgrade without uninstall (which deletes app data). PR 59/60 (new save path, migrations, widget, tile) were never executed by anyone before reaching 'latest' (00_PROJECT_MAP section 6).",
  "problem":"A bad build (crash on start, wrong migration) reaches the phone through the updater and cannot be rolled back without losing data. The previous APK is deleted from the release page.",
  "root_cause":"Release process designed for convenience (one link) without a staging step; no app-level tests.",
  "recommendation":"(1) Keep the previous APK: publish to a dated release and move 'latest' instead of deleting. (2) Add a Robolectric smoke test (load old-format file, migrate, save, reload) to CI; the runner has the SDK. Simplest: (1) plus SYN-01. (Update pass: an earlier point (2), publishing 'latest' only after a manual step, was dropped because it contradicts the owner's rule to merge and publish right away once the build passes; memory android-build.md, 8 and 9 Dec.)",
  "expected_benefit":"A broken update becomes a 5-minute problem instead of data loss.",
  "effort":"S","regression_risk":"None for the app; workflow change only.",
  "verification":"After two main builds, both APKs are downloadable; the updater still finds 'latest'.",
  "related":["SYN-01","PERF-9","LOGIC-022","RC-01","RC-09"],"mockups":[]},
 {"id":"SYN-03","agent":"SYN","title":"Missing: a 'check my data' health report that finds and explains broken money states",
  "type":"OPPORTUNITY","severity":"MEDIUM","confidence":"MEDIUM",
  "locations":[{"path":"core/src/main/kotlin/app/simplewallet/core/Ledger.kt","symbol":"free / goalIn / savingsOf","lines":"130-196"},
               {"path":"app/src/main/java/app/simplewallet/ui/SettingsScreen.kt","symbol":"Backup & about page","lines":"-"}],
  "evidence":"Several confirmed defects leave data in states that core can detect in one pass: free(account) < 0 (RED-01, RED-02, LOGIC-007), goals shown > account balance (LOGIC-005), cash balance != counted bills (ARC-07), open owed whose bill was deleted (ARC-04), goal slices on archived accounts (RED-02), possible double-counted old corrections (ARC-02). No agent could read the owner's real file, so whether these states exist today is unknown (10_UNRESOLVED_QUESTIONS).",
  "problem":"The owner cannot see that numbers are off, and the developer cannot know whether ARC-02/ARC-06 data exists.",
  "root_cause":"Invariants are assumed, not checked (RC-02).",
  "recommendation":"Add core Health.check(d): List<Issue> with a plain sentence and a one-tap repair per issue (e.g. 'Girokonto: 500 EUR more set aside than is there · Release 500 EUR'). Run after each update (with SYN-01) and show a card only when something is found; also a row in Backup & about. Reuse it as the invariant oracle for the random-sequence test in LOGIC-022.",
  "expected_benefit":"Turns hidden wrong numbers into visible, fixable items; answers the open data questions without anyone reading the file.",
  "effort":"M","regression_risk":"Low if repairs are opt-in.",
  "verification":"Core tests: each confirmed scenario (A01/A03/A10/SYN tests) produces exactly one issue; a clean wallet produces none.",
  "related":["RED-01","RED-02","LOGIC-005","ARC-07","ARC-04","ARC-02","LOGIC-022","RC-02"],"mockups":[]},
]
D['SYN-01'] = ('P1', C, 'SYN finding, confirmed from source (see evidence).', None, None)
D['SYN-02'] = ('P2', C, 'SYN finding, confirmed from build.yml and app/build.gradle.kts.', None, None)
D['SYN-03'] = ('P2', C, 'SYN opportunity; the states it would find are each reproduced by agent tests.', None, None)

exec(open('synthesis_tests/update_pass.py').read())  # update pass: A11-A14 findings and owner-decision check
MERGE_TARGET = {k: v[2].split('MERGED into ')[1].split(' ')[0].rstrip('.') for k, v in D.items() if v[1] == M}

CLUSTERS = [
 {"id":"RC-01","title":"The data file has no version: meaning-changing migrations run silently on every load and ship straight to the user",
  "finding_ids":["ARC-02","LOGIC-021","ARC-06","LOGIC-002","ARC-11","PERF-14","SYN-01","SYN-02"],
  "fundamental_fix":"Store the writing app version and a data version in wallet.json; run each migration once, record it, take a _before-update safety copy first (SYN-01), and show a short 'what changed / please check' card when a migration changed money numbers. Keep the previous APK downloadable (SYN-02).",
  "fixes_made_unnecessary":["one-off repair code per past migration (ARC-02 card, ARC-06 lock restore) beyond a single check note","guessing which model a file was written under"]},
 {"id":"RC-02","title":"Set-aside claims (plain part and goal slices) are not one core rule: caps, card debt and balance-changing operations each handle them differently",
  "finding_ids":["RED-01","RED-02","LOGIC-005","LOGIC-007","ARC-07","LOGIC-008","LOGIC-009","UX-002","UX-003","ARC-12","CODE-09","SYN-03"],
  "fundamental_fix":"One core function free(account) = balance - card debt paid from it - plain part - goal slices (savings-account goals measure only money not claimed by slice goals), used by every cap (Set aside, goal Set aside, wrap-up) and every display. Each balance-changing operation (move out, card pay-off, archive, income delete, cash count) gets an explicit rule for claims above the new balance (shrink and tell). Move the UI copies of the maths into core.",
  "fixes_made_unnecessary":["separate cap patches in SetAside.kt, GoalsUi.kt and EntrySheet","per-screen free/set-aside recomputation (CODE-09)","special archive checks for goal slices"]},
 {"id":"RC-03","title":"Derived entries have no typed link to what caused them",
  "finding_ids":["ARC-04","LOGIC-013","LOGIC-007","LOGIC-012","LOGIC-014","PROD-103"],
  "fundamental_fix":"A typed cause link (kind + source id) on entries, owed items and goal fills; delete and edit follow it (ask once: 'also remove Max owes you 6 EUR?'); + Received matches open owed items by person and closes them.",
  "fixes_made_unnecessary":["sourceId string conventions per feature","one-off delete cleanups for shared bills, goal purchases and paid planned payments"]},
 {"id":"RC-04","title":"No list of which fields are money in the main currency",
  "finding_ids":["LOGIC-004","ARC-01","CODE-02"],
  "fundamental_fix":"One declaration of main-currency money fields used by switchMainCurrency, plus a reflective test that fails when a new Cents field is not converted. Also let goals keep their accounts as sources after a switch.",
  "fixes_made_unnecessary":["patching switchMainCurrency field by field each time a feature adds an amount"]},
 {"id":"RC-05","title":"'Now' values are used for history, and each screen walks recurring dates itself",
  "finding_ids":["LOGIC-001","ARC-03","CODE-03","LOGIC-016","ARC-08","ARC-05","LOGIC-019","LOGIC-010"],
  "fundamental_fix":"One occurrences generator Recur.occurrences(r, from, to) used by Budget, Coming up, Calendar, Home and reminders; date-parameterised read functions (goal money and saved part as of a date) for past months; one pure Day.open(d, today) that every reader (app, widget, tile, reminders) runs before showing numbers.",
  "fixes_made_unnecessary":["the five copied date loops","per-screen 'coming' lists","widget/tile workarounds"]},
 {"id":"RC-06","title":"No application layer: the ViewModel is the only place that opens, changes and saves the wallet, and errors are swallowed there",
  "finding_ids":["ARC-09","ARC-05","CODE-08","PERF-6","PERF-4","LOGIC-006","CODE-06","PERF-2","CODE-10","RED-06"],
  "fundamental_fix":"A WalletRepository (single reader/writer in an app-lifetime scope, so saves can't be cancelled) and a WalletService (open day, apply an operation plus Goals.automatic, return data + messages + per-item errors). The ViewModel, widget, tile and receivers all use it.",
  "fixes_made_unnecessary":["7 separate wallet.json readers","protectGoals special case","catch-all blocks around daily automation","CoroutineStart workaround (PERF-2) once the scope is app-wide"]},
 {"id":"RC-07","title":"Android entry points pass commands as loose extras on one shared Intent shape",
  "finding_ids":["PERF-1","PERF-3","CODE-05","RED-06"],
  "fundamental_fix":"One intent router: each command has its own action and a data URI (e.g. simplewallet://pay/p12), a request code from a stable map, is ignored when launched from history or during recovery, and Mark paid goes through a non-exported receiver or an unexported trampoline activity.",
  "fixes_made_unnecessary":["separate fixes for the request-code clash, replay from Recents and foreign-app extras"]},
 {"id":"RC-08","title":"Texts drift after redesigns because nothing checks them",
  "finding_ids":["CODE-04","UX-012","PROD-111","UX-005","PROD-106","UX-004","UX-013","ARC-10","CODE-12"],
  "fundamental_fix":"Build 'Settings > ...' paths from the same tr() titles as the Settings rows; a core text test that fails on unknown Settings paths, old button names and duplicate German keys; one glossary (Free / Set aside, Everyday / Savings) used in EN and DE.",
  "fixes_made_unnecessary":["one-by-one text sweeps after every Settings or naming change"]},
 {"id":"RC-09","title":"The app layer is unrun and untested, and money logic lives there",
  "finding_ids":["LOGIC-022","SYN-02","ARC-12","CODE-14","UX-009","UX-015"],
  "fundamental_fix":"Move money decisions out of composables into core (testable on JVM), keep every scratch test that reproduced a defect as a regression test, add a small Robolectric smoke test in CI (the runner has the SDK), and a staged release (SYN-02).",
  "fixes_made_unnecessary":["manual device checks for every money change","large EntrySheet refactor as its own project"]},
]
exec(open('synthesis_tests/update_clusters.py').read())  # update pass: cluster changes
cl_of = {}
for c in CLUSTERS:
    for i in c['finding_ids']: cl_of.setdefault(i, []).append(c['id'])

out = []
for x in F + SYN:
    pri, st, reason, sevf, typf = D[x['id']]
    y = dict(x)
    y['priority'] = pri; y['final_status'] = st; y['status_reason'] = reason
    y['severity_final'] = sevf or x['severity']; y['type_final'] = typf or x['type']
    if st == M: y['merged_into'] = MERGE_TARGET[x['id']]
    items = sorted(set(item_of.get(x['id'], [])))
    y['decision_items'] = items
    m = list(x.get('mockups') or [])
    for n in items:
        for p in (f'mockups/decision-page.html#item-{n}', f'mockups/render-check/desktop-item{n:02d}-compare.png'):
            # Items 21-24 are drawn by A04 in parallel; a render-check picture is listed only once it exists (Gate 9).
            if p not in m and os.path.exists(p.split('#')[0]): m.append(p)
    y['mockups'] = m
    rel = list(x.get('related') or [])
    for c in cl_of.get(x['id'], []):
        if c not in rel: rel.append(c)
    y['related'] = rel
    out.append(y)
assert len(D) == len(out), (len(D), len(out))
doc = {"audit_version":5,"baseline_commit":"9f591de","synthesis":"SYN, fresh context, 2026-12-10; update pass (A11-A14 add-on checks and inventory) 2026-12-10","findings":out,"clusters":CLUSTERS}
json.dump(doc, open('FINDINGS.json','w'), ensure_ascii=False, indent=1)
from collections import Counter
print(len(out), Counter(o['priority'] for o in out), Counter(o['final_status'] for o in out))
print(Counter((o['priority']) for o in out if o['final_status'] not in ('MERGED','REJECTED')))
for t in MERGE_TARGET.values(): assert t in byid or t.startswith('SYN'), t
