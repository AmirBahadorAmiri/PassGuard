package ir.amirbahadoramiri.passguard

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
 * Backup file: either a plain JSON file ("customPassword": false, entries readable by anyone)
 * or AES-256/GCM encrypted with a key derived from a user passphrase ("customPassword": true,
 * PBKDF2-HMAC-SHA256). The passphrase is never stored. Layouts:
 * plain: {"app":"PassGuard","version":1,"customPassword":false,"entries":[...]}
 * encrypted: {"app":"PassGuard","version":1,"customPassword":true,"iterations":...,
 *             "data":base64(salt || iv || ciphertext)}
 */
object Backup {

    private const val ITERATIONS = 600_000
    private const val LEGACY_ITERATIONS = 120_000
    private const val GCM_TAG_BITS = 128
    private const val SALT_LENGTH = 16
    private const val IV_LENGTH = 12

    class Entry(val label: String, val password: String, val createdAt: Long)

    fun encrypt(entries: List<Entry>, passphrase: String? = null): String {
        val root = JSONObject()
            .put("app", "PassGuard")
            .put("version", 1)
            .put("customPassword", passphrase != null)
        if (passphrase == null) {
            return root.put("entries", entriesJson(entries)).toString(2)
        }
        val sealed = seal(entriesJson(entries).toString().toByteArray(Charsets.UTF_8), passphrase)
        return root
            .put("iterations", ITERATIONS)
            .put("data", Base64.encodeToString(sealed, Base64.NO_WRAP))
            .toString(2)
    }

    fun requiresPassphrase(json: String): Boolean {
        val root = JSONObject(json)
        require(root.optString("app") == "PassGuard") { "not a PassGuard backup" }
        // Files from before the flag existed used a user passphrase.
        return if (root.has("customPassword")) root.getBoolean("customPassword") else true
    }

    fun decrypt(json: String, passphrase: String? = null): List<Entry> {
        val root = JSONObject(json)
        require(root.optString("app") == "PassGuard") { "not a PassGuard backup" }
        if (!requiresPassphrase(json)) return entries(root.getJSONArray("entries"))
        require(!passphrase.isNullOrEmpty()) { "passphrase required" }
        val iterations = root.optInt("iterations", LEGACY_ITERATIONS)
            .coerceIn(LEGACY_ITERATIONS, ITERATIONS)
        val sealed = Base64.decode(root.getString("data"), Base64.NO_WRAP)
        val plain = String(open(sealed, passphrase!!, iterations), Charsets.UTF_8)
        return entries(JSONArray(plain))
    }

    private fun entriesJson(entries: List<Entry>): JSONArray {
        val payload = JSONArray()
        entries.forEach {
            payload.put(
                JSONObject()
                    .put("label", it.label)
                    .put("password", it.password)
                    .put("createdAt", it.createdAt)
            )
        }
        return payload
    }

    private fun entries(payload: JSONArray): List<Entry> = (0 until payload.length()).map {
        val item = payload.getJSONObject(it)
        Entry(item.getString("label"), item.getString("password"), item.optLong("createdAt"))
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
