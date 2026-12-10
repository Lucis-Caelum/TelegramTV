package dev.teletv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.util.Locale

private val Accent = Color(0xFF2B5CFF)
private val CardColor = Color(0xFF26262E)

@Composable
fun App(vm: AppViewModel) {
    val auth by vm.td.auth.collectAsState()
    val screen by vm.screen.collectAsState()
    val msg by vm.message.collectAsState()

    LaunchedEffect(msg) {
        if (msg != null) {
            delay(6000)
            vm.message.value = null
        }
    }

    val fullscreen = auth == AuthStep.Ready && screen is Screen.Play
    val frame = if (fullscreen) Modifier.fillMaxSize()
    else Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 32.dp)

    Box(frame) {
        when (val a = auth) {
            AuthStep.Loading -> CenterText("Загрузка…")
            AuthStep.NeedApiKeys -> KeysScreen(vm)
            AuthStep.Phone -> InputScreen(
                title = "Вход в Telegram",
                label = "Номер телефона, например +79991234567",
                type = KeyboardType.Phone,
                secret = false,
                onSubmit = { vm.td.submitPhone(it) },
                extraLabel = "Сменить API-ключи",
                onExtra = { vm.td.resetKeys() }
            )
            AuthStep.Code -> InputScreen(
                title = "Код подтверждения",
                label = "Код из приложения Telegram или SMS",
                type = KeyboardType.Number,
                secret = false,
                onSubmit = { vm.td.submitCode(it) }
            )
            AuthStep.Password -> InputScreen(
                title = "Облачный пароль",
                label = "Пароль двухфакторной защиты",
                type = KeyboardType.Password,
                secret = true,
                onSubmit = { vm.td.submitPassword(it) }
            )
            AuthStep.Ready -> {
                BackHandler(enabled = screen !is Screen.Chats) { vm.back() }
                when (val s = screen) {
                    Screen.Chats -> ChatsScreen(vm)
                    is Screen.Videos -> VideosScreen(vm, s.chat)
                    is Screen.Play -> PlayerScreen(vm.td, s.item)
                }
            }
            is AuthStep.Unsupported -> CenterText("Этот способ входа не поддерживается: ${a.state}")
        }

        msg?.let {
            Text(
                it,
                color = Color(0xFFFF6B6B),
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

@Composable
private fun CenterText(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.titleLarge)
    }
}

/** Строка/кнопка с подсветкой фокуса для управления пультом. */
@Composable
fun FocusRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (focused) Accent else CardColor)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
private fun KeysScreen(vm: AppViewModel) {
    var id by remember { mutableStateOf("") }
    var hash by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Text("API-ключи Telegram", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            "Получите их на my.telegram.org/apps в разделе API development tools. " +
                "Ключи хранятся на устройстве в зашифрованном виде.",
            modifier = Modifier.width(640.dp)
        )
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = id,
            onValueChange = { id = it },
            label = { Text("API ID") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
            modifier = Modifier.width(480.dp)
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = hash,
            onValueChange = { hash = it },
            label = { Text("API Hash") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { vm.saveKeys(id, hash) }),
            modifier = Modifier.width(480.dp)
        )
        Spacer(Modifier.height(16.dp))
        FocusRow(onClick = { vm.saveKeys(id, hash) }, modifier = Modifier.width(480.dp)) {
            Text("Сохранить")
        }
    }
}

@Composable
private fun InputScreen(
    title: String,
    label: String,
    type: KeyboardType,
    secret: Boolean,
    onSubmit: (String) -> Unit,
    extraLabel: String? = null,
    onExtra: (() -> Unit)? = null
) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(label) },
            singleLine = true,
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = type, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onSubmit(text) }),
            modifier = Modifier.width(560.dp).focusRequester(focus)
        )
        Spacer(Modifier.height(16.dp))
        FocusRow(onClick = { onSubmit(text) }, modifier = Modifier.width(560.dp)) { Text("Далее") }
        if (extraLabel != null && onExtra != null) {
            Spacer(Modifier.height(8.dp))
            FocusRow(onClick = onExtra, modifier = Modifier.width(560.dp)) { Text(extraLabel) }
        }
    }
}

@Composable
private fun ChatsScreen(vm: AppViewModel) {
    val chats by vm.chats.collectAsState()
    val busy by vm.busy.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Text("Чаты", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))
        if (busy && chats.isEmpty()) Text("Загрузка…")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(chats, key = { it.id }) { chat ->
                FocusRow(onClick = { vm.openChat(chat) }, modifier = Modifier.fillMaxWidth()) {
                    Text(chat.title, maxLines = 1)
                }
            }
            item {
                FocusRow(onClick = { vm.logout() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Выйти из аккаунта")
                }
            }
        }
    }
}

@Composable
private fun VideosScreen(vm: AppViewModel, chat: ChatItem) {
    val videos by vm.videos.collectAsState()
    val busy by vm.busy.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Text(chat.title, style = MaterialTheme.typography.headlineMedium, maxLines = 1)
        Spacer(Modifier.height(16.dp))
        if (busy && videos.isEmpty()) Text("Загрузка…")
        if (!busy && videos.isEmpty()) Text("Видео в этом чате не найдено")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(videos, key = { it.messageId }) { v ->
                FocusRow(onClick = { vm.play(v, chat) }, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text(v.title, maxLines = 1)
                        val dur = if (v.durationSec > 0) formatDuration(v.durationSec) + " · " else ""
                        Text(dur + formatSize(v.sizeBytes), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

private fun formatDuration(sec: Int): String {
    val h = sec / 3600
    val m = sec % 3600 / 60
    val s = sec % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%d:%02d", m, s)
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1L shl 30 -> String.format(Locale.US, "%.2f ГБ", bytes / (1024.0 * 1024 * 1024))
    else -> String.format(Locale.US, "%.0f МБ", bytes / (1024.0 * 1024))
}
