package dev.teletv

import android.content.Context
import android.os.Build
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed interface AuthStep {
    data object Loading : AuthStep
    data object NeedApiKeys : AuthStep
    data object Phone : AuthStep
    data object Code : AuthStep
    data object Password : AuthStep
    data object Ready : AuthStep
    data class Unsupported(val state: String) : AuthStep
}

data class ChatItem(val id: Long, val title: String)

data class VideoEntry(
    val messageId: Long,
    val title: String,
    val durationSec: Int,
    val sizeBytes: Long,
    val date: Int,
    val fileId: Int,
)

class TdException(val code: Int, message: String) : Exception(message)

/** Тонкая обёртка над TDLib: вход в аккаунт, чаты, поиск видео и загрузка файлов. */
class Td(private val context: Context, private val secrets: Secrets) {

    @Volatile
    private var client: Client? = null

    private val _auth = MutableStateFlow<AuthStep>(AuthStep.Loading)
    val auth: StateFlow<AuthStep> = _auth

    val errors = MutableSharedFlow<String>(extraBufferCapacity = 8)

    private val _authStatus = MutableStateFlow<String?>(null)
    val authStatus: StateFlow<String?> = _authStatus

    // TDLib допускает только один активный запрос авторизации одновременно.
    private val authRequestLock = Any()
    private var pendingAuthStep: AuthStep? = null

    fun needKeys() {
        _auth.value = AuthStep.NeedApiKeys
    }

    fun start() {
        if (client != null) return
        _auth.value = AuthStep.Loading
        Client.execute(TdApi.SetLogVerbosityLevel(1))
        client = Client.create(Client.ResultHandler { onUpdate(it) }, null, null)
    }

    // ---------- обновления и состояние входа ----------

    private fun onUpdate(o: TdApi.Object) {
        if (o is TdApi.UpdateAuthorizationState) handleAuth(o.authorizationState)
    }

    private fun clearPendingAuth(step: AuthStep) {
        synchronized(authRequestLock) {
            if (pendingAuthStep == step) pendingAuthStep = null
        }
    }

    private fun setAuthStep(step: AuthStep) {
        synchronized(authRequestLock) {
            if (pendingAuthStep != null && pendingAuthStep != step) pendingAuthStep = null
        }
        _authStatus.value = null
        _auth.value = step
    }

    private fun isSameAuthStep(state: TdApi.AuthorizationState, step: AuthStep): Boolean = when (step) {
        AuthStep.Phone -> state is TdApi.AuthorizationStateWaitPhoneNumber
        AuthStep.Code -> state is TdApi.AuthorizationStateWaitCode
        AuthStep.Password -> state is TdApi.AuthorizationStateWaitPassword
        else -> false
    }

    private fun sendAuth(step: AuthStep, function: TdApi.Function<*>) {
        val c = client ?: return
        synchronized(authRequestLock) {
            if (_auth.value != step || pendingAuthStep != null) return
            pendingAuthStep = step
        }
        _authStatus.value = "Отправляю запрос в Telegram…"

        c.send(function) { result ->
            when (result) {
                is TdApi.Error -> {
                    clearPendingAuth(step)
                    _authStatus.value = null
                    errors.tryEmit("${result.message} (${result.code})")
                }
                is TdApi.Ok -> {
                    // AuthorizationState is normally delivered as an update. Query it as a
                    // fallback too, so the UI cannot silently remain on an obsolete login step.
                    _authStatus.value = "Запрос принят. Проверяю состояние входа…"
                    c.send(TdApi.GetAuthorizationState()) { state ->
                        if (state is TdApi.AuthorizationState) {
                            if (isSameAuthStep(state, step)) {
                                clearPendingAuth(step)
                                _authStatus.value = "Telegram пока оставил прежний этап входа. Проверь номер и подключение к сети, затем попробуй ещё раз."
                            } else {
                                handleAuth(state)
                            }
                        } else if (state is TdApi.Error) {
                            clearPendingAuth(step)
                            _authStatus.value = null
                            errors.tryEmit("Не удалось проверить состояние входа: ${state.message} (${state.code})")
                        }
                    }
                }
                else -> {
                    clearPendingAuth(step)
                    _authStatus.value = null
                    errors.tryEmit("Неожиданный ответ Telegram: ${result.javaClass.simpleName}")
                }
            }
        }
    }

    private fun handleAuth(s: TdApi.AuthorizationState) {
        when (s) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> {
                val p = TdApi.SetTdlibParameters().apply {
                    useTestDc = false
                    databaseDirectory = File(context.filesDir, "tdlib").absolutePath
                    filesDirectory = File(context.getExternalFilesDir(null) ?: context.cacheDir, "td_files").absolutePath
                    databaseEncryptionKey = secrets.dbKey()
                    useFileDatabase = true
                    useChatInfoDatabase = true
                    useMessageDatabase = true
                    useSecretChats = false
                    apiId = secrets.apiId
                    apiHash = secrets.apiHash
                    systemLanguageCode = Locale.getDefault().language
                    deviceModel = "Android TV"
                    systemVersion = Build.VERSION.RELEASE
                    applicationVersion = "0.1.0"
                }
                send(p)
            }
            is TdApi.AuthorizationStateWaitPhoneNumber -> setAuthStep(AuthStep.Phone)
            is TdApi.AuthorizationStateWaitCode -> setAuthStep(AuthStep.Code)
            is TdApi.AuthorizationStateWaitPassword -> setAuthStep(AuthStep.Password)
            is TdApi.AuthorizationStateReady -> setAuthStep(AuthStep.Ready)
            is TdApi.AuthorizationStateLoggingOut,
            is TdApi.AuthorizationStateClosing -> setAuthStep(AuthStep.Loading)
            is TdApi.AuthorizationStateClosed -> {
                client = null
                if (secrets.apiId == 0) _auth.value = AuthStep.NeedApiKeys else start()
            }
            else -> setAuthStep(AuthStep.Unsupported(s.javaClass.simpleName))
        }
    }

    // ---------- запросы ----------

    fun send(f: TdApi.Function<*>, onOk: ((TdApi.Object) -> Unit)? = null) {
        val c = client ?: return
        c.send(f) { r ->
            if (r is TdApi.Error) errors.tryEmit("${r.message} (${r.code})") else onOk?.invoke(r)
        }
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun <T : TdApi.Object> request(f: TdApi.Function<T>): T =
        suspendCancellableCoroutine { cont ->
            val c = client
            if (c == null) {
                cont.resumeWithException(IllegalStateException("TDLib не запущен"))
                return@suspendCancellableCoroutine
            }
            c.send(f) { r ->
                if (r is TdApi.Error) cont.resumeWithException(TdException(r.code, r.message))
                else cont.resume(r as T)
            }
        }

    /** Блокирующий вариант для потока загрузки плеера. */
    @Suppress("UNCHECKED_CAST")
    fun <T : TdApi.Object> requestBlocking(f: TdApi.Function<T>, timeoutMs: Long = 30_000): T {
        val c = client ?: throw IOException("TDLib не запущен")
        val latch = CountDownLatch(1)
        var result: TdApi.Object? = null
        c.send(f) { r -> result = r; latch.countDown() }
        if (!latch.await(timeoutMs, TimeUnit.MILLISECONDS)) throw IOException("TDLib: таймаут")
        val r = result
        if (r is TdApi.Error) throw IOException("TDLib ${r.code}: ${r.message}")
        return r as T
    }

    // ---------- вход ----------

    fun submitPhone(phone: String) = sendAuth(
        AuthStep.Phone,
        TdApi.SetAuthenticationPhoneNumber(phone.trim(), null)
    )
    fun submitCode(code: String) = sendAuth(AuthStep.Code, TdApi.CheckAuthenticationCode(code.trim()))
    fun submitPassword(password: String) = sendAuth(AuthStep.Password, TdApi.CheckAuthenticationPassword(password))
    fun logout() = send(TdApi.LogOut())

    /** Сменить API-ключи: закрываем клиент, после закрытия показываем ввод ключей. */
    fun resetKeys() {
        secrets.clearApi()
        send(TdApi.Close())
    }

    // ---------- чаты и видео ----------

    suspend fun loadChats(): List<ChatItem> {
        try {
            request(TdApi.LoadChats(TdApi.ChatListMain(), 100))
        } catch (e: TdException) {
            if (e.code != 404) throw e // 404 значит «всё уже загружено»
        }
        val me = request(TdApi.GetMe()).id
        val ids = request(TdApi.GetChats(TdApi.ChatListMain(), 100)).chatIds
        return coroutineScope {
            ids.map { id ->
                async {
                    val chat = request(TdApi.GetChat(id))
                    val type = chat.type
                    val title = if (type is TdApi.ChatTypePrivate && type.userId == me) "Избранное" else chat.title
                    ChatItem(chat.id, title)
                }
            }.awaitAll()
        }
    }

    suspend fun loadVideos(chat: Long): List<VideoEntry> = coroutineScope {
        val filters = listOf<TdApi.SearchMessagesFilter>(
            TdApi.SearchMessagesFilterVideo(),
            TdApi.SearchMessagesFilterDocument()
        )
        filters.map { flt ->
            async {
                val found = request(TdApi.SearchChatMessages().apply {
                    chatId = chat
                    query = ""
                    fromMessageId = 0
                    offset = 0
                    limit = 100
                    filter = flt
                })
                found.messages.mapNotNull { toEntry(it) }
            }
        }.awaitAll().flatten().sortedByDescending { it.date }
    }

    private fun toEntry(m: TdApi.Message): VideoEntry? {
        return when (val c = m.content) {
            is TdApi.MessageVideo -> {
                val v = c.video
                VideoEntry(
                    m.id,
                    v.fileName.ifBlank { c.caption.text }.ifBlank { "Видео" },
                    v.duration,
                    maxOf(v.video.size, v.video.expectedSize),
                    m.date,
                    v.video.id
                )
            }
            is TdApi.MessageDocument -> {
                val d = c.document
                val looksLikeVideo = d.mimeType.startsWith("video/") ||
                    d.fileName.lowercase().let { n ->
                        listOf(".mkv", ".mp4", ".avi", ".mov", ".webm", ".ts").any { n.endsWith(it) }
                    }
                if (!looksLikeVideo) null
                else VideoEntry(
                    m.id,
                    d.fileName.ifBlank { c.caption.text }.ifBlank { "Файл" },
                    0,
                    maxOf(d.document.size, d.document.expectedSize),
                    m.date,
                    d.document.id
                )
            }
            else -> null
        }
    }

    /** Остановить загрузку и убрать кэш файла, чтобы не забивать диск приставки. */
    fun discard(fileId: Int) {
        send(TdApi.CancelDownloadFile(fileId, false))
        send(TdApi.DeleteFile(fileId))
    }
}
