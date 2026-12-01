package ir.amirbahadoramiri.passkey

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encrypted backup file: PBKDF2-derived AES-256/GCM key from a user passphrase, payload is a JSON
 * array of entries. The passphrase is never stored. File layout:
 * {"app":"PassKey","version":1,"data":base64(salt || iv || ciphertext)}.
 */
object Backup {

    private const val ITERATIONS = 600_000
    private const val LEGACY_ITERATIONS = 120_000
    private const val GCM_TAG_BITS = 128
    private const val SALT_LENGTH = 16
    private const val IV_LENGTH = 12

    class Entry(val label: String, val password: String, val createdAt: Long)

    fun encrypt(entries: List<Entry>, passphrase: String): String {
        val payload = JSONArray()
        entries.forEach {
            payload.put(
                JSONObject()
                    .put("label", it.label)
                    .put("password", it.password)
                    .put("createdAt", it.createdAt)
            )
        }
        val sealed = seal(payload.toString().toByteArray(Charsets.UTF_8), passphrase)
        return JSONObject()
            .put("app", "PassKey")
            .put("version", 1)
            .put("iterations", ITERATIONS)
            .put("data", Base64.encodeToString(sealed, Base64.NO_WRAP))
            .toString(2)
    }

    fun decrypt(json: String, passphrase: String): List<Entry> {
        val root = JSONObject(json)
        require(root.optString("app") == "PassKey") { "not a PassKey backup" }
        val iterations = root.optInt("iterations", LEGACY_ITERATIONS)
        val sealed = Base64.decode(root.getString("data"), Base64.NO_WRAP)
        val payload = JSONArray(String(open(sealed, passphrase, iterations), Charsets.UTF_8))
        return (0 until payload.length()).map {
            val item = payload.getJSONObject(it)
            Entry(item.getString("label"), item.getString("password"), item.optLong("createdAt"))
        }
    }

    internal fun seal(plain: ByteArray, passphrase: String): ByteArray =
        seal(plain, passphrase, ITERATIONS)

    internal fun seal(plain: ByteArray, passphrase: String, iterations: Int): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(SALT_LENGTH).also(random::nextBytes)
        val iv = ByteArray(IV_LENGTH).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            key(passphrase, salt, iterations),
            GCMParameterSpec(GCM_TAG_BITS, iv)
        )
        val data = cipher.doFinal(plain)
        return salt + iv + data
    }

    internal fun open(sealed: ByteArray, passphrase: String): ByteArray =
        open(sealed, passphrase, ITERATIONS)

    internal fun open(sealed: ByteArray, passphrase: String, iterations: Int): ByteArray {
        val salt = sealed.copyOfRange(0, SALT_LENGTH)
        val iv = sealed.copyOfRange(SALT_LENGTH, SALT_LENGTH + IV_LENGTH)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            key(passphrase, salt, iterations),
            GCMParameterSpec(GCM_TAG_BITS, iv)
        )
        return cipher.doFinal(
            sealed, SALT_LENGTH + IV_LENGTH, sealed.size - SALT_LENGTH - IV_LENGTH
        )
    }

    private fun key(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }
}
