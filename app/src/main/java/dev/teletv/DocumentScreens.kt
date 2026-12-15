package dev.teletv

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Xml
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.Locale
import java.util.zip.ZipFile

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
    var selectedIndex by remember(items, startIndex) {
        mutableIntStateOf(startIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
    }
    val media = items.getOrNull(selectedIndex)
    val paths by vm.td.filePaths.collectAsState()
    val downloads by vm.downloadedFiles.collectAsState()

    LaunchedEffect(media?.mediaFileId) {
        media?.takeIf { it.mediaFileId > 0 && it.kind != PostKind.VIDEO && it.kind != PostKind.AUDIO }?.let {
            // Opening a video must stream it; only photos/stickers use a full local copy in the gallery.
            vm.downloadForOffline(it)
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black).focusGroup()
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 22.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FocusPanel("‹  Назад", palette, Modifier.width(150.dp), onClick = onBack)
                Column(Modifier.weight(1f).padding(start = 18.dp)) {
                    Text(chat.title, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (items.isEmpty()) "Медиа" else "${selectedIndex + 1} из ${items.size}",
                        color = Color(0xFFB7C7DA), fontSize = 13.sp
                    )
                }
                if (media != null && media.mediaFileId > 0) {
                    FocusPanel("↓  Скачать", palette, Modifier.width(150.dp)) {
                        vm.downloadForOffline(media)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                when {
                    media == null -> Text("Файл не найден", color = Color.White, fontSize = 22.sp)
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
                                Text("Видео", color = Color.White, fontSize = 28.sp)
                            }
                            FocusPanel("▶  Смотреть видео", palette, Modifier.width(260.dp)) {
                                vm.play(media, chat)
                            }
                        }
                    }
                    media.kind == PostKind.AUDIO -> {
                        FocusPanel("▶  Воспроизвести аудио", palette, Modifier.width(290.dp)) {
                            vm.play(media, chat)
                        }
                    }
                    media.kind == PostKind.FILE -> {
                        FocusPanel("Открыть документ", palette, Modifier.width(260.dp)) {
                            vm.openPost(media, chat)
                        }
                    }
                    else -> {
                        val path = paths[media.mediaFileId] ?: paths[media.previewFileId]
                        if (path != null) {
                            AsyncImage(
                                model = path,
                                contentDescription = media.title,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp))
                            )
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Загружаем оригинал…", color = Color.White, fontSize = 21.sp)
                                val progress = downloads[media.mediaFileId]
                                if (progress != null && progress.totalBytes > 0L) {
                                    Text(
                                        "${(progress.downloadedBytes * 100 / progress.totalBytes).coerceIn(0, 100)}%",
                                        color = Color(0xFFB7C7DA), fontSize = 15.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (caption.isNotBlank()) {
                Text(
                    caption,
                    color = Color.White,
                    fontSize = 18.sp,
                    lineHeight = 25.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FocusPanel(
                    "←  Назад",
                    palette,
                    Modifier.width(160.dp),
                    selected = selectedIndex == 0,
                    onClick = { selectedIndex = (selectedIndex - 1).coerceAtLeast(0) }
                )
                Spacer(Modifier.width(20.dp))
                FocusPanel(
                    "Вперёд  →",
                    palette,
                    Modifier.width(160.dp),
                    selected = selectedIndex == items.lastIndex,
                    onClick = { selectedIndex = (selectedIndex + 1).coerceAtMost(items.lastIndex) }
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
    val extension = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
    val fileName = post.fileName.ifBlank { post.title.ifBlank { "Файл" } }
    var textContent by remember(post.mediaFileId) { mutableStateOf<String?>(null) }
    var loadError by remember(post.mediaFileId) { mutableStateOf<String?>(null) }
    var pdfPage by remember(post.mediaFileId) { mutableIntStateOf(0) }
    var pdfPageCount by remember(post.mediaFileId) { mutableIntStateOf(0) }
    var pdfBitmap by remember(post.mediaFileId) { mutableStateOf<Bitmap?>(null) }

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
        Modifier.fillMaxSize().background(palette.background)
            .padding(horizontal = 44.dp, vertical = 24.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FocusPanel("‹  Назад", palette, Modifier.width(155.dp), onClick = onBack)
            Column(Modifier.weight(1f).padding(start = 18.dp)) {
                Text(chat.title, color = palette.muted, fontSize = 14.sp)
                Text(fileName, color = palette.text, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FocusPanel("↓  Сохранить", palette, Modifier.width(155.dp)) {
                vm.downloadForOffline(post)
            }
        }
        Spacer(Modifier.height(14.dp))
        when {
            path == null -> {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            loadError ?: "Загружаем файл из Telegram…",
                            color = palette.text,
                            fontSize = 19.sp
                        )
                        val state = downloads[post.mediaFileId]
                        if (state != null && state.totalBytes > 0) {
                            Text(
                                "${(state.downloadedBytes * 100 / state.totalBytes).coerceIn(0, 100)}%",
                                color = palette.muted, fontSize = 15.sp
                            )
                        }
                    }
                }
            }
            extension == "pdf" -> {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    pdfBitmap?.let {
                        AsyncImage(
                            model = it,
                            contentDescription = fileName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } ?: Text(loadError ?: "Подготавливаем страницу PDF…", color = palette.muted, fontSize = 18.sp)
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FocusPanel("←  Страница", palette, Modifier.width(170.dp)) {
                        pdfPage = (pdfPage - 1).coerceAtLeast(0)
                    }
                    Text(
                        if (pdfPageCount > 0) "${pdfPage + 1} / $pdfPageCount" else "PDF",
                        color = palette.text,
                        fontSize = 16.sp,
                        modifier = Modifier.padding(horizontal = 18.dp)
                    )
                    FocusPanel("Страница  →", palette, Modifier.width(170.dp)) {
                        pdfPage = (pdfPage + 1).coerceAtMost((pdfPageCount - 1).coerceAtLeast(0))
                    }
                }
            }
            extension in setOf("txt", "md", "markdown", "log", "docx") -> {
                Box(
                    Modifier.weight(1f).fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.panel)
                        .padding(22.dp)
                ) {
                    textContent?.let {
                        Text(
                            it.ifBlank { "В документе нет текстового содержимого." },
                            color = palette.text,
                            fontSize = 18.sp,
                            lineHeight = 27.sp,
                            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        )
                    } ?: Text(loadError ?: "Читаем документ…", color = palette.muted, fontSize = 18.sp)
                }
            }
            else -> {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Для этого формата нужен внешний просмотрщик.", color = palette.text, fontSize = 20.sp)
                        Spacer(Modifier.height(15.dp))
                        FocusPanel("Открыть установленным приложением", palette, Modifier.width(360.dp)) {
                            openWithExternalViewer(context, path, extension)
                                .onFailure { vm.message.value = it.message ?: "Не найдено приложение для открытия файла" }
                        }
                        if (loadError != null) Text(loadError!!, color = Color(0xFFFF7777), fontSize = 14.sp)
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

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> String.format(Locale.US, "%.1f ГБ", bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024 -> String.format(Locale.US, "%.0f МБ", bytes / (1024.0 * 1024))
    else -> String.format(Locale.US, "%.0f КБ", bytes / 1024.0)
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

@Composable
fun ProfileScreen(
    vm: AppViewModel,
    palette: TvPalette,
    onBack: () -> Unit
) {
    val account by vm.account.collectAsState()
    val paths by vm.td.filePaths.collectAsState()
    Column(
        Modifier.fillMaxSize().padding(55.dp),
        verticalArrangement = Arrangement.spacedBy(17.dp)
    ) {
        FocusPanel("‹  Назад", palette, Modifier.width(180.dp), onClick = onBack)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(112.dp).clip(CircleShape).background(palette.card), contentAlignment = Alignment.Center) {
                val path = paths[account.avatarFileId]
                if (path != null) {
                    AsyncImage(model = path, contentDescription = account.name, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize())
                } else {
                    Text(account.name.take(1).uppercase(), color = palette.text, fontSize = 42.sp, fontWeight = FontWeight.Bold)
                }
            }
            Column(Modifier.padding(start = 22.dp)) {
                Text(account.name, color = palette.text, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                Text(account.username.takeIf { it.isNotBlank() }?.let { "@$it" } ?: "Личный профиль",
                    color = palette.muted, fontSize = 18.sp)
            }
        }
        FocusPanel("Загрузки и файлы", palette, Modifier.width(280.dp), onClick = { vm.openDownloads() })
        FocusPanel("Выйти из аккаунта", palette, Modifier.width(280.dp), onClick = { vm.logout() })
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
    Column(Modifier.fillMaxSize().padding(horizontal = 44.dp, vertical = 25.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FocusPanel("‹  Назад", palette, Modifier.width(160.dp), onClick = onBack)
            Column(Modifier.weight(1f).padding(start = 18.dp)) {
                Text("Загрузки", color = palette.text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Свободно ${formatSize(storage.availableBytes)} из ${formatSize(storage.totalBytes)}",
                    color = palette.muted,
                    fontSize = 13.sp
                )
            }
            FocusPanel("Очистить завершённые", palette, Modifier.width(230.dp), onClick = { vm.clearDownloads() })
        }
        if (sorted.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "Активных потоков и сохранённых файлов пока нет.",
                    color = palette.muted, fontSize = 18.sp
                )
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(top = 15.dp).focusGroup(),
                contentPadding = PaddingValues(bottom = 25.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(sorted, key = { it.fileId }) { file ->
                    var focused by remember(file.fileId) { mutableStateOf(false) }
                    val percent = if (file.totalBytes > 0L) {
                        (file.downloadedBytes * 100L / file.totalBytes).coerceIn(0L, 100L)
                    } else 0L
                    val speed = if (file.speedBytesPerSecond > 0L) "${formatSize(file.speedBytesPerSecond)}/с" else "—"
                    Column(
                        Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (focused) palette.cardFocused else palette.card)
                            .border(if (focused) 2.dp else 1.dp, if (focused) palette.accent else palette.border.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .padding(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(file.name, color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    when {
                                        file.isStreaming -> "Потоковое воспроизведение · ${formatSize(file.downloadedBytes)} буфера · $speed"
                                        file.isComplete -> "Сохранён · ${formatSize(file.totalBytes)}"
                                        file.isDownloading -> "Загрузка · $percent% · $speed"
                                        else -> "Ожидает загрузки"
                                    },
                                    color = palette.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                            FocusPanel(
                                when {
                                    file.isStreaming -> "Остановить поток"
                                    file.isDownloading -> "Отменить"
                                    else -> "Удалить"
                                },
                                palette,
                                Modifier.width(155.dp),
                                onClick = { vm.removeDownloadedFile(file.fileId) }
                            )
                        }
                        if (file.totalBytes > 0L && (file.isDownloading || file.isStreaming)) {
                            Box(
                                Modifier.fillMaxWidth().padding(top = 10.dp)
                                    .height(5.dp).clip(RoundedCornerShape(4.dp))
                                    .background(palette.border.copy(alpha = 0.45f))
                            ) {
                                Box(
                                    Modifier.fillMaxWidth(percent / 100f).height(5.dp)
                                        .background(palette.accent)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
