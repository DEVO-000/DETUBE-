package com.nothingtube.app.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.nothingtube.app.data.AppSettings
import com.nothingtube.app.data.DeArrowManager
import com.nothingtube.app.data.NothingHaptics
import com.nothingtube.app.data.UiStyleManager
import com.nothingtube.app.data.UserLibraryManager
import com.nothingtube.app.data.WatchHistoryManager
import com.nothingtube.app.ui.theme.NothingColors

private val FullCardShape = RoundedCornerShape(24.dp)
private val CompactCardShape = RoundedCornerShape(20.dp)
private val InnerThumbShape = RoundedCornerShape(16.dp)
private val CompactThumbShape = RoundedCornerShape(13.dp)
private val DurationBadgeShape = RoundedCornerShape(8.dp)
private val EdgeCardShape = RoundedCornerShape(0.dp)
private val CardEaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val CardThumbBottomScrim = androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color(0x88000000)))

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NothingWatchedVideoCard(
    title: String,
    channel: String,
    meta: String,
    duration: String,
    thumbnailUrl: String?,
    avatarUrl: String?,
    isLive: Boolean,
    watchProgress: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    videoUrl: String? = null,
    isPreviewActive: Boolean = false
) {
    val context = LocalContext.current
    val compactCards by AppSettings.compactFeedCards.collectAsState()
    val uiPreset by UiStyleManager.uiPreset.collectAsState()
    val customFeedStyle by UiStyleManager.customFeedStyle.collectAsState()
    val isCustomPreset = uiPreset == "custom"
    val customCardRadius = if (isCustomPreset) UiStyleManager.customCardRadius.collectAsState().value else 20
    val customThumbRadius = if (isCustomPreset) UiStyleManager.customThumbRadius.collectAsState().value else 14
    val customCardAlpha = if (isCustomPreset) UiStyleManager.customCardAlpha.collectAsState().value else 0.90f
    val adaptive = com.nothingtube.app.ui.theme.rememberAdaptiveLayout()
    val baseFontScale = when {
        adaptive.isSmallPhone -> 0.92f
        adaptive.isLargePhone -> 1.03f
        else -> 1f
    }
    val effFontScale = (if (isCustomPreset) UiStyleManager.customFontScale.collectAsState().value else 1f) * baseFontScale
    val defaultAvatarDp = when {
        adaptive.isSmallPhone -> 32.dp
        adaptive.isLargePhone -> 38.dp
        else -> 36.dp
    }
    val effAvatarDp = if (isCustomPreset) UiStyleManager.customAvatarSize.collectAsState().value.dp else defaultAvatarDp
    val effShowAvatar = if (isCustomPreset) UiStyleManager.customShowAvatar.collectAsState().value else true
    val effShowDuration = if (isCustomPreset) UiStyleManager.customShowDuration.collectAsState().value else true
    val effShowMeta = if (isCustomPreset) UiStyleManager.customShowMeta.collectAsState().value else true
    val effShowProgress = if (isCustomPreset) UiStyleManager.customShowProgress.collectAsState().value else true
    val effShowMenu = if (isCustomPreset) UiStyleManager.customShowMenuBtn.collectAsState().value else true

    val isTvCard = adaptive.isTvMode
    val isYtEdgeCard = !isTvCard && !compactCards && UiStyleManager.effectiveFeedStyle(uiPreset, customFeedStyle) == "youtube"
    val cardProgressAccent = if (isYtEdgeCard) Color(0xFFFF0033) else NothingColors.Red
    val antiClickbaitEnabled by AppSettings.antiClickbaitEnabled.collectAsState()
    val turboScroll by com.nothingtube.app.data.DevModeManager.turboScrollEnabled.collectAsState()
    val liteMode by AppSettings.liteModeEnabled.collectAsState()
    val fastMode = turboScroll || liteMode
    val watchLaterKeys by UserLibraryManager.watchLaterKeys.collectAsState()
    val isLight = NothingColors.isLightTheme

    var displayTitle = title
    var effectiveThumbUrl = thumbnailUrl
    var thumbFallback by remember(thumbnailUrl, antiClickbaitEnabled) { mutableStateOf(false) }

    if (antiClickbaitEnabled) {
        val antiClickbaitTitles by AppSettings.antiClickbaitTitles.collectAsState()
        val antiClickbaitThumbs by AppSettings.antiClickbaitThumbs.collectAsState()
        val antiClickbaitApi by AppSettings.antiClickbaitDeArrowApi.collectAsState()
        val resolvedVideoId = remember(videoUrl, thumbnailUrl) {
            DeArrowManager.extractVideoId(videoUrl, thumbnailUrl)
        }
        var deArrow by remember(resolvedVideoId, antiClickbaitApi) {
            mutableStateOf(
                if (antiClickbaitApi && resolvedVideoId != null) DeArrowManager.getCached(resolvedVideoId) else null
            )
        }
        LaunchedEffect(resolvedVideoId, antiClickbaitApi) {
            if (antiClickbaitApi && resolvedVideoId != null && deArrow == null) {
                deArrow = DeArrowManager.fetchBranding(resolvedVideoId)
            }
        }
        displayTitle = remember(title, antiClickbaitTitles, deArrow) {
            if (!antiClickbaitTitles) title
            else deArrow?.title?.takeIf { it.isNotBlank() } ?: DeArrowManager.cleanTitleLocal(title)
        }
        val targetThumb = remember(thumbnailUrl, isLive, resolvedVideoId, antiClickbaitThumbs, deArrow) {
            if (!antiClickbaitThumbs || isLive || resolvedVideoId == null) thumbnailUrl
            else deArrow?.thumbnailUrl?.takeIf { it.isNotBlank() } ?: DeArrowManager.neutralFrameThumbnail(resolvedVideoId)
        }
        effectiveThumbUrl = if (thumbFallback) thumbnailUrl else targetThumb
    }

    val autoTranslateOn by AppSettings.autoTranslateContent.collectAsState()
    val targetAppLang by AppSettings.appLanguage.collectAsState()
    var autoTranslatedTitle by remember(displayTitle, autoTranslateOn, targetAppLang) {
        mutableStateOf(
            if (autoTranslateOn) com.nothingtube.app.data.AutoTranslateManager.getCached(displayTitle, targetAppLang) else null
        )
    }
    LaunchedEffect(displayTitle, autoTranslateOn, targetAppLang) {
        if (autoTranslateOn && autoTranslatedTitle == null && com.nothingtube.app.data.AutoTranslateManager.needsTranslation(displayTitle, targetAppLang)) {
            autoTranslatedTitle = com.nothingtube.app.data.AutoTranslateManager.translate(displayTitle, targetAppLang)
        }
    }
    if (!autoTranslatedTitle.isNullOrBlank()) {
        displayTitle = autoTranslatedTitle!!
    }

    val hasProgress = watchProgress > 0.005f
    val clampedProgress = if (hasProgress) watchProgress.coerceIn(0.03f, 1f) else 0f
    val thumbRequest = remember(effectiveThumbUrl, compactCards, fastMode, liteMode) {
        if (effectiveThumbUrl.isNullOrBlank()) null
        else ImageRequest.Builder(context)
            .data(effectiveThumbUrl)
            .size(if (compactCards) 360 else if (liteMode) 640 else 1080, if (compactCards) 202 else if (liteMode) 360 else 608)
            .precision(coil.size.Precision.INEXACT)
            .crossfade(if (fastMode) 0 else 210)
            .allowHardware(true)
            .build()
    }
    val customCardShape = remember(customCardRadius) { RoundedCornerShape(customCardRadius.dp) }
    val effInnerThumbShape = remember(isCustomPreset, customThumbRadius) {
        if (isCustomPreset) RoundedCornerShape(customThumbRadius.dp) else InnerThumbShape
    }
    val cardShape = when {
        isCustomPreset && !isYtEdgeCard -> customCardShape
        compactCards -> CompactCardShape
        isYtEdgeCard -> EdgeCardShape
        else -> FullCardShape
    }
    val cardFill = when {
        isTvCard -> Color(0xFF161616)
        isYtEdgeCard -> Color.Transparent
        isCustomPreset -> (if (isLight) NothingColors.Surface else Color(0xFF1C1D20)).copy(alpha = customCardAlpha)
        isLight -> Color(0xFFFFFFFF)
        else -> Color(0xFF1C1D20)
    }
    val cardBorder = when {
        isTvCard -> null
        isYtEdgeCard -> null
        isLight -> BorderStroke(0.6.dp, Color(0xFFE6E6E2))
        else -> null
    }
    val resolvedQuickUrl = remember(videoUrl, thumbnailUrl) {
        videoUrl?.takeIf { it.isNotBlank() && !it.startsWith("file://") }
            ?: DeArrowManager.extractVideoId(videoUrl, thumbnailUrl)?.let { "https://www.youtube.com/watch?v=$it" }
    }
    val resolvedKey = remember(resolvedQuickUrl) {
        resolvedQuickUrl?.let { WatchHistoryManager.canonicalKey(it) }
    }
    val isSavedLater = resolvedKey != null && resolvedKey in watchLaterKeys
    var showQuickMenu by remember(resolvedQuickUrl) { mutableStateOf(false) }
    val cardInteraction = remember { MutableInteractionSource() }
    val isPressed by cardInteraction.collectIsPressedAsState()
    val isFocused by cardInteraction.collectIsFocusedAsState()
    LaunchedEffect(isPressed, isFocused, resolvedQuickUrl) {
        if ((isPressed || isFocused) && !resolvedQuickUrl.isNullOrBlank()) {
            com.nothingtube.app.data.YouTubeRepository.prefetchStreamAsync(resolvedQuickUrl, urgent = true)
        }
    }
    val cardScale by animateFloatAsState(
        targetValue = when {
            isFocused && isTvCard -> 1.045f
            isFocused -> 1.035f
            isPressed && !fastMode -> 0.982f
            else -> 1f
        },
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.74f, stiffness = 480f),
        label = "cardScale"
    )
    val hideFeedViews by com.nothingtube.app.data.UiStyleExtras.hideFeedViews.collectAsState()
    val cleanMeta = remember(meta, hideFeedViews) {
        if (hideFeedViews) com.nothingtube.app.data.UiStyleExtras.stripViewsFromMeta(meta) else meta
    }
    val subtitleLine = remember(channel, cleanMeta) {
        if (cleanMeta.isNotBlank()) "$channel · $cleanMeta" else channel
    }

    val effectiveCardShape = when {
        isTvCard -> CompactCardShape
        isFocused && isYtEdgeCard -> CompactCardShape
        else -> cardShape
    }
    val effectiveCardBorder = when {
        isFocused && isTvCard -> BorderStroke(2.6.dp, Color.White)
        isFocused -> BorderStroke(2.2.dp, NothingColors.Red)
        else -> cardBorder
    }
    val effectiveCardFill = if (isTvCard && isFocused) Color(0xFF222222) else cardFill
    val enterAnim = remember { androidx.compose.animation.core.Animatable(if (fastMode || isTvCard) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!fastMode && !isTvCard && enterAnim.value < 1f) {
            enterAnim.animateTo(1f, tween(260, easing = CardEaseOut))
        }
    }
    Surface(
        shape = effectiveCardShape,
        color = effectiveCardFill,
        border = effectiveCardBorder,
        modifier = modifier
            .fillMaxWidth()
            .zIndex(if (isFocused) 4f else 0f)
            .then(
                if (fastMode && !isFocused) Modifier
                else Modifier.graphicsLayer {
                    val p = enterAnim.value
                    alpha = 0.25f + 0.75f * p
                    translationY = (1f - p) * 14.dp.toPx()
                    val sc = cardScale * (0.975f + 0.025f * p)
                    scaleX = sc
                    scaleY = sc
                }
            )
            .clip(effectiveCardShape)
            .combinedClickable(
                interactionSource = cardInteraction,
                indication = LocalIndication.current,
                onClick = {
                    NothingHaptics.tap()
                    onClick()
                },
                onLongClick = {
                    if (resolvedQuickUrl != null) {
                        NothingHaptics.confirm()
                        showQuickMenu = true
                    }
                }
            )
    ) {
        if (compactCards) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(if (adaptive.isSmallPhone) 124.dp else 146.dp)
                        .aspectRatio(16f / 9f)
                        .clip(CompactThumbShape)
                        .background(NothingColors.SurfaceElevated)
                ) {
                    if (thumbRequest != null) {
                        AsyncImage(
                            model = thumbRequest,
                            contentDescription = displayTitle,
                            contentScale = ContentScale.Crop,
                            onError = {
                                if (!thumbFallback && effectiveThumbUrl != thumbnailUrl) {
                                    thumbFallback = true
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    if (isSavedLater) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(5.dp)
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(Color(0xC80A0B0F))
                        ) {
                            Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = NothingColors.Red, modifier = Modifier.size(12.dp))
                        }
                    }
                    if (effShowDuration && duration.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.5.dp),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 5.dp, bottom = if (effShowProgress && hasProgress) 7.dp else 5.dp)
                                .clip(DurationBadgeShape)
                                .background(if (isLive) cardProgressAccent else Color(0xDC0A0B0F))
                                .padding(horizontal = 5.5.dp, vertical = 2.dp)
                        ) {
                            if (isLive) {
                                Box(modifier = Modifier.size(4.5.dp).clip(CircleShape).background(Color.White))
                            }
                            Text(
                                text = duration,
                                color = Color(0xFFF6F7F9),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.sp,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                    if (effShowProgress && hasProgress) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(Color(0x4DFFFFFF))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(clampedProgress)
                                    .background(cardProgressAccent)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayTitle,
                        color = NothingColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = (14f * effFontScale).sp,
                        lineHeight = (18.5f * effFontScale).sp,
                        letterSpacing = (-0.15).sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (effShowMeta) {
                        Spacer(modifier = Modifier.height(5.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (effShowAvatar) {
                                YouTubeAvatar(
                                    name = channel,
                                    avatarUrl = avatarUrl,
                                    size = 18.dp,
                                    fontSize = 8.sp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = channel,
                                color = NothingColors.TextSecondary,
                                fontSize = (12.5f * effFontScale).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (cleanMeta.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = cleanMeta,
                                color = NothingColors.TextMuted,
                                fontSize = (11.5f * effFontScale).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }
                if (effShowMenu && resolvedQuickUrl != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(30.dp)
                            .focusProperties { canFocus = !adaptive.isTvMode }
                            .clip(CircleShape)
                            .clickable {
                                NothingHaptics.tick()
                                showQuickMenu = true
                            }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Меню",
                            tint = NothingColors.IconSecondaryTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        } else {
            Column {
                val thumbPad = if (isCustomPreset && !isYtEdgeCard) 6.dp else 0.dp
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (thumbPad == 0.dp) Modifier else Modifier.padding(start = thumbPad, end = thumbPad, top = thumbPad))
                        .aspectRatio(16f / 9f)
                        .then(if (thumbPad == 0.dp) Modifier else Modifier.clip(effInnerThumbShape))
                        .background(NothingColors.SurfaceElevated)
                ) {
                    if (thumbRequest != null) {
                        AsyncImage(
                            model = thumbRequest,
                            contentDescription = displayTitle,
                            contentScale = ContentScale.Crop,
                            onError = {
                                if (!thumbFallback && effectiveThumbUrl != thumbnailUrl) {
                                    thumbFallback = true
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    if (isPreviewActive && !isLive && !fastMode && !resolvedQuickUrl.isNullOrBlank()) {
                        FeedLivePreviewOverlay(
                            videoUrl = resolvedQuickUrl,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    if (!isYtEdgeCard && effShowProgress && hasProgress) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(20.dp)
                                .background(CardThumbBottomScrim)
                        )
                    }
                    if (isSavedLater) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(9.dp)
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(0xD80A0B0F))
                        ) {
                            Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = NothingColors.Red, modifier = Modifier.size(14.dp))
                        }
                    }
                    if (effShowDuration && duration.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.5.dp),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 9.dp, bottom = if (effShowProgress && hasProgress) 11.dp else 9.dp)
                                .clip(if (isYtEdgeCard) RoundedCornerShape(4.dp) else DurationBadgeShape)
                                .background(if (isLive) cardProgressAccent else Color(0xDC0A0B0F))
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            if (isLive) {
                                Box(modifier = Modifier.size(5.5.dp).clip(CircleShape).background(Color.White))
                            }
                            Text(
                                text = duration,
                                color = Color(0xFFF6F7F9),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                    if (effShowProgress && hasProgress) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(Color(0x4DFFFFFF))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(clampedProgress)
                                    .clip(if (isYtEdgeCard) EdgeCardShape else CircleShape)
                                    .background(cardProgressAccent)
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 13.dp, end = 6.dp, top = 10.dp, bottom = 12.dp)
                ) {
                    if (effShowAvatar) {
                        YouTubeAvatar(
                            name = channel,
                            avatarUrl = avatarUrl,
                            size = effAvatarDp,
                            fontSize = (13.5f * effFontScale).sp
                        )
                        Spacer(modifier = Modifier.width(11.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayTitle,
                            color = NothingColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = (14.2f * effFontScale).sp,
                            lineHeight = (19f * effFontScale).sp,
                            letterSpacing = (-0.25).sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (effShowMeta) {
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = subtitleLine,
                                color = NothingColors.TextSecondary,
                                fontSize = (12f * effFontScale).sp,
                                lineHeight = (15.5f * effFontScale).sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                    if (effShowMenu && resolvedQuickUrl != null) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(32.dp)
                                .focusProperties { canFocus = !adaptive.isTvMode }
                                .clip(CircleShape)
                                .clickable {
                                    NothingHaptics.tick()
                                    showQuickMenu = true
                                }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Меню",
                                tint = NothingColors.IconSecondaryTint,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
    if (showQuickMenu && resolvedQuickUrl != null) {
        VideoCardQuickActionDialog(
            video = com.nothingtube.app.data.VideoCardItem(
                id = resolvedQuickUrl,
                url = resolvedQuickUrl,
                title = title,
                channel = channel,
                avatarUrl = avatarUrl,
                thumbnailUrl = thumbnailUrl,
                durationText = duration,
                metaText = meta,
                isLive = isLive
            ),
            onOpenVideo = onClick,
            onDismiss = { showQuickMenu = false }
        )
    }
}
