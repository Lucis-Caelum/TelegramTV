package dev.teletv

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items as columnItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import java.util.Locale

data class TvPalette(
    val background: Color,
    val panel: Color,
    val card: Color,
    val cardFocused: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val border: Color,
)

fun paletteFor(choice: ThemeChoice): TvPalette = when (choice) {
    ThemeChoice.LIGHT -> TvPalette(
        Color(0xFFF2F4F8), Color(0xFFFFFFFF), Color(0xFFE5EAF2), Color(0xFFDCE8FF),
        Color(0xFF141923), Color(0xFF586273), Color(0xFF245DEB), Color(0xFF245DEB)
    )
    ThemeChoice.AMOLED -> TvPalette(
        Color.Black, Color(0xFF080A10), Color(0xFF141722), Color(0xFF202D49),
        Color(0xFFF7F8FC), Color(0xFF9AA4B8), Color(0xFF28A7FF), Color(0xFF28A7FF)
    )
    ThemeChoice.DARK -> TvPalette(
        Color(0xFF080D18), Color(0xFF111827), Color(0xFF1A2537), Color(0xFF263D61),
        Color(0xFFF5F7FC), Color(0xFFA0AEC2), Color(0xFF29A7FF), Color(0xFF29A7FF)
    )
}

@Composable
fun App(vm: AppViewModel, palette: TvPalette) {
    val auth by vm.td.auth.collectAsState()
    val screen by vm.screen.collectAsState()
    val message by vm.message.collectAsState()
    val authStatus by vm.td.authStatus.collectAsState()
    var drawerExpanded by remember { mutableStateOf(true) }

    LaunchedEffect(message) {
        if (message != null) {
            kotlinx.coroutines.delay(6000)
            vm.message.value = null
        }
    }

    BackHandler(enabled = drawerExpanded || screen !is Screen.Chats) {
        if (drawerExpanded) drawerExpanded = false else vm.back()
    }

    Box(Modifier.fillMaxSize().background(palette.background)) {
        when (val state = auth) {
            AuthStep.Loading -> CenterMessage("Подключаемся к Telegram…", palette)
            AuthStep.NeedApiKeys -> CenterMessage("В этой сборке не настроено подключение к Telegram.", palette)
            AuthStep.Phone -> AuthInput(
                "Вход в Telegram",
                "Номер телефона, например +79991234567",
                false,
                "Далее",
                palette
            ) { vm.td.submitPhone(it) }
            AuthStep.Code -> AuthInput(
                "Код подтверждения",
                "Код из Telegram или SMS",
                false,
                "Подтвердить",
                palette
            ) { vm.td.submitCode(it) }
            AuthStep.Password -> AuthInput(
                "Облачный пароль",
                "Пароль двухфакторной защиты",
                true,
                "Войти",
                palette
            ) { vm.td.submitPassword(it) }
            AuthStep.Ready -> {
                if (screen is Screen.Play) {
                    val current = screen as Screen.Play
                    PlayerScreen(vm.td, current.post) { vm.back() }
                } else {
                    Row(Modifier.fillMaxSize()) {
                        if (drawerExpanded) {
                            SideNavigation(
                                vm = vm,
                                palette = palette,
                                modifier = Modifier.width(292.dp).fillMaxHeight(),
                                onClose = { drawerExpanded = false },
                                onSelectFolder = {
                                    drawerExpanded = false
                                    vm.selectFolder(it)
                                },
                                onOpenSettings = {
                                    drawerExpanded = false
                                    vm.screen.value = Screen.Settings
                                }
                            )
                        }
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            when (val current = screen) {
                                Screen.Chats -> ChatHome(
                                    vm, palette,
                                    onOpenChat = {
                                        drawerExpanded = false
                                        vm.openChat(it)
                                    },
                                    onOpenDrawer = { drawerExpanded = true }
                                )
                                is Screen.Posts -> PostsScreen(
                                    vm, current.chat, palette,
                                    onBack = { vm.back() },
                                    onOpenDrawer = { drawerExpanded = true },
                                    onOpenPost = { post ->
                                        if (post.kind == PostKind.VIDEO) vm.play(post, current.chat)
                                        else vm.openPost(post, current.chat)
                                    }
                                )
                                is Screen.PostDetails -> PostDetailsScreen(
                                    vm, current.post, current.chat, palette,
                                    onBack = { vm.back() },
                                    onPlay = { vm.play(current.post, current.chat) }
                                )
                                Screen.Settings -> SettingsScreen(
                                    vm, palette,
                                    onBack = { vm.back() }
                                )
                                is Screen.Play -> Unit
                            }
                        }
                    }
                }
            }
            is AuthStep.Unsupported -> CenterMessage(
                "Этот способ входа пока не поддерживается: ${state.state}",
                palette
            )
        }

        Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            authStatus?.let {
                Text(it, color = palette.muted, fontSize = 14.sp)
            }
            message?.let {
                Text(it, color = Color(0xFFFF7777), fontSize = 15.sp)
            }
        }
    }
}

@Composable
private fun CenterMessage(text: String, palette: TvPalette) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = palette.text, fontSize = 25.sp)
    }
}

@Composable
private fun AuthInput(
    title: String,
    hint: String,
    secret: Boolean,
    buttonLabel: String,
    palette: TvPalette,
    onSubmit: (String) -> Unit
) {
    var value by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().padding(72.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(title, color = palette.text, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(28.dp))
        BasicTextField(
            value = value,
            onValueChange = { value = it },
            singleLine = true,
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            textStyle = TextStyle(color = palette.text, fontSize = 23.sp),
            modifier = Modifier.width(620.dp).background(palette.panel, RoundedCornerShape(14.dp))
                .padding(horizontal = 24.dp, vertical = 22.dp),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) Text(hint, color = palette.muted, fontSize = 21.sp)
                    inner()
                }
            }
        )
        Spacer(Modifier.height(24.dp))
        FocusAction(buttonLabel, palette, Modifier.width(260.dp)) {
            if (value.isNotBlank()) onSubmit(value)
        }
    }
}

@Composable
private fun SideNavigation(
    vm: AppViewModel,
    palette: TvPalette,
    modifier: Modifier = Modifier,
    onClose: () -> Unit,
    onSelectFolder: (ChatFolderItem?) -> Unit,
    onOpenSettings: () -> Unit
) {
    val account by vm.account.collectAsState()
    val paths by vm.td.filePaths.collectAsState()
    val folders by vm.folders.collectAsState()
    val selected by vm.selectedFolder.collectAsState()
    val selectedId = selected?.id
    LaunchedEffect(account.avatarFileId) { vm.td.requestPreview(account.avatarFileId) }
    Column(
        modifier.background(palette.panel).padding(horizontal = 20.dp, vertical = 22.dp)
            .focusGroup(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(account.avatarFileId, account.name, paths, palette, 58.dp)
            Column(Modifier.weight(1f).padding(start = 13.dp)) {
                Text(account.name, color = palette.text, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(
                    account.username.takeIf { it.isNotBlank() }?.let { "@$it" } ?: "Telegram TV",
                    color = palette.muted, fontSize = 13.sp, maxLines = 1
                )
            }
            FocusAction("×", palette, Modifier.size(42.dp), compact = true, onClick = onClose)
        }
        Spacer(Modifier.height(6.dp))
        Text("НАВИГАЦИЯ", color = palette.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        NavItem("⌕", "Поиск", palette, selected = false) { vm.globalSearch.value = "" }
        NavItem("▦", "Все чаты", palette, selected = selectedId == null) { onSelectFolder(null) }
        Text("МОИ ПАПКИ", color = palette.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 12.dp))
        LazyColumn(
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            columnItems(folders, key = { it.id ?: -1 }) { folder ->
                NavItem("▣", folder.title, palette, selected = selectedId == folder.id) {
                    onSelectFolder(folder)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        NavItem("⚙", "Настройки", palette, selected = false, onClick = onOpenSettings)
        NavItem("⇥", "Выйти из аккаунта", palette, selected = false, onClick = { vm.logout() })
        Text("TELEGRAM TV  ·  0.2", color = palette.muted, fontSize = 11.sp,
            modifier = Modifier.padding(start = 8.dp, top = 8.dp))
    }
}

@Composable
private fun NavItem(
    icon: String,
    title: String,
    palette: TvPalette,
    selected: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(if (focused || selected) palette.cardFocused else Color.Transparent)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(icon, color = if (focused || selected) palette.accent else palette.muted, fontSize = 22.sp)
        Text(
            title,
            color = if (focused || selected) palette.text else palette.muted,
            fontSize = 16.sp,
            fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp)
        )
    }
}

@Composable
private fun ChatHome(
    vm: AppViewModel,
    palette: TvPalette,
    onOpenChat: (ChatItem) -> Unit,
    onOpenDrawer: () -> Unit
) {
    val chats by vm.chats.collectAsState()
    val search by vm.globalSearch.collectAsState()
    val busy by vm.busy.collectAsState()
    val selected by vm.selectedFolder.collectAsState()
    val paths by vm.td.filePaths.collectAsState()
    val filtered = remember(chats, search) {
        if (search.isBlank()) chats else chats.filter {
            it.title.contains(search, ignoreCase = true) || it.subtitle.contains(search, ignoreCase = true)
        }
    }
    Column(Modifier.fillMaxSize().padding(start = 34.dp, end = 46.dp, top = 30.dp, bottom = 34.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FocusAction("☰", palette, Modifier.size(52.dp), compact = true, onClick = onOpenDrawer)
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text(selected?.title ?: "Все чаты", color = palette.text, fontSize = 31.sp, fontWeight = FontWeight.Bold)
                Text("Твои каналы и беседы в одном месте", color = palette.muted, fontSize = 15.sp)
            }
            SearchBox(search, { vm.globalSearch.value = it }, palette)
        }
        Spacer(Modifier.height(30.dp))
        when {
            busy && chats.isEmpty() -> CenterMessage("Загружаем чаты…", palette)
            filtered.isEmpty() -> CenterMessage(if (search.isBlank()) "В этой папке пока нет чатов" else "Ничего не найдено", palette)
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                contentPadding = PaddingValues(bottom = 30.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                verticalArrangement = Arrangement.spacedBy(25.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                gridItems(filtered, key = { it.id }) { chat ->
                    ChatCard(chat, vm.td, paths, palette) { onOpenChat(chat) }
                }
            }
        }
    }
}

@Composable
private fun SearchBox(
    value: String,
    onValueChange: (String) -> Unit,
    palette: TvPalette
) {
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val phrase = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!phrase.isNullOrBlank()) onValueChange(phrase)
    }
    Row(
        Modifier.width(470.dp).height(56.dp).clip(RoundedCornerShape(16.dp))
            .background(palette.panel).border(1.dp, palette.border.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("⌕", color = palette.muted, fontSize = 26.sp)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = palette.text, fontSize = 17.sp),
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) Text("Поиск по чатам", color = palette.muted, fontSize = 16.sp)
                    inner()
                }
            }
        )
        FocusAction("🎙", palette, Modifier.size(46.dp), compact = true) {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Что найти?")
            }
            runCatching { voiceLauncher.launch(intent) }
        }
    }
}

@Composable
private fun ChatCard(
    chat: ChatItem,
    td: Td,
    paths: Map<Int, String>,
    palette: TvPalette,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(chat.avatarFileId) { td.requestPreview(chat.avatarFileId) }
    val scale by animateFloatAsState(if (focused) 1.045f else 1f, label = "chat-card-scale")
    Column(
        Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(18.dp))
            .background(if (focused) palette.cardFocused else palette.card)
            .border(if (focused) 2.dp else 1.dp, if (focused) palette.accent else palette.border.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
            .focusable().clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)).background(palette.panel)) {
            if (chat.avatarFileId > 0) {
                AsyncImage(
                    model = paths[chat.avatarFileId],
                    contentDescription = chat.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(chat.title.take(1).uppercase(), color = palette.accent, fontSize = 48.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (chat.unreadCount > 0) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(10.dp)
                        .background(palette.accent, CircleShape).padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(if (chat.unreadCount > 99) "99+" else chat.unreadCount.toString(), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Text(
            chat.title,
            color = palette.text,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 5.dp, end = 5.dp, top = 12.dp)
        )
        Text(
            chat.subtitle.ifBlank { "Канал Telegram" },
            color = palette.muted,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 5.dp, end = 5.dp, top = 4.dp, bottom = 3.dp)
        )
    }
}

@Composable
private fun PostsScreen(
    vm: AppViewModel,
    chat: ChatItem,
    palette: TvPalette,
    onBack: () -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenPost: (PostItem) -> Unit
) {
    val posts by vm.posts.collectAsState()
    val search by vm.postSearch.collectAsState()
    val busy by vm.busy.collectAsState()
    val paths by vm.td.filePaths.collectAsState()
    Column(Modifier.fillMaxSize().padding(start = 38.dp, end = 46.dp, top = 30.dp, bottom = 30.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FocusAction("‹", palette, Modifier.size(54.dp), compact = true, onClick = onBack)
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text(chat.title, color = palette.text, fontSize = 30.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text("Публикации канала", color = palette.muted, fontSize = 15.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SearchBox(
                    value = search,
                    onValueChange = { vm.searchInChat(chat, it) },
                    palette = palette
                )
                FocusAction("☰", palette, Modifier.size(52.dp), compact = true, onClick = onOpenDrawer)
            }
        }
        Spacer(Modifier.height(24.dp))
        when {
            busy && posts.isEmpty() -> CenterMessage("Загружаем публикации…", palette)
            posts.isEmpty() -> CenterMessage(if (search.isBlank()) "В этом чате пока нет публикаций" else "По запросу ничего не найдено", palette)
            else -> TvLazyVerticalGrid(
                columns = TvGridCells.Fixed(3),
                contentPadding = PaddingValues(bottom = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                gridItems(posts, key = { it.messageId }) { post ->
                    PostCard(post, vm.td, paths, palette) { onOpenPost(post) }
                }
            }
        }
    }
}

@Composable
private fun PostCard(
    post: PostItem,
    td: Td,
    paths: Map<Int, String>,
    palette: TvPalette,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(post.previewFileId) { td.requestPreview(post.previewFileId) }
    val scale by animateFloatAsState(if (focused) 1.035f else 1f, label = "post-card-scale")
    Column(
        Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(18.dp))
            .background(if (focused) palette.cardFocused else palette.card)
            .border(if (focused) 2.dp else 1.dp, if (focused) palette.accent else palette.border.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            .focusable().clickable(onClick = onClick)
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(palette.panel)) {
            if (post.previewFileId > 0 && paths[post.previewFileId] != null) {
                AsyncImage(
                    model = paths[post.previewFileId],
                    contentDescription = post.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        when (post.kind) { PostKind.VIDEO -> "▶"; PostKind.PHOTO -> "▧"; PostKind.TEXT -> "T"; PostKind.FILE -> "▤" },
                        color = palette.accent,
                        fontSize = 44.sp
                    )
                }
            }
            if (post.kind == PostKind.VIDEO) {
                Box(Modifier.align(Alignment.BottomEnd).padding(10.dp).background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(7.dp)).padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Text(formatDuration(post.durationSec), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Column(Modifier.padding(horizontal = 17.dp, vertical = 14.dp)) {
            Text(post.title, color = palette.text, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (post.text.isNotBlank()) {
                Text(post.text, color = palette.muted, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
            }
            if (post.sizeBytes > 0) {
                Text(formatSize(post.sizeBytes), color = palette.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 7.dp))
            }
        }
    }
}

@Composable
private fun PostDetailsScreen(
    vm: AppViewModel,
    post: PostItem,
    chat: ChatItem,
    palette: TvPalette,
    onBack: () -> Unit,
    onPlay: () -> Unit
) {
    val paths by vm.td.filePaths.collectAsState()
    LaunchedEffect(post.previewFileId) { vm.td.requestPreview(post.previewFileId) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 70.dp, vertical = 38.dp)
    ) {
        FocusAction("‹  Назад к ленте", palette, Modifier.width(230.dp), compact = true, onClick = onBack)
        Spacer(Modifier.height(24.dp))
        Text(chat.title, color = palette.muted, fontSize = 16.sp)
        Text(post.title, color = palette.text, fontSize = 34.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
        Text(formatDate(post.date), color = palette.muted, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
        if (post.previewFileId > 0) {
            AsyncImage(
                model = paths[post.previewFileId],
                contentDescription = post.title,
                contentScale = ContentScale.Fit,
                modifier = Modifier.padding(top = 28.dp).width(760.dp).height(420.dp).clip(RoundedCornerShape(16.dp))
            )
        }
        if (post.text.isNotBlank()) {
            Text(post.text, color = palette.text, fontSize = 24.sp, lineHeight = 34.sp, modifier = Modifier.width(1120.dp).padding(top = 28.dp))
        }
        if (post.kind == PostKind.VIDEO) {
            Spacer(Modifier.height(28.dp))
            FocusAction("▶  Смотреть видео", palette, Modifier.width(280.dp), onClick = onPlay)
        }
        Spacer(Modifier.height(80.dp))
    }
}

@Composable
private fun SettingsScreen(vm: AppViewModel, palette: TvPalette, onBack: () -> Unit) {
    val current by vm.theme.collectAsState()
    Column(Modifier.fillMaxSize().padding(start = 70.dp, top = 44.dp)) {
        FocusAction("‹  Назад", palette, Modifier.width(180.dp), compact = true, onClick = onBack)
        Text("Настройки", color = palette.text, fontSize = 34.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 28.dp))
        Text("Оформление", color = palette.muted, fontSize = 18.sp, modifier = Modifier.padding(top = 10.dp, bottom = 24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            ThemeCard("Тёмная", "Комфортная для вечернего просмотра", ThemeChoice.DARK, current, palette) { vm.setTheme(it) }
            ThemeCard("Светлая", "Светлый интерфейс", ThemeChoice.LIGHT, current, palette) { vm.setTheme(it) }
            ThemeCard("AMOLED", "Чёрный фон для OLED-экранов", ThemeChoice.AMOLED, current, palette) { vm.setTheme(it) }
        }
    }
}

@Composable
private fun ThemeCard(
    title: String,
    description: String,
    choice: ThemeChoice,
    current: ThemeChoice,
    palette: TvPalette,
    onClick: (ThemeChoice) -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.04f else 1f, label = "theme-card-scale")
    Column(
        Modifier.width(280.dp).graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(16.dp))
            .background(if (focused || current == choice) palette.cardFocused else palette.card)
            .border(if (focused || current == choice) 2.dp else 1.dp, if (focused || current == choice) palette.accent else palette.border, RoundedCornerShape(16.dp))
            .focusable().clickable { onClick(choice) }
            .padding(20.dp)
    ) {
        Text(if (current == choice) "✓  $title" else title, color = palette.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(description, color = palette.muted, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
    }
}

@Composable
private fun Avatar(
    fileId: Int,
    name: String,
    paths: Map<Int, String>,
    palette: TvPalette,
    size: androidx.compose.ui.unit.Dp
) {
    Box(Modifier.size(size).clip(CircleShape).background(palette.card), contentAlignment = Alignment.Center) {
        if (fileId > 0 && paths[fileId] != null) {
            AsyncImage(model = paths[fileId], contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(name.take(1).uppercase(), color = palette.accent, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun FocusAction(
    label: String,
    palette: TvPalette,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.06f else 1f, label = "focus-action-scale")
    Box(
        modifier.graphicsLayer { scaleX = scale; scaleY = scale }
            .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(13.dp))
            .background(if (focused) palette.cardFocused else palette.card)
            .border(if (focused) 2.dp else 1.dp, if (focused) palette.accent else palette.border.copy(alpha = 0.42f), RoundedCornerShape(13.dp))
            .focusable().clickable(onClick = onClick)
            .padding(horizontal = if (compact) 10.dp else 18.dp, vertical = if (compact) 8.dp else 15.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (focused) palette.text else palette.muted, fontSize = if (compact) 17.sp else 18.sp, fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
    }
}

private fun formatDuration(seconds: Int): String {
    val minutes = seconds.coerceAtLeast(0) / 60
    val secs = seconds.coerceAtLeast(0) % 60
    val hours = minutes / 60
    return if (hours > 0) String.format(Locale.US, "%d:%02d:%02d", hours, minutes % 60, secs)
    else String.format(Locale.US, "%d:%02d", minutes, secs)
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> String.format(Locale.US, "%.1f ГБ", bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024 -> String.format(Locale.US, "%.0f МБ", bytes / (1024.0 * 1024))
    else -> String.format(Locale.US, "%.0f КБ", bytes / 1024.0)
}

private fun formatDate(timestamp: Int): String = runCatching {
    java.text.SimpleDateFormat("dd MMMM yyyy · HH:mm", Locale("ru")).format(java.util.Date(timestamp * 1000L))
}.getOrDefault("")
