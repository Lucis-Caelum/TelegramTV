package dev.teletv

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import com.google.i18n.phonenumbers.PhoneNumberUtil
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
internal fun StartupScreen(palette: TvPalette) {
    Box(Modifier.fillMaxSize().aurora(palette), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BrandMark(dpx(150))
            Row(Modifier.padding(top = dpx(28))) {
                Text("Telegram", color = palette.text, fontSize = spx(44), fontWeight = FontWeight.Bold)
                Text("TV", color = palette.accent, fontSize = spx(44), fontWeight = FontWeight.Bold)
            }
            Text(
                "Подключаемся к Telegram…",
                color = palette.muted,
                fontSize = spx(24),
                modifier = Modifier.padding(top = dpx(10))
            )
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

@Composable
internal fun PhoneLoginScreen(
    palette: TvPalette,
    qrLink: String?,
    onSubmitPhone: (String) -> Unit,
    onRequestQr: () -> Unit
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

    LaunchedEffect(qrLink) {
        if (qrLink == null) {
            delay(180)
            runCatching { phoneFocus.requestFocus() }
        }
    }

    val fieldShape = RoundedCornerShape(dpx(24))

    Row(
        Modifier.fillMaxSize().aurora(palette).padding(dpx(48)),
        horizontalArrangement = Arrangement.spacedBy(dpx(24))
    ) {
        Column(
            Modifier.weight(1f).fillMaxHeight().glassPanel(palette, dpx(30)).padding(dpx(52)),
            verticalArrangement = Arrangement.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BrandMark(dpx(84))
                Spacer(Modifier.width(dpx(24)))
                Text("Вход в Telegram", color = palette.text, fontSize = spx(46), fontWeight = FontWeight.Bold)
            }
            Text(
                if (qrLink == null) "Введи номер телефона, чтобы подключить аккаунт"
                else "Ожидаем подтверждение на телефоне. После сканирования вход завершится автоматически.",
                color = palette.muted,
                fontSize = spx(25),
                lineHeight = spx(34),
                modifier = Modifier.padding(top = dpx(22), bottom = dpx(34))
            )

            if (qrLink == null) {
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
            } else {
                Text(
                    "Открой Telegram на уже авторизованном устройстве и подтверди вход.",
                    color = palette.text,
                    fontSize = spx(27),
                    lineHeight = spx(37)
                )
            }
        }

        Column(
            Modifier.width(dpx(600)).fillMaxHeight().glassPanel(palette, dpx(30)).padding(dpx(36)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("Быстрый вход", color = palette.text, fontSize = spx(36), fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(dpx(14)))
            Text(
                "Telegram на телефоне → Настройки → Устройства → Подключить устройство",
                color = palette.muted,
                fontSize = spx(21),
                lineHeight = spx(29),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(dpx(26)))
            if (qrLink != null) {
                val bitmap = remember(qrLink) { createQrBitmap(qrLink, 440) }
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "QR-код входа в Telegram",
                        modifier = Modifier.size(dpx(400)).clip(RoundedCornerShape(dpx(18)))
                            .background(Color.White).padding(dpx(14))
                    )
                } else {
                    Text("Не удалось создать QR-код", color = Color(0xFFFF8585), fontSize = spx(22))
                }
                Text(
                    "Отсканируй QR-код камерой Telegram",
                    color = palette.text,
                    fontSize = spx(23),
                    modifier = Modifier.padding(top = dpx(20))
                )
            } else {
                Box(
                    Modifier.size(dpx(400)).clip(RoundedCornerShape(dpx(22))).background(palette.card),
                    contentAlignment = Alignment.Center
                ) {
                    Text("QR", color = palette.muted, fontSize = spx(96), fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(dpx(22)))
                FocusPanel("Войти по QR-коду", palette, Modifier.width(dpx(400)), onClick = onRequestQr)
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
