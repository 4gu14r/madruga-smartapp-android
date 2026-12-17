package com.madruga.smartapp.data

import android.content.Context
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.madruga.smartapp.BuildConfig
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class TerminalSettings(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    fun apiBaseUrl(): String = preferences.getString(KEY_API_BASE_URL, "").orEmpty()

    fun isConfigured(): Boolean =
        apiBaseUrl().isNotBlank() && !accessToken().isNullOrBlank()

    fun accessToken(): String? {
        val encryptedToken = preferences.getString(KEY_TOKEN_CIPHERTEXT, null) ?: return null
        val initializationVector = preferences.getString(KEY_TOKEN_IV, null) ?: return null

        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                getOrCreateKey(),
                GCMParameterSpec(TAG_LENGTH_BITS, Base64.decode(initializationVector, Base64.NO_WRAP))
            )
            val plainText = cipher.doFinal(Base64.decode(encryptedToken, Base64.NO_WRAP))
            String(plainText, Charsets.UTF_8)
        }.getOrNull()
    }

    fun saveApiBaseUrl(value: String) {
        val normalized = value.trim().trimEnd('/')
        val parsed = Uri.parse(normalized)
        val validScheme = parsed.scheme == "https" ||
            (BuildConfig.DEBUG && parsed.scheme == "http")

        require(parsed.host?.isNotBlank() == true && validScheme) {
            "Informe um endereço HTTPS válido. HTTP é permitido somente na versão de desenvolvimento."
        }

        preferences.edit()
            .putString(KEY_API_BASE_URL, normalized)
            .apply()
    }

    fun saveAccessToken(value: String) {
        val token = value.trim()
        require(token.isNotBlank()) { "Informe o token de acesso da API." }

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())

        val encryptedToken = Base64.encodeToString(
            cipher.doFinal(token.toByteArray(Charsets.UTF_8)),
            Base64.NO_WRAP
        )
        val initializationVector = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)

        preferences.edit()
            .putString(KEY_TOKEN_CIPHERTEXT, encryptedToken)
            .putString(KEY_TOKEN_IV, initializationVector)
            .apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply {
            load(null)
        }

        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )

        keyGenerator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )

        return keyGenerator.generateKey()
    }

    private companion object {
        const val PREFERENCES_NAME = "madruga_terminal_settings"
        const val KEY_API_BASE_URL = "api_base_url"
        const val KEY_TOKEN_CIPHERTEXT = "api_token_ciphertext"
        const val KEY_TOKEN_IV = "api_token_iv"
        const val KEY_ALIAS = "madruga_smartapp_api_token"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_LENGTH_BITS = 128
    }
}
