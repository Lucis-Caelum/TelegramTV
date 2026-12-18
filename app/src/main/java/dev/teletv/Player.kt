@file:OptIn(UnstableApi::class)

package dev.teletv

import android.os.SystemClock
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyEvent
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlin.math.abs

private val TelegramBlue = Color(0xFF2AABEE)
private val TelegramBlueDeep = Color(0xFF1C8DD0)

/** Палитра плеера: всегда тёмная, кольцо фокуса и полоса прогресса в цвете Telegram. */
private fun playerPalette() = TvPalette(
    background = Color.Black,
    panel = Color(0xFF121926),
    card = Color(0x33FFFFFF),
    cardFocused = Color.White,
    text = Color.White,
    muted = Color(0xFFD2DBE6),
    accent = TelegramBlue,
    border = Color(0x33FFFFFF),
    glassStrong = Color(0xF2161D2A),
    ring = TelegramBlue,
    selected = Color(0x332AABEE)
)

private data class TrackChoice(
    val group: androidx.media3.common.TrackGroup,
    val index: Int,
    val label: String,
    val selected: Boolean
)

@Composable
fun PlayerScreen(
    td: Td,
    post: PostItem,
    chatTitle: String = "",
    queue: List<PostItem> = emptyList(),
    autoPlay: Boolean = true,
    lowMemory: Boolean = true,
    onSelect: (PostItem) -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val palette = remember { playerPalette() }
    val transfers by td.downloads.collectAsState()
    val paths by td.filePaths.collectAsState()

    // Очередь: видео из той же публикации в порядке следования.
    val videos = remember(queue, post.messageId) {
        queue.filter { it.kind == PostKind.VIDEO }.ifEmpty { listOf(post) }
    }
    val currentIndex = videos.indexOfFirst { it.messageId == post.messageId }.coerceAtLeast(0)
    val previousVideo = videos.getOrNull(currentIndex - 1)
    val nextVideo = videos.getOrNull(currentIndex + 1)
    val upNext = if (currentIndex + 1 < videos.size) videos.subList(currentIndex + 1, videos.size) else emptyList()

    var error by remember(post.messageId) { mutableStateOf<String?>(null) }
    var controlsVisible by remember(post.messageId) { mutableStateOf(true) }
    var focusInControls by remember(post.messageId) { mutableStateOf(false) }
    var settingsVisible by remember(post.messageId) { mutableStateOf(false) }
    var lastInteraction by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var position by remember(post.messageId) { mutableLongStateOf(0L) }
    var buffered by remember(post.messageId) { mutableLongStateOf(0L) }
    var duration by remember(post.messageId) { mutableLongStateOf(0L) }
    var wantsPlay by remember(post.messageId) { mutableStateOf(autoPlay) }
    var buffering by remember(post.messageId) { mutableStateOf(true) }
    var ended by remember(post.messageId) { mutableStateOf(false) }
    var speed by remember(post.messageId) { mutableStateOf(1f) }
    var videoHeight by remember(post.messageId) { mutableIntStateOf(0) }
    var tracksVersion by remember(post.messageId) { mutableIntStateOf(0) }
    var selectedFileId by remember(post.mediaFileId) { mutableIntStateOf(post.mediaFileId) }
    var qualityAuto by remember(post.messageId) { mutableStateOf(true) }
    var seekHint by remember(post.messageId) { mutableStateOf<String?>(null) }
    var seekHintStamp by remember { mutableLongStateOf(0L) }
    var seekAccumulated by remember { mutableLongStateOf(0L) }
    var nextCountdown by remember(post.messageId) { mutableStateOf<Int?>(null) }

    val rootFocus = remember { FocusRequester() }
    val playFocus = remember { FocusRequester() }
    val settingsButtonFocus = remember { FocusRequester() }
    val settingsFirstFocus = remember { FocusRequester() }

    val readAheadSeconds = if (lowMemory) 20 else 35
    val backBufferSeconds = if (lowMemory) 8 else 15
    val displayName = post.fileName.ifBlank { post.title }
    val meter = remember { DefaultBandwidthMeter.Builder(context).build() }
    val stallTimes = remember(post.messageId) { mutableListOf<Long>() }
    val variants = remember(post.messageId) { post.variants.sortedByDescending { it.width * it.height } }

    fun bytesPerSecondFor(fileId: Int): Long {
        val size = post.variants.firstOrNull { it.fileId == fileId }?.sizeBytes ?: post.sizeBytes
        return if (post.durationSec > 0 && size > 0L) size / post.durationSec else 600L * 1024L
    }

    fun sourceFor(fileId: Int, name: String): MediaSource = createTdMediaSource(
        td, meter, fileId, name,
        TdDataSource.streamWindowBytes(bytesPerSecondFor(fileId), readAheadSeconds)
    )

    val trackSelector = remember(post.mediaFileId) { DefaultTrackSelector(context) }
    val player = remember(post.mediaFileId) {
        // Скользящее окно буфера, как у YouTube: запас вперёд 20–35 с, загрузка ставится на паузу
        // при заполнении и возобновляется при падении ниже 60 %; назад хранится 8–15 с для перемотки.
        val bps = bytesPerSecondFor(post.mediaFileId)
        val minBytes = if (lowMemory) 12L * 1024L * 1024L else 20L * 1024L * 1024L
        val maxBytes = if (lowMemory) 40L * 1024L * 1024L else 72L * 1024L * 1024L
        val targetBytes = ((bps * (readAheadSeconds + backBufferSeconds) * 13L) / 10L)
            .coerceIn(minBytes, maxBytes).toInt()
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                readAheadSeconds * 600,
                readAheadSeconds * 1000,
                if (lowMemory) 2_000 else 2_500,
                if (lowMemory) 4_000 else 5_000
            )
            .setBackBuffer(backBufferSeconds * 1000, true)
            .setTargetBufferBytes(targetBytes)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()
        ExoPlayer.Builder(context)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .build()
            .apply {
                setMediaSource(sourceFor(post.mediaFileId, displayName))
                addListener(object : Player.Listener {
                    private var lastState = Player.STATE_IDLE
                    override fun onPlayerError(exception: PlaybackException) {
                        error = "${exception.errorCodeName}: ${exception.cause?.message ?: exception.message}"
                    }
                    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                        wantsPlay = playWhenReady
                    }
                    override fun onPlaybackStateChanged(state: Int) {
                        buffering = state == Player.STATE_BUFFERING
                        ended = state == Player.STATE_ENDED
                        if (state == Player.STATE_BUFFERING && lastState == Player.STATE_READY) {
                            stallTimes.add(SystemClock.elapsedRealtime())
                        }
                        if (state == Player.STATE_READY && duration <= 0L) {
                            duration = this@apply.duration.coerceAtLeast(0L)
                        }
                        lastState = state
                    }
                    override fun onTracksChanged(tracks: Tracks) {
                        tracksVersion++
                    }
                    override fun onVideoSizeChanged(videoSize: VideoSize) {
                        videoHeight = videoSize.height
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
                        player.setMediaSource(sourceFor(selectedFileId, displayName))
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

    // Миниатюры полки «Далее».
    LaunchedEffect(upNext) { upNext.forEach { td.requestPreview(it.previewFileId) } }

    fun touch() {
        lastInteraction = SystemClock.elapsedRealtime()
    }

    fun showControls(enter: Boolean) {
        touch()
        controlsVisible = true
        if (enter) focusInControls = true
    }

    fun hideControls() {
        controlsVisible = false
        focusInControls = false
        settingsVisible = false
    }

    fun togglePlay() {
        if (player.playWhenReady && player.playbackState != Player.STATE_ENDED) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
            player.play()
        }
    }

    fun seekBy(deltaMs: Long) {
        val target = (player.currentPosition + deltaMs).coerceAtLeast(0L)
        val max = player.duration.takeIf { it != C.TIME_UNSET && it > 0L }
        player.seekTo(if (max != null) target.coerceAtMost(max) else target)
        position = player.currentPosition.coerceAtLeast(0L)
        val now = SystemClock.elapsedRealtime()
        seekAccumulated = if (now - seekHintStamp < 900L) seekAccumulated + deltaMs else deltaMs
        seekHintStamp = now
        val seconds = abs(seekAccumulated) / 1000L
        seekHint = (if (seekAccumulated >= 0) "+" else "−") +
            (if (seconds >= 60L) tvDuration(seconds.toInt()) else "$seconds с")
    }

    fun stepSeek(direction: Int, event: KeyEvent) {
        val repeats = event.nativeKeyEvent.repeatCount
        val step = when {
            repeats > 16 -> 60_000L
            repeats > 6 -> 30_000L
            else -> 10_000L
        }
        seekBy(direction * step)
    }

    fun selectQuality(variant: VideoVariant, manual: Boolean) {
        if (manual) qualityAuto = false
        if (variant.fileId == selectedFileId) return
        val resumePosition = player.currentPosition.coerceAtLeast(0L)
        selectedFileId = variant.fileId
        player.setMediaSource(sourceFor(variant.fileId, variant.codec.ifBlank { post.title }))
        player.prepare()
        player.seekTo(resumePosition)
        player.playWhenReady = true
    }

    fun handleKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        touch()
        if (nextCountdown != null) nextCountdown = null
        when (event.key) {
            Key.MediaPlayPause -> { togglePlay(); showControls(false); return true }
            Key.MediaPlay -> { player.play(); showControls(false); return true }
            Key.MediaPause -> { player.pause(); showControls(false); return true }
            Key.MediaFastForward -> { stepSeek(1, event); showControls(false); return true }
            Key.MediaRewind -> { stepSeek(-1, event); showControls(false); return true }
            Key.MediaNext -> { nextVideo?.let(onSelect); return true }
            Key.MediaPrevious -> {
                if (position > 5_000L || previousVideo == null) player.seekTo(0) else onSelect(previousVideo)
                return true
            }
            else -> Unit
        }
        if (settingsVisible) return false
        if (controlsVisible && focusInControls) return false
        // Управление скрыто или показана только полоса прогресса: стрелки работают как на YouTube.
        return when (event.key) {
            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { togglePlay(); showControls(false); true }
            Key.DirectionLeft -> { stepSeek(-1, event); showControls(false); true }
            Key.DirectionRight -> { stepSeek(1, event); showControls(false); true }
            Key.DirectionUp, Key.DirectionDown -> { showControls(true); true }
            else -> false
        }
    }

    // Back: сначала закрываем панель, затем скрываем интерфейс, и только потом выходим.
    BackHandler(enabled = true) {
        when {
            settingsVisible -> settingsVisible = false
            nextCountdown != null -> nextCountdown = null
            controlsVisible -> hideControls()
            else -> onBack()
        }
    }

    LaunchedEffect(player) {
        delay(200)
        runCatching { rootFocus.requestFocus() }
        while (true) {
            position = player.currentPosition.coerceAtLeast(0L)
            buffered = player.bufferedPosition.coerceAtLeast(0L)
            duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
            delay(if (controlsVisible) 250L else 1000L)
        }
    }

    // Автоскрытие: через несколько секунд без нажатий, пока видео играет.
    LaunchedEffect(player) {
        while (true) {
            delay(300)
            if (controlsVisible && !settingsVisible && wantsPlay && !ended) {
                val idle = SystemClock.elapsedRealtime() - lastInteraction
                if (idle > (if (focusInControls) 5_000L else 2_800L)) hideControls()
            }
        }
    }

    // Фокус: скрыто или полоса прогресса — на корне; панель управления — на кнопке; настройки — на первой строке.
    LaunchedEffect(controlsVisible, focusInControls, settingsVisible) {
        delay(60)
        runCatching {
            when {
                settingsVisible -> settingsFirstFocus.requestFocus()
                controlsVisible && focusInControls -> playFocus.requestFocus()
                else -> rootFocus.requestFocus()
            }
        }
    }

    LaunchedEffect(seekHintStamp) {
        delay(900)
        if (SystemClock.elapsedRealtime() - seekHintStamp >= 880L) seekHint = null
    }

    // Конец видео: показываем управление, а если есть следующее — запускаем отсчёт автоперехода.
    LaunchedEffect(ended, nextVideo?.messageId) {
        val target = nextVideo
        if (ended) {
            showControls(false)
            if (target != null) {
                for (second in 5 downTo 1) {
                    nextCountdown = second
                    delay(1000)
                    if (nextCountdown == null) return@LaunchedEffect
                }
                nextCountdown = null
                onSelect(target)
            }
        } else {
            nextCountdown = null
        }
    }

    // Автокачество: понижаем при подвисаниях и узком канале, повышаем при большом запасе.
    LaunchedEffect(player, variants, qualityAuto) {
        if (variants.size < 2 || !qualityAuto) return@LaunchedEffect
        var lastSwitch = SystemClock.elapsedRealtime()
        fun bitrateOf(variant: VideoVariant): Long =
            if (post.durationSec > 0 && variant.sizeBytes > 0L) variant.sizeBytes * 8L / post.durationSec else 0L
        while (true) {
            delay(4_000)
            val now = SystemClock.elapsedRealtime()
            if (now - lastSwitch < 25_000L) continue
            val index = variants.indexOfFirst { it.fileId == selectedFileId }
            if (index < 0) continue
            val current = variants[index]
            val currentBitrate = bitrateOf(current)
            if (currentBitrate <= 0L) continue
            val estimate = meter.bitrateEstimate
            val ahead = (player.bufferedPosition - player.currentPosition).coerceAtLeast(0L)
            val recentStalls = stallTimes.count { now - it < 45_000L }
            val lower = variants.getOrNull(index + 1)
            val higher = variants.getOrNull(index - 1)
            if (lower != null && (recentStalls >= 2 || (estimate in 1 until (currentBitrate * 11L / 10L) && ahead < 8_000L))) {
                selectQuality(lower, manual = false)
                lastSwitch = now
                stallTimes.clear()
            } else if (higher != null && recentStalls == 0 && ahead > 20_000L &&
                bitrateOf(higher) > 0L && estimate > bitrateOf(higher) * 22L / 10L) {
                selectQuality(higher, manual = false)
                lastSwitch = now
            }
        }
    }

    val audioChoices = remember(tracksVersion, selectedFileId) {
        player.currentTracks.groups
            .filter { it.type == C.TRACK_TYPE_AUDIO }
            .flatMap { group ->
                (0 until group.length).map { index ->
                    val format = group.getTrackFormat(index)
                    TrackChoice(
                        group.mediaTrackGroup, index,
                        format.label ?: format.language ?: "Дорожка ${index + 1}",
                        group.isTrackSelected(index)
                    )
                }
            }
    }
    val captionChoices = remember(tracksVersion, selectedFileId) {
        player.currentTracks.groups
            .filter { it.type == C.TRACK_TYPE_TEXT }
            .flatMap { group ->
                (0 until group.length).map { index ->
                    val format = group.getTrackFormat(index)
                    TrackChoice(
                        group.mediaTrackGroup, index,
                        format.label ?: format.language ?: "Субтитры ${index + 1}",
                        group.isTrackSelected(index)
                    )
                }
            }
    }
    val captionsOn = captionChoices.any { it.selected }

    Box(
        Modifier.fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .onPreviewKeyEvent { handleKey(it) }
            .focusable()
    ) {
        AndroidView(
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    this.player = player
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    keepScreenOn = true
                    isFocusable = false
                    isFocusableInTouchMode = false
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (buffering && !ended && error == null) {
            val transfer = transfers[selectedFileId]
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Spinner(Color.White, dpx(84))
                transfer?.speedBytesPerSecond?.takeIf { it > 0L }?.let {
                    Text(
                        tvSize(it) + "/с",
                        color = Color(0xFFD2DBE6),
                        fontSize = spx(22),
                        modifier = Modifier.padding(top = dpx(14))
                    )
                }
            }
        }

        seekHint?.let { hint ->
            Text(
                hint,
                color = Color.White,
                fontSize = spx(44),
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.Center).padding(bottom = dpx(240))
                    .clip(RoundedCornerShape(50)).background(Color(0x99000000))
                    .padding(horizontal = dpx(36), vertical = dpx(14))
            )
        }

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(240)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier.align(Alignment.TopCenter).fillMaxWidth().height(dpx(260))
                        .background(Brush.verticalGradient(listOf(Color(0xD9000000), Color.Transparent)))
                )
                Row(
                    Modifier.align(Alignment.TopCenter).fillMaxWidth()
                        .padding(start = dpx(64), end = dpx(64), top = dpx(44)),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            post.title,
                            color = Color.White,
                            fontSize = spx(38),
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = buildString {
                            if (chatTitle.isNotBlank()) append(chatTitle)
                            if (videos.size > 1) {
                                if (isNotEmpty()) append("  ·  ")
                                append("Видео ${currentIndex + 1} из ${videos.size}")
                            }
                        }
                        if (subtitle.isNotBlank()) {
                            Text(
                                subtitle,
                                color = Color(0xFFD2DBE6),
                                fontSize = spx(24),
                                modifier = Modifier.padding(top = dpx(6))
                            )
                        }
                    }
                    if (videoHeight > 0) {
                        Text(
                            "${videoHeight}p",
                            color = Color.White,
                            fontSize = spx(22),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = dpx(24)).clip(RoundedCornerShape(10.dp))
                                .background(Color(0x40FFFFFF)).padding(horizontal = dpx(14), vertical = dpx(6))
                        )
                    }
                }

                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xEB000000))))
                        .padding(start = dpx(64), end = dpx(64), top = dpx(90), bottom = dpx(34))
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(dpx(16))
                    ) {
                        PlayerButton(
                            if (wantsPlay && !ended) TvIcon.PAUSE else TvIcon.PLAY,
                            palette, dpx(88), focusRequester = playFocus
                        ) { togglePlay(); touch() }
                        PlayerButton(TvIcon.SKIP_PREV, palette, dpx(68), enabled = previousVideo != null || position > 5_000L) {
                            if (position > 5_000L || previousVideo == null) player.seekTo(0) else onSelect(previousVideo)
                            touch()
                        }
                        PlayerButton(TvIcon.REPLAY_10, palette, dpx(68)) { seekBy(-10_000L); touch() }
                        PlayerButton(TvIcon.FORWARD_10, palette, dpx(68)) { seekBy(10_000L); touch() }
                        PlayerButton(TvIcon.SKIP_NEXT, palette, dpx(68), enabled = nextVideo != null) {
                            nextVideo?.let(onSelect)
                        }
                        Spacer(Modifier.weight(1f))
                        if (speed != 1f) {
                            Text(
                                "${speed}×",
                                color = Color.White,
                                fontSize = spx(24),
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0x40FFFFFF))
                                    .padding(horizontal = dpx(20), vertical = dpx(8))
                            )
                        }
                        if (captionsOn) {
                            TvIconView(TvIcon.CAPTIONS, TelegramBlue, boxSize = dpx(40))
                        }
                        PlayerButton(TvIcon.SETTINGS, palette, dpx(68), focusRequester = settingsButtonFocus) {
                            settingsVisible = !settingsVisible
                            touch()
                        }
                    }
                    Spacer(Modifier.height(dpx(14)))
                    PlayerTimeline(
                        position = position,
                        buffered = buffered,
                        duration = duration,
                        onStep = { direction, event -> stepSeek(direction, event); touch() },
                        onToggle = { togglePlay(); touch() }
                    )
                    if (upNext.isNotEmpty()) {
                        Spacer(Modifier.height(dpx(18)))
                        Text(
                            "Далее в этой публикации",
                            color = Color.White,
                            fontSize = spx(26),
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(dpx(12)))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(dpx(18)),
                            contentPadding = PaddingValues(vertical = dpx(8), horizontal = dpx(6))
                        ) {
                            items(upNext, key = { it.messageId }) { item ->
                                UpNextCard(item, paths, palette) { onSelect(item) }
                            }
                        }
                    }
                }
            }
        }

        if (settingsVisible) {
            Column(
                Modifier.align(Alignment.CenterEnd).padding(end = dpx(48))
                    .fillMaxHeight(0.82f).width(dpx(560))
                    .clip(RoundedCornerShape(dpx(28))).background(palette.glassStrong)
                    .verticalScroll(rememberScrollState())
                    .padding(dpx(28)),
                verticalArrangement = Arrangement.spacedBy(dpx(6))
            ) {
                Text("Настройки видео", color = Color.White, fontSize = spx(32), fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(dpx(8)))

                PanelTitle("Качество")
                if (variants.size < 2) {
                    PanelRow(
                        if (videoHeight > 0) "Исходное · ${videoHeight}p" else "Исходное качество",
                        true, palette, focusRequester = settingsFirstFocus
                    ) { }
                } else {
                    PanelRow("Авто", qualityAuto, palette, focusRequester = settingsFirstFocus) { qualityAuto = true }
                    variants.take(5).forEach { variant ->
                        val label = when {
                            variant.width > 0 && variant.height > 0 -> "${variant.height}p  ·  ${variant.width}×${variant.height}"
                            variant.codec.isNotBlank() -> variant.codec
                            else -> "Вариант видео"
                        }
                        PanelRow(label, !qualityAuto && selectedFileId == variant.fileId, palette) {
                            selectQuality(variant, manual = true)
                        }
                    }
                }

                PanelTitle("Скорость")
                listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { value ->
                    PanelRow(if (value == 1f) "Обычная" else "${value}×", speed == value, palette) {
                        speed = value
                        player.setPlaybackSpeed(value)
                    }
                }

                PanelTitle("Аудиодорожка")
                if (audioChoices.isEmpty()) {
                    PanelRow("Дорожка файла", true, palette) { }
                } else {
                    audioChoices.take(6).forEach { choice ->
                        PanelRow(choice.label, choice.selected, palette) {
                            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                                .addOverride(TrackSelectionOverride(choice.group, listOf(choice.index)))
                                .build()
                        }
                    }
                }

                PanelTitle("Субтитры")
                PanelRow("Выключены", !captionsOn, palette) {
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                        .build()
                }
                if (captionChoices.isEmpty()) {
                    Text(
                        "В этом файле нет встроенных субтитров",
                        color = Color(0xFFB7C7DA),
                        fontSize = spx(21),
                        modifier = Modifier.padding(horizontal = dpx(8), vertical = dpx(6))
                    )
                } else {
                    captionChoices.take(6).forEach { choice ->
                        PanelRow(choice.label, choice.selected, palette) {
                            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                .addOverride(TrackSelectionOverride(choice.group, listOf(choice.index)))
                                .build()
                        }
                    }
                }

                PanelTitle("Буфер")
                Text(
                    "Запас вперёд до $readAheadSeconds с, назад $backBufferSeconds с. " +
                        "Окно загрузки ${tvSize(TdDataSource.streamWindowBytes(bytesPerSecondFor(selectedFileId), readAheadSeconds))}.",
                    color = Color(0xFFB7C7DA),
                    fontSize = spx(20),
                    lineHeight = spx(28),
                    modifier = Modifier.padding(horizontal = dpx(8))
                )
            }
        }

        nextCountdown?.let { seconds ->
            nextVideo?.let { target ->
                Column(
                    Modifier.align(Alignment.Center)
                        .clip(RoundedCornerShape(dpx(24))).background(Color(0xE6101722))
                        .padding(horizontal = dpx(40), vertical = dpx(28)),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Следующее видео через $seconds", color = Color.White, fontSize = spx(32), fontWeight = FontWeight.Bold)
                    Text(
                        target.title,
                        color = Color(0xFFD2DBE6),
                        fontSize = spx(24),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = dpx(8))
                    )
                    Text(
                        "Любая кнопка отменяет автопереход",
                        color = Color(0xFF98A5B8),
                        fontSize = spx(20),
                        modifier = Modifier.padding(top = dpx(10))
                    )
                }
            }
        }

        error?.let {
            Box(
                Modifier.align(Alignment.Center).clip(RoundedCornerShape(dpx(20)))
                    .background(Color(0xE0201010)).padding(dpx(28))
            ) {
                Text(it, color = Color(0xFFFF8585), fontSize = spx(24))
            }
        }
    }
}

@Composable
private fun PlayerButton(
    icon: TvIcon,
    palette: TvPalette,
    diameter: Dp,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit
) {
    FocusSurface(
        palette, CircleShape, modifier.size(diameter),
        restColor = Color(0x33FFFFFF),
        focusedColor = Color.White,
        focusScale = 1.12f,
        focusRequester = focusRequester,
        contentAlignment = Alignment.Center,
        onClick = { if (enabled) onClick() }
    ) { focused ->
        TvIconView(
            icon,
            if (focused) Color.Black else Color.White.copy(alpha = if (enabled) 1f else 0.35f),
            boxSize = diameter * 0.5f
        )
    }
}

/** Полоса прогресса: фон, буфер и пройденная часть в градиенте Telegram, бегунок при фокусе. */
@Composable
private fun PlayerTimeline(
    position: Long,
    buffered: Long,
    duration: Long,
    onStep: (Int, KeyEvent) -> Unit,
    onToggle: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val focusAnim by animateFloatAsState(if (focused) 1f else 0f, tween(160), label = "timeline-focus")
    val progress = if (duration > 0L) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val bufferedFraction = if (duration > 0L) (buffered.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val thin = dpx(8)
    val thick = dpx(16)
    val thumbRest = dpx(8)
    val thumbFocused = dpx(17)

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            tvClockMs(position),
            color = Color.White,
            fontSize = spx(24),
            fontWeight = FontWeight.Medium,
            modifier = Modifier.width(dpx(118))
        )
        Canvas(
            Modifier.weight(1f).height(dpx(48))
                .onFocusChanged { focused = it.isFocused }
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (event.key) {
                        Key.DirectionLeft -> { onStep(-1, event); true }
                        Key.DirectionRight -> { onStep(1, event); true }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { onToggle(); true }
                        else -> false
                    }
                }
                .focusable()
        ) {
            val barHeight = thin.toPx() + (thick.toPx() - thin.toPx()) * focusAnim
            val top = (size.height - barHeight) / 2f
            val corner = CornerRadius(barHeight / 2f)
            drawRoundRect(Color(0x45FFFFFF), Offset(0f, top), Size(size.width, barHeight), corner)
            drawRoundRect(
                Color(0x73FFFFFF), Offset(0f, top),
                Size((size.width * bufferedFraction).coerceAtLeast(0f), barHeight), corner
            )
            val playedWidth = (size.width * progress).coerceAtLeast(0f)
            if (playedWidth > 0f) {
                drawRoundRect(
                    Brush.horizontalGradient(
                        listOf(TelegramBlueDeep, TelegramBlue),
                        startX = 0f,
                        endX = playedWidth.coerceAtLeast(1f)
                    ),
                    Offset(0f, top), Size(playedWidth, barHeight), corner
                )
            }
            val thumbRadius = thumbRest.toPx() + (thumbFocused.toPx() - thumbRest.toPx()) * focusAnim
            drawCircle(Color.White, thumbRadius, Offset(playedWidth, size.height / 2f))
        }
        Text(
            if (duration > 0L) tvClockMs(duration) else "--:--",
            color = Color.White,
            fontSize = spx(24),
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.width(dpx(118))
        )
    }
}

@Composable
private fun UpNextCard(
    item: PostItem,
    paths: Map<Int, String>,
    palette: TvPalette,
    onClick: () -> Unit
) {
    FocusSurface(
        palette, RoundedCornerShape(dpx(16)), Modifier.width(dpx(300)),
        restColor = Color(0x26FFFFFF),
        focusedColor = Color(0x40FFFFFF),
        focusScale = 1.07f,
        onClick = onClick
    ) {
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color(0xFF1C2431))) {
                val path = paths[item.previewFileId]
                if (path != null) {
                    AsyncImage(
                        model = path,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(Modifier.fillMaxSize().shimmer(Color(0xFF1C2431), Color(0xFF2A3342)))
                }
                Box(
                    Modifier.align(Alignment.Center).size(dpx(56)).clip(CircleShape).background(Color(0x66000000)),
                    contentAlignment = Alignment.Center
                ) {
                    TvIconView(TvIcon.PLAY, Color.White, boxSize = dpx(26))
                }
                if (item.durationSec > 0) {
                    Text(
                        tvDuration(item.durationSec),
                        color = Color.White,
                        fontSize = spx(19),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(dpx(10))
                            .clip(RoundedCornerShape(dpx(8))).background(Color(0xB3000000))
                            .padding(horizontal = dpx(10), vertical = dpx(4))
                    )
                }
            }
            Text(
                item.title,
                color = Color.White,
                fontSize = spx(21),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = dpx(14), vertical = dpx(12))
            )
        }
    }
}

@Composable
private fun PanelTitle(text: String) {
    Text(
        text,
        color = TelegramBlue,
        fontSize = spx(24),
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = dpx(18), start = dpx(8), bottom = dpx(4))
    )
}

@Composable
private fun PanelRow(
    label: String,
    checked: Boolean,
    palette: TvPalette,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit
) {
    FocusSurface(
        palette, RoundedCornerShape(dpx(16)), Modifier.fillMaxWidth(),
        selected = checked,
        focusedColor = Color(0x40FFFFFF),
        selectedColor = Color(0x332AABEE),
        focusScale = 1.02f,
        focusRequester = focusRequester,
        onClick = onClick
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = dpx(20), vertical = dpx(16)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                label,
                color = Color.White,
                fontSize = spx(25),
                fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (checked) TvIconView(TvIcon.CHECK, TelegramBlue, boxSize = dpx(30))
        }
    }
}

private fun createTdMediaSource(
    td: Td,
    meter: DefaultBandwidthMeter,
    fileId: Int,
    displayName: String,
    windowBytes: Long
): MediaSource =
    ProgressiveMediaSource.Factory(DataSource.Factory {
        TdDataSource(td, displayName, windowBytes).also { it.addTransferListener(meter) }
    }).createMediaSource(MediaItem.fromUri("td://file/$fileId"))
