package dev.teletv

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.tv.material3.Text

/** Бегущий блик для скелетонов загрузки. Читает анимацию только на этапе рисования. */
fun Modifier.shimmer(base: Color, highlight: Color): Modifier = composed {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmer-phase"
    )
    drawBehind {
        drawRect(base)
        val w = size.width
        val x = (phase * 2.4f - 0.7f) * w
        drawRect(
            Brush.horizontalGradient(
                listOf(Color.Transparent, highlight, Color.Transparent),
                startX = x,
                endX = x + w * 0.7f
            )
        )
    }
}

/** Вращающийся индикатор загрузки. */
@Composable
fun Spinner(color: Color, boxSize: Dp, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "spinner")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "spinner-angle"
    )
    Canvas(modifier.size(boxSize)) {
        val strokeWidth = size.width * 0.12f
        val inset = strokeWidth / 2f
        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
        drawArc(
            color.copy(alpha = 0.22f), 0f, 360f, false,
            topLeft = Offset(inset, inset), size = arcSize,
            style = Stroke(strokeWidth)
        )
        rotate(angle) {
            drawArc(
                color, 0f, 100f, false,
                topLeft = Offset(inset, inset), size = arcSize,
                style = Stroke(strokeWidth, cap = StrokeCap.Round)
            )
        }
    }
}

/** Три прыгающие точки «Загружаем…». */
@Composable
fun LoadingDots(color: Color, modifier: Modifier = Modifier, dotSize: Dp = dpx(10)) {
    val transition = rememberInfiniteTransition(label = "dots")
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(dotSize * 0.7f),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { index ->
            val pulse by transition.animateFloat(
                initialValue = 0.4f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    tween(520, easing = FastOutSlowInEasing),
                    RepeatMode.Reverse,
                    initialStartOffset = StartOffset(index * 170)
                ),
                label = "dot-$index"
            )
            Box(
                Modifier.size(dotSize)
                    .graphicsLayer {
                        scaleX = pulse
                        scaleY = pulse
                        alpha = 0.45f + 0.55f * pulse
                    }
                    .clip(CircleShape).background(color)
            )
        }
    }
}

/** Эмодзи, который мягко подпрыгивает и покачивается. */
@Composable
fun BouncingEmoji(emoji: String, fontSize: TextUnit, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "bounce")
    val lift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bounce-lift"
    )
    val tilt by transition.animateFloat(
        initialValue = -8f,
        targetValue = 8f,
        animationSpec = infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bounce-tilt"
    )
    Text(
        emoji,
        fontSize = fontSize,
        modifier = modifier.graphicsLayer {
            translationY = -lift * 18f
            rotationZ = tilt
        }
    )
}

/**
 * Медленно всплывающие полупрозрачные эмодзи на заднем плане.
 * Всё считается в graphicsLayer, поэтому анимация не вызывает перекомпоновку.
 */
@Composable
fun FloatingEmojis(
    emojis: List<String>,
    modifier: Modifier = Modifier,
    maxAlpha: Float = 0.22f
) {
    var area by remember { mutableStateOf(IntSize.Zero) }
    Box(modifier.fillMaxSize().onSizeChanged { area = it }) {
        emojis.forEachIndexed { index, emoji ->
            val transition = rememberInfiniteTransition(label = "float-$index")
            val duration = 16000 + (index % 5) * 2300
            val rise by transition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    tween(duration, easing = LinearEasing),
                    RepeatMode.Restart,
                    initialStartOffset = StartOffset((index * 2900) % duration)
                ),
                label = "rise-$index"
            )
            val sway by transition.animateFloat(
                initialValue = -1f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    tween(3200 + index * 310, easing = FastOutSlowInEasing),
                    RepeatMode.Reverse
                ),
                label = "sway-$index"
            )
            val column = (index * 0.618f) % 1f
            Text(
                emoji,
                fontSize = spx(34 + (index % 3) * 8),
                modifier = Modifier.graphicsLayer {
                    translationX = area.width * (0.05f + 0.9f * column) + sway * 26f
                    translationY = area.height * (1.05f - 1.2f * rise)
                    rotationZ = sway * 10f
                    alpha = maxAlpha * when {
                        rise < 0.1f -> rise / 0.1f
                        rise > 0.85f -> (1f - rise) / 0.15f
                        else -> 1f
                    }
                }
            )
        }
    }
}

/** Логотип с пульсирующим кольцом: экран запуска и ожидание. */
@Composable
fun PulsingBrand(boxSize: Dp, palette: TvPalette, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "brand")
    val ring by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing)),
        label = "brand-ring"
    )
    val breathe by transition.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "brand-breathe"
    )
    Box(modifier.size(boxSize * 1.7f), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(boxSize)
                .graphicsLayer {
                    val grow = 1f + ring * 0.7f
                    scaleX = grow
                    scaleY = grow
                    alpha = 0.45f * (1f - ring)
                }
                .clip(CircleShape).background(palette.accent)
        )
        BrandMark(boxSize, Modifier.graphicsLayer { scaleX = breathe; scaleY = breathe })
    }
}

/** Пустое состояние: подпрыгивающий эмодзи, заголовок и подсказка. */
@Composable
fun EmptyState(
    emoji: String,
    title: String,
    subtitle: String,
    palette: TvPalette,
    modifier: Modifier = Modifier
) {
    Column(
        modifier.fillMaxSize().padding(dpx(30)),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BouncingEmoji(emoji, spx(76))
        Spacer(Modifier.height(dpx(16)))
        Text(
            title,
            color = palette.text,
            fontSize = spx(30),
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        if (subtitle.isNotBlank()) {
            Text(
                subtitle,
                color = palette.muted,
                fontSize = spx(22),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = dpx(8))
            )
        }
    }
}

/** Скелетон списка чатов, пока Telegram отдаёт первые данные. */
@Composable
fun ChatListSkeleton(palette: TvPalette) {
    Column(Modifier.fillMaxSize().padding(horizontal = dpx(18), vertical = dpx(8))) {
        repeat(7) {
            Row(
                Modifier.fillMaxWidth().height(dpx(114)).padding(horizontal = dpx(18)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(dpx(80)).clip(CircleShape)
                        .shimmer(palette.card, palette.cardFocused)
                )
                Column(Modifier.padding(start = dpx(20)).weight(1f)) {
                    Box(
                        Modifier.fillMaxWidth(0.55f).height(dpx(24)).clip(RoundedCornerShape(50))
                            .shimmer(palette.card, palette.cardFocused)
                    )
                    Spacer(Modifier.height(dpx(14)))
                    Box(
                        Modifier.fillMaxWidth(0.85f).height(dpx(20)).clip(RoundedCornerShape(50))
                            .shimmer(palette.card, palette.cardFocused)
                    )
                }
            }
        }
    }
}
