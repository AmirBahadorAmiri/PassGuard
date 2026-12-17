package ir.amirbahadoramiri.passguard;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import com.amirbahadoramiri.logger.Logger;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * AES-256/GCM encryption for values stored in shared preferences, backed by an Android Keystore
 * key. The key never leaves the secure hardware of the device, so even if the stored value leaks
 * (through a backup, for example) it is unreadable outside this device.
 *
 * <p>Stored format: {@code "enc1:" + Base64(iv || ciphertext)}. The prefix marks encrypted values,
 * so a plaintext value written by an older version is recognized and returned as-is by
 * {@link #decrypt}; it then gets re-encrypted automatically on the next save.
 */
public final class CryptoHelper {

    private static final String ANDROID_KEYSTORE = "AndroidKeyStore";
    private static final String KEY_ALIAS = "sendo_secret_key";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final String PREFIX = "enc1:";
    private static final int IV_LENGTH = 12;
    private static final int GCM_TAG_BITS = 128;

    private CryptoHelper() {
    }

    public static String encrypt(String plain) {
        if (plain == null || plain.isEmpty()) return "";
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey());
            byte[] iv = cipher.getIV();
            byte[] encrypted = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));

            byte[] combined = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(encrypted, 0, combined, iv.length, encrypted.length);

            return PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP);
        } catch (Exception e) {
            // Never store the password in plaintext: a silent fallback would leave a readable
            // secret in the database while the UI claims it is encrypted.
            Logger.error("CryptoHelper encrypt failed: " + e.getMessage());
            throw new IllegalStateException("could not encrypt value", e);
        }
    }

    public static String decrypt(String stored) {
        if (stored == null || stored.isEmpty()) return "";
        if (!stored.startsWith(PREFIX)) {
            // Plaintext left by an older version is returned untouched so existing installs keep
            // working; it is re-encrypted on the next save.
            return stored;
        }
        try {
            byte[] combined = Base64.decode(stored.substring(PREFIX.length()), Base64.NO_WRAP);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(),
                    new GCMParameterSpec(GCM_TAG_BITS, combined, 0, IV_LENGTH));
            return new String(cipher.doFinal(combined, IV_LENGTH, combined.length - IV_LENGTH),
                    StandardCharsets.UTF_8);
        } catch (Exception e) {
            // A wrong key (device transfer without the keystore) or corrupted data: the value is
            // unreadable, so an empty string is the only honest answer.
            Logger.error("CryptoHelper decrypt failed: " + e.getMessage());
            return "";
        }
    }

    private static SecretKey getOrCreateKey() throws Exception {
        KeyStore keyStore = KeyStore.getInstance(ANDROID_KEYSTORE);
        keyStore.load(null);

        KeyStore.Entry entry = keyStore.getEntry(KEY_ALIAS, null);
        if (entry instanceof KeyStore.SecretKeyEntry) {
            return ((KeyStore.SecretKeyEntry) entry).getSecretKey();
        }

        KeyGenerator generator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE);
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
        return generator.generateKey();
    }
}
