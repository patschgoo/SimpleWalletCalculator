package app.simplewallet.core
import org.junit.Test
import java.io.File
class A12GenTest {
    @Test fun generate() {
        val ver = System.getProperty("a12.ver") ?: File("../VERSION_A12").readText().trim()
        val d = A12Extras.apply(A12GenBase.build())
        val out = File("/home/claude/repo/project-audit/evidence/A12/fixtures")
        out.mkdirs()
        File(out, "$ver.json").writeText(WalletJson.write(d))
        File(out, "$ver.metrics.json").writeText(A12Metrics.of(d, A12GenBase.TODAY).toString(2))
    }
}
