package dev.teletv

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

/** Логотип приложения: градиентный круг с бумажным самолётиком, самолётик строго по центру. */
@Composable
fun BrandMark(boxSize: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(boxSize).clip(CircleShape)
            .background(Brush.linearGradient(listOf(Color(0xFF4CC6FF), Color(0xFF1A7FE0)))),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_plane),
            contentDescription = "Telegram TV",
            modifier = Modifier.fillMaxSize().padding(boxSize * 0.10f)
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

/** Аватар по локальному пути к файлу (сохранённые аккаунты, когда TDLib не запущен). */
@Composable
fun TvAvatarPath(path: String, name: String, boxSize: Dp, modifier: Modifier = Modifier) {
    TvAvatar(
        fileId = if (path.isNotBlank()) 1 else 0,
        name = name,
        paths = mapOf(1 to path),
        boxSize = boxSize,
        modifier = modifier
    )
}

/**
 * Единая «поверхность с фокусом» для пульта: упругое увеличение при фокусе, светлое кольцо,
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
    val scale by animateFloatAsState(
        targetValue = if (focused) focusScale else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "tv-focus-scale"
    )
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
        focusScale = 1.08f,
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
        focusScale = 1.05f,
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

/** Таблетка-ярлык с иконкой, не получает фокус: закреп, индикаторы. */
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
    var shown by remember(text) { mutableStateOf(false) }
    LaunchedEffect(text) { shown = true }
    val progress by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(260),
        label = "notice-enter"
    )
    Text(
        text,
        color = color,
        fontSize = spx(22),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .graphicsLayer { alpha = progress; translationY = (1f - progress) * 48f }
            .widthIn(max = dpx(1100)).clip(shape)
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
    var shown by remember { mutableStateOf(false) }
    val enter by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(240),
        label = "sheet-enter"
    )
    LaunchedEffect(Unit) {
        shown = true
        delay(150)
        runCatching { closeFocus.requestFocus() }
    }
    val shape = RoundedCornerShape(dpx(34))
    Box(Modifier.fillMaxSize().aurora(palette), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .graphicsLayer {
                    alpha = enter
                    scaleX = 0.96f + 0.04f * enter
                    scaleY = 0.96f + 0.04f * enter
                }
                .widthIn(max = dpx(1180)).fillMaxWidth(0.9f).fillMaxHeight(0.92f)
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
