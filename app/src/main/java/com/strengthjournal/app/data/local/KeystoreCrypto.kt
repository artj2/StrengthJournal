package com.strengthjournal.app.data.local

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import android.security.keystore.UserNotAuthenticatedException
import android.util.Base64
import com.strengthjournal.app.util.AppLog
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.AEADBadTagException
import javax.crypto.BadPaddingException
import javax.crypto.Cipher
import javax.crypto.IllegalBlockSizeException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

sealed interface DecryptResult {
    data class Success(val plainText: String) : DecryptResult
    data object PermanentFailure : DecryptResult
    data object TransientFailure : DecryptResult
}

object KeystoreCrypto {
    private const val TAG = "KeystoreCrypto"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "strength_journal_garmin_api_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_LENGTH_BITS = 128

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        return generateKey(useStrongBox = true)
    }

    private fun generateKey(useStrongBox: Boolean): SecretKey {
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val builder = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUnlockedDeviceRequired(true)

        if (useStrongBox) {
            builder.setIsStrongBoxBacked(true)
        }

        return try {
            keyGenerator.init(builder.build())
            keyGenerator.generateKey()
        } catch (e: StrongBoxUnavailableException) {
            if (useStrongBox) {
                AppLog.d(TAG, "StrongBox unavailable; falling back to TEE Keystore")
                generateKey(useStrongBox = false)
            } else {
                throw e
            }
        } catch (e: ProviderException) {
            if (useStrongBox) {
                AppLog.d(TAG, "StrongBox key generation failed; falling back to TEE Keystore")
                generateKey(useStrongBox = false)
            } else {
                throw e
            }
        }
    }

    fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val cipherText = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
        val ivEncoded = Base64.encodeToString(iv, Base64.NO_WRAP)
        val dataEncoded = Base64.encodeToString(cipherText, Base64.NO_WRAP)
        return "$ivEncoded:$dataEncoded"
    }

    fun decrypt(encoded: String): String? {
        return when (val result = decryptWithStatus(encoded)) {
            is DecryptResult.Success -> result.plainText
            DecryptResult.PermanentFailure,
            DecryptResult.TransientFailure -> null
        }
    }

    fun decryptWithStatus(encoded: String): DecryptResult {
        val parts = encoded.split(":")
        if (parts.size != 2) return DecryptResult.PermanentFailure

        val iv: ByteArray
        val data: ByteArray
        try {
            iv = Base64.decode(parts[0], Base64.NO_WRAP)
            data = Base64.decode(parts[1], Base64.NO_WRAP)
        } catch (_: IllegalArgumentException) {
            return DecryptResult.PermanentFailure
        }

        if (iv.isEmpty() || data.isEmpty()) return DecryptResult.PermanentFailure

        return try {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val existingKey = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
                ?: return DecryptResult.PermanentFailure

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                existingKey,
                GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
            )
            val plain = String(cipher.doFinal(data), StandardCharsets.UTF_8)
            if (plain.isBlank()) {
                DecryptResult.PermanentFailure
            } else {
                DecryptResult.Success(plain)
            }
        } catch (_: KeyPermanentlyInvalidatedException) {
            DecryptResult.PermanentFailure
        } catch (_: AEADBadTagException) {
            DecryptResult.PermanentFailure
        } catch (_: BadPaddingException) {
            DecryptResult.PermanentFailure
        } catch (_: IllegalBlockSizeException) {
            DecryptResult.PermanentFailure
        } catch (_: UserNotAuthenticatedException) {
            DecryptResult.TransientFailure
        } catch (e: Exception) {
            AppLog.w(TAG, "Keystore decryption failed: ${e::class.java.simpleName}")
            DecryptResult.TransientFailure
        }
    }
}
