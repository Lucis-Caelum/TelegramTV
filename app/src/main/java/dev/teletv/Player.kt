@file:OptIn(UnstableApi::class)

package dev.teletv

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import java.util.Locale

private data class AudioTrackChoice(
    val group: androidx.media3.common.TrackGroup,
    val index: Int,
    val label: String
)

@Composable
fun PlayerScreen(
    td: Td,
    post: PostItem,
    autoPlay: Boolean = true,
    lowMemory: Boolean = true,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val transfers by td.downloads.collectAsState()
    var error by remember { mutableStateOf<String?>(null) }
    var controlsVisible by remember { mutableStateOf(true) }
    var settingsVisible by remember { mutableStateOf(false) }
    var currentPosition by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var isPlaying by remember { mutableStateOf(true) }
    var buffering by remember { mutableStateOf(true) }
    var speed by remember { mutableStateOf(1f) }
    var selectedFileId by remember(post.mediaFileId) { mutableIntStateOf(post.mediaFileId) }
    val initialFocus = remember { FocusRequester() }
    val settingsEntryFocus = remember { FocusRequester() }
    val settingsFirstFocus = remember { FocusRequester() }
    val trackSelector = remember { DefaultTrackSelector(context) }

    val player = remember(post.mediaFileId) {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                if (lowMemory) 6_000 else 8_000,
                if (lowMemory) 35_000 else 45_000,
                if (lowMemory) 2_000 else 2_500,
                if (lowMemory) 4_000 else 5_000
            )
            .setTargetBufferBytes(if (lowMemory) 20 * 1024 * 1024 else 32 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        ExoPlayer.Builder(context)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .build()
            .apply {
                val source = createTdMediaSource(td, post.mediaFileId, post.fileName.ifBlank { post.title })
                setMediaSource(source)
                addListener(object : Player.Listener {
                    override fun onPlayerError(exception: PlaybackException) {
                        error = "${exception.errorCodeName}: ${exception.cause?.message ?: exception.message}"
                    }
                    override fun onIsPlayingChanged(playing: Boolean) {
                        isPlaying = playing
                    }
                    override fun onPlaybackStateChanged(state: Int) {
                        buffering = state == Player.STATE_BUFFERING
                        if (state == Player.STATE_READY && duration <= 0L) duration = this@apply.duration.coerceAtLeast(0L)
                    }
                })
                prepare()
                playWhenReady = autoPlay
            }
    }

    DisposableEffect(player) {
        onDispose {
            // Keep downloaded Telegram files available for the Downloads screen.
            player.release()
        }
    }

    var resumeAfterBackground by remember { mutableStateOf(false) }
    var backgroundPosition by remember { mutableLongStateOf(0L) }
    DisposableEffect(lifecycleOwner, player, selectedFileId) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    resumeAfterBackground = player.playWhenReady && player.playbackState != Player.STATE_ENDED
                    backgroundPosition = player.currentPosition.coerceAtLeast(0L)
                    // stop() closes the active DataSource; its close() cancels the bounded TDLib range.
                    player.pause()
                    player.stop()
                }
                Lifecycle.Event.ON_START -> {
                    if (resumeAfterBackground) {
                        val resumeAt = backgroundPosition
                        player.setMediaSource(createTdMediaSource(td, selectedFileId, post.fileName.ifBlank { post.title }))
                        player.prepare()
                        player.seekTo(resumeAt)
                        player.playWhenReady = true
                        resumeAfterBackground = false
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = settingsVisible) { settingsVisible = false }

    LaunchedEffect(settingsVisible) {
        if (settingsVisible) {
            delay(80)
            runCatching { settingsFirstFocus.requestFocus() }
        } else if (controlsVisible) {
            delay(80)
            runCatching { settingsEntryFocus.requestFocus() }
        }
    }

    LaunchedEffect(player) {
        delay(300)
        runCatching { initialFocus.requestFocus() }
        while (true) {
            currentPosition = player.currentPosition.coerceAtLeast(0L)
            duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
            isPlaying = player.isPlaying
            delay(500)
        }
    }

    fun seekBy(deltaMs: Long) {
        val target = (player.currentPosition + deltaMs).coerceAtLeast(0L)
        val max = player.duration.takeIf { it != C.TIME_UNSET && it > 0L }
        player.seekTo(if (max != null) target.coerceAtMost(max) else target)
        currentPosition = player.currentPosition
    }

    fun selectQuality(variant: VideoVariant) {
        if (variant.fileId == selectedFileId) return
        val resumePosition = player.currentPosition.coerceAtLeast(0L)
        selectedFileId = variant.fileId
        player.setMediaSource(createTdMediaSource(td, variant.fileId, variant.codec.ifBlank { post.title }))
        player.prepare()
        player.seekTo(resumePosition)
        player.playWhenReady = true
    }

    val audioChoices = player.currentTracks.groups
        .filter { it.type == C.TRACK_TYPE_AUDIO }
        .flatMap { group ->
            (0 until group.length).map { index ->
                val format = group.getTrackFormat(index)
                AudioTrackChoice(
                    group.mediaTrackGroup,
                    index,
                    format.label ?: format.language ?: "Дорожка ${index + 1}"
                )
            }
        }

    Box(
        Modifier.fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.MediaPlayPause -> {
                        if (player.isPlaying) player.pause() else player.play()
                        controlsVisible = true
                        true
                    }
                    Key.MediaPlay -> { player.play(); controlsVisible = true; true }
                    Key.MediaPause -> { player.pause(); controlsVisible = true; true }
                    Key.DirectionUp, Key.DirectionDown -> if (!controlsVisible) {
                        controlsVisible = true
                        true
                    } else false
                    Key.DirectionLeft -> if (!controlsVisible) {
                        seekBy(-15_000)
                        true
                    } else false
                    Key.DirectionRight -> if (!controlsVisible) {
                        seekBy(15_000)
                        true
                    } else false
                    else -> false
                }
            }
    ) {
        AndroidView(
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    this.player = player
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
                    keepScreenOn = true
                    isFocusable = false
                    isFocusableInTouchMode = false
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (controlsVisible) {
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Color(0xD9000000))
                    .padding(horizontal = 54.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(post.title, color = Color.White, fontSize = 23.sp, maxLines = 1)
                TimelineControl(
                    position = currentPosition,
                    duration = duration,
                    onSeek = { seekBy(it) },
                    palette = TvPalette(
                        Color.Black, Color(0xFF171B25), Color(0xFF262D3A), Color(0xFF263D61),
                        Color.White, Color(0xFFBCC4D2), Color(0xFF29A7FF), Color(0xFF29A7FF)
                    )
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 2.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FocusAction("↶ 15с", playerPalette(), Modifier.width(150.dp)) { seekBy(-15_000) }
                    Spacer(Modifier.width(18.dp))
                    FocusAction(if (isPlaying) "Ⅱ  Пауза" else "▶  Плей", playerPalette(), Modifier.width(190.dp), focusRequester = initialFocus, onClick = {
                        if (player.isPlaying) player.pause() else player.play()
                    })
                    Spacer(Modifier.width(18.dp))
                    FocusAction("15с ↷", playerPalette(), Modifier.width(150.dp)) { seekBy(15_000) }
                    Spacer(Modifier.width(18.dp))
                    FocusAction("⚙  Настройки", playerPalette(), Modifier.width(190.dp), focusRequester = settingsEntryFocus) {
                        settingsVisible = !settingsVisible
                    }
                }
                val transfer = transfers[selectedFileId]
                if (buffering || transfer?.isStreaming == true) {
                    val percent = if (transfer != null && transfer.totalBytes > 0L) {
                        (transfer.downloadedBytes * 100L / transfer.totalBytes).coerceIn(0L, 100L)
                    } else 0L
                    val speedText = transfer?.speedBytesPerSecond?.takeIf { it > 0L }?.let { formatPlayerBytes(it) + "/с" }
                        ?: "ожидание данных"
                    Text(
                        if (buffering) "Буферизация · $speedText · $percent%"
                        else "Поток активен · $speedText",
                        color = Color(0xFFB7C7DA),
                        fontSize = 13.sp
                    )
                }
            }
        }

        if (settingsVisible) {
            Column(
                Modifier.align(Alignment.CenterEnd).padding(end = 54.dp)
                    .width(360.dp).clip(RoundedCornerShape(18.dp))
                    .background(Color(0xF0161D2A)).padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Настройки видео", color = Color.White, fontSize = 22.sp)
                    Spacer(Modifier.weight(1f))
                    FocusAction("×", playerPalette(), Modifier.width(46.dp), compact = true, focusRequester = settingsFirstFocus) { settingsVisible = false }
                }
                Text("Качество", color = Color(0xFFB7C7DA), fontSize = 14.sp)
                if (post.variants.isEmpty()) {
                    Text("Для этого файла нет отдельных вариантов качества", color = Color.White, fontSize = 15.sp)
                } else {
                    post.variants.sortedByDescending { it.width * it.height }.take(5).forEach { variant ->
                        val label = when {
                            variant.width > 0 && variant.height > 0 -> "${variant.height}p  ·  ${variant.width}×${variant.height}"
                            variant.codec.isNotBlank() -> variant.codec
                            else -> "Вариант видео"
                        }
                        FocusAction(
                            if (selectedFileId == variant.fileId) "✓  $label" else label,
                            playerPalette(),
                            Modifier.fillMaxWidth(),
                            compact = true
                        ) {
                            selectQuality(variant)
                        }
                    }
                }
                Text("Аудиодорожка", color = Color(0xFFB7C7DA), fontSize = 14.sp)
                if (audioChoices.isEmpty()) {
                    Text("Используется дорожка файла", color = Color.White, fontSize = 15.sp)
                } else {
                    audioChoices.take(4).forEachIndexed { index, choice ->
                        FocusAction(choice.label, playerPalette(), Modifier.fillMaxWidth(), compact = true) {
                            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                                .addOverride(TrackSelectionOverride(choice.group, listOf(choice.index)))
                                .build()
                        }
                    }
                }
                Text("Скорость", color = Color(0xFFB7C7DA), fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { value ->
                        FocusAction(
                            if (speed == value) "✓ ${value}x" else "${value}x",
                            playerPalette(),
                            Modifier.weight(1f),
                            compact = true
                        ) {
                            speed = value
                            player.setPlaybackSpeed(value)
                        }
                    }
                }
            }
        }

        error?.let {
            Box(Modifier.align(Alignment.Center).background(Color(0xE0201010), RoundedCornerShape(12.dp)).padding(20.dp)) {
                Text(it, color = Color(0xFFFF8585), fontSize = 16.sp)
            }
        }
    }
}

@Composable
private fun TimelineControl(
    position: Long,
    duration: Long,
    onSeek: (Long) -> Unit,
    palette: TvPalette
) {
    var focused by remember { mutableStateOf(false) }
    val progress = if (duration > 0L) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    Row(
        Modifier.fillMaxWidth().height(62.dp)
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(12.dp))
            .background(if (focused) palette.cardFocused else Color(0xFF1D2532))
            .border(if (focused) 2.dp else 1.dp, if (focused) palette.accent else Color(0xFF465266), RoundedCornerShape(12.dp))
            .focusable()
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionLeft -> { onSeek(-10_000); true }
                    Key.DirectionRight -> { onSeek(10_000); true }
                    else -> false
                }
            }
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(formatPlayerTime(position), color = Color.White, fontSize = 14.sp)
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFF4D5666))) {
                Box(Modifier.fillMaxWidth(progress).height(6.dp).background(palette.accent))
            }
        }
        Spacer(Modifier.width(18.dp))
        Text(if (duration > 0L) formatPlayerTime(duration) else "--:--", color = Color.White, fontSize = 14.sp)
    }
}

private fun createTdMediaSource(td: Td, fileId: Int, displayName: String): androidx.media3.exoplayer.source.MediaSource =
    ProgressiveMediaSource.Factory(DataSource.Factory { TdDataSource(td, displayName) })
        .createMediaSource(MediaItem.fromUri("td://file/$fileId"))

private fun formatPlayerBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> String.format(Locale.US, "%.1f ГБ", bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024 -> String.format(Locale.US, "%.1f МБ", bytes / (1024.0 * 1024))
    bytes >= 1024L -> String.format(Locale.US, "%.0f КБ", bytes / 1024.0)
    else -> "$bytes Б"
}

private fun formatPlayerTime(milliseconds: Long): String {
    val total = (milliseconds / 1000L).coerceAtLeast(0L)
    val hours = total / 3600L
    val minutes = (total % 3600L) / 60L
    val seconds = total % 60L
    return if (hours > 0L) String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    else String.format(Locale.US, "%02d:%02d", minutes, seconds)
}

private fun playerPalette() = TvPalette(
    Color.Black, Color(0xFF171B25), Color(0xFF262D3A), Color(0xFF263D61),
    Color.White, Color(0xFFBCC4D2), Color(0xFF29A7FF), Color(0xFF29A7FF)
)
