package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BackupLockTest {
    private val today = LocalDate.of(2026, 12, 13)
    private val plain: String = WalletJson.write(WalletData.fresh(today))

    @Test fun passwordAndRecoveryKeyBothOpen() {
        val s = BackupLock.create("hunter22", iterations = 1000)
        val file = BackupLock.lock(plain, s.header, s.fileKey, "2026-12-13T18:40")
        assertTrue(BackupLock.isLocked(file))
        assertFalse(BackupLock.isLocked(plain))
        assertFalse(file.contains("accounts"))
        assertEquals(plain, BackupLock.open(file, "hunter22"))
        assertEquals(plain, BackupLock.open(file, s.recoveryKey))
        // Typed sloppily: lower case, spaces instead of dashes.
        assertEquals(plain, BackupLock.open(file, s.recoveryKey.lowercase().replace("-", " ")))
        assertNull(BackupLock.open(file, "hunter23"))
        assertEquals("2026-12-13T18:40", BackupLock.made(file))
        assertTrue(WalletJson.looksLikeBackup(BackupLock.open(file, "hunter22")!!))
    }

    @Test fun headerKeptByTheAppStillLocksAfterAReload() {
        val s = BackupLock.create("secret1", iterations = 1000)
        val h = BackupLock.Header.fromJson(s.header.toJson())!!
        val file = BackupLock.lock(plain, h, s.fileKey, "x")
        assertEquals(plain, BackupLock.open(file, "secret1"))
    }

    @Test fun newPasswordOpensNewFilesAndRecoveryStays() {
        val s = BackupLock.create("oldpass", iterations = 1000)
        val h2 = BackupLock.changePassword(s.header, s.fileKey, "newpass")
        val file = BackupLock.lock(plain, h2, s.fileKey, "x")
        assertNull(BackupLock.open(file, "oldpass"))
        assertEquals(plain, BackupLock.open(file, "newpass"))
        assertEquals(plain, BackupLock.open(file, s.recoveryKey))
    }

    @Test fun changedFileDoesNotOpen() {
        val s = BackupLock.create("hunter22", iterations = 1000)
        val file = BackupLock.lock(plain, s.header, s.fileKey, "x")
        val o = org.json.JSONObject(file)
        val data = java.util.Base64.getDecoder().decode(o.getString("data"))
        data[data.size / 2] = (data[data.size / 2].toInt() xor 1).toByte()
        o.put("data", java.util.Base64.getEncoder().encodeToString(data))
        assertNull(BackupLock.open(o.toString(), "hunter22"))
    }

    @Test fun recoveryKeyShape() {
        val k = BackupLock.newRecoveryKey()
        assertEquals(19, k.length)
        assertNotNull(BackupLock.normRecovery(k))
        assertNull(BackupLock.normRecovery("short"))
        assertFalse(BackupLock.goodPassword("12345"))
    }
}
