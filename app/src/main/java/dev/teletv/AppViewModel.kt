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
    data object Settings : Screen
}

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val preferences = app.getSharedPreferences("tv_ui", 0)
    private val secrets = Secrets(app)
    val td = Td(app, secrets)

    val screen = MutableStateFlow<Screen>(Screen.Chats)
    val chats = MutableStateFlow<List<ChatItem>>(emptyList())
    val posts = MutableStateFlow<List<PostItem>>(emptyList())
    val folders = td.folders
    val selectedFolder = MutableStateFlow<ChatFolderItem?>(null)
    val account = MutableStateFlow(AccountInfo("Telegram"))
    val busy = MutableStateFlow(false)
    val loadingMorePosts = MutableStateFlow(false)
    private var loadedAllPosts = false
    val message = MutableStateFlow<String?>(null)
    val globalSearch = MutableStateFlow("")
    val postSearch = MutableStateFlow("")
    private var searchJob: Job? = null

    val theme = MutableStateFlow(
        runCatching { ThemeChoice.valueOf(preferences.getString("theme", ThemeChoice.DARK.name)!!) }
            .getOrDefault(ThemeChoice.DARK)
    )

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
                    td.mapMessage(message.chatId, message)?.let { incoming ->
                        posts.value = (listOf(incoming) + posts.value.filterNot { it.messageId == incoming.messageId })
                            .sortedByDescending { it.messageId }
                    }
                }
            }
        }
        viewModelScope.launch {
            td.deletedMessages.collect { deleted ->
                val current = screen.value as? Screen.Posts
                if (current?.chat?.id == deleted.chatId) {
                    posts.value = posts.value.filterNot { it.messageId in deleted.ids }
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
        refreshChats(folder)
    }

    fun openChat(chat: ChatItem) {
        screen.value = Screen.Posts(chat)
        posts.value = emptyList()
        postSearch.value = ""
        loadedAllPosts = false
        viewModelScope.launch {
            busy.value = true
            try {
                td.openChat(chat.id)
                val firstPage = td.loadPosts(chat.id, fromMessageId = 0L, limit = 50)
                posts.value = firstPage
                loadedAllPosts = firstPage.size < 50
            } catch (error: Exception) {
                message.value = error.message ?: "Не удалось загрузить публикации"
            } finally {
                busy.value = false
            }
        }
    }

    fun loadMorePosts(chat: ChatItem) {
        if (loadingMorePosts.value || busy.value || loadedAllPosts || postSearch.value.isNotBlank()) return
        val oldestId = posts.value.minOfOrNull { it.messageId } ?: return
        loadingMorePosts.value = true
        viewModelScope.launch {
            try {
                val older = td.loadPosts(chat.id, fromMessageId = oldestId, limit = 50)
                val unique = older.filterNot { item -> posts.value.any { it.messageId == item.messageId } }
                posts.value = (posts.value + unique).distinctBy { it.messageId }.sortedByDescending { it.messageId }
                if (older.size < 50 || unique.isEmpty()) loadedAllPosts = true
            } catch (error: Exception) {
                message.value = error.message ?: "Не удалось загрузить более ранние публикации"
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
                posts.value = if (query.isBlank()) td.loadPosts(chat.id) else td.searchPosts(chat.id, query)
            } catch (error: Exception) {
                if (error !is kotlinx.coroutines.CancellationException) {
                    message.value = error.message ?: "Не удалось выполнить поиск"
                }
            } finally {
                busy.value = false
            }
        }
    }

    fun openPost(post: PostItem, chat: ChatItem) {
        screen.value = Screen.PostDetails(post, chat)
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
            is Screen.Play -> Screen.PostDetails(current.post, current.chat)
            is Screen.PostDetails -> Screen.Posts(current.chat)
            is Screen.Posts -> {
                td.closeChat(current.chat.id)
                Screen.Chats
            }
            Screen.Settings -> Screen.Chats
            Screen.Chats -> Screen.Chats
        }
    }

    fun logout() {
        screen.value = Screen.Chats
        chats.value = emptyList()
        posts.value = emptyList()
        td.logout()
    }
}
