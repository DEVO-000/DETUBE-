package com.nothingtube.app.ui.player

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Reply
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nothingtube.app.data.AppSettings
import com.nothingtube.app.data.CommentItem
import com.nothingtube.app.data.NothingHaptics
import com.nothingtube.app.data.SubtitleOption
import com.nothingtube.app.data.YouTubeInteractionsApi
import com.nothingtube.app.ui.components.NothingPillTag
import com.nothingtube.app.ui.components.SmoothSegmentedControl
import com.nothingtube.app.ui.components.YouTubeAvatar
import com.nothingtube.app.ui.components.bounceClickable
import com.nothingtube.app.ui.theme.NothingColors
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.Page
import kotlin.math.roundToInt

private val YtLinkBlue = Color(0xFF58A6FF)
private val YtGreen = Color(0xFF30D158)
private val SheetRichTextRegex = Regex("((?:https?://|www\\.)[^\\s<>()]+)|(?<!\\d)(\\d{1,2}:\\d{2}(?::\\d{2})?)(?!\\d)|(#[\\p{L}\\p{N}_]+)")

@Composable
internal fun YouTubePlayerSettingsSheet(
    isFullscreen: Boolean,
    subPage: String,
    onSubPageChange: (String) -> Unit,
    isLocalFile: Boolean,
    usingExo: Boolean,
    qualitySummary: String,
    qualityOptions: List<Pair<String, String>>,
    selectedQualityId: String,
    onSelectQuality: (String) -> Unit,
    rateSummary: String,
    selectedRate: Float,
    onSelectRate: (Float) -> Unit,
    captionsSummary: String,
    captionsEnabled: Boolean,
    exoSubtitles: List<SubtitleOption>,
    selectedExoSubtitle: SubtitleOption?,
    onToggleWebCaptions: () -> Unit,
    onSelectExoSubtitle: (SubtitleOption?) -> Unit,
    autoSkipAds: Boolean,
    onToggleAutoSkipAds: (Boolean) -> Unit,
    aiEnhanceMode: String = "off",
    aiEnhanceStrength: Float = 0.75f,
    onSelectAiMode: (String) -> Unit = {},
    onChangeAiStrength: (Float) -> Unit = {},
    onOpenGestureZones: () -> Unit = {},
    onOpenPlayerCustomizer: () -> Unit = {},
    sleepMinutes: Int = 0,
    sleepEndMs: Long = 0L,
    onSelectSleepMinutes: (Int) -> Unit = {},
    audioTrackSummary: String = "Оригинал",
    onOpenAudioTracks: () -> Unit = {},
    onLockScreen: () -> Unit,
    onOpenRoadMode: () -> Unit,
    onOpenDownload: () -> Unit,
    onReloadStream: () -> Unit,
    onDismiss: () -> Unit
) {
    androidx.activity.compose.BackHandler {
        if (subPage != "main") onSubPageChange("main") else onDismiss()
    }
    val speeds = remember { listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f) }
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 88.dp.toPx() }
    val isYtMode = com.nothingtube.app.data.UiStyleManager.uiPreset.collectAsState().value == "youtube"
    val isLight = NothingColors.isLightTheme
    val rawAccent = NothingColors.Red
    val accent = remember(rawAccent, isLight, isYtMode) {
        if (isYtMode) Color(0xFF3EA6FF) else {
            val lum = rawAccent.luminance()
            when {
                !isLight && lum < 0.22f -> lerp(rawAccent, Color.White, 0.62f)
                isLight && lum > 0.78f -> lerp(rawAccent, Color(0xFF1A1A22), 0.55f)
                else -> rawAccent
            }
        }
    }
    val liteMode by AppSettings.liteModeEnabled.collectAsState()

    var dragPx by remember { mutableFloatStateOf(0f) }
    var isDraggingHandle by remember { mutableStateOf(false) }
    val animOffsetPx by animateFloatAsState(
        targetValue = dragPx,
        animationSpec = if (isDraggingHandle || liteMode) tween(0) else spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "settingsDragY"
    )
    val handleColor by animateColorAsState(
        targetValue = if (isDraggingHandle) accent else if (isLight) Color(0xFFBEBECA) else Color(0x55FFFFFF),
        animationSpec = tween(150),
        label = "settingsHandle"
    )
    val sheetFill = when {
        isYtMode && isLight -> Color.White
        isYtMode -> Color(0xFF212121)
        isLight -> Color(0xFFFFFFFF)
        else -> Color(0xFF1C1D20)
    }
    val sheetBorder = Brush.verticalGradient(
        listOf(accent.copy(alpha = 0.55f), if (isLight) NothingColors.Border else Color(0x18FFFFFF))
    )

    Box(
        contentAlignment = if (isFullscreen) Alignment.Center else Alignment.BottomCenter,
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x8A000000))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .statusBarsPadding()
            .then(if (isYtMode && !isFullscreen) Modifier else Modifier.navigationBarsPadding().padding(horizontal = 10.dp, vertical = 10.dp))
            .displayCutoutPadding()
    ) {
        Surface(
            shape = if (isYtMode && !isFullscreen) RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp) else RoundedCornerShape(24.dp),
            color = sheetFill,
            border = if (isYtMode || !isLight) null else BorderStroke(0.7.dp, NothingColors.BorderSubtle),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = if (isYtMode && !isFullscreen) 560.dp else 430.dp)
                .heightIn(max = if (isFullscreen) 340.dp else 480.dp)
                .graphicsLayer { translationY = animOffsetPx }
                .animateContentSize(animationSpec = spring(dampingRatio = 0.84f, stiffness = 360f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Column(
                modifier = Modifier
                    .then(if (isYtMode && !isFullscreen) Modifier.navigationBarsPadding() else Modifier)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(dismissThresholdPx) {
                            detectVerticalDragGestures(
                                onDragStart = { isDraggingHandle = true },
                                onDragEnd = {
                                    isDraggingHandle = false
                                    if (dragPx >= dismissThresholdPx) {
                                        NothingHaptics.tick()
                                        onDismiss()
                                    } else {
                                        dragPx = 0f
                                    }
                                },
                                onDragCancel = {
                                    isDraggingHandle = false
                                    dragPx = 0f
                                }
                            ) { change, dragAmount ->
                                change.consume()
                                dragPx = (dragPx + dragAmount).coerceAtLeast(0f)
                            }
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            NothingHaptics.tick()
                            onDismiss()
                        }
                        .padding(top = 4.dp, bottom = 10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(4.5.dp)
                            .clip(CircleShape)
                            .background(handleColor)
                    )
                }

                AnimatedContent(
                    targetState = subPage,
                    transitionSpec = {
                        val glide = CubicBezierEasing(0.18f, 1f, 0.3f, 1f)
                        val forward = targetState != "main"
                        if (forward) {
                            (slideInHorizontally(tween(220, easing = glide)) { it / 3 } + fadeIn(tween(180))) togetherWith
                                (slideOutHorizontally(tween(170, easing = glide)) { -it / 5 } + fadeOut(tween(130)))
                        } else {
                            (slideInHorizontally(tween(220, easing = glide)) { -it / 3 } + fadeIn(tween(180))) togetherWith
                                (slideOutHorizontally(tween(170, easing = glide)) { it / 5 } + fadeOut(tween(130)))
                        }
                    },
                    label = "ytSettingsPage"
                ) { page ->
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        if (page != "main") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .bounceClickable(scaleDown = 0.97f) { onSubPageChange("main") }
                                    .padding(horizontal = 4.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowBack,
                                    contentDescription = "Назад",
                                    tint = NothingColors.White,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = when (page) {
                                        "quality" -> "Качество"
                                        "ai" -> "Картинка"
                                        "network_quality" -> "Качество Wi-Fi / 4G"
                                        "sponsorblock" -> "SponsorBlock"
                                        "dpi" -> "Сеть и DPI"
                                        "speed" -> "Скорость"
                                        "subtitles" -> "Субтитры"
                                        "sleep" -> "Таймер сна"
                                        else -> "Дополнительно"
                                    },
                                    color = NothingColors.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                        }

                        when (page) {
                            "quality" -> {
                                qualityOptions.forEach { (id, lbl) ->
                                    YtOptionRow(
                                        label = lbl,
                                        selected = id == selectedQualityId,
                                        onClick = { onSelectQuality(id) }
                                    )
                                }
                            }
                            "ai" -> {
                                val modes = listOf(
                                    "off" to "Оригинал",
                                    "auto" to "Кино (глубокий контраст)",
                                    "sharp" to "Чёткость (резкость деталей)",
                                    "vivid" to "Насыщенный (живые цвета)"
                                )
                                modes.forEach { (id, lbl) ->
                                    YtOptionRow(
                                        label = lbl,
                                        selected = aiEnhanceMode == id,
                                        onClick = { onSelectAiMode(id) }
                                    )
                                }
                                AnimatedVisibility(
                                    visible = aiEnhanceMode != "off",
                                    enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                                    exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
                                ) {
                                    Column(modifier = Modifier.padding(top = 10.dp, start = 6.dp, end = 6.dp)) {
                                        Row(
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
                                        ) {
                                            Text(
                                                text = "Интенсивность",
                                                color = NothingColors.TextSecondary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = "${(aiEnhanceStrength * 100f).roundToInt()}%",
                                                color = NothingColors.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        Slider(
                                            value = aiEnhanceStrength,
                                            onValueChange = onChangeAiStrength,
                                            valueRange = 0.2f..1.0f,
                                            colors = SliderDefaults.colors(
                                                thumbColor = Color.White,
                                                activeTrackColor = accent,
                                                inactiveTrackColor = NothingColors.Border
                                            )
                                        )
                                    }
                                }
                                Text(
                                    text = "Обработка выполняется средствами GPU в реальном времени без искажения разрешения.",
                                    color = NothingColors.TextMuted,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                            "network_quality" -> {
                                val wifiQ = AppSettings.wifiQualityHeight.collectAsState().value
                                val mobQ = AppSettings.mobileQualityHeight.collectAsState().value
                                Text(
                                    text = "По Wi-Fi",
                                    color = NothingColors.TextSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                                listOf(0 to "Авто", 2160 to "4K (2160p)", 1440 to "2K (1440p)", 1080 to "1080p", 720 to "720p", 480 to "480p").forEach { (h, lbl) ->
                                    YtOptionRow(label = lbl, selected = wifiQ == h, onClick = { AppSettings.setWifiQualityHeight(h) })
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "По мобильной сети (4G/5G)",
                                    color = NothingColors.TextSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                                listOf(0 to "Авто", 1080 to "1080p", 720 to "720p", 480 to "480p", 360 to "360p", 240 to "240p").forEach { (h, lbl) ->
                                    YtOptionRow(label = lbl, selected = mobQ == h, onClick = { AppSettings.setMobileQualityHeight(h) })
                                }
                            }
                            "sponsorblock" -> {
                                val sbOn = AppSettings.sbEnabled.collectAsState().value
                                val sbCats = AppSettings.sbCategories.collectAsState().value
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text("Автопропуск SponsorBlock", color = NothingColors.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    com.nothingtube.app.ui.components.IosSwitch(
                                        checked = sbOn,
                                        onCheckedChange = { AppSettings.setSbEnabled(it) },
                                        checkedTrackColor = Color(0xFF34C759)
                                    )
                                }
                                listOf(
                                    "sponsor" to "Спонсоры и интеграции",
                                    "selfpromo" to "Самореклама",
                                    "intro" to "Интро и заставки",
                                    "outro" to "Аутро и концовка",
                                    "interaction" to "Просьбы о лайке/подписке",
                                    "preview" to "Повторы и тизеры",
                                    "filler" to "Оффтоп",
                                    "music_offtopic" to "Немузыкальные вставки"
                                ).forEach { (id, lbl) ->
                                    YtOptionRow(label = lbl, selected = sbOn && id in sbCats, onClick = { if (sbOn) AppSettings.toggleSbCategory(id) })
                                }
                            }
                            "dpi" -> {
                                val curDpi = AppSettings.dpiBypassMode.collectAsState().value
                                listOf(
                                    "off" to "Выкл (прямая сеть / VPN)",
                                    "native_byedpi" to "Автопилот без VPN"
                                ).forEach { (id, lbl) ->
                                    YtOptionRow(label = lbl, selected = (id == "off") == (curDpi == "off"), onClick = { AppSettings.setDpiBypassMode(id) })
                                }
                                Text(
                                    text = com.nothingtube.app.data.NothingDpiProxy.statusSummary(curDpi),
                                    color = NothingColors.TextMuted,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                            "speed" -> {
                                speeds.forEach { sp ->
                                    val lbl = if (sp == 1f) "Обычная (1x)" else "${sp}x"
                                    YtOptionRow(label = lbl, selected = selectedRate == sp, onClick = { onSelectRate(sp) })
                                }
                            }
                            "sleep" -> {
                                listOf(
                                    0 to "Выкл",
                                    10 to "10 минут",
                                    15 to "15 минут",
                                    30 to "30 минут",
                                    45 to "45 минут",
                                    60 to "60 минут",
                                    -1 to "В конце видео"
                                ).forEach { (mins, lbl) ->
                                    YtOptionRow(
                                        label = lbl,
                                        selected = sleepMinutes == mins,
                                        onClick = {
                                            onSelectSleepMinutes(mins)
                                            onDismiss()
                                        }
                                    )
                                }
                                Text(
                                    text = "За последние 10 секунд звук плавно затухнет, затем плеер встанет на паузу.",
                                    color = NothingColors.TextMuted,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                            "subtitles" -> {
                                if (!usingExo) {
                                    YtOptionRow(label = "Выкл", selected = !captionsEnabled, onClick = { if (captionsEnabled) onToggleWebCaptions() else onDismiss() })
                                    YtOptionRow(label = "Вкл", selected = captionsEnabled, onClick = { if (!captionsEnabled) onToggleWebCaptions() else onDismiss() })
                                } else {
                                    YtOptionRow(label = "Выкл", selected = selectedExoSubtitle == null, onClick = { onSelectExoSubtitle(null) })
                                    if (exoSubtitles.isEmpty()) {
                                        Text("Для этого видео субтитры недоступны", color = NothingColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp))
                                    } else {
                                        exoSubtitles.forEach { sub ->
                                            YtOptionRow(label = sub.label, selected = selectedExoSubtitle?.url == sub.url, onClick = { onSelectExoSubtitle(sub) })
                                        }
                                    }
                                }
                            }
                            "more" -> {
                                if (isYtMode) {
                                    val nightAudioOn = AppSettings.nightAudioEnabled.collectAsState().value
                                    if (!isLocalFile) {
                                        YtMenuRow(Icons.Rounded.Translate, "Звуковая дорожка", null, audioTrackSummary, true, onOpenAudioTracks)
                                    }
                                    YtMenuRow(Icons.Rounded.Timer, "Таймер сна", null, if (sleepMinutes == 0) "Выкл" else if (sleepMinutes == -1) "Конец видео" else "$sleepMinutes мин", true) { onSubPageChange("sleep") }
                                    YtMenuRow(Icons.Rounded.DarkMode, "Ночной режим звука", null, if (nightAudioOn) "Вкл" else "Выкл", false) { AppSettings.setNightAudioEnabled(!nightAudioOn) }
                                    YtMenuRow(Icons.Rounded.AutoAwesome, "Картинка", null, AppSettings.aiModeLabel(aiEnhanceMode), true) { onSubPageChange("ai") }
                                }
                                if (!isLocalFile) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .padding(horizontal = 8.dp, vertical = 6.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(YtGreen))
                                            Spacer(modifier = Modifier.width(14.dp))
                                            Column {
                                                Text("Автопропуск рекламы", color = NothingColors.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                                Text("SponsorBlock и интеграции", color = NothingColors.TextSecondary, fontSize = 11.sp)
                                            }
                                        }
                                        com.nothingtube.app.ui.components.IosSwitch(
                                            checked = autoSkipAds,
                                            onCheckedChange = onToggleAutoSkipAds,
                                            checkedTrackColor = Color(0xFF34C759)
                                        )
                                    }
                                    YtMenuRow(Icons.Rounded.Download, "Скачать видео", "Сохранить в MP4 для офлайна", "", false, onOpenDownload)
                                    YtMenuRow(Icons.Rounded.Lock, "Блокировка экрана", "Защита от случайных касаний", "", false, onLockScreen)
                                    YtMenuRow(Icons.Rounded.Refresh, "Перезагрузить поток", "Обновить качество и плеер", "", false, onReloadStream)
                                }
                            }
                            else -> {
                                val showQRow by AppSettings.playerShowQuality.collectAsState()
                                val showSpeedRow by AppSettings.playerShowSpeed.collectAsState()
                                val showSubsRow by AppSettings.playerShowSubtitles.collectAsState()
                                val showAiRow by AppSettings.playerShowAi.collectAsState()
                                val showNightRow by AppSettings.playerShowNightAudio.collectAsState()
                                val showLockRow by AppSettings.playerShowLock.collectAsState()
                                if (isYtMode) {
                                    if (!isLocalFile && showQRow && qualityOptions.isNotEmpty()) {
                                        YtMenuRow(Icons.Rounded.Tune, "Качество", null, qualitySummary, true) { onSubPageChange("quality") }
                                    }
                                    if (showSpeedRow) {
                                        YtMenuRow(Icons.Rounded.Speed, "Скорость воспроизведения", null, rateSummary, true) { onSubPageChange("speed") }
                                    }
                                    if (!isLocalFile && showSubsRow) {
                                        YtMenuRow(Icons.Rounded.ClosedCaption, "Субтитры", null, captionsSummary, true) { onSubPageChange("subtitles") }
                                    }
                                    if (showLockRow) {
                                        YtMenuRow(Icons.Rounded.Lock, "Блокировка экрана", null, "", false, onLockScreen)
                                    }
                                    YtMenuRow(Icons.Rounded.Headphones, "В дороге", "Фоновый звук с выкл. экраном", "", false, onOpenRoadMode)
                                    YtMenuRow(Icons.Rounded.Settings, "Ещё", null, "", true) { onSubPageChange("more") }
                                } else {
                                if (!isLocalFile && showQRow && qualityOptions.isNotEmpty()) {
                                    YtMenuRow(Icons.Rounded.Tune, "Качество", null, qualitySummary, true) { onSubPageChange("quality") }
                                }
                                val nightAudioOn = AppSettings.nightAudioEnabled.collectAsState().value
                                if (showAiRow) {
                                    YtMenuRow(
                                        icon = Icons.Rounded.AutoAwesome,
                                        title = "Картинка",
                                        subtitle = if (aiEnhanceMode != "off") "Интенсивность ${(aiEnhanceStrength * 100f).roundToInt()}%" else null,
                                        value = AppSettings.aiModeLabel(aiEnhanceMode),
                                        showArrow = true,
                                        onClick = { onSubPageChange("ai") }
                                    )
                                }
                                if (showSpeedRow) {
                                    YtMenuRow(Icons.Rounded.Speed, "Скорость", null, rateSummary, true) { onSubPageChange("speed") }
                                }
                                if (!isLocalFile) {
                                    if (showSubsRow) {
                                        YtMenuRow(Icons.Rounded.ClosedCaption, "Субтитры", null, captionsSummary, true) { onSubPageChange("subtitles") }
                                    }
                                    YtMenuRow(Icons.Rounded.Translate, "Звуковая дорожка", null, audioTrackSummary, true, onOpenAudioTracks)
                                }
                                if (showNightRow) {
                                    YtMenuRow(
                                        icon = Icons.Rounded.DarkMode,
                                        title = "Ночной режим звука",
                                        subtitle = if (nightAudioOn) "Выравнивание речи и пиков" else null,
                                        value = if (nightAudioOn) "Вкл" else "Выкл",
                                        showArrow = false,
                                        onClick = { AppSettings.setNightAudioEnabled(!nightAudioOn) }
                                    )
                                }
                                val sleepSummary = when {
                                    sleepMinutes == -1 -> "Конец видео"
                                    sleepMinutes > 0 && sleepEndMs > 0L -> {
                                        val remMin = (((sleepEndMs - System.currentTimeMillis()).coerceAtLeast(0L) + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
                                        "$remMin мин"
                                    }
                                    sleepMinutes > 0 -> "$sleepMinutes мин"
                                    else -> "Выкл"
                                }
                                YtMenuRow(
                                    icon = Icons.Rounded.Timer,
                                    title = "Таймер сна",
                                    subtitle = if (sleepMinutes != 0) "Плавное выключение видео" else null,
                                    value = sleepSummary,
                                    showArrow = true,
                                    onClick = { onSubPageChange("sleep") }
                                )
                                YtMenuRow(
                                    icon = Icons.Rounded.Headphones,
                                    title = "В дороге",
                                    subtitle = "Фоновый звук с выкл. экраном",
                                    value = "",
                                    showArrow = false,
                                    onClick = onOpenRoadMode
                                )
                                if (isLocalFile) {
                                    YtMenuRow(
                                        icon = Icons.Rounded.Lock,
                                        title = "Блокировка экрана",
                                        subtitle = "Защита от случайных касаний",
                                        value = "",
                                        showArrow = false,
                                        onClick = onLockScreen
                                    )
                                } else {
                                    YtMenuRow(Icons.Rounded.Settings, "Ещё", null, "", true) { onSubPageChange("more") }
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
private fun YtMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    value: String,
    showArrow: Boolean,
    onClick: () -> Unit
) {
    val isYtRow = com.nothingtube.app.data.UiStyleManager.uiPreset.collectAsState().value == "youtube"
    val isLight = NothingColors.isLightTheme
    val iconWell = if (isLight) Color(0xFFE9E9E6) else Color(0xFF2B2D31)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .bounceClickable(scaleDown = 0.98f, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 9.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            if (isYtRow) {
                Icon(imageVector = icon, contentDescription = title, tint = NothingColors.White, modifier = Modifier.size(21.dp))
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(34.dp).clip(CircleShape).background(iconWell)
                ) {
                    Icon(imageVector = icon, contentDescription = title, tint = NothingColors.White, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, color = NothingColors.White, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!subtitle.isNullOrBlank()) {
                    Text(text = subtitle, color = NothingColors.TextSecondary, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (value.isNotBlank()) {
                Text(text = value, color = NothingColors.TextSecondary, fontSize = 12.5.sp, maxLines = 1)
            }
            if (showArrow) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(imageVector = Icons.Rounded.ChevronRight, contentDescription = null, tint = NothingColors.TextSecondary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun YtOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val isLight = NothingColors.isLightTheme
    val selBg = if (isLight) Color(0xFF141518) else Color(0xFFFFFFFF)
    val selFg = if (isLight) Color.White else Color(0xFF121316)
    val rowBg by animateColorAsState(
        targetValue = if (selected) selBg else Color.Transparent,
        animationSpec = tween(160),
        label = "optRowBg"
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(rowBg)
            .bounceClickable(scaleDown = 0.98f, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text = label,
            color = if (selected) selFg else NothingColors.TextSecondary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 14.sp
        )
        if (selected) {
            Icon(imageVector = Icons.Rounded.Check, contentDescription = null, tint = selFg, modifier = Modifier.size(18.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun YouTubeCommentsSheet(
    videoUrl: String,
    comments: List<CommentItem>,
    totalCount: Int,
    isDisabled: Boolean,
    isLoading: Boolean,
    isLoadingMore: Boolean,
    hasMore: Boolean,
    errorText: String?,
    commentReactions: Map<String, Int>,
    isFullscreen: Boolean = false,
    belowVideoPortrait: Boolean = true,
    videoAuthorAvatarUrl: String? = null,
    videoAuthorName: String = "",
    onReactComment: (String, Int) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onOpenAuthorChannel: (String?, String, String?) -> Unit,
    onSeekTimestamp: ((Float) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    androidx.activity.compose.BackHandler(onBack = onDismiss)
    val scope = rememberCoroutineScope()
    val config = LocalConfiguration.current
    val density = LocalDensity.current
    val videoHeightDp = (config.screenWidthDp * 9f / 16f).dp
    val dismissThresholdPx = with(density) { 96.dp.toPx() }
    val isLight = NothingColors.isLightTheme
    val accent = NothingColors.Red
    val liteMode by AppSettings.liteModeEnabled.collectAsState()

    var rawDragPx by remember { mutableFloatStateOf(0f) }
    var isDraggingHandle by remember { mutableStateOf(false) }
    val animatedOffsetPx by animateFloatAsState(
        targetValue = rawDragPx,
        animationSpec = if (isDraggingHandle || liteMode) tween(0) else spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "commentsDragY"
    )
    val handleColor by animateColorAsState(
        targetValue = if (isDraggingHandle) accent else if (isLight) Color(0xFFBEBECA) else Color(0x55FFFFFF),
        animationSpec = tween(150),
        label = "commentsHandle"
    )

    var sortMode by remember(videoUrl) { mutableStateOf("top") }
    var newestComments by remember(videoUrl) { mutableStateOf<List<CommentItem>?>(null) }
    var newestNextPage by remember(videoUrl) { mutableStateOf<Page?>(null) }
    var newestLoading by remember(videoUrl) { mutableStateOf(false) }
    var newestLoadingMore by remember(videoUrl) { mutableStateOf(false) }
    var expandedReplies by remember(videoUrl) { mutableStateOf(emptyMap<String, List<CommentItem>>()) }
    var replyNextPages by remember(videoUrl) { mutableStateOf(emptyMap<String, Page?>()) }
    var loadingReplies by remember(videoUrl) { mutableStateOf(emptySet<String>()) }
    var openReplyIds by remember(videoUrl) { mutableStateOf(emptySet<String>()) }
    var localPostedComments by remember(videoUrl) { mutableStateOf(emptyList<CommentItem>()) }
    var draftComment by remember(videoUrl) { mutableStateOf("") }
    var replyTarget by remember(videoUrl) { mutableStateOf<CommentItem?>(null) }
    var replyParentId by remember(videoUrl) { mutableStateOf<String?>(null) }
    var postingComment by remember(videoUrl) { mutableStateOf(false) }
    var postStatusText by remember(videoUrl) { mutableStateOf<String?>(null) }
    var postStatusError by remember(videoUrl) { mutableStateOf(false) }

    LaunchedEffect(sortMode, videoUrl) {
        if (sortMode == "newest" && newestComments == null && !newestLoading) {
            newestLoading = true
            try {
                val res = YouTubeInteractionsApi.loadNewestComments(videoUrl)
                newestComments = res?.items ?: emptyList()
                newestNextPage = res?.nextPage
            } catch (_: Throwable) {
                newestComments = emptyList()
            } finally {
                newestLoading = false
            }
        }
    }

    val allComments = remember(localPostedComments, comments) {
        localPostedComments + comments.filter { c -> localPostedComments.none { it.id == c.id } }
    }
    val newestCombined = remember(localPostedComments, newestComments) {
        val base = newestComments.orEmpty()
        localPostedComments + base.filter { c -> localPostedComments.none { it.id == c.id } }
    }
    val displayedComments = remember(allComments, newestCombined, sortMode) {
        when (sortMode) {
            "newest" -> newestCombined
            "popular" -> allComments.sortedByDescending { it.likeCount }
            else -> allComments
        }
    }

    val isYtComments = com.nothingtube.app.data.UiStyleManager.uiPreset.collectAsState().value == "youtube"
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val navBottomPx = WindowInsets.navigationBars.getBottom(density)
    val imeOpen = imeBottomPx > 0
    val bottomInsetDp = with(density) { maxOf(imeBottomPx, navBottomPx).toDp() }
    val isLandscapeSheet = isFullscreen || config.screenWidthDp > config.screenHeightDp
    val attachBelowVideo = !isLandscapeSheet && belowVideoPortrait
    val portraitTopPad = if (imeOpen) {
        val availH = config.screenHeightDp.dp - bottomInsetDp
        minOf(videoHeightDp, (availH - 220.dp).coerceAtLeast(12.dp))
    } else videoHeightDp
    val sideDrawerWidth = (config.screenWidthDp * 0.48f).dp.coerceIn(310.dp, 430.dp)
    val sheetFill = when {
        isYtComments && isLight -> Color.White
        isYtComments -> Color(0xFF0F0F0F)
        isLight -> Color(0xFFF3F3F0)
        else -> Color(0xFF111214)
    }
    val tileFill = if (isYtComments) Color.Transparent else if (isLight) Color.White else Color(0xFF1C1D20)
    val controlWell = if (isLight) Color(0xFFE9E9E6) else Color(0xFF2B2D31)
    val accentBtns by AppSettings.accentButtonsEnabled.collectAsState()
    val liveAccent = com.nothingtube.app.ui.components.rememberLiquidGlassAccentColor()
    val expActiveBg = when {
        accentBtns -> liveAccent
        isLight -> Color(0xFF141518)
        else -> Color.White
    }
    val expActiveFg = when {
        accentBtns -> if (liveAccent.luminance() > 0.62f) Color(0xFF121316) else Color.White
        isLight -> Color.White
        else -> Color(0xFF121316)
    }
    val tileBorder = Color.Transparent

    Box(
        contentAlignment = if (isLandscapeSheet) Alignment.CenterEnd else Alignment.BottomCenter,
        modifier = Modifier
            .fillMaxSize()
            .then(
                when {
                    isLandscapeSheet -> Modifier
                        .background(Color(0x52000000))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismiss
                        )
                        .displayCutoutPadding()
                        .padding(
                            top = 8.dp,
                            end = 8.dp,
                            bottom = bottomInsetDp + 8.dp
                        )
                    attachBelowVideo -> Modifier
                        .statusBarsPadding()
                        .padding(top = portraitTopPad, bottom = bottomInsetDp)
                    else -> Modifier
                        .background(Color(0x99000000))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismiss
                        )
                        .statusBarsPadding()
                        .displayCutoutPadding()
                        .padding(
                            top = if (imeOpen) 12.dp else 44.dp,
                            start = 10.dp,
                            end = 10.dp,
                            bottom = if (imeOpen) (bottomInsetDp + 6.dp) else (bottomInsetDp + 18.dp)
                        )
                }
            )
    ) {
        Surface(
            shape = when {
                isLandscapeSheet -> RoundedCornerShape(22.dp)
                attachBelowVideo -> RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
                else -> RoundedCornerShape(26.dp)
            },
            color = sheetFill,
            border = if (isYtComments || !isLight) null else BorderStroke(0.7.dp, Color(0xFFE6E6E2)),
            modifier = Modifier
                .then(if (isLandscapeSheet) Modifier.width(sideDrawerWidth).fillMaxHeight() else Modifier.fillMaxWidth().widthIn(max = 580.dp).then(if (attachBelowVideo || imeOpen) Modifier.fillMaxHeight() else Modifier.fillMaxHeight(0.84f)))
                .graphicsLayer { translationY = if (isLandscapeSheet) 0f else animatedOffsetPx }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(dismissThresholdPx) {
                            detectVerticalDragGestures(
                                onDragStart = { isDraggingHandle = true },
                                onDragEnd = {
                                    isDraggingHandle = false
                                    if (rawDragPx >= dismissThresholdPx) {
                                        NothingHaptics.tick()
                                        onDismiss()
                                    } else {
                                        rawDragPx = 0f
                                    }
                                },
                                onDragCancel = {
                                    isDraggingHandle = false
                                    rawDragPx = 0f
                                }
                            ) { change, dragAmount ->
                                change.consume()
                                rawDragPx = (rawDragPx + dragAmount).coerceAtLeast(0f)
                            }
                        }
                ) {
                    if (!isLandscapeSheet) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    NothingHaptics.tick()
                                    onDismiss()
                                }
                                .padding(top = 10.dp, bottom = 6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(44.dp)
                                    .height(4.5.dp)
                                    .clip(CircleShape)
                                    .background(handleColor)
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = if (isLandscapeSheet) 6.dp else 8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Комментарии",
                                color = NothingColors.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp
                            )
                            if (totalCount > 0) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(tileFill)
                                        .border(0.8.dp, tileBorder, CircleShape)
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = YouTubeInteractionsApi.formatShortCount(totalCount.toLong()),
                                        color = NothingColors.TextSecondary,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(tileFill)
                                .border(0.8.dp, tileBorder, CircleShape)
                                .bounceClickable(scaleDown = 0.90f, onClick = onDismiss)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Закрыть",
                                tint = NothingColors.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (!isDisabled && comments.isNotEmpty() && !imeOpen) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, bottom = 8.dp)
                            .clip(CircleShape)
                            .background(if (isLight) Color(0xFFE9E9E6) else Color(0xFF1C1D20))
                            .padding(4.dp)
                    ) {
                        listOf("top" to "Интересные", "newest" to "Новые", "popular" to "Популярные").forEach { (id, lbl) ->
                            val sel = sortMode == id
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .background(if (sel) expActiveBg else Color.Transparent)
                                    .clickable {
                                        NothingHaptics.tick()
                                        sortMode = id
                                    }
                                    .padding(vertical = if (isLandscapeSheet) 5.5.dp else 8.dp)
                            ) {
                                Text(
                                    text = lbl,
                                    color = if (sel) expActiveFg else NothingColors.TextSecondary,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = if (isLandscapeSheet) 11.5.sp else 12.5.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }


                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    isDisabled -> {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(24.dp)) {
                            Text("Комментарии отключены автором", color = NothingColors.TextSecondary, fontSize = 14.sp)
                        }
                    }
                    (isLoading && comments.isEmpty()) || (sortMode == "newest" && newestLoading && newestCombined.isEmpty()) -> {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            CircularProgressIndicator(color = accent, strokeWidth = 2.5.dp, modifier = Modifier.size(30.dp))
                        }
                    }
                    errorText != null && comments.isEmpty() -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxSize().padding(24.dp)
                        ) {
                            Text(errorText, color = accent, fontSize = 13.sp)
                            Spacer(modifier = Modifier.height(12.dp))
                            NothingPillTag(text = "Повторить", accent = true, onClick = onRetry)
                        }
                    }
                    displayedComments.isEmpty() -> {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(24.dp)) {
                            Text("Комментариев пока нет", color = NothingColors.TextMuted, fontSize = 14.sp)
                        }
                    }
                    else -> {
                        AnimatedContent(
                            targetState = sortMode,
                            transitionSpec = {
                                if (liteMode) {
                                    EnterTransition.None togetherWith ExitTransition.None
                                } else {
                                    val glide = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
                                    val toRight = targetState == "popular"
                                    if (toRight) {
                                        (slideInHorizontally(tween(210, easing = glide)) { it / 4 } + fadeIn(tween(170))) togetherWith
                                            (slideOutHorizontally(tween(170, easing = glide)) { -it / 5 } + fadeOut(tween(120)))
                                    } else {
                                        (slideInHorizontally(tween(210, easing = glide)) { -it / 4 } + fadeIn(tween(170))) togetherWith
                                            (slideOutHorizontally(tween(170, easing = glide)) { it / 5 } + fadeOut(tween(120)))
                                    }
                                }
                            },
                            label = "commentsSortTabs",
                            modifier = Modifier.fillMaxSize()
                        ) { activeSort ->
                            val tabListState = rememberLazyListState()
                            val tabComments = remember(allComments, newestCombined, activeSort) {
                                when (activeSort) {
                                    "newest" -> newestCombined
                                    "popular" -> allComments.sortedByDescending { it.likeCount }
                                    else -> allComments
                                }
                            }
                            LazyColumn(
                                state = tabListState,
                                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 36.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(tabComments, key = { "${activeSort}_${it.id}" }, contentType = { "comment" }) { item ->
                                val isOpen = openReplyIds.contains(item.id)
                                val isRepLoading = loadingReplies.contains(item.id)
                                val repList = expandedReplies[item.id].orEmpty()
                                val repNext = replyNextPages[item.id]

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(tileFill)
                                        .padding(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    YtCommentItemView(
                                        item = item,
                                        reaction = commentReactions[item.id] ?: item.myReaction,
                                        isReply = false,
                                        videoAuthorAvatarUrl = videoAuthorAvatarUrl,
                                        videoAuthorName = videoAuthorName,
                                        onReact = { r -> onReactComment(item.id, r) },
                                        onReplyClick = if (!item.replyParams.isNullOrBlank()) {
                                            { replyTarget = item; replyParentId = item.id; postStatusText = null }
                                        } else null,
                                        onAuthorClick = {
                                            if (!item.authorUrl.isNullOrBlank()) {
                                                onOpenAuthorChannel(item.authorUrl, item.author, item.avatarUrl)
                                            }
                                        },
                                        onInternalVideoOpened = onDismiss,
                                        onSeekTimestamp = onSeekTimestamp
                                    )

                                    if (item.repliesPage != null || item.replyCount > 0) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .padding(start = 42.dp)
                                                .clip(CircleShape)
                                                .background(controlWell)
                                                .bounceClickable(scaleDown = 0.94f) {
                                                    if (isOpen) {
                                                        openReplyIds = openReplyIds - item.id
                                                    } else {
                                                        openReplyIds = openReplyIds + item.id
                                                        if (expandedReplies[item.id] == null && item.repliesPage != null && !isRepLoading) {
                                                            loadingReplies = loadingReplies + item.id
                                                            scope.launch {
                                                                try {
                                                                    val res = YouTubeInteractionsApi.loadCommentReplies(videoUrl, item.repliesPage)
                                                                    expandedReplies = expandedReplies + (item.id to res.items)
                                                                    replyNextPages = replyNextPages + (item.id to res.nextPage)
                                                                } catch (_: Throwable) {
                                                                    expandedReplies = expandedReplies + (item.id to emptyList())
                                                                } finally {
                                                                    loadingReplies = loadingReplies - item.id
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            val txt = if (isOpen) {
                                                "Скрыть ответы"
                                            } else if (item.replyCount > 0) {
                                                "${item.replyCount} отв."
                                            } else {
                                                "Ответы"
                                            }
                                            Text(text = txt, color = NothingColors.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Icon(
                                                imageVector = if (isOpen) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                                contentDescription = null,
                                                tint = NothingColors.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }

                                    AnimatedVisibility(
                                        visible = isOpen,
                                        enter = expandVertically(spring(dampingRatio = 0.84f, stiffness = 360f)) + fadeIn(tween(180)),
                                        exit = shrinkVertically(tween(170)) + fadeOut(tween(130))
                                    ) {
                                        Row(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 10.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .width(1.5.dp)
                                                    .heightIn(min = 28.dp)
                                                    .background(accent.copy(alpha = 0.4f))
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                                                if (isRepLoading) {
                                                    CircularProgressIndicator(color = accent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                                } else {
                                                    repList.forEach { rep ->
                                                        val effReplyTarget = when {
                                                            !rep.replyParams.isNullOrBlank() -> rep
                                                            !item.replyParams.isNullOrBlank() -> item
                                                            else -> null
                                                        }
                                                        YtCommentItemView(
                                                            item = rep,
                                                            reaction = commentReactions[rep.id] ?: rep.myReaction,
                                                            isReply = true,
                                                            videoAuthorAvatarUrl = videoAuthorAvatarUrl,
                                                            videoAuthorName = videoAuthorName,
                                                            onReact = { r -> onReactComment(rep.id, r) },
                                                            onReplyClick = if (effReplyTarget != null) {
                                                                {
                                                                    replyTarget = effReplyTarget
                                                                    replyParentId = item.id
                                                                    val mention = "@${rep.author.removePrefix("@")} "
                                                                    if (!draftComment.startsWith(mention)) {
                                                                        draftComment = mention + draftComment.trimStart()
                                                                    }
                                                                    postStatusText = null
                                                                }
                                                            } else null,
                                                            onAuthorClick = {
                                                                if (!rep.authorUrl.isNullOrBlank()) {
                                                                    onOpenAuthorChannel(rep.authorUrl, rep.author, rep.avatarUrl)
                                                                }
                                                            },
                                                            onInternalVideoOpened = onDismiss,
                                                            onSeekTimestamp = onSeekTimestamp
                                                        )
                                                    }
                                                    if (repNext != null) {
                                                        Text(
                                                            text = "Показать ещё ответы",
                                                            color = accent,
                                                            fontWeight = FontWeight.SemiBold,
                                                            fontSize = 12.sp,
                                                            modifier = Modifier.bounceClickable(scaleDown = 0.96f) {
                                                                if (!loadingReplies.contains(item.id)) {
                                                                    loadingReplies = loadingReplies + item.id
                                                                    scope.launch {
                                                                        try {
                                                                            val more = YouTubeInteractionsApi.loadCommentReplies(videoUrl, repNext)
                                                                            val prev = expandedReplies[item.id].orEmpty()
                                                                            val seen = prev.map { it.id }.toHashSet()
                                                                            expandedReplies = expandedReplies + (item.id to (prev + more.items.filter { seen.add(it.id) }))
                                                                            replyNextPages = replyNextPages + (item.id to more.nextPage)
                                                                        } catch (_: Throwable) {
                                                                            replyNextPages = replyNextPages + (item.id to null)
                                                                        } finally {
                                                                            loadingReplies = loadingReplies - item.id
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            val tabHasMore = if (activeSort == "newest") newestNextPage != null else hasMore
                            val tabLoadingMore = if (activeSort == "newest") newestLoadingMore else isLoadingMore
                            if (tabHasMore) {
                                item {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                                    ) {
                                        if (tabLoadingMore) {
                                            CircularProgressIndicator(color = accent, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                                        } else {
                                            NothingPillTag(text = "Загрузить ещё", accent = false, onClick = {
                                                if (activeSort == "newest") {
                                                    val np = newestNextPage
                                                    if (np != null && !newestLoadingMore) {
                                                        newestLoadingMore = true
                                                        scope.launch {
                                                            try {
                                                                val more = YouTubeInteractionsApi.loadMoreComments(videoUrl, np)
                                                                val prev = newestComments.orEmpty()
                                                                val seen = prev.map { it.id }.toHashSet()
                                                                newestComments = prev + more.items.filter { seen.add(it.id) }
                                                                newestNextPage = more.nextPage
                                                            } catch (_: Throwable) {
                                                                newestNextPage = null
                                                            } finally {
                                                                newestLoadingMore = false
                                                            }
                                                        }
                                                    }
                                                } else {
                                                    onLoadMore()
                                                }
                                            })
                                        }
                                    }
                                }
                            }
                            }
                        }
                    }
                }
                }
                if (!isDisabled) {
                    val activeAcc by com.nothingtube.app.data.YouTubeAuthManager.activeAccount.collectAsState()
                    val canPostNow = com.nothingtube.app.data.YouTubeAuthManager.isLoggedIn()
                    val submitComment: () -> Unit = {
                        if (!postingComment && draftComment.isNotBlank()) {
                            if (!canPostNow) {
                                postStatusError = true
                                postStatusText = "Войдите в аккаунт Google, чтобы писать комментарии"
                            } else {
                                val textToSend = draftComment.trim()
                                val targetRep = replyTarget
                                val targetParent = replyParentId ?: targetRep?.id
                                postingComment = true
                                postStatusText = null
                                scope.launch {
                                    val res = YouTubeInteractionsApi.postComment(videoUrl, textToSend, targetRep)
                                    res.onSuccess { posted ->
                                        draftComment = ""
                                        replyTarget = null
                                        replyParentId = null
                                        postStatusError = false
                                        postStatusText = null
                                        NothingHaptics.confirm()
                                        com.nothingtube.app.ui.components.GlassToastManager.show("Комментарий опубликован")
                                        if (targetRep != null && targetParent != null) {
                                            val prevReps = expandedReplies[targetParent].orEmpty()
                                            expandedReplies = expandedReplies + (targetParent to (prevReps + posted))
                                            openReplyIds = openReplyIds + targetParent
                                        } else {
                                            localPostedComments = listOf(posted) + localPostedComments
                                        }
                                    }.onFailure { err ->
                                        postStatusError = true
                                        postStatusText = err.message ?: "Не удалось отправить комментарий"
                                    }
                                    postingComment = false
                                }
                            }
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isLight) Color.White else Color(0xFF1C1D20))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        if (replyTarget != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth().padding(bottom = 5.dp)
                            ) {
                                Text(
                                    text = "Ответ для ${replyTarget!!.author}",
                                    color = accent,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Отмена ответа",
                                    tint = NothingColors.TextSecondary,
                                    modifier = Modifier.size(16.dp).clickable { replyTarget = null }
                                )
                            }
                        }
                        if (!postStatusText.isNullOrBlank()) {
                            Text(
                                text = postStatusText.orEmpty(),
                                color = if (postStatusError) Color(0xFFFF453A) else YtGreen,
                                fontSize = 11.5.sp,
                                lineHeight = 15.sp,
                                modifier = Modifier.padding(bottom = 5.dp)
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            YouTubeAvatar(
                                name = activeAcc?.name ?: "Вы",
                                avatarUrl = activeAcc?.avatarUrl,
                                size = 30.dp,
                                fontSize = 12.sp
                            )
                            OutlinedTextField(
                                value = draftComment,
                                onValueChange = { draftComment = it.take(1000); postStatusText = null },
                                placeholder = {
                                    Text(
                                        text = when {
                                            !canPostNow -> "Войдите в Google для комментариев"
                                            replyTarget != null -> "Написать ответ..."
                                            else -> "Написать комментарий..."
                                        },
                                        color = NothingColors.TextMuted,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                singleLine = false,
                                minLines = 1,
                                maxLines = 4,
                                enabled = !postingComment,
                                shape = RoundedCornerShape(22.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = controlWell,
                                    unfocusedContainerColor = controlWell,
                                    focusedBorderColor = if (isLight) Color(0xFF141518) else Color(0x66FFFFFF),
                                    unfocusedBorderColor = Color.Transparent,
                                    focusedTextColor = NothingColors.White,
                                    unfocusedTextColor = NothingColors.White,
                                    cursorColor = NothingColors.White
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(if (draftComment.isNotBlank() && canPostNow && !postingComment) expActiveBg else controlWell)
                                    .clickable(enabled = draftComment.isNotBlank() && !postingComment, onClick = submitComment)
                            ) {
                                if (postingComment) {
                                    CircularProgressIndicator(color = expActiveFg, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Send,
                                        contentDescription = "Отправить",
                                        tint = if (draftComment.isNotBlank() && canPostNow) expActiveFg else NothingColors.TextMuted,
                                        modifier = Modifier.size(18.dp)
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

@Composable
private fun YtCommentItemView(
    item: CommentItem,
    reaction: Int,
    isReply: Boolean,
    videoAuthorAvatarUrl: String?,
    videoAuthorName: String,
    onReact: (Int) -> Unit,
    onReplyClick: (() -> Unit)? = null,
    onAuthorClick: () -> Unit,
    onInternalVideoOpened: (() -> Unit)? = null,
    onSeekTimestamp: ((Float) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rawAccent = NothingColors.Red
    val isLightTheme = NothingColors.isLightTheme
    val accent = remember(rawAccent, isLightTheme) {
        val lum = rawAccent.luminance()
        when {
            !isLightTheme && lum < 0.22f -> lerp(rawAccent, Color.White, 0.62f)
            isLightTheme && lum > 0.78f -> lerp(rawAccent, Color(0xFF1A1A22), 0.55f)
            else -> rawAccent
        }
    }
    val avatarSize = if (isReply) 26.dp else 34.dp
    val autoTranslateOn by AppSettings.autoTranslateContent.collectAsState()
    val targetLang by AppSettings.appLanguage.collectAsState()
    val canTranslate = remember(item.text, targetLang) { com.nothingtube.app.data.AutoTranslateManager.needsTranslation(item.text, targetLang) }
    var translatedText by remember(item.id, item.text, targetLang) {
        mutableStateOf(com.nothingtube.app.data.AutoTranslateManager.getCached(item.text, targetLang))
    }
    var showTranslated by remember(item.id, item.text, targetLang, autoTranslateOn) {
        mutableStateOf(autoTranslateOn && translatedText != null)
    }
    var translating by remember(item.id, item.text, targetLang) { mutableStateOf(false) }
    LaunchedEffect(item.id, item.text, autoTranslateOn, targetLang) {
        if (autoTranslateOn && canTranslate && translatedText == null) {
            val res = com.nothingtube.app.data.AutoTranslateManager.translate(item.text, targetLang)
            if (!res.isNullOrBlank()) {
                translatedText = res
                showTranslated = true
            }
        }
    }
    val effectiveText = if (showTranslated && !translatedText.isNullOrBlank()) translatedText!! else item.text
    val annotated = remember(effectiveText, accent) { buildRichYouTubeText(effectiveText, accent) }
    val likeColor by animateColorAsState(
        targetValue = if (reaction == 1) accent else NothingColors.TextSecondary,
        animationSpec = tween(180),
        label = "cLikeColor"
    )
    val dislikeColor by animateColorAsState(
        targetValue = if (reaction == -1) accent else NothingColors.TextSecondary,
        animationSpec = tween(180),
        label = "cDisColor"
    )
    val likeScale by animateFloatAsState(
        targetValue = if (reaction == 1) 1.16f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f),
        label = "cLikeScale"
    )

    Row(modifier = Modifier.fillMaxWidth()) {
        YouTubeAvatar(
            name = item.author,
            avatarUrl = item.avatarUrl,
            size = avatarSize,
            fontSize = if (isReply) 11.sp else 14.sp,
            modifier = Modifier.bounceClickable(scaleDown = 0.90f, onClick = onAuthorClick)
        )
        Spacer(modifier = Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            val isChannelAuthor = item.isUploader || (videoAuthorName.isNotBlank() && item.author.removePrefix("@").equals(videoAuthorName.removePrefix("@"), ignoreCase = true))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (item.isPinned) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = "Закреплено",
                        tint = accent,
                        modifier = Modifier.size(12.dp)
                    )
                }
                if (isChannelAuthor) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isLightTheme) Color(0xFF222530) else Color(0xFFE6E8F0))
                            .clickable(onClick = onAuthorClick)
                            .padding(horizontal = 7.dp, vertical = 1.5.dp)
                    ) {
                        Text(
                            text = item.author,
                            color = if (isLightTheme) Color.White else Color(0xFF111318),
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Text(
                        text = item.author,
                        color = NothingColors.TextSecondary,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).clickable(onClick = onAuthorClick)
                    )
                }
                if (item.isVerified) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Подтверждён",
                        tint = NothingColors.TextSecondary,
                        modifier = Modifier.size(12.5.dp)
                    )
                }
                if (item.isMember) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0x2430D158))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text("Спонсор", color = YtGreen, fontWeight = FontWeight.Bold, fontSize = 9.sp, maxLines = 1)
                    }
                }
                if (item.clientBadge.isNotBlank()) {
                    com.nothingtube.app.ui.components.PremiumCommentBadge(badgeSpec = item.clientBadge)
                }
                if (item.dateText.isNotBlank()) {
                    val ruDate = remember(item.dateText) { com.nothingtube.app.data.YouTubeRepository.localizeRelativeDateRu(item.dateText) }
                    Text(text = "• $ruDate", color = NothingColors.TextMuted, fontSize = 11.sp, maxLines = 1)
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            ClickableText(
                text = annotated,
                style = TextStyle(
                    color = NothingColors.White,
                    fontSize = 13.5.sp,
                    lineHeight = 19.5.sp
                ),
                onClick = { offset ->
                    val urlAnn = annotated.getStringAnnotations(tag = "URL", start = offset, end = offset).firstOrNull()
                    if (urlAnn != null) {
                        if (com.nothingtube.app.data.IncomingLinkHandler.openInternalUrl(urlAnn.item)) {
                            NothingHaptics.tick()
                            onInternalVideoOpened?.invoke()
                            return@ClickableText
                        }
                        try {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(urlAnn.item)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        } catch (_: Throwable) {
                        }
                        return@ClickableText
                    }
                    val timeAnn = annotated.getStringAnnotations(tag = "TIME", start = offset, end = offset).firstOrNull()
                    if (timeAnn != null && onSeekTimestamp != null) {
                        timeAnn.item.toFloatOrNull()?.let {
                            NothingHaptics.tick()
                            onSeekTimestamp(it)
                        }
                    }
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(CircleShape)
                        .bounceClickable(scaleDown = 0.90f) {
                            val next = if (reaction == 1) 0 else 1
                            onReact(next)
                            scope.launch { YouTubeInteractionsApi.sendCommentReaction(item, next) }
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ThumbUp,
                        contentDescription = "Лайк",
                        tint = likeColor,
                        modifier = Modifier.size(15.dp).graphicsLayer { scaleX = likeScale; scaleY = likeScale }
                    )
                    val likeDelta = (if (reaction == 1) 1 else 0) - (if (item.myReaction == 1) 1 else 0)
                    val adjLikes = (item.likeCount + likeDelta).coerceAtLeast(0)
                    val displayLikes = when {
                        likeDelta != 0 && item.likeCount < 1000 -> if (adjLikes > 0) adjLikes.toString() else ""
                        item.likeCountText.isNotBlank() -> item.likeCountText
                        adjLikes > 0 -> adjLikes.toString()
                        else -> ""
                    }
                    if (displayLikes.isNotBlank()) {
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(text = displayLikes, color = likeColor, fontSize = 12.sp, fontWeight = if (reaction == 1) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .bounceClickable(scaleDown = 0.90f) {
                            val next = if (reaction == -1) 0 else -1
                            onReact(next)
                            scope.launch { YouTubeInteractionsApi.sendCommentReaction(item, next) }
                        }
                        .padding(4.dp)
                ) {
                    Icon(imageVector = Icons.Rounded.ThumbDown, contentDescription = "Дизлайк", tint = dislikeColor, modifier = Modifier.size(15.dp))
                }
                if (onReplyClick != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(CircleShape)
                            .bounceClickable(scaleDown = 0.92f, onClick = onReplyClick)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Icon(Icons.Rounded.Reply, contentDescription = "Ответить", tint = NothingColors.TextSecondary, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Ответить", color = NothingColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                    }
                }
                if (canTranslate) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(CircleShape)
                            .bounceClickable(enabled = !translating, scaleDown = 0.92f) {
                                if (showTranslated) {
                                    showTranslated = false
                                } else if (!translatedText.isNullOrBlank()) {
                                    showTranslated = true
                                } else {
                                    translating = true
                                    scope.launch {
                                        val res = com.nothingtube.app.data.AutoTranslateManager.translate(item.text, targetLang)
                                        if (!res.isNullOrBlank()) {
                                            translatedText = res
                                            showTranslated = true
                                        }
                                        translating = false
                                    }
                                }
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = "Перевести",
                            tint = if (showTranslated) accent else NothingColors.TextSecondary,
                            modifier = Modifier.size(13.5.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = when {
                                translating -> "Перевод..."
                                showTranslated -> "Оригинал"
                                else -> "Перевести"
                            },
                            color = if (showTranslated) accent else NothingColors.TextSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                if (item.isHearted) {
                    Box(modifier = Modifier.size(21.dp)) {
                        YouTubeAvatar(
                            name = videoAuthorName.ifBlank { "A" },
                            avatarUrl = videoAuthorAvatarUrl,
                            size = 18.dp,
                            fontSize = 9.sp,
                            modifier = Modifier.align(Alignment.TopStart)
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(11.dp)
                                .align(Alignment.BottomEnd)
                                .clip(CircleShape)
                                .background(NothingColors.Surface)
                        ) {
                            Icon(imageVector = Icons.Rounded.Favorite, contentDescription = "Сердечко автора", tint = accent, modifier = Modifier.size(9.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun buildRichYouTubeText(raw: String, accentColor: Color) = buildAnnotatedString {
    var lastIdx = 0
    for (match in SheetRichTextRegex.findAll(raw)) {
        val start = match.range.first
        val end = match.range.last + 1
        if (start > lastIdx) append(raw.substring(lastIdx, start))
        val rawUrl = match.groups[1]?.value
        val rawTime = match.groups[2]?.value
        val rawHash = match.groups[3]?.value
        when {
            rawUrl != null -> {
                var cleanUrl: String = rawUrl
                var trailing = ""
                while (cleanUrl.isNotEmpty() && cleanUrl.last() in listOf('.', ',', ')', ']', '!', '?', ';')) {
                    trailing = cleanUrl.last() + trailing
                    cleanUrl = cleanUrl.dropLast(1)
                }
                val target = if (cleanUrl.startsWith("www.", ignoreCase = true)) "https://$cleanUrl" else cleanUrl
                val linkStart = length
                append(cleanUrl)
                addStyle(
                    style = SpanStyle(color = YtLinkBlue, textDecoration = TextDecoration.Underline),
                    start = linkStart,
                    end = length
                )
                addStringAnnotation(tag = "URL", annotation = target, start = linkStart, end = length)
                if (trailing.isNotEmpty()) append(trailing)
            }
            rawTime != null -> {
                val sec = parseSheetTimestampToSec(rawTime)
                val timeStart = length
                append(rawTime)
                if (sec != null) {
                    addStyle(
                        style = SpanStyle(color = accentColor, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                        start = timeStart,
                        end = length
                    )
                    addStringAnnotation(tag = "TIME", annotation = sec.toString(), start = timeStart, end = length)
                }
            }
            rawHash != null -> {
                val hStart = length
                append(rawHash)
                addStyle(style = SpanStyle(color = YtLinkBlue), start = hStart, end = length)
            }
        }
        lastIdx = end
    }
    if (lastIdx < raw.length) append(raw.substring(lastIdx))
}

private fun parseSheetTimestampToSec(raw: String): Float? {
    val parts = raw.split(":").mapNotNull { it.toIntOrNull() }
    return when (parts.size) {
        2 -> if (parts[1] < 60) (parts[0] * 60 + parts[1]).toFloat() else null
        3 -> if (parts[1] < 60 && parts[2] < 60) (parts[0] * 3600 + parts[1] * 60 + parts[2]).toFloat() else null
        else -> null
    }
}
