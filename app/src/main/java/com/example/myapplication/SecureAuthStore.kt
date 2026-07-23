package com.example.myapplication

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Stores server Basic-auth credentials in EncryptedSharedPreferences (AES-256).
 * If the device keystore is unavailable, falls back to plain SharedPreferences so
 * auth never hard-fails the app. Exposes reactive flows so the UI updates live.
 */
class SecureAuthStore(context: Context) {

    private val prefs: SharedPreferences = runCatching {
        val key = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "secure_auth",
            key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }.getOrElse {
        context.getSharedPreferences("secure_auth_plain", Context.MODE_PRIVATE)
    }

    private val _user = MutableStateFlow(prefs.getString(K_USER, "") ?: "")
    private val _pass = MutableStateFlow(prefs.getString(K_PASS, "") ?: "")
    val user: StateFlow<String> = _user.asStateFlow()
    val pass: StateFlow<String> = _pass.asStateFlow()

    fun save(user: String, pass: String) {
        prefs.edit().putString(K_USER, user).putString(K_PASS, pass).apply()
        _user.value = user
        _pass.value = pass
    }

    fun hasCredentials(): Boolean = _user.value.isNotEmpty() || _pass.value.isNotEmpty()

    companion object {
        private const val K_USER = "auth_user"
        private const val K_PASS = "auth_pass"
    }
}
