package dev.teletv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Дизайн-система TelegramTV. Значения перенесены из Figma Make прототипа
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
// fontScale — пользовательская настройка размера шрифта, влияет только на текст.
// ---------------------------------------------------------------------------

class TvScale(val k: Float, val fontScale: Float = 1f)

val LocalTvScale = compositionLocalOf { TvScale(0.75f) }

@Composable
fun ProvideTvScale(fontScale: Float = 1f, content: @Composable () -> Unit) {
    val configuration = LocalConfiguration.current
    val scale = minOf(configuration.screenWidthDp / 1920f, configuration.screenHeightDp / 1020.41f)
        .coerceIn(0.3f, 2f)
    CompositionLocalProvider(
        LocalTvScale provides TvScale(scale, fontScale.coerceIn(0.8f, 1.5f)),
        content = content
    )
}

@Composable
@ReadOnlyComposable
fun dpx(value: Number): Dp = (value.toFloat() * LocalTvScale.current.k).dp

@Composable
@ReadOnlyComposable
fun spx(value: Number): TextUnit {
    val scale = LocalTvScale.current
    return (value.toFloat() * scale.k * scale.fontScale).sp
}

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
