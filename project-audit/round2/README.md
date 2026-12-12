# Project audit (10 Dec 2026, round 2)

This is a full audit of SimpleWallet at commit `08828b6`. Nothing outside this folder was changed.

| File | What's in it |
|---|---|
| [EXECUTIVE_SUMMARY.md](EXECUTIVE_SUMMARY.md) | Start here: verdict, the 6 HIGH findings, opportunities, questions for you |
| [PRIORITIZED_ACTION_PLAN.md](PRIORITIZED_ACTION_PLAN.md) | What to do in which order, ranked by impact, with dependencies |
| [FULL_AUDIT.md](FULL_AUDIT.md) | All 116 findings with evidence, cross-check verdict, dependencies, related ids, and how disagreements were settled |
| [FINDINGS.json](FINDINGS.json) | The same findings as structured data |
| [PROJECT_MAP.md](PROJECT_MAP.md) | Structure, components, flows, integrations, risk areas, coverage tracker |
| [ARCHITECTURE_REVIEW.md](ARCHITECTURE_REVIEW.md) | Architecture problems and a step-by-step target |
| [UI_UX_REDESIGN.md](UI_UX_REDESIGN.md) | Design principles and the 14 mockups explained |
| [FEATURE_RECOMMENDATIONS.md](FEATURE_RECOMMENDATIONS.md) | Features to add, change, merge or remove |
| [agents/](agents/) | The 11 reviewer reports: 01-07 round 1, 08 integration, 09 QA and runtime testing, 10 cross-check (+ JSON), 11 independent red team |
| [mockups/](mockups/) | Dark-mode before/after mockups (PNG + HTML), and `index.html` to pick options |
| [reference/current-screens.md](reference/current-screens.md) | Description of every current screen, reconstructed from the code |

**How the audit was run:**

1. **Map.** The project map was written first.
2. **Round 1.** Seven specialists reviewed the app.
3. **Round 2.**
   - Integration across features, plus QA (runnable tests, a 2-year simulator, JSON fuzzing, an APK inspection).
   - A cross-check of every round-1 finding.
   - A red team that worked without seeing the other reports.
4. **Synthesis.** Duplicates were merged, disagreements settled (see FULL_AUDIT), and everything was re-ranked.

The Android app itself could not be built or run in this environment.
