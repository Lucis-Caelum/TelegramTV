package dev.teletv

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed interface AuthStep {
    data object Loading : AuthStep
    data object NeedApiKeys : AuthStep
    data object ChooseAccount : AuthStep
    data object Phone : AuthStep
    data object Code : AuthStep
    data object Password : AuthStep
    data class Qr(val link: String) : AuthStep
    data object Ready : AuthStep
    data class Unsupported(val state: String) : AuthStep
}

/** Служебный идентификатор «папки» для архива Telegram. */
const val ARCHIVE_FOLDER_ID = -1

data class ChatFolderItem(val id: Int?, val title: String)

data class ChatItem(
    val id: Long,
    val title: String,
    val subtitle: String = "",
    val unreadCount: Int = 0,
    val avatarFileId: Int = 0,
    val lastMessageDate: Int = 0,
    val isPrivate: Boolean = false,
    val isChannel: Boolean = false,
    val canSendMessages: Boolean = true,
    val positionOrder: Long = 0L,
    val isPinned: Boolean = false,
)

data class DownloadedFileItem(
    val fileId: Int,
    val name: String,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val localPath: String = "",
    val isComplete: Boolean = false,
    val isDownloading: Boolean = false,
    val isStreaming: Boolean = false,
    val speedBytesPerSecond: Long = 0L,
)

enum class PostKind { VIDEO, PHOTO, TEXT, AUDIO, STICKER, FILE, OTHER }

data class VideoVariant(
    val fileId: Int,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val codec: String = "",
)

data class PostItem(
    val chatId: Long,
    val messageId: Long,
    val title: String,
    val text: String,
    val date: Int,
    val kind: PostKind,
    val durationSec: Int = 0,
    val sizeBytes: Long = 0,
    val mediaFileId: Int = 0,
    val previewFileId: Int = 0,
    val variants: List<VideoVariant> = emptyList(),
    val fileName: String = "",
)

data class DeletedMessages(val chatId: Long, val ids: Set<Long>)
data class StorageInfo(val totalBytes: Long, val availableBytes: Long)

data class AccountInfo(
    val name: String,
    val username: String = "",
    val avatarFileId: Int = 0,
)

/** Всё, что Telegram знает о собственном профиле пользователя. */
data class ProfileInfo(
    val id: Long = 0L,
    val name: String = "",
    val usernames: List<String> = emptyList(),
    val phone: String = "",
    val bio: String = "",
    val birthdate: String = "",
    val isPremium: Boolean = false,
    val isVerified: Boolean = false,
    val languageCode: String = "",
    val avatarFileId: Int = 0,
)

class TdException(val code: Int, message: String) : Exception(message)

/** Читает публичное поле объекта TDLib. Нужен для полей, которые отличаются между версиями библиотеки. */
private fun Any?.field(name: String): Any? {
    if (this == null) return null
    return try {
        javaClass.getField(name).get(this)
    } catch (_: Throwable) {
        null
    }
}

/** TDLib data layer. The UI requests only the currently visible chat or message page. */
class Td(
    private val context: Context,
    private val secrets: Secrets,
    private val accounts: AccountStore
) {

    @Volatile
    private var client: Client? = null
    private val clientLifecycleLock = Any()
    private var clientCreating = false
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _auth = MutableStateFlow<AuthStep>(AuthStep.Loading)
    val auth: StateFlow<AuthStep> = _auth

    val accountList: StateFlow<List<SavedAccount>> get() = accounts.accounts
    val activeAccountId: StateFlow<String?> get() = accounts.activeId

    val errors = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messageUpdates = MutableSharedFlow<TdApi.Message>(extraBufferCapacity = 128)
    val deletedMessages = MutableSharedFlow<DeletedMessages>(extraBufferCapacity = 32)
    val chatPositionsChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 16)

    private val _authStatus = MutableStateFlow<String?>(null)
    val authStatus: StateFlow<String?> = _authStatus

    private val _folders = MutableStateFlow<List<ChatFolderItem>>(emptyList())
    val folders: StateFlow<List<ChatFolderItem>> = _folders

    private val _filePaths = MutableStateFlow<Map<Int, String>>(emptyMap())
    val filePaths: StateFlow<Map<Int, String>> = _filePaths
    private val _downloads = MutableStateFlow<Map<Int, DownloadedFileItem>>(emptyMap())
    val downloads: StateFlow<Map<Int, DownloadedFileItem>> = _downloads
    private val trackedDownloadNames = ConcurrentHashMap<Int, String>()
    private val explicitDownloadIds = ConcurrentHashMap.newKeySet<Int>()
    private val streamingFileIds = ConcurrentHashMap.newKeySet<Int>()
    private val lastDownloadSamples = ConcurrentHashMap<Int, Pair<Long, Long>>()
    private val streamReadBytes = ConcurrentHashMap<Int, Long>()
    private val requestedPreviewIds = ConcurrentHashMap.newKeySet<Int>()
    @Volatile private var currentUserId: Long = 0L

    /**
     * Локальная копия списка чатов, собранная из обновлений TDLib.
     * getChats возвращает не больше сотни чатов за вызов, поэтому полные списки строятся отсюда.
     */
    private val chatCache = ConcurrentHashMap<Long, TdApi.Chat>()
    private val supergroups = ConcurrentHashMap<Long, TdApi.Supergroup>()

    private val authRequestLock = Any()
    private var pendingAuthStep: AuthStep? = null

    /** Номер, который нужно отправить сразу после перезапуска входа (если QR-режим не принял номер). */
    @Volatile private var pendingPhone: String? = null
    @Volatile private var qrRequested = false

    /** Аккаунт, сессию которого нужно завершить на сервере перед удалением. */
    @Volatile private var pendingLogoutId: String? = null

    /** Аккаунт, чьи файлы нужно стереть после закрытия клиента. */
    @Volatile private var pendingRemoveId: String? = null

    fun needKeys() {
        _auth.value = AuthStep.NeedApiKeys
    }

    fun start() {
        synchronized(clientLifecycleLock) {
            if (client != null || clientCreating) return
            if (accounts.activeId.value == null) {
                _auth.value = AuthStep.ChooseAccount
                return
            }
            clientCreating = true
            _auth.value = AuthStep.Loading
            try {
                Client.execute(TdApi.SetLogVerbosityLevel(1))
                client = Client.create(Client.ResultHandler { onUpdate(it) }, null, null)
            } catch (error: Exception) {
                _auth.value = AuthStep.NeedApiKeys
                errors.tryEmit("Не удалось запустить TDLib: ${error.message ?: error.javaClass.simpleName}")
            } finally {
                clientCreating = false
            }
        }
    }

    // -----------------------------------------------------------------------
    // Аккаунты: переключение, выход без удаления, добавление, удаление с устройства
    // -----------------------------------------------------------------------

    /** Закрывает текущий клиент (если он есть) и запускает клиент для активного аккаунта. */
    private fun restartClient() {
        val current = client
        if (current == null) {
            start()
        } else {
            _auth.value = AuthStep.Loading
            current.send(TdApi.Close()) { }
        }
    }

    fun switchTo(id: String) {
        if (accounts.get(id) == null) return
        pendingPhone = null
        accounts.setActive(id)
        restartClient()
    }

    /** «Выйти»: сессия и база остаются на устройстве, пользователь возвращается к выбору аккаунта. */
    fun leaveAccount() {
        pendingPhone = null
        val id = accounts.activeId.value
        if (id != null && accounts.get(id)?.isSignedIn != true) {
            // Незавершённый вход не сохраняем.
            pendingRemoveId = id
        }
        accounts.setActive(null)
        restartClient()
    }

    fun addAccount() {
        pendingPhone = null
        accounts.create()
        restartClient()
    }

    /** Удаляет аккаунт с устройства: завершает сессию в Telegram и стирает локальные файлы. */
    fun removeAccount(id: String) {
        if (accounts.get(id) == null) return
        pendingPhone = null
        pendingLogoutId = id
        accounts.setActive(id)
        restartClient()
    }

    fun rememberActiveAccount(info: AccountInfo, avatarPath: String) {
        val id = accounts.activeId.value ?: return
        accounts.update(id, info.name, info.username, avatarPath)
    }

    private fun beginServerLogout(id: String) {
        pendingRemoveId = id
        pendingLogoutId = null
        _authStatus.value = "Удаляем аккаунт с устройства…"
        send(TdApi.LogOut())
        // Если сеть недоступна, не зависаем: закрываем клиент и всё равно стираем локальные файлы.
        mainHandler.postDelayed({
            if (pendingRemoveId == id && client != null) send(TdApi.Close())
        }, 10_000L)
    }

    private fun resetSessionState() {
        _folders.value = emptyList()
        _filePaths.value = emptyMap()
        _downloads.value = emptyMap()
        trackedDownloadNames.clear()
        explicitDownloadIds.clear()
        streamingFileIds.clear()
        lastDownloadSamples.clear()
        streamReadBytes.clear()
        requestedPreviewIds.clear()
        chatCache.clear()
        supergroups.clear()
        currentUserId = 0L
        qrRequested = false
    }

    // -----------------------------------------------------------------------
    // Обновления TDLib
    // -----------------------------------------------------------------------

    private fun onUpdate(update: TdApi.Object) {
        when (update) {
            is TdApi.UpdateAuthorizationState -> handleAuth(update.authorizationState)
            is TdApi.UpdateChatFolders -> {
                // Telegram sends folders in the user's chosen order; don't sort by internal ID.
                _folders.value = update.chatFolders.map {
                    ChatFolderItem(it.id, it.name?.text?.text?.takeIf(String::isNotBlank) ?: "Папка")
                }
            }
            is TdApi.UpdateNewChat -> {
                chatCache[update.chat.id] = update.chat
                chatPositionsChanged.tryEmit(Unit)
            }
            is TdApi.UpdateChatPosition -> {
                chatCache[update.chatId]?.let { applyPosition(it, update.position) }
                chatPositionsChanged.tryEmit(Unit)
            }
            is TdApi.UpdateChatLastMessage -> {
                chatCache[update.chatId]?.let {
                    it.lastMessage = update.lastMessage
                    it.positions = update.positions
                }
                chatPositionsChanged.tryEmit(Unit)
            }
            is TdApi.UpdateChatReadInbox -> {
                chatCache[update.chatId]?.let {
                    it.lastReadInboxMessageId = update.lastReadInboxMessageId
                    it.unreadCount = update.unreadCount
                }
                chatPositionsChanged.tryEmit(Unit)
            }
            is TdApi.UpdateChatTitle -> {
                chatCache[update.chatId]?.title = update.title
                chatPositionsChanged.tryEmit(Unit)
            }
            is TdApi.UpdateChatPhoto -> {
                chatCache[update.chatId]?.photo = update.photo
                chatPositionsChanged.tryEmit(Unit)
            }
            is TdApi.UpdateChatPermissions -> {
                chatCache[update.chatId]?.permissions = update.permissions
                chatPositionsChanged.tryEmit(Unit)
            }
            is TdApi.UpdateSupergroup -> {
                supergroups[update.supergroup.id] = update.supergroup
                chatPositionsChanged.tryEmit(Unit)
            }
            is TdApi.UpdateNewMessage -> messageUpdates.tryEmit(update.message)
            is TdApi.UpdateMessageContent -> Unit
            is TdApi.UpdateDeleteMessages -> deletedMessages.tryEmit(
                DeletedMessages(update.chatId, update.messageIds.toSet())
            )
            is TdApi.UpdateFile -> {
                val file = update.file
                val local = file.local
                if (local != null && local.isDownloadingCompleted && local.path.isNotBlank()) {
                    _filePaths.value = _filePaths.value + (file.id to local.path)
                    requestedPreviewIds.remove(file.id)
                }
                val trackedName = trackedDownloadNames[file.id]
                if (trackedName != null && local != null) {
                    val now = SystemClock.elapsedRealtime()
                    val currentBytes = local.downloadedSize
                    val previous = lastDownloadSamples.put(file.id, now to currentBytes)
                    val speed = if (previous != null && now > previous.first && currentBytes >= previous.second) {
                        ((currentBytes - previous.second) * 1000L / (now - previous.first)).coerceAtLeast(0L)
                    } else 0L
                    val visibleBytes = if (file.id in streamingFileIds && file.id !in explicitDownloadIds) {
                        streamReadBytes[file.id] ?: 0L
                    } else currentBytes
                    _downloads.value = _downloads.value + (file.id to DownloadedFileItem(
                        fileId = file.id,
                        name = trackedName,
                        downloadedBytes = visibleBytes,
                        totalBytes = maxOf(file.size, file.expectedSize),
                        localPath = local.path,
                        isComplete = local.isDownloadingCompleted && local.path.isNotBlank(),
                        isDownloading = local.isDownloadingActive,
                        isStreaming = file.id in streamingFileIds,
                        speedBytesPerSecond = speed
                    ))
                    if (local.isDownloadingCompleted) lastDownloadSamples.remove(file.id)
                }
            }
        }
    }

    private fun sameChatList(a: TdApi.ChatList?, b: TdApi.ChatList?): Boolean = when (a) {
        is TdApi.ChatListMain -> b is TdApi.ChatListMain
        is TdApi.ChatListArchive -> b is TdApi.ChatListArchive
        is TdApi.ChatListFolder -> b is TdApi.ChatListFolder && a.chatFolderId == b.chatFolderId
        else -> false
    }

    private fun applyPosition(chat: TdApi.Chat, position: TdApi.ChatPosition) {
        val others = chat.positions.filterNot { sameChatList(it.list, position.list) }
        chat.positions = (if (position.order != 0L) others + position else others).toTypedArray()
    }

    // -----------------------------------------------------------------------
    // Вход
    // -----------------------------------------------------------------------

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

    private fun handleAuth(state: TdApi.AuthorizationState) {
        // Удаление аккаунта: как только клиент поднялся, завершаем сессию (или просто закрываем, если входа не было).
        val logoutId = pendingLogoutId
        if (logoutId != null && logoutId == accounts.activeId.value) {
            when (state) {
                is TdApi.AuthorizationStateReady -> {
                    beginServerLogout(logoutId)
                    return
                }
                is TdApi.AuthorizationStateWaitPhoneNumber,
                is TdApi.AuthorizationStateWaitCode,
                is TdApi.AuthorizationStateWaitPassword,
                is TdApi.AuthorizationStateWaitOtherDeviceConfirmation -> {
                    pendingRemoveId = logoutId
                    pendingLogoutId = null
                    send(TdApi.Close())
                    return
                }
                else -> Unit
            }
        }

        when (state) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> {
                val id = accounts.activeId.value ?: AccountStore.LEGACY_ID
                val parameters = TdApi.SetTdlibParameters().apply {
                    useTestDc = false
                    databaseDirectory = accounts.databaseDir(id).absolutePath
                    filesDirectory = accounts.filesDir(id).absolutePath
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
                    applicationVersion = BuildConfig.VERSION_NAME
                }
                send(parameters)
            }
            is TdApi.AuthorizationStateWaitPhoneNumber -> {
                setAuthStep(AuthStep.Phone)
                pendingPhone?.let { number ->
                    pendingPhone = null
                    qrRequested = true
                    submitPhone(number)
                }
            }
            is TdApi.AuthorizationStateWaitCode -> setAuthStep(AuthStep.Code)
            is TdApi.AuthorizationStateWaitPassword -> setAuthStep(AuthStep.Password)
            is TdApi.AuthorizationStateWaitOtherDeviceConfirmation -> setAuthStep(AuthStep.Qr(state.link))
            is TdApi.AuthorizationStateReady -> setAuthStep(AuthStep.Ready)
            is TdApi.AuthorizationStateLoggingOut,
            is TdApi.AuthorizationStateClosing -> {
                val status = _authStatus.value
                setAuthStep(AuthStep.Loading)
                if (pendingRemoveId != null) _authStatus.value = status ?: "Удаляем аккаунт с устройства…"
            }
            is TdApi.AuthorizationStateClosed -> {
                synchronized(clientLifecycleLock) { client = null }
                resetSessionState()
                pendingRemoveId?.let { id ->
                    pendingRemoveId = null
                    accounts.remove(id)
                }
                _authStatus.value = null
                if (secrets.apiId == 0) _auth.value = AuthStep.NeedApiKeys else start()
            }
            else -> setAuthStep(AuthStep.Unsupported(state.javaClass.simpleName))
        }
    }

    fun send(function: TdApi.Function<*>, onOk: ((TdApi.Object) -> Unit)? = null) {
        val c = client ?: return
        c.send(function) { result ->
            if (result is TdApi.Error) errors.tryEmit("${result.message} (${result.code})")
            else onOk?.invoke(result)
        }
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun <T : TdApi.Object> request(function: TdApi.Function<T>): T =
        suspendCancellableCoroutine { continuation ->
            val current = client
            if (current == null) {
                continuation.resumeWithException(IllegalStateException("TDLib не запущен"))
                return@suspendCancellableCoroutine
            }
            current.send(function) { result ->
                if (result is TdApi.Error) continuation.resumeWithException(TdException(result.code, result.message))
                else continuation.resume(result as T)
            }
        }

    @Suppress("UNCHECKED_CAST")
    fun <T : TdApi.Object> requestBlocking(function: TdApi.Function<T>, timeoutMs: Long = 30_000): T {
        val current = client ?: throw IOException("TDLib не запущен")
        val latch = CountDownLatch(1)
        var result: TdApi.Object? = null
        current.send(function) { value -> result = value; latch.countDown() }
        if (!latch.await(timeoutMs, TimeUnit.MILLISECONDS)) throw IOException("TDLib: таймаут")
        val value = result
        if (value is TdApi.Error) throw IOException("TDLib ${value.code}: ${value.message}")
        return value as T
    }

    /**
     * Отправляет номер телефона. Если сейчас показан QR-код, пробуем отправить номер прямо из этого состояния;
     * если TDLib его не принимает, перезапускаем вход и отправляем номер сразу после старта.
     */
    fun submitPhone(phone: String) {
        val number = phone.trim()
        if (_auth.value is AuthStep.Qr) {
            submitPhoneWhileQr(number)
        } else {
            sendAuth(AuthStep.Phone, TdApi.SetAuthenticationPhoneNumber(number, null))
        }
    }

    private fun submitPhoneWhileQr(number: String) {
        val c = client ?: return
        _authStatus.value = "Отправляю запрос в Telegram…"
        c.send(TdApi.SetAuthenticationPhoneNumber(number, null)) { result ->
            if (result is TdApi.Error) {
                if (result.message.contains("unexpected", ignoreCase = true)) {
                    pendingPhone = number
                    _authStatus.value = "Переключаюсь на вход по номеру…"
                    restartClient()
                } else {
                    _authStatus.value = null
                    errors.tryEmit("${result.message} (${result.code})")
                }
            }
        }
    }

    fun submitCode(code: String) = sendAuth(AuthStep.Code, TdApi.CheckAuthenticationCode(code.trim()))
    fun submitPassword(password: String) = sendAuth(AuthStep.Password, TdApi.CheckAuthenticationPassword(password))

    fun requestQrAuthentication() {
        qrRequested = true
        send(TdApi.RequestQrCodeAuthentication(longArrayOf()))
    }

    /** QR-код показывается сразу на экране входа, без отдельного нажатия. */
    fun ensureQrAuthentication() {
        if (_auth.value == AuthStep.Phone && !qrRequested) requestQrAuthentication()
    }

    fun resetKeys() {
        secrets.clearApi()
        send(TdApi.Close())
    }

    suspend fun getAccountInfo(): AccountInfo {
        val me = request(TdApi.GetMe())
        currentUserId = me.id
        val displayName = listOf(me.firstName, me.lastName).filter(String::isNotBlank).joinToString(" ")
            .ifBlank { me.usernames?.activeUsernames?.firstOrNull().orEmpty().ifBlank { "Telegram" } }
        return AccountInfo(
            name = displayName,
            username = me.usernames?.activeUsernames?.firstOrNull().orEmpty(),
            avatarFileId = me.profilePhoto?.small?.id ?: 0
        ).also { requestPreview(it.avatarFileId) }
    }

    /** Полный профиль: имя, юзернеймы, телефон, «О себе», день рождения и статусы. */
    suspend fun getProfile(): ProfileInfo {
        val me = request(TdApi.GetMe())
        val full = runCatching { request(TdApi.GetUserFullInfo(me.id)) }.getOrNull()
        val bioRaw = full.field("bio")
        val bio = when (bioRaw) {
            is TdApi.FormattedText -> bioRaw.text
            is String -> bioRaw
            else -> ""
        }
        val birth = full.field("birthdate")
        val birthText = if (birth != null) {
            tvBirthdate(
                (birth.field("day") as? Int) ?: 0,
                (birth.field("month") as? Int) ?: 0,
                (birth.field("year") as? Int) ?: 0
            )
        } else ""
        val verification = me.field("verificationStatus")
        val verified = (verification.field("isVerified") as? Boolean)
            ?: (me.field("isVerified") as? Boolean)
            ?: false
        val avatarId = me.profilePhoto?.big?.id ?: me.profilePhoto?.small?.id ?: 0
        requestPreview(avatarId)
        return ProfileInfo(
            id = me.id,
            name = listOf(me.firstName, me.lastName).filter(String::isNotBlank).joinToString(" "),
            usernames = me.usernames?.activeUsernames?.toList().orEmpty(),
            phone = me.phoneNumber.orEmpty(),
            bio = bio,
            birthdate = birthText,
            isPremium = (me.field("isPremium") as? Boolean) ?: false,
            isVerified = verified,
            languageCode = (me.field("languageCode") as? String).orEmpty(),
            avatarFileId = avatarId
        )
    }

    // -----------------------------------------------------------------------
    // Чаты
    // -----------------------------------------------------------------------

    private fun chatListFor(folder: ChatFolderItem?): TdApi.ChatList = when (folder?.id) {
        null -> TdApi.ChatListMain()
        ARCHIVE_FOLDER_ID -> TdApi.ChatListArchive()
        else -> TdApi.ChatListFolder(folder.id)
    }

    private fun channelCanPost(supergroupId: Long): Boolean =
        when (val status = supergroups[supergroupId]?.status) {
            is TdApi.ChatMemberStatusCreator -> true
            is TdApi.ChatMemberStatusAdministrator -> status.rights.canPostMessages
            else -> false
        }

    private fun toChatItem(chat: TdApi.Chat, position: TdApi.ChatPosition?): ChatItem {
        val type = chat.type
        val isPrivate = type is TdApi.ChatTypePrivate
        val supergroupType = type as? TdApi.ChatTypeSupergroup
        val isChannel = supergroupType?.isChannel == true
        val canSend = when {
            isPrivate -> true
            isChannel -> channelCanPost(supergroupType!!.supergroupId)
            else -> chat.permissions?.canSendBasicMessages ?: true
        }
        return ChatItem(
            id = chat.id,
            title = chat.title,
            subtitle = previewText(chat.lastMessage),
            unreadCount = chat.unreadCount,
            avatarFileId = chat.photo?.small?.id ?: 0,
            lastMessageDate = chat.lastMessage?.date ?: 0,
            isPrivate = isPrivate,
            isChannel = isChannel,
            canSendMessages = canSend,
            positionOrder = position?.order ?: 0L,
            isPinned = position?.isPinned == true
        )
    }

    /** Список чатов выбранной папки из локальной копии: без обращения к сети. */
    fun chatsSnapshot(folder: ChatFolderItem? = null): List<ChatItem> {
        val list = chatListFor(folder)
        val items = ArrayList<ChatItem>()
        for (chat in chatCache.values.toList()) {
            val position = chat.positions.firstOrNull { sameChatList(it.list, list) } ?: continue
            if (position.order == 0L) continue
            items += toChatItem(chat, position)
        }
        // Порядок задаёт Telegram (закреплённые сверху), а не время последнего сообщения.
        return items.sortedWith(compareByDescending<ChatItem> { it.positionOrder }.thenByDescending { it.id })
    }

    suspend fun loadChats(folder: ChatFolderItem? = null): List<ChatItem> {
        val list = chatListFor(folder)

        // Дозагружаем все страницы: 404 означает, что список загружен целиком.
        var rounds = 0
        while (rounds < 400) {
            try {
                request(TdApi.LoadChats(list, 100))
                rounds++
            } catch (error: TdException) {
                if (error.code == 404) break
                throw error
            }
        }
        return chatsSnapshot(folder)
    }

    private suspend fun chatById(id: Long): TdApi.Chat? =
        chatCache[id] ?: runCatching { request(TdApi.GetChat(id)) }.getOrNull()?.also { chatCache[id] = it }

    /** Поиск по всем чатам: локальные, архивные и найденные на сервере. */
    suspend fun searchChats(query: String): List<ChatItem> {
        val text = query.trim()
        if (text.isEmpty()) return emptyList()
        val ids = LinkedHashSet<Long>()
        runCatching { request(TdApi.SearchChats(text, 60)).chatIds.forEach { ids.add(it) } }
        chatCache.values
            .filter { it.title.contains(text, ignoreCase = true) }
            .sortedByDescending { chat -> chat.positions.maxOfOrNull { it.order } ?: 0L }
            .forEach { ids.add(it.id) }
        runCatching { request(TdApi.SearchChatsOnServer(text, 40)).chatIds.forEach { ids.add(it) } }
        val result = ArrayList<ChatItem>(ids.size)
        for (id in ids) {
            val chat = chatById(id) ?: continue
            val position = chat.positions.maxByOrNull { it.order }
            result += toChatItem(chat, position)
        }
        return result
    }

    suspend fun openChat(chatId: Long) {
        request(TdApi.OpenChat(chatId))
    }

    fun closeChat(chatId: Long) {
        send(TdApi.CloseChat(chatId))
    }

    suspend fun loadPosts(
        chatId: Long,
        fromMessageId: Long = 0L,
        limit: Int = 50
    ): List<PostItem> {
        val result = request(TdApi.GetChatHistory().apply {
            this.chatId = chatId
            this.fromMessageId = fromMessageId
            offset = 0
            this.limit = limit.coerceIn(1, 100)
            onlyLocal = false
        })
        return result.messages.mapNotNull { toPost(chatId, it) }
            .distinctBy { it.messageId }
            .sortedWith(compareByDescending<PostItem> { it.date }.thenByDescending { it.messageId })
    }

    fun mapMessage(chatId: Long, message: TdApi.Message): PostItem? = toPost(chatId, message)

    suspend fun searchPosts(chatId: Long, query: String, limit: Int = 50): List<PostItem> {
        if (query.isBlank()) return loadPosts(chatId, limit = limit)
        val result = request(TdApi.SearchChatMessages().apply {
            this.chatId = chatId
            this.query = query.trim()
            fromMessageId = 0
            offset = 0
            this.limit = limit.coerceIn(1, 100)
            filter = TdApi.SearchMessagesFilterEmpty()
        })
        return result.messages.mapNotNull { toPost(chatId, it) }
            .sortedWith(compareByDescending<PostItem> { it.date }.thenByDescending { it.messageId })
    }

    fun previewText(message: TdApi.Message?): String {
        if (message == null) return ""
        val content = message.content
        return when (content) {
            is TdApi.MessageText -> content.text.text
            is TdApi.MessagePhoto -> content.caption.text.ifBlank { "Фото" }
            is TdApi.MessageVideo -> content.caption.text.ifBlank { "Видео" }
            is TdApi.MessageDocument -> content.caption.text.ifBlank { "Файл" }
            is TdApi.MessageAnimation -> content.caption.text.ifBlank { "GIF" }
            else -> "Открыть чат"
        }.replace('\n', ' ').take(100)
    }

    private fun cleanFileTitle(fileName: String): String {
        val noExtension = fileName.substringBeforeLast('.', fileName)
        return noExtension
            .replace(Regex("(?i)[_-](HQ|HD|FULLHD|FHD|4K|1080P|720P|480P)([_-]?\\d+)?"), "")
            .replace('_', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(90)
    }

    private fun titleFrom(text: String, fallback: String): String =
        text.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(90) ?: fallback

    private fun toPost(chatId: Long, message: TdApi.Message): PostItem? {
        val content = message.content
        val post = when (content) {
            is TdApi.MessageText -> PostItem(
                chatId, message.id,
                titleFrom(content.text.text, "Сообщение"),
                content.text.text, message.date, PostKind.TEXT,
                previewFileId = when (val preview = content.linkPreview?.type) {
                    is TdApi.LinkPreviewTypePhoto -> preview.photo.sizes.maxByOrNull { it.width * it.height }?.photo?.id ?: 0
                    is TdApi.LinkPreviewTypeArticle -> preview.photo?.sizes?.maxByOrNull { it.width * it.height }?.photo?.id ?: 0
                    is TdApi.LinkPreviewTypeVideo -> preview.cover?.sizes?.maxByOrNull { it.width * it.height }?.photo?.id ?: 0
                    is TdApi.LinkPreviewTypeAnimation -> preview.animation.thumbnail?.file?.id ?: 0
                    else -> 0
                }
            )
            is TdApi.MessageVideo -> {
                val video = content.video
                val caption = content.caption.text
                val variants = buildList {
                    add(
                        VideoVariant(
                            fileId = video.video.id,
                            width = video.width,
                            height = video.height,
                            sizeBytes = maxOf(video.video.size, video.video.expectedSize),
                            codec = "Исходное"
                        )
                    )
                    content.alternativeVideos.forEach { alternative ->
                        val file = alternative.video
                        if (file != null && file.id > 0) {
                            add(
                                VideoVariant(
                                    fileId = file.id,
                                    width = alternative.width,
                                    height = alternative.height,
                                    sizeBytes = maxOf(file.size, file.expectedSize),
                                    codec = alternative.codec
                                )
                            )
                        }
                    }
                }.distinctBy { it.fileId }.sortedByDescending { it.width * it.height }
                PostItem(
                    chatId, message.id,
                    titleFrom(caption, "Видео"),
                    caption, message.date, PostKind.VIDEO,
                    video.duration, maxOf(video.video.size, video.video.expectedSize),
                    video.video.id, video.thumbnail?.file?.id ?: 0,
                    variants
                )
            }
            is TdApi.MessagePhoto -> {
                val photo = content.photo
                val fullSize = photo.sizes.maxByOrNull { it.width * it.height }
                // Use a modest preview in the message list; download the original only
                // when the user opens the photo. This keeps TV memory and network use down.
                val previewSize = photo.sizes
                    .filter { maxOf(it.width, it.height) <= 640 }
                    .maxByOrNull { it.width * it.height }
                    ?: photo.sizes.minByOrNull { it.width * it.height }
                PostItem(
                    chatId, message.id,
                    titleFrom(content.caption.text, "Фото"),
                    content.caption.text, message.date, PostKind.PHOTO,
                    sizeBytes = fullSize?.photo?.size ?: 0,
                    mediaFileId = fullSize?.photo?.id ?: previewSize?.photo?.id ?: 0,
                    previewFileId = previewSize?.photo?.id ?: fullSize?.photo?.id ?: 0
                )
            }
            is TdApi.MessageDocument -> {
                val document = content.document
                val caption = content.caption.text
                val extension = document.fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                val isVideo = document.mimeType.startsWith("video/") ||
                    extension in setOf("mp4", "mkv", "avi", "mov", "webm", "ts", "m4v")
                val isImage = document.mimeType.startsWith("image/") ||
                    extension in setOf("jpg", "jpeg", "png", "webp", "bmp", "gif")
                val fallbackTitle = when {
                    isVideo -> cleanFileTitle(document.fileName).ifBlank { "Видео" }
                    isImage -> cleanFileTitle(document.fileName).ifBlank { "Изображение" }
                    else -> document.fileName.ifBlank { "Файл" }
                }
                PostItem(
                    chatId, message.id,
                    titleFrom(caption, fallbackTitle),
                    caption, message.date,
                    when { isVideo -> PostKind.VIDEO; isImage -> PostKind.PHOTO; else -> PostKind.FILE },
                    sizeBytes = maxOf(document.document.size, document.document.expectedSize),
                    mediaFileId = document.document.id,
                    previewFileId = document.thumbnail?.file?.id ?: 0,
                    fileName = document.fileName
                )
            }
            is TdApi.MessageAnimation -> {
                val animation = content.animation
                PostItem(
                    chatId, message.id,
                    titleFrom(content.caption.text, "Анимация"),
                    content.caption.text, message.date, PostKind.VIDEO,
                    animation.duration, maxOf(animation.animation.size, animation.animation.expectedSize),
                    animation.animation.id, animation.thumbnail?.file?.id ?: 0
                )
            }
            is TdApi.MessageVideoNote -> {
                val note = content.videoNote
                PostItem(
                    chatId, message.id, "Видео-кружок", "Видео-кружок",
                    message.date, PostKind.VIDEO,
                    durationSec = note.duration,
                    sizeBytes = maxOf(note.video.size, note.video.expectedSize),
                    mediaFileId = note.video.id,
                    previewFileId = note.thumbnail?.file?.id ?: 0
                )
            }
            is TdApi.MessageAudio -> {
                val audio = content.audio
                val caption = content.caption.text
                PostItem(
                    chatId, message.id,
                    titleFrom(caption, listOf(audio.performer, audio.title).filter { it.isNotBlank() }.joinToString(" — ").ifBlank { "Аудио" }),
                    caption, message.date, PostKind.AUDIO,
                    durationSec = audio.duration,
                    sizeBytes = maxOf(audio.audio.size, audio.audio.expectedSize),
                    mediaFileId = audio.audio.id,
                    previewFileId = audio.albumCoverThumbnail?.file?.id ?: 0
                )
            }
            is TdApi.MessageVoiceNote -> {
                val voice = content.voiceNote
                val caption = content.caption.text
                PostItem(
                    chatId, message.id, titleFrom(caption, "Голосовое сообщение"),
                    caption, message.date, PostKind.AUDIO,
                    durationSec = voice.duration,
                    sizeBytes = maxOf(voice.voice.size, voice.voice.expectedSize),
                    mediaFileId = voice.voice.id
                )
            }
            is TdApi.MessageSticker -> {
                val sticker = content.sticker
                PostItem(
                    chatId, message.id,
                    sticker.emoji.takeIf { it.isNotBlank() } ?: "Стикер",
                    sticker.emoji, message.date, PostKind.STICKER,
                    sizeBytes = maxOf(sticker.sticker.size, sticker.sticker.expectedSize),
                    mediaFileId = sticker.sticker.id,
                    previewFileId = sticker.thumbnail?.file?.id ?: sticker.sticker.id
                )
            }
            else -> null
        }
        return post
    }

    fun requestPreview(fileId: Int) {
        if (fileId <= 0 || _filePaths.value.containsKey(fileId)) return
        if (!requestedPreviewIds.add(fileId)) return
        val current = client
        if (current == null) {
            requestedPreviewIds.remove(fileId)
            return
        }
        current.send(TdApi.DownloadFile().apply {
            this.fileId = fileId
            priority = 1
            offset = 0
            limit = 2L * 1024L * 1024L
            synchronous = false
        }) { result ->
            if (result is TdApi.Error) requestedPreviewIds.remove(fileId)
            else if (result is TdApi.File) {
                val local = result.local
                if (local != null && local.isDownloadingCompleted && local.path.isNotBlank()) {
                    _filePaths.value = _filePaths.value + (fileId to local.path)
                    requestedPreviewIds.remove(fileId)
                }
            }
        }
    }

    suspend fun sendText(chatId: Long, value: String): TdApi.Message {
        val input = TdApi.InputMessageText(
            TdApi.FormattedText(value.trim(), emptyArray()),
            null,
            true
        )
        return request(TdApi.SendMessage().apply {
            this.chatId = chatId
            options = TdApi.MessageSendOptions()
            replyMarkup = null
            inputMessageContent = input
        })
    }

    // -----------------------------------------------------------------------
    // Потоковое воспроизведение и загрузки (логика 0.3.2 без изменений)
    // -----------------------------------------------------------------------

    fun beginVideoStream(fileId: Int, displayName: String, totalBytes: Long) {
        if (fileId <= 0) return
        streamingFileIds.add(fileId)
        streamReadBytes.putIfAbsent(fileId, 0L)
        trackedDownloadNames.putIfAbsent(fileId, displayName.ifBlank { "Видео $fileId" })
        val existing = _downloads.value[fileId]
        _downloads.value = _downloads.value + (fileId to (existing?.copy(
            totalBytes = maxOf(totalBytes, existing.totalBytes),
            isStreaming = true
        ) ?: DownloadedFileItem(
            fileId = fileId,
            name = trackedDownloadNames[fileId] ?: "Видео $fileId",
            downloadedBytes = 0L,
            totalBytes = totalBytes,
            isStreaming = true
        )))
    }

    fun isExplicitDownload(fileId: Int): Boolean = fileId in explicitDownloadIds

    /** Counts bytes consumed by the player, not the current temporary cache size. */
    fun reportStreamRead(fileId: Int, count: Int) {
        if (count <= 0 || fileId !in streamingFileIds || fileId in explicitDownloadIds) return
        val total = streamReadBytes.merge(fileId, count.toLong()) { old, added -> old + added } ?: count.toLong()
        _downloads.value[fileId]?.let { item ->
            _downloads.value = _downloads.value + (fileId to item.copy(downloadedBytes = total))
        }
    }

    /**
     * Evicts a fully consumed stream range. A later read starts a new bounded range at its
     * requested offset, so a long video doesn't leave every earlier range in app storage.
     */
    fun evictStreamWindow(fileId: Int) {
        if (fileId <= 0 || fileId in explicitDownloadIds) return
        runCatching { requestBlocking(TdApi.CancelDownloadFile(fileId, false)) }
        runCatching { requestBlocking(TdApi.DeleteFile(fileId)) }
            .onFailure { errors.tryEmit("Не удалось освободить временный кэш видео: ${it.message ?: "ошибка TDLib"}") }
        _filePaths.value = _filePaths.value - fileId
    }

    fun requestStreamRange(fileId: Int, offset: Long, limit: Long) {
        if (fileId <= 0 || limit <= 0L) return
        requestBlocking(TdApi.DownloadFile().apply {
            this.fileId = fileId
            priority = 32
            this.offset = offset
            this.limit = limit
            synchronous = false
        })
    }

    fun endVideoStream(fileId: Int) {
        streamingFileIds.remove(fileId)
        if (fileId in explicitDownloadIds) {
            _downloads.value[fileId]?.let { _downloads.value = _downloads.value + (fileId to it.copy(isStreaming = false)) }
            return
        }
        // Stop the range transfer and evict its temporary cache from TDLib's files directory.
        evictStreamWindow(fileId)
        trackedDownloadNames.remove(fileId)
        lastDownloadSamples.remove(fileId)
        streamReadBytes.remove(fileId)
        _downloads.value = _downloads.value - fileId
        _filePaths.value = _filePaths.value - fileId
    }

    fun requestFullDownload(fileId: Int, displayName: String) {
        if (fileId <= 0) return
        explicitDownloadIds.add(fileId)
        trackedDownloadNames[fileId] = displayName.ifBlank { "Файл $fileId" }
        val existingPath = _filePaths.value[fileId].orEmpty()
        if (existingPath.isNotBlank()) {
            val file = _downloads.value[fileId]
            _downloads.value = _downloads.value + (fileId to DownloadedFileItem(
                fileId, trackedDownloadNames[fileId]!!, file?.totalBytes ?: 0L,
                file?.totalBytes ?: 0L, existingPath, isComplete = true
            ))
            return
        }
        _downloads.value = _downloads.value + (fileId to DownloadedFileItem(
            fileId = fileId, name = trackedDownloadNames[fileId]!!,
            downloadedBytes = 0L, totalBytes = 0L, isDownloading = true
        ))
        send(TdApi.DownloadFile().apply {
            this.fileId = fileId
            priority = 32
            offset = 0
            limit = 0
            synchronous = false
        })
    }

    fun storageInfo(): StorageInfo {
        val id = accounts.activeId.value ?: AccountStore.LEGACY_ID
        val directory = accounts.filesDir(id)
        directory.mkdirs()
        val stat = StatFs(directory.absolutePath)
        return StorageInfo(
            totalBytes = stat.totalBytes,
            availableBytes = stat.availableBytes
        )
    }

    private fun cancelAndDeleteFile(fileId: Int) {
        val current = client ?: return
        current.send(TdApi.CancelDownloadFile(fileId, false)) {
            // Cancellation can report an error if the range already finished; deleting the
            // completed cache is still required, so issue DeleteFile in either case.
            current.send(TdApi.DeleteFile(fileId)) { result ->
                if (result is TdApi.Error) errors.tryEmit("Не удалось удалить локальный файл: ${result.message}")
            }
        }
    }

    fun deleteDownloadedFile(fileId: Int) {
        explicitDownloadIds.remove(fileId)
        streamingFileIds.remove(fileId)
        cancelAndDeleteFile(fileId)
        trackedDownloadNames.remove(fileId)
        lastDownloadSamples.remove(fileId)
        streamReadBytes.remove(fileId)
        _downloads.value = _downloads.value - fileId
        _filePaths.value = _filePaths.value - fileId
    }

    fun clearDownloadedFiles() {
        _downloads.value.values.filter { it.isComplete }.forEach { deleteDownloadedFile(it.fileId) }
    }

    fun discard(fileId: Int) {
        deleteDownloadedFile(fileId)
    }
}
