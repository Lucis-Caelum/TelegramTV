package dev.teletv

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.items as lazyItems
import com.google.i18n.phonenumbers.PhoneNumberUtil
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import android.graphics.Bitmap
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DesktopApp(vm: AppViewModel, palette: TvPalette) {
    val auth by vm.td.auth.collectAsState()
    val screen by vm.screen.collectAsState()
    val message by vm.message.collectAsState()
    val authStatus by vm.td.authStatus.collectAsState()

    BackHandler(enabled = screen !is Screen.Chats && auth == AuthStep.Ready) {
        vm.back()
    }

    LaunchedEffect(message) {
        val current = message
        if (current != null) {
            delay(7000)
            if (vm.message.value == current) vm.message.value = null
        }
    }

    Box(Modifier.fillMaxSize().background(palette.background)) {
        when (val state = auth) {
            AuthStep.Loading -> DesktopStartup(palette)
            AuthStep.NeedApiKeys -> DesktopNotice(
                "В этой сборке не настроено подключение к Telegram.",
                palette
            )
            AuthStep.Phone -> DesktopPhoneLogin(
                palette = palette,
                qrLink = null,
                onSubmitPhone = { vm.td.submitPhone(it) },
                onRequestQr = { vm.td.requestQrAuthentication() }
            )
            is AuthStep.Qr -> DesktopPhoneLogin(
                palette = palette,
                qrLink = state.link,
                onSubmitPhone = { vm.td.submitPhone(it) },
                onRequestQr = { vm.td.requestQrAuthentication() }
            )
            AuthStep.Code -> DesktopAuthInput(
                "Код подтверждения",
                "Код из Telegram или SMS",
                false,
                "Подтвердить",
                palette,
                keyboardType = KeyboardType.NumberPassword
            ) { vm.td.submitCode(it) }
            AuthStep.Password -> DesktopAuthInput(
                "Облачный пароль",
                "Пароль двухфакторной защиты",
                true,
                "Войти",
                palette,
                keyboardType = KeyboardType.Password
            ) { vm.td.submitPassword(it) }
            AuthStep.Ready -> when (val current = screen) {
                Screen.Chats -> DesktopShell(vm, null, palette)
                is Screen.Posts -> DesktopShell(vm, current.chat, palette)
                is Screen.PostDetails -> DesktopPostDetails(vm, current.post, current.chat, palette)
                is Screen.Gallery -> MediaGalleryScreen(
                    vm, current.items, current.caption, current.chat, palette, current.startIndex
                ) { vm.back() }
                is Screen.Document -> DocumentViewerScreen(vm, current.post, current.chat, palette) { vm.back() }
                is Screen.Play -> PlayerScreen(
                    vm.td, current.post,
                    autoPlay = vm.autoPlayVideos.value,
                    lowMemory = vm.lowMemoryPlayback.value
                ) { vm.back() }
                is Screen.Comments -> DesktopCommentsScreen(vm, current.post, current.chat, palette)
                Screen.Profile -> ProfileScreen(vm, palette) { vm.back() }
                Screen.Downloads -> DownloadsScreen(vm, palette) { vm.back() }
                Screen.Settings -> DesktopSettings(vm, palette)
            }
            is AuthStep.Unsupported -> DesktopNotice(
                "Этот способ входа пока не поддерживается: ${state.state}",
                palette
            )
        }

        Column(
            Modifier.align(Alignment.BottomCenter).padding(horizontal = 24.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            authStatus?.let { Text(it, color = palette.muted, fontSize = 14.sp, maxLines = 2) }
            message?.let { Text(it, color = Color(0xFFFF7777), fontSize = 15.sp, maxLines = 2) }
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

@Composable
private fun DesktopPhoneLogin(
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
    val phoneFocus = remember { FocusRequester() }

    LaunchedEffect(qrLink) {
        if (qrLink == null) {
            delay(180)
            runCatching { phoneFocus.requestFocus() }
        }
    }

    Row(
        Modifier.fillMaxSize().padding(horizontal = 54.dp, vertical = 34.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            Modifier.weight(1f).fillMaxHeight().padding(end = 34.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text("Вход в Telegram", color = palette.text, fontSize = 36.sp, fontWeight = FontWeight.Bold)
            Text(
                if (qrLink == null) "Введи номер телефона, чтобы подключить аккаунт"
                else "Ожидаем подтверждение на телефоне. После сканирования вход завершится автоматически.",
                color = palette.muted,
                fontSize = 17.sp,
                lineHeight = 24.sp,
                modifier = Modifier.padding(top = 12.dp, bottom = 25.dp)
            )

            if (qrLink == null) {
                Row(
                    Modifier.fillMaxWidth().height(64.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.panel)
                        .border(1.dp, palette.border.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FocusPanel(
                        "${selectedCountry.flag} ${selectedCountry.dialCode} ▾",
                        palette,
                        Modifier.width(150.dp)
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
                        textStyle = TextStyle(color = palette.text, fontSize = 24.sp),
                        modifier = Modifier.weight(1f).padding(start = 16.dp).focusRequester(phoneFocus),
                        decorationBox = { inner ->
                            Box {
                                if (phoneDigits.isBlank()) Text("Номер телефона", color = palette.muted, fontSize = 21.sp)
                                inner()
                            }
                        }
                    )
                }
                Spacer(Modifier.height(18.dp))
                FocusPanel("Продолжить", palette, Modifier.width(250.dp)) {
                    val raw = phoneDigits.trim().replace(Regex("[^+0-9]"), "")
                    val fullNumber = if (raw.startsWith("+")) raw else selectedCountry.dialCode + raw
                    if (fullNumber.count(Char::isDigit) >= 5) onSubmitPhone(fullNumber)
                }
                Text(
                    "Код подтверждения придёт в Telegram или по SMS. При включённой двухэтапной защите потребуется облачный пароль.",
                    color = palette.muted,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    modifier = Modifier.padding(top = 19.dp)
                )
            } else {
                Text(
                    "Открой Telegram на уже авторизованном устройстве и подтверди вход.",
                    color = palette.text,
                    fontSize = 18.sp,
                    lineHeight = 25.sp
                )
            }
        }

        Column(
            Modifier.width(440.dp).fillMaxHeight()
                .clip(RoundedCornerShape(18.dp))
                .background(palette.panel)
                .border(1.dp, palette.border.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("Быстрый вход", color = palette.text, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Text(
                "Telegram на телефоне → Настройки → Устройства → Подключить устройство",
                color = palette.muted,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(Modifier.height(18.dp))
            if (qrLink != null) {
                val bitmap = remember(qrLink) { createQrBitmap(qrLink, 380) }
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "QR-код входа в Telegram",
                        modifier = Modifier.size(300.dp).clip(RoundedCornerShape(8.dp))
                            .background(Color.White).padding(10.dp)
                    )
                } else {
                    Text("Не удалось создать QR-код", color = Color(0xFFFF8585), fontSize = 15.sp)
                }
                Text("Отсканируй QR-код камерой Telegram", color = palette.text, fontSize = 15.sp,
                    modifier = Modifier.padding(top = 14.dp))
            } else {
                Box(
                    Modifier.size(300.dp).clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF14263A)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("QR", color = Color(0xFF8DA6C2), fontSize = 66.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(14.dp))
                FocusPanel("Войти по QR-коду", palette, Modifier.width(270.dp), onClick = onRequestQr)
            }
        }
    }

    if (countryPickerOpen) {
        DesktopCountryPicker(
            countries = countries,
            palette = palette,
            onSelect = { selectedCountry = it; countryPickerOpen = false },
            onDismiss = { countryPickerOpen = false }
        )
    }
}

@Composable
private fun DesktopCountryPicker(
    countries: List<CallingCountry>,
    palette: TvPalette,
    onSelect: (CallingCountry) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, countries) {
        if (query.isBlank()) countries else countries.filter {
            it.name.contains(query, ignoreCase = true) ||
                it.region.contains(query, ignoreCase = true) ||
                it.dialCode.contains(query)
        }
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.width(600.dp).height(620.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(palette.panel)
                .padding(22.dp)
        ) {
            Text("Выбери страну или код", color = palette.text, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(color = palette.text, fontSize = 18.sp),
                modifier = Modifier.fillMaxWidth().padding(top = 15.dp, bottom = 12.dp)
                    .clip(RoundedCornerShape(10.dp)).background(palette.card)
                    .padding(horizontal = 15.dp, vertical = 14.dp),
                decorationBox = { inner ->
                    Box {
                        if (query.isBlank()) Text("Поиск страны или кода", color = palette.muted, fontSize = 17.sp)
                        inner()
                    }
                }
            )
            LazyColumn(
                Modifier.fillMaxSize().focusGroup(),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                lazyItems(filtered, key = { it.region }) { country ->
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
private fun DesktopStartup(palette: TvPalette) {
    Column(
        Modifier.fillMaxSize().background(palette.background),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier.size(124.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xFF229ED9)),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.foundation.Image(
                painter = painterResource(id = R.drawable.app_icon_foreground),
                contentDescription = "Telegram",
                modifier = Modifier.fillMaxSize().padding(19.dp)
            )
        }
        Text(
            "Telegram TV",
            color = palette.text,
            fontSize = 31.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 22.dp)
        )
        Text(
            "Подключаемся к Telegram…",
            color = palette.muted,
            fontSize = 17.sp,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

@Composable
private fun DesktopNotice(text: String, palette: TvPalette) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = palette.text, fontSize = 25.sp)
    }
}

@Composable
private fun DesktopAuthInput(
    title: String,
    hint: String,
    secret: Boolean,
    buttonLabel: String,
    palette: TvPalette,
    keyboardType: KeyboardType = if (secret) KeyboardType.Password else KeyboardType.Text,
    onSubmit: (String) -> Unit
) {
    var value by remember { mutableStateOf("") }
    val fieldFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(120)
        runCatching { fieldFocus.requestFocus() }
    }
    Column(
        Modifier.fillMaxSize().padding(horizontal = 80.dp, vertical = 55.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(title, color = palette.text, fontSize = 38.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(28.dp))
        BasicTextField(
            value = value,
            onValueChange = { value = it },
            singleLine = true,
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            textStyle = TextStyle(color = palette.text, fontSize = 25.sp),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
            modifier = Modifier.focusRequester(fieldFocus).widthIn(min = 450.dp, max = 700.dp).fillMaxWidth()
                .clip(RoundedCornerShape(12.dp)).background(palette.panel)
                .padding(horizontal = 23.dp, vertical = 22.dp),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) Text(hint, color = palette.muted, fontSize = 22.sp)
                    inner()
                }
            }
        )
        Spacer(Modifier.height(22.dp))
        FocusPanel(buttonLabel, palette, Modifier.width(260.dp)) {
            if (value.isNotBlank()) onSubmit(value.trim())
        }
    }
}

/**
 * Three-pane Telegram Desktop layout, simplified for a television:
 * folder rail, chat list, and a persistent conversation pane.
 */
@Composable
private fun DesktopShell(vm: AppViewModel, selectedChat: ChatItem?, palette: TvPalette) {
    Row(Modifier.fillMaxSize().background(palette.background).focusGroup()) {
        DesktopFolderRail(vm, palette)
        DesktopChatList(vm, selectedChat, palette)
        Box(
            Modifier.weight(1f).fillMaxHeight().background(palette.background)
        ) {
            if (selectedChat == null) {
                DesktopWelcome(palette)
            } else {
                DesktopConversation(vm, selectedChat, palette)
            }
        }
    }
}

@Composable
private fun DesktopFolderRail(vm: AppViewModel, palette: TvPalette) {
    val account by vm.account.collectAsState()
    val paths by vm.td.filePaths.collectAsState()
    val folders by vm.folders.collectAsState()
    val selected by vm.selectedFolder.collectAsState()

    LaunchedEffect(account.avatarFileId) { vm.td.requestPreview(account.avatarFileId) }

    Column(
        Modifier.width(150.dp).fillMaxHeight().background(palette.panel)
            .padding(horizontal = 10.dp, vertical = 15.dp).focusGroup(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                .background(palette.card.copy(alpha = 0.5f))
                .focusable().clickable { vm.openProfile() }
                .padding(vertical = 9.dp, horizontal = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RailAvatar(account.avatarFileId, account.name, paths, palette)
            Column(Modifier.weight(1f).padding(start = 7.dp)) {
                Text(account.name, color = palette.text, fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    account.username.takeIf { it.isNotBlank() }?.let { "@$it" } ?: "Профиль",
                    color = palette.muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.height(9.dp))
        FocusPanel("Все чаты", palette, Modifier.fillMaxWidth(), selected == null) {
            vm.selectFolder(null)
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 3.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            items(folders, key = { "folder-${it.id}" }) { folder ->
                FocusPanel(
                    folder.title,
                    palette,
                    Modifier.fillMaxWidth(),
                    selected?.id == folder.id
                ) { vm.selectFolder(folder) }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.Center
        ) {
            RailIconButton("↓", "Загрузки", palette) { vm.openDownloads() }
            Spacer(Modifier.width(10.dp))
            RailIconButton("⚙", "Настройки", palette) { vm.screen.value = Screen.Settings }
        }
    }
}

@Composable
private fun RailIconButton(icon: String, label: String, palette: TvPalette, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(44.dp).onFocusChanged { focused = it.isFocused }
                .clip(CircleShape)
                .background(if (focused) palette.cardFocused else palette.card)
                .border(if (focused) 2.dp else 1.dp, if (focused) palette.accent else palette.border.copy(alpha = 0.45f), CircleShape)
                .focusable().clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) { Text(icon, color = if (focused) palette.accent else palette.text, fontSize = 21.sp) }
        Text(label, color = palette.muted, fontSize = 10.sp, modifier = Modifier.padding(top = 3.dp))
    }
}

@Composable
private fun RailAvatar(
    fileId: Int,
    name: String,
    paths: Map<Int, String>,
    palette: TvPalette
) {
    Box(Modifier.size(54.dp).clip(CircleShape).background(palette.card), contentAlignment = Alignment.Center) {
        if (fileId > 0 && paths[fileId] != null) {
            AsyncImage(
                model = paths[fileId],
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            DesktopInitials(name, palette, Modifier.fillMaxSize(), 20.sp)
        }
    }
}

@Composable
private fun DesktopChatList(vm: AppViewModel, selectedChat: ChatItem?, palette: TvPalette) {
    val chats by vm.chats.collectAsState()
    val search by vm.globalSearch.collectAsState()
    val busy by vm.busy.collectAsState()
    val selectedFolder by vm.selectedFolder.collectAsState()
    val paths by vm.td.filePaths.collectAsState()
    val filtered = remember(chats, search) {
        if (search.isBlank()) chats else chats.filter {
            it.title.contains(search, ignoreCase = true)
        }
    }

    Column(
        Modifier.width(370.dp).fillMaxHeight().background(palette.panel.copy(alpha = 0.62f))
            .border(width = 1.dp, color = palette.border.copy(alpha = 0.24f))
            .padding(horizontal = 15.dp, vertical = 18.dp)
    ) {
        Text(
            selectedFolder?.title ?: "Сообщения",
            color = palette.text,
            fontSize = 25.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        DesktopSearchField(
            value = search,
            hint = "Поиск",
            palette = palette,
            onValueChange = { vm.globalSearch.value = it },
            modifier = Modifier.fillMaxWidth().padding(top = 15.dp)
        )
        Spacer(Modifier.height(13.dp))
        when {
            busy && chats.isEmpty() -> DesktopNotice("Загружаем чаты…", palette)
            filtered.isEmpty() -> DesktopNotice(
                if (search.isBlank()) "В этой папке пока нет чатов" else "Ничего не найдено",
                palette
            )
            else -> LazyColumn(
                Modifier.fillMaxSize().focusGroup(),
                contentPadding = PaddingValues(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                items(filtered, key = { it.id }) { chat ->
                    DesktopChatRow(
                        chat = chat,
                        td = vm.td,
                        paths = paths,
                        palette = palette,
                        selected = selectedChat?.id == chat.id
                    ) { vm.openChat(chat) }
                }
            }
        }
    }
}

@Composable
private fun DesktopChatRow(
    chat: ChatItem,
    td: Td,
    paths: Map<Int, String>,
    palette: TvPalette,
    selected: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val highlighted = selected || focused
    val scale by animateFloatAsState(if (focused) 1.015f else 1f, label = "chat-row-focus")
    LaunchedEffect(chat.avatarFileId) { td.requestPreview(chat.avatarFileId) }

    Row(
        Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(10.dp))
            .background(
                when {
                    focused -> palette.cardFocused
                    selected -> palette.accent.copy(alpha = 0.16f)
                    else -> Color.Transparent
                }
            )
            .border(
                if (focused) 2.dp else if (selected) 1.dp else 1.dp,
                if (focused) palette.accent else if (selected) palette.accent.copy(alpha = 0.55f) else Color.Transparent,
                RoundedCornerShape(10.dp)
            )
            .focusable().clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(54.dp).clip(CircleShape).background(palette.card), contentAlignment = Alignment.Center) {
            if (chat.avatarFileId > 0 && paths[chat.avatarFileId] != null) {
                AsyncImage(
                    model = paths[chat.avatarFileId],
                    contentDescription = chat.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                DesktopInitials(chat.title, palette, Modifier.fillMaxSize(), 20.sp)
            }
        }
        Column(Modifier.weight(1f).padding(start = 11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    chat.title,
                    color = palette.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (chat.isPinned) {
                    Text("  📌", color = palette.accent, fontSize = 12.sp)
                }
            }
            Text(
                chat.subtitle.ifBlank { "Telegram" },
                color = palette.muted,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            if (chat.lastMessageDate > 0) {
                Text(desktopTime(chat.lastMessageDate), color = palette.muted, fontSize = 11.sp)
            }
            if (chat.unreadCount > 0) {
                Box(
                    Modifier.padding(top = 6.dp).clip(CircleShape)
                        .background(palette.accent).padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        if (chat.unreadCount > 99) "99+" else chat.unreadCount.toString(),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopWelcome(palette: TvPalette) {
    Column(
        Modifier.fillMaxSize().padding(50.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Telegram", color = palette.text, fontSize = 42.sp, fontWeight = FontWeight.Bold)
        Text(
            "Выбери чат слева, чтобы открыть переписку и публикации.",
            color = palette.muted,
            fontSize = 21.sp,
            modifier = Modifier.padding(top = 12.dp)
        )
    }
}

@Composable
private fun DesktopConversation(vm: AppViewModel, chat: ChatItem, palette: TvPalette) {
    val posts by vm.feedPosts.collectAsState()
    val search by vm.postSearch.collectAsState()
    val busy by vm.busy.collectAsState()
    val loadingMore by vm.loadingMorePosts.collectAsState()
    val paths by vm.td.filePaths.collectAsState()
    val latestScrollRequest by vm.latestScrollRequest.collectAsState()
    val listState = rememberLazyListState()

    LaunchedEffect(latestScrollRequest, chat.id) {
        if (latestScrollRequest != null && chat.isPrivate) {
            listState.animateScrollToItem(0)
            vm.latestScrollRequest.value = null
        }
    }

    LaunchedEffect(listState, posts.size, search, chat.id) {
        if (search.isNotBlank()) return@LaunchedEffect
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.maxOfOrNull { it.index } ?: -1
        }.distinctUntilChanged().collect { lastVisible ->
            if (posts.isNotEmpty() && lastVisible >= posts.size - 6) {
                vm.loadMorePosts(chat)
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().background(palette.panel)
                .padding(horizontal = 25.dp, vertical = 17.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    chat.title,
                    color = palette.text,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (chat.subtitle.isNotBlank()) chat.subtitle else "Telegram",
                    color = palette.muted,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
            DesktopSearchField(
                value = search,
                hint = "Поиск в канале",
                palette = palette,
                onValueChange = { vm.searchInChat(chat, it) },
                modifier = Modifier.width(390.dp)
            )
        }
        when {
            busy && posts.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("Загружаем сообщения…", color = palette.muted, fontSize = 22.sp)
            }
            posts.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    if (search.isBlank()) "В этом чате пока нет сообщений" else "Ничего не найдено",
                    color = palette.muted,
                    fontSize = 22.sp
                )
            }
            else -> LazyColumn(
                state = listState,
                reverseLayout = true,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 42.dp).focusGroup(),
                contentPadding = PaddingValues(top = 22.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                items(posts, key = { it.key }) { entry ->
                    TelegramMessage(
                        entry = entry,
                        palette = palette,
                        paths = paths,
                        td = vm.td,
                        chatTitle = chat.title,
                        highlightOutgoing = chat.isPrivate,
                        onOpenPost = { selectedPost -> vm.openPost(selectedPost, chat) },
                        onOpenComments = { vm.openComments(entry.post, chat) },
                        onPlay = { media ->
                            vm.play(
                                media.copy(
                                    title = entry.post.title,
                                    text = entry.post.text
                                ),
                                chat
                            )
                        }
                    )
                }
                if (loadingMore) {
                    item(key = "loading-more") {
                        Text(
                            "Загружаем историю…",
                            color = palette.muted,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            }
        }
        if (chat.canSendMessages && search.isBlank()) {
            DesktopMessageComposer(vm, chat, palette)
        }
    }
}

@Composable
private fun DesktopMessageComposer(vm: AppViewModel, chat: ChatItem, palette: TvPalette) {
    var draft by remember(chat.id) { mutableStateOf("") }
    val sending by vm.sendingMessage.collectAsState()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 38.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(12.dp)).background(palette.panel)
            .border(1.dp, palette.border.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .padding(horizontal = 15.dp, vertical = 8.dp).focusGroup(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicTextField(
            value = draft,
            onValueChange = { draft = it },
            singleLine = true,
            textStyle = TextStyle(color = palette.text, fontSize = 18.sp),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(palette.accent),
            modifier = Modifier.weight(1f).heightIn(min = 40.dp, max = 64.dp)
                .padding(end = 14.dp),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (draft.isBlank()) Text("Сообщение…", color = palette.muted, fontSize = 17.sp)
                    inner()
                }
            }
        )
        FocusPanel(
            if (sending) "Отправка…" else "Отправить",
            palette,
            Modifier.width(150.dp),
            onClick = {
                if (draft.isNotBlank() && !sending) vm.sendText(chat, draft) { draft = "" }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TelegramMessage(
    entry: FeedEntry,
    palette: TvPalette,
    paths: Map<Int, String>,
    td: Td,
    chatTitle: String,
    highlightOutgoing: Boolean,
    onOpenPost: (PostItem) -> Unit,
    onOpenComments: () -> Unit,
    onPlay: (PostItem) -> Unit
) {
    val post = entry.post
    val outgoingHighlight = entry.isOutgoing && highlightOutgoing
    Column(
        Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 5.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (outgoingHighlight) palette.accent.copy(alpha = 0.075f) else Color.Transparent)
            .border(
                if (outgoingHighlight) 1.dp else 1.dp,
                if (outgoingHighlight) palette.accent.copy(alpha = 0.4f) else Color.Transparent,
                RoundedCornerShape(9.dp)
            )
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                entry.authorSignature.ifBlank { chatTitle },
                color = palette.accent,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.weight(1f))
            Text(desktopDate(post.date), color = palette.muted, fontSize = 13.sp)
        }

        if (post.text.isNotBlank()) {
            Text(
                post.text,
                color = palette.text,
                fontSize = 20.sp,
                lineHeight = 29.sp,
                modifier = Modifier.widthIn(max = 1020.dp).fillMaxWidth()
            )
        }

        when {
            entry.mediaItems.size == 1 -> {
                TelegramMedia(
                    media = entry.mediaItems.first(),
                    palette = palette,
                    paths = paths,
                    td = td,
                    width = 850.dp,
                    onClick = {
                        if (entry.mediaItems.first().kind == PostKind.VIDEO) onPlay(entry.mediaItems.first())
                        else onOpenPost(entry.mediaItems.first())
                    }
                )
            }
            entry.mediaItems.size > 1 -> {
                FlowRow(
                    modifier = Modifier.widthIn(max = 930.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                    maxItemsInEachRow = 3
                ) {
                    entry.mediaItems.forEach { media ->
                        TelegramMedia(
                            media = media,
                            palette = palette,
                            paths = paths,
                            td = td,
                            width = 285.dp,
                            onClick = {
                                if (media.kind == PostKind.VIDEO) onPlay(media) else onOpenPost(media)
                            }
                        )
                    }
                }
            }
            post.kind == PostKind.FILE -> {
                FocusPanel("Открыть файл", palette, Modifier.width(260.dp)) { onOpenPost(post) }
            }
        }

        if (post.kind == PostKind.TEXT && post.text.isNotBlank()) {
            FocusPanel("Открыть сообщение", palette, Modifier.width(225.dp)) { onOpenPost(post) }
        }

        Row(
            Modifier.widthIn(max = 930.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (post.sizeBytes > 0) {
                Text(desktopSize(post.sizeBytes), color = palette.muted, fontSize = 12.sp)
                Spacer(Modifier.width(14.dp))
            }
            if (post.durationSec > 0) {
                Text(desktopDuration(post.durationSec), color = palette.muted, fontSize = 12.sp)
                Spacer(Modifier.width(14.dp))
            }
            if (entry.viewCount > 0) {
                Text("◉ ${entry.viewCount}", color = palette.muted, fontSize = 12.sp)
                Spacer(Modifier.width(14.dp))
            }
            if (entry.hasComments) {
                FocusPanel(
                    if (entry.commentCount > 0) "Комментарии · ${entry.commentCount}" else "Комментарии",
                    palette,
                    Modifier.width(205.dp),
                    onClick = onOpenComments
                )
            }
        }
        Box(
            Modifier.widthIn(max = 930.dp).fillMaxWidth()
                .height(1.dp).background(palette.border.copy(alpha = 0.28f))
        )
    }
}

@Composable
private fun TelegramMedia(
    media: PostItem,
    palette: TvPalette,
    paths: Map<Int, String>,
    td: Td,
    width: Dp,
    onClick: () -> Unit
) {
    val previewId = media.previewFileId.takeIf { it > 0 } ?: 0
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.025f else 1f, label = "media-focus")
    LaunchedEffect(previewId) { td.requestPreview(previewId) }

    Box(
        Modifier.width(width).aspectRatio(16f / 9f)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(9.dp))
            .background(palette.panel)
            .border(
                if (focused) 3.dp else 1.dp,
                if (focused) palette.accent else palette.border.copy(alpha = 0.35f),
                RoundedCornerShape(9.dp)
            )
            .focusable().clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (previewId > 0 && paths[previewId] != null) {
            AsyncImage(
                model = paths[previewId],
                contentDescription = media.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                when (media.kind) {
                    PostKind.VIDEO -> "ВИДЕО"
                    PostKind.PHOTO -> "ФОТО"
                    PostKind.AUDIO -> "АУДИО"
                    PostKind.STICKER -> "СТИКЕР"
                    PostKind.FILE -> "ФАЙЛ"
                    else -> "МЕДИА"
                },
                color = palette.muted,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        }
        if (media.kind == PostKind.VIDEO || media.kind == PostKind.AUDIO) {
            Box(
                Modifier.size(58.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (media.kind == PostKind.VIDEO) "▶" else "♫",
                    color = Color.White,
                    fontSize = 27.sp
                )
            }
        }
        if (media.durationSec > 0 || media.sizeBytes > 0) {
            Text(
                buildString {
                    if (media.durationSec > 0) append(desktopDuration(media.durationSec))
                    if (media.durationSec > 0 && media.sizeBytes > 0) append(" · ")
                    if (media.sizeBytes > 0) append(desktopSize(media.sizeBytes))
                },
                color = Color.White,
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.BottomEnd)
                    .padding(8.dp).clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .padding(horizontal = 7.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
fun DesktopCommentsScreen(
    vm: AppViewModel,
    post: PostItem,
    chat: ChatItem,
    palette: TvPalette
) {
    val replies by vm.threadMessages.collectAsState()
    val loading by vm.loadingThread.collectAsState()
    val paths by vm.td.filePaths.collectAsState()

    Column(
        Modifier.fillMaxSize().padding(horizontal = 46.dp, vertical = 26.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FocusPanel("‹  Назад", palette, Modifier.width(150.dp)) { vm.back() }
            Column(Modifier.padding(start = 18.dp)) {
                Text("Комментарии", color = palette.text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Text(chat.title, color = palette.muted, fontSize = 14.sp)
            }
        }

        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                .background(palette.panel).padding(18.dp)
        ) {
            Text(post.title, color = palette.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            if (post.text.isNotBlank()) {
                Text(
                    post.text,
                    color = palette.muted,
                    fontSize = 16.sp,
                    lineHeight = 23.sp,
                    modifier = Modifier.padding(top = 7.dp)
                )
            }
            Text(desktopDate(post.date), color = palette.muted, fontSize = 12.sp,
                modifier = Modifier.padding(top = 8.dp))
        }

        Spacer(Modifier.height(15.dp))
        when {
            loading && replies.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Загружаем комментарии…", color = palette.muted, fontSize = 20.sp)
            }
            replies.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "Комментарии недоступны или пока отсутствуют.",
                    color = palette.muted,
                    fontSize = 19.sp
                )
            }
            else -> LazyColumn(
                Modifier.fillMaxSize().focusGroup(),
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(replies, key = { it.messageId }) { reply ->
                    var focused by remember(reply.messageId) { mutableStateOf(false) }
                    val scale by animateFloatAsState(
                        if (focused) 1.01f else 1f,
                        label = "comment-focus"
                    )
                    LaunchedEffect(reply.previewFileId) { vm.td.requestPreview(reply.previewFileId) }
                    Column(
                        Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }
                            .onFocusChanged { focused = it.isFocused }
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (focused) palette.cardFocused else palette.card)
                            .border(
                                if (focused) 2.dp else 1.dp,
                                if (focused) palette.accent else palette.border.copy(alpha = 0.25f),
                                RoundedCornerShape(9.dp)
                            )
                            .focusable()
                            .clickable {
                                if (reply.kind == PostKind.VIDEO) vm.play(reply, chat)
                                else vm.openPost(reply, chat)
                            }
                            .padding(15.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Ответ",
                                color = palette.accent,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.weight(1f))
                            Text(desktopDate(reply.date), color = palette.muted, fontSize = 12.sp)
                        }
                        if (reply.text.isNotBlank()) {
                            Text(
                                reply.text,
                                color = palette.text,
                                fontSize = 17.sp,
                                lineHeight = 24.sp,
                                modifier = Modifier.padding(top = 7.dp)
                            )
                        } else {
                            Text(reply.title, color = palette.text, fontSize = 16.sp,
                                modifier = Modifier.padding(top = 7.dp))
                        }
                        if (reply.previewFileId > 0 && paths[reply.previewFileId] != null) {
                            AsyncImage(
                                model = paths[reply.previewFileId],
                                contentDescription = reply.title,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.padding(top = 10.dp)
                                    .widthIn(max = 640.dp).heightIn(max = 230.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopPostDetails(
    vm: AppViewModel,
    post: PostItem,
    chat: ChatItem,
    palette: TvPalette
) {
    val paths by vm.td.filePaths.collectAsState()
    val detailImageId = if (post.kind == PostKind.PHOTO && post.mediaFileId > 0) post.mediaFileId else post.previewFileId
    LaunchedEffect(detailImageId) { vm.td.requestPreview(detailImageId) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 70.dp, vertical = 35.dp),
        verticalArrangement = Arrangement.spacedBy(17.dp)
    ) {
        FocusPanel("‹  Назад", palette, Modifier.width(190.dp)) { vm.back() }
        Text(chat.title, color = palette.muted, fontSize = 17.sp)
        if (post.text.isNotBlank()) {
            Text(post.text, color = palette.text, fontSize = 27.sp, lineHeight = 38.sp)
        } else {
            Text(post.title, color = palette.text, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        }
        if (detailImageId > 0 && paths[detailImageId] != null) {
            AsyncImage(
                model = paths[detailImageId],
                contentDescription = post.title,
                contentScale = ContentScale.Fit,
                modifier = Modifier.widthIn(max = 1100.dp).fillMaxWidth()
                    .heightIn(max = 550.dp).clip(RoundedCornerShape(8.dp))
            )
        }
        Text(desktopDate(post.date), color = palette.muted, fontSize = 14.sp)
        if (post.kind == PostKind.VIDEO) {
            FocusPanel("▶  Смотреть видео", palette, Modifier.width(260.dp)) { vm.play(post, chat) }
        }
    }
}

@Composable
private fun DesktopSettings(vm: AppViewModel, palette: TvPalette) {
    val current by vm.theme.collectAsState()
    val autoPlay by vm.autoPlayVideos.collectAsState()
    val lowMemory by vm.lowMemoryPlayback.collectAsState()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 55.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        FocusPanel("‹  Назад", palette, Modifier.width(180.dp)) { vm.back() }
        Text("Настройки", color = palette.text, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        Text("Оформление", color = palette.muted, fontSize = 18.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(ThemeChoice.DARK, ThemeChoice.LIGHT, ThemeChoice.AMOLED).forEach { choice ->
                FocusPanel(
                    when (choice) {
                        ThemeChoice.DARK -> "Тёмная"
                        ThemeChoice.LIGHT -> "Светлая"
                        ThemeChoice.AMOLED -> "AMOLED"
                    },
                    palette,
                    Modifier.width(160.dp),
                    selected = current == choice
                ) { vm.setTheme(choice) }
            }
        }
        Text("Воспроизведение", color = palette.muted, fontSize = 18.sp)
        SettingToggle("Автозапуск видео", "Открывать видео сразу с воспроизведением", autoPlay, palette) {
            vm.setAutoPlayVideos(it)
        }
        SettingToggle("Экономный буфер", "Меньше памяти для буферизации видео", lowMemory, palette) {
            vm.setLowMemoryPlayback(it)
        }
        Text("Аккаунт и хранилище", color = palette.muted, fontSize = 18.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FocusPanel("Профиль", palette, Modifier.width(155.dp), onClick = { vm.openProfile() })
            FocusPanel("Загрузки", palette, Modifier.width(155.dp), onClick = { vm.openDownloads() })
            FocusPanel("Выйти из аккаунта", palette, Modifier.width(220.dp), onClick = { vm.logout() })
        }
        Text("TelegramTV 0.3.2 · Android TV", color = palette.muted, fontSize = 13.sp)
    }
}

@Composable
private fun SettingToggle(
    title: String,
    description: String,
    checked: Boolean,
    palette: TvPalette,
    onChange: (Boolean) -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(10.dp))
            .background(if (focused) palette.cardFocused else palette.card)
            .border(if (focused) 2.dp else 1.dp, if (focused) palette.accent else palette.border.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .focusable().clickable { onChange(!checked) }
            .padding(horizontal = 17.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(description, color = palette.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 3.dp))
        }
        Text(if (checked) "ВКЛ" else "ВЫКЛ", color = if (checked) palette.accent else palette.muted,
            fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun VoiceSearchButton(palette: TvPalette, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier.size(42.dp).onFocusChanged { focused = it.isFocused }
            .clip(CircleShape)
            .background(if (focused) palette.cardFocused else palette.card)
            .border(if (focused) 2.dp else 1.dp, if (focused) palette.accent else palette.border.copy(alpha = 0.55f), CircleShape)
            .focusable().clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.foundation.Canvas(Modifier.size(21.dp)) {
            val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = size.width * 0.09f)
            val color = palette.text
            drawRoundRect(
                color = color,
                topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.36f, size.height * 0.06f),
                size = androidx.compose.ui.geometry.Size(size.width * 0.28f, size.height * 0.53f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.width * 0.14f)
            )
            drawArc(
                color = color,
                startAngle = 0f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.20f, size.height * 0.25f),
                size = androidx.compose.ui.geometry.Size(size.width * 0.60f, size.height * 0.58f),
                style = stroke
            )
            drawLine(
                color,
                androidx.compose.ui.geometry.Offset(size.width * 0.50f, size.height * 0.82f),
                androidx.compose.ui.geometry.Offset(size.width * 0.50f, size.height * 0.98f),
                stroke.width
            )
            drawLine(
                color,
                androidx.compose.ui.geometry.Offset(size.width * 0.34f, size.height * 0.98f),
                androidx.compose.ui.geometry.Offset(size.width * 0.66f, size.height * 0.98f),
                stroke.width
            )
        }
    }
}

@Composable
private fun DesktopSearchField(
    value: String,
    hint: String,
    palette: TvPalette,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val phrase = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!phrase.isNullOrBlank()) onValueChange(phrase)
    }

    Row(
        modifier.height(53.dp).clip(RoundedCornerShape(9.dp))
            .background(palette.card)
            .border(1.dp, palette.border.copy(alpha = 0.55f), RoundedCornerShape(9.dp))
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("⌕", color = palette.muted, fontSize = 24.sp)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = palette.text, fontSize = 17.sp),
            modifier = Modifier.weight(1f).padding(horizontal = 9.dp),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) Text(hint, color = palette.muted, fontSize = 16.sp)
                    inner()
                }
            }
        )
        VoiceSearchButton(palette) {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_PROMPT, hint)
            }
            runCatching { launcher.launch(intent) }
        }
    }
}

@Composable
fun FocusPanel(
    label: String,
    palette: TvPalette,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val highlighted = focused || selected
    val scale by animateFloatAsState(if (focused) 1.035f else 1f, label = "desktop-focus")
    Box(
        modifier.graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(9.dp))
            .background(
                when {
                    focused -> palette.cardFocused
                    selected -> palette.accent.copy(alpha = 0.16f)
                    else -> palette.card
                }
            )
            .border(
                if (focused) 2.dp else 1.dp,
                if (focused) palette.accent else if (selected) palette.accent.copy(alpha = 0.68f) else palette.border.copy(alpha = 0.35f),
                RoundedCornerShape(9.dp)
            )
            .focusable().clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (highlighted) palette.text else palette.muted,
            fontSize = 14.sp,
            fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DesktopInitials(
    name: String,
    palette: TvPalette,
    modifier: Modifier = Modifier,
    fontSize: androidx.compose.ui.unit.TextUnit = 22.sp
) {
    val colors = listOf(
        Color(0xFF167FCB), Color(0xFF6A5ACD), Color(0xFF008C83), Color(0xFFB05A88),
        Color(0xFF9A6A22), Color(0xFF386A9A), Color(0xFF657D35), Color(0xFF8A5860)
    )
    val initials = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        .take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("").ifBlank { "T" }
    val color = colors[Math.floorMod(name.hashCode(), colors.size)]
    Box(modifier.background(color), contentAlignment = Alignment.Center) {
        Text(initials, color = Color.White, fontSize = fontSize, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

private fun desktopTime(timestamp: Int): String = runCatching {
    SimpleDateFormat("HH:mm", Locale("ru")).format(Date(timestamp * 1000L))
}.getOrDefault("")

private fun desktopDate(timestamp: Int): String = runCatching {
    SimpleDateFormat("dd MMM yyyy · HH:mm", Locale("ru")).format(Date(timestamp * 1000L))
}.getOrDefault("")

private fun desktopDuration(seconds: Int): String {
    val total = seconds.coerceAtLeast(0)
    val hours = total / 3600
    val minutes = total % 3600 / 60
    val secs = total % 60
    return if (hours > 0) String.format(Locale.US, "%d:%02d:%02d", hours, minutes, secs)
    else String.format(Locale.US, "%d:%02d", minutes, secs)
}

private fun desktopSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> String.format(Locale.US, "%.1f ГБ", bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024 -> String.format(Locale.US, "%.0f МБ", bytes / (1024.0 * 1024))
    else -> String.format(Locale.US, "%.0f КБ", bytes / 1024.0)
}
