package dev.teletv

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Xml
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.content.FileProvider
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.Locale
import java.util.zip.ZipFile

/** Круглая подсказка «есть предыдущий/следующий кадр». Не фокусируется: листание — стрелками пульта. */
@Composable
private fun SlideHint(icon: TvIcon, enabled: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier.padding(horizontal = dpx(8)).size(dpx(84)).clip(CircleShape)
            .background(Color(0x33FFFFFF)),
        contentAlignment = Alignment.Center
    ) {
        TvIconView(
            icon,
            Color.White.copy(alpha = if (enabled) 0.95f else 0.3f),
            boxSize = dpx(44)
        )
    }
}

@Composable
fun MediaGalleryScreen(
    vm: AppViewModel,
    items: List<PostItem>,
    caption: String,
    chat: ChatItem,
    palette: TvPalette,
    startIndex: Int,
    onBack: () -> Unit
) {
    // Полноэкранный просмотр всегда тёмный, как .full в прототипе.
    val dark = remember { paletteFor(ThemeChoice.AMOLED) }
    var selectedIndex by remember(items, startIndex) {
        mutableIntStateOf(startIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
    }
    val media = items.getOrNull(selectedIndex)
    val paths by vm.td.filePaths.collectAsState()
    val downloads by vm.downloadedFiles.collectAsState()
    val stageFocus = remember { FocusRequester() }
    val actionFocus = remember { FocusRequester() }
    val isPhoto = media != null &&
        media.kind != PostKind.VIDEO && media.kind != PostKind.AUDIO && media.kind != PostKind.FILE

    LaunchedEffect(media?.mediaFileId) {
        media?.takeIf { it.mediaFileId > 0 && it.kind != PostKind.VIDEO && it.kind != PostKind.AUDIO }?.let {
            // Opening a video must stream it; only photos/stickers use a full local copy in the gallery.
            vm.downloadForOffline(it)
        }
    }

    LaunchedEffect(selectedIndex) {
        delay(150)
        runCatching { if (isPhoto) stageFocus.requestFocus() else actionFocus.requestFocus() }
    }

    Box(Modifier.fillMaxSize().background(Color.Black).focusGroup()) {
        Column(Modifier.fillMaxSize().padding(horizontal = dpx(48), vertical = dpx(24))) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(dpx(24)))
                    .background(Color(0x8C0A0E17)).padding(horizontal = dpx(16), vertical = dpx(12)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconLabelButton(TvIcon.CHEVRON_LEFT, "Назад", dark, onClick = onBack)
                Column(Modifier.weight(1f).padding(horizontal = dpx(22))) {
                    Text(
                        chat.title,
                        color = Color.White,
                        fontSize = spx(28),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        if (items.isEmpty()) "Медиа" else "${selectedIndex + 1} из ${items.size}",
                        color = Color(0xFFD2DBE6),
                        fontSize = spx(21)
                    )
                }
                if (media != null && media.mediaFileId > 0) {
                    IconLabelButton(TvIcon.DOWNLOAD, "Скачать", dark) { vm.downloadForOffline(media) }
                }
            }

            Box(
                Modifier.weight(1f).fillMaxWidth().padding(vertical = dpx(12))
                    .onKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                        when (event.key) {
                            Key.DirectionLeft -> if (selectedIndex > 0) {
                                selectedIndex -= 1
                                true
                            } else false
                            Key.DirectionRight -> if (selectedIndex < items.lastIndex) {
                                selectedIndex += 1
                                true
                            } else false
                            else -> false
                        }
                    }
                    .then(
                        if (isPhoto) {
                            Modifier.focusRequester(stageFocus).clickable {
                                if (selectedIndex < items.lastIndex) selectedIndex += 1
                            }
                        } else Modifier
                    ),
                contentAlignment = Alignment.Center
            ) {
                when {
                    media == null -> Text("Файл не найден", color = Color.White, fontSize = spx(28))
                    media.kind == PostKind.VIDEO -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (media.previewFileId > 0 && paths[media.previewFileId] != null) {
                                AsyncImage(
                                    model = paths[media.previewFileId],
                                    contentDescription = media.title,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxWidth().weight(1f)
                                )
                            } else {
                                Text("Видео", color = Color.White, fontSize = spx(36))
                            }
                            Spacer(Modifier.height(dpx(16)))
                            PrimaryButton(
                                "▶  Смотреть видео", dark, Modifier.width(dpx(420)),
                                focusRequester = actionFocus
                            ) { vm.play(media, chat) }
                        }
                    }
                    media.kind == PostKind.AUDIO -> {
                        PrimaryButton(
                            "▶  Воспроизвести аудио", dark, Modifier.width(dpx(460)),
                            focusRequester = actionFocus
                        ) { vm.play(media, chat) }
                    }
                    media.kind == PostKind.FILE -> {
                        PrimaryButton(
                            "Открыть документ", dark, Modifier.width(dpx(420)),
                            focusRequester = actionFocus
                        ) { vm.openPost(media, chat) }
                    }
                    else -> {
                        val path = paths[media.mediaFileId] ?: paths[media.previewFileId]
                        if (path != null) {
                            AsyncImage(
                                model = path,
                                contentDescription = media.title,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(dpx(12)))
                            )
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Spinner(Color.White, dpx(72))
                                Text(
                                    "Загружаем оригинал",
                                    color = Color.White,
                                    fontSize = spx(28),
                                    modifier = Modifier.padding(top = dpx(18))
                                )
                                val progress = downloads[media.mediaFileId]
                                if (progress != null && progress.totalBytes > 0L) {
                                    Text(
                                        "${(progress.downloadedBytes * 100 / progress.totalBytes).coerceIn(0, 100)}%",
                                        color = Color(0xFFD2DBE6),
                                        fontSize = spx(22)
                                    )
                                }
                            }
                        }
                    }
                }
                if (items.size > 1) {
                    SlideHint(TvIcon.CHEVRON_LEFT, selectedIndex > 0, Modifier.align(Alignment.CenterStart))
                    SlideHint(TvIcon.CHEVRON_RIGHT, selectedIndex < items.lastIndex, Modifier.align(Alignment.CenterEnd))
                }
            }

            if (caption.isNotBlank()) {
                Text(
                    caption,
                    color = Color.White,
                    fontSize = spx(24),
                    lineHeight = spx(33),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(dpx(20)))
                        .background(Color(0x8C0A0E17)).padding(horizontal = dpx(24), vertical = dpx(14))
                )
            }
        }
    }
}

@Composable
fun DocumentViewerScreen(
    vm: AppViewModel,
    post: PostItem,
    chat: ChatItem,
    palette: TvPalette,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val paths by vm.td.filePaths.collectAsState()
    val downloads by vm.downloadedFiles.collectAsState()
    val path = paths[post.mediaFileId]
    val fileName = post.fileName.ifBlank { post.title.ifBlank { "Файл" } }
    val extension = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
    var textContent by remember(post.mediaFileId) { mutableStateOf<String?>(null) }
    var loadError by remember(post.mediaFileId) { mutableStateOf<String?>(null) }
    var pdfPage by remember(post.mediaFileId) { mutableIntStateOf(0) }
    var pdfPageCount by remember(post.mediaFileId) { mutableIntStateOf(0) }
    var pdfBitmap by remember(post.mediaFileId) { mutableStateOf<Bitmap?>(null) }
    val panelShape = RoundedCornerShape(dpx(28))

    LaunchedEffect(post.mediaFileId) {
        if (post.mediaFileId > 0) vm.downloadForOffline(post)
    }

    LaunchedEffect(path, extension) {
        if (path.isNullOrBlank()) return@LaunchedEffect
        if (extension in setOf("txt", "md", "markdown", "log")) {
            runCatching {
                withContext(Dispatchers.IO) {
                    File(path).inputStream().bufferedReader(Charsets.UTF_8).use {
                        it.readText().take(1_500_000)
                    }
                }
            }.onSuccess { textContent = it }
                .onFailure { loadError = it.message ?: "Не удалось прочитать текстовый файл" }
        } else if (extension == "docx") {
            runCatching { withContext(Dispatchers.IO) { readDocxText(path) } }
                .onSuccess { textContent = it }
                .onFailure { loadError = it.message ?: "Не удалось прочитать DOCX" }
        }
    }

    LaunchedEffect(path, pdfPage, extension) {
        if (path.isNullOrBlank() || extension != "pdf") return@LaunchedEffect
        runCatching { renderPdfPage(path, pdfPage) }
            .onSuccess {
                pdfBitmap = it.bitmap
                pdfPageCount = it.pageCount
                pdfPage = it.pageIndex
            }
            .onFailure { loadError = it.message ?: "Не удалось открыть PDF" }
    }

    Column(
        Modifier.fillMaxSize().aurora(palette).padding(horizontal = dpx(48), vertical = dpx(28))
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconLabelButton(TvIcon.CHEVRON_LEFT, "Назад", palette, onClick = onBack)
            Column(Modifier.weight(1f).padding(horizontal = dpx(24))) {
                Text(chat.title, color = palette.muted, fontSize = spx(22), maxLines = 1)
                Text(
                    fileName,
                    color = palette.text,
                    fontSize = spx(32),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconLabelButton(TvIcon.DOWNLOAD, "Сохранить", palette) { vm.downloadForOffline(post) }
        }
        Spacer(Modifier.height(dpx(18)))
        when {
            path == null -> {
                Box(
                    Modifier.weight(1f).fillMaxWidth().clip(panelShape).background(palette.panel)
                        .border(dpx(1), palette.border, panelShape),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (loadError == null) Spinner(palette.accent, dpx(72))
                        Text(
                            loadError ?: "Загружаем файл из Telegram",
                            color = palette.text,
                            fontSize = spx(28),
                            modifier = Modifier.padding(top = dpx(18))
                        )
                        val state = downloads[post.mediaFileId]
                        if (state != null && state.totalBytes > 0) {
                            Text(
                                "${(state.downloadedBytes * 100 / state.totalBytes).coerceIn(0, 100)}%",
                                color = palette.muted,
                                fontSize = spx(23),
                                modifier = Modifier.padding(top = dpx(8))
                            )
                        }
                    }
                }
            }
            extension == "pdf" -> {
                Column(Modifier.weight(1f).fillMaxWidth()) {
                    Box(
                        Modifier.weight(1f).fillMaxWidth().clip(panelShape).background(palette.panel)
                            .border(dpx(1), palette.border, panelShape).padding(dpx(14)),
                        contentAlignment = Alignment.Center
                    ) {
                        pdfBitmap?.let {
                            AsyncImage(
                                model = it,
                                contentDescription = fileName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        } ?: Text(loadError ?: "Подготавливаем страницу PDF…", color = palette.muted, fontSize = spx(26))
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = dpx(14)),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconLabelButton(TvIcon.CHEVRON_LEFT, "Страница", palette, Modifier.width(dpx(280))) {
                            pdfPage = (pdfPage - 1).coerceAtLeast(0)
                        }
                        Text(
                            if (pdfPageCount > 0) "${pdfPage + 1} / $pdfPageCount" else "PDF",
                            color = palette.text,
                            fontSize = spx(26),
                            modifier = Modifier.padding(horizontal = dpx(28))
                        )
                        IconLabelButton(TvIcon.CHEVRON_RIGHT, "Страница", palette, Modifier.width(dpx(280))) {
                            pdfPage = (pdfPage + 1).coerceAtMost((pdfPageCount - 1).coerceAtLeast(0))
                        }
                    }
                }
            }
            extension in setOf("txt", "md", "markdown", "log", "docx") -> {
                DpadScrollArea(palette, Modifier.weight(1f).fillMaxWidth().background(palette.panel)) {
                    Text(
                        textContent?.ifBlank { "В документе нет текстового содержимого." }
                            ?: (loadError ?: "Читаем документ…"),
                        color = if (textContent != null) palette.text else palette.muted,
                        fontSize = spx(25),
                        lineHeight = spx(36)
                    )
                }
            }
            else -> {
                Box(
                    Modifier.weight(1f).fillMaxWidth().clip(panelShape).background(palette.panel)
                        .border(dpx(1), palette.border, panelShape),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "Для этого формата нужен внешний просмотрщик.",
                            color = palette.text,
                            fontSize = spx(28),
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(dpx(24)))
                        PrimaryButton("Открыть установленным приложением", palette, Modifier.width(dpx(640))) {
                            openWithExternalViewer(context, path, extension)
                                .onFailure { vm.message.value = it.message ?: "Не найдено приложение для открытия файла" }
                        }
                        if (loadError != null) {
                            Text(
                                loadError!!,
                                color = Color(0xFFFF8585),
                                fontSize = spx(22),
                                modifier = Modifier.padding(top = dpx(14))
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class PdfRenderResult(
    val bitmap: Bitmap,
    val pageCount: Int,
    val pageIndex: Int
)

private suspend fun renderPdfPage(path: String, requestedPage: Int): PdfRenderResult =
    withContext(Dispatchers.IO) {
        val descriptor = ParcelFileDescriptor.open(File(path), ParcelFileDescriptor.MODE_READ_ONLY)
        val renderer = PdfRenderer(descriptor)
        try {
            val pageIndex = requestedPage.coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
            val page = renderer.openPage(pageIndex)
            try {
                val targetWidth = 1400
                val targetHeight = (targetWidth * page.height.toFloat() / page.width.toFloat()).toInt().coerceAtLeast(1)
                val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                PdfRenderResult(bitmap, renderer.pageCount, pageIndex)
            } finally {
                page.close()
            }
        } finally {
            renderer.close()
            descriptor.close()
        }
    }

private fun readDocxText(path: String): String {
    ZipFile(path).use { zip ->
        val entry = zip.getEntry("word/document.xml")
            ?: throw IllegalArgumentException("В DOCX нет основного документа")
        val parser = Xml.newPullParser()
        zip.getInputStream(entry).use { parser.setInput(it, "UTF-8") }
        val result = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> if (parser.name == "p") {
                    if (result.isNotEmpty()) result.append("\n")
                }
                XmlPullParser.TEXT -> result.append(parser.text)
            }
            event = parser.next()
        }
        return result.toString().trim().ifBlank { "В документе не найден текст." }
    }
}

private fun openWithExternalViewer(context: android.content.Context, path: String, extension: String): Result<Unit> =
    runCatching {
        val file = File(path)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val mime = when (extension) {
            "doc" -> "application/msword"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xls", "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "ppt", "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "apk" -> "application/vnd.android.package-archive"
            else -> "*/*"
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (intent.resolveActivity(context.packageManager) == null) {
            throw IllegalStateException("На телевизоре нет приложения, которое умеет открывать этот формат")
        }
        context.startActivity(intent)
    }

// ---------------------------------------------------------------------------
// Профиль
// ---------------------------------------------------------------------------

@Composable
private fun ProfileInfoRow(label: String, value: String, palette: TvPalette) {
    Column(Modifier.fillMaxWidth().padding(bottom = dpx(18))) {
        Text(label, color = palette.muted, fontSize = spx(21))
        Text(
            value.ifBlank { "не указано" },
            color = if (value.isBlank()) palette.muted else palette.text,
            fontSize = spx(28),
            lineHeight = spx(38),
            modifier = Modifier.padding(top = dpx(2))
        )
    }
}

@Composable
private fun ProfileBadge(text: String, palette: TvPalette) {
    Text(
        text,
        color = palette.accent,
        fontSize = spx(21),
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(palette.selected)
            .padding(horizontal = dpx(18), vertical = dpx(6))
    )
}

@Composable
fun ProfileScreen(
    vm: AppViewModel,
    palette: TvPalette,
    onBack: () -> Unit
) {
    val account by vm.account.collectAsState()
    val profile by vm.profile.collectAsState()
    val loading by vm.loadingProfile.collectAsState()
    val paths by vm.td.filePaths.collectAsState()

    LaunchedEffect(account.avatarFileId) { vm.td.requestPreview(account.avatarFileId) }
    LaunchedEffect(profile.avatarFileId) { vm.td.requestPreview(profile.avatarFileId) }

    val displayName = profile.name.ifBlank { account.name }
    val avatarId = if (profile.avatarFileId > 0 && paths[profile.avatarFileId] != null) profile.avatarFileId
    else account.avatarFileId
    val usernames = profile.usernames.ifEmpty { listOfNotNull(account.username.takeIf { it.isNotBlank() }) }

    SheetScreen("Профиль", palette, onBack = onBack) {
        Row(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(dpx(36))
        ) {
            Column(
                Modifier.width(dpx(360)).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TvAvatar(avatarId, displayName, paths, dpx(260))
                Text(
                    displayName,
                    color = palette.text,
                    fontSize = spx(38),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = dpx(20))
                )
                usernames.firstOrNull()?.let {
                    Text("@$it", color = palette.muted, fontSize = spx(26), modifier = Modifier.padding(top = dpx(4)))
                }
                Spacer(Modifier.height(dpx(14)))
                Row(horizontalArrangement = Arrangement.spacedBy(dpx(10))) {
                    if (profile.isPremium) ProfileBadge("★ Premium", palette)
                    if (profile.isVerified) ProfileBadge("✓ Подтверждён", palette)
                }
                if (loading) {
                    Spacer(Modifier.height(dpx(18)))
                    LoadingDots(palette.accent)
                }
            }

            DpadScrollArea(palette, Modifier.weight(1f).fillMaxHeight()) {
                ProfileInfoRow("Имя", displayName, palette)
                ProfileInfoRow(
                    if (usernames.size > 1) "Имена пользователя" else "Имя пользователя",
                    usernames.joinToString("   ") { "@$it" },
                    palette
                )
                ProfileInfoRow(
                    "Телефон",
                    profile.phone.takeIf { it.isNotBlank() }?.let { if (it.startsWith("+")) it else "+$it" }.orEmpty(),
                    palette
                )
                ProfileInfoRow("О себе", profile.bio, palette)
                ProfileInfoRow("День рождения", profile.birthdate, palette)
                ProfileInfoRow("Telegram Premium", if (profile.isPremium) "Подключён" else "Не подключён", palette)
                ProfileInfoRow("Язык интерфейса Telegram", profile.languageCode.uppercase(Locale.ROOT), palette)
                ProfileInfoRow("Идентификатор", if (profile.id > 0L) profile.id.toString() else "", palette)
            }
        }
        Spacer(Modifier.height(dpx(18)))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dpx(16))) {
            FocusPanel("Загрузки и файлы", palette, Modifier.weight(1f)) { vm.openDownloads() }
            FocusPanel("Сменить аккаунт", palette, Modifier.weight(1f)) { vm.leaveAccount() }
        }
        Text(
            "Выход не удаляет аккаунт: сессия останется на устройстве, а войти снова можно одним нажатием. " +
                "Удалить аккаунт с устройства можно на экране выбора аккаунта.",
            color = palette.muted,
            fontSize = spx(20),
            lineHeight = spx(28),
            modifier = Modifier.padding(top = dpx(12))
        )
    }
}

@Composable
fun DownloadsScreen(
    vm: AppViewModel,
    palette: TvPalette,
    onBack: () -> Unit
) {
    val files by vm.downloadedFiles.collectAsState()
    var storage by remember { mutableStateOf(vm.td.storageInfo()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            storage = vm.td.storageInfo()
        }
    }
    val sorted = files.values.sortedWith(
        compareByDescending<DownloadedFileItem> { it.isStreaming || it.isDownloading }
            .thenByDescending { it.isComplete }
            .thenBy { it.name.lowercase(Locale.ROOT) }
    )

    SheetScreen("Загрузки", palette, onBack = onBack) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Свободно ${tvSize(storage.availableBytes)} из ${tvSize(storage.totalBytes)}",
                color = palette.muted,
                fontSize = spx(24),
                modifier = Modifier.weight(1f)
            )
            FocusPanel("Очистить завершённые", palette, Modifier.width(dpx(400))) { vm.clearDownloads() }
        }
        Spacer(Modifier.height(dpx(16)))
        if (sorted.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                EmptyState(
                    "📦", "Здесь пока ничего нет",
                    "Активные потоки и сохранённые файлы появятся в этом списке", palette
                )
            }
        } else {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth().focusGroup(),
                contentPadding = PaddingValues(bottom = dpx(12)),
                verticalArrangement = Arrangement.spacedBy(dpx(12))
            ) {
                items(sorted, key = { it.fileId }) { file ->
                    DownloadRow(file, palette) { vm.removeDownloadedFile(file.fileId) }
                }
            }
        }
    }
}

@Composable
private fun DownloadRow(file: DownloadedFileItem, palette: TvPalette, onAction: () -> Unit) {
    var rowFocused by remember(file.fileId) { mutableStateOf(false) }
    val shape = RoundedCornerShape(dpx(20))
    val percent = if (file.totalBytes > 0L) {
        (file.downloadedBytes * 100L / file.totalBytes).coerceIn(0L, 100L)
    } else 0L
    val speed = if (file.speedBytesPerSecond > 0L) "${tvSize(file.speedBytesPerSecond)}/с" else "—"

    Column(
        Modifier.fillMaxWidth()
            .onFocusChanged { rowFocused = it.hasFocus }
            .clip(shape)
            .background(if (rowFocused) palette.cardFocused else palette.card)
            .border(dpx(1), palette.border, shape)
            .padding(dpx(20))
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = dpx(20))) {
                Text(
                    file.name,
                    color = palette.text,
                    fontSize = spx(26),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    when {
                        file.isStreaming -> "Потоковое воспроизведение · ${tvSize(file.downloadedBytes)} прочитано · $speed"
                        file.isComplete -> "Сохранён · ${tvSize(file.totalBytes)}"
                        file.isDownloading -> "Загрузка · $percent% · $speed"
                        else -> "Ожидает загрузки"
                    },
                    color = palette.muted,
                    fontSize = spx(21),
                    modifier = Modifier.padding(top = dpx(6))
                )
            }
            FocusPanel(
                when {
                    file.isStreaming -> "Остановить поток"
                    file.isDownloading -> "Отменить"
                    else -> "Удалить"
                },
                palette,
                Modifier.width(dpx(300)),
                onClick = onAction
            )
        }
        if (file.totalBytes > 0L && (file.isDownloading || file.isStreaming)) {
            Box(
                Modifier.fillMaxWidth().padding(top = dpx(14)).height(dpx(6))
                    .clip(RoundedCornerShape(50)).background(palette.border)
            ) {
                Box(
                    Modifier.fillMaxWidth(percent / 100f).height(dpx(6))
                        .background(palette.accent)
                )
            }
        }
    }
}
