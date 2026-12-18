package dev.teletv

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Аккаунт, сохранённый на устройстве. Пока имя пустое, вход в него не завершён. */
data class SavedAccount(
    val id: String,
    val name: String = "",
    val username: String = "",
    val avatarPath: String = "",
) {
    val isSignedIn: Boolean get() = name.isNotBlank()
}

/**
 * Реестр аккаунтов. У каждого аккаунта своя база TDLib, поэтому выход из аккаунта
 * не стирает сессию: пользователь возвращается к выбору аккаунта и входит в один клик.
 *
 * Аккаунт «main» хранится в прежних каталогах (tdlib, td_files). Это сохраняет сессию
 * при обновлении с 0.4.0: повторный вход не нужен.
 */
class AccountStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("accounts", Context.MODE_PRIVATE)
    private val lock = Any()

    private val _accounts = MutableStateFlow<List<SavedAccount>>(emptyList())
    val accounts: StateFlow<List<SavedAccount>> = _accounts

    private val _activeId = MutableStateFlow<String?>(null)
    val activeId: StateFlow<String?> = _activeId

    init {
        load()
    }

    private fun load() = synchronized(lock) {
        val list = ArrayList<SavedAccount>()
        runCatching {
            val array = JSONArray(prefs.getString("list", "[]") ?: "[]")
            for (index in 0 until array.length()) {
                val item = array.getJSONObject(index)
                list += SavedAccount(
                    id = item.getString("id"),
                    name = item.optString("name"),
                    username = item.optString("username"),
                    avatarPath = item.optString("avatar")
                )
            }
        }
        var active: String? = if (prefs.contains("active")) {
            prefs.getString("active", "")?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        if (list.isEmpty()) {
            // Первый запуск или обновление: единственный аккаунт живёт в прежних каталогах.
            list += SavedAccount(LEGACY_ID)
            active = LEGACY_ID
        } else if (!prefs.contains("active")) {
            active = list.firstOrNull { it.isSignedIn }?.id ?: list.first().id
        }
        _accounts.value = list
        _activeId.value = active?.takeIf { id -> list.any { it.id == id } }
        persist()
    }

    private fun persist() {
        val array = JSONArray()
        _accounts.value.forEach { account ->
            array.put(
                JSONObject()
                    .put("id", account.id)
                    .put("name", account.name)
                    .put("username", account.username)
                    .put("avatar", account.avatarPath)
            )
        }
        prefs.edit()
            .putString("list", array.toString())
            .putString("active", _activeId.value ?: "")
            .apply()
    }

    fun get(id: String): SavedAccount? = _accounts.value.firstOrNull { it.id == id }

    fun setActive(id: String?) = synchronized(lock) {
        _activeId.value = id?.takeIf { value -> _accounts.value.any { it.id == value } }
        persist()
    }

    /** Создаёт пустой аккаунт для добавления нового входа и делает его активным. */
    fun create(): SavedAccount = synchronized(lock) {
        val account = SavedAccount(UUID.randomUUID().toString().take(8))
        _accounts.value = _accounts.value + account
        _activeId.value = account.id
        persist()
        account
    }

    fun update(id: String, name: String, username: String, avatarPath: String) = synchronized(lock) {
        _accounts.value = _accounts.value.map {
            if (it.id == id) it.copy(
                name = name.ifBlank { it.name },
                username = username,
                avatarPath = avatarPath.ifBlank { it.avatarPath }
            ) else it
        }
        persist()
    }

    /** Удаляет аккаунт из реестра и стирает его файлы с устройства. */
    fun remove(id: String) = synchronized(lock) {
        runCatching { databaseDir(id).deleteRecursively() }
        runCatching { filesDir(id).deleteRecursively() }
        _accounts.value = _accounts.value.filterNot { it.id == id }
        if (_activeId.value == id) _activeId.value = null
        persist()
    }

    fun databaseDir(id: String): File =
        File(appContext.filesDir, if (id == LEGACY_ID) "tdlib" else "tdlib_$id")

    fun filesDir(id: String): File =
        File(
            appContext.getExternalFilesDir(null) ?: appContext.cacheDir,
            if (id == LEGACY_ID) "td_files" else "td_files_$id"
        )

    companion object {
        const val LEGACY_ID = "main"
    }
}
