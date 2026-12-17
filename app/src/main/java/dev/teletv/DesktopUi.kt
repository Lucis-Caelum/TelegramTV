package dev.teletv

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun DesktopApp(vm: AppViewModel, palette: TvPalette) {
    ProvideTvScale {
        DesktopAppContent(vm, palette)
    }
}

@Composable
private fun DesktopAppContent(vm: AppViewModel, palette: TvPalette) {
    val auth by vm.td.auth.collectAsState()
    val screen by vm.screen.collectAsState()
    val message by vm.message.collectAsState()
    val authStatus by vm.td.authStatus.collectAsState()

    BackHandler(enabled = screen !is Screen.Chats && auth == AuthStep.Ready) {
        vm.back()
    }

    LaunchedEffect(message) {
        val current = message
        if (current != null) {
            delay(7000)
            if (vm.message.value == current) vm.message.value = null
        }
    }

    Box(Modifier.fillMaxSize().background(palette.background)) {
        when (val state = auth) {
            AuthStep.Loading -> StartupScreen(palette)
            AuthStep.NeedApiKeys -> NoticeScreen(
                "В этой сборке не настроено подключение к Telegram.",
                palette
            )
            AuthStep.Phone -> PhoneLoginScreen(
                palette = palette,
                qrLink = null,
                onSubmitPhone = { vm.td.submitPhone(it) },
                onRequestQr = { vm.td.requestQrAuthentication() }
            )
            is AuthStep.Qr -> PhoneLoginScreen(
                palette = palette,
                qrLink = state.link,
                onSubmitPhone = { vm.td.submitPhone(it) },
                onRequestQr = { vm.td.requestQrAuthentication() }
            )
            AuthStep.Code -> AuthInputScreen(
                "Код подтверждения",
                "Код из Telegram или SMS",
                false,
                "Подтвердить",
                palette,
                keyboardType = KeyboardType.NumberPassword
            ) { vm.td.submitCode(it) }
            AuthStep.Password -> AuthInputScreen(
                "Облачный пароль",
                "Пароль двухфакторной защиты",
                true,
                "Войти",
                palette,
                keyboardType = KeyboardType.Password
            ) { vm.td.submitPassword(it) }
            AuthStep.Ready -> when (val current = screen) {
                Screen.Chats -> DesktopShell(vm, null, palette)
                is Screen.Posts -> DesktopShell(vm, current.chat, palette)
                is Screen.PostDetails -> PostDetailsSheet(vm, current.post, current.chat, palette)
                is Screen.Gallery -> MediaGalleryScreen(
                    vm, current.items, current.caption, current.chat, palette, current.startIndex
                ) { vm.back() }
                is Screen.Document -> DocumentViewerScreen(vm, current.post, current.chat, palette) { vm.back() }
                is Screen.Play -> PlayerScreen(
                    vm.td, current.post,
                    autoPlay = vm.autoPlayVideos.value,
                    lowMemory = vm.lowMemoryPlayback.value
                ) { vm.back() }
                is Screen.Comments -> DesktopCommentsScreen(vm, current.post, current.chat, palette)
                Screen.Profile -> ProfileScreen(vm, palette) { vm.back() }
                Screen.Downloads -> DownloadsScreen(vm, palette) { vm.back() }
                Screen.Settings -> DesktopSettings(vm, palette)
            }
            is AuthStep.Unsupported -> NoticeScreen(
                "Этот способ входа пока не поддерживается: ${state.state}",
                palette
            )
        }

        Column(
            Modifier.align(Alignment.BottomCenter).padding(horizontal = dpx(24), vertical = dpx(26)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(dpx(10))
        ) {
            authStatus?.let { NoticePill(it, palette.text, palette) }
            message?.let { NoticePill(it, Color(0xFFFF8585), palette) }
        }
    }
}

// ---------------------------------------------------------------------------
// Основная оболочка: рейл папок | список чатов | переписка
// ---------------------------------------------------------------------------

@Composable
private fun DesktopShell(vm: AppViewModel, selectedChat: ChatItem?, palette: TvPalette) {
    Row(
        Modifier.fillMaxSize().aurora(palette).padding(dpx(24)).focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(dpx(20))
    ) {
        FolderRail(vm, palette)
        ChatListPanel(vm, selectedChat, palette)
        Box(Modifier.weight(1f).fillMaxHeight()) {
            if (selectedChat == null) {
                ConversationWelcome(palette)
            } else {
                ConversationPanel(vm, selectedChat, palette)
            }
        }
    }
}

@Composable
private fun FolderRail(vm: AppViewModel, palette: TvPalette) {
    val account by vm.account.collectAsState()
    val paths by vm.td.filePaths.collectAsState()
    val folders by vm.folders.collectAsState()
    val selected by vm.selectedFolder.collectAsState()

    LaunchedEffect(account.avatarFileId) { vm.td.requestPreview(account.avatarFileId) }

    Column(
        Modifier.width(dpx(160)).fillMaxHeight().glassPanel(palette, dpx(30))
            .padding(start = dpx(12), end = dpx(12), top = dpx(14), bottom = dpx(18))
            .focusGroup(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FocusSurface(
            palette, CircleShape, Modifier.size(dpx(86)),
            contentAlignment = Alignment.Center,
            onClick = { vm.openProfile() }
        ) {
            TvAvatar(account.avatarFileId, account.name, paths, dpx(74))
        }
        Spacer(Modifier.height(dpx(10)))
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(vertical = dpx(8)),
            verticalArrangement = Arrangement.spacedBy(dpx(10))
        ) {
            item(key = "all-chats") {
                RailButton(TvIcon.CHAT, "Все чаты", palette, selected == null) { vm.selectFolder(null) }
            }
            items(folders, key = { "folder-${it.id}" }) { folder ->
                RailButton(TvIcon.FOLDER, folder.title, palette, selected?.id == folder.id) {
                    vm.selectFolder(folder)
                }
            }
        }
        Spacer(Modifier.height(dpx(8)))
        RailButton(TvIcon.DOWNLOAD, "Загрузки", palette, false) { vm.openDownloads() }
        Spacer(Modifier.height(dpx(10)))
        RailButton(TvIcon.SETTINGS, "Настройки", palette, false) { vm.screen.value = Screen.Settings }
    }
}

@Composable
private fun RailButton(
    icon: TvIcon,
    label: String,
    palette: TvPalette,
    selected: Boolean,
    onClick: () -> Unit
) {
    FocusSurface(
        palette, RoundedCornerShape(dpx(22)), Modifier.fillMaxWidth().height(dpx(104)),
        selected = selected,
        selectedColor = if (palette.isLight) Color.White else Color(0x1AFFFFFF),
        contentAlignment = Alignment.Center,
        onClick = onClick
    ) { focused ->
        Column(
            Modifier.fillMaxWidth().padding(horizontal = dpx(6)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            TvIconView(
                icon,
                tint = if (selected) palette.accent else if (focused) palette.text else palette.muted,
                boxSize = dpx(38)
            )
            Spacer(Modifier.height(dpx(8)))
            Text(
                label,
                color = if (selected || focused) palette.text else palette.muted,
                fontSize = spx(20),
                lineHeight = spx(22),
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun PanelNotice(text: String, palette: TvPalette) {
    Box(Modifier.fillMaxSize().padding(dpx(30)), contentAlignment = Alignment.Center) {
        Text(text, color = palette.muted, fontSize = spx(26), textAlign = TextAlign.Center)
    }
}

@Composable
private fun ChatListPanel(vm: AppViewModel, selectedChat: ChatItem?, palette: TvPalette) {
    val chats by vm.chats.collectAsState()
    val search by vm.globalSearch.collectAsState()
    val busy by vm.busy.collectAsState()
    val selectedFolder by vm.selectedFolder.collectAsState()
    val paths by vm.td.filePaths.collectAsState()
    val filtered = remember(chats, search) {
        if (search.isBlank()) chats else chats.filter {
            it.title.contains(search, ignoreCase = true)
        }
    }

    Column(Modifier.width(dpx(540)).fillMaxHeight().glassPanel(palette, dpx(30))) {
        Row(
            Modifier.fillMaxWidth().padding(start = dpx(30), end = dpx(24), top = dpx(22)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BrandMark(dpx(56))
            Spacer(Modifier.width(dpx(16)))
            Column(Modifier.weight(1f)) {
                Row {
                    Text("Telegram", color = palette.text, fontSize = spx(36), fontWeight = FontWeight.Bold, maxLines = 1)
                    Text("TV", color = palette.accent, fontSize = spx(36), fontWeight = FontWeight.Bold, maxLines = 1)
                }
                Text(
                    selectedFolder?.title ?: "Все чаты",
                    color = palette.muted,
                    fontSize = spx(21),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        TvSearchField(
            value = search,
            hint = "Поиск по чатам",
            palette = palette,
            onValueChange = { vm.globalSearch.value = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = dpx(24), vertical = dpx(16))
        )
        when {
            busy && chats.isEmpty() -> PanelNotice("Загружаем чаты…", palette)
            filtered.isEmpty() -> PanelNotice(
                if (search.isBlank()) "В этой папке пока нет чатов" else "Ничего не найдено",
                palette
            )
            else -> LazyColumn(
                Modifier.fillMaxSize().focusGroup(),
                contentPadding = PaddingValues(start = dpx(18), end = dpx(18), top = dpx(8), bottom = dpx(28)),
                verticalArrangement = Arrangement.spacedBy(dpx(4))
            ) {
                items(filtered, key = { it.id }) { chat ->
                    ChatRow(
                        chat = chat,
                        td = vm.td,
                        paths = paths,
                        palette = palette,
                        selected = selectedChat?.id == chat.id
                    ) { vm.openChat(chat) }
                }
            }
        }
    }
}

@Composable
private fun ChatRow(
    chat: ChatItem,
    td: Td,
    paths: Map<Int, String>,
    palette: TvPalette,
    selected: Boolean,
    onClick: () -> Unit
) {
    LaunchedEffect(chat.avatarFileId) { td.requestPreview(chat.avatarFileId) }

    FocusSurface(
        palette, RoundedCornerShape(dpx(22)), Modifier.fillMaxWidth().height(dpx(114)),
        selected = selected,
        focusScale = 1.02f,
        onClick = onClick
    ) {
        if (selected) {
            Box(
                Modifier.align(Alignment.CenterStart).width(dpx(5)).height(dpx(50))
                    .clip(RoundedCornerShape(topEnd = dpx(6), bottomEnd = dpx(6)))
                    .background(palette.accent)
            )
        }
        Row(
            Modifier.fillMaxSize().padding(horizontal = dpx(18)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TvAvatar(chat.avatarFileId, chat.title, paths, dpx(80))
            Column(Modifier.weight(1f).padding(start = dpx(20))) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        chat.title,
                        color = palette.text,
                        fontSize = spx(27),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (chat.lastMessageDate > 0) {
                        Text(
                            tvClock(chat.lastMessageDate),
                            color = palette.muted,
                            fontSize = spx(21),
                            maxLines = 1,
                            modifier = Modifier.padding(start = dpx(10))
                        )
                    }
                }
                Spacer(Modifier.height(dpx(5)))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        chat.subtitle.ifBlank { "Telegram" },
                        color = palette.muted,
                        fontSize = spx(24),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (chat.isPinned) {
                        Spacer(Modifier.width(dpx(8)))
                        TvIconView(TvIcon.PIN, palette.muted, boxSize = dpx(22))
                    }
                    if (chat.unreadCount > 0) {
                        Spacer(Modifier.width(dpx(8)))
                        CountBadge(chat.unreadCount, palette)
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationWelcome(palette: TvPalette) {
    Column(
        Modifier.fillMaxSize().padding(dpx(50)),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BrandMark(dpx(140))
        Text(
            "Выбери чат слева",
            color = palette.text,
            fontSize = spx(42),
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = dpx(28))
        )
        Text(
            "Здесь откроются переписка и публикации канала.",
            color = palette.muted,
            fontSize = spx(26),
            modifier = Modifier.padding(top = dpx(12))
        )
    }
}

// ---------------------------------------------------------------------------
// Поле поиска
// ---------------------------------------------------------------------------

@Composable
private fun TvSearchField(
    value: String,
    hint: String,
    palette: TvPalette,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val phrase = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!phrase.isNullOrBlank()) onValueChange(phrase)
    }
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(dpx(24))

    Row(
        modifier.height(dpx(68))
            .onFocusChanged { focused = it.hasFocus }
            .clip(shape).background(palette.card)
            .border(
                if (focused) dpx(3) else dpx(1),
                if (focused) palette.ring else palette.border,
                shape
            )
            .padding(start = dpx(20), end = dpx(8)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TvIconView(TvIcon.SEARCH, palette.muted, boxSize = dpx(30))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = palette.text, fontSize = spx(24)),
            cursorBrush = SolidColor(palette.accent),
            modifier = Modifier.weight(1f).padding(horizontal = dpx(14)),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) Text(hint, color = palette.muted, fontSize = spx(23), maxLines = 1)
                    inner()
                }
            }
        )
        IconCircleButton(TvIcon.MIC, palette, diameter = dpx(52), restColor = Color.Transparent) {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_PROMPT, hint)
            }
            runCatching { launcher.launch(intent) }
        }
    }
}

// ---------------------------------------------------------------------------
// Переписка
// ---------------------------------------------------------------------------

private sealed interface FeedRow {
    data class Day(val label: String, val key: String) : FeedRow
    data class Message(val entry: FeedEntry) : FeedRow
}

/** Записи идут от новых к старым (reverseLayout); плашка дня встаёт над самым ранним сообщением дня. */
private fun buildFeedRows(entries: List<FeedEntry>): List<FeedRow> {
    val rows = ArrayList<FeedRow>(entries.size + 8)
    entries.forEachIndexed { index, entry ->
        rows += FeedRow.Message(entry)
        val day = tvDayNumber(entry.post.date)
        val olderDay = entries.getOrNull(index + 1)?.let { tvDayNumber(it.post.date) }
        if (olderDay == null || olderDay != day) {
            rows += FeedRow.Day(tvDayLabel(entry.post.date), "day-$day")
        }
    }
    return rows
}

@Composable
private fun ConversationPanel(vm: AppViewModel, chat: ChatItem, palette: TvPalette) {
    val posts by vm.feedPosts.collectAsState()
    val search by vm.postSearch.collectAsState()
    val busy by vm.busy.collectAsState()
    val loadingMore by vm.loadingMorePosts.collectAsState()
    val paths by vm.td.filePaths.collectAsState()
    val latestScrollRequest by vm.latestScrollRequest.collectAsState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val rows = remember(posts) { buildFeedRows(posts) }
    val showDown by remember { derivedStateOf { listState.firstVisibleItemIndex > 3 } }

    LaunchedEffect(latestScrollRequest, chat.id) {
        if (latestScrollRequest != null && chat.isPrivate) {
            listState.animateScrollToItem(0)
            vm.latestScrollRequest.value = null
        }
    }

    LaunchedEffect(listState, rows.size, search, chat.id) {
        if (search.isNotBlank()) return@LaunchedEffect
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.maxOfOrNull { it.index } ?: -1
        }.distinctUntilChanged().collect { lastVisible ->
            if (rows.isNotEmpty() && lastVisible >= rows.size - 6) {
                vm.loadMorePosts(chat)
            }
        }
    }

    val statusLabel = when {
        chat.isChannel -> "Канал"
        chat.isPrivate -> "Личный чат"
        else -> "Группа"
    }

    Column(
        Modifier.fillMaxSize().clip(RoundedCornerShape(dpx(30)))
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.03f), Color.Transparent)))
    ) {
        Row(
            Modifier.fillMaxWidth().height(dpx(118)).padding(horizontal = dpx(40)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TvAvatar(chat.avatarFileId, chat.title, paths, dpx(72))
            Column(Modifier.weight(1f).padding(horizontal = dpx(20))) {
                Text(
                    chat.title,
                    color = palette.text,
                    fontSize = spx(31),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(statusLabel, color = palette.muted, fontSize = spx(22), maxLines = 1)
            }
            TvSearchField(
                value = search,
                hint = if (chat.isChannel) "Поиск в канале" else "Поиск в чате",
                palette = palette,
                onValueChange = { vm.searchInChat(chat, it) },
                modifier = Modifier.width(dpx(460))
            )
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                busy && posts.isEmpty() -> PanelNotice("Загружаем сообщения…", palette)
                posts.isEmpty() -> PanelNotice(
                    if (search.isBlank()) "В этом чате пока нет сообщений" else "Ничего не найдено",
                    palette
                )
                else -> LazyColumn(
                    state = listState,
                    reverseLayout = true,
                    modifier = Modifier.fillMaxSize().focusGroup(),
                    contentPadding = PaddingValues(start = dpx(40), end = dpx(48), top = dpx(24), bottom = dpx(16)),
                    verticalArrangement = Arrangement.spacedBy(dpx(14))
                ) {
                    items(
                        rows,
                        key = { row ->
                            when (row) {
                                is FeedRow.Day -> row.key
                                is FeedRow.Message -> row.entry.key
                            }
                        }
                    ) { row ->
                        when (row) {
                            is FeedRow.Day -> DayChip(row.label, palette)
                            is FeedRow.Message -> TelegramMessage(
                                entry = row.entry,
                                chat = chat,
                                palette = palette,
                                paths = paths,
                                td = vm.td,
                                onOpenPost = { selectedPost -> vm.openPost(selectedPost, chat) },
                                onOpenComments = { vm.openComments(row.entry.post, chat) },
                                onPlay = { media ->
                                    vm.play(
                                        media.copy(
                                            title = row.entry.post.title,
                                            text = row.entry.post.text
                                        ),
                                        chat
                                    )
                                }
                            )
                        }
                    }
                    if (loadingMore) {
                        item(key = "loading-more") {
                            Text(
                                "Загружаем историю…",
                                color = palette.muted,
                                fontSize = spx(22),
                                modifier = Modifier.padding(dpx(18))
                            )
                        }
                    }
                }
            }
            if (showDown) {
                IconCircleButton(
                    TvIcon.ARROW_DOWN, palette,
                    Modifier.align(Alignment.BottomEnd).padding(end = dpx(44), bottom = dpx(20)),
                    diameter = dpx(76),
                    restColor = palette.glassStrong
                ) {
                    scope.launch { listState.animateScrollToItem(0) }
                }
            }
        }

        if (chat.canSendMessages && search.isBlank()) {
            MessageComposer(vm, chat, palette)
        }
    }
}

@Composable
private fun DayChip(label: String, palette: TvPalette) {
    Box(Modifier.fillMaxWidth().padding(vertical = dpx(8)), contentAlignment = Alignment.Center) {
        Text(
            label,
            color = palette.muted,
            fontSize = spx(20),
            fontWeight = FontWeight.Medium,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(palette.card)
                .border(dpx(1), palette.border, RoundedCornerShape(50))
                .padding(horizontal = dpx(24), vertical = dpx(9))
        )
    }
}

@Composable
private fun MessageComposer(vm: AppViewModel, chat: ChatItem, palette: TvPalette) {
    var draft by remember(chat.id) { mutableStateOf("") }
    val sending by vm.sendingMessage.collectAsState()
    var focused by remember { mutableStateOf(false) }
    val canSend = draft.isNotBlank() && !sending
    val shape = RoundedCornerShape(dpx(28))

    fun sendNow() {
        if (draft.isNotBlank() && !sending) vm.sendText(chat, draft) { draft = "" }
    }

    Row(
        Modifier.fillMaxWidth()
            .padding(start = dpx(40), end = dpx(44), top = dpx(10), bottom = dpx(26))
            .height(dpx(88))
            .onFocusChanged { focused = it.hasFocus }
            .clip(shape).background(palette.panel)
            .border(
                if (focused) dpx(3) else dpx(1),
                if (focused) palette.ring else palette.border,
                shape
            )
            .padding(horizontal = dpx(14))
            .focusGroup(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicTextField(
            value = draft,
            onValueChange = { draft = it },
            singleLine = true,
            textStyle = TextStyle(color = palette.text, fontSize = spx(26)),
            cursorBrush = SolidColor(palette.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { sendNow() }),
            modifier = Modifier.weight(1f).padding(horizontal = dpx(18)),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (draft.isBlank()) Text("Сообщение", color = palette.muted, fontSize = spx(26))
                    inner()
                }
            }
        )
        FocusSurface(
            palette, CircleShape, Modifier.size(dpx(60)),
            restColor = if (canSend) palette.sendStart else palette.card,
            focusedColor = if (canSend) palette.sendEnd else palette.cardFocused,
            focusScale = 1.06f,
            contentAlignment = Alignment.Center,
            onClick = { sendNow() }
        ) {
            TvIconView(TvIcon.SEND, if (canSend) Color.White else palette.muted, boxSize = dpx(28))
        }
    }
}

@Composable
private fun TelegramMessage(
    entry: FeedEntry,
    chat: ChatItem,
    palette: TvPalette,
    paths: Map<Int, String>,
    td: Td,
    onOpenPost: (PostItem) -> Unit,
    onOpenComments: () -> Unit,
    onPlay: (PostItem) -> Unit
) {
    val post = entry.post
    val mine = entry.isOutgoing && !chat.isChannel
    val visual = entry.mediaItems.filter { it.kind != PostKind.FILE && it.kind != PostKind.AUDIO }
    val attachments = entry.mediaItems.filter { it.kind == PostKind.FILE || it.kind == PostKind.AUDIO }
    val hasMedia = visual.isNotEmpty()
    val hasText = post.text.isNotBlank()
    val authorName = entry.authorSignature.ifBlank { if (chat.isChannel) chat.title else "" }
    val showAuthor = authorName.isNotBlank() && !mine
    val textColor = if (mine) palette.mineText else palette.text
    val metaColor = if (mine) palette.mineMuted else palette.muted
    val inset = if (hasMedia) dpx(16) else dpx(8)

    val shape = if (mine) {
        RoundedCornerShape(dpx(22), dpx(22), dpx(8), dpx(22))
    } else {
        RoundedCornerShape(dpx(22), dpx(22), dpx(22), dpx(8))
    }
    val bubbleFill = if (mine) {
        Modifier.background(Brush.linearGradient(listOf(palette.mineStart, palette.mineEnd)), shape)
    } else {
        Modifier.background(palette.bubble, shape)
    }
    val bubbleBorder = Modifier.border(
        dpx(1),
        if (mine) Color(0x1FFFFFFF) else palette.border,
        shape
    )
    val avatarFileId = if (chat.isPrivate || chat.isChannel) chat.avatarFileId else 0
    val avatarName = if (chat.isPrivate || chat.isChannel) chat.title else authorName.ifBlank { chat.title }

    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom
    ) {
        if (!mine) {
            TvAvatar(avatarFileId, avatarName, paths, dpx(60))
            Spacer(Modifier.width(dpx(18)))
        }
        Column(
            Modifier.widthIn(max = dpx(if (hasMedia) 900 else 860))
                .then(bubbleFill).then(bubbleBorder)
                .padding(
                    if (hasMedia) PaddingValues(start = dpx(12), end = dpx(12), top = dpx(12), bottom = dpx(16))
                    else PaddingValues(horizontal = dpx(20), vertical = dpx(14))
                )
        ) {
            if (showAuthor) {
                Text(
                    authorName,
                    color = palette.accent,
                    fontSize = spx(24),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = inset, top = if (hasMedia) dpx(8) else 0.dp, bottom = dpx(10))
                )
            }
            if (hasMedia) {
                VisualGrid(visual, palette, paths, td) { media ->
                    if (media.kind == PostKind.VIDEO) onPlay(media) else onOpenPost(media)
                }
                Spacer(Modifier.height(dpx(14)))
            }
            attachments.forEach { item ->
                AttachmentChip(item, mine, palette) { onOpenPost(item) }
                Spacer(Modifier.height(dpx(10)))
            }

            Row(
                if (hasMedia) Modifier.fillMaxWidth().padding(horizontal = inset) else Modifier,
                verticalAlignment = Alignment.Bottom
            ) {
                if (hasText) {
                    Box(Modifier.weight(1f, fill = false)) {
                        if (post.kind == PostKind.TEXT) {
                            FocusSurface(
                                palette, RoundedCornerShape(dpx(12)), Modifier,
                                focusedColor = if (mine) Color(0x26FFFFFF) else palette.cardFocused,
                                focusScale = 1f,
                                onClick = { onOpenPost(post) }
                            ) {
                                Text(
                                    post.text,
                                    color = textColor,
                                    fontSize = spx(27),
                                    lineHeight = spx(37),
                                    maxLines = 12,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = dpx(8), vertical = dpx(6))
                                )
                            }
                        } else {
                            Text(
                                post.text,
                                color = textColor,
                                fontSize = spx(27),
                                lineHeight = spx(37),
                                maxLines = 8,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else if (hasMedia) {
                    Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.width(dpx(24)))
                Row(
                    Modifier.padding(bottom = dpx(6), end = if (hasMedia) 0.dp else dpx(8)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (entry.viewCount > 0) {
                        TvIconView(TvIcon.EYE, metaColor, boxSize = dpx(24))
                        Spacer(Modifier.width(dpx(6)))
                        Text(tvCount(entry.viewCount), color = metaColor, fontSize = spx(19), maxLines = 1)
                        Spacer(Modifier.width(dpx(14)))
                    }
                    Text(tvTime(post.date), color = metaColor, fontSize = spx(19), maxLines = 1)
                    if (mine) {
                        Spacer(Modifier.width(dpx(6)))
                        TvIconView(TvIcon.CHECK, metaColor, boxSize = dpx(24))
                    }
                }
            }

            if (entry.hasComments) {
                Spacer(Modifier.height(dpx(12)))
                Box(
                    Modifier.fillMaxWidth().height(1.dp)
                        .background(if (mine) Color(0x26FFFFFF) else palette.border)
                )
                FocusSurface(
                    palette, RoundedCornerShape(dpx(14)), Modifier.fillMaxWidth().padding(top = dpx(6)),
                    focusedColor = if (mine) Color(0x26FFFFFF) else palette.cardFocused,
                    focusScale = 1f,
                    onClick = onOpenComments
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = dpx(10), vertical = dpx(12)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TvIconView(TvIcon.CHAT, if (mine) palette.mineText else palette.accent, boxSize = dpx(30))
                        Spacer(Modifier.width(dpx(14)))
                        Text(
                            if (entry.commentCount > 0) "Комментарии · ${entry.commentCount}" else "Комментарии",
                            color = if (mine) palette.mineText else palette.accent,
                            fontSize = spx(25),
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        TvIconView(TvIcon.CHEVRON_RIGHT, metaColor, boxSize = dpx(28))
                    }
                }
            }
        }
    }
}

/** Сетка вложений: одно — 16:9, три — большая плитка слева как в прототипе, остальные — ряды по три. */
@Composable
private fun VisualGrid(
    items: List<PostItem>,
    palette: TvPalette,
    paths: Map<Int, String>,
    td: Td,
    onOpen: (PostItem) -> Unit
) {
    when (items.size) {
        1 -> MediaTile(
            items[0], palette, paths, td,
            Modifier.fillMaxWidth().aspectRatio(16f / 9f), false
        ) { onOpen(items[0]) }
        2 -> Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(dpx(8))
        ) {
            items.forEach { media ->
                MediaTile(
                    media, palette, paths, td,
                    Modifier.weight(1f).aspectRatio(4f / 3f), true
                ) { onOpen(media) }
            }
        }
        3 -> Row(
            Modifier.fillMaxWidth().height(dpx(400)),
            horizontalArrangement = Arrangement.spacedBy(dpx(8))
        ) {
            MediaTile(
                items[0], palette, paths, td,
                Modifier.weight(2f).fillMaxHeight(), true
            ) { onOpen(items[0]) }
            Column(
                Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(dpx(8))
            ) {
                MediaTile(
                    items[1], palette, paths, td,
                    Modifier.weight(1f).fillMaxWidth(), true
                ) { onOpen(items[1]) }
                MediaTile(
                    items[2], palette, paths, td,
                    Modifier.weight(1f).fillMaxWidth(), true
                ) { onOpen(items[2]) }
            }
        }
        else -> Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(dpx(8))
        ) {
            items.chunked(3).forEach { rowItems ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(dpx(8))
                ) {
                    rowItems.forEach { media ->
                        MediaTile(
                            media, palette, paths, td,
                            Modifier.weight(1f).aspectRatio(16f / 10f), true
                        ) { onOpen(media) }
                    }
                    repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun MediaTile(
    media: PostItem,
    palette: TvPalette,
    paths: Map<Int, String>,
    td: Td,
    modifier: Modifier,
    compact: Boolean,
    onClick: () -> Unit
) {
    val previewId = media.previewFileId.takeIf { it > 0 } ?: 0
    LaunchedEffect(previewId) { td.requestPreview(previewId) }

    FocusSurface(
        palette, RoundedCornerShape(dpx(16)), modifier,
        restColor = palette.card,
        focusedColor = palette.card,
        focusScale = 1.02f,
        contentAlignment = Alignment.Center,
        onClick = onClick
    ) {
        if (previewId > 0 && paths[previewId] != null) {
            AsyncImage(
                model = paths[previewId],
                contentDescription = media.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                when (media.kind) {
                    PostKind.VIDEO -> "ВИДЕО"
                    PostKind.PHOTO -> "ФОТО"
                    PostKind.STICKER -> "СТИКЕР"
                    PostKind.TEXT -> "ССЫЛКА"
                    else -> "МЕДИА"
                },
                color = palette.muted,
                fontSize = spx(22),
                fontWeight = FontWeight.Bold
            )
        }
        if (media.kind == PostKind.VIDEO) {
            Box(
                Modifier.size(dpx(if (compact) 80 else 116)).clip(CircleShape)
                    .background(Color(0x66000000)),
                contentAlignment = Alignment.Center
            ) {
                TvIconView(TvIcon.PLAY, Color.White, boxSize = dpx(if (compact) 36 else 52))
            }
        }
        if (media.durationSec > 0 || media.sizeBytes > 0) {
            Text(
                buildString {
                    if (media.durationSec > 0) append(tvDuration(media.durationSec))
                    if (media.durationSec > 0 && media.sizeBytes > 0) append(" · ")
                    if (media.sizeBytes > 0) append(tvSize(media.sizeBytes))
                },
                color = Color.White,
                fontSize = spx(19),
                maxLines = 1,
                modifier = Modifier.align(Alignment.BottomEnd).padding(dpx(12))
                    .clip(RoundedCornerShape(dpx(10))).background(Color(0x80000000))
                    .padding(horizontal = dpx(12), vertical = dpx(6))
            )
        }
    }
}

@Composable
private fun AttachmentChip(
    media: PostItem,
    mine: Boolean,
    palette: TvPalette,
    onClick: () -> Unit
) {
    val isAudio = media.kind == PostKind.AUDIO
    val name = media.fileName.ifBlank { media.title.ifBlank { if (isAudio) "Аудио" else "Файл" } }
    val extension = name.substringAfterLast('.', "").uppercase(Locale.ROOT)
    val meta = buildString {
        if (isAudio && media.durationSec > 0) append(tvDuration(media.durationSec))
        else if (extension.isNotBlank() && extension.length <= 5) append(extension)
        if (media.sizeBytes > 0) {
            if (isNotEmpty()) append(" · ")
            append(tvSize(media.sizeBytes))
        }
    }
    val iconBrush = if (isAudio) {
        Brush.linearGradient(listOf(Color(0xFF6AB7FF), Color(0xFF3A6FE0)))
    } else {
        Brush.linearGradient(listOf(Color(0xFFFF7D6E), Color(0xFFDF443E)))
    }

    FocusSurface(
        palette, RoundedCornerShape(dpx(18)), Modifier.fillMaxWidth().widthIn(min = dpx(560)),
        restColor = if (mine) Color(0x24FFFFFF) else palette.card,
        focusedColor = if (mine) Color(0x3DFFFFFF) else palette.cardFocused,
        focusScale = 1.02f,
        onClick = onClick
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = dpx(20), vertical = dpx(18)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(width = dpx(76), height = dpx(80)).clip(RoundedCornerShape(dpx(16)))
                    .background(iconBrush),
                contentAlignment = Alignment.Center
            ) {
                TvIconView(if (isAudio) TvIcon.NOTE else TvIcon.FILE, Color.White, boxSize = dpx(40))
            }
            Column(Modifier.weight(1f).padding(horizontal = dpx(20))) {
                Text(
                    name,
                    color = if (mine) palette.mineText else palette.text,
                    fontSize = spx(26),
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (meta.isNotBlank()) {
                    Text(
                        meta,
                        color = if (mine) palette.mineMuted else palette.muted,
                        fontSize = spx(21),
                        maxLines = 1,
                        modifier = Modifier.padding(top = dpx(4))
                    )
                }
            }
            TvIconView(TvIcon.CHEVRON_RIGHT, if (mine) palette.mineMuted else palette.muted, boxSize = dpx(34))
        }
    }
}

// ---------------------------------------------------------------------------
// Комментарии и просмотр сообщения
// ---------------------------------------------------------------------------

@Composable
fun DesktopCommentsScreen(
    vm: AppViewModel,
    post: PostItem,
    chat: ChatItem,
    palette: TvPalette
) {
    val replies by vm.threadMessages.collectAsState()
    val loading by vm.loadingThread.collectAsState()
    val paths by vm.td.filePaths.collectAsState()
    val cardShape = RoundedCornerShape(dpx(20))

    SheetScreen("Комментарии", palette, onBack = { vm.back() }) {
        Column(
            Modifier.fillMaxWidth().clip(cardShape).background(palette.bubble)
                .border(dpx(1), palette.border, cardShape).padding(dpx(24))
        ) {
            Text(chat.title, color = palette.accent, fontSize = spx(22), fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(
                post.title,
                color = palette.text,
                fontSize = spx(27),
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = dpx(6))
            )
            if (post.text.isNotBlank() && post.text != post.title) {
                Text(
                    post.text,
                    color = palette.muted,
                    fontSize = spx(23),
                    lineHeight = spx(31),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = dpx(8))
                )
            }
            Text(tvDateTime(post.date), color = palette.muted, fontSize = spx(20), modifier = Modifier.padding(top = dpx(10)))
        }
        Spacer(Modifier.height(dpx(18)))
        when {
            loading && replies.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("Загружаем комментарии…", color = palette.muted, fontSize = spx(26))
            }
            replies.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    "Комментарии недоступны или пока отсутствуют.",
                    color = palette.muted,
                    fontSize = spx(26)
                )
            }
            else -> LazyColumn(
                Modifier.weight(1f).fillMaxWidth().focusGroup(),
                contentPadding = PaddingValues(bottom = dpx(12)),
                verticalArrangement = Arrangement.spacedBy(dpx(12))
            ) {
                items(replies, key = { it.messageId }) { reply ->
                    LaunchedEffect(reply.previewFileId) { vm.td.requestPreview(reply.previewFileId) }
                    FocusSurface(
                        palette, RoundedCornerShape(dpx(20)), Modifier.fillMaxWidth(),
                        restColor = palette.bubble,
                        focusScale = 1.01f,
                        onClick = {
                            if (reply.kind == PostKind.VIDEO) vm.play(reply, chat)
                            else vm.openPost(reply, chat)
                        }
                    ) {
                        Column(Modifier.fillMaxWidth().padding(dpx(22))) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Ответ", color = palette.accent, fontSize = spx(22), fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.weight(1f))
                                Text(tvDateTime(reply.date), color = palette.muted, fontSize = spx(19))
                            }
                            Text(
                                reply.text.ifBlank { reply.title },
                                color = palette.text,
                                fontSize = spx(26),
                                lineHeight = spx(35),
                                modifier = Modifier.padding(top = dpx(8))
                            )
                            if (reply.previewFileId > 0 && paths[reply.previewFileId] != null) {
                                AsyncImage(
                                    model = paths[reply.previewFileId],
                                    contentDescription = reply.title,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.padding(top = dpx(12))
                                        .widthIn(max = dpx(700)).heightIn(max = dpx(260))
                                        .clip(RoundedCornerShape(dpx(12)))
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PostDetailsSheet(
    vm: AppViewModel,
    post: PostItem,
    chat: ChatItem,
    palette: TvPalette
) {
    val paths by vm.td.filePaths.collectAsState()
    val detailImageId = if (post.kind == PostKind.PHOTO && post.mediaFileId > 0) post.mediaFileId else post.previewFileId
    LaunchedEffect(detailImageId) { vm.td.requestPreview(detailImageId) }

    SheetScreen("Сообщение", palette, onBack = { vm.back() }) {
        DpadScrollArea(palette, Modifier.weight(1f).fillMaxWidth()) {
            Text(chat.title, color = palette.accent, fontSize = spx(24), fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(dpx(14)))
            if (post.text.isNotBlank()) {
                Text(post.text, color = palette.text, fontSize = spx(30), lineHeight = spx(42))
            } else {
                Text(post.title, color = palette.text, fontSize = spx(36), fontWeight = FontWeight.Bold)
            }
            if (detailImageId > 0 && paths[detailImageId] != null) {
                AsyncImage(
                    model = paths[detailImageId],
                    contentDescription = post.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.padding(top = dpx(22)).fillMaxWidth()
                        .heightIn(max = dpx(560)).clip(RoundedCornerShape(dpx(16)))
                )
            }
            Text(
                tvDateTime(post.date),
                color = palette.muted,
                fontSize = spx(21),
                modifier = Modifier.padding(top = dpx(20))
            )
        }
        if (post.kind == PostKind.VIDEO) {
            Spacer(Modifier.height(dpx(18)))
            PrimaryButton("▶  Смотреть видео", palette, Modifier.width(dpx(440))) { vm.play(post, chat) }
        }
    }
}

// ---------------------------------------------------------------------------
// Настройки
// ---------------------------------------------------------------------------

@Composable
private fun SettingsLabel(text: String, palette: TvPalette) {
    Text(
        text,
        color = palette.accent,
        fontSize = spx(24),
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = dpx(8))
    )
}

@Composable
private fun DesktopSettings(vm: AppViewModel, palette: TvPalette) {
    val current by vm.theme.collectAsState()
    val autoPlay by vm.autoPlayVideos.collectAsState()
    val lowMemory by vm.lowMemoryPlayback.collectAsState()

    SheetScreen("Настройки", palette, onBack = { vm.back() }) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(dpx(16))
        ) {
            SettingsLabel("Оформление", palette)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dpx(14))) {
                listOf(ThemeChoice.DARK, ThemeChoice.LIGHT, ThemeChoice.AMOLED).forEach { choice ->
                    val title = when (choice) {
                        ThemeChoice.DARK -> "Тёмная"
                        ThemeChoice.LIGHT -> "Светлая"
                        ThemeChoice.AMOLED -> "AMOLED"
                    }
                    FocusPanel(
                        if (current == choice) "✓  $title" else title,
                        palette,
                        Modifier.weight(1f),
                        selected = current == choice
                    ) { vm.setTheme(choice) }
                }
            }
            SettingsLabel("Воспроизведение", palette)
            SettingToggle("Автозапуск видео", "Открывать видео сразу с воспроизведением", autoPlay, palette) {
                vm.setAutoPlayVideos(it)
            }
            SettingToggle("Экономный буфер", "Меньше памяти для буферизации видео", lowMemory, palette) {
                vm.setLowMemoryPlayback(it)
            }
            SettingsLabel("Аккаунт и хранилище", palette)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dpx(14))) {
                FocusPanel("Профиль", palette, Modifier.weight(1f)) { vm.openProfile() }
                FocusPanel("Загрузки", palette, Modifier.weight(1f)) { vm.openDownloads() }
            }
            Text(
                "TelegramTV 0.4.0 · Android TV",
                color = palette.muted,
                fontSize = spx(20),
                modifier = Modifier.padding(top = dpx(8))
            )
        }
    }
}

@Composable
private fun SettingToggle(
    title: String,
    description: String,
    checked: Boolean,
    palette: TvPalette,
    onChange: (Boolean) -> Unit
) {
    FocusSurface(
        palette, RoundedCornerShape(dpx(20)), Modifier.fillMaxWidth(),
        restColor = palette.card,
        focusScale = 1.01f,
        onClick = { onChange(!checked) }
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = dpx(26), vertical = dpx(20)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, color = palette.text, fontSize = spx(27), fontWeight = FontWeight.SemiBold)
                Text(description, color = palette.muted, fontSize = spx(21), modifier = Modifier.padding(top = dpx(4)))
            }
            Text(
                if (checked) "ВКЛ" else "ВЫКЛ",
                color = if (checked) palette.accent else palette.muted,
                fontSize = spx(22),
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(50))
                    .background(if (checked) palette.selected else palette.border)
                    .padding(horizontal = dpx(22), vertical = dpx(8))
            )
        }
    }
}
