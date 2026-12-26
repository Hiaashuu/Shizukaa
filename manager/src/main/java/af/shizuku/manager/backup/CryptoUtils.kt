package af.shizuku.manager.backup

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object CryptoUtils {

    private const val KEY_ALIAS_AUTH = "ShizukuPlusBackupKey_v2"
    private const val KEY_ALIAS_NO_AUTH = "ShizukuPlusBackupKey_no_auth"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "${KeyProperties.KEY_ALGORITHM_AES}/${KeyProperties.BLOCK_MODE_GCM}/${KeyProperties.ENCRYPTION_PADDING_NONE}"

    private fun keyAlias(userAuthRequired: Boolean) = if (userAuthRequired) KEY_ALIAS_AUTH else KEY_ALIAS_NO_AUTH

    fun getOrCreateSecretKey(userAuthRequired: Boolean): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE)
        keyStore.load(null)

        val alias = keyAlias(userAuthRequired)

        try {
            if (keyStore.containsAlias(alias)) {
                val key = keyStore.getKey(alias, null) as? SecretKey
                if (key != null) return key
            }
        } catch (_: Exception) {
            try {
                keyStore.deleteEntry(alias)
            } catch (_: Exception) {
            }
        }

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val builder =
            KeyGenParameterSpec
                .Builder(
                    alias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)

        if (userAuthRequired) {
            builder.setUserAuthenticationRequired(true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {

                builder.setUserAuthenticationParameters(
                    0,
                    KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL,
                )
            }

        }

        keyGenerator.init(builder.build())
        return keyGenerator.generateKey()
    }

    private fun deleteKey(userAuthRequired: Boolean) {
        try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE)
            keyStore.load(null)
            keyStore.deleteEntry(keyAlias(userAuthRequired))
        } catch (_: Exception) {
        }
    }

    fun getCipherForEncryption(userAuthRequired: Boolean): Cipher {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        try {
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey(userAuthRequired))
        } catch (_: KeyPermanentlyInvalidatedException) {

            deleteKey(userAuthRequired)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey(userAuthRequired))
        }
        return cipher
    }

    private fun keyExists(userAuthRequired: Boolean): Boolean =
        try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE)
            keyStore.load(null)
            keyStore.containsAlias(keyAlias(userAuthRequired))
        } catch (_: Exception) {
            false
        }

    fun getCipherForDecryption(
        iv: ByteArray,
        userAuthRequired: Boolean,
    ): Cipher {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val spec = GCMParameterSpec(128, iv)

        if (!keyExists(userAuthRequired)) {
            throw BackupKeyUnavailableException()
        }

        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(userAuthRequired), spec)
        return cipher
    }
}

class BackupKeyUnavailableException :
    java.security.GeneralSecurityException(
        "The encryption key for this backup no longer exists on this device. Settings backups are " +
            "encrypted with a hardware-backed key that is destroyed when Shizukaa is uninstalled or its " +
            "data is cleared, so a backup can only be restored by the installation that created it.",
    )
