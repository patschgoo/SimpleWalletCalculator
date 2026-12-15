# Brief for every round 4 agent (written by the orchestrator)

You are one specialist in round 4 of a multi-agent audit of SimpleWallet, an Android (Kotlin/Compose) budget app. Follow the Audit Pack V6 (`project-audit/00_AUDIT_PACK_v6.md`): read part 00 (finding schema, JSON format), part 02 (your template), part 04 (handoff), and the checks you own in part 08.

## Read first, in order
1. `project-audit/00_OWNER_PROFILE.md` — above all the decision log D-01…D-26 (owner choices are never DEFECTs; see C7), languages/glossary, devices, domain rules.
2. `project-audit/00_PROJECT_MAP.md` — baseline, what's new since round 3, environment limits.
3. `project-audit/00_COVERAGE_REGISTRY.md` — your row(s).
4. Round 3 results for context only (do NOT accept as fact): `project-audit/round3/02_FULL_AUDIT.md`, `round3/FINDINGS.json`.

## Hard rules
- Repository: `/home/claude/repo` (main at 16f780a). **Never modify anything outside `project-audit/`.** Write only your own files: `project-audit/agents/<REPORT>.md` + `.json`, and `project-audit/evidence/<AGENT>/`, `project-audit/tools/<AGENT>/`.
- To run code, make your own copy: `cp -r /tmp/audit-run/wt /tmp/audit-run/<AGENT>` then in that copy run `/opt/gradle/bin/gradle -q --init-script /tmp/audit-run/init.gradle -PcoreOnly=true :core:test` (add `--tests 'pattern'` to run only yours). Put your own test files under `core/src/test/kotlin/app/simplewallet/core/` **in your copy only**, and save a copy of them in `project-audit/tools/<AGENT>/`. Baseline: 335 tests, all green. The Android app (`app/`) cannot be built here (SDK blocked); it is source-only (rung 5). Never claim you saw the app run.
- Drive the real core code in tests; re-implementing logic in a script proves nothing.
- Never read or copy anything under `/mnt/project-files/signing/`.
- No network side effects. Do not touch GitHub.
- Finding ids: your prefix + 3 digits (e.g. `LOGIC-001`). JSON in the `00` format with `"audit_version": 6, "baseline_commit": "16f780a"`; validate with `python3 -m json.tool`.
- Severity honest; type honest (DEFECT only when proven from code or a test; owner decisions → DESIGN_ISSUE/RISK with `decision_ref`).
- Focus: everything added since round 3 (PRs #62-#96: `git log --oneline 9f591de..HEAD`, `git diff 9f591de HEAD -- app core`) gets the most attention, but the whole app is in scope. Interactions between new features and old ones are where bugs hide (e.g. partner sync × cash bills, refunds × recurring-in-limit, month start × goals, bulk edit × linked entries, CSV import × duplicates, trades × totals, locked backup × safety copies).
- Impact over quantity. Don't pad. Every finding needs evidence another engineer can check (file:line, test output).
- Your **final message** is your handoff (part 04 contents, compact): findings list one line each with severity/type/confidence (HIGH first), coverage statuses, rungs, checks run with evidence paths, owner questions, flags for other agents. Keep it under ~900 words; the detail lives in your report files.
