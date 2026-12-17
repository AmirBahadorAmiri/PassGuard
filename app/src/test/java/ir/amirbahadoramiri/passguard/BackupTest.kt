package ir.amirbahadoramiri.passguard

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupTest {

    @Test
    fun sealedPayloadOpensWithSamePassphrase() {
        val plain = """[{"label":"mail","password":"Xk9#mQ2!"}]""".toByteArray()
        val sealed = Backup.seal(plain, "correct horse")
        assertArrayEquals(plain, Backup.open(sealed, "correct horse"))
    }

    @Test
    fun wrongPassphraseFails() {
        val sealed = Backup.seal("secret".toByteArray(), "passphrase-a")
        assertThrows(Exception::class.java) {
            Backup.open(sealed, "passphrase-b")
        }
    }
}
