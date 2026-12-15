package dev.teletv

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

enum class ThemeChoice { DARK, LIGHT, AMOLED }

sealed interface Screen {
    data object Chats : Screen
    data class Posts(val chat: ChatItem) : Screen
    data class PostDetails(val post: PostItem, val chat: ChatItem) : Screen
    data class Play(val post: PostItem, val chat: ChatItem) : Screen
    data class Comments(val post: PostItem, val chat: ChatItem) : Screen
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

    val folders = td.folders
    val selectedFolder = MutableStateFlow<ChatFolderItem?>(null)
    val account = MutableStateFlow(AccountInfo("Telegram"))
    val busy = MutableStateFlow(false)
    val loadingMorePosts = MutableStateFlow(false)
    val sendingMessage = MutableStateFlow(false)
    private var loadedAllPosts = false
    val message = MutableStateFlow<String?>(null)
    val globalSearch = MutableStateFlow("")
    val postSearch = MutableStateFlow("")
    private var searchJob: Job? = null

    val theme = MutableStateFlow(
        runCatching { ThemeChoice.valueOf(preferences.getString("theme", ThemeChoice.DARK.name)!!) }
            .getOrDefault(ThemeChoice.DARK)
    )

    private fun setFeedPosts(entries: List<FeedEntry>) {
        feedPosts.value = entries
        posts.value = entries.map { it.post }
    }

    init {
        viewModelScope.launch { td.errors.collect { message.value = it } }

        viewModelScope.launch {
            td.auth.collect { state ->
                if (state is AuthStep.Ready) {
                    refreshAccount()
                    refreshChats(selectedFolder.value)
                }
            }
        }

        viewModelScope.launch {
            td.messageUpdates.collect { message ->
                val current = screen.value as? Screen.Posts
                if (current?.chat?.id == message.chatId) {
                    td.mapFeedMessage(message.chatId, message)?.let { incoming ->
                        setFeedPosts(mergeFeedEntries(feedPosts.value + incoming))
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
                if (screen.value == Screen.Chats && selectedFolder.value != null &&
                    updated.none { it.id == selectedFolder.value?.id }) {
                    selectedFolder.value = null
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
                .onSuccess { account.value = it }
                .onFailure { message.value = it.message ?: "Не удалось загрузить профиль" }
        }
    }

    fun refreshChats(folder: ChatFolderItem? = selectedFolder.value) {
        viewModelScope.launch {
            busy.value = true
            try {
                chats.value = td.loadChats(folder)
                selectedFolder.value = folder
                globalSearch.value = ""
            } catch (error: Exception) {
                message.value = error.message ?: "Не удалось загрузить чаты"
            } finally {
                busy.value = false
            }
        }
    }

    fun selectFolder(folder: ChatFolderItem?) {
        if (selectedFolder.value?.id == folder?.id) return
        selectedFolder.value = folder
        screen.value = Screen.Chats
        setFeedPosts(emptyList())
        refreshChats(folder)
    }

    fun openChat(chat: ChatItem) {
        screen.value = Screen.Posts(chat)
        setFeedPosts(emptyList())
        postSearch.value = ""
        loadedAllPosts = false
        viewModelScope.launch {
            busy.value = true
            try {
                td.openChat(chat.id)
                val firstPage = td.loadFeedPage(chat.id, fromMessageId = 0L, limit = 50)
                setFeedPosts(firstPage)
                // TDLib deliberately may return fewer messages than requested. A short page
                // is not proof that the history has ended; paging stops only on no new IDs.
                loadedAllPosts = firstPage.isEmpty()
            } catch (error: Exception) {
                message.value = error.message ?: "Не удалось загрузить историю"
            } finally {
                busy.value = false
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
                if (error !is kotlinx.coroutines.CancellationException) {
                    message.value = error.message ?: "Не удалось выполнить поиск"
                }
            } finally {
                busy.value = false
            }
        }
    }

    fun sendText(chat: ChatItem, value: String, onSent: () -> Unit = {}) {
        val text = value.trim()
        if (text.isEmpty() || sendingMessage.value) return
        viewModelScope.launch {
            sendingMessage.value = true
            try {
                val sent = td.sendText(chat.id, text)
                if (sent != null) {
                    setFeedPosts(mergeFeedEntries(feedPosts.value + sent))
                    onSent()
                } else {
                    message.value = "Telegram не вернул отправленное сообщение"
                }
            } catch (error: Exception) {
                message.value = error.message ?: "Не удалось отправить сообщение"
            } finally {
                sendingMessage.value = false
            }
        }
    }

    fun openPost(post: PostItem, chat: ChatItem) {
        screen.value = Screen.PostDetails(post, chat)
    }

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

    fun play(post: PostItem, chat: ChatItem) {
        screen.value = Screen.Play(post, chat)
    }

    fun setTheme(choice: ThemeChoice) {
        theme.value = choice
        preferences.edit().putString("theme", choice.name).apply()
    }

    fun back() {
        screen.value = when (val current = screen.value) {
            is Screen.Play -> Screen.Posts(current.chat)
            is Screen.PostDetails -> Screen.Posts(current.chat)
            is Screen.Comments -> Screen.Posts(current.chat)
            is Screen.Posts -> {
                td.closeChat(current.chat.id)
                setFeedPosts(emptyList())
                Screen.Chats
            }
            Screen.Settings -> Screen.Chats
            Screen.Chats -> Screen.Chats
        }
    }

    fun logout() {
        screen.value = Screen.Chats
        chats.value = emptyList()
        setFeedPosts(emptyList())
        threadMessages.value = emptyList()
        td.logout()
    }
}
