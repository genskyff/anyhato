package dev.binwalker.anyhato.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dev.binwalker.anyhato.R
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable private class EncryptedSettings(val iv: String, val ciphertext: String)

internal class SettingsCipher(private val alias: String = "anyhato.settings") {
    private val keys by lazy { KeyStore.getInstance("AndroidKeyStore").apply { load(null) } }

    private fun generateKey(): SecretKey {
        val spec =
            KeyGenParameterSpec.Builder(
                    alias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            .apply { init(spec) }
            .generateKey()
    }

    private fun <T> withKey(create: Boolean, action: (Cipher, SecretKey) -> T): T =
        try {
            // Replacing a lost key risks overwriting unreadable settings
            val key = keys.getKey(alias, null) as? SecretKey
            val usable = key ?: if (create) generateKey() else throw GeneralSecurityException()
            action(Cipher.getInstance("AES/GCM/NoPadding"), usable)
        } catch (_: GeneralSecurityException) {
            throw SettingsFailure(R.string.settings_locked)
        } catch (_: ProviderException) {
            throw SettingsFailure(R.string.settings_locked)
        } catch (_: IOException) {
            throw SettingsFailure(R.string.settings_locked)
        }

    fun encrypt(text: String, create: Boolean): String =
        withKey(create) { cipher, key ->
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val encoder = Base64.getEncoder()
            Json.encodeToString(
                EncryptedSettings(
                    encoder.encodeToString(cipher.iv),
                    encoder.encodeToString(cipher.doFinal(text.encodeToByteArray())),
                ),
            )
        }

    fun decrypt(text: String): String {
        val envelope = Json.decodeFromString<EncryptedSettings>(text)
        val decoder = Base64.getDecoder()
        val iv = decoder.decode(envelope.iv)
        val ciphertext = decoder.decode(envelope.ciphertext)
        require(iv.size == 12 && ciphertext.size >= 16)
        return withKey(false) { cipher, key ->
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            cipher.doFinal(ciphertext).decodeToString()
        }
    }
}
