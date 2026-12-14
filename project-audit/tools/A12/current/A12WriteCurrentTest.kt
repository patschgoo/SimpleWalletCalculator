package app.simplewallet.core
import org.junit.Test
import java.io.File
class A12WriteCurrentTest {
    @Test fun write() {
        val d = A12BackupTest().rich()
        val dir = File("/home/claude/repo/project-audit/evidence/A12/fixtures")
        File(dir, "16f780a.json").writeText(WalletJson.write(d))
        File(dir, "16f780a.metrics.json").writeText(A12Metrics.of(d, A12GenBase.TODAY).toString(2))
        // a partner packet from the current version, for older/newer readers
        File(dir, "16f780a.packet.json").writeText(Partner.packet(d, 1_765_100_000_000L, A12GenBase.TODAY).second)
    }
}
