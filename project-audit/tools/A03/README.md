# A03 tools (round 4)

- `AuditA03ScenarioTest.kt`, `AuditA03MoreTest.kt`, `AuditA03WatchlistTest.kt`: scenario tests written this round. Copy into
  `core/src/test/kotlin/app/simplewallet/core/` of a scratch copy of 16f780a and run
  `gradle -q --init-script /tmp/audit-run/init.gradle -PcoreOnly=true :core:test --tests 'app.simplewallet.core.AuditA03*'`.
  Each test asserts the correct behaviour; a failing test is a finding. Lines starting `A03[...]` in stdout are the observed numbers.
- `R3_*.kt`: round 3 A03 scratch tests (from round3/agents/A03_LOGIC_appendix_tests.md, class names prefixed), re-run for C8.
- `SYNCheckTest.kt`, `SYN2CheckTest.kt`, `A10RedTeamTest.kt`: round 3 tests copied unchanged for C8 (they assert round-3 behaviour).
- `summarize.py`: prints pass/fail and stdout from the JUnit XML.
