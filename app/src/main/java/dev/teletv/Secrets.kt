package dev.teletv

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.security.SecureRandom

/** API-ключи и ключ шифрования базы TDLib лежат в зашифрованном хранилище Android Keystore. */
class Secrets(context: Context) {
    private val prefs: SharedPreferences = EncryptedSharedPreferences.create(
        context.applicationContext,
        "secrets",
        MasterKey.Builder(context.applicationContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    var apiId: Int
        get() = prefs.getInt("api_id", 0)
        set(value) { prefs.edit().putInt("api_id", value).apply() }

    var apiHash: String
        get() = prefs.getString("api_hash", "") ?: ""
        set(value) { prefs.edit().putString("api_hash", value).apply() }

    fun clearApi() {
        prefs.edit().remove("api_id").remove("api_hash").apply()
    }

    /** Случайный ключ шифрования локальной базы TDLib, создаётся один раз. */
    fun dbKey(): ByteArray {
        val saved = prefs.getString("db_key", null)
        if (saved != null) return Base64.decode(saved, Base64.NO_WRAP)
        val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
        prefs.edit().putString("db_key", Base64.encodeToString(key, Base64.NO_WRAP)).apply()
        return key
    }
}
