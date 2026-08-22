package com.xinchen.personallibrary.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class ApiKeyStore(context: Context) {
    private val preferences = context.getSharedPreferences("secure_connections", Context.MODE_PRIVATE)
    private val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    fun saveWeReadKey(value: String) {
        require(value.startsWith("wrk-") && value.length > 8) { "API Key 格式应为 wrk-xxxxxxxx" }
        saveEncrypted(KEY_VALUE, KEY_IV, value.trim())
    }

    fun saveAiWorkerToken(value: String) {
        require(value.length >= 24) { "AI Worker 访问令牌至少需24个字符" }
        saveEncrypted(AI_TOKEN_VALUE, AI_TOKEN_IV, value.trim())
    }

    fun getAiWorkerToken(): String? = getEncrypted(AI_TOKEN_VALUE, AI_TOKEN_IV)

    private fun saveEncrypted(valueKey: String, ivKey: String, value: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, getOrCreateKey()) }
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        preferences.edit().putString(valueKey, Base64.encodeToString(encrypted, Base64.NO_WRAP)).putString(ivKey, Base64.encodeToString(cipher.iv, Base64.NO_WRAP)).apply()
    }

    fun getWeReadKey(): String? = getEncrypted(KEY_VALUE, KEY_IV)

    private fun getEncrypted(valueKey: String, ivKey: String): String? {
        val encrypted = preferences.getString(valueKey, null) ?: return null
        val iv = preferences.getString(ivKey, null) ?: return null
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP))) }
            String(cipher.doFinal(Base64.decode(encrypted, Base64.NO_WRAP)), Charsets.UTF_8)
        }.getOrNull()
    }

    fun clear() { preferences.edit().remove(KEY_VALUE).remove(KEY_IV).apply() }

    private fun getOrCreateKey(): SecretKey {
        (keyStore.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }

    private companion object { const val ALIAS = "xinchen_weread_key"; const val TRANSFORMATION = "AES/GCM/NoPadding"; const val KEY_VALUE = "weread_key"; const val KEY_IV = "weread_iv"; const val AI_TOKEN_VALUE = "ai_worker_token"; const val AI_TOKEN_IV = "ai_worker_token_iv" }
}
