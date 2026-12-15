package dev.teletv

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items as columnItems
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.distinctUntilChanged
import java.text.SimpleDateFormat
import java.util.Date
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
        Color(0xFFF3F6FB), Color(0xFFFFFFFF), Color(0xFFE6ECF5), Color(0xFFD8E7FF),
        Color(0xFF142033), Color(0xFF53647A), Color(0xFF087ED5), Color(0xFF168FE5)
    )
    ThemeChoice.AMOLED -> TvPalette(
        Color.Black, Color(0xFF080B11), Color(0xFF151B26), Color(0xFF1E304B),
        Color(0xFFF7F9FC), Color(0xFFA1ADBE), Color(0xFF27A9F5), Color(0xFF27A9F5)
    )
    ThemeChoice.DARK -> TvPalette(
        Color(0xFF07111F), Color(0xFF101E30), Color(0xFF1B2B40), Color(0xFF263F5F),
        Color(0xFFF5F8FC), Color(0xFFA6B5C8), Color(0xFF2AA8F2), Color(0xFF2AA8F2)
    )
}

@Composable
fun App(vm: AppViewModel, palette: TvPalette) {
    val auth by vm.td.auth.collectAsState()
    val screen by vm.screen.collectAsState()
    val message by vm.message.collectAsState()
    val authStatus by vm.td.authStatus.collectAsState()
    var drawerExpanded by remember { mutableStateOf(true) }
    val searchFocusRequester = remember { FocusRequester() }
    val drawerFocusRequester = remember { FocusRequester() }
    val uiScope = rememberCoroutineScope()

    LaunchedEffect(drawerExpanded, auth) {
        if (drawerExpanded && auth is AuthStep.Ready && screen !is Screen.Play) {
            delay(100)
            runCatching { drawerFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(message) {
        val current = message
        if (current != null) {
            delay(6500)
            if (vm.message.value == current) vm.message.value = null
        }
    }

    BackHandler(enabled = drawerExpanded || screen !is Screen.Chats) {
        if (drawerExpanded) drawerExpanded = false else vm.back()
    }

    Box(Modifier.fillMaxSize().background(palette.background)) {
        when (val state = auth) {
            AuthStep.Loading -> StartupScreen(palette)
            AuthStep.NeedApiKeys -> CenterMessage("В этой сборке не настроено подключение к Telegram.", palette)
            AuthStep.Phone -> AuthInput("Вход в Telegram", "Номер телефона, например +79991234567", false, "Далее", palette) {
                vm.td.submitPhone(it)
            }
            AuthStep.Code -> AuthInput("Код подтверждения", "Код из Telegram или SMS", false, "Подтвердить", palette) {
                vm.td.submitCode(it)
            }
            AuthStep.Password -> AuthInput("Облачный пароль", "Пароль двухфакторной защиты", true, "Войти", palette) {
                vm.td.submitPassword(it)
            }
            is AuthStep.Qr -> CenterMessage("Подтверди вход по QR-коду на экране авторизации.", palette)
            AuthStep.Ready -> {
                if (screen is Screen.Play) {
                    val current = screen as Screen.Play
                    PlayerScreen(vm.td, current.post) { vm.back() }
                } else {
                    Row(Modifier.fillMaxSize()) {
                        AnimatedVisibility(
                            visible = drawerExpanded,
                            enter = slideInHorizontally(initialOffsetX = { -it }) +
                                expandHorizontally(expandFrom = Alignment.Start) + fadeIn(),
                            exit = slideOutHorizontally(targetOffsetX = { -it }) +
                                shrinkHorizontally(shrinkTowards = Alignment.Start) + fadeOut()
                        ) {
                            SideNavigation(
                                vm = vm,
                                palette = palette,
                                modifier = Modifier.width(292.dp).fillMaxHeight(),
                                firstItemFocus = drawerFocusRequester,
                                onSearch = {
                                    drawerExpanded = false
                                    vm.globalSearch.value = ""
                                    vm.screen.value = Screen.Chats
                                    uiScope.launch {
                                        delay(180)
                                        runCatching { searchFocusRequester.requestFocus() }
                                    }
                                },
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
                                    vm = vm,
                                    palette = palette,
                                    searchFocusRequester = searchFocusRequester,
                                    onToggleDrawer = { drawerExpanded = !drawerExpanded },
                                    onGridFocus = { if (drawerExpanded) drawerExpanded = false },
                                    onOpenChat = { vm.openChat(it) }
                                )
                                is Screen.Posts -> PostsScreen(
                                    vm = vm,
                                    chat = current.chat,
                                    palette = palette,
                                    searchFocusRequester = searchFocusRequester,
                                    onBack = { vm.back() },
                                    onToggleDrawer = { drawerExpanded = !drawerExpanded },
                                    onGridFocus = { if (drawerExpanded) drawerExpanded = false },
                                    onOpenPost = { post ->
                                        if (post.kind == PostKind.VIDEO) vm.play(post, current.chat)
                                        else vm.openPost(post, current.chat)
                                    }
                                )
                                is Screen.PostDetails -> PostDetailsScreen(
                                    vm = vm,
                                    post = current.post,
                                    chat = current.chat,
                                    palette = palette,
                                    onBack = { vm.back() },
                                    onPlay = { vm.play(current.post, current.chat) }
                                )
                                is Screen.Gallery -> MediaGalleryScreen(
                                    vm, current.items, current.caption, current.chat, palette, current.startIndex
                                ) { vm.back() }
                                is Screen.Document -> DocumentViewerScreen(vm, current.post, current.chat, palette) { vm.back() }
                                is Screen.Comments -> DesktopCommentsScreen(vm, current.post, current.chat, palette)
                                Screen.Profile -> ProfileScreen(vm, palette) { vm.back() }
                                Screen.Downloads -> DownloadsScreen(vm, palette) { vm.back() }
                                Screen.Settings -> SettingsScreen(vm, palette) { vm.back() }
                                is Screen.Play -> Unit
                            }
                        }
                    }
                }
            }
            is AuthStep.Unsupported -> CenterMessage("Этот способ входа пока не поддерживается: ${state.state}", palette)
        }

        Column(
            Modifier.align(Alignment.BottomCenter).padding(horizontal = 24.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            authStatus?.let { Text(it, color = palette.muted, fontSize = 14.sp, maxLines = 2) }
            message?.let { Text(it, color = Color(0xFFFF7777), fontSize = 15.sp, maxLines = 2) }
        }
    }
}

@Composable
private fun StartupScreen(palette: TvPalette) {
    Column(
        Modifier.fillMaxSize().background(palette.background),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier.size(112.dp).clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF168CE2)),
            contentAlignment = Alignment.Center
        ) {
            Text("➤", color = Color.White, fontSize = 66.sp, fontWeight = FontWeight.Bold)
        }
        Text("Telegram TV", color = palette.text, fontSize = 27.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 22.dp))
        Text("Подключаемся к Telegram…", color = palette.muted, fontSize = 16.sp,
            modifier = Modifier.padding(top = 8.dp))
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
        Modifier.fillMaxSize().padding(horizontal = 72.dp, vertical = 56.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(title, color = palette.text, fontSize = 36.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(28.dp))
        BasicTextField(
            value = value,
            onValueChange = { value = it },
            singleLine = true,
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            textStyle = TextStyle(color = palette.text, fontSize = 24.sp),
            modifier = Modifier.widthIn(min = 420.dp, max = 650.dp).fillMaxWidth()
                .clip(RoundedCornerShape(14.dp)).background(palette.panel)
                .padding(horizontal = 24.dp, vertical = 22.dp),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) Text(hint, color = palette.muted, fontSize = 21.sp)
                    inner()
                }
            }
        )
        Spacer(Modifier.height(24.dp))
        FocusAction(buttonLabel, palette, Modifier.width(270.dp)) {
            if (value.isNotBlank()) onSubmit(value)
        }
    }
}

@Composable
private fun SideNavigation(
    vm: AppViewModel,
    palette: TvPalette,
    modifier: Modifier = Modifier,
    firstItemFocus: FocusRequester,
    onSearch: () -> Unit,
    onSelectFolder: (ChatFolderItem?) -> Unit,
    onOpenSettings: () -> Unit
) {
    val account by vm.account.collectAsState()
    val paths by vm.td.filePaths.collectAsState()
    val folders by vm.folders.collectAsState()
    val selected by vm.selectedFolder.collectAsState()

    LaunchedEffect(account.avatarFileId) { vm.td.requestPreview(account.avatarFileId) }

    LazyColumn(
        modifier = modifier.background(palette.panel).focusGroup(),
        contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        item(key = "profile") {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Avatar(account.avatarFileId, account.name, paths, palette, 58.dp)
                Column(Modifier.weight(1f).padding(start = 13.dp)) {
                    Text(account.name, color = palette.text, fontSize = 18.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        account.username.takeIf { it.isNotBlank() }?.let { "@$it" } ?: "Telegram TV",
                        color = palette.muted, fontSize = 13.sp, maxLines = 1
                    )
                }
            }
        }
        item(key = "nav-heading") {
            SectionLabel("НАВИГАЦИЯ", palette, Modifier.padding(start = 9.dp, top = 4.dp, bottom = 5.dp))
        }
        item(key = "search") {
            NavItem("⌕", "Поиск", palette, selected = false, onClick = onSearch)
        }
        item(key = "all-chats") {
            NavItem(
                "▦", "Все чаты", palette, selected = selected == null,
                focusRequester = firstItemFocus,
                onClick = { onSelectFolder(null) }
            )
        }
        item(key = "folders-heading") {
            SectionLabel("МОИ ПАПКИ", palette, Modifier.padding(start = 9.dp, top = 15.dp, bottom = 5.dp))
        }
        if (folders.isEmpty()) {
            item(key = "folders-empty") {
                Text("Пользовательских папок нет", color = palette.muted, fontSize = 14.sp,
                    modifier = Modifier.padding(start = 10.dp, top = 2.dp, bottom = 6.dp))
            }
        } else {
            columnItems(folders, key = { "folder-${it.id}" }) { folder ->
                NavItem(
                    "▣", folder.title, palette,
                    selected = selected?.id == folder.id,
                    onClick = { onSelectFolder(folder) }
                )
            }
        }
        item(key = "settings") {
            Spacer(Modifier.height(22.dp))
            NavItem("⚙", "Настройки", palette, selected = false, onClick = onOpenSettings)
        }
        item(key = "logout") {
            NavItem("⇥", "Выйти из аккаунта", palette, selected = false, onClick = { vm.logout() })
        }
        item(key = "version") {
            Text("TELEGRAM TV  ·  0.3.2", color = palette.muted, fontSize = 11.sp,
                modifier = Modifier.padding(start = 9.dp, top = 12.dp))
        }
    }
}

@Composable
private fun SectionLabel(text: String, palette: TvPalette, modifier: Modifier = Modifier) {
    Text(
        text, color = palette.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        letterSpacing = 0.7.sp, modifier = modifier
    )
}

@Composable
private fun NavItem(
    icon: String,
    title: String,
    palette: TvPalette,
    selected: Boolean,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val highlighted = focused || selected
    val scale by animateFloatAsState(if (focused) 1.025f else 1f, label = "navigation-focus")
    Row(
        Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }
            .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(12.dp))
            .background(if (highlighted) palette.cardFocused else Color.Transparent)
            .border(if (focused) 2.dp else 1.dp, if (focused) palette.accent else Color.Transparent, RoundedCornerShape(12.dp))
            .focusable().clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(icon, color = if (highlighted) palette.accent else palette.muted, fontSize = 22.sp)
        Text(
            title,
            color = if (highlighted) palette.text else palette.muted,
            fontSize = 17.sp,
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 13.dp)
        )
    }
}

@Composable
private fun ChatHome(
    vm: AppViewModel,
    palette: TvPalette,
    searchFocusRequester: FocusRequester,
    onToggleDrawer: () -> Unit,
    onGridFocus: () -> Unit,
    onOpenChat: (ChatItem) -> Unit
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

    Column(
        Modifier.fillMaxSize().padding(start = 34.dp, end = 40.dp, top = 30.dp, bottom = 30.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FocusAction("☰", palette, Modifier.size(54.dp), compact = true, onClick = onToggleDrawer)
            Column(Modifier.width(270.dp).padding(start = 16.dp, end = 14.dp)) {
                Text(
                    selected?.title ?: "Все чаты",
                    color = palette.text, fontSize = 31.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                )
                Text(
                    "Каналы и беседы",
                    color = palette.muted, fontSize = 15.sp,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                )
            }
            SearchBox(
                value = search,
                onValueChange = { vm.globalSearch.value = it },
                palette = palette,
                hint = "Поиск по чатам",
                modifier = Modifier.weight(1f),
                focusRequester = searchFocusRequester
            )
        }
        Spacer(Modifier.height(28.dp))
        when {
            busy && chats.isEmpty() -> CenterMessage("Загружаем чаты…", palette)
            filtered.isEmpty() -> CenterMessage(
                if (search.isBlank()) "В этой папке пока нет чатов" else "Ничего не найдено",
                palette
            )
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 205.dp),
                contentPadding = PaddingValues(start = 3.dp, end = 10.dp, top = 3.dp, bottom = 30.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
                modifier = Modifier.fillMaxSize().onFocusChanged { if (it.hasFocus) onGridFocus() }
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
    palette: TvPalette,
    hint: String,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null
) {
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val phrase = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!phrase.isNullOrBlank()) onValueChange(phrase)
    }

    Row(
        modifier.height(58.dp).clip(RoundedCornerShape(15.dp))
            .background(palette.panel)
            .border(1.dp, palette.border.copy(alpha = 0.7f), RoundedCornerShape(15.dp))
            .padding(start = 16.dp, end = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("⌕", color = palette.muted, fontSize = 25.sp)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = palette.text, fontSize = 18.sp),
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp)
                .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) Text(hint, color = palette.muted, fontSize = 17.sp)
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
    val scale by animateFloatAsState(if (focused) 1.035f else 1f, label = "chat-card-scale")

    Column(
        Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(17.dp))
            .background(if (focused) palette.cardFocused else palette.card)
            .border(if (focused) 2.dp else 1.dp, if (focused) palette.accent else palette.border.copy(alpha = 0.45f), RoundedCornerShape(17.dp))
            .focusable().clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(11.dp)).background(palette.panel)
        ) {
            if (chat.avatarFileId > 0 && paths[chat.avatarFileId] != null) {
                AsyncImage(
                    model = paths[chat.avatarFileId],
                    contentDescription = chat.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                InitialsAvatar(chat.title, palette, Modifier.fillMaxSize(), 36.sp)
            }
            if (chat.unreadCount > 0) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(9.dp)
                        .background(palette.accent, CircleShape)
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(
                        if (chat.unreadCount > 99) "99+" else chat.unreadCount.toString(),
                        color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Text(
            chat.title,
            color = palette.text, fontSize = 18.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 5.dp, end = 5.dp, top = 12.dp)
        )
        Text(
            chat.subtitle.ifBlank { "Telegram" },
            color = palette.muted, fontSize = 13.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 5.dp, end = 5.dp, top = 4.dp, bottom = 3.dp)
        )
    }
}

@Composable
private fun PostsScreen(
    vm: AppViewModel,
    chat: ChatItem,
    palette: TvPalette,
    searchFocusRequester: FocusRequester,
    onBack: () -> Unit,
    onToggleDrawer: () -> Unit,
    onGridFocus: () -> Unit,
    onOpenPost: (PostItem) -> Unit
) {
    val posts by vm.posts.collectAsState()
    val search by vm.postSearch.collectAsState()
    val busy by vm.busy.collectAsState()
    val loadingMore by vm.loadingMorePosts.collectAsState()
    val paths by vm.td.filePaths.collectAsState()
    val gridState = rememberLazyGridState()

    LaunchedEffect(gridState, posts.size, search) {
        if (search.isNotBlank()) return@LaunchedEffect
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .distinctUntilChanged()
            .collect { lastVisible ->
                if (posts.isNotEmpty() && lastVisible >= posts.size - 6) {
                    vm.loadMorePosts(chat)
                }
            }
    }

    Column(
        Modifier.fillMaxSize().padding(start = 34.dp, end = 40.dp, top = 30.dp, bottom = 28.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FocusAction("‹", palette, Modifier.size(54.dp), compact = true, onClick = onBack)
            Column(Modifier.width(265.dp).padding(start = 15.dp, end = 14.dp)) {
                Text(
                    chat.title, color = palette.text, fontSize = 29.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                )
                Text("Публикации канала", color = palette.muted, fontSize = 15.sp, maxLines = 1)
            }
            SearchBox(
                value = search,
                onValueChange = { vm.searchInChat(chat, it) },
                palette = palette,
                hint = "Поиск в канале",
                modifier = Modifier.weight(1f),
                focusRequester = searchFocusRequester
            )
            Spacer(Modifier.width(12.dp))
            FocusAction("☰", palette, Modifier.size(54.dp), compact = true, onClick = onToggleDrawer)
        }
        Spacer(Modifier.height(24.dp))
        when {
            busy && posts.isEmpty() -> CenterMessage("Загружаем публикации…", palette)
            posts.isEmpty() -> CenterMessage(
                if (search.isBlank()) "В этом чате пока нет публикаций" else "По запросу ничего не найдено",
                palette
            )
            else -> {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(minSize = 285.dp),
                    contentPadding = PaddingValues(start = 3.dp, end = 10.dp, top = 3.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                    modifier = Modifier.fillMaxSize().onFocusChanged { if (it.hasFocus) onGridFocus() }
                ) {
                    gridItems(posts, key = { it.messageId }) { post ->
                        PostCard(post, vm.td, paths, palette) { onOpenPost(post) }
                    }
                    if (loadingMore) {
                        item(key = "loading-more") {
                            Text("Загружаем более ранние публикации…", color = palette.muted,
                                fontSize = 14.sp, modifier = Modifier.padding(18.dp))
                        }
                    }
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
    val scale by animateFloatAsState(if (focused) 1.025f else 1f, label = "post-card-scale")
    val hasPreview = post.previewFileId > 0 && paths[post.previewFileId] != null

    Column(
        Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(17.dp))
            .background(if (focused) palette.cardFocused else palette.card)
            .border(if (focused) 2.dp else 1.dp, if (focused) palette.accent else palette.border.copy(alpha = 0.45f), RoundedCornerShape(17.dp))
            .focusable().clickable(onClick = onClick)
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                .background(palette.panel)
        ) {
            if (hasPreview) {
                AsyncImage(
                    model = paths[post.previewFileId],
                    contentDescription = post.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (post.kind == PostKind.TEXT && post.text.isNotBlank()) {
                Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.Center) {
                    Text(post.title, color = palette.text, fontSize = 20.sp,
                        fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(post.text, color = palette.muted, fontSize = 15.sp,
                        maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                }
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        when (post.kind) {
                            PostKind.VIDEO -> "▶"
                            PostKind.PHOTO -> "▧"
                            PostKind.TEXT -> "T"
                            PostKind.AUDIO -> "♫"
                            PostKind.STICKER -> "✦"
                            PostKind.FILE -> "▤"
                            PostKind.OTHER -> "•"
                        },
                        color = palette.accent,
                        fontSize = 52.sp
                    )
                }
            }
            if (post.kind == PostKind.VIDEO && post.durationSec > 0) {
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(10.dp)
                        .background(Color.Black.copy(alpha = 0.78f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text(formatDuration(post.durationSec), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 13.dp)) {
            Text(
                post.title.ifBlank { "Публикация" },
                color = palette.text, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            if (post.text.isNotBlank() && post.kind != PostKind.TEXT) {
                Text(
                    post.text, color = palette.muted, fontSize = 14.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(formatDate(post.date), color = palette.muted, fontSize = 12.sp, maxLines = 1)
                if (post.sizeBytes > 0L) {
                    Text(formatSize(post.sizeBytes), color = palette.muted, fontSize = 12.sp, maxLines = 1)
                }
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
            .padding(horizontal = 60.dp, vertical = 32.dp)
    ) {
        FocusAction("‹  Назад к ленте", palette, Modifier.width(245.dp), compact = true, onClick = onBack)
        Spacer(Modifier.height(22.dp))
        Text(chat.title, color = palette.muted, fontSize = 16.sp)
        Text(post.title, color = palette.text, fontSize = 34.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 7.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            Text(formatDate(post.date), color = palette.muted, fontSize = 14.sp)
            if (post.sizeBytes > 0L) {
                Text("  ·  ${formatSize(post.sizeBytes)}", color = palette.muted, fontSize = 14.sp)
            }
        }
        if (post.previewFileId > 0 && paths[post.previewFileId] != null) {
            AsyncImage(
                model = paths[post.previewFileId],
                contentDescription = post.title,
                contentScale = ContentScale.Fit,
                modifier = Modifier.padding(top = 26.dp).widthIn(max = 880.dp).fillMaxWidth()
                    .height(430.dp).clip(RoundedCornerShape(15.dp))
            )
        }
        if (post.text.isNotBlank()) {
            Text(
                post.text, color = palette.text, fontSize = 23.sp, lineHeight = 34.sp,
                modifier = Modifier.widthIn(max = 1120.dp).fillMaxWidth().padding(top = 25.dp)
            )
        }
        if (post.kind == PostKind.VIDEO) {
            Spacer(Modifier.height(25.dp))
            FocusAction("▶  Смотреть видео", palette, Modifier.width(290.dp), onClick = onPlay)
        }
        Spacer(Modifier.height(75.dp))
    }
}

@Composable
private fun SettingsScreen(vm: AppViewModel, palette: TvPalette, onBack: () -> Unit) {
    val current by vm.theme.collectAsState()
    Column(Modifier.fillMaxSize().padding(start = 60.dp, top = 35.dp)) {
        FocusAction("‹  Назад", palette, Modifier.width(190.dp), compact = true, onClick = onBack)
        Text("Настройки", color = palette.text, fontSize = 35.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 28.dp))
        Text("Оформление", color = palette.muted, fontSize = 18.sp,
            modifier = Modifier.padding(top = 9.dp, bottom = 22.dp))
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
    val highlighted = focused || current == choice
    val scale by animateFloatAsState(if (focused) 1.025f else 1f, label = "theme-card-scale")
    Column(
        Modifier.width(290.dp).graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(16.dp))
            .background(if (highlighted) palette.cardFocused else palette.card)
            .border(if (highlighted) 2.dp else 1.dp, if (highlighted) palette.accent else palette.border, RoundedCornerShape(16.dp))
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
    size: Dp
) {
    Box(Modifier.size(size).clip(CircleShape).background(palette.card), contentAlignment = Alignment.Center) {
        if (fileId > 0 && paths[fileId] != null) {
            AsyncImage(model = paths[fileId], contentDescription = name,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            InitialsAvatar(name, palette, Modifier.fillMaxSize(), 22.sp)
        }
    }
}

@Composable
private fun InitialsAvatar(name: String, palette: TvPalette, modifier: Modifier = Modifier, fontSize: androidx.compose.ui.unit.TextUnit = 36.sp) {
    val colors = listOf(
        Color(0xFF167FCB), Color(0xFF6A5ACD), Color(0xFF008C83), Color(0xFFB05A88),
        Color(0xFF9A6A22), Color(0xFF386A9A), Color(0xFF657D35), Color(0xFF8A5860)
    )
    val initials = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        .take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("").ifBlank { "T" }
    val color = colors[Math.floorMod(name.hashCode(), colors.size)]
    Box(modifier.background(color), contentAlignment = Alignment.Center) {
        Text(initials, color = Color.White, fontSize = fontSize, fontWeight = FontWeight.Bold, maxLines = 1)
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
    val scale by animateFloatAsState(if (focused) 1.045f else 1f, label = "focus-action-scale")
    Box(
        modifier.graphicsLayer { scaleX = scale; scaleY = scale }
            .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(12.dp))
            .background(if (focused) palette.cardFocused else palette.card)
            .border(if (focused) 2.dp else 1.dp, if (focused) palette.accent else palette.border.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .focusable().clickable(onClick = onClick)
            .padding(horizontal = if (compact) 10.dp else 18.dp, vertical = if (compact) 8.dp else 15.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (focused) palette.text else palette.muted,
            fontSize = if (compact) 17.sp else 18.sp,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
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
    SimpleDateFormat("dd MMM yyyy · HH:mm", Locale("ru")).format(Date(timestamp * 1000L))
}.getOrDefault("")
