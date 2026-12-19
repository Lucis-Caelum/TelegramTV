package dev.teletv

import android.graphics.Bitmap
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import com.google.i18n.phonenumbers.PhoneNumberUtil
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.delay
import java.util.Locale

private val BackdropEmojis = listOf("✈️", "💬", "✨", "🎬", "📸", "📎", "🔒", "🌙", "📺", "🚀")

/** Экран запуска: пульсирующий логотип, всплывающие эмодзи и прыгающие точки. */
@Composable
internal fun StartupScreen(palette: TvPalette) {
    Box(Modifier.fillMaxSize().aurora(palette), contentAlignment = Alignment.Center) {
        FloatingEmojis(BackdropEmojis)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            PulsingBrand(dpx(150), palette)
            Row(Modifier.padding(top = dpx(8))) {
                Text("Telegram", color = palette.text, fontSize = spx(46), fontWeight = FontWeight.Bold)
                Text("TV", color = palette.accent, fontSize = spx(46), fontWeight = FontWeight.Bold)
            }
            Text(
                "Подключаемся к Telegram",
                color = palette.muted,
                fontSize = spx(24),
                modifier = Modifier.padding(top = dpx(10))
            )
            LoadingDots(palette.accent, Modifier.padding(top = dpx(18)))
        }
    }
}

@Composable
internal fun NoticeScreen(text: String, palette: TvPalette) {
    Box(Modifier.fillMaxSize().aurora(palette), contentAlignment = Alignment.Center) {
        Text(
            text,
            color = palette.text,
            fontSize = spx(30),
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = dpx(1200)).padding(dpx(40))
        )
    }
}

// ---------------------------------------------------------------------------
// Выбор аккаунта (как на YouTube для Android TV)
// ---------------------------------------------------------------------------

@Composable
internal fun AccountPickerScreen(
    accounts: List<SavedAccount>,
    palette: TvPalette,
    onSelect: (SavedAccount) -> Unit,
    onAdd: () -> Unit,
    onRemove: (SavedAccount) -> Unit
) {
    val signedIn = remember(accounts) { accounts.filter { it.isSignedIn } }
    var removeTarget by remember { mutableStateOf<SavedAccount?>(null) }
    val firstFocus = remember { FocusRequester() }
    val cancelFocus = remember { FocusRequester() }

    LaunchedEffect(removeTarget) {
        delay(if (removeTarget == null) 450L else 100L)
        runCatching {
            if (removeTarget == null) firstFocus.requestFocus() else cancelFocus.requestFocus()
        }
    }

    Box(Modifier.fillMaxSize().aurora(palette)) {
        FloatingEmojis(BackdropEmojis, maxAlpha = 0.16f)
        Column(
            Modifier.fillMaxSize().padding(dpx(64)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            BrandMark(dpx(88))
            Text(
                "Выберите аккаунт",
                color = palette.text,
                fontSize = spx(54),
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = dpx(24))
            )
            Text(
                if (removeTarget == null) "Нажмите на аккаунт, чтобы войти, или добавьте другой"
                else "Это действие нельзя отменить",
                color = palette.muted,
                fontSize = spx(25),
                modifier = Modifier.padding(top = dpx(10))
            )
            Spacer(Modifier.height(dpx(40)))

            val target = removeTarget
            if (target == null) {
                LazyRow(
                    Modifier.fillMaxWidth().focusGroup(),
                    horizontalArrangement = Arrangement.spacedBy(dpx(56), Alignment.CenterHorizontally),
                    contentPadding = PaddingValues(horizontal = dpx(40), vertical = dpx(30))
                ) {
                    itemsIndexed(signedIn, key = { _, account -> account.id }) { index, account ->
                        AccountBubble(
                            account = account,
                            index = index,
                            palette = palette,
                            focusRequester = if (index == 0) firstFocus else null,
                            onSelect = { onSelect(account) },
                            onRemove = { removeTarget = account }
                        )
                    }
                    item(key = "add-account") {
                        AddAccountBubble(
                            index = signedIn.size,
                            palette = palette,
                            focusRequester = if (signedIn.isEmpty()) firstFocus else null,
                            onClick = onAdd
                        )
                    }
                }
            } else {
                Column(
                    Modifier.widthIn(max = dpx(900)).fillMaxWidth(0.7f)
                        .glassPanel(palette, dpx(30)).padding(dpx(44)),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TvAvatarPath(target.avatarPath, target.name, dpx(120))
                    Text(
                        "Удалить «${target.name}» с этого устройства?",
                        color = palette.text,
                        fontSize = spx(32),
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = dpx(20))
                    )
                    Text(
                        "Сессия будет завершена в Telegram, а локальные данные и кэш этого аккаунта удалены. Войти снова можно по QR-коду или номеру.",
                        color = palette.muted,
                        fontSize = spx(23),
                        lineHeight = spx(32),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = dpx(12), bottom = dpx(30))
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(dpx(20))) {
                        FocusPanel("Отмена", palette, Modifier.width(dpx(300)), focusRequester = cancelFocus) {
                            removeTarget = null
                        }
                        PrimaryButton("Удалить", palette, Modifier.width(dpx(300))) {
                            removeTarget = null
                            onRemove(target)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountBubble(
    account: SavedAccount,
    index: Int,
    palette: TvPalette,
    focusRequester: FocusRequester?,
    onSelect: () -> Unit,
    onRemove: () -> Unit
) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(index * 110L)
        shown = true
    }
    val enter by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow),
        label = "bubble-enter"
    )
    Column(
        Modifier.graphicsLayer {
            alpha = enter.coerceIn(0f, 1f)
            scaleX = 0.7f + 0.3f * enter
            scaleY = 0.7f + 0.3f * enter
            translationY = (1f - enter) * 60f
        },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box {
            FocusSurface(
                palette, CircleShape, Modifier.size(dpx(240)),
                restColor = palette.card,
                focusScale = 1.07f,
                focusRequester = focusRequester,
                contentAlignment = Alignment.Center,
                onClick = onSelect
            ) {
                TvAvatarPath(account.avatarPath, account.name, dpx(232))
            }
            IconCircleButton(
                TvIcon.SETTINGS, palette,
                Modifier.align(Alignment.TopEnd),
                diameter = dpx(64),
                restColor = palette.glassStrong,
                onClick = onRemove
            )
        }
        Text(
            account.name,
            color = palette.text,
            fontSize = spx(30),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = dpx(300)).padding(top = dpx(16))
        )
        if (account.username.isNotBlank()) {
            Text("@${account.username}", color = palette.muted, fontSize = spx(22), maxLines = 1)
        }
    }
}

@Composable
private fun AddAccountBubble(
    index: Int,
    palette: TvPalette,
    focusRequester: FocusRequester?,
    onClick: () -> Unit
) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(index * 110L)
        shown = true
    }
    val enter by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow),
        label = "add-bubble-enter"
    )
    Column(
        Modifier.graphicsLayer {
            alpha = enter.coerceIn(0f, 1f)
            scaleX = 0.7f + 0.3f * enter
            scaleY = 0.7f + 0.3f * enter
            translationY = (1f - enter) * 60f
        },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FocusSurface(
            palette, CircleShape, Modifier.size(dpx(240)).border(dpx(2), palette.border, CircleShape),
            restColor = palette.glassStrong,
            focusScale = 1.07f,
            focusRequester = focusRequester,
            contentAlignment = Alignment.Center,
            onClick = onClick
        ) { focused ->
            TvIconView(TvIcon.PLUS, if (focused) palette.text else palette.muted, boxSize = dpx(96))
        }
        Text(
            "Добавить аккаунт",
            color = palette.text,
            fontSize = spx(28),
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = dpx(16))
        )
        Text("Вход по QR-коду или номеру", color = palette.muted, fontSize = spx(21))
    }
}

// ---------------------------------------------------------------------------
// Код подтверждения и облачный пароль
// ---------------------------------------------------------------------------

/** Ввод одного значения: код подтверждения или облачный пароль. */
@Composable
internal fun AuthInputScreen(
    title: String,
    hint: String,
    secret: Boolean,
    buttonLabel: String,
    palette: TvPalette,
    keyboardType: KeyboardType = if (secret) KeyboardType.Password else KeyboardType.Text,
    onSubmit: (String) -> Unit
) {
    var value by remember { mutableStateOf("") }
    var fieldFocused by remember { mutableStateOf(false) }
    val fieldFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(120)
        runCatching { fieldFocus.requestFocus() }
    }
    val fieldShape = RoundedCornerShape(dpx(24))
    Box(Modifier.fillMaxSize().aurora(palette), contentAlignment = Alignment.Center) {
        FloatingEmojis(BackdropEmojis, maxAlpha = 0.14f)
        Column(
            Modifier.widthIn(max = dpx(980)).fillMaxWidth(0.8f)
                .glassPanel(palette, dpx(30)).padding(dpx(56))
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BrandMark(dpx(72))
                Spacer(Modifier.width(dpx(22)))
                Text(title, color = palette.text, fontSize = spx(44), fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(dpx(34)))
            BasicTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
                textStyle = TextStyle(color = palette.text, fontSize = spx(32)),
                cursorBrush = SolidColor(palette.accent),
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus)
                    .onFocusChanged { fieldFocused = it.isFocused }
                    .clip(fieldShape).background(palette.card)
                    .border(
                        if (fieldFocused) dpx(3) else dpx(1),
                        if (fieldFocused) palette.ring else palette.border,
                        fieldShape
                    )
                    .padding(horizontal = dpx(30), vertical = dpx(26)),
                decorationBox = { inner ->
                    Box {
                        if (value.isEmpty()) Text(hint, color = palette.muted, fontSize = spx(28))
                        inner()
                    }
                }
            )
            Spacer(Modifier.height(dpx(28)))
            PrimaryButton(buttonLabel, palette, Modifier.width(dpx(360))) {
                if (value.isNotBlank()) onSubmit(value.trim())
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Вход: номер телефона и QR на одном экране
// ---------------------------------------------------------------------------

private data class CallingCountry(
    val region: String,
    val name: String,
    val callingCode: Int,
    val flag: String
) {
    val dialCode: String get() = "+$callingCode"
}

private fun flagEmoji(region: String): String {
    val out = StringBuilder()
    region.uppercase(Locale.ROOT).forEach { ch ->
        out.appendCodePoint(0x1F1E6 + (ch.code - 'A'.code))
    }
    return out.toString()
}

private fun callingCountries(): List<CallingCountry> {
    val util = PhoneNumberUtil.getInstance()
    return util.supportedRegions.mapNotNull { region ->
        val code = util.getCountryCodeForRegion(region)
        if (code <= 0) return@mapNotNull null
        val nativeLocale = Locale.getAvailableLocales()
            .firstOrNull { it.country.equals(region, ignoreCase = true) && it.language.isNotBlank() }
            ?: Locale("", region)
        val name = Locale("", region).getDisplayCountry(nativeLocale).ifBlank { region }
        CallingCountry(region, name, code, flagEmoji(region))
    }.distinctBy { it.region }.sortedBy { it.name.lowercase(Locale.getDefault()) }
}

private fun createQrBitmap(value: String, size: Int): Bitmap? = runCatching {
    val matrix = QRCodeWriter().encode(value, BarcodeFormat.QR_CODE, size, size)
    Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bitmap ->
        for (y in 0 until size) {
            for (x in 0 until size) {
                bitmap.setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
            }
        }
    }
}.getOrNull()

/**
 * Вход по номеру и по QR-коду на одном экране: QR запрашивается сразу при открытии,
 * поэтому нажимать на него не нужно, а переходов на другой экран нет.
 */
@Composable
internal fun PhoneLoginScreen(
    palette: TvPalette,
    qrLink: String?,
    onSubmitPhone: (String) -> Unit,
    onRequestQr: () -> Unit,
    onEnsureQr: () -> Unit,
    onBackToAccounts: (() -> Unit)?
) {
    val countries = remember { callingCountries() }
    val defaultRegion = remember {
        val localeRegion = Locale.getDefault().country.uppercase(Locale.ROOT)
        countries.firstOrNull { it.region == localeRegion }
            ?: countries.firstOrNull { it.region == "RU" }
            ?: countries.first()
    }
    var selectedCountry by remember { mutableStateOf(defaultRegion) }
    var phoneDigits by remember { mutableStateOf("") }
    var countryPickerOpen by remember { mutableStateOf(false) }
    var fieldFocused by remember { mutableStateOf(false) }
    val phoneFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        onEnsureQr()
        delay(250)
        runCatching { phoneFocus.requestFocus() }
    }

    val fieldShape = RoundedCornerShape(dpx(24))
    val qrBitmap = remember(qrLink) { qrLink?.let { createQrBitmap(it, 520) } }
    val qrAlpha by animateFloatAsState(
        targetValue = if (qrBitmap != null) 1f else 0f,
        animationSpec = tween(350),
        label = "qr-fade"
    )

    Box(Modifier.fillMaxSize().aurora(palette)) {
        FloatingEmojis(BackdropEmojis, maxAlpha = 0.12f)
        Row(
            Modifier.fillMaxSize().padding(dpx(48)),
            horizontalArrangement = Arrangement.spacedBy(dpx(24))
        ) {
            Column(
                Modifier.weight(1f).fillMaxHeight().glassPanel(palette, dpx(30)).padding(dpx(52)),
                verticalArrangement = Arrangement.Center
            ) {
                if (onBackToAccounts != null) {
                    IconLabelButton(TvIcon.CHEVRON_LEFT, "К аккаунтам", palette, onClick = onBackToAccounts)
                    Spacer(Modifier.height(dpx(26)))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BrandMark(dpx(84))
                    Spacer(Modifier.width(dpx(24)))
                    Text("Вход в Telegram", color = palette.text, fontSize = spx(46), fontWeight = FontWeight.Bold)
                }
                Text(
                    "Введи номер телефона или отсканируй QR-код справа",
                    color = palette.muted,
                    fontSize = spx(25),
                    lineHeight = spx(34),
                    modifier = Modifier.padding(top = dpx(22), bottom = dpx(34))
                )

                Row(
                    Modifier.fillMaxWidth().height(dpx(92))
                        .onFocusChanged { fieldFocused = it.hasFocus }
                        .clip(fieldShape).background(palette.card)
                        .border(
                            if (fieldFocused) dpx(3) else dpx(1),
                            if (fieldFocused) palette.ring else palette.border,
                            fieldShape
                        )
                        .padding(horizontal = dpx(12)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FocusPanel(
                        "${selectedCountry.flag} ${selectedCountry.dialCode} ▾",
                        palette,
                        Modifier.width(dpx(210))
                    ) { countryPickerOpen = true }
                    BasicTextField(
                        value = phoneDigits,
                        onValueChange = { raw ->
                            phoneDigits = raw.filterIndexed { index, ch ->
                                ch.isDigit() || (ch == '+' && index == 0) || ch == ' ' || ch == '-' || ch == '(' || ch == ')'
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
                        textStyle = TextStyle(color = palette.text, fontSize = spx(32)),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier.weight(1f).padding(start = dpx(22)).focusRequester(phoneFocus),
                        decorationBox = { inner ->
                            Box {
                                if (phoneDigits.isBlank()) Text("Номер телефона", color = palette.muted, fontSize = spx(28))
                                inner()
                            }
                        }
                    )
                }
                Spacer(Modifier.height(dpx(26)))
                PrimaryButton("Продолжить", palette, Modifier.width(dpx(360))) {
                    val raw = phoneDigits.trim().replace(Regex("[^+0-9]"), "")
                    val fullNumber = if (raw.startsWith("+")) raw else selectedCountry.dialCode + raw
                    if (fullNumber.count(Char::isDigit) >= 5) onSubmitPhone(fullNumber)
                }
                Text(
                    "Код подтверждения придёт в Telegram или по SMS. При включённой двухэтапной защите потребуется облачный пароль.",
                    color = palette.muted,
                    fontSize = spx(21),
                    lineHeight = spx(29),
                    modifier = Modifier.padding(top = dpx(26))
                )
            }

            Column(
                Modifier.width(dpx(600)).fillMaxHeight().glassPanel(palette, dpx(30)).padding(dpx(36)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("Вход по QR-коду", color = palette.text, fontSize = spx(36), fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(dpx(12)))
                Text(
                    "Telegram на телефоне → Настройки → Устройства → Подключить устройство",
                    color = palette.muted,
                    fontSize = spx(21),
                    lineHeight = spx(29),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(dpx(26)))
                Box(Modifier.size(dpx(400)), contentAlignment = Alignment.Center) {
                    if (qrBitmap != null) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "QR-код входа в Telegram",
                            modifier = Modifier.fillMaxSize()
                                .graphicsLayer {
                                    alpha = qrAlpha
                                    scaleX = 0.94f + 0.06f * qrAlpha
                                    scaleY = 0.94f + 0.06f * qrAlpha
                                }
                                .clip(RoundedCornerShape(dpx(18)))
                                .background(Color.White).padding(dpx(14))
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Spinner(palette.accent, dpx(84))
                            Text(
                                "Готовим QR-код",
                                color = palette.muted,
                                fontSize = spx(24),
                                modifier = Modifier.padding(top = dpx(18))
                            )
                        }
                    }
                }
                Text(
                    "Код обновляется автоматически",
                    color = palette.text,
                    fontSize = spx(22),
                    modifier = Modifier.padding(top = dpx(18), bottom = dpx(14))
                )
                FocusPanel("Обновить QR-код", palette, Modifier.width(dpx(400)), onClick = onRequestQr)
            }
        }
    }

    if (countryPickerOpen) {
        CountryPickerDialog(
            countries = countries,
            palette = palette,
            onSelect = { selectedCountry = it; countryPickerOpen = false },
            onDismiss = { countryPickerOpen = false }
        )
    }
}

@Composable
private fun CountryPickerDialog(
    countries: List<CallingCountry>,
    palette: TvPalette,
    onSelect: (CallingCountry) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var searchFocused by remember { mutableStateOf(false) }
    val filtered = remember(query, countries) {
        if (query.isBlank()) countries else countries.filter {
            it.name.contains(query, ignoreCase = true) ||
                it.region.contains(query, ignoreCase = true) ||
                it.dialCode.contains(query)
        }
    }
    val fieldShape = RoundedCornerShape(dpx(20))
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.width(dpx(780)).height(dpx(860))
                .clip(RoundedCornerShape(dpx(34))).background(palette.glassStrong)
                .border(dpx(1), palette.border, RoundedCornerShape(dpx(34)))
                .padding(dpx(32))
        ) {
            Text("Выбери страну или код", color = palette.text, fontSize = spx(34), fontWeight = FontWeight.SemiBold)
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(color = palette.text, fontSize = spx(26)),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier.fillMaxWidth().padding(top = dpx(20), bottom = dpx(16))
                    .onFocusChanged { searchFocused = it.isFocused }
                    .clip(fieldShape).background(palette.card)
                    .border(
                        if (searchFocused) dpx(3) else dpx(1),
                        if (searchFocused) palette.ring else palette.border,
                        fieldShape
                    )
                    .padding(horizontal = dpx(22), vertical = dpx(18)),
                decorationBox = { inner ->
                    Box {
                        if (query.isBlank()) Text("Поиск страны или кода", color = palette.muted, fontSize = spx(24))
                        inner()
                    }
                }
            )
            LazyColumn(
                Modifier.fillMaxSize().focusGroup(),
                verticalArrangement = Arrangement.spacedBy(dpx(6))
            ) {
                items(filtered, key = { it.region }) { country ->
                    FocusPanel(
                        "${country.flag}  ${country.name}   ${country.dialCode}",
                        palette,
                        Modifier.fillMaxWidth()
                    ) { onSelect(country) }
                }
            }
        }
    }
}
