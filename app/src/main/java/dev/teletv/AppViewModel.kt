package dev.teletv

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class ThemeChoice { DARK, LIGHT, AMOLED }

sealed interface Screen {
    data object Chats : Screen
    data class Posts(val chat: ChatItem) : Screen
    data class PostDetails(val post: PostItem, val chat: ChatItem) : Screen
    data class Play(val post: PostItem, val chat: ChatItem, val queue: List<PostItem> = emptyList()) : Screen
    data class Gallery(val items: List<PostItem>, val caption: String, val chat: ChatItem, val startIndex: Int) : Screen
    data class Document(val post: PostItem, val chat: ChatItem) : Screen
    data class Comments(val post: PostItem, val chat: ChatItem) : Screen
    data object Profile : Screen
    data object Downloads : Screen
    data object Settings : Screen
}

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val appContainer = app as TelegramTvApp
    private val preferences = app.getSharedPreferences("tv_ui", 0)
    private val secrets = appContainer.secrets
    val td = appContainer.td

    val screen = MutableStateFlow<Screen>(Screen.Chats)
    val chats = MutableStateFlow<List<ChatItem>>(emptyList())

    // Keep the original PostItem flow for compatibility with the archived early UI.
    val posts = MutableStateFlow<List<PostItem>>(emptyList())
    val feedPosts = MutableStateFlow<List<FeedEntry>>(emptyList())
    val threadMessages = MutableStateFlow<List<PostItem>>(emptyList())
    val loadingThread = MutableStateFlow(false)
    val sendingMessage = MutableStateFlow(false)
    val latestScrollRequest = MutableStateFlow<Long?>(null)
    val downloadedFiles = td.downloads
    private val currentChatJob = MutableStateFlow<Job?>(null)
    private var chatPositionSyncJob: Job? = null
    private var chatsJob: Job? = null
    private var chatSearchJob: Job? = null

    val folders = td.folders
    val selectedFolder = MutableStateFlow<ChatFolderItem?>(null)
    val account = MutableStateFlow(AccountInfo("Telegram"))
    val profile = MutableStateFlow(ProfileInfo())
    val loadingProfile = MutableStateFlow(false)
    val savedAccounts = td.accountList
    val activeAccountId = td.activeAccountId
    val busy = MutableStateFlow(false)
    val loadingMorePosts = MutableStateFlow(false)
    private var loadedAllPosts = false
    val message = MutableStateFlow<String?>(null)
    val globalSearch = MutableStateFlow("")
    /** Результаты поиска по всем чатам (включая архив и найденные на сервере); null, если поиска нет. */
    val chatSearchResults = MutableStateFlow<List<ChatItem>?>(null)
    val postSearch = MutableStateFlow("")
    private var searchJob: Job? = null

    val theme = MutableStateFlow(
        runCatching { ThemeChoice.valueOf(preferences.getString("theme", ThemeChoice.DARK.name)!!) }
            .getOrDefault(ThemeChoice.DARK)
    )
    val autoPlayVideos = MutableStateFlow(preferences.getBoolean("auto_play_videos", true))
    val lowMemoryPlayback = MutableStateFlow(preferences.getBoolean("low_memory_playback", true))
    val fontScale = MutableStateFlow(preferences.getFloat("font_scale", 1f))
    val showArchive = MutableStateFlow(preferences.getBoolean("show_archive", true))

    /** Скрытые папки и порядок папок хранятся отдельно для каждого аккаунта. */
    val hiddenFolderIds = MutableStateFlow<Set<Int>>(emptySet())
    val folderOrder = MutableStateFlow<List<Int>>(emptyList())

    /** Папки в порядке пользователя, включая скрытые: для экрана настроек. */
    val orderedFolders: StateFlow<List<ChatFolderItem>> =
        combine(td.folders, folderOrder) { all, order -> applyFolderOrder(all, order) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Папки боковой ленты: без скрытых, в выбранном порядке, с архивом в конце. */
    val railFolders: StateFlow<List<ChatFolderItem>> =
        combine(orderedFolders, hiddenFolderIds, showArchive) { ordered, hidden, archive ->
            val visible = ordered.filter { it.id !in hidden }
            if (archive) visible + ChatFolderItem(ARCHIVE_FOLDER_ID, "Архив") else visible
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private var wasReady = false

    private fun applyFolderOrder(all: List<ChatFolderItem>, order: List<Int>): List<ChatFolderItem> =
        all.sortedBy { folder ->
            val index = folder.id?.let { order.indexOf(it) } ?: -1
            if (index < 0) Int.MAX_VALUE else index
        }

    private fun setFeedPosts(entries: List<FeedEntry>) {
        feedPosts.value = entries
        posts.value = entries.map { it.post }
    }

    private fun accountKey(name: String): String = "${name}_${td.activeAccountId.value ?: AccountStore.LEGACY_ID}"

    private fun loadFolderPrefs() {
        fun ints(key: String): List<Int> =
            preferences.getString(accountKey(key), "").orEmpty().split(',').mapNotNull { it.trim().toIntOrNull() }
        hiddenFolderIds.value = ints("hidden_folders").toSet()
        folderOrder.value = ints("folder_order")
    }

    private fun resetSessionUi() {
        currentChatJob.value?.cancel()
        chatsJob?.cancel()
        chatSearchJob?.cancel()
        chatPositionSyncJob?.cancel()
        screen.value = Screen.Chats
        chats.value = emptyList()
        setFeedPosts(emptyList())
        threadMessages.value = emptyList()
        selectedFolder.value = null
        globalSearch.value = ""
        chatSearchResults.value = null
        account.value = AccountInfo("Telegram")
        profile.value = ProfileInfo()
        hiddenFolderIds.value = emptySet()
        folderOrder.value = emptyList()
        busy.value = false
    }

    init {
        viewModelScope.launch { td.errors.collect { message.value = it } }

        viewModelScope.launch {
            td.auth.collect { state ->
                if (state is AuthStep.Ready) {
                    wasReady = true
                    loadFolderPrefs()
                    refreshAccount()
                    refreshChats(selectedFolder.value)
                } else if (wasReady) {
                    wasReady = false
                    resetSessionUi()
                }
            }
        }

        viewModelScope.launch {
            td.messageUpdates.collect { message ->
                chats.value = chats.value.map { chat ->
                    if (chat.id == message.chatId) {
                        chat.copy(
                            subtitle = td.previewText(message),
                            lastMessageDate = message.date
                        )
                    } else chat
                }

                val current = screen.value as? Screen.Posts
                if (current?.chat?.id == message.chatId) {
                    td.mapFeedMessage(message.chatId, message)?.let { incoming ->
                        setFeedPosts(mergeFeedEntries(feedPosts.value + incoming))
                    }
                    // New outgoing private messages and Saved Messages should stay in view.
                    // Channel publications intentionally do not steal the scroll/focus position.
                    if (message.isOutgoing && current.chat.isPrivate) {
                        latestScrollRequest.value = message.id
                    }
                }
            }
        }

        viewModelScope.launch {
            td.chatPositionsChanged.collect {
                chatPositionSyncJob?.cancel()
                chatPositionSyncJob = viewModelScope.launch {
                    // TDLib шлёт обновления пачками во время загрузки: собираем их и показываем список по мере поступления.
                    delay(250)
                    if (td.auth.value is AuthStep.Ready) {
                        chats.value = td.chatsSnapshot(selectedFolder.value)
                    }
                }
            }
        }

        viewModelScope.launch {
            td.deletedMessages.collect { deleted ->
                val current = screen.value as? Screen.Posts
                if (current?.chat?.id == deleted.chatId) {
                    setFeedPosts(feedPosts.value.mapNotNull { entry ->
                        val remainingIds = entry.sourceMessageIds - deleted.ids
                        if (remainingIds.isEmpty()) null
                        else entry.copy(
                            sourceMessageIds = remainingIds,
                            mediaItems = entry.mediaItems.filterNot { it.messageId in deleted.ids }
                        )
                    })
                }
            }
        }

        viewModelScope.launch {
            td.folders.collect { updated ->
                val selected = selectedFolder.value
                if (screen.value == Screen.Chats && selected != null &&
                    selected.id != ARCHIVE_FOLDER_ID && updated.none { it.id == selected.id }) {
                    refreshChats(null)
                }
            }
        }

        val apiId = BuildConfig.TELEGRAM_API_ID
        val apiHash = BuildConfig.TELEGRAM_API_HASH
        if (apiId > 0 && apiHash.isNotBlank()) {
            secrets.apiId = apiId
            secrets.apiHash = apiHash
        }
        if (secrets.apiId > 0 && secrets.apiHash.isNotBlank()) {
            td.start()
        } else {
            td.needKeys()
        }
    }

    private fun refreshAccount() {
        viewModelScope.launch {
            runCatching { td.getAccountInfo() }
                .onSuccess { info ->
                    account.value = info
                    td.rememberActiveAccount(info, "")
                    if (info.avatarFileId > 0) {
                        launch {
                            val paths = withTimeoutOrNull(30_000L) {
                                td.filePaths.first { it.containsKey(info.avatarFileId) }
                            }
                            paths?.get(info.avatarFileId)?.let { td.rememberActiveAccount(info, it) }
                        }
                    }
                }
                .onFailure { message.value = it.message ?: "Не удалось загрузить профиль" }
        }
    }

    fun openProfile() {
        screen.value = Screen.Profile
        viewModelScope.launch {
            loadingProfile.value = true
            runCatching { td.getProfile() }
                .onSuccess { profile.value = it }
                .onFailure { message.value = it.message ?: "Не удалось загрузить профиль" }
            loadingProfile.value = false
        }
    }

    /**
     * Загружает список чатов папки. Предыдущая загрузка отменяется: раньше медленный запрос
     * другой папки мог закончиться позже и подменить список.
     */
    fun refreshChats(folder: ChatFolderItem? = selectedFolder.value, clearSearch: Boolean = true) {
        chatsJob?.cancel()
        selectedFolder.value = folder
        if (clearSearch) {
            globalSearch.value = ""
            chatSearchResults.value = null
        }
        chats.value = td.chatsSnapshot(folder)
        chatsJob = viewModelScope.launch {
            busy.value = true
            try {
                chats.value = td.loadChats(folder)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                message.value = error.message ?: "Не удалось загрузить чаты"
            } finally {
                if (isActive) busy.value = false
            }
        }
    }

    fun selectFolder(folder: ChatFolderItem?) {
        if (selectedFolder.value?.id == folder?.id && screen.value == Screen.Chats) return
        screen.value = Screen.Chats
        setFeedPosts(emptyList())
        refreshChats(folder)
    }

    /** Поиск по чатам: сразу по загруженным, затем по всем (архив, сервер). */
    fun searchChats(query: String) {
        globalSearch.value = query
        chatSearchJob?.cancel()
        if (query.isBlank()) {
            chatSearchResults.value = null
            return
        }
        chatSearchResults.value = chats.value.filter { it.title.contains(query, ignoreCase = true) }
        chatSearchJob = viewModelScope.launch {
            delay(300)
            try {
                chatSearchResults.value = td.searchChats(query)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                message.value = error.message ?: "Не удалось выполнить поиск"
            }
        }
    }

    fun openChat(chat: ChatItem) {
        screen.value = Screen.Posts(chat)
        setFeedPosts(emptyList())
        postSearch.value = ""
        latestScrollRequest.value = null
        loadedAllPosts = false
        currentChatJob.value?.cancel()
        currentChatJob.value = viewModelScope.launch {
            busy.value = true
            try {
                td.openChat(chat.id)
                val firstPage = td.loadFeedPage(chat.id, fromMessageId = 0L, limit = 50)
                setFeedPosts(firstPage)
                loadedAllPosts = firstPage.isEmpty()
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                message.value = error.message ?: "Не удалось загрузить историю"
            } finally {
                if (isActive) busy.value = false
            }
        }
    }

    fun loadMorePosts(chat: ChatItem) {
        if (loadingMorePosts.value || busy.value || loadedAllPosts || postSearch.value.isNotBlank()) return
        val oldestId = feedPosts.value
            .flatMap { it.sourceMessageIds }
            .minOrNull() ?: return
        loadingMorePosts.value = true
        viewModelScope.launch {
            try {
                val older = td.loadFeedPage(chat.id, fromMessageId = oldestId, limit = 50)
                val knownIds = feedPosts.value.flatMap { it.sourceMessageIds }.toSet()
                val hasNewMessages = older.any { entry -> entry.sourceMessageIds.any { it !in knownIds } }
                if (!hasNewMessages) {
                    loadedAllPosts = true
                } else {
                    setFeedPosts(mergeFeedEntries(feedPosts.value + older))
                }
            } catch (error: Exception) {
                message.value = error.message ?: "Не удалось загрузить более ранние сообщения"
            } finally {
                loadingMorePosts.value = false
            }
        }
    }

    fun searchInChat(chat: ChatItem, query: String) {
        postSearch.value = query
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (query.isNotBlank()) delay(350)
            busy.value = true
            try {
                if (query.isBlank()) {
                    loadedAllPosts = false
                    val firstPage = td.loadFeedPage(chat.id, limit = 50)
                    setFeedPosts(firstPage)
                    loadedAllPosts = firstPage.isEmpty()
                } else {
                    setFeedPosts(td.searchFeedPage(chat.id, query, 50))
                    loadedAllPosts = true
                }
            } catch (error: Exception) {
                if (error !is CancellationException) {
                    message.value = error.message ?: "Не удалось выполнить поиск"
                }
            } finally {
                busy.value = false
            }
        }
    }

    private fun entryFor(post: PostItem): FeedEntry? = feedPosts.value.firstOrNull { entry ->
        post.messageId in entry.sourceMessageIds ||
            entry.mediaItems.any { it.messageId == post.messageId }
    }

    /** Видео публикации по порядку: из них строится полка «Далее» в плеере. */
    private fun videoQueueFor(post: PostItem): List<PostItem> {
        val entry = entryFor(post) ?: return emptyList()
        val videos = entry.mediaItems.filter { it.kind == PostKind.VIDEO }
        if (videos.none { it.messageId == post.messageId }) return emptyList()
        return videos.mapIndexed { index, item ->
            item.copy(
                title = if (videos.size > 1) "${entry.post.title} · ${index + 1}" else entry.post.title,
                text = entry.post.text
            )
        }
    }

    fun openPost(post: PostItem, chat: ChatItem) {
        val entry = entryFor(post)
        when (post.kind) {
            PostKind.VIDEO, PostKind.AUDIO -> play(post, chat)
            PostKind.FILE -> screen.value = Screen.Document(post, chat)
            PostKind.PHOTO, PostKind.STICKER -> {
                val items = entry?.mediaItems?.ifEmpty { listOf(post) } ?: listOf(post)
                val caption = entry?.post?.text.orEmpty()
                val start = items.indexOfFirst { it.messageId == post.messageId }.coerceAtLeast(0)
                screen.value = Screen.Gallery(items, caption, chat, start)
            }
            else -> screen.value = Screen.PostDetails(post, chat)
        }
    }

    fun sendText(chat: ChatItem, value: String, onSent: () -> Unit = {}) {
        val text = value.trim()
        if (text.isEmpty() || sendingMessage.value) return
        viewModelScope.launch {
            sendingMessage.value = true
            try {
                val sent = td.sendText(chat.id, text)
                val incoming = td.mapFeedMessage(chat.id, sent)
                if (incoming != null && (screen.value as? Screen.Posts)?.chat?.id == chat.id) {
                    setFeedPosts(mergeFeedEntries(feedPosts.value + incoming))
                }
                chats.value = chats.value.map { item ->
                    if (item.id == chat.id) item.copy(
                        subtitle = text.replace('\n', ' ').take(100),
                        lastMessageDate = sent.date
                    ) else item
                }
                if (chat.isPrivate) latestScrollRequest.value = sent.id
                onSent()
            } catch (error: Exception) {
                message.value = error.message ?: "Не удалось отправить сообщение"
            } finally {
                sendingMessage.value = false
            }
        }
    }

    fun downloadForOffline(post: PostItem) {
        if (post.mediaFileId > 0) td.requestFullDownload(post.mediaFileId, post.fileName.ifBlank { post.title })
    }

    fun removeDownloadedFile(fileId: Int) = td.deleteDownloadedFile(fileId)

    fun clearDownloads() = td.clearDownloadedFiles()

    fun openDownloads() { screen.value = Screen.Downloads }

    fun openComments(post: PostItem, chat: ChatItem) {
        screen.value = Screen.Comments(post, chat)
        threadMessages.value = emptyList()
        viewModelScope.launch {
            loadingThread.value = true
            try {
                threadMessages.value = td.loadCommentThread(chat.id, post.messageId, 50)
            } catch (error: Exception) {
                message.value = error.message ?: "Не удалось загрузить комментарии"
            } finally {
                loadingThread.value = false
            }
        }
    }

    fun play(post: PostItem, chat: ChatItem, queue: List<PostItem> = emptyList()) {
        val items = queue.ifEmpty { videoQueueFor(post) }
        val current = items.firstOrNull { it.messageId == post.messageId } ?: post
        screen.value = Screen.Play(current, chat, items)
    }

    // ----- Настройки -----

    fun setTheme(choice: ThemeChoice) {
        theme.value = choice
        preferences.edit().putString("theme", choice.name).apply()
    }

    fun setAutoPlayVideos(enabled: Boolean) {
        autoPlayVideos.value = enabled
        preferences.edit().putBoolean("auto_play_videos", enabled).apply()
    }

    fun setLowMemoryPlayback(enabled: Boolean) {
        lowMemoryPlayback.value = enabled
        preferences.edit().putBoolean("low_memory_playback", enabled).apply()
    }

    fun setFontScale(value: Float) {
        fontScale.value = value
        preferences.edit().putFloat("font_scale", value).apply()
    }

    fun setShowArchive(enabled: Boolean) {
        showArchive.value = enabled
        preferences.edit().putBoolean("show_archive", enabled).apply()
        if (!enabled && selectedFolder.value?.id == ARCHIVE_FOLDER_ID) refreshChats(null)
    }

    fun toggleFolderHidden(folderId: Int) {
        val updated = if (folderId in hiddenFolderIds.value) hiddenFolderIds.value - folderId
        else hiddenFolderIds.value + folderId
        hiddenFolderIds.value = updated
        preferences.edit().putString(accountKey("hidden_folders"), updated.joinToString(",")).apply()
        if (selectedFolder.value?.id == folderId && folderId in updated) refreshChats(null)
    }

    /** Сдвигает папку вверх (−1) или вниз (+1) в боковой ленте. Порядок хранится только в приложении. */
    fun moveFolder(folderId: Int, delta: Int) {
        val ids = orderedFolders.value.mapNotNull { it.id }.toMutableList()
        val index = ids.indexOf(folderId)
        val target = index + delta
        if (index < 0 || target !in ids.indices) return
        ids[index] = ids[target].also { ids[target] = ids[index] }
        folderOrder.value = ids
        preferences.edit().putString(accountKey("folder_order"), ids.joinToString(",")).apply()
    }

    // ----- Аккаунты -----

    /** «Выйти»: сессия остаётся на устройстве, пользователь возвращается к выбору аккаунта. */
    fun leaveAccount() {
        td.leaveAccount()
    }

    fun switchAccount(id: String) = td.switchTo(id)

    fun addAccount() = td.addAccount()

    fun removeAccount(id: String) = td.removeAccount(id)

    fun back() {
        screen.value = when (val current = screen.value) {
            is Screen.Play -> Screen.Posts(current.chat)
            is Screen.Gallery -> Screen.Posts(current.chat)
            is Screen.Document -> Screen.Posts(current.chat)
            is Screen.PostDetails -> Screen.Posts(current.chat)
            is Screen.Comments -> Screen.Posts(current.chat)
            is Screen.Posts -> {
                td.closeChat(current.chat.id)
                setFeedPosts(emptyList())
                Screen.Chats
            }
            Screen.Profile, Screen.Downloads, Screen.Settings -> Screen.Chats
            Screen.Chats -> Screen.Chats
        }
    }
}
