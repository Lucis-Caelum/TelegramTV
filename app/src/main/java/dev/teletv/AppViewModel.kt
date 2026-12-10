package dev.teletv

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Chats : Screen
    data class Videos(val chat: ChatItem) : Screen
    data class Play(val item: VideoEntry, val chat: ChatItem) : Screen
}

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val secrets = Secrets(app)
    val td = Td(app, secrets)

    val screen = MutableStateFlow<Screen>(Screen.Chats)
    val chats = MutableStateFlow<List<ChatItem>>(emptyList())
    val videos = MutableStateFlow<List<VideoEntry>>(emptyList())
    val busy = MutableStateFlow(false)
    val message = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch { td.errors.collect { message.value = it } }
        viewModelScope.launch {
            td.auth.collect { if (it is AuthStep.Ready) refreshChats() }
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

    private fun refreshChats() {
        viewModelScope.launch {
            busy.value = true
            try {
                chats.value = td.loadChats()
            } catch (e: Exception) {
                message.value = e.message ?: "Не удалось загрузить чаты"
            } finally {
                busy.value = false
            }
        }
    }

    fun openChat(chat: ChatItem) {
        screen.value = Screen.Videos(chat)
        videos.value = emptyList()
        viewModelScope.launch {
            busy.value = true
            try {
                videos.value = td.loadVideos(chat.id)
            } catch (e: Exception) {
                message.value = e.message ?: "Не удалось загрузить видео"
            } finally {
                busy.value = false
            }
        }
    }

    fun play(item: VideoEntry, chat: ChatItem) {
        screen.value = Screen.Play(item, chat)
    }

    fun back() {
        screen.value = when (val s = screen.value) {
            is Screen.Play -> Screen.Videos(s.chat)
            else -> Screen.Chats
        }
    }

    fun logout() {
        screen.value = Screen.Chats
        chats.value = emptyList()
        td.logout()
    }
}
