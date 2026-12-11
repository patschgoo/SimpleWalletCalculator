A10 scratch tests (round 3). Re-run:
  rm -rf /tmp/X && cp -r /home/claude/SimpleWalletCalculator /tmp/X && cd /tmp/X && sed -i '/com.android.application/d;/kotlin.android/d;/plugin.compose/d' build.gradle.kts
  cp project-audit/agents/A10_RED_TEAM_tests/*.kt core/src/test/kotlin/app/simplewallet/core/
  # A10SaveRaceTest needs coroutines on the test classpath; add to core/build.gradle.kts dependencies:
  #   testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:" + (findProperty("coVer") ?: "1.7.3"))
  timeout 580 /opt/gradle/bin/gradle --no-daemon -q -I /tmp/coretest/init.gradle -PcoreOnly=true :core:test --tests '*A10*'            # coroutines 1.7.3
  timeout 580 /opt/gradle/bin/gradle --no-daemon -q -I /tmp/coretest/init.gradle -PcoreOnly=true -PcoVer=1.9.0 :core:test --tests '*A10Save*'
  grep -h 'A10' core/build/test-results/test/TEST-*A10*.xml
A10SaveRaceTest is A06's replica (agents/A06_PERFORMANCE_tests/A06SaveRaceTest.kt) renamed, plus a version probe.
Asserts document OBSERVED behaviour (a passing test = the problem reproduced).
