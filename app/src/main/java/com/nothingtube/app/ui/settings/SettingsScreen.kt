package com.nothingtube.app.ui.settings

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.nothingtube.app.data.AppSettings
import com.nothingtube.app.data.AppUpdater
import com.nothingtube.app.data.AutoDownloadChannelsManager
import com.nothingtube.app.data.ContentFilterManager
import com.nothingtube.app.data.CrashBugTracker
import com.nothingtube.app.data.DisplayRefreshManager
import com.nothingtube.app.data.NetworkClient
import com.nothingtube.app.data.NothingDpiProxy
import com.nothingtube.app.data.NothingHaptics
import com.nothingtube.app.data.SavedGoogleAccount
import com.nothingtube.app.data.SponsorBlockApi
import com.nothingtube.app.data.UiStyleExtras
import com.nothingtube.app.data.UiStyleManager
import com.nothingtube.app.data.UsageStatsManager
import com.nothingtube.app.data.WatchHistoryManager
import com.nothingtube.app.data.YouTubeAuthManager
import com.nothingtube.app.data.YouTubeRepository
import com.nothingtube.app.ui.components.AvatarShapePreview
import com.nothingtube.app.ui.components.CrashTrackerDialog
import com.nothingtube.app.ui.components.FullColorPalettePicker
import com.nothingtube.app.ui.components.LiveAppearancePreviewCard
import com.nothingtube.app.ui.components.NothingImageLoader
import com.nothingtube.app.ui.components.SnowSettingsPreviewCard
import com.nothingtube.app.ui.components.bounceClickable
import com.nothingtube.app.ui.components.rememberLiquidGlassAccentColor
import com.nothingtube.app.ui.components.saveDownscaledWallpaper
import com.nothingtube.app.ui.player.AntiSpoilerSettingsDialog
import com.nothingtube.app.ui.player.DeviceCodecTestDialog
import com.nothingtube.app.ui.theme.NothingColors
import com.nothingtube.app.ui.theme.tvClickable
import com.nothingtube.app.ui.theme.tvFocusOutline
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

private data class SettingsSearchEntry(
    val title: String,
    val subtitle: String,
    val keywords: String,
    val icon: ImageVector,
    val target: String
)

private fun formatQualityShort(height: Int): String = when {
    height <= 0 -> "Авто"
    height >= 2160 -> "4K"
    height >= 1440 -> "2K"
    else -> "${height}p"
}

private val LocalSettingsHasMiniPlayer = androidx.compose.runtime.compositionLocalOf { false }

@Composable
fun SettingsScreen(
    appVersion: String,
    isLoggedIn: Boolean,
    hasMiniPlayer: Boolean = false,
    onBack: (() -> Unit)? = null,
    onOpenLogin: () -> Unit,
    onLogout: () -> Unit,
    onAddAccount: () -> Unit = onOpenLogin,
    onSwitchAccount: (String?) -> Unit = {},
    onRemoveAccount: (String) -> Unit = {},
    onRegionChanged: () -> Unit = {},
    onOpenUiCustomizer: () -> Unit,
    onOpenSponsorBlock: () -> Unit,
    onOpenDpiDialog: () -> Unit,
    onOpenGestureZones: () -> Unit,
    onOpenPlayerOverlayCustomizer: () -> Unit,
    onOpenBackupDialog: () -> Unit,
    onMiniPlayerDisabled: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isTvSettings = remember { com.nothingtube.app.ui.theme.isTvModeActive(context) }
    val uiPreset by UiStyleManager.uiPreset.collectAsState()
    val isYtMode = isTvSettings || com.nothingtube.app.data.UiStyleManager.isYtLayout(uiPreset)
    val liteMode by AppSettings.liteModeEnabled.collectAsState()
    val liveAccent = rememberLiquidGlassAccentColor()
    val isLight = NothingColors.isLightTheme
    val primaryFg = if (isYtMode) (if (isLight) Color(0xFF0F0F0F) else Color(0xFFF5F5F7)) else NothingColors.TextPrimary
    val secondaryFg = if (isYtMode) (if (isLight) Color(0xFF606060) else Color(0xFF9A9AA4)) else NothingColors.TextSecondary
    val switchAccent = remember(liveAccent, isYtMode) {
        if (isYtMode) Color(0xFF3EA6FF) else liveAccent
    }
    val sectionAccent = when {
        isYtMode -> secondaryFg
        !isLight && switchAccent.luminance() < 0.16f -> Color(0xFFC5CAD6)
        isLight && switchAccent.luminance() > 0.85f -> Color(0xFF1A1D24)
        else -> switchAccent
    }
    val monoIconTint = if (isLight) Color(0xFF3E4350) else Color(0xFFC6CBD6)

    val savedAccounts by YouTubeAuthManager.accounts.collectAsState()
    val activeAccount by YouTubeAuthManager.activeAccount.collectAsState()

    var page by remember { mutableStateOf("main") }
    var appearanceTab by remember { mutableStateOf("style") }
    var playerTab by remember { mutableStateOf("gestures") }
    val mainHubListState = rememberLazyListState()
    val subPageListStates = remember { mutableMapOf<String, LazyListState>() }
    fun listStateForSubPage(key: String): LazyListState = subPageListStates.getOrPut(key) { LazyListState() }
    var searchQuery by remember { mutableStateOf("") }
    var searchActive by remember { mutableStateOf(false) }
    var previewMode by remember { mutableStateOf("feed") }
    var previewExpanded by remember { mutableStateOf(true) }
    var statusNote by remember { mutableStateOf<String?>(null) }
    var showAccountsDialog by remember { mutableStateOf(false) }
    var showTvPairDialog by remember { mutableStateOf(false) }
    var showAntiSpoilerDialog by remember { mutableStateOf(false) }
    var showCodecTestDialog by remember { mutableStateOf(false) }
    var showCrashTracker by remember { mutableStateOf(false) }
    var showDevConsole by remember { mutableStateOf(false) }
    var showBadgeShop by remember { mutableStateOf(false) }
    var cacheMb by remember { mutableStateOf(0.0) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        cacheMb = withContext(Dispatchers.IO) {
            NothingImageLoader.getDiskCacheSizeBytes(context) / (1024.0 * 1024.0)
        }
    }
    var activeRadioDialog by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = activeRadioDialog != null || showAccountsDialog || page != "main" || searchQuery.isNotEmpty() || searchActive) {
        NothingHaptics.tick()
        when {
            activeRadioDialog != null -> activeRadioDialog = null
            showAccountsDialog -> showAccountsDialog = false
            page == "subtitles" || page == "a11y" -> { page = "player"; statusNote = null }
            page == "timemanagement" -> { page = "account"; statusNote = null }
            page == "licenses" -> { page = "about"; statusNote = null }
            page != "main" -> { page = "main"; statusNote = null }
            searchQuery.isNotEmpty() -> searchQuery = ""
            else -> searchActive = false
        }
    }

    val pickTakeoutFile = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val imported = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?.let { WatchHistoryManager.importGoogleTakeout(it) } ?: 0
                } catch (_: Throwable) {
                    -1
                }
            }
            statusNote = when {
                imported > 0 -> {
                    NothingHaptics.confirm()
                    "Импортировано подписок из Google Takeout: $imported"
                }
                imported == 0 -> "В файле не найдено подписок (выбери subscriptions.csv или .json)"
                else -> "Не удалось прочитать выбранный файл"
            }
        }
    }

    val pickWallpaper = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) { saveDownscaledWallpaper(context, uri) }
            if (saved != null) {
                AppSettings.setWallpaperPath(saved.absolutePath)
                if (UiStyleManager.uiPreset.value == "youtube") UiStyleManager.setUiPreset("nothing")
                previewMode = "feed"
                NothingHaptics.confirm()
                statusNote = "Обои установлены"
            } else {
                statusNote = "Не удалось открыть изображение"
            }
        }
    }

    val pickCustomFont = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = withContext(Dispatchers.IO) { UiStyleExtras.importCustomFontFromUri(context, uri) }
            res.onSuccess { name ->
                NothingHaptics.confirm()
                statusNote = "Шрифт «$name» применён"
                com.nothingtube.app.ui.components.GlassToastManager.show("Шрифт «$name» установлен")
            }.onFailure { err ->
                val msg = err.message ?: "Не удалось загрузить шрифт"
                statusNote = msg
                com.nothingtube.app.ui.components.GlassToastManager.show(msg, isError = true)
            }
        }
    }

    if (showAntiSpoilerDialog) AntiSpoilerSettingsDialog(onDismiss = { showAntiSpoilerDialog = false })
    if (showCodecTestDialog) DeviceCodecTestDialog(onDismiss = { showCodecTestDialog = false })
    if (showCrashTracker) CrashTrackerDialog(onDismiss = { showCrashTracker = false })
    if (showDevConsole) com.nothingtube.app.ui.components.DevConsoleDialog(appVersion = appVersion, onDismiss = { showDevConsole = false })
    if (showBadgeShop) com.nothingtube.app.ui.components.BadgeShopDialog(onDismiss = { showBadgeShop = false })

    if (showTvPairDialog) {
        var tvCodeInput by remember { mutableStateOf("") }
        var tvPairBusy by remember { mutableStateOf(false) }
        var tvPairResult by remember { mutableStateOf<String?>(null) }
        var tvPairOk by remember { mutableStateOf(false) }
        Dialog(onDismissRequest = { if (!tvPairBusy) showTvPairDialog = false }) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = if (isLight) Color.White else Color(0xFF171922),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(20.dp)) {
                    Text("Войти на телевизоре", color = primaryFg, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(
                        text = "Откройте DETUBE+ TV на телевизоре и введите 8-символьный код с экрана (передача защищена E2EE).",
                        color = secondaryFg,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                    androidx.compose.material3.OutlinedTextField(
                        value = tvCodeInput,
                        onValueChange = { raw ->
                            tvCodeInput = com.nothingtube.app.data.TvAccountPairingManager.normalizeCode(raw).take(8)
                            tvPairResult = null
                        },
                        placeholder = { Text("Например: K7M9P4X2", color = secondaryFg, fontSize = 14.sp) },
                        singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Ascii,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Done
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!tvPairResult.isNullOrBlank()) {
                        Text(
                            text = tvPairResult.orEmpty(),
                            color = if (tvPairOk) Color(0xFF30D158) else NothingColors.Red,
                            fontSize = 12.5.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(if (isLight) Color(0xFFECEEF3) else Color(0xFF242733))
                                .clickable(enabled = !tvPairBusy) { showTvPairDialog = false }
                                .padding(vertical = 11.dp)
                        ) {
                            Text("Закрыть", color = primaryFg, fontWeight = FontWeight.Medium, fontSize = 13.5.sp)
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1.4f)
                                .clip(CircleShape)
                                .background(if (tvCodeInput.length == 8 && !tvPairBusy) NothingColors.Red else Color(0xFF3A3D4A))
                                .clickable(enabled = tvCodeInput.length == 8 && !tvPairBusy) {
                                    tvPairBusy = true
                                    tvPairResult = "Передача аккаунта..."
                                    scope.launch {
                                        val res = com.nothingtube.app.data.TvAccountPairingManager.sendActiveAccountToTv(context, tvCodeInput)
                                        tvPairOk = res.isSuccess
                                        tvPairResult = res.getOrElse { it.message ?: "Ошибка" }
                                        if (res.isSuccess) {
                                            NothingHaptics.confirm()
                                            tvCodeInput = ""
                                        }
                                        tvPairBusy = false
                                    }
                                }
                                .padding(vertical = 11.dp)
                        ) {
                            Text(if (tvPairBusy) "Отправка..." else "Подтвердить", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                        }
                    }
                }
            }
        }
    }
    if (showAccountsDialog) {
        YouTubeAccountsModalDialog(
            accounts = savedAccounts,
            activeAccountId = activeAccount?.id,
            isLight = isLight,
            onSelect = {
                showAccountsDialog = false
                onSwitchAccount(it)
            },
            onAdd = {
                showAccountsDialog = false
                onAddAccount()
            },
            onRemove = onRemoveAccount,
            onDismiss = { showAccountsDialog = false }
        )
    }

    when (activeRadioDialog) {
        "feed_preview" -> {
            val enabled by AppSettings.feedLivePreviewEnabled.collectAsState()
            val wifiOnly by AppSettings.feedPreviewWifiOnly.collectAsState()
            val cur = when {
                !enabled -> "off"
                wifiOnly -> "wifi"
                else -> "always"
            }
            YouTubeChoiceDialog(
                title = "Воспроизведение в фидах",
                options = listOf("always" to "Всегда включено", "wifi" to "Только по Wi-Fi", "off" to "Откл."),
                selectedId = cur,
                isLight = isLight,
                onSelect = {
                    when (it) {
                        "off" -> AppSettings.setFeedLivePreviewEnabled(false)
                        "wifi" -> { AppSettings.setFeedLivePreviewEnabled(true); AppSettings.setFeedPreviewWifiOnly(true) }
                        else -> { AppSettings.setFeedLivePreviewEnabled(true); AppSettings.setFeedPreviewWifiOnly(false) }
                    }
                    activeRadioDialog = null
                },
                onDismiss = { activeRadioDialog = null }
            )
        }
        "region" -> {
            val cur by AppSettings.contentRegion.collectAsState()
            YouTubeChoiceDialog(
                title = "Местоположение",
                options = listOf("RU" to "Россия", "KZ" to "Казахстан", "US" to "США", "DE" to "Германия", "GB" to "Великобритания", "JP" to "Япония"),
                selectedId = cur,
                isLight = isLight,
                onSelect = {
                    AppSettings.setContentRegion(it)
                    onRegionChanged()
                    activeRadioDialog = null
                },
                onDismiss = { activeRadioDialog = null }
            )
        }
        "dtap" -> {
            val dtapOn by AppSettings.doubleTapSeekEnabled.collectAsState()
            val dtapSec by AppSettings.doubleTapSeekSec.collectAsState()
            val cur = if (!dtapOn) "0" else dtapSec.toString()
            YouTubeChoiceDialog(
                title = "Перемотка двойным нажатием",
                options = listOf("0" to "Выкл", "5" to "5 секунд", "10" to "10 секунд", "15" to "15 секунд", "20" to "20 секунд", "30" to "30 секунд"),
                selectedId = cur,
                isLight = isLight,
                onSelect = {
                    val v = it.toIntOrNull() ?: 10
                    if (v <= 0) AppSettings.setDoubleTapSeekEnabled(false)
                    else { AppSettings.setDoubleTapSeekEnabled(true); AppSettings.setDoubleTapSeekSec(v) }
                    activeRadioDialog = null
                },
                onDismiss = { activeRadioDialog = null }
            )
        }
        "sub_size" -> {
            val cur by AppSettings.subtitleSizeSp.collectAsState()
            YouTubeChoiceDialog(
                title = "Размер субтитров",
                options = listOf("12" to "Очень мелкий", "16" to "Мелкий", "20" to "Средний", "24" to "Крупный", "28" to "Очень крупный"),
                selectedId = cur.toString(),
                isLight = isLight,
                onSelect = { AppSettings.setSubtitleSizeSp(it.toIntOrNull() ?: 16); activeRadioDialog = null },
                onDismiss = { activeRadioDialog = null }
            )
        }
        "sub_align" -> {
            val cur by AppSettings.subtitleAlign.collectAsState()
            YouTubeChoiceDialog(
                title = "Позиция субтитров",
                options = listOf("left" to "Слева", "center" to "По центру", "right" to "Справа"),
                selectedId = cur,
                isLight = isLight,
                onSelect = { AppSettings.setSubtitleAlign(it); activeRadioDialog = null },
                onDismiss = { activeRadioDialog = null }
            )
        }
        "a11y_hide" -> {
            val cur by AppSettings.a11yHideDelaySec.collectAsState()
            YouTubeChoiceDialog(
                title = "Скрывать элементы управления",
                options = listOf("0" to "Никогда", "3" to "Через 3 секунды", "5" to "Через 5 секунд", "10" to "Через 10 секунд", "30" to "Через 30 секунд"),
                selectedId = cur.toString(),
                isLight = isLight,
                onSelect = { AppSettings.setA11yHideDelaySec(it.toIntOrNull() ?: 0); activeRadioDialog = null },
                onDismiss = { activeRadioDialog = null }
            )
        }
        "break_min" -> {
            val cur by AppSettings.breakReminderMinutes.collectAsState()
            YouTubeChoiceDialog(
                title = "Напоминать делать перерывы",
                options = listOf("0" to "Отключено", "15" to "Каждые 15 минут", "30" to "Каждые 30 минут", "60" to "Каждый час", "90" to "Каждые 1.5 часа"),
                selectedId = cur.toString(),
                isLight = isLight,
                onSelect = { AppSettings.setBreakReminderMinutes(it.toIntOrNull() ?: 0); activeRadioDialog = null },
                onDismiss = { activeRadioDialog = null }
            )
        }
        "bedtime_hour" -> {
            val cur by AppSettings.bedtimeHour.collectAsState()
            YouTubeChoiceDialog(
                title = "Время сна",
                options = listOf("21" to "21:00", "22" to "22:00", "23" to "23:00", "0" to "00:00", "1" to "01:00"),
                selectedId = cur.toString(),
                isLight = isLight,
                onSelect = {
                    AppSettings.setBedtimeHour(it.toIntOrNull() ?: 23)
                    AppSettings.setBedtimeReminderEnabled(true)
                    activeRadioDialog = null
                },
                onDismiss = { activeRadioDialog = null }
            )
        }
        "shorts_limit" -> {
            val cur by AppSettings.shortsDailyLimitMinutes.collectAsState()
            YouTubeChoiceDialog(
                title = "Ограничение для Shorts",
                options = listOf("0" to "Отключено", "15" to "15 минут", "30" to "30 минут", "45" to "45 минут", "60" to "1 час"),
                selectedId = cur.toString(),
                isLight = isLight,
                onSelect = { AppSettings.setShortsDailyLimitMinutes(it.toIntOrNull() ?: 0); activeRadioDialog = null },
                onDismiss = { activeRadioDialog = null }
            )
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalSettingsHasMiniPlayer provides hasMiniPlayer) {
    AnimatedContent(
        targetState = page,
        transitionSpec = {
            if (liteMode) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                val glide = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
                val forward = initialState == "main" || (initialState == "player" && (targetState == "subtitles" || targetState == "a11y")) || (initialState == "account" && targetState == "timemanagement") || (initialState == "about" && (targetState == "licenses" || targetState == "support"))
                if (forward) {
                    (slideInHorizontally(tween(200, easing = glide)) { it / 6 } + fadeIn(tween(140)))
                        .togetherWith(slideOutHorizontally(tween(140, easing = glide)) { -it / 12 } + fadeOut(tween(100)))
                } else {
                    (slideInHorizontally(tween(200, easing = glide)) { -it / 6 } + fadeIn(tween(140)))
                        .togetherWith(slideOutHorizontally(tween(140, easing = glide)) { it / 12 } + fadeOut(tween(100)))
                }
            }
        },
        label = "cleanSettingsNav",
        modifier = Modifier.fillMaxSize()
    ) { currentPage ->
        when (currentPage) {
            "main" -> MainSettingsHub(
                listState = mainHubListState,
                appVersion = appVersion,
                isYtMode = isYtMode,
                uiPreset = uiPreset,
                isLoggedIn = isLoggedIn,
                activeAccount = activeAccount,
                savedAccountsCount = savedAccounts.size,
                searchActive = searchActive,
                searchQuery = searchQuery,
                onToggleSearch = {
                    searchActive = !searchActive
                    if (!searchActive) searchQuery = ""
                },
                onSearchChange = { searchQuery = it.replace('\r', ' ').replace('\n', ' ').take(120) },
                sectionAccent = sectionAccent,
                monoIconTint = monoIconTint,
                primaryFg = primaryFg,
                secondaryFg = secondaryFg,
                isLight = isLight,
                onBack = onBack,
                onOpenPage = { page = it; statusNote = null },
                onOpenAccounts = { showAccountsDialog = true },
                onOpenDpi = onOpenDpiDialog,
                onOpenSponsorBlock = onOpenSponsorBlock,
                onOpenAntiSpoiler = { showAntiSpoilerDialog = true },
                onOpenUiCustomizer = onOpenUiCustomizer,
                onOpenPlayerCustomizer = onOpenPlayerOverlayCustomizer,
                onOpenGestureZones = onOpenGestureZones,
                onOpenBackup = onOpenBackupDialog,
                onOpenCodecs = { showCodecTestDialog = true },
                onOpenBugs = { showCrashTracker = true },
                onUpdateClick = {
                    val st = AppUpdater.state.value
                    if (st.availableRelease != null) AppUpdater.openUpdateDialog()
                    else AppUpdater.checkForUpdates(context, manual = true)
                },
                onOpenDevConsole = { showDevConsole = true },
                onOpenBadgeShop = { showBadgeShop = true }
            )

            "appearance" -> {
                val customFeed by UiStyleManager.customFeedStyle.collectAsState()
                val customNav by UiStyleManager.customNavStyle.collectAsState()
                val customDots by UiStyleManager.customDotGrid.collectAsState()
                val customGlow by UiStyleManager.customTopGlow.collectAsState()
                val themeMode by AppSettings.themeMode.collectAsState()
                val tvModeOverride by AppSettings.tvModeOverride.collectAsState()
                val accentId by AppSettings.accentColor.collectAsState()
                val customArgb by AppSettings.customAccentArgb.collectAsState()
                val wallpaperPath by AppSettings.wallpaperPath.collectAsState()
                val wallpaperDim by AppSettings.wallpaperDim.collectAsState()
                val ambEnabled by AppSettings.ambilightEnabled.collectAsState()
                val ambIntensity by AppSettings.ambilightIntensity.collectAsState()
                val ambLive by AppSettings.ambilightLiveMode.collectAsState()
                val ambMode by AppSettings.ambilightMode.collectAsState()
                val ambReach by AppSettings.ambilightReach.collectAsState()
                val ambBlur by AppSettings.ambilightBlur.collectAsState()
                val navBarStylePref by AppSettings.navBarStyle.collectAsState()
                val miniStyle by AppSettings.miniPlayerStyle.collectAsState()
                val compactCards by AppSettings.compactFeedCards.collectAsState()
                val newYearMode by AppSettings.newYearModeEnabled.collectAsState()
                val snowIntensity by AppSettings.snowIntensity.collectAsState()
                val snowSpeed by AppSettings.snowSpeed.collectAsState()
                val snowOverContent by AppSettings.snowOverContent.collectAsState()
                val dynColors by UiStyleExtras.dynamicColorsEnabled.collectAsState()
                val appFont by UiStyleExtras.appFontStyle.collectAsState()
                val avatarShape by UiStyleExtras.avatarShape.collectAsState()
                val avatarSpin by UiStyleExtras.avatarSpinEnabled.collectAsState()
                val activeArgb = if (accentId == "custom") customArgb else AppSettings.accentColorArgb(accentId)
                val hasWall = wallpaperPath.isNotBlank() && File(wallpaperPath).exists()

                SettingsSubPage(title = if (isTvSettings) "Оформление ТВ" else "Внешний вид", listState = listStateForSubPage("appearance_$appearanceTab"), isYtMode = isYtMode, primaryFg = primaryFg, isLight = isLight, onBack = { page = "main" }) {
                    if (!isYtMode && !isTvSettings) {
                        item(key = "appearance_tabs") {
                            SmoothSegmentedControl(
                                options = listOf("style" to "Стиль", "colors" to "Цвета", "fx" to "Эффекты", "cards" to "Карточки"),
                                selectedId = appearanceTab,
                                onSelect = { appearanceTab = it }
                            )
                        }
                    }
                    if (isYtMode || isTvSettings || appearanceTab == "style") {
                    item {
                        GroupLabel(if (isTvSettings) "Режим экрана" else "Стиль и тема", sectionAccent, isYtMode)
                        AdaptiveGroupContainer(isYtMode, isLight) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(14.dp)) {
                                StyleAndNavLivePreview(
                                    uiPreset = uiPreset,
                                    themeMode = themeMode,
                                    navStyle = if (navBarStylePref == "glass") "glass" else "liquid",
                                    tvMode = tvModeOverride,
                                    isLight = isLight,
                                    accent = switchAccent
                                )
                                if (!isTvSettings) {
                                    Text("Режим интерфейса", color = secondaryFg, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                    SmoothSegmentedControl(
                                        options = listOf("detube" to "DETUBE+", "youtube" to "YouTube", "nothing" to "NothingTube", "custom" to "Свой"),
                                        selectedId = uiPreset,
                                        onSelect = { UiStyleManager.setUiPreset(it) }
                                    )
                                    Text("Тема", color = secondaryFg, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                    SmoothSegmentedControl(
                                        options = listOf("system" to "Авто", "dark" to "Тёмная", "light" to "Светлая"),
                                        selectedId = themeMode,
                                        onSelect = { AppSettings.setThemeMode(it) }
                                    )
                                    if (!isYtMode) {
                                        Text("Нижнее меню", color = secondaryFg, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                        SmoothSegmentedControl(
                                            options = listOf("liquid" to "Обычное", "glass" to "Стеклянное"),
                                            selectedId = if (navBarStylePref == "glass") "glass" else "liquid",
                                            onSelect = {
                                                AppSettings.setNavBarStyle(it)
                                                if (uiPreset == "custom" && customNav != "liquid") {
                                                    UiStyleManager.setCustomNavStyle("liquid")
                                                }
                                            }
                                        )
                                    }
                                }
                                if (!com.nothingtube.app.BuildConfig.IS_TV_BUILD) {
                                    Text("Режим ТВ (пульт D-Pad)", color = secondaryFg, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                    SmoothSegmentedControl(
                                        options = listOf("auto" to "Авто", "on" to "Вкл", "off" to "Выкл"),
                                        selectedId = tvModeOverride,
                                        onSelect = { AppSettings.setTvModeOverride(it) }
                                    )
                                }
                            }
                            if (!isTvSettings) {
                                AdaptiveDivider(isYtMode, isLight, indented = false)
                                AdaptiveNavRow(Icons.Rounded.Tune, monoIconTint, "Панели и вкладки", "Порядок вкладок и позиция нижней панели", isYtMode = isYtMode, primaryFg = primaryFg, secondaryFg = secondaryFg, isLight = isLight, onClick = onOpenUiCustomizer)
                            }
                        }
                    }
                    item {
                        val uiScaleDpi by AppSettings.uiScaleDpi.collectAsState()
                        val sysDpi = remember(context) { context.resources.displayMetrics.densityDpi }
                        val sliderVal = if (uiScaleDpi > 0) uiScaleDpi.toFloat() else sysDpi.coerceIn(180, 600).toFloat()
                        GroupLabel("Масштаб экрана (DPI)", sectionAccent, isYtMode)
                        AdaptiveGroupContainer(isYtMode, isLight) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 14.dp)) {
                                DpiScaleLivePreview(uiScaleDpi, sysDpi, isLight, primaryFg, secondaryFg)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = if (uiScaleDpi <= 0) "Системный ($sysDpi DPI)" else "$uiScaleDpi DPI",
                                            color = primaryFg,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp
                                        )
                                        Text(
                                            text = "Выше DPI — крупнее интерфейс (удобно для планшетов и экранов авто)",
                                            color = secondaryFg,
                                            fontSize = 11.5.sp,
                                            lineHeight = 15.sp
                                        )
                                    }
                                    if (uiScaleDpi > 0) {
                                        Box(
                                            modifier = Modifier
                                                .tvFocusOutline(shape = CircleShape, scaleOnFocus = 1.05f, borderWidth = 1.8.dp)
                                                .clip(CircleShape)
                                                .background(if (isLight) Color(0xFFE9E9E6) else Color(0xFF28292E))
                                                .clickable {
                                                    NothingHaptics.tick()
                                                    AppSettings.setUiScaleDpi(0)
                                                }
                                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text("Сброс", color = primaryFg, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                        }
                                    }
                                }
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    items(listOf(0 to "Авто", 220 to "220", 280 to "280", 360 to "360", 420 to "420", 480 to "480", 540 to "540")) { (dpi, lbl) ->
                                        AdaptiveChip(lbl, uiScaleDpi == dpi, switchAccent, isLight, isYtMode) {
                                            AppSettings.setUiScaleDpi(dpi)
                                        }
                                    }
                                }
                                Column(modifier = Modifier.padding(horizontal = 14.dp)) {
                                    Slider(
                                        value = sliderVal.coerceIn(180f, 600f),
                                        onValueChange = { raw ->
                                            val snapped = ((raw / 10f).roundToInt() * 10).coerceIn(180, 600)
                                            AppSettings.setUiScaleDpi(snapped)
                                        },
                                        valueRange = 180f..600f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = Color.White,
                                            activeTrackColor = switchAccent,
                                            inactiveTrackColor = if (isLight) Color(0xFFE0E0E8) else Color(0xFF2C2C34)
                                        )
                                    )
                                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Text("Мельче (180)", color = secondaryFg, fontSize = 11.sp)
                                        Text("Крупнее (600)", color = secondaryFg, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                    if (!isTvSettings) {
                        item {
                            GroupLabel("Значок приложения", sectionAccent, isYtMode)
                            AdaptiveGroupContainer(isYtMode, isLight) {
                                AppIconPickerRow(
                                    isLight = isLight,
                                    primaryFg = primaryFg,
                                    secondaryFg = secondaryFg,
                                    accent = sectionAccent,
                                    onIconChanged = { label -> com.nothingtube.app.ui.components.GlassToastManager.show("Значок «$label» применён") }
                                )
                            }
                        }
                    }
                    }
                    if (isYtMode || isTvSettings || appearanceTab == "colors") {
                    if (!isTvSettings && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                        item {
                            AdaptiveGroupContainer(isYtMode, isLight) {
                                AdaptiveSwitchRow(
                                    title = "Цвета из обоев (Material You)",
                                    subtitle = "Палитра акцента подстраивается под обои системы",
                                    checked = dynColors,
                                    primaryFg = primaryFg,
                                    secondaryFg = secondaryFg,
                                    accent = switchAccent,
                                    onCheckedChange = { UiStyleExtras.setDynamicColorsEnabled(context, it) }
                                )
                            }
                        }
                    }
                    item {
                        val customFontPath by UiStyleExtras.customFontPath.collectAsState()
                        val customFontName by UiStyleExtras.customFontName.collectAsState()
                        val hasCustomFont = customFontPath.isNotBlank() && File(customFontPath).exists()
                        GroupLabel("Шрифт и аватарки", sectionAccent, isYtMode)
                        AdaptiveGroupContainer(isYtMode, isLight) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                                Text("Шрифт интерфейса", color = primaryFg, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                FontLivePreviewCard(appFont, customFontName, isLight, primaryFg, secondaryFg, switchAccent)
                                val fontOpts = buildList {
                                    add("default" to "Стандарт")
                                    add("serif" to "Засечки")
                                    add("mono" to "Моно")
                                    if (hasCustomFont) add("custom" to "Свой")
                                }
                                SmoothSegmentedControl(
                                    options = fontOpts,
                                    selectedId = appFont,
                                    onSelect = { UiStyleExtras.setAppFontStyle(context, it) }
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(CircleShape)
                                            .background(NothingColors.ButtonBg)
                                            .bounceClickable(scaleDown = 0.96f) {
                                                pickCustomFont.launch(arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "application/octet-stream", "*/*"))
                                            }
                                            .padding(vertical = 10.dp, horizontal = 12.dp)
                                    ) {
                                        Text(
                                            text = if (hasCustomFont) "Загрузить другой шрифт (.ttf/.otf)" else "Загрузить свой шрифт (.ttf/.otf)",
                                            color = NothingColors.ButtonFg,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (hasCustomFont) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(if (isLight) Color(0xFFEEEEF2) else Color(0xFF26262E))
                                                .bounceClickable(scaleDown = 0.92f) {
                                                    UiStyleExtras.clearCustomFont(context)
                                                    statusNote = "Пользовательский шрифт удалён"
                                                }
                                        ) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Удалить шрифт", tint = Color(0xFFFF453A), modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                                Text("Форма аватарок", color = primaryFg, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    listOf("circle" to "Круг", "squircle" to "Квадрат", "cookie" to "Печенька", "wave" to "Волны").forEach { (id, lbl) ->
                                        val sel = avatarShape == id
                                        val boxBg = if (sel) (if (isLight) Color(0xFF141518) else Color.White) else if (isLight) Color(0xFFE9E9E6) else Color(0xFF25262A)
                                        val figCol = if (sel) (if (isLight) Color.White else Color(0xFF121316)) else if (isLight) Color(0xFF7A7D85) else Color(0xFF9B9EA6)
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(boxBg)
                                                .clickable {
                                                    NothingHaptics.tick()
                                                    UiStyleExtras.setAvatarShape(context, id)
                                                }
                                                .padding(vertical = 10.dp, horizontal = 4.dp)
                                        ) {
                                            AvatarShapePreview(shapeId = id, color = figCol, modifier = Modifier.size(32.dp))
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(lbl, color = if (sel) figCol else secondaryFg, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                            if (avatarShape != "circle") {
                                AdaptiveDivider(isYtMode, isLight, indented = false)
                                AdaptiveSwitchRow("Вращение фигурки", "Контур аватарки медленно вращается", avatarSpin, primaryFg, secondaryFg, switchAccent) { UiStyleExtras.setAvatarSpinEnabled(context, it) }
                            }
                        }
                    }
                    }
                    if (!isYtMode && appearanceTab == "cards") {
                        item {
                            ExpressiveAppearancePreviewCard(
                                previewMode = previewMode,
                                onChangeMode = { previewMode = it },
                                expanded = previewExpanded,
                                onToggleExpanded = { previewExpanded = !previewExpanded },
                                isLight = isLight,
                                feedStyle = customFeed,
                                compactCards = compactCards,
                                navStyle = if (customNav == "liquid" && navBarStylePref == "glass") "glass" else customNav,
                                showDotGrid = customDots,
                                avatarShape = avatarShape,
                                ambEnabled = ambEnabled,
                                ambIntensity = ambIntensity,
                                accentColor = liveAccent
                            )
                        }
                        item {
                            GroupLabel("Карточки и нижняя панель", sectionAccent, isYtMode)
                            AdaptiveGroupContainer(isYtMode, isLight) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("Карточки в ленте", color = primaryFg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                        Text("Скруглённые плитки или обложки от края до края", color = secondaryFg, fontSize = 11.5.sp)
                                    }
                                    SmoothSegmentedControl(
                                        options = listOf("cards" to "Плитки", "youtube" to "Во всю ширину"),
                                        selectedId = customFeed,
                                        onSelect = {
                                            UiStyleManager.setCustomFeedStyle(it)
                                            if (uiPreset != "custom") UiStyleManager.setUiPreset("custom")
                                        }
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("Стиль нижней панели", color = primaryFg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                        Text("Выбери обычную панель или стеклянную Liquid Glass", color = secondaryFg, fontSize = 11.5.sp)
                                    }
                                    SmoothSegmentedControl(
                                        options = listOf("liquid" to "Обычное", "glass" to "Стекло", "dock" to "Док", "compact" to "Компакт"),
                                        selectedId = if (customNav == "liquid" && navBarStylePref == "glass") "glass" else customNav,
                                        onSelect = {
                                            if (it == "glass") {
                                                AppSettings.setNavBarStyle("glass")
                                                UiStyleManager.setCustomNavStyle("liquid")
                                            } else {
                                                AppSettings.setNavBarStyle(it)
                                                UiStyleManager.setCustomNavStyle(it)
                                                if (it != "liquid" && uiPreset != "custom") UiStyleManager.setUiPreset("custom")
                                            }
                                        }
                                    )
                                }
                                AdaptiveDivider(isYtMode, isLight, indented = false)
                                AdaptiveSwitchRow("Компактные карточки ленты", "Горизонтальный список — больше видео на одном экране", compactCards, primaryFg, secondaryFg, switchAccent) { AppSettings.setCompactFeedCards(it) }
                                AdaptiveDivider(isYtMode, isLight, indented = false)
                                AdaptiveSwitchRow("Точечная сетка на фоне", "Текстура мелких точек в стиле Nothing OS", customDots, primaryFg, secondaryFg, switchAccent) {
                                    UiStyleManager.setCustomDotGrid(it)
                                    if (uiPreset != "custom") UiStyleManager.setUiPreset("custom")
                                }
                            }
                        }
                        if (uiPreset == "custom") {
                            item {
                                val cardRadius by UiStyleManager.customCardRadius.collectAsState()
                                val thumbRadius by UiStyleManager.customThumbRadius.collectAsState()
                                val cardAlpha by UiStyleManager.customCardAlpha.collectAsState()
                                val fontScale by UiStyleManager.customFontScale.collectAsState()
                                val avatarSize by UiStyleManager.customAvatarSize.collectAsState()
                                val showAvatar by UiStyleManager.customShowAvatar.collectAsState()
                                val showDuration by UiStyleManager.customShowDuration.collectAsState()
                                val showMeta by UiStyleManager.customShowMeta.collectAsState()
                                val showProgress by UiStyleManager.customShowProgress.collectAsState()
                                val showMenu by UiStyleManager.customShowMenuBtn.collectAsState()
                                GroupLabel("Конструктор режима «Свой»", sectionAccent, isYtMode)
                                AdaptiveGroupContainer(isYtMode, isLight) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(14.dp)) {
                                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                            Text("Скругление карточек", color = secondaryFg, fontSize = 12.5.sp)
                                            Text("${cardRadius}dp", color = primaryFg, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                        }
                                        Slider(value = cardRadius.toFloat(), onValueChange = { UiStyleManager.setCustomCardRadius(it.roundToInt()) }, valueRange = 0f..28f, colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = switchAccent, inactiveTrackColor = if (isLight) Color(0xFFE0E0E8) else Color(0xFF2C2C34)))
                                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                            Text("Скругление обложки", color = secondaryFg, fontSize = 12.5.sp)
                                            Text("${thumbRadius}dp", color = primaryFg, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                        }
                                        Slider(value = thumbRadius.toFloat(), onValueChange = { UiStyleManager.setCustomThumbRadius(it.roundToInt()) }, valueRange = 0f..24f, colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = switchAccent, inactiveTrackColor = if (isLight) Color(0xFFE0E0E8) else Color(0xFF2C2C34)))
                                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                            Text("Прозрачность карточек", color = secondaryFg, fontSize = 12.5.sp)
                                            Text("${(cardAlpha * 100f).roundToInt()}%", color = primaryFg, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                        }
                                        Slider(value = cardAlpha, onValueChange = { UiStyleManager.setCustomCardAlpha(it) }, valueRange = 0.25f..1.0f, colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = switchAccent, inactiveTrackColor = if (isLight) Color(0xFFE0E0E8) else Color(0xFF2C2C34)))
                                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                            Text("Масштаб шрифтов", color = secondaryFg, fontSize = 12.5.sp)
                                            Text("${(fontScale * 100f).roundToInt()}%", color = primaryFg, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                        }
                                        Slider(value = fontScale, onValueChange = { UiStyleManager.setCustomFontScale(it) }, valueRange = 0.80f..1.30f, colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = switchAccent, inactiveTrackColor = if (isLight) Color(0xFFE0E0E8) else Color(0xFF2C2C34)))
                                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                            Text("Размер аватара канала", color = secondaryFg, fontSize = 12.5.sp)
                                            Text("${avatarSize}dp", color = primaryFg, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                        }
                                        Slider(value = avatarSize.toFloat(), onValueChange = { UiStyleManager.setCustomAvatarSize(it.roundToInt()) }, valueRange = 24f..48f, colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = switchAccent, inactiveTrackColor = if (isLight) Color(0xFFE0E0E8) else Color(0xFF2C2C34)))
                                    }
                                    AdaptiveDivider(isYtMode, isLight, indented = false)
                                    AdaptiveSwitchRow("Показывать аватар канала", null, showAvatar, primaryFg, secondaryFg, switchAccent) { UiStyleManager.setCustomShowAvatar(it) }
                                    AdaptiveDivider(isYtMode, isLight, indented = false)
                                    AdaptiveSwitchRow("Показывать длительность", null, showDuration, primaryFg, secondaryFg, switchAccent) { UiStyleManager.setCustomShowDuration(it) }
                                    AdaptiveDivider(isYtMode, isLight, indented = false)
                                    AdaptiveSwitchRow("Показывать просмотры и дату", null, showMeta, primaryFg, secondaryFg, switchAccent) { UiStyleManager.setCustomShowMeta(it) }
                                    AdaptiveDivider(isYtMode, isLight, indented = false)
                                    AdaptiveSwitchRow("Показывать полосу прогресса", null, showProgress, primaryFg, secondaryFg, switchAccent) { UiStyleManager.setCustomShowProgress(it) }
                                    AdaptiveDivider(isYtMode, isLight, indented = false)
                                    AdaptiveSwitchRow("Показывать кнопку меню (⋮)", null, showMenu, primaryFg, secondaryFg, switchAccent) { UiStyleManager.setCustomShowMenuBtn(it) }
                                    AdaptiveDivider(isYtMode, isLight, indented = false)
                                    AdaptiveActionRow("Сбросить режим «Свой»", "Вернуть стандартные размеры и скругления", "Сброс", primaryFg, secondaryFg, isLight) {
                                        UiStyleManager.resetCustomStyle()
                                        NothingHaptics.confirm()
                                        statusNote = "Параметры режима «Свой» сброшены"
                                    }
                                }
                            }
                        }
                    }
                    if (!isYtMode && appearanceTab == "colors") {
                        item {
                            val accentBtnsOn by AppSettings.accentButtonsEnabled.collectAsState()
                            AdaptiveGroupContainer(isYtMode, isLight) {
                                ColorsAndIconsLivePreview(isLight, primaryFg, secondaryFg)
                                AdaptiveDivider(isYtMode, isLight, indented = false)
                                AdaptiveSwitchRow(
                                    title = "Красить кнопки и панель акцентом",
                                    subtitle = "Переключатели, активная вкладка и главные клавиши примут выбранный цвет",
                                    checked = accentBtnsOn,
                                    primaryFg = primaryFg,
                                    secondaryFg = secondaryFg,
                                    accent = switchAccent,
                                    onCheckedChange = { AppSettings.setAccentButtonsEnabled(it) }
                                )
                            }
                        }
                        item {
                            GroupLabel("Акцентный цвет", sectionAccent, isYtMode)
                            AdaptiveGroupContainer(isYtMode, isLight) {
                                Box(modifier = Modifier.padding(14.dp)) {
                                    FullColorPalettePicker(
                                        selectedAccentId = accentId,
                                        currentArgb = activeArgb,
                                        liveColor = liveAccent,
                                        onPickCustomArgb = { AppSettings.setCustomAccentArgb(it) },
                                        onSelectPreset = { AppSettings.setAccentColor(it) }
                                    )
                                }
                            }
                        }
                        item {
                            val customTextOn by AppSettings.customTextColorEnabled.collectAsState()
                            val customTextArgb by AppSettings.customTextArgb.collectAsState()
                            GroupLabel("Цвет текста", sectionAccent, isYtMode)
                            AdaptiveGroupContainer(isYtMode, isLight) {
                                AdaptiveSwitchRow("Свой цвет текста", "Красит заголовки и подписи в интерфейсе", customTextOn, primaryFg, secondaryFg, switchAccent) { AppSettings.setCustomTextColorEnabled(it) }
                                AnimatedVisibility(visible = customTextOn, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                                    Column {
                                        AdaptiveDivider(isYtMode, isLight, indented = false)
                                        Box(modifier = Modifier.padding(14.dp)) {
                                            FullColorPalettePicker(
                                                selectedAccentId = "custom",
                                                currentArgb = customTextArgb,
                                                liveColor = Color(customTextArgb),
                                                onPickCustomArgb = { AppSettings.setCustomTextArgb(it) },
                                                onSelectPreset = {},
                                                showPresets = false
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (!isYtMode && appearanceTab == "fx") {
                        item {
                            GroupLabel("Обои и эффекты", sectionAccent, isYtMode)
                            AdaptiveGroupContainer(isYtMode, isLight) {
                                WallpaperDimLivePreview(wallpaperPath, wallpaperDim, isLight, switchAccent)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(CircleShape)
                                            .background(if (isLight) Color(0xFF141518) else Color.White)
                                            .bounceClickable(scaleDown = 0.96f) { pickWallpaper.launch("image/*") }
                                            .padding(vertical = 11.dp)
                                    ) {
                                        Text(
                                            text = if (hasWall) "Сменить обои" else "Выбрать обои из галереи",
                                            color = if (isLight) Color.White else Color(0xFF121316),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp
                                        )
                                    }
                                    if (hasWall) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(42.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (isLight) Color(0xFFEEEEF2) else Color(0xFF26262E))
                                                .bounceClickable(scaleDown = 0.92f) {
                                                    try { File(wallpaperPath).delete() } catch (_: Throwable) {}
                                                    AppSettings.setWallpaperPath("")
                                                    statusNote = "Обои удалены"
                                                }
                                        ) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Удалить", tint = Color(0xFFFF453A), modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                                if (hasWall) {
                                    Column(modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp)) {
                                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                            Text("Затемнение обоев", color = secondaryFg, fontSize = 12.5.sp)
                                            Text("${(wallpaperDim * 100f).roundToInt()}%", color = primaryFg, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                        }
                                        Slider(value = wallpaperDim, onValueChange = { AppSettings.setWallpaperDim(it) }, valueRange = 0.25f..0.92f, colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = switchAccent, inactiveTrackColor = if (isLight) Color(0xFFE0E0E8) else Color(0xFF2C2C34)))
                                    }
                                }
                                AdaptiveDivider(isYtMode, isLight, indented = false)
                                AdaptiveSwitchRow("Амбиент-свет (Ambilight)", "Кадр видео плавно уходит за края плеера без шва и рамки", ambEnabled, primaryFg, secondaryFg, switchAccent) {
                                    previewMode = "player"
                                    AppSettings.setAmbilightEnabled(it)
                                }
                                AmbientVideoLivePreviewCard(ambEnabled, ambMode, ambIntensity, ambReach, ambBlur, isLight)
                                AnimatedVisibility(visible = ambEnabled, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                                    Column {
                                        AdaptiveDivider(isYtMode, isLight, indented = false)
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                            Text("Режим амбиента", color = secondaryFg, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                            SmoothSegmentedControl(
                                                options = listOf("video" to "Видео продолжается", "glow" to "Просто свечение"),
                                                selectedId = ambMode,
                                                onSelect = { AppSettings.setAmbilightMode(it) }
                                            )
                                        }
                                        AdaptiveDivider(isYtMode, isLight, indented = false)
                                        AdaptiveSwitchRow("Живые кадры в реальном времени", "Подсветка плавно повторяет движение в видео", ambLive, primaryFg, secondaryFg, switchAccent) { AppSettings.setAmbilightLiveMode(it) }
                                        Column(modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp)) {
                                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                                Text("Яркость", color = secondaryFg, fontSize = 12.5.sp)
                                                Text("${(ambIntensity * 100f).roundToInt()}%", color = primaryFg, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                            }
                                            Slider(value = ambIntensity, onValueChange = { AppSettings.setAmbilightIntensity(it) }, valueRange = 0.15f..1.0f, colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = switchAccent, inactiveTrackColor = if (isLight) Color(0xFFE0E0E8) else Color(0xFF2C2C34)))
                                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                                Text("Как далеко тянется", color = secondaryFg, fontSize = 12.5.sp)
                                                Text("${(ambReach * 100f).roundToInt()}%", color = primaryFg, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                            }
                                            Slider(value = ambReach, onValueChange = { AppSettings.setAmbilightReach(it) }, valueRange = 0.25f..1.0f, colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = switchAccent, inactiveTrackColor = if (isLight) Color(0xFFE0E0E8) else Color(0xFF2C2C34)))
                                            if (ambMode == "video") {
                                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                                    Text("Размытие", color = secondaryFg, fontSize = 12.5.sp)
                                                    Text("${ambBlur}dp", color = primaryFg, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                                }
                                                Slider(value = ambBlur.toFloat(), onValueChange = { AppSettings.setAmbilightBlur(it.roundToInt()) }, valueRange = 10f..64f, colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = switchAccent, inactiveTrackColor = if (isLight) Color(0xFFE0E0E8) else Color(0xFF2C2C34)))
                                            }
                                        }
                                    }
                                }
                                AdaptiveDivider(isYtMode, isLight, indented = false)
                                AdaptiveSwitchRow("Новогодний снег", "Снегопад и сугробы", newYearMode, primaryFg, secondaryFg, switchAccent) { AppSettings.setNewYearModeEnabled(it) }
                                AnimatedVisibility(visible = newYearMode, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                                    Column {
                                        Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                            SnowSettingsPreviewCard(snowIntensity, snowSpeed, snowOverContent, liteMode, switchAccent)
                                        }
                                        AdaptiveSwitchRow("Не перекрывать видео", "Снег остаётся только на фоне", !snowOverContent, primaryFg, secondaryFg, switchAccent) { AppSettings.setSnowOverContent(!it) }
                                        Column(modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp)) {
                                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                                Text("Интенсивность", color = secondaryFg, fontSize = 12.5.sp)
                                                Text("${(snowIntensity * 100f).roundToInt()}%", color = primaryFg, fontSize = 12.5.sp)
                                            }
                                            Slider(value = snowIntensity, onValueChange = { AppSettings.setSnowIntensity(it) }, valueRange = 0.2f..1.5f, colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = switchAccent, inactiveTrackColor = if (isLight) Color(0xFFE0E0E8) else Color(0xFF2C2C34)))
                                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                                Text("Скорость", color = secondaryFg, fontSize = 12.5.sp)
                                                Text(String.format(Locale.US, "%.1fx", snowSpeed), color = primaryFg, fontSize = 12.5.sp)
                                            }
                                            Slider(value = snowSpeed, onValueChange = { AppSettings.setSnowSpeed(it) }, valueRange = 0.35f..2.0f, colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = switchAccent, inactiveTrackColor = if (isLight) Color(0xFFE0E0E8) else Color(0xFF2C2C34)))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (!statusNote.isNullOrBlank()) {
                        item { Text(statusNote ?: "", color = Color(0xFF30D158), fontSize = 12.5.sp, modifier = Modifier.padding(horizontal = 16.dp)) }
                    }
                }
            }

            "player" -> {
                val swipeOn by AppSettings.swipeGesturesEnabled.collectAsState()
                val dtapOn by AppSettings.doubleTapSeekEnabled.collectAsState()
                val dtapSec by AppSettings.doubleTapSeekSec.collectAsState()
                val holdOn by AppSettings.holdSpeedEnabled.collectAsState()
                val pinchOn by AppSettings.pinchZoomEnabled.collectAsState()
                val autoplayNext by AppSettings.autoplayNextEnabled.collectAsState()
                val zoomFill by AppSettings.defaultZoomFill.collectAsState()
                val pipOn by AppSettings.pipEnabled.collectAsState()
                val bgPlay by AppSettings.backgroundPlaybackEnabled.collectAsState()
                val screenOff by AppSettings.screenOffPlaybackEnabled.collectAsState()
                val miniOn by AppSettings.miniPlayerEnabled.collectAsState()
                val miniStyle by AppSettings.miniPlayerStyle.collectAsState()
                val nightAudio by AppSettings.nightAudioEnabled.collectAsState()
                val statsDef by AppSettings.statsForNerdsDefault.collectAsState()

                SettingsSubPage(title = if (isTvSettings) "Плеер" else "Плеер и жесты", listState = listStateForSubPage("player_$playerTab"), isYtMode = isYtMode, primaryFg = primaryFg, isLight = isLight, onBack = { page = "main" }) {
                    if (!isTvSettings && !isYtMode) {
                        item(key = "player_tabs") {
                            SmoothSegmentedControl(
                                options = listOf("gestures" to "Жесты и HUD", "playback" to "Фон, звук и титры"),
                                selectedId = playerTab,
                                onSelect = { playerTab = it }
                            )
                        }
                    }
                    if (!isTvSettings && (isYtMode || playerTab == "gestures")) {
                        item {
                            GroupLabel("Жесты управления", sectionAccent, isYtMode)
                            AdaptiveGroupContainer(isYtMode, isLight) {
                                AdaptiveSwitchRow(
                                    title = "Свайпы яркости и громкости",
                                    subtitle = "Регулировка яркости и звука свайпами в полном экране",
                                    checked = swipeOn,
                                    primaryFg = primaryFg,
                                    secondaryFg = secondaryFg,
                                    accent = switchAccent,
                                    onCheckedChange = { AppSettings.setSwipeGesturesEnabled(it) }
                                )
                                if (swipeOn) {
                                    AdaptiveDivider(isYtMode, isLight, indented = false)
                                    AdaptiveNavRow(Icons.Rounded.Tune, monoIconTint, "Зоны и размер меню жестов", "Ширина зон яркости/звука и масштаб индикатора", isYtMode = isYtMode, primaryFg = primaryFg, secondaryFg = secondaryFg, isLight = isLight, onClick = onOpenGestureZones)
                                }
                                AdaptiveDivider(isYtMode, isLight, indented = false)
                                YtValueRow("Двойной тап (перемотка)", if (!dtapOn) "Выкл" else "$dtapSec сек", primaryFg, secondaryFg) { activeRadioDialog = "dtap" }
                                AdaptiveDivider(isYtMode, isLight, indented = false)
                                AdaptiveSwitchRow("Ускорение при удержании", "Зажать палец на видео для быстрой перемотки", holdOn, primaryFg, secondaryFg, switchAccent) { AppSettings.setHoldSpeedEnabled(it) }
                                AdaptiveDivider(isYtMode, isLight, indented = false)
                                AdaptiveSwitchRow("Растянуть щипком (2 пальца)", "Масштабирование видео в полном экране", pinchOn, primaryFg, secondaryFg, switchAccent) { AppSettings.setPinchZoomEnabled(it) }
                                AdaptiveDivider(isYtMode, isLight, indented = false)
                                AdaptiveNavRow(Icons.Rounded.VideoLibrary, monoIconTint, "Кнопки плеера (HUD)", "Скрыть лишние кнопки, поменять размер и шаг", isYtMode = isYtMode, primaryFg = primaryFg, secondaryFg = secondaryFg, isLight = isLight, onClick = onOpenPlayerOverlayCustomizer)
                            }
                        }
                    }
                    if (isTvSettings || isYtMode || playerTab == "playback") {
                    item {
                        GroupLabel(if (isTvSettings) "Воспроизведение" else "Воспроизведение и фон", sectionAccent, isYtMode)
                        AdaptiveGroupContainer(isYtMode, isLight) {
                            AdaptiveSwitchRow("Следующее видео", "Автоматический запуск следующего ролика", autoplayNext, primaryFg, secondaryFg, switchAccent) { AppSettings.setAutoplayNextEnabled(it) }
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            AdaptiveSwitchRow("Растянуть на весь экран", "Заполнять экран без чёрных полос", zoomFill, primaryFg, secondaryFg, switchAccent) { AppSettings.setDefaultZoomFill(it) }
                            if (!isTvSettings) {
                                AdaptiveDivider(isYtMode, isLight, indented = false)
                                AdaptiveSwitchRow("Картинка в картинке (PiP)", "Плавающее окно при сворачивании приложения", pipOn, primaryFg, secondaryFg, switchAccent) { AppSettings.setPipEnabled(it) }
                                AdaptiveDivider(isYtMode, isLight, indented = false)
                                AdaptiveSwitchRow("Фоновый звук", "Продолжать воспроизведение при сворачивании", bgPlay, primaryFg, secondaryFg, switchAccent) { AppSettings.setBackgroundPlaybackEnabled(it) }
                                AdaptiveDivider(isYtMode, isLight, indented = false)
                                AdaptiveSwitchRow("При выключенном экране", "Не ставить паузу при блокировке телефона", screenOff, primaryFg, secondaryFg, switchAccent) { AppSettings.setScreenOffPlaybackEnabled(it) }
                            }
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            AdaptiveSwitchRow("Ночной режим звука", "Сглаживает резкие крики и перепады громкости", nightAudio, primaryFg, secondaryFg, switchAccent) { AppSettings.setNightAudioEnabled(it) }
                            if (!isTvSettings) {
                                AdaptiveDivider(isYtMode, isLight, indented = false)
                                AdaptiveSwitchRow("Мини-плеер внутри приложения", "Сворачивать видео при возврате в ленту", miniOn, primaryFg, secondaryFg, switchAccent) {
                                    AppSettings.setMiniPlayerEnabled(it)
                                    if (!it) onMiniPlayerDisabled()
                                }
                                if (miniOn && !isYtMode) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                                        SmoothSegmentedControl(
                                            options = listOf("docked" to "Полоса снизу", "floating" to "Плавающее окно"),
                                            selectedId = miniStyle,
                                            onSelect = { AppSettings.setMiniPlayerStyle(it) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item {
                        GroupLabel("Субтитры и прочее", sectionAccent, isYtMode)
                        AdaptiveGroupContainer(isYtMode, isLight) {
                            AdaptiveNavRow(Icons.Rounded.ClosedCaption, monoIconTint, "Субтитры", "Размер, позиция и авто-включение", isYtMode = isYtMode, primaryFg = primaryFg, secondaryFg = secondaryFg, isLight = isLight) { page = "subtitles" }
                            if (!isTvSettings) {
                                AdaptiveDivider(isYtMode, isLight)
                                AdaptiveNavRow(Icons.Rounded.Headphones, monoIconTint, "Спец. возможности и вибрация", "Задержка скрытия HUD и тактильный отклик", isYtMode = isYtMode, primaryFg = primaryFg, secondaryFg = secondaryFg, isLight = isLight) { page = "a11y" }
                            }
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            AdaptiveSwitchRow("Статистика для сисадминов", "Показывать кодек, буфер и битрейт поверх видео", statsDef, primaryFg, secondaryFg, switchAccent) { AppSettings.setStatsForNerdsDefault(it) }
                        }
                    }
                    }
                }
            }

            "quality" -> {
                val wifiQ by AppSettings.wifiQualityHeight.collectAsState()
                val mobileQ by AppSettings.mobileQualityHeight.collectAsState()
                val highAudio by AppSettings.highAudioQuality.collectAsState()
                val aiMode by AppSettings.aiEnhanceMode.collectAsState()
                val aiStrength by AppSettings.aiEnhanceStrength.collectAsState()
                val dlWifiOnly by AppSettings.downloadWifiOnly.collectAsState()
                val prevWifiOnly by AppSettings.feedPreviewWifiOnly.collectAsState()
                val targetFps by AppSettings.targetFps.collectAsState()
                val availFps by DisplayRefreshManager.availableTargets.collectAsState()
                val lowerMobQ = mobileQ in 1..480
                val dataSaverActive = lowerMobQ && dlWifiOnly && prevWifiOnly

                SettingsSubPage(title = "Качество и скорость", listState = listStateForSubPage("quality"), isYtMode = isYtMode, primaryFg = primaryFg, isLight = isLight, onBack = { page = "main" }) {
                    item {
                        GroupLabel("Разрешение видео и аудио", sectionAccent, isYtMode)
                        AdaptiveGroupContainer(isYtMode, isLight) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 14.dp)) {
                                QualityResolutionLivePreview(wifiQ, mobileQ, isLight, switchAccent)
                                Text(if (isTvSettings) "Качество видео" else "По Wi-Fi", color = secondaryFg, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 14.dp))
                                LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    items(listOf(0 to "Авто", 2160 to "4K", 1440 to "2K", 1080 to "1080p", 720 to "720p", 480 to "480p")) { (h, lbl) ->
                                        AdaptiveChip(lbl, wifiQ == h, switchAccent, isLight, isYtMode) { AppSettings.setWifiQualityHeight(h) }
                                    }
                                }
                                if (!isTvSettings) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text("По мобильной сети (4G/5G)", color = secondaryFg, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 14.dp))
                                    LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        items(listOf(0 to "Авто", 1080 to "1080p", 720 to "720p", 480 to "480p", 360 to "360p")) { (h, lbl) ->
                                            AdaptiveChip(lbl, mobileQ == h, switchAccent, isLight, isYtMode) { AppSettings.setMobileQualityHeight(h) }
                                        }
                                    }
                                }
                            }
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            AdaptiveSwitchRow("Максимальное качество аудио", "Выбирать аудиодорожку с самым высоким битрейтом", highAudio, primaryFg, secondaryFg, switchAccent) { AppSettings.setHighAudioQuality(it) }
                        }
                    }
                    item {
                        GroupLabel("Улучшение картинки (GPU)", sectionAccent, isYtMode)
                        AdaptiveGroupContainer(isYtMode, isLight) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                                GpuEnhanceLivePreview(aiMode, aiStrength, isLight)
                                SmoothSegmentedControl(
                                    options = listOf("off" to "Оригинал", "auto" to "Кино", "sharp" to "Чёткость", "vivid" to "Яркий"),
                                    selectedId = aiMode,
                                    onSelect = { AppSettings.setAiEnhanceMode(it) }
                                )
                                if (aiMode != "off") {
                                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Text("Интенсивность", color = secondaryFg, fontSize = 12.5.sp)
                                        Text("${(aiStrength * 100f).roundToInt()}%", color = primaryFg, fontSize = 12.5.sp)
                                    }
                                    Slider(value = aiStrength, onValueChange = { AppSettings.setAiEnhanceStrength(it) }, valueRange = 0.2f..1.0f, colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = switchAccent, inactiveTrackColor = if (isLight) Color(0xFFE0E0E8) else Color(0xFF2C2C34)))
                                }
                            }
                        }
                    }
                    item {
                        GroupLabel(if (isTvSettings) "Производительность" else "Экономия трафика и производительность", sectionAccent, isYtMode)
                        AdaptiveGroupContainer(isYtMode, isLight) {
                            if (!isTvSettings) {
                                AdaptiveSwitchRow(
                                    title = "Режим экономии трафика",
                                    subtitle = "480p на мобильной сети, загрузки и превью только по Wi-Fi",
                                    checked = dataSaverActive,
                                    primaryFg = primaryFg,
                                    secondaryFg = secondaryFg,
                                    accent = switchAccent,
                                    onCheckedChange = { on ->
                                        AppSettings.setMobileQualityHeight(if (on) 480 else 0)
                                        AppSettings.setDownloadWifiOnly(on)
                                        AppSettings.setFeedPreviewWifiOnly(on)
                                        if (on) AppSettings.setHighAudioQuality(false)
                                    }
                                )
                                AdaptiveDivider(isYtMode, isLight, indented = false)
                                AdaptiveSwitchRow("Загружать только по Wi-Fi", null, dlWifiOnly, primaryFg, secondaryFg, switchAccent) { AppSettings.setDownloadWifiOnly(it) }
                                AdaptiveDivider(isYtMode, isLight, indented = false)
                            }
                            AdaptiveSwitchRow("Лёгкий режим (Lite)", "Меньше RAM и тяжёлых анимаций", liteMode, primaryFg, secondaryFg, switchAccent) { AppSettings.applyPerformancePreset(it) }
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 14.dp)) {
                                Text("Частота кадров экрана", color = secondaryFg, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 14.dp))
                                FpsSmoothnessLivePreview(targetFps, isLight, switchAccent)
                                LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    items(availFps) { hz ->
                                        AdaptiveChip(AppSettings.fpsLabel(hz), targetFps == hz, switchAccent, isLight, isYtMode) { AppSettings.setTargetFps(hz) }
                                    }
                                }
                            }
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            AdaptiveNavRow(Icons.Rounded.Speed, monoIconTint, "Тест кодеков устройства", "AV1, VP9, H.264, HDR", isYtMode = isYtMode, primaryFg = primaryFg, secondaryFg = secondaryFg, isLight = isLight) { showCodecTestDialog = true }
                        }
                    }
                }
            }

            "feed" -> {
                val autoSkip by AppSettings.autoSkipAds.collectAsState()
                val sbEnabled by AppSettings.sbEnabled.collectAsState()
                val sbCats by AppSettings.sbCategories.collectAsState()
                val spoilerOn by ContentFilterManager.enabled.collectAsState()
                val spoilerWords by ContentFilterManager.blockedWords.collectAsState()
                val spoilerChannels by ContentFilterManager.blockedChannels.collectAsState()
                val antiClickbait by AppSettings.antiClickbaitEnabled.collectAsState()
                val hideViews by UiStyleExtras.hideFeedViews.collectAsState()
                val hideLive by UiStyleExtras.hideLiveStreams.collectAsState()
                val hideOld by UiStyleExtras.hideOldVideos.collectAsState()
                val restricted by AppSettings.restrictedModeEnabled.collectAsState()
                val feedPrev by AppSettings.feedLivePreviewEnabled.collectAsState()
                val feedPrevWifi by AppSettings.feedPreviewWifiOnly.collectAsState()
                val feedLbl = when {
                    !feedPrev -> "Откл."
                    feedPrevWifi -> "Только по Wi-Fi"
                    else -> "Всегда"
                }

                SettingsSubPage(title = "Лента и реклама", listState = listStateForSubPage("feed"), isYtMode = isYtMode, primaryFg = primaryFg, isLight = isLight, onBack = { page = "main" }) {
                    item {
                        GroupLabel("Блокировка рекламы", sectionAccent, isYtMode)
                        AdaptiveGroupContainer(isYtMode, isLight) {
                            AdaptiveSwitchRow("Автопропуск рекламы", "Вырезает встроенную рекламу и спонсоров", autoSkip, primaryFg, secondaryFg, switchAccent) { AppSettings.setAutoSkipAds(it) }
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            AdaptiveNavRow(Icons.Rounded.Block, monoIconTint, "Категории SponsorBlock", "Спонсоры, интро, аутро, самореклама", if (sbEnabled) "${sbCats.size} акт." else "Выкл", isYtMode = isYtMode, primaryFg = primaryFg, secondaryFg = secondaryFg, isLight = isLight, onClick = onOpenSponsorBlock)
                        }
                    }
                    item {
                        GroupLabel("Фильтры ленты", sectionAccent, isYtMode)
                        AdaptiveGroupContainer(isYtMode, isLight) {
                            AdaptiveSwitchRow("Скрывать прямые эфиры", "Убирает трансляции из главной ленты", hideLive, primaryFg, secondaryFg, switchAccent) { UiStyleExtras.setHideLiveStreams(context, it) }
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            AdaptiveSwitchRow("Скрывать видео старше года", "Фильтрует старые ролики в ленте", hideOld, primaryFg, secondaryFg, switchAccent) { UiStyleExtras.setHideOldVideos(context, it) }
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            AdaptiveSwitchRow("Скрыть количество просмотров", "Прячет число просмотров в карточках", hideViews, primaryFg, secondaryFg, switchAccent) { UiStyleExtras.setHideFeedViews(context, it) }
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            AdaptiveSwitchRow("Анти-кликбейт (DeArrow)", "Спокойные заголовки и реальные кадры", antiClickbait, primaryFg, secondaryFg, switchAccent) { AppSettings.setAntiClickbaitEnabled(it) }
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            AdaptiveNavRow(Icons.Rounded.Block, monoIconTint, "Анти-спойлер", "Стоп-слова и чёрный список каналов", if (!spoilerOn) "Выкл" else "${spoilerWords.size} / ${spoilerChannels.size}", isYtMode = isYtMode, primaryFg = primaryFg, secondaryFg = secondaryFg, isLight = isLight) { showAntiSpoilerDialog = true }
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            YtValueRow("Воспроизведение в фидах", feedLbl, primaryFg, secondaryFg) { activeRadioDialog = "feed_preview" }
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            AdaptiveSwitchRow("Безопасный режим", "Фильтр возрастных ограничений для рекомендаций и прямых потоков", restricted, primaryFg, secondaryFg, switchAccent) {
                                AppSettings.setRestrictedModeEnabled(it)
                                onRegionChanged()
                            }
                        }
                    }
                }
            }

            "network" -> {
                val dpiMode by AppSettings.dpiBypassMode.collectAsState()
                val vpnActive by NothingDpiProxy.isVpnActive.collectAsState()
                val region by AppSettings.contentRegion.collectAsState()
                val autoYtRu by AppSettings.autoYtRuDub.collectAsState()
                val allowVot by AppSettings.allowYandexVotFallback.collectAsState()
                val askLinks by AppSettings.askBeforeOpeningLinks.collectAsState()
                val dpiLabel = if (vpnActive) "Через VPN" else AppSettings.dpiModeLabel(dpiMode)

                SettingsSubPage(title = "Сеть и озвучка", listState = listStateForSubPage("network"), isYtMode = isYtMode, primaryFg = primaryFg, isLight = isLight, onBack = { page = "main" }) {
                    item {
                        GroupLabel("Обход блокировок", sectionAccent, isYtMode)
                        AdaptiveGroupContainer(isYtMode, isLight) {
                            AdaptiveNavRow(Icons.Rounded.Public, monoIconTint, "Автопилот DPI", "Встроенный ByeDPI без VPN для Wi-Fi и 4G/5G", dpiLabel, valueTint = if (vpnActive || dpiMode != "off") Color(0xFF30D158) else secondaryFg, isYtMode = isYtMode, primaryFg = primaryFg, secondaryFg = secondaryFg, isLight = isLight, onClick = onOpenDpiDialog)
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            YtValueRow("Местоположение (регион)", AppSettings.contentRegionLabel(region), primaryFg, secondaryFg) { activeRadioDialog = "region" }
                        }
                    }
                    item {
                        val appLang by AppSettings.appLanguage.collectAsState()
                        val autoTrOn by AppSettings.autoTranslateContent.collectAsState()
                        GroupLabel("Язык и автоперевод", sectionAccent, isYtMode)
                        AdaptiveGroupContainer(isYtMode, isLight) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                                Text("Язык перевода и интерфейса", color = secondaryFg, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                SmoothSegmentedControl(
                                    options = listOf("ru" to "Русский", "en" to "English"),
                                    selectedId = appLang,
                                    onSelect = {
                                        AppSettings.setAppLanguage(it)
                                        onRegionChanged()
                                    }
                                )
                            }
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            AdaptiveSwitchRow(
                                title = "Автоперевод контента",
                                subtitle = if (appLang == "en") "Automatically translate titles, descriptions and comments to English" else "Автоматически переводить заголовки, описания и комментарии на русский",
                                checked = autoTrOn,
                                primaryFg = primaryFg,
                                secondaryFg = secondaryFg,
                                accent = switchAccent,
                                onCheckedChange = { AppSettings.setAutoTranslateContent(it) }
                            )
                        }
                    }
                    item {
                        GroupLabel("Озвучка и перевод видео", sectionAccent, isYtMode)
                        AdaptiveGroupContainer(isYtMode, isLight) {
                            AdaptiveSwitchRow("Русская озвучка YouTube", "Автоматически выбирать русскую дорожку", autoYtRu, primaryFg, secondaryFg, switchAccent) { AppSettings.setAutoYtRuDub(it) }
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            AdaptiveSwitchRow("Озвучка Яндекса (VOT)", "Закадровый перевод для зарубежных видео", allowVot, primaryFg, secondaryFg, switchAccent) { AppSettings.setAllowYandexVotFallback(it) }
                        }
                    }
                    if (!isTvSettings) {
                        item {
                            GroupLabel("Ссылки", sectionAccent, isYtMode)
                            AdaptiveGroupContainer(isYtMode, isLight) {
                                AdaptiveSwitchRow("Спрашивать при открытии ссылок", "Выбор между DETUBE+ и официальным YouTube", askLinks, primaryFg, secondaryFg, switchAccent) { AppSettings.setAskBeforeOpeningLinks(it) }
                            }
                        }
                    }
                }
            }

            "account" -> {
                val hist by WatchHistoryManager.history.collectAsState()
                val searchHist by WatchHistoryManager.searchHistory.collectAsState()
                val autoDlFavOn by AppSettings.autoDownloadFavChannels.collectAsState()
                val autoDlFavList by AutoDownloadChannelsManager.channels.collectAsState()
                val bugReports by CrashBugTracker.reports.collectAsState()

                SettingsSubPage(title = "Аккаунт и данные", listState = listStateForSubPage("account"), isYtMode = isYtMode, primaryFg = primaryFg, isLight = isLight, onBack = { page = "main" }) {
                    item {
                        GroupLabel("Аккаунт и время", sectionAccent, isYtMode)
                        AdaptiveGroupContainer(isYtMode, isLight) {
                            AdaptiveNavRow(
                                icon = Icons.Rounded.Person,
                                tint = monoIconTint,
                                title = "Аккаунты Google",
                                subtitle = activeAccount?.handle?.takeIf { it.isNotBlank() } ?: if (isLoggedIn) "Подключён" else "Не выполнен вход",
                                value = activeAccount?.name ?: "Войти",
                                valueTint = if (isLoggedIn) Color(0xFF30D158) else sectionAccent,
                                isYtMode = isYtMode,
                                primaryFg = primaryFg,
                                secondaryFg = secondaryFg,
                                isLight = isLight,
                                onClick = { showAccountsDialog = true }
                            )
                            if (!com.nothingtube.app.BuildConfig.IS_TV_BUILD) {
                                AdaptiveDivider(isYtMode, isLight)
                                AdaptiveNavRow(
                                    icon = Icons.Rounded.Public,
                                    tint = monoIconTint,
                                    title = "Войти на телевизоре (по коду)",
                                    subtitle = "Перенести аккаунт Google на DETUBE+ TV",
                                    isYtMode = isYtMode,
                                    primaryFg = primaryFg,
                                    secondaryFg = secondaryFg,
                                    isLight = isLight
                                ) { showTvPairDialog = true }
                            }
                            AdaptiveDivider(isYtMode, isLight)
                            AdaptiveNavRow(Icons.Rounded.AutoAwesome, monoIconTint, "Бейджи и статусы", "Корона VIP со своим цветом, статусы DEV и BETA", isYtMode = isYtMode, primaryFg = primaryFg, secondaryFg = secondaryFg, isLight = isLight) { showBadgeShop = true }
                            AdaptiveDivider(isYtMode, isLight)
                            AdaptiveNavRow(Icons.Rounded.Timer, monoIconTint, "Тайм-менеджмент", "Статистика, напоминания о сне и лимит Shorts", isYtMode = isYtMode, primaryFg = primaryFg, secondaryFg = secondaryFg, isLight = isLight) { page = "timemanagement" }
                        }
                    }
                    item {
                        GroupLabel("История и загрузки", sectionAccent, isYtMode)
                        AdaptiveGroupContainer(isYtMode, isLight) {
                            AdaptiveActionRow("История просмотров", "Сохранено видео: ${hist.size}", "Очистить", primaryFg, secondaryFg, isLight) {
                                WatchHistoryManager.clearHistory()
                                NothingHaptics.confirm()
                                statusNote = "История просмотров очищена"
                            }
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            AdaptiveActionRow("История поиска", "Сохранено запросов: ${searchHist.size}", "Очистить", primaryFg, secondaryFg, isLight) {
                                WatchHistoryManager.clearSearchHistory()
                                NothingHaptics.confirm()
                                statusNote = "История поиска очищена"
                            }
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            AdaptiveSwitchRow("Автозагрузка любимых каналов", "Сохранять новинки каналов по Wi-Fi", autoDlFavOn, primaryFg, secondaryFg, switchAccent) { AppSettings.setAutoDownloadFavChannels(it) }
                            if (autoDlFavList.isNotEmpty()) {
                                AdaptiveDivider(isYtMode, isLight, indented = false)
                                AdaptiveActionRow("Выбрано каналов: ${autoDlFavList.size}", autoDlFavList.take(2).joinToString(", ") { it.name }, "Проверить", primaryFg, secondaryFg, isLight) {
                                    scope.launch {
                                        val n = AutoDownloadChannelsManager.syncNow(context, force = true)
                                        statusNote = if (n > 0) "В очереди: $n" else "Новых видео нет"
                                    }
                                }
                            }
                            if (!isTvSettings) {
                                AdaptiveDivider(isYtMode, isLight, indented = false)
                                AdaptiveActionRow("Импорт подписок (Takeout)", "Файл subscriptions.csv или .json", "Импорт", primaryFg, secondaryFg, isLight) {
                                    pickTakeoutFile.launch(arrayOf("text/*", "application/json", "*/*"))
                                }
                            }
                        }
                    }
                    item {
                        GroupLabel("Память и бэкап", sectionAccent, isYtMode)
                        AdaptiveGroupContainer(isYtMode, isLight) {
                            AdaptiveActionRow("Кэш обложек", String.format(Locale.US, "%.1f МБ", cacheMb), "Очистить", primaryFg, secondaryFg, isLight) {
                                scope.launch {
                                    withContext(Dispatchers.IO) { NothingImageLoader.clearAllCaches(context) }
                                    cacheMb = 0.0
                                    NothingHaptics.confirm()
                                    statusNote = "Кэш обложек очищен"
                                }
                            }
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            AdaptiveActionRow("Кэш потоков и DNS", "Сброс сетевых соединений и адресов", "Сбросить", primaryFg, secondaryFg, isLight) {
                                YouTubeRepository.clearStreamCache()
                                NothingDpiProxy.clearDnsCache()
                                SponsorBlockApi.clearCache()
                                NetworkClient.evictAllConnections(prewarm = true)
                                NothingHaptics.confirm()
                                statusNote = "Сетевые кэши сброшены"
                            }
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            AdaptiveNavRow(Icons.Rounded.Download, monoIconTint, "Резервная копия JSON", "Экспорт и импорт всех настроек", isYtMode = isYtMode, primaryFg = primaryFg, secondaryFg = secondaryFg, isLight = isLight, onClick = onOpenBackupDialog)
                            if (!isTvSettings) {
                                AdaptiveDivider(isYtMode, isLight)
                                AdaptiveNavRow(Icons.Rounded.AutoAwesome, monoIconTint, "Мастер быстрой настройки", "Пройти стартовую настройку заново", isYtMode = isYtMode, primaryFg = primaryFg, secondaryFg = secondaryFg, isLight = isLight) { AppSettings.setOnboardingCompleted(false) }
                            }
                            AdaptiveDivider(isYtMode, isLight)
                            AdaptiveNavRow(Icons.Rounded.BugReport, monoIconTint, "Отчёты об ошибках", value = if (bugReports.isNotEmpty()) "${bugReports.size}" else null, isYtMode = isYtMode, primaryFg = primaryFg, secondaryFg = secondaryFg, isLight = isLight) { showCrashTracker = true }
                        }
                    }
                    if (!statusNote.isNullOrBlank()) {
                        item { Text(statusNote ?: "", color = Color(0xFF30D158), fontSize = 12.5.sp, modifier = Modifier.padding(horizontal = 16.dp)) }
                    }
                }
            }

            "timemanagement" -> {
                val stats by UsageStatsManager.stats.collectAsState()
                val bedtimeOn by AppSettings.bedtimeReminderEnabled.collectAsState()
                val bedtimeHour by AppSettings.bedtimeHour.collectAsState()
                val breakMin by AppSettings.breakReminderMinutes.collectAsState()
                val shortsLimit by AppSettings.shortsDailyLimitMinutes.collectAsState()
                SettingsSubPage(title = "Тайм-менеджмент", listState = listStateForSubPage("timemanagement"), isYtMode = isYtMode, primaryFg = primaryFg, isLight = isLight, onBack = { page = "account" }) {
                    item {
                        AdaptiveGroupContainer(isYtMode, isLight) {
                            AdaptiveActionRow(
                                title = "Время просмотра",
                                subtitle = "В клиенте: ${UsageStatsManager.formatDurationRu(stats.totalAppSec)} · Видео: ${UsageStatsManager.formatDurationRu(stats.totalWatchSec)} · SponsorBlock: ${UsageStatsManager.formatDurationRu(stats.sponsorSavedSec)}",
                                actionLabel = "Сброс",
                                primaryFg = primaryFg,
                                secondaryFg = secondaryFg,
                                isLight = isLight
                            ) {
                                UsageStatsManager.resetStats()
                                NothingHaptics.confirm()
                                statusNote = "Статистика сброшена"
                            }
                        }
                    }
                    item {
                        val bedtimeFormatted = String.format(Locale.US, "%02d:00", bedtimeHour)
                        GroupLabel("Напоминания и лимиты", sectionAccent, isYtMode)
                        AdaptiveGroupContainer(isYtMode, isLight) {
                            Column(modifier = Modifier.fillMaxWidth().clickable { activeRadioDialog = "bedtime_hour" }.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                        Text("Напоминать, что пора спать", color = primaryFg, fontWeight = FontWeight.Medium, fontSize = 15.sp)
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(if (bedtimeOn) "Каждый день в $bedtimeFormatted" else "Отключено", color = secondaryFg, fontSize = 12.5.sp)
                                    }
                                    com.nothingtube.app.ui.components.IosSwitch(checked = bedtimeOn, onCheckedChange = { NothingHaptics.tick(); AppSettings.setBedtimeReminderEnabled(it) }, checkedTrackColor = switchAccent)
                                }
                                SettingInlinePreview("Напоминать, что пора спать", bedtimeOn, bedtimeFormatted, switchAccent, isLight)
                            }
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            Column(modifier = Modifier.fillMaxWidth().clickable { activeRadioDialog = "break_min" }.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                        Text("Напоминать делать перерывы", color = primaryFg, fontWeight = FontWeight.Medium, fontSize = 15.sp)
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(if (breakMin > 0) "Каждые $breakMin мин" else "Отключено", color = secondaryFg, fontSize = 12.5.sp)
                                    }
                                    com.nothingtube.app.ui.components.IosSwitch(checked = breakMin > 0, onCheckedChange = { NothingHaptics.tick(); AppSettings.setBreakReminderMinutes(if (it) 30 else 0) }, checkedTrackColor = switchAccent)
                                }
                                SettingInlinePreview("Напоминать делать перерывы", breakMin > 0, "$breakMin мин", switchAccent, isLight)
                            }
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            Column(modifier = Modifier.fillMaxWidth().clickable { activeRadioDialog = "shorts_limit" }.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                        Text("Ограничение для Shorts", color = primaryFg, fontWeight = FontWeight.Medium, fontSize = 15.sp)
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(if (shortsLimit > 0) "$shortsLimit мин в день" else "Отключено", color = secondaryFg, fontSize = 12.5.sp)
                                    }
                                    com.nothingtube.app.ui.components.IosSwitch(checked = shortsLimit > 0, onCheckedChange = { NothingHaptics.tick(); AppSettings.setShortsDailyLimitMinutes(if (it) 30 else 0) }, checkedTrackColor = switchAccent)
                                }
                                SettingInlinePreview("Ограничение для Shorts", shortsLimit > 0, "$shortsLimit мин", switchAccent, isLight)
                            }
                        }
                    }
                }
            }

            "subtitles" -> {
                val capDef by AppSettings.captionsDefaultEnabled.collectAsState()
                val subSize by AppSettings.subtitleSizeSp.collectAsState()
                val subAlign by AppSettings.subtitleAlign.collectAsState()
                val sizeName = when (subSize) {
                    12 -> "Очень мелкий"
                    16 -> "Мелкий"
                    20 -> "Средний"
                    24 -> "Крупный"
                    else -> "Очень крупный"
                }
                val alignName = when (subAlign) {
                    "left" -> "Слева"
                    "right" -> "Справа"
                    else -> "По центру"
                }
                SettingsSubPage(title = "Субтитры", listState = listStateForSubPage("subtitles"), isYtMode = isYtMode, primaryFg = primaryFg, isLight = isLight, onBack = { page = "player" }) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = if (isYtMode) 16.dp else 0.dp, vertical = 6.dp)
                                .height(160.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0xFFDCDCE0))
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val w = size.width
                                val h = size.height
                                drawCircle(color = Color.White, radius = w * 0.08f, center = Offset(w * 0.16f, h * 0.25f))
                                val hill = Path().apply {
                                    moveTo(0f, h)
                                    lineTo(0f, h * 0.62f)
                                    quadraticBezierTo(w * 0.22f, h * 0.34f, w * 0.44f, h * 0.56f)
                                    quadraticBezierTo(w * 0.72f, h * 0.16f, w, h * 0.48f)
                                    lineTo(w, h)
                                    close()
                                }
                                drawPath(hill, color = Color.White)
                            }
                            val boxAlign = when (subAlign) {
                                "left" -> Alignment.BottomStart
                                "right" -> Alignment.BottomEnd
                                else -> Alignment.BottomCenter
                            }
                            Box(
                                modifier = Modifier
                                    .align(boxAlign)
                                    .padding(14.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xE0141414))
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = "Так будут выглядеть субтитры",
                                    color = Color.White,
                                    fontSize = (subSize * 0.85f).coerceIn(11f, 22f).sp,
                                    textAlign = when (subAlign) {
                                        "left" -> TextAlign.Start
                                        "right" -> TextAlign.End
                                        else -> TextAlign.Center
                                    }
                                )
                            }
                        }
                    }
                    item {
                        AdaptiveGroupContainer(isYtMode, isLight) {
                            AdaptiveSwitchRow("Авто-включение субтитров", "Включать субтитры при запуске видео", capDef, primaryFg, secondaryFg, switchAccent) { AppSettings.setCaptionsDefaultEnabled(it) }
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            YtValueRow("Размер субтитров", "$sizeName (${subSize}sp)", primaryFg, secondaryFg) { activeRadioDialog = "sub_size" }
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            YtValueRow("Позиция субтитров", alignName, primaryFg, secondaryFg) { activeRadioDialog = "sub_align" }
                        }
                    }
                }
            }

            "a11y" -> {
                val a11yOn by AppSettings.a11yControlsEnabled.collectAsState()
                val hideSec by AppSettings.a11yHideDelaySec.collectAsState()
                val haptic by AppSettings.hapticProfile.collectAsState()
                val hideLbl = if (hideSec <= 0) "Никогда" else "Через $hideSec сек."
                SettingsSubPage(title = "Спец. возможности", listState = listStateForSubPage("a11y"), isYtMode = isYtMode, primaryFg = primaryFg, isLight = isLight, onBack = { page = "player" }) {
                    item {
                        AdaptiveGroupContainer(isYtMode, isLight) {
                            AdaptiveSwitchRow("Задержка скрытия HUD", "Удерживать кнопки управления на экране", a11yOn, primaryFg, secondaryFg, switchAccent) { AppSettings.setA11yControlsEnabled(it) }
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            Box(modifier = Modifier.alpha(if (a11yOn) 1f else 0.45f)) {
                                YtValueRow("Скрывать кнопки", hideLbl, primaryFg, secondaryFg) { if (a11yOn) activeRadioDialog = "a11y_hide" }
                            }
                        }
                    }
                    item {
                        GroupLabel("Тактильный отклик", sectionAccent, isYtMode)
                        AdaptiveGroupContainer(isYtMode, isLight) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                                HapticWaveLivePreview(haptic, isLight, switchAccent)
                                SmoothSegmentedControl(
                                    options = listOf("off" to "Выкл", "soft" to "Мягкий", "standard" to "Обычный", "crisp" to "Чёткий"),
                                    selectedId = haptic,
                                    onSelect = {
                                        AppSettings.setHapticProfile(it)
                                        NothingHaptics.preview(it)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            "support" -> {
                SettingsSubPage(title = "Поддержка", listState = listStateForSubPage("support"), isYtMode = isYtMode, primaryFg = primaryFg, isLight = isLight, onBack = { page = "main" }) {
                    item {
                        AdaptiveGroupContainer(isYtMode, isLight) {
                            com.nothingtube.app.ui.components.SupportFormCard(
                                primaryFg = primaryFg,
                                secondaryFg = secondaryFg,
                                isLight = isLight
                            )
                        }
                    }
                }
            }

            "licenses" -> {
                val openUrl: (String) -> Unit = { link ->
                    try {
                        val i = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(link)).apply {
                            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(i)
                    } catch (_: Throwable) {
                    }
                }
                val libs = remember {
                    listOf(
                        Triple("DETUBE+", "GNU GPL v3.0 • Исходный код приложения", "https://github.com/DEVO-000/DETUBE-Native"),
                        Triple("NothingTube — основа DETUBE+", "GNU GPL v3.0 • Исходный код основы", "https://github.com/goglasima704-png/NothingTube"),
                        Triple("NewPipeExtractor", "GNU GPL v3.0 • Извлечение метаданных и потоков", "https://github.com/TeamNewPipe/NewPipeExtractor"),
                        Triple("ByeDPI (ciadpi)", "MIT License • Локальный обход DPI", "https://github.com/hufrea/byedpi"),
                        Triple("AndroidX & Jetpack Compose", "Apache License 2.0 • UI-фреймворк", "https://developer.android.com/jetpack"),
                        Triple("AndroidX Media3 (ExoPlayer)", "Apache License 2.0 • Воспроизведение видео", "https://github.com/androidx/media"),
                        Triple("OkHttp", "Apache License 2.0 • Сетевой клиент", "https://github.com/square/okhttp"),
                        Triple("Coil", "Apache License 2.0 • Загрузка изображений", "https://github.com/coil-kt/coil"),
                        Triple("Kotlin Coroutines", "Apache License 2.0 • Асинхронность", "https://github.com/Kotlin/kotlinx.coroutines"),
                        Triple("SponsorBlock", "LGPL-3.0 • База спонсорских сегментов", "https://sponsor.ajay.app")
                    )
                }
                SettingsSubPage(title = "Лицензии открытого ПО", listState = listStateForSubPage("licenses"), isYtMode = isYtMode, primaryFg = primaryFg, isLight = isLight, onBack = { page = "about" }) {
                    item {
                        GroupLabel("Лицензия проекта", sectionAccent, isYtMode)
                        AdaptiveGroupContainer(isYtMode, isLight) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(16.dp)) {
                                Text("GNU General Public License v3.0", color = primaryFg, fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp)
                                Text(
                                    text = "DETUBE+ — свободное программное обеспечение с открытым исходным кодом (GNU GPL v3.0). Основа — NothingTube. Приложение предоставляется «как есть» без гарантий и соблюдает лицензии всех встроенных библиотек.",
                                    color = secondaryFg,
                                    fontSize = 12.5.sp,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                    }
                    item {
                        GroupLabel("Сторонние библиотеки", sectionAccent, isYtMode)
                        AdaptiveGroupContainer(isYtMode, isLight) {
                            libs.forEachIndexed { idx, (name, licenseDesc, url) ->
                                if (idx > 0) AdaptiveDivider(isYtMode, isLight, indented = false)
                                AdaptiveNavRow(
                                    icon = Icons.Rounded.Info,
                                    tint = monoIconTint,
                                    title = name,
                                    subtitle = licenseDesc,
                                    isYtMode = isYtMode,
                                    primaryFg = primaryFg,
                                    secondaryFg = secondaryFg,
                                    isLight = isLight
                                ) { openUrl(url) }
                            }
                        }
                    }
                }
            }

            else -> {
                var aboutTapCount by remember { mutableStateOf(0) }
                var lastAboutTapMs by remember { mutableStateOf(0L) }
                SettingsSubPage(title = "О приложении", listState = listStateForSubPage("about"), isYtMode = isYtMode, primaryFg = primaryFg, isLight = isLight, onBack = { page = "main" }) {
                    item {
                        AdaptiveGroupContainer(isYtMode, isLight) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(
                                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        val now = android.os.SystemClock.elapsedRealtime()
                                        aboutTapCount = if (now - lastAboutTapMs <= 1_400L) aboutTapCount + 1 else 1
                                        lastAboutTapMs = now
                                        if (aboutTapCount >= 7) {
                                            aboutTapCount = 0
                                            NothingHaptics.confirm()
                                            showDevConsole = true
                                        }
                                    }
                                    .padding(16.dp)
                            ) {
                                Text("DETUBE+", color = primaryFg, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                                Text("Версия v$appVersion • GNU GPL v3.0", color = secondaryFg, fontSize = 13.sp)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Свободный клиент YouTube в стиле Material 3 Expressive: Автопилот DPI и встроенный VPN (sing-box), нативные Shorts на ExoPlayer, плавное 4K, автоперевод RU/EN, офлайн-загрузки и «Смотреть вместе».",
                                    color = secondaryFg,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp
                                )
                            }
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            AdaptiveNavRow(
                                icon = Icons.Rounded.ChatBubbleOutline,
                                tint = monoIconTint,
                                title = "Поддержка",
                                subtitle = "Написать разработчику в Telegram",
                                isYtMode = isYtMode,
                                primaryFg = primaryFg,
                                secondaryFg = secondaryFg,
                                isLight = isLight
                            ) { page = "support" }
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            AdaptiveNavRow(
                                icon = Icons.Rounded.Info,
                                tint = monoIconTint,
                                title = "Лицензии открытого ПО",
                                subtitle = "GNU GPL v3.0, NewPipeExtractor, ByeDPI, Media3, OkHttp",
                                isYtMode = isYtMode,
                                primaryFg = primaryFg,
                                secondaryFg = secondaryFg,
                                isLight = isLight
                            ) { page = "licenses" }
                        }
                    }
                    item {
                        GroupLabel("Что нового в v2.5.0", sectionAccent, isYtMode)
                        AdaptiveGroupContainer(isYtMode, isLight) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth().padding(16.dp)
                            ) {
                                val notes = listOf(
                                    "• Редизайн Material 3 Expressive: новый док, пересобранные Настройки с закреплённым превью, сохранение скролла и 10 иконок приложения.",
                                    "• Нативные Shorts на ExoPlayer — мгновенный запуск и предзагрузка без долгого WebView.",
                                    "• Плавная смена качества (включая 4K) без сброса на 00:00, фикс чёрного экрана, свайпа яркости и фонового звука.",
                                    "• Быстрый Автопилот DPI + встроенный VPN (sing-box) с поддержкой HWID-подписок и авто-выключением при выходе.",
                                    "• Стабильная офлайн-загрузка видео на обходе DPI с докачкой и вырезкой рекламы.",
                                    "• Автоперевод заголовков, описаний и комментариев (RU / EN), боковая панель комментариев в полном экране и WebView-мост публикации.",
                                    "• Новые бейджи (минималистичная корона VIP с выбором цвета, статусы DEV и BETA) и фикс ложной ошибки подписи при OTA-обновлении."
                                )
                                notes.forEach { line ->
                                    Text(
                                        text = line,
                                        color = secondaryFg,
                                        fontSize = 12.5.sp,
                                        lineHeight = 18.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun MainSettingsHub(
    listState: LazyListState,
    appVersion: String,
    isYtMode: Boolean,
    uiPreset: String,
    isLoggedIn: Boolean,
    activeAccount: SavedGoogleAccount?,
    savedAccountsCount: Int,
    searchActive: Boolean,
    searchQuery: String,
    onToggleSearch: () -> Unit,
    onSearchChange: (String) -> Unit,
    sectionAccent: Color,
    monoIconTint: Color,
    primaryFg: Color,
    secondaryFg: Color,
    isLight: Boolean,
    onBack: (() -> Unit)?,
    onOpenPage: (String) -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenDpi: () -> Unit,
    onOpenSponsorBlock: () -> Unit,
    onOpenAntiSpoiler: () -> Unit,
    onOpenUiCustomizer: () -> Unit,
    onOpenPlayerCustomizer: () -> Unit,
    onOpenGestureZones: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenCodecs: () -> Unit,
    onOpenBugs: () -> Unit,
    onUpdateClick: () -> Unit,
    onOpenDevConsole: () -> Unit,
    onOpenBadgeShop: () -> Unit
) {
    val hubContext = LocalContext.current
    val dpiMode by AppSettings.dpiBypassMode.collectAsState()
    val vpnActive by NothingDpiProxy.isVpnActive.collectAsState()
    val sbEnabled by AppSettings.sbEnabled.collectAsState()
    val wifiQ by AppSettings.wifiQualityHeight.collectAsState()
    val mobileQ by AppSettings.mobileQualityHeight.collectAsState()
    val betaUpdatesOn by AppSettings.betaUpdatesEnabled.collectAsState()
    val updaterState by AppUpdater.state.collectAsState()
    val activeDpiTitle by com.nothingtube.app.data.NativeByeDpiEngine.activePresetTitle.collectAsState()

    val ytBg = if (isLight) Color.White else Color(0xFF0F0F0F)
    val mainListState = listState
    val dpiShort = when {
        vpnActive -> "VPN"
        dpiMode == "off" -> "Выкл"
        else -> activeDpiTitle
    }

    val searchItems = remember {
        listOf(
            SettingsSearchEntry("Свайпы яркости и громкости", "Включить, отключить или настроить зоны жестов", "жесты яркость громкость свайп звук убрать отключить зоны", Icons.Rounded.Tune, "player"),
            SettingsSearchEntry("Зоны и размер меню жестов", "Ширина зон и масштаб индикатора яркости/звука", "жесты яркость громкость зоны размер", Icons.Rounded.Tune, "act:gestures"),
            SettingsSearchEntry("Кнопки плеера (HUD)", "Скрыть кнопки, шаг двойного тапа, удержание 2x", "кнопки плеер hud двойной тап удержание щипок", Icons.Rounded.VideoLibrary, "act:player"),
            SettingsSearchEntry("Внешний вид", "Тема, цвета, Material You, шрифт, значок, аватарки, обои, снег", "тема цвет значок иконка шрифт аватар обои снег ambilight стиль youtube nothingtube", Icons.Rounded.Palette, "appearance"),
            SettingsSearchEntry("Масштаб экрана (DPI)", "Динамический размер интерфейса для планшетов и больших экранов", "dpi масштаб размер экран планшет плотность крупнее мельче авто", Icons.Rounded.Tune, "appearance"),
            SettingsSearchEntry("Режим ТВ (пульт D-Pad)", "Автоматически на Android TV или вручную для приставок", "тв tv телевизор пульт dpad android tv leanback", Icons.Rounded.Tune, "appearance"),
            SettingsSearchEntry("Панели и вкладки", "Порядок вкладок и расположение нижней панели", "панель вкладки навигация порядок", Icons.Rounded.Tune, "act:ui"),
            SettingsSearchEntry("Плеер и жесты", "Жесты, PiP, мини-плеер, фоновый звук, субтитры", "плеер pip фон экран миниплеер пауза звук ночной субтитры", Icons.Rounded.PlayArrow, "player"),
            SettingsSearchEntry("Качество и скорость", "Wi-Fi, 4G, аудио, GPU, трафик, Гц, Lite, кодеки", "качество 4k 1080p wifi 4g трафик экономия гц fps lite кодеки", Icons.Rounded.Speed, "quality"),
            SettingsSearchEntry("Лента и реклама", "SponsorBlock, реклама, эфиры, старые видео, просмотры", "реклама sponsorblock спонсор лента эфиры просмотры кликбейт спойлер", Icons.Rounded.Block, "feed"),
            SettingsSearchEntry("Сеть и озвучка", "Обход DPI, ByeDPI, VPN, регион, русская озвучка", "dpi byedpi vpn обход регион язык озвучка яндекс перевод ссылки", Icons.Rounded.Public, "network"),
            SettingsSearchEntry("Автопилот DPI", "Выбор стратегии обхода для Wi-Fi и 4G/5G", "dpi byedpi стратегия обход", Icons.Rounded.Public, "act:dpi"),
            SettingsSearchEntry("Категории SponsorBlock", "Спонсоры, интро, аутро, самореклама", "sponsorblock реклама категории", Icons.Rounded.Block, "act:sb"),
            SettingsSearchEntry("Анти-спойлер", "Стоп-слова и чёрный список каналов", "спойлер фильтр слова каналы", Icons.Rounded.Block, "act:spoiler"),
            SettingsSearchEntry("Аккаунт и данные", "Google, история, кэш, автозагрузка, Takeout, бэкап", "аккаунт google история кэш память бэкап json takeout тайм сон shorts", Icons.Rounded.Person, "account"),
            SettingsSearchEntry("Аккаунты Google", "Сменить или добавить аккаунт", "аккаунт google вход выход", Icons.Rounded.Person, "act:accounts"),
            SettingsSearchEntry("Войти на телевизоре (по коду)", "Перенести Google аккаунт на DETUBE+ TV", "тв телевизор код вход пара tv", Icons.Rounded.Public, "account"),
            SettingsSearchEntry("Субтитры", "Размер, позиция и авто-включение", "субтитры титры размер", Icons.Rounded.ClosedCaption, "subtitles"),
            SettingsSearchEntry("Поддержка", "Написать разработчику в Telegram", "поддержка помощь вопрос баг ошибка telegram бот", Icons.Rounded.ChatBubbleOutline, "support"),
            SettingsSearchEntry("Лицензии открытого ПО", "GNU GPL v3.0, NewPipeExtractor, ByeDPI, Media3", "лицензия лицензии gpl mit apache open source право", Icons.Rounded.Info, "licenses"),
            SettingsSearchEntry("Обновление приложения", "Проверить релизы на GitHub", "обновление ota версия", Icons.Rounded.Refresh, "act:update")
        )
    }
    val q = searchQuery.trim()
    val found = remember(q) {
        if (q.isBlank()) emptyList()
        else searchItems.filter { it.title.contains(q, true) || it.subtitle.contains(q, true) || it.keywords.contains(q, true) }
    }

    fun openSearchTarget(t: String) {
        when (t) {
            "act:accounts" -> onOpenAccounts()
            "act:dpi" -> onOpenDpi()
            "act:sb" -> onOpenSponsorBlock()
            "act:spoiler" -> onOpenAntiSpoiler()
            "act:ui" -> onOpenUiCustomizer()
            "act:player" -> onOpenPlayerCustomizer()
            "act:gestures" -> onOpenGestureZones()
            "act:backup" -> onOpenBackup()
            "act:codecs" -> onOpenCodecs()
            "act:bugs" -> onOpenBugs()
            "act:update" -> onUpdateClick()
            else -> onOpenPage(t)
        }
    }

    val adaptive = com.nothingtube.app.ui.theme.rememberAdaptiveLayout()
    val hPad = if (isYtMode) 0.dp else if (adaptive.isSmallPhone) 12.dp else 16.dp
    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier
            .fillMaxSize()
            .then(if (isYtMode) Modifier.background(ytBg).navigationBarsPadding() else Modifier)
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (adaptive.isFoldOrTablet) Modifier.widthIn(max = adaptive.settingsMaxWidthDp) else Modifier)
    ) {
        if (isYtMode) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                if (onBack != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(42.dp).clip(CircleShape).clickable {
                            NothingHaptics.tick()
                            if (searchActive) onToggleSearch() else onBack()
                        }
                    ) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Назад", tint = primaryFg, modifier = Modifier.size(22.dp))
                    }
                }
                if (searchActive) {
                    Box(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                        if (searchQuery.isEmpty()) Text("Поиск настроек", color = secondaryFg, fontSize = 16.sp)
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchChange,
                            singleLine = true,
                            textStyle = TextStyle(color = primaryFg, fontSize = 16.sp),
                            cursorBrush = SolidColor(Color(0xFF3EA6FF)),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(40.dp).clip(CircleShape).clickable { onSearchChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Очистить", tint = primaryFg, modifier = Modifier.size(20.dp))
                        }
                    }
                } else {
                    Text("Настройки", color = primaryFg, fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.weight(1f).padding(start = 6.dp))
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(42.dp).clip(CircleShape).clickable { NothingHaptics.tick(); onToggleSearch() }) {
                        Icon(Icons.Rounded.Search, contentDescription = "Поиск", tint = primaryFg, modifier = Modifier.size(22.dp))
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = hPad, vertical = 8.dp)
            ) {
                ExpressiveProfileTopBar(
                    appVersion = appVersion,
                    isLoggedIn = isLoggedIn,
                    activeAccount = activeAccount,
                    hasUpdate = updaterState.availableRelease != null,
                    searchActive = searchActive,
                    isLight = isLight,
                    onClickProfile = onOpenAccounts,
                    onClickUpdate = onUpdateClick,
                    onClickCustomize = onOpenUiCustomizer,
                    onToggleSearch = onToggleSearch,
                    onOpenDevConsole = onOpenDevConsole,
                    onOpenBadgeShop = onOpenBadgeShop
                )
                AnimatedVisibility(
                    visible = searchActive || searchQuery.isNotEmpty(),
                    enter = expandVertically(tween(180)) + fadeIn(tween(150)),
                    exit = shrinkVertically(tween(150)) + fadeOut(tween(120))
                ) {
                    val searchFill = if (isLight) Color(0xFFE9E9E6) else Color(0xFF1C1D20)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .padding(top = 10.dp)
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(CircleShape)
                            .background(searchFill)
                            .padding(horizontal = 15.dp)
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = secondaryFg, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (searchQuery.isEmpty()) Text("Поиск настроек...", color = secondaryFg, fontSize = 14.sp, maxLines = 1)
                            BasicTextField(value = searchQuery, onValueChange = onSearchChange, singleLine = true, textStyle = TextStyle(color = primaryFg, fontSize = 14.sp), cursorBrush = SolidColor(primaryFg), modifier = Modifier.fillMaxWidth())
                        }
                        if (searchQuery.isNotEmpty()) {
                            Icon(Icons.Rounded.Close, contentDescription = "Очистить", tint = secondaryFg, modifier = Modifier.size(18.dp).clickable { onSearchChange("") })
                        }
                    }
                }
            }
        }

        val hasMini = LocalSettingsHasMiniPlayer.current
        val bottomPad = when {
            adaptive.useSideNavRail -> if (hasMini) 124.dp else 36.dp
            isYtMode -> if (hasMini) 156.dp else 44.dp
            else -> if (hasMini) 264.dp else 168.dp
        }
        LazyColumn(
            state = mainListState,
            contentPadding = PaddingValues(
                start = hPad,
                end = hPad,
                top = 8.dp,
                bottom = bottomPad
            ),
            verticalArrangement = Arrangement.spacedBy(if (isYtMode) 0.dp else 14.dp),
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            if (q.isNotEmpty()) {
                item {
                    AdaptiveGroupContainer(isYtMode, isLight) {
                        if (found.isEmpty()) {
                            Text("Ничего не найдено", color = secondaryFg, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
                        } else {
                            found.forEachIndexed { idx, entry ->
                                if (idx > 0 && !isYtMode) InsetDivider(isLight)
                                AdaptiveNavRow(entry.icon, monoIconTint, entry.title, entry.subtitle, isYtMode = isYtMode, primaryFg = primaryFg, secondaryFg = secondaryFg, isLight = isLight) { openSearchTarget(entry.target) }
                            }
                        }
                    }
                }
            } else if (!isYtMode && !adaptive.isTvMode) {
                item(key = "exp_sec_ui") {
                    ExpressiveSectionHeader("ОФОРМЛЕНИЕ И ПЛЕЕР", isLight)
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ExpressiveSettingsTileRow(
                            left = ExpressiveTileItem(Icons.Rounded.Palette, "Внешний вид", isLight = isLight) { onOpenPage("appearance") },
                            right = ExpressiveTileItem(Icons.Rounded.PlayArrow, "Плеер и жесты", isLight = isLight) { onOpenPage("player") }
                        )
                        ExpressiveSettingsTileRow(
                            left = ExpressiveTileItem(Icons.Rounded.Speed, "Качество и скорость", isLight = isLight) { onOpenPage("quality") },
                            right = ExpressiveTileItem(Icons.Rounded.Tune, "Панели и вкладки", isLight = isLight) { onOpenUiCustomizer() }
                        )
                    }
                }
                item(key = "exp_sec_net") {
                    ExpressiveSectionHeader("КОНТЕНТ И СЕТЬ", isLight)
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ExpressiveSettingsTileRow(
                            left = ExpressiveTileItem(Icons.Rounded.Block, "Лента и реклама", isLight = isLight) { onOpenPage("feed") },
                            right = ExpressiveTileItem(Icons.Rounded.Public, "Сеть и озвучка", isLight = isLight) { onOpenPage("network") }
                        )
                        ExpressiveSettingsTileRow(
                            left = ExpressiveTileItem(Icons.Rounded.AutoAwesome, "Автопилот DPI", highlightDot = vpnActive || dpiMode != "off", isLight = isLight) { onOpenDpi() },
                            right = ExpressiveTileItem(Icons.Rounded.Person, "Аккаунт и данные", isLight = isLight) { onOpenPage("account") }
                        )
                    }
                }
                item(key = "exp_sec_sys") {
                    val hasUpd = updaterState.availableRelease != null
                    ExpressiveSectionHeader("СИСТЕМА", isLight)
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ExpressiveSettingsTileRow(
                            left = ExpressiveTileItem(
                                Icons.Rounded.Refresh,
                                when {
                                    updaterState.isChecking -> "Проверка..."
                                    hasUpd -> "Обновить APK"
                                    else -> "Обновление"
                                },
                                highlightDot = hasUpd,
                                isLight = isLight
                            ) { onUpdateClick() },
                            right = ExpressiveTileItem(Icons.Rounded.ChatBubbleOutline, "Поддержка", isLight = isLight) { onOpenPage("support") }
                        )
                        ExpressiveSettingsTileRow(
                            left = ExpressiveTileItem(Icons.Rounded.Download, "Бэкап JSON", isLight = isLight) { onOpenBackup() },
                            right = ExpressiveTileItem(Icons.Rounded.Info, "О приложении", isLight = isLight) { onOpenPage("about") }
                        )
                    }
                }
                item(key = "exp_beta_toggle") {
                    val aclState by com.nothingtube.app.data.DevModeManager.userAcl.collectAsState()
                    val devUnlockedState by com.nothingtube.app.data.DevModeManager.isUnlocked.collectAsState()
                    val betaAccessAllowed = remember(aclState, devUnlockedState) {
                        com.nothingtube.app.data.DevModeManager.isBetaAccessAllowed()
                    }
                    if (devUnlockedState) {
                        ExpressiveSettingsTileRow(
                            left = ExpressiveTileItem(Icons.Rounded.BugReport, "Консоль DEV", highlightDot = true, isLight = isLight) { onOpenDevConsole() },
                            right = ExpressiveTileItem(Icons.Rounded.Speed, "Тест кодеков", isLight = isLight) { onOpenCodecs() }
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    if (betaAccessAllowed) {
                        InsetGroupCard(isLight) {
                            AdaptiveSwitchRow(
                                title = "Бета-обновления",
                                subtitle = "Доступ открыт разработчиком",
                                checked = betaUpdatesOn || com.nothingtube.app.data.DevModeManager.isUserInBetaWhitelist(),
                                primaryFg = primaryFg,
                                secondaryFg = secondaryFg,
                                accent = sectionAccent,
                                onCheckedChange = {
                                    AppSettings.setBetaUpdatesEnabled(it)
                                    AppUpdater.onBetaChannelToggled(hubContext, it)
                                }
                            )
                        }
                    }
                }
            } else {
                item {
                    val isTvHub = adaptive.isTvMode
                    AdaptiveGroupContainer(isYtMode, isLight) {
                        if (!com.nothingtube.app.BuildConfig.IS_TV_BUILD) {
                            AdaptiveNavRow(
                                icon = Icons.Rounded.Palette,
                                tint = sectionAccent,
                                title = if (isTvHub) "Оформление ТВ" else "Внешний вид",
                                subtitle = if (isTvHub) "Выход из режима ТВ и шрифт" else "${UiStyleManager.presetLabel(uiPreset)} · тема, цвета, значок, обои",
                                isYtMode = isYtMode,
                                primaryFg = primaryFg,
                                secondaryFg = secondaryFg,
                                isLight = isLight
                            ) { onOpenPage("appearance") }
                            AdaptiveDivider(isYtMode, isLight)
                        }
                        AdaptiveNavRow(
                            icon = Icons.Rounded.PlayArrow,
                            tint = Color(0xFF3EA6FF),
                            title = if (isTvHub) "Плеер" else "Плеер и жесты",
                            subtitle = if (isTvHub) "Автоплей, ночной звук, субтитры, статистика" else "Свайпы, кнопки HUD, PiP, фон, субтитры",
                            isYtMode = isYtMode,
                            primaryFg = primaryFg,
                            secondaryFg = secondaryFg,
                            isLight = isLight
                        ) { onOpenPage("player") }
                        AdaptiveDivider(isYtMode, isLight)
                        AdaptiveNavRow(
                            icon = Icons.Rounded.Speed,
                            tint = Color(0xFF30D158),
                            title = "Качество и скорость",
                            subtitle = if (isTvHub) "${formatQualityShort(wifiQ)} · аудио, GPU, Гц, Lite" else "${formatQualityShort(wifiQ)} / ${formatQualityShort(mobileQ)} · трафик, Гц, Lite",
                            isYtMode = isYtMode,
                            primaryFg = primaryFg,
                            secondaryFg = secondaryFg,
                            isLight = isLight
                        ) { onOpenPage("quality") }
                        AdaptiveDivider(isYtMode, isLight)
                        AdaptiveNavRow(
                            icon = Icons.Rounded.Block,
                            tint = Color(0xFFFF9F0A),
                            title = "Лента и реклама",
                            subtitle = "${if (sbEnabled) "SponsorBlock вкл." else "Стандарт"} · фильтры, спойлеры",
                            isYtMode = isYtMode,
                            primaryFg = primaryFg,
                            secondaryFg = secondaryFg,
                            isLight = isLight
                        ) { onOpenPage("feed") }
                        AdaptiveDivider(isYtMode, isLight)
                        AdaptiveNavRow(
                            icon = Icons.Rounded.Public,
                            tint = Color(0xFF64D2FF),
                            title = "Сеть и озвучка",
                            subtitle = "Обход: $dpiShort · регион и озвучка",
                            isYtMode = isYtMode,
                            primaryFg = primaryFg,
                            secondaryFg = secondaryFg,
                            isLight = isLight
                        ) { onOpenPage("network") }
                        AdaptiveDivider(isYtMode, isLight)
                        val accName = activeAccount?.name ?: if (isLoggedIn) "Google" else "Не подключён"
                        AdaptiveNavRow(
                            icon = Icons.Rounded.Person,
                            tint = Color(0xFFBF5AF2),
                            title = "Аккаунт и данные",
                            subtitle = "$accName · история, кэш, бэкап",
                            isYtMode = isYtMode,
                            primaryFg = primaryFg,
                            secondaryFg = secondaryFg,
                            isLight = isLight
                        ) { onOpenPage("account") }
                    }
                }

                item {
                    AdaptiveGroupContainer(isYtMode, isLight) {
                        val hasUpd = updaterState.availableRelease != null
                        val updSub = when {
                            updaterState.isChecking -> "Проверка..."
                            hasUpd -> "Доступна ${updaterState.availableRelease!!.tagName}"
                            !updaterState.errorMessage.isNullOrBlank() -> updaterState.errorMessage
                            !updaterState.statusMessage.isNullOrBlank() -> updaterState.statusMessage
                            else -> "Проверить обновления на GitHub"
                        }
                        val updTint = when {
                            hasUpd -> Color(0xFF30D158)
                            !updaterState.errorMessage.isNullOrBlank() -> Color(0xFFFF453A)
                            else -> secondaryFg
                        }
                        AdaptiveNavRow(
                            icon = Icons.Rounded.Refresh,
                            tint = if (hasUpd) Color(0xFF30D158) else monoIconTint,
                            title = "Обновление приложения",
                            subtitle = updSub,
                            value = if (hasUpd) "Скачать" else null,
                            valueTint = updTint,
                            isYtMode = isYtMode,
                            primaryFg = primaryFg,
                            secondaryFg = if (hasUpd) updTint else secondaryFg,
                            isLight = isLight,
                            onClick = onUpdateClick
                        )
                        val aclState by com.nothingtube.app.data.DevModeManager.userAcl.collectAsState()
                        val devUnlockedState by com.nothingtube.app.data.DevModeManager.isUnlocked.collectAsState()
                        val betaAccessAllowed = remember(aclState, devUnlockedState) {
                            com.nothingtube.app.data.DevModeManager.isBetaAccessAllowed()
                        }
                        if (betaAccessAllowed) {
                            AdaptiveDivider(isYtMode, isLight, indented = false)
                            AdaptiveSwitchRow(
                                title = "Бета-обновления",
                                subtitle = "Доступ открыт разработчиком",
                                checked = betaUpdatesOn || com.nothingtube.app.data.DevModeManager.isUserInBetaWhitelist(),
                                primaryFg = primaryFg,
                                secondaryFg = secondaryFg,
                                accent = if (isYtMode) Color(0xFF3EA6FF) else sectionAccent,
                                onCheckedChange = {
                                    AppSettings.setBetaUpdatesEnabled(it)
                                    AppUpdater.onBetaChannelToggled(hubContext, it)
                                }
                            )
                        }
                        AdaptiveDivider(isYtMode, isLight)
                        AdaptiveNavRow(
                            icon = Icons.Rounded.ChatBubbleOutline,
                            tint = monoIconTint,
                            title = "Поддержка",
                            subtitle = "Написать разработчику в Telegram",
                            isYtMode = isYtMode,
                            primaryFg = primaryFg,
                            secondaryFg = secondaryFg,
                            isLight = isLight
                        ) { onOpenPage("support") }
                        AdaptiveDivider(isYtMode, isLight, indented = false)
                        AdaptiveNavRow(
                            icon = Icons.Rounded.Info,
                            tint = monoIconTint,
                            title = "О приложении",
                            value = "v$appVersion",
                            isYtMode = isYtMode,
                            primaryFg = primaryFg,
                            secondaryFg = secondaryFg,
                            isLight = isLight
                        ) { onOpenPage("about") }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun YouTubeAccountsModalDialog(
    accounts: List<SavedGoogleAccount>,
    activeAccountId: String?,
    isLight: Boolean,
    onSelect: (String?) -> Unit,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val dlgBg = if (isLight) Color.White else Color(0xFF1C1D20)
    val primaryFg = if (isLight) Color(0xFF121316) else Color(0xFFF3F4F6)
    val secondaryFg = if (isLight) Color(0xFF5D6068) else Color(0xFF9B9EA6)
    val divCol = if (isLight) Color(0xFFE6E6E2) else Color(0xFF2B2D31)
    val active = accounts.firstOrNull { it.id == activeAccountId }
    val others = accounts.filter { it.id != activeAccountId }
    var manageMode by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = dlgBg,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp)
                ) {
                    Text("Аккаунты", color = primaryFg, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onAdd)) {
                        Icon(Icons.Rounded.Add, contentDescription = "Добавить аккаунт", tint = primaryFg, modifier = Modifier.size(24.dp))
                    }
                }
                if (active != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    val letter = active.name.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "G"
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { onDismiss() }.padding(horizontal = 18.dp, vertical = 10.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(42.dp).clip(CircleShape).background(Color(0xFF1A5A4A))) {
                            if (!active.avatarUrl.isNullOrBlank()) {
                                AsyncImage(model = active.avatarUrl, contentDescription = active.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            } else {
                                Text(letter, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(active.name, color = primaryFg, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (active.handle.isNotBlank()) {
                                Text(active.handle, color = secondaryFg, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (manageMode) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Удалить", tint = Color(0xFFFF453A), modifier = Modifier.size(20.dp).clickable { onRemove(active.id) })
                        } else {
                            Icon(Icons.Rounded.Check, contentDescription = "Активен", tint = Color(0xFF3EA6FF), modifier = Modifier.size(21.dp))
                        }
                    }
                }
                if (others.isNotEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).height(0.8.dp).background(divCol))
                    Text("Другие аккаунты", color = primaryFg, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp))
                    others.forEach { acc ->
                        val letter = acc.name.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "G"
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { onSelect(acc.id) }.padding(horizontal = 18.dp, vertical = 10.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(38.dp).clip(CircleShape).background(Color(0xFFD81B60))) {
                                if (!acc.avatarUrl.isNullOrBlank()) {
                                    AsyncImage(model = acc.avatarUrl, contentDescription = acc.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                } else {
                                    Text(letter, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                }
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(acc.name, color = primaryFg, fontWeight = FontWeight.Medium, fontSize = 15.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (acc.handle.isNotBlank()) {
                                    Text(acc.handle, color = secondaryFg, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (manageMode) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Удалить", tint = Color(0xFFFF453A), modifier = Modifier.size(20.dp).clickable { onRemove(acc.id) })
                            }
                        }
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).height(0.8.dp).background(divCol))
                Text(
                    text = "Добавить аккаунт",
                    color = primaryFg,
                    fontSize = 15.5.sp,
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onAdd).padding(horizontal = 18.dp, vertical = 11.dp)
                )
                if (accounts.isNotEmpty()) {
                    Text(
                        text = if (manageMode) "Готово" else "Управление аккаунтами",
                        color = if (manageMode) Color(0xFF3EA6FF) else primaryFg,
                        fontSize = 15.5.sp,
                        modifier = Modifier.fillMaxWidth().clickable { manageMode = !manageMode }.padding(horizontal = 18.dp, vertical = 11.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun YouTubeChoiceDialog(
    title: String,
    options: List<Pair<String, String>>,
    selectedId: String,
    isLight: Boolean,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val bg = if (isLight) Color.White else Color(0xFF1C1D20)
    val primaryFg = if (isLight) Color(0xFF121316) else Color(0xFFF3F4F6)
    val selBg = if (isLight) Color(0xFF141518) else Color(0xFFFFFFFF)
    val selFg = if (isLight) Color(0xFFFFFFFF) else Color(0xFF121316)
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(24.dp), color = bg, modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                Text(title, color = primaryFg, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
                options.forEach { (id, label) ->
                    val sel = id == selectedId
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (sel) selBg else Color.Transparent)
                            .tvClickable(shape = RoundedCornerShape(14.dp), scaleOnFocus = 1.015f, borderWidth = 1.8.dp) {
                                NothingHaptics.tick()
                                onSelect(id)
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Text(label, color = if (sel) selFg else primaryFg, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, fontSize = 14.5.sp)
                        if (sel) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = selFg, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun YtValueRow(title: String, value: String, primaryFg: Color, secondaryFg: Color, onClick: () -> Unit) {
    val isActiveVal = value != "Выкл" && value != "Откл." && value != "Отключено"
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .tvClickable(shape = RoundedCornerShape(14.dp), scaleOnFocus = 1.015f, borderWidth = 1.8.dp) {
                NothingHaptics.tick()
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(title, color = primaryFg, fontWeight = FontWeight.Medium, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(value, color = secondaryFg, fontSize = 13.sp)
                Spacer(modifier = Modifier.width(4.dp))
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = secondaryFg, modifier = Modifier.size(18.dp))
            }
        }
        SettingInlinePreview(title = title, active = isActiveVal, valueText = value, accent = NothingColors.Red, isLight = NothingColors.isLightTheme)
    }
}

@Composable
private fun GroupLabel(title: String, color: Color, isYtMode: Boolean) {
    val isLight = NothingColors.isLightTheme
    if (isYtMode) {
        Text(
            text = title,
            color = color,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 7.dp)
        )
    } else {
        Text(
            text = title.uppercase(Locale.getDefault()),
            color = if (isLight) Color(0xFF4B4D54) else Color(0xFFE6E7EA),
            fontWeight = FontWeight.ExtraBold,
            fontSize = 11.5.sp,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 8.dp)
        )
    }
}

@Composable
private fun AdaptiveGroupContainer(isYtMode: Boolean, isLight: Boolean, content: @Composable ColumnScope.() -> Unit) {
    if (isYtMode) Column(modifier = Modifier.fillMaxWidth(), content = content)
    else InsetGroupCard(isLight, content)
}

@Composable
private fun AdaptiveDivider(isYtMode: Boolean, isLight: Boolean, indented: Boolean = true) {
    if (isYtMode) Box(modifier = Modifier.fillMaxWidth().height(0.6.dp).background(if (isLight) Color(0xFFE5E5E5) else Color(0xFF242424)))
    else InsetDivider(isLight, indented)
}

@Composable
private fun InsetGroupCard(isLight: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val fill = if (isLight) Color(0xFFFFFFFF) else Color(0xFF1C1D20)
    val rim = if (isLight) BorderStroke(0.6.dp, Color(0xFFE6E6E2)) else null
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = fill,
        border = rim,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
private fun InsetDivider(isLight: Boolean, indented: Boolean = true) {
    Box(modifier = Modifier.fillMaxWidth().padding(start = if (indented) 62.dp else 16.dp, end = 16.dp).height(0.6.dp).background(if (isLight) Color(0xFFE8E8E4) else Color(0xFF2B2D31)))
}

@Composable
private fun AdaptiveNavRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String? = null,
    value: String? = null,
    valueTint: Color? = null,
    isYtMode: Boolean,
    primaryFg: Color,
    secondaryFg: Color,
    isLight: Boolean,
    onClick: () -> Unit
) {
    val resolvedValTint = valueTint ?: secondaryFg
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .tvClickable(shape = RoundedCornerShape(14.dp), scaleOnFocus = 1.015f, borderWidth = 1.8.dp) { NothingHaptics.tick(); onClick() }
            .padding(horizontal = 14.dp, vertical = 11.5.dp)
    ) {
        if (isYtMode) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = primaryFg,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(NothingColors.ButtonIdleBg)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = NothingColors.IconTint,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(modifier = Modifier.width(13.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = primaryFg, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp, letterSpacing = (-0.2).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(1.5.dp))
                Text(subtitle, color = secondaryFg, fontSize = 11.8.sp, lineHeight = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (!value.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(value, color = resolvedValTint, fontSize = 13.sp, maxLines = 1, softWrap = false)
        }
        Spacer(modifier = Modifier.width(4.dp))
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = secondaryFg.copy(alpha = 0.55f), modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun AdaptiveSwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    primaryFg: Color,
    secondaryFg: Color,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .tvClickable(shape = RoundedCornerShape(14.dp), scaleOnFocus = 1.015f, borderWidth = 1.8.dp) {
                NothingHaptics.tick()
                onCheckedChange(!checked)
            }
            .padding(horizontal = 16.dp, vertical = 11.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(title, color = primaryFg, fontWeight = FontWeight.Medium, fontSize = 15.sp)
                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(subtitle, color = secondaryFg, fontSize = 12.5.sp, lineHeight = 16.5.sp)
                }
            }
            com.nothingtube.app.ui.components.IosSwitch(
                checked = checked,
                onCheckedChange = { NothingHaptics.tick(); onCheckedChange(it) },
                checkedTrackColor = Color(0xFF34C759)
            )
        }
        SettingInlinePreview(title = title, active = checked, accent = accent, isLight = NothingColors.isLightTheme)
    }
}

@Composable
private fun AdaptiveActionRow(title: String, subtitle: String, actionLabel: String, primaryFg: Color, secondaryFg: Color, isLight: Boolean, onAction: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp)
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = primaryFg, fontWeight = FontWeight.Medium, fontSize = 14.5.sp)
            Spacer(modifier = Modifier.height(2.dp))
            Text(subtitle, color = secondaryFg, fontSize = 12.sp, lineHeight = 15.5.sp)
        }
        Box(
            modifier = Modifier
                .tvFocusOutline(shape = CircleShape, scaleOnFocus = 1.05f, borderWidth = 1.8.dp)
                .clip(CircleShape)
                .background(if (isLight) Color(0xFFE9E9E6) else Color(0xFF28292E))
                .bounceClickable(scaleDown = 0.94f, onClick = onAction)
                .padding(horizontal = 14.dp, vertical = 7.dp)
        ) {
            Text(actionLabel, color = primaryFg, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun AdaptiveChip(label: String, selected: Boolean, accent: Color, isLight: Boolean, isYtMode: Boolean, onClick: () -> Unit) {
    val bg = when {
        selected && !isYtMode -> NothingColors.ButtonBg
        selected && isLight -> Color(0xFF141518)
        selected -> Color(0xFFFFFFFF)
        !isYtMode && NothingColors.isButtonsColored -> NothingColors.ButtonIdleBg
        isLight -> Color(0xFFE9E9E6)
        else -> Color(0xFF25262A)
    }
    val fg = when {
        selected && !isYtMode -> NothingColors.ButtonFg
        selected && isLight -> Color(0xFFFFFFFF)
        selected -> Color(0xFF121316)
        isLight -> Color(0xFF1C1D20)
        else -> Color(0xFFD0D2D8)
    }
    val chipShape = if (isYtMode) RoundedCornerShape(8.dp) else CircleShape
    Box(
        modifier = Modifier
            .tvFocusOutline(shape = chipShape, scaleOnFocus = 1.05f, borderWidth = 1.8.dp)
            .clip(chipShape)
            .background(bg)
            .bounceClickable(scaleDown = 0.95f, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(label, color = fg, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, fontSize = 13.sp, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun SettingsPremiumHeroCard(
    isLoggedIn: Boolean,
    activeAccount: SavedGoogleAccount?,
    accent: Color,
    isLight: Boolean,
    onClick: () -> Unit
) {
    val stats by UsageStatsManager.stats.collectAsState()
    val myCode by com.nothingtube.app.data.SocialFriendsManager.myFriendCode.collectAsState()
    val aclEntries by com.nothingtube.app.data.DevModeManager.userAcl.collectAsState()
    val devUnlocked by com.nothingtube.app.data.DevModeManager.isUnlocked.collectAsState()
    val artTheme by UiStyleManager.parallaxArtTheme.collectAsState()
    val displayName = activeAccount?.name?.takeIf { it.isNotBlank() } ?: if (isLoggedIn) "Аккаунт Google" else "Гость"
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val cleanHandle = activeAccount?.handle?.trim()?.takeIf {
        it.isNotBlank() && !it.contains("@gmail.", true) && !it.contains("@mail.", true) && !it.contains("@yandex.", true) && !it.contains("@icloud.", true)
    }
    val subLine = cleanHandle ?: if (isLoggedIn) "Единый профиль Google" else "Нажми, чтобы войти в Google"
    val heroBadge = remember(activeAccount, myCode, aclEntries, devUnlocked) {
        activeAccount?.handle?.let { com.nothingtube.app.data.DevModeManager.resolveCustomBadgeForAuthor(it) }
            ?: activeAccount?.name?.let { com.nothingtube.app.data.DevModeManager.resolveCustomBadgeForAuthor(it) }
            ?: myCode.takeIf { it.length == 6 }?.let { com.nothingtube.app.data.DevModeManager.resolveCustomBadgeForAuthor("USR$it") }
            ?: com.nothingtube.app.data.YouTubeInteractionsApi.currentClientBadgeType()
    }
    val shape = RoundedCornerShape(26.dp)
    val heroBg = if (isLight) Color(0xFFE6E6E2) else Color(0xFFE2E3E0)
    val heroInk = Color(0xFF121316)
    val heroSub = Color(0xFF52545C)
    Surface(
        shape = shape,
        color = heroBg,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .bounceClickable(scaleDown = 0.985f, onClick = onClick)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(54.dp)) {
                    AvatarShapePreview(shapeId = "cookie", color = Color.White, modifier = Modifier.fillMaxSize())
                    com.nothingtube.app.ui.components.YouTubeAvatar(
                        name = displayName,
                        avatarUrl = activeAccount?.avatarUrl,
                        size = 42.dp,
                        fontSize = 17.sp
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Привет, $displayName",
                            color = heroInk,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp,
                            letterSpacing = (-0.4).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        com.nothingtube.app.ui.components.PremiumCommentBadge(badgeSpec = heroBadge)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (myCode.length == 6) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .clickable {
                                        clipboard.setText(androidx.compose.ui.text.AnnotatedString(myCode))
                                        NothingHaptics.confirm()
                                        com.nothingtube.app.ui.components.GlassToastManager.show("ID $myCode скопирован")
                                    }
                                    .padding(horizontal = 9.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "ID $myCode",
                                    color = heroInk,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        Text(
                            text = subLine,
                            color = heroSub,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = heroSub,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(15.dp))
                        .background(Color(0x99FFFFFF))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text("В приложении", color = heroSub, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    Text(UsageStatsManager.formatDurationRu(stats.totalAppSec), color = heroInk, fontWeight = FontWeight.ExtraBold, fontSize = 14.5.sp)
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(15.dp))
                        .background(Color(0x99FFFFFF))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text("Без рекламы", color = heroSub, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    Text(UsageStatsManager.formatDurationRu(stats.sponsorSavedSec), color = Color(0xFF1B8A3D), fontWeight = FontWeight.ExtraBold, fontSize = 14.5.sp)
                }
            }
        }
    }
}

@Composable
private fun AuroraScenePickerCard(
    accent: Color,
    isLight: Boolean,
    hasCustomWall: Boolean,
    onSelected: (String) -> Unit
) {
    val activeArt by UiStyleManager.parallaxArtTheme.collectAsState()
    val scenes = remember {
        listOf(
            "obsidian" to "Обсидиан",
            "aurora" to "Сияние",
            "nocturnal" to "Токио",
            "alpine" to "Альпы",
            "crimson" to "Рубин",
            "custom_4k" to "Космос"
        )
    }
    InsetGroupCard(isLight) {
        LazyRow(
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(scenes, key = { "sc_${it.first}" }) { (id, title) ->
                val selected = !hasCustomWall && activeArt == id
                val cardShape = RoundedCornerShape(15.dp)
                Box(
                    modifier = Modifier
                        .width(86.dp)
                        .height(108.dp)
                        .clip(cardShape)
                        .border(
                            width = if (selected) 2.dp else 0.8.dp,
                            color = if (selected) accent else if (isLight) Color(0xFFD5DAE6) else Color(0x28FFFFFF),
                            shape = cardShape
                        )
                        .bounceClickable(scaleDown = 0.94f) {
                            NothingHaptics.tick()
                            UiStyleManager.setParallaxArtTheme(id)
                            UiStyleManager.setCustomTopGlow(true)
                            AppSettings.setTopGlowEnabled(true)
                            onSelected(title)
                        }
                ) {
                    com.nothingtube.app.ui.components.PremiumAuroraBackdrop(
                        artTheme = id,
                        accent = accent,
                        isLight = isLight,
                        liteMode = true,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(if (isLight) Color(0xCCFFFFFF) else Color(0x99000000))
                            .padding(vertical = 5.dp, horizontal = 6.dp)
                    ) {
                        Text(
                            text = title,
                            color = if (isLight) Color(0xFF111318) else Color.White,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 11.sp,
                            maxLines = 1,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

private data class ExpressiveTileItem(
    val icon: ImageVector,
    val title: String,
    val highlightDot: Boolean = false,
    val isLight: Boolean,
    val onClick: () -> Unit
)

@Composable
private fun ExpressiveSectionHeader(title: String, isLight: Boolean) {
    Text(
        text = title,
        color = if (isLight) Color(0xFF4B4D54) else Color(0xFFE8E9EC),
        fontWeight = FontWeight.ExtraBold,
        fontSize = 11.5.sp,
        letterSpacing = 0.85.sp,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
    )
}

@Composable
private fun ExpressiveProfileTopBar(
    appVersion: String,
    isLoggedIn: Boolean,
    activeAccount: SavedGoogleAccount?,
    hasUpdate: Boolean,
    searchActive: Boolean,
    isLight: Boolean,
    onClickProfile: () -> Unit,
    onClickUpdate: () -> Unit,
    onClickCustomize: () -> Unit,
    onToggleSearch: () -> Unit,
    onOpenDevConsole: () -> Unit,
    onOpenBadgeShop: () -> Unit
) {
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val myCode by com.nothingtube.app.data.SocialFriendsManager.myFriendCode.collectAsState()
    val aclEntries by com.nothingtube.app.data.DevModeManager.userAcl.collectAsState()
    val devUnlocked by com.nothingtube.app.data.DevModeManager.isUnlocked.collectAsState()
    val displayName = activeAccount?.name?.takeIf { it.isNotBlank() } ?: if (isLoggedIn) "Аккаунт Google" else "Гость"
    val badgeSpec = remember(activeAccount, myCode, aclEntries, devUnlocked) {
        activeAccount?.handle?.let { com.nothingtube.app.data.DevModeManager.resolveCustomBadgeForAuthor(it) }
            ?: activeAccount?.name?.let { com.nothingtube.app.data.DevModeManager.resolveCustomBadgeForAuthor(it) }
            ?: myCode.takeIf { it.length == 6 }?.let { com.nothingtube.app.data.DevModeManager.resolveCustomBadgeForAuthor("USR$it") }
            ?: if (devUnlocked) "dev" else null
    }
    val barBg = if (isLight) Color(0xFFFFFFFF) else Color(0xFF1C1D20)
    val btnBg = if (isLight) Color(0xFFE9E9E6) else Color(0xFF2B2D31)
    val primaryFg = if (isLight) Color(0xFF121316) else Color(0xFFF3F4F6)
    val secondaryFg = if (isLight) Color(0xFF5D6068) else Color(0xFF9B9EA6)

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = barBg,
        border = if (isLight) BorderStroke(0.6.dp, Color(0xFFE6E6E2)) else null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClickProfile)
                .padding(horizontal = 12.dp, vertical = 11.dp)
        ) {
            com.nothingtube.app.ui.components.YouTubeAvatar(
                name = displayName,
                avatarUrl = activeAccount?.avatarUrl,
                size = 44.dp,
                fontSize = 18.sp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = displayName,
                        color = primaryFg,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        letterSpacing = (-0.3).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!badgeSpec.isNullOrBlank()) {
                        com.nothingtube.app.ui.components.PremiumCommentBadge(
                            badgeSpec = badgeSpec,
                            modifier = Modifier.clickable {
                                NothingHaptics.tick()
                                if (devUnlocked) onOpenDevConsole() else onOpenBadgeShop()
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (myCode.length == 6) {
                        Text(
                            text = myCode,
                            color = secondaryFg,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp,
                            modifier = Modifier.clickable {
                                clipboard.setText(androidx.compose.ui.text.AnnotatedString(myCode))
                                NothingHaptics.confirm()
                                com.nothingtube.app.ui.components.GlassToastManager.show("ID $myCode скопирован")
                            }
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (hasUpdate) Color(0xFF34C759) else if (isLight) Color(0xFF141518) else Color(0xFFE5E6E3))
                            .clickable(onClick = onClickUpdate)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (hasUpdate) "Обнова" else "v$appVersion",
                            color = if (hasUpdate) Color.White else if (isLight) Color.White else Color(0xFF121316),
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(NothingColors.ButtonIdleBg)
                        .bounceClickable(scaleDown = 0.92f, onClick = onClickCustomize)
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = "Панели", tint = NothingColors.IconTint, modifier = Modifier.size(18.dp))
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (searchActive) NothingColors.ButtonBg else NothingColors.ButtonIdleBg)
                        .bounceClickable(scaleDown = 0.92f, onClick = onToggleSearch)
                ) {
                    Icon(
                        imageVector = if (searchActive) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = "Поиск",
                        tint = if (searchActive) NothingColors.ButtonFg else NothingColors.IconTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpressiveSettingsTileRow(
    left: ExpressiveTileItem,
    right: ExpressiveTileItem
) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        ExpressiveSettingsTileCard(left, Modifier.weight(1f))
        ExpressiveSettingsTileCard(right, Modifier.weight(1f))
    }
}

@Composable
private fun ExpressiveSettingsTileCard(
    item: ExpressiveTileItem,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(22.dp)
    val cardBg = if (item.isLight) Color(0xFFFFFFFF) else Color(0xFF1C1D20)
    val iconWell = NothingColors.ButtonIdleBg
    val fg = if (item.isLight) Color(0xFF121316) else Color(0xFFF2F3F5)
    Surface(
        shape = shape,
        color = cardBg,
        border = if (item.isLight) BorderStroke(0.6.dp, Color(0xFFE6E6E2)) else null,
        modifier = modifier
            .height(68.dp)
            .tvFocusOutline(shape = shape, scaleOnFocus = 1.03f, borderWidth = 1.8.dp)
            .clip(shape)
            .bounceClickable(scaleDown = 0.96f) {
                NothingHaptics.tick()
                item.onClick()
            }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(36.dp)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(iconWell)
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.title,
                        tint = NothingColors.IconTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (item.highlightDot) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF34C759))
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = item.title,
                color = fg,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                lineHeight = 16.5.sp,
                letterSpacing = (-0.2).sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SmoothSegmentedControl(
    options: List<Pair<String, String>>,
    selectedId: String,
    onSelect: (String) -> Unit
) {
    val isLight = NothingColors.isLightTheme
    val trackBg = if (isLight) Color(0xFFE9E9E6) else Color(0xFF25262A)
    val activeBg = NothingColors.ButtonBg
    val activeFg = NothingColors.ButtonFg
    val inactiveFg = if (isLight) Color(0xFF4B4D54) else Color(0xFFA8ABB3)
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(trackBg)
            .padding(4.dp)
    ) {
        options.forEach { (id, label) ->
            val sel = id == selectedId
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(if (sel) activeBg else Color.Transparent)
                    .clickable {
                        if (!sel) NothingHaptics.tick()
                        onSelect(id)
                    }
                    .padding(vertical = 8.5.dp, horizontal = 4.dp)
            ) {
                Text(
                    text = label,
                    color = if (sel) activeFg else inactiveFg,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ExpressiveAppearancePreviewCard(
    previewMode: String,
    onChangeMode: (String) -> Unit,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    isLight: Boolean,
    feedStyle: String,
    compactCards: Boolean,
    navStyle: String,
    showDotGrid: Boolean,
    avatarShape: String,
    ambEnabled: Boolean,
    ambIntensity: Float,
    accentColor: Color
) {
    val frameBg = if (isLight) Color(0xFFF3F3F0) else Color(0xFF111214)
    val surfaceBg = if (isLight) Color.White else Color(0xFF1C1D20)
    val wellBg = if (isLight) Color(0xFFE9E9E6) else Color(0xFF2B2D31)
    val ink = if (isLight) Color(0xFF121316) else Color(0xFFF3F4F6)
    val sub = if (isLight) Color(0xFF5D6068) else Color(0xFF9B9EA6)
    val accentBtns by AppSettings.accentButtonsEnabled.collectAsState()
    val activePillBg = when {
        accentBtns -> accentColor
        isLight -> Color(0xFF141518)
        else -> Color.White
    }
    val activePillFg = when {
        accentBtns -> if (accentColor.luminance() > 0.62f) Color(0xFF121316) else Color.White
        isLight -> Color.White
        else -> Color(0xFF121316)
    }
    InsetGroupCard(isLight) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("feed" to "Лента", "player" to "Плеер").forEach { (id, lbl) ->
                        val sel = previewMode == id
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (sel) activePillBg else wellBg)
                                .clickable { NothingHaptics.tick(); onChangeMode(id) }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(lbl, color = if (sel) activePillFg else sub, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, fontSize = 12.sp)
                        }
                    }
                }
                Text(
                    text = if (expanded) "Скрыть" else "Показать превью",
                    color = sub,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { NothingHaptics.tick(); onToggleExpanded() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            AnimatedVisibility(visible = expanded, enter = expandVertically(tween(180)) + fadeIn(tween(150)), exit = shrinkVertically(tween(150)) + fadeOut(tween(120))) {
                Box(
                    modifier = Modifier
                        .padding(top = 10.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(frameBg)
                        .border(0.6.dp, if (isLight) Color(0xFFE0E0DC) else Color(0xFF2B2D31), RoundedCornerShape(18.dp))
                ) {
                    if (showDotGrid) {
                        Canvas(modifier = Modifier.matchParentSize()) {
                            val step = 14.dp.toPx()
                            val col = if (isLight) Color(0x16000000) else Color(0x1AFFFFFF)
                            var y = step / 2f
                            while (y < size.height) {
                                var x = step / 2f
                                while (x < size.width) {
                                    drawCircle(col, radius = 0.85.dp.toPx(), center = Offset(x, y))
                                    x += step
                                }
                                y += step
                            }
                        }
                    }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().padding(10.dp)
                    ) {
                        if (previewMode == "player") {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(92.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (ambEnabled) accentColor.copy(alpha = (0.18f + 0.25f * ambIntensity).coerceIn(0.15f, 0.45f)) else Color(0xFF0A0B0D))
                                    .padding(if (ambEnabled) 5.dp else 0.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(Color(0xFF14161B))
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.size(30.dp).clip(CircleShape).background(Color(0xCCFFFFFF))
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color(0xFF121316), modifier = Modifier.size(18.dp))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .fillMaxWidth(0.55f)
                                            .height(2.5.dp)
                                            .background(accentColor)
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                AvatarShapePreview(shapeId = avatarShape, color = accentColor, modifier = Modifier.size(22.dp))
                                Box(modifier = Modifier.weight(1f).height(9.dp).clip(CircleShape).background(wellBg))
                                Box(modifier = Modifier.width(56.dp).height(20.dp).clip(CircleShape).background(activePillBg))
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp)
                            ) {
                                Text("DETUBE+", color = ink, fontWeight = FontWeight.ExtraBold, fontSize = 11.5.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(20.dp).clip(CircleShape).background(wellBg)) {
                                        Icon(Icons.Rounded.Search, contentDescription = null, tint = ink, modifier = Modifier.size(11.dp))
                                    }
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(20.dp).clip(CircleShape).background(wellBg)) {
                                        Icon(Icons.Rounded.Tune, contentDescription = null, tint = ink, modifier = Modifier.size(11.dp))
                                    }
                                }
                            }
                            val isFullW = feedStyle == "youtube" && !compactCards
                            val cardShape = RoundedCornerShape(if (isFullW) 4.dp else 14.dp)
                            Surface(
                                shape = cardShape,
                                color = if (isFullW) Color.Transparent else surfaceBg,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (compactCards) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(6.dp)) {
                                        Box(modifier = Modifier.width(74.dp).height(42.dp).clip(RoundedCornerShape(8.dp)).background(wellBg))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                                            Box(modifier = Modifier.fillMaxWidth(0.88f).height(7.dp).clip(CircleShape).background(ink.copy(alpha = 0.78f)))
                                            Box(modifier = Modifier.fillMaxWidth(0.54f).height(5.dp).clip(CircleShape).background(sub.copy(alpha = 0.55f)))
                                        }
                                    }
                                } else {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Box(modifier = Modifier.fillMaxWidth().height(54.dp).background(wellBg))
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                            AvatarShapePreview(shapeId = avatarShape, color = accentColor, modifier = Modifier.size(20.dp))
                                            Spacer(modifier = Modifier.width(7.dp))
                                            Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
                                                Box(modifier = Modifier.fillMaxWidth(0.82f).height(6.5.dp).clip(CircleShape).background(ink.copy(alpha = 0.8f)))
                                                Box(modifier = Modifier.fillMaxWidth(0.48f).height(4.5.dp).clip(CircleShape).background(sub.copy(alpha = 0.55f)))
                                            }
                                        }
                                    }
                                }
                            }
                            when (navStyle) {
                                "youtube", "dock" -> {
                                    Row(
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(surfaceBg).padding(vertical = 6.dp)
                                    ) {
                                        listOf(Icons.Rounded.PlayArrow, Icons.Rounded.ChatBubbleOutline, Icons.Rounded.Download, Icons.Rounded.Person, Icons.Rounded.Tune).forEachIndexed { i, ic ->
                                            Icon(ic, contentDescription = null, tint = if (i == 0) ink else sub, modifier = Modifier.size(13.dp))
                                        }
                                    }
                                }
                                "glass" -> {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(surfaceBg.copy(alpha = 0.78f))
                                                .border(0.7.dp, Color(0x38FFFFFF), CircleShape)
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            listOf(Icons.Rounded.PlayArrow, Icons.Rounded.ChatBubbleOutline, Icons.Rounded.Download, Icons.Rounded.Person, Icons.Rounded.Tune).forEachIndexed { i, ic ->
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .clip(CircleShape)
                                                        .background(if (i == 0) accentColor.copy(alpha = 0.28f) else Color.Transparent)
                                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                                ) {
                                                    Icon(ic, contentDescription = null, tint = if (i == 0) Color.White else sub, modifier = Modifier.size(12.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                                "compact" -> {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.clip(CircleShape).background(surfaceBg).padding(horizontal = 12.dp, vertical = 5.dp)
                                        ) {
                                            listOf(Icons.Rounded.PlayArrow, Icons.Rounded.ChatBubbleOutline, Icons.Rounded.Download, Icons.Rounded.Person, Icons.Rounded.Tune).forEachIndexed { i, ic ->
                                                Icon(ic, contentDescription = null, tint = if (i == 0) accentColor else sub, modifier = Modifier.size(12.dp))
                                            }
                                        }
                                    }
                                }
                                else -> {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.clip(CircleShape).background(activePillBg).padding(horizontal = 10.dp, vertical = 5.dp)
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = activePillFg, modifier = Modifier.size(12.dp))
                                            Text("Главная", color = activePillFg, fontWeight = FontWeight.Bold, fontSize = 9.5.sp)
                                        }
                                        listOf(Icons.Rounded.ChatBubbleOutline, Icons.Rounded.Download, Icons.Rounded.Person, Icons.Rounded.Tune).forEach { ic ->
                                            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(24.dp).clip(RoundedCornerShape(8.dp)).background(surfaceBg)) {
                                                Icon(ic, contentDescription = null, tint = sub, modifier = Modifier.size(12.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSubPage(
    title: String,
    listState: LazyListState = rememberLazyListState(),
    isYtMode: Boolean,
    primaryFg: Color,
    isLight: Boolean,
    onBack: () -> Unit,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit
) {
    val ytBg = if (isLight) Color.White else Color(0xFF0F0F0F)
    val ytDiv = if (isLight) Color(0xFFE5E5E5) else Color(0xFF242424)
    val subListState = listState
    val showCompactTitle by remember {
        derivedStateOf {
            !isYtMode && (subListState.firstVisibleItemIndex > 0 || subListState.firstVisibleItemScrollOffset > 72)
        }
    }
    val adaptiveSub = com.nothingtube.app.ui.theme.rememberAdaptiveLayout()
    val subHPad = if (isYtMode) 0.dp else if (adaptiveSub.isSmallPhone) 12.dp else 16.dp
    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier.fillMaxSize().then(if (isYtMode) Modifier.background(ytBg).navigationBarsPadding() else Modifier)
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (adaptiveSub.isFoldOrTablet) Modifier.widthIn(max = adaptiveSub.settingsMaxWidthDp) else Modifier)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = if (isYtMode) 8.dp else 16.dp, vertical = 10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(if (isYtMode) 40.dp else 38.dp)
                    .tvFocusOutline(shape = CircleShape, scaleOnFocus = 1.08f, borderWidth = 2.dp)
                    .clip(CircleShape)
                    .then(if (isYtMode) Modifier else Modifier.background(if (isLight) Color(0xFFE9E9E6) else Color(0xFF1C1D20)))
                    .bounceClickable(scaleDown = 0.94f, onClick = onBack)
            ) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Назад", tint = primaryFg, modifier = Modifier.size(if (isYtMode) 22.dp else 19.dp))
            }
            if (isYtMode || showCompactTitle) {
                Text(title, color = primaryFg, fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = (-0.4).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (isYtMode) {
            Box(modifier = Modifier.fillMaxWidth().height(0.6.dp).background(ytDiv))
        }
        val hasMiniSub = LocalSettingsHasMiniPlayer.current
        val subBottomPad = when {
            adaptiveSub.useSideNavRail -> if (hasMiniSub) 124.dp else 36.dp
            isYtMode -> if (hasMiniSub) 156.dp else 44.dp
            else -> if (hasMiniSub) 264.dp else 168.dp
        }
        LazyColumn(
            state = subListState,
            contentPadding = PaddingValues(start = subHPad, end = subHPad, top = if (isYtMode) 8.dp else 2.dp, bottom = subBottomPad),
            verticalArrangement = Arrangement.spacedBy(if (isYtMode) 4.dp else 14.dp),
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            if (!isYtMode) {
                item(key = "expressive_sub_header") {
                    Text(
                        text = title,
                        color = primaryFg,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = if (adaptiveSub.isSmallPhone) 25.sp else 30.sp,
                        lineHeight = if (adaptiveSub.isSmallPhone) 29.sp else 34.sp,
                        letterSpacing = (-0.8).sp,
                        modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)
                    )
                }
            }
            content()
        }
    }
    }
}
