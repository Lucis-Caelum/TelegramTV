package dev.teletv

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.cos
import kotlin.math.sin

/**
 * Дизайн-система TelegramTV 0.4.0. Значения перенесены из Figma Make прототипа
 * (TelegramTVClient: src/index.css). В прототипе 1rem = 1px при кадре 1920x1080,
 * поэтому все размеры задаются в «пикселях прототипа» через dpx()/spx() и
 * масштабируются под реальный экран.
 */
data class TvPalette(
    val background: Color,
    val panel: Color,
    val card: Color,
    val cardFocused: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val border: Color,
    val glassStrong: Color = panel,
    val bubble: Color = card,
    val mineStart: Color = accent,
    val mineEnd: Color = accent,
    val mineText: Color = text,
    val mineMuted: Color = muted,
    val selected: Color = accent.copy(alpha = 0.15f),
    val ring: Color = Color.White,
    val mint: Color = accent,
    val badge: Color = accent,
    val sendStart: Color = accent,
    val sendEnd: Color = accent,
    val auroraA: Color = Color.Transparent,
    val auroraB: Color = Color.Transparent,
    val auroraC: Color = Color.Transparent,
    val isLight: Boolean = false,
)

fun paletteFor(choice: ThemeChoice): TvPalette = when (choice) {
    ThemeChoice.LIGHT -> TvPalette(
        background = Color(0xFFEDF1F7),
        panel = Color(0xFFF7F9FC),
        card = Color(0xFFE8EDF4),
        cardFocused = Color(0xFFFFFFFF),
        text = Color(0xFF122033),
        muted = Color(0xFF56677C),
        accent = Color(0xFF0A66C2),
        border = Color(0x140F1E3C),
        glassStrong = Color(0xFFFCFDFE),
        bubble = Color(0xFFFFFFFF),
        mineStart = Color(0xFFD3E8FF),
        mineEnd = Color(0xFFBCD9FF),
        mineText = Color(0xFF122033),
        mineMuted = Color(0xFF56677C),
        selected = Color(0x1A0A66D8),
        ring = Color(0xFF0A66D8),
        mint = Color(0xFF00845F),
        badge = Color(0xFF3A8BFF),
        sendStart = Color(0xFF3A86FF),
        sendEnd = Color(0xFF2459D6),
        auroraA = Color(0x4D5A96FF),
        auroraB = Color(0x33AA82FF),
        auroraC = Color.Transparent,
        isLight = true
    )
    ThemeChoice.AMOLED -> TvPalette(
        background = Color(0xFF000000),
        panel = Color(0xFF0A0B0E),
        card = Color(0xFF15181E),
        cardFocused = Color(0xFF232831),
        text = Color(0xFFF5F7FB),
        muted = Color(0xFF98A5B8),
        accent = Color(0xFF72BBFF),
        border = Color(0x14FFFFFF),
        glassStrong = Color(0xFF0E121A),
        bubble = Color(0xFF111318),
        mineStart = Color(0xFF3A7FF5),
        mineEnd = Color(0xFF2455C8),
        mineText = Color(0xFFFFFFFF),
        mineMuted = Color(0xBFFFFFFF),
        selected = Color(0x266CAAFF),
        ring = Color(0xF5FFFFFF),
        mint = Color(0xFF62D9B5),
        badge = Color(0xFF3A8BFF),
        sendStart = Color(0xFF3A86FF),
        sendEnd = Color(0xFF2459D6)
    )
    ThemeChoice.DARK -> TvPalette(
        background = Color(0xFF0A0E17),
        panel = Color(0xFF121926),
        card = Color(0xFF1C2431),
        cardFocused = Color(0xFF2A3342),
        text = Color(0xFFF5F7FB),
        muted = Color(0xFF98A5B8),
        accent = Color(0xFF72BBFF),
        border = Color(0x14FFFFFF),
        glassStrong = Color(0xFF151C2A),
        bubble = Color(0xFF1B222F),
        mineStart = Color(0xFF3A7FF5),
        mineEnd = Color(0xFF2455C8),
        mineText = Color(0xFFFFFFFF),
        mineMuted = Color(0xBFFFFFFF),
        selected = Color(0x266CAAFF),
        ring = Color(0xF5FFFFFF),
        mint = Color(0xFF62D9B5),
        badge = Color(0xFF3A8BFF),
        sendStart = Color(0xFF3A86FF),
        sendEnd = Color(0xFF2459D6),
        auroraA = Color(0x473876FF),
        auroraB = Color(0x338058FF),
        auroraC = Color(0x1A28C4FF)
    )
}

// ---------------------------------------------------------------------------
// Масштаб: 1 «px прототипа» = k dp. Как в CSS прототипа: min(vw / 1920, vh / 1020.4).
// ---------------------------------------------------------------------------

class TvScale(val k: Float)

val LocalTvScale = compositionLocalOf { TvScale(0.75f) }

@Composable
fun ProvideTvScale(content: @Composable () -> Unit) {
    val configuration = LocalConfiguration.current
    val scale = minOf(configuration.screenWidthDp / 1920f, configuration.screenHeightDp / 1020.41f)
        .coerceIn(0.3f, 2f)
    CompositionLocalProvider(LocalTvScale provides TvScale(scale), content = content)
}

@Composable
@ReadOnlyComposable
fun dpx(value: Number): Dp = (value.toFloat() * LocalTvScale.current.k).dp

@Composable
@ReadOnlyComposable
fun spx(value: Number): TextUnit = (value.toFloat() * LocalTvScale.current.k).sp

/** Фон «аврора» из прототипа: базовый цвет и три мягких радиальных свечения. */
fun Modifier.aurora(palette: TvPalette): Modifier = this
    .background(palette.background)
    .drawBehind {
        val w = size.width
        val h = size.height
        if (palette.auroraA.alpha > 0f) {
            drawRect(
                Brush.radialGradient(
                    listOf(palette.auroraA, Color.Transparent),
                    center = Offset(w * 0.24f, -h * 0.16f),
                    radius = w * 0.58f
                )
            )
        }
        if (palette.auroraB.alpha > 0f) {
            drawRect(
                Brush.radialGradient(
                    listOf(palette.auroraB, Color.Transparent),
                    center = Offset(w * 0.80f, -h * 0.20f),
                    radius = w * 0.47f
                )
            )
        }
        if (palette.auroraC.alpha > 0f) {
            drawRect(
                Brush.radialGradient(
                    listOf(palette.auroraC, Color.Transparent),
                    center = Offset(w * 0.54f, -h * 0.12f),
                    radius = w * 0.38f
                )
            )
        }
    }

/** Стеклянная панель прототипа: скругление, полупрозрачная заливка и тонкая рамка (без blur). */
fun Modifier.glassPanel(palette: TvPalette, radius: Dp): Modifier {
    val shape = RoundedCornerShape(radius)
    return this.clip(shape).background(palette.panel).border(1.dp, palette.border, shape)
}

// ---------------------------------------------------------------------------
// Иконки, нарисованные на Canvas (сетка 24x24, обводка 2, круглые окончания).
// ---------------------------------------------------------------------------

enum class TvIcon {
    SEARCH, SETTINGS, DOWNLOAD, SEND, CLOSE, CHEVRON_RIGHT, CHEVRON_LEFT, ARROW_DOWN,
    PLAY, PIN, FOLDER, CHAT, USER, FILE, TRASH, MIC, EYE, CHECK, LOGOUT, NOTE
}

@Composable
fun TvIconView(icon: TvIcon, tint: Color, modifier: Modifier = Modifier, boxSize: Dp = dpx(34)) {
    Canvas(modifier.size(boxSize)) {
        val s = size.width / 24f
        val strokeWidth = 2f * s
        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)

        fun pt(x: Float, y: Float) = Offset(x * s, y * s)

        fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(tint, pt(x1, y1), pt(x2, y2), strokeWidth = strokeWidth, cap = StrokeCap.Round)
        }

        fun poly(vararg points: Float, close: Boolean = false, fill: Boolean = false) {
            val path = Path()
            var i = 0
            while (i + 1 < points.size) {
                if (i == 0) path.moveTo(points[i] * s, points[i + 1] * s)
                else path.lineTo(points[i] * s, points[i + 1] * s)
                i += 2
            }
            if (close) path.close()
            drawPath(path, tint, style = if (fill) Fill else stroke)
        }

        when (icon) {
            TvIcon.SEARCH -> {
                drawCircle(tint, 7f * s, pt(10.5f, 10.5f), style = stroke)
                line(15.8f, 15.8f, 21f, 21f)
            }
            TvIcon.SETTINGS -> {
                drawCircle(tint, 3f * s, pt(12f, 12f), style = stroke)
                drawCircle(tint, 6.4f * s, pt(12f, 12f), style = stroke)
                for (i in 0 until 8) {
                    val angle = i * (Math.PI / 4).toFloat()
                    val c = cos(angle)
                    val d = sin(angle)
                    line(12f + 6.4f * c, 12f + 6.4f * d, 12f + 9.6f * c, 12f + 9.6f * d)
                }
            }
            TvIcon.DOWNLOAD -> {
                line(12f, 4f, 12f, 14.5f)
                poly(7.5f, 10.5f, 12f, 15f, 16.5f, 10.5f)
                poly(5f, 15.5f, 5f, 19.5f, 19f, 19.5f, 19f, 15.5f)
            }
            TvIcon.SEND -> {
                poly(3f, 11f, 21f, 3f, 14f, 21f, 11.5f, 13f, close = true, fill = true)
                poly(3f, 11f, 21f, 3f, 14f, 21f, 11.5f, 13f, close = true)
            }
            TvIcon.CLOSE -> {
                line(6f, 6f, 18f, 18f)
                line(18f, 6f, 6f, 18f)
            }
            TvIcon.CHEVRON_RIGHT -> poly(9f, 5f, 16f, 12f, 9f, 19f)
            TvIcon.CHEVRON_LEFT -> poly(15f, 5f, 8f, 12f, 15f, 19f)
            TvIcon.ARROW_DOWN -> {
                line(12f, 5f, 12f, 19f)
                poly(6f, 13f, 12f, 19f, 18f, 13f)
            }
            TvIcon.PLAY -> {
                poly(7f, 4.5f, 19.5f, 12f, 7f, 19.5f, close = true, fill = true)
                poly(7f, 4.5f, 19.5f, 12f, 7f, 19.5f, close = true)
            }
            TvIcon.PIN -> {
                drawCircle(tint, 4.2f * s, pt(12f, 8.5f))
                line(12f, 12.5f, 12f, 21f)
            }
            TvIcon.FOLDER -> poly(3f, 6.5f, 9.5f, 6.5f, 11.5f, 9f, 21f, 9f, 21f, 19f, 3f, 19f, close = true)
            TvIcon.CHAT -> {
                drawRoundRect(
                    tint, pt(3.5f, 4.5f), Size(17f * s, 12f * s),
                    CornerRadius(3f * s), style = stroke
                )
                poly(8f, 16.5f, 8f, 20.5f, 12.5f, 16.5f)
            }
            TvIcon.USER -> {
                drawCircle(tint, 3.8f * s, pt(12f, 8f), style = stroke)
                drawArc(
                    tint, 180f, 180f, false, pt(5f, 14f), Size(14f * s, 12f * s), style = stroke
                )
            }
            TvIcon.FILE -> {
                poly(6f, 3f, 14f, 3f, 19f, 8f, 19f, 21f, 6f, 21f, close = true)
                poly(14f, 3f, 14f, 8f, 19f, 8f)
                line(9f, 13f, 16f, 13f)
                line(9f, 17f, 16f, 17f)
            }
            TvIcon.TRASH -> {
                line(4f, 7f, 20f, 7f)
                poly(9f, 7f, 9f, 4.5f, 15f, 4.5f, 15f, 7f)
                poly(6.5f, 7f, 7.5f, 20f, 16.5f, 20f, 17.5f, 7f)
            }
            TvIcon.MIC -> {
                drawRoundRect(
                    tint, pt(9f, 3f), Size(6f * s, 11f * s),
                    CornerRadius(3f * s), style = stroke
                )
                drawArc(
                    tint, 0f, 180f, false, pt(5.5f, 8f), Size(13f * s, 11f * s), style = stroke
                )
                line(12f, 19.5f, 12f, 22f)
                line(9f, 22f, 15f, 22f)
            }
            TvIcon.EYE -> {
                drawOval(tint, pt(2.5f, 7f), Size(19f * s, 10f * s), style = stroke)
                drawCircle(tint, 2.4f * s, pt(12f, 12f))
            }
            TvIcon.CHECK -> poly(5f, 12.5f, 10f, 17.5f, 19f, 7f)
            TvIcon.LOGOUT -> {
                poly(10f, 4f, 5f, 4f, 5f, 20f, 10f, 20f)
                line(10f, 12f, 20f, 12f)
                poly(16f, 8f, 20f, 12f, 16f, 16f)
            }
            TvIcon.NOTE -> {
                drawCircle(tint, 3f * s, pt(8f, 17.5f))
                line(11f, 17.5f, 11f, 5f)
                line(11f, 5f, 18f, 7.5f)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Базовые компоненты
// ---------------------------------------------------------------------------

private val avatarGradients = listOf(
    Color(0xFF4CC6FF) to Color(0xFF1A7FE0),
    Color(0xFF9B86FF) to Color(0xFF5B33D6),
    Color(0xFF3DD6B0) to Color(0xFF0F8F82),
    Color(0xFFFF8FB5) to Color(0xFFC2457E),
    Color(0xFFFFB454) to Color(0xFFD27A1E),
    Color(0xFF7FA6FF) to Color(0xFF3A5FC4),
    Color(0xFF9BD65A) to Color(0xFF4F8F2A),
    Color(0xFFFF8A7A) to Color(0xFFD8483E)
)

/** Логотип приложения: градиентный круг с бумажным самолётиком. */
@Composable
fun BrandMark(boxSize: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(boxSize).clip(CircleShape)
            .background(Brush.linearGradient(listOf(Color(0xFF4CC6FF), Color(0xFF1A7FE0)))),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.app_icon_foreground),
            contentDescription = "Telegram TV",
            modifier = Modifier.fillMaxSize().padding(boxSize * 0.09f)
        )
    }
}

@Composable
fun TvAvatar(
    fileId: Int,
    name: String,
    paths: Map<Int, String>,
    boxSize: Dp,
    modifier: Modifier = Modifier
) {
    val path = if (fileId > 0) paths[fileId] else null
    Box(modifier.size(boxSize).clip(CircleShape), contentAlignment = Alignment.Center) {
        if (path != null) {
            AsyncImage(
                model = path,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val pair = avatarGradients[Math.floorMod(name.hashCode(), avatarGradients.size)]
            val initials = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
                .take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("")
                .ifBlank { "T" }
            Box(
                Modifier.fillMaxSize().background(Brush.linearGradient(listOf(pair.first, pair.second))),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    initials,
                    color = Color.White,
                    fontSize = (boxSize.value * 0.38f).sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Единая «поверхность с фокусом» для пульта: масштаб при фокусе, светлое кольцо,
 * отдельная заливка для выбранного состояния. Выбранное и фокус визуально различаются.
 */
@Composable
fun FocusSurface(
    palette: TvPalette,
    shape: Shape,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    restColor: Color = Color.Transparent,
    focusedColor: Color = palette.cardFocused,
    selectedColor: Color = palette.selected,
    focusScale: Float = 1.03f,
    focusRequester: FocusRequester? = null,
    contentAlignment: Alignment = Alignment.CenterStart,
    onClick: () -> Unit,
    content: @Composable BoxScope.(focused: Boolean) -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) focusScale else 1f, label = "tv-focus-scale")
    val ringWidth = dpx(3)
    Box(
        modifier
            .zIndex(if (focused) 1f else 0f)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(
                when {
                    focused -> focusedColor
                    selected -> selectedColor
                    else -> restColor
                }
            )
            .then(if (focused) Modifier.border(ringWidth, palette.ring, shape) else Modifier)
            .focusable()
            .clickable(onClick = onClick),
        contentAlignment = contentAlignment
    ) {
        content(focused)
    }
}

@Composable
fun FocusPanel(
    label: String,
    palette: TvPalette,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit
) {
    FocusSurface(
        palette, RoundedCornerShape(dpx(18)), modifier.heightIn(min = dpx(68)),
        selected = selected,
        restColor = palette.card,
        focusRequester = focusRequester,
        contentAlignment = Alignment.Center,
        onClick = onClick
    ) { focused ->
        Text(
            label,
            color = if (focused || selected) palette.text else palette.muted,
            fontSize = spx(24),
            fontWeight = if (focused || selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = dpx(24), vertical = dpx(14))
        )
    }
}

/** Таблетка для плеера. Размеры в обычных dp: плеер задаёт ширину кнопок сам. */
@Composable
fun FocusAction(
    label: String,
    palette: TvPalette,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit
) {
    FocusSurface(
        palette, RoundedCornerShape(50), modifier,
        restColor = palette.card,
        focusScale = 1.045f,
        focusRequester = focusRequester,
        contentAlignment = Alignment.Center,
        onClick = onClick
    ) { focused ->
        Text(
            label,
            color = if (focused) palette.text else palette.muted,
            fontSize = if (compact) 17.sp else 18.sp,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.padding(
                horizontal = if (compact) 10.dp else 18.dp,
                vertical = if (compact) 8.dp else 15.dp
            )
        )
    }
}

@Composable
fun PrimaryButton(
    label: String,
    palette: TvPalette,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit
) {
    FocusSurface(
        palette, RoundedCornerShape(dpx(20)), modifier.heightIn(min = dpx(72)),
        restColor = palette.sendStart,
        focusedColor = palette.sendEnd,
        focusRequester = focusRequester,
        contentAlignment = Alignment.Center,
        onClick = onClick
    ) {
        Text(
            label,
            color = Color.White,
            fontSize = spx(26),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = dpx(28), vertical = dpx(14))
        )
    }
}

@Composable
fun IconCircleButton(
    icon: TvIcon,
    palette: TvPalette,
    modifier: Modifier = Modifier,
    diameter: Dp = dpx(60),
    restColor: Color = palette.card,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit
) {
    FocusSurface(
        palette, CircleShape, modifier.size(diameter),
        restColor = restColor,
        focusScale = 1.06f,
        focusRequester = focusRequester,
        contentAlignment = Alignment.Center,
        onClick = onClick
    ) { focused ->
        TvIconView(icon, if (focused) palette.text else palette.muted, boxSize = diameter * 0.5f)
    }
}

@Composable
fun IconLabelButton(
    icon: TvIcon,
    label: String,
    palette: TvPalette,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit
) {
    FocusSurface(
        palette, RoundedCornerShape(50), modifier.heightIn(min = dpx(64)),
        restColor = palette.card,
        focusScale = 1.04f,
        focusRequester = focusRequester,
        contentAlignment = Alignment.Center,
        onClick = onClick
    ) { focused ->
        Row(
            Modifier.padding(horizontal = dpx(24), vertical = dpx(12)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TvIconView(icon, if (focused) palette.text else palette.muted, boxSize = dpx(30))
            Spacer(Modifier.width(dpx(10)))
            Text(
                label,
                color = if (focused) palette.text else palette.muted,
                fontSize = spx(24),
                fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
fun CountBadge(count: Int, palette: TvPalette, modifier: Modifier = Modifier) {
    Box(
        modifier.heightIn(min = dpx(34)).widthIn(min = dpx(34))
            .clip(RoundedCornerShape(50)).background(palette.badge),
        contentAlignment = Alignment.Center
    ) {
        Text(
            if (count > 99) "99+" else count.toString(),
            color = Color.White,
            fontSize = spx(20),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = dpx(10))
        )
    }
}

@Composable
fun NoticePill(text: String, color: Color, palette: TvPalette) {
    val shape = RoundedCornerShape(dpx(20))
    Text(
        text,
        color = color,
        fontSize = spx(22),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.widthIn(max = dpx(1100)).clip(shape)
            .background(palette.glassStrong).border(dpx(1), palette.border, shape)
            .padding(horizontal = dpx(26), vertical = dpx(14))
    )
}

/**
 * Полноэкранный «лист» в стиле диалога прототипа: заголовок, кнопка закрытия и содержимое.
 * Содержимое получает оставшуюся высоту и само решает, прокручиваться ли ему.
 */
@Composable
fun SheetScreen(
    title: String,
    palette: TvPalette,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val closeFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(150)
        runCatching { closeFocus.requestFocus() }
    }
    val shape = RoundedCornerShape(dpx(34))
    Box(Modifier.fillMaxSize().aurora(palette), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = dpx(1180)).fillMaxWidth(0.9f).fillMaxHeight(0.92f)
                .clip(shape).background(palette.glassStrong).border(dpx(1), palette.border, shape)
                .padding(dpx(40))
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    color = palette.text,
                    fontSize = spx(36),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                IconCircleButton(TvIcon.CLOSE, palette, focusRequester = closeFocus, onClick = onBack)
            }
            Spacer(Modifier.height(dpx(18)))
            Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
            Spacer(Modifier.height(dpx(20)))
            Column(Modifier.weight(1f).fillMaxWidth(), content = content)
        }
    }
}

/**
 * Прокручиваемая область, которой можно управлять стрелками пульта: фокус на области,
 * вверх/вниз листают страницу, на краю фокус уходит дальше.
 */
@Composable
fun DpadScrollArea(
    palette: TvPalette,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    var focused by remember { mutableStateOf(false) }
    var viewport by remember { mutableIntStateOf(0) }
    val shape = RoundedCornerShape(dpx(22))
    Box(
        modifier
            .onSizeChanged { viewport = it.height }
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .border(if (focused) dpx(3) else dpx(1), if (focused) palette.ring else palette.border, shape)
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionDown -> if (scroll.value < scroll.maxValue) {
                        scope.launch { scroll.animateScrollBy(viewport * 0.65f) }
                        true
                    } else false
                    Key.DirectionUp -> if (scroll.value > 0) {
                        scope.launch { scroll.animateScrollBy(-viewport * 0.65f) }
                        true
                    } else false
                    else -> false
                }
            }
            .focusable()
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).padding(dpx(26)),
            content = content
        )
    }
}

// ---------------------------------------------------------------------------
// Форматирование
// ---------------------------------------------------------------------------

fun tvSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> String.format(Locale.US, "%.1f ГБ", bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024 -> String.format(Locale.US, "%.0f МБ", bytes / (1024.0 * 1024))
    else -> String.format(Locale.US, "%.0f КБ", bytes / 1024.0)
}

fun tvDuration(seconds: Int): String {
    val total = seconds.coerceAtLeast(0)
    val hours = total / 3600
    val minutes = total % 3600 / 60
    val secs = total % 60
    return if (hours > 0) String.format(Locale.US, "%d:%02d:%02d", hours, minutes, secs)
    else String.format(Locale.US, "%d:%02d", minutes, secs)
}

fun tvCount(value: Int): String = when {
    value >= 1_000_000 -> String.format(Locale("ru"), "%.1f млн", value / 1_000_000.0)
    value >= 10_000 -> String.format(Locale("ru"), "%.0f тыс.", value / 1000.0)
    value >= 1_000 -> String.format(Locale("ru"), "%.1f тыс.", value / 1000.0)
    else -> value.toString()
}

fun tvDayNumber(timestamp: Int): Long {
    val millis = timestamp * 1000L
    return (millis + TimeZone.getDefault().getOffset(millis)) / 86_400_000L
}

fun tvTime(timestamp: Int): String {
    if (timestamp <= 0) return ""
    return runCatching {
        SimpleDateFormat("HH:mm", Locale("ru")).format(Date(timestamp * 1000L))
    }.getOrDefault("")
}

/** Время для списка чатов: сегодня — часы и минуты, раньше — день и месяц. */
fun tvClock(timestamp: Int): String {
    if (timestamp <= 0) return ""
    val today = tvDayNumber((System.currentTimeMillis() / 1000L).toInt())
    if (tvDayNumber(timestamp) == today) return tvTime(timestamp)
    return runCatching {
        SimpleDateFormat("d MMM", Locale("ru")).format(Date(timestamp * 1000L))
    }.getOrDefault("")
}

fun tvDateTime(timestamp: Int): String {
    if (timestamp <= 0) return ""
    return runCatching {
        SimpleDateFormat("d MMM yyyy · HH:mm", Locale("ru")).format(Date(timestamp * 1000L))
    }.getOrDefault("")
}

fun tvDayLabel(timestamp: Int): String {
    val now = (System.currentTimeMillis() / 1000L).toInt()
    val day = tvDayNumber(timestamp)
    val today = tvDayNumber(now)
    if (day == today) return "Сегодня"
    if (day == today - 1) return "Вчера"
    val sameYear = runCatching {
        val format = SimpleDateFormat("yyyy", Locale.US)
        format.format(Date(timestamp * 1000L)) == format.format(Date(now * 1000L))
    }.getOrDefault(true)
    val pattern = if (sameYear) "d MMMM" else "d MMMM yyyy"
    return runCatching {
        SimpleDateFormat(pattern, Locale("ru")).format(Date(timestamp * 1000L))
    }.getOrDefault("")
}
