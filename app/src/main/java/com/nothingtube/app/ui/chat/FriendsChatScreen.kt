package com.nothingtube.app.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.nothingtube.app.data.AppSettings
import com.nothingtube.app.data.DevModeManager
import com.nothingtube.app.data.NothingHaptics
import com.nothingtube.app.data.SocialFriendsManager
import com.nothingtube.app.data.UserLibraryManager
import com.nothingtube.app.data.VideoCardItem
import com.nothingtube.app.data.WatchHistoryManager
import com.nothingtube.app.ui.components.GlassToastManager
import com.nothingtube.app.ui.components.PremiumCommentBadge
import com.nothingtube.app.ui.components.YouTubeAvatar
import com.nothingtube.app.ui.components.bounceClickable
import com.nothingtube.app.ui.theme.NothingColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ReadCheckColor = Color(0xFF4FC3F7)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FriendsChatScreen(
    currentVideo: VideoCardItem?,
    hasMiniPlayer: Boolean,
    onOpenVideo: (VideoCardItem, Float) -> Unit,
    onJoinRoom: (String, VideoCardItem) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val myCode by SocialFriendsManager.myFriendCode.collectAsState()
    val friends by SocialFriendsManager.friends.collectAsState()
    val requests by SocialFriendsManager.incomingRequests.collectAsState()
    val invites by SocialFriendsManager.incomingInvites.collectAsState()
    val dmMap by SocialFriendsManager.dmMessages.collectAsState()
    val dmReads by SocialFriendsManager.dmReadTs.collectAsState()
    val peerReads by SocialFriendsManager.peerDmReadTs.collectAsState()
    val history by WatchHistoryManager.history.collectAsState()
    val watchLater by UserLibraryManager.watchLater.collectAsState()
    val aclList by DevModeManager.userAcl.collectAsState()
    val liteMode by AppSettings.liteModeEnabled.collectAsState()
    val isLight = NothingColors.isLightTheme
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.US) }

    fun resolveBadge(name: String, code: String): String? {
        val custom = DevModeManager.resolveCustomBadgeForAuthor(name, "USR$code")
            ?: DevModeManager.resolveCustomBadgeForAuthor(code)
        if (!custom.isNullOrBlank()) return custom
        val nName = name.trim().removePrefix("@").lowercase(Locale.US)
        val nUsr = "usr${code.trim().lowercase(Locale.US)}"
        val nCode = code.trim().lowercase(Locale.US)
        val hit = aclList.firstOrNull { entry ->
            !DevModeManager.isSystemStyleTarget(entry.rawTarget) &&
                entry.rawTarget.trim().removePrefix("@").lowercase(Locale.US).let { t ->
                    t == nUsr || t == nCode || (nName.isNotBlank() && t == nName)
                }
        }
        return if (hit != null && hit.beta) "beta" else null
    }

    var selectedFriendCode by remember { mutableStateOf<String?>(null) }
    var showAddPanel by remember { mutableStateOf(false) }
    var codeInput by remember { mutableStateOf("") }
    var statusNote by remember { mutableStateOf<String?>(null) }
    var isErr by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    var chatInput by remember { mutableStateOf("") }
    var showVideoPicker by remember { mutableStateOf(false) }
    var renameFriendTarget by remember { mutableStateOf<com.nothingtube.app.data.FriendEntry?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    val chatListState = rememberLazyListState()

    val activeMessages = remember(dmMap, selectedFriendCode) {
        selectedFriendCode?.let { dmMap[it].orEmpty() }.orEmpty()
    }

    BackHandler(enabled = selectedFriendCode != null || showVideoPicker) {
        if (showVideoPicker) showVideoPicker = false else selectedFriendCode = null
    }

    LaunchedEffect(Unit) {
        DevModeManager.syncUserAclAsync()
        SocialFriendsManager.refreshNow()
        SocialFriendsManager.refreshAllDmPreviews()
    }

    LaunchedEffect(selectedFriendCode) {
        val code = selectedFriendCode ?: return@LaunchedEffect
        while (true) {
            SocialFriendsManager.fetchDirectMessages(code)
            SocialFriendsManager.markDmRead(code)
            delay(3_400L)
        }
    }

    LaunchedEffect(selectedFriendCode, activeMessages.size) {
        if (selectedFriendCode != null && activeMessages.isNotEmpty()) {
            try {
                if (liteMode) chatListState.scrollToItem(activeMessages.lastIndex)
                else chatListState.animateScrollToItem(activeMessages.lastIndex)
            } catch (_: Throwable) {
            }
        }
    }

    val density = androidx.compose.ui.platform.LocalDensity.current
    val imeOpen = WindowInsets.ime.getBottom(density) > 0
    val bottomPad = if (hasMiniPlayer) 244.dp else 120.dp
    val chatBottomPad = if (imeOpen) 8.dp else bottomPad
    val cardBg = if (isLight) Color(0xFFFFFFFF) else Color(0xFF1C1D20)
    val wellBg = if (isLight) Color(0xFFE9E9E6) else Color(0xFF2B2D31)
    val expActiveBg = if (isLight) Color(0xFF141518) else Color(0xFFFFFFFF)
    val expActiveFg = if (isLight) Color(0xFFFFFFFF) else Color(0xFF121316)
    val cardBorder = if (isLight) BorderStroke(0.6.dp, Color(0xFFE6E6E2)) else null

    AnimatedContent(
        targetState = selectedFriendCode,
        transitionSpec = {
            if (liteMode) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                val glide = CubicBezierEasing(0.18f, 1f, 0.3f, 1f)
                if (targetState != null && initialState == null) {
                    (slideInHorizontally(tween(240, easing = glide)) { it / 4 } + fadeIn(tween(180)))
                        .togetherWith(slideOutHorizontally(tween(190, easing = glide)) { -it / 8 } + fadeOut(tween(130)))
                } else {
                    (slideInHorizontally(tween(240, easing = glide)) { -it / 4 } + fadeIn(tween(180)))
                        .togetherWith(slideOutHorizontally(tween(190, easing = glide)) { it / 8 } + fadeOut(tween(130)))
                }
            }
        },
        label = "chatScreenNav",
        modifier = Modifier.fillMaxSize()
    ) { openCode ->
        val activeFriend = remember(friends, openCode) {
            openCode?.let { c -> friends.firstOrNull { it.code == c } }
        }
        if (activeFriend != null) {
            val msgs = dmMap[activeFriend.code].orEmpty()
            val peerReadTs = peerReads[activeFriend.code] ?: 0L
            val lastOutgoingIdx = remember(msgs, myCode) { msgs.indexOfLast { it.senderCode == myCode } }
            val activeFriendBadge = remember(activeFriend.name, activeFriend.code, aclList) {
                resolveBadge(activeFriend.name, activeFriend.code)
            }
            val sendBtnBg by animateColorAsState(
                targetValue = if (chatInput.isNotBlank()) expActiveBg else wellBg,
                animationSpec = tween(160),
                label = "sendBg"
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = chatBottomPad)
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = cardBg,
                    border = cardBorder,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(wellBg)
                                .bounceClickable(scaleDown = 0.90f) {
                                    showVideoPicker = false
                                    selectedFriendCode = null
                                }
                        ) {
                            Icon(Icons.Rounded.ArrowBack, contentDescription = "Назад", tint = NothingColors.White, modifier = Modifier.size(18.dp))
                        }
                        YouTubeAvatar(
                            name = activeFriend.name,
                            avatarUrl = activeFriend.avatarUrl,
                            size = 38.dp,
                            fontSize = 15.sp,
                            borderColor = if (activeFriend.isOnline) Color(0xFF34C759) else NothingColors.Border
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    NothingHaptics.tick()
                                    renameDraft = SocialFriendsManager.getFriendAlias(activeFriend.code).ifBlank { activeFriend.name }
                                    renameFriendTarget = activeFriend
                                }
                                .padding(vertical = 2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = activeFriend.name,
                                    color = NothingColors.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (!activeFriendBadge.isNullOrBlank()) {
                                    PremiumCommentBadge(badgeSpec = activeFriendBadge)
                                }
                            }
                            Text(
                                text = when {
                                    activeFriend.currentRoomCode.isNotBlank() -> "Смотрит в комнате ${activeFriend.currentRoomCode}"
                                    activeFriend.isOnline -> "В сети · нажми для имени"
                                    else -> "Код: ${activeFriend.code} · переименовать"
                                },
                                color = if (activeFriend.isOnline) Color(0xFF34C759) else NothingColors.TextMuted,
                                fontSize = 10.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (activeFriend.currentRoomCode.isNotBlank() || (currentVideo != null && !currentVideo.url.startsWith("file://"))) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (activeFriend.currentRoomCode.isNotBlank()) Color(0xFF34C759) else expActiveBg)
                                    .bounceClickable(enabled = !busy, scaleDown = 0.94f, haptic = false) {
                                        if (activeFriend.currentRoomCode.isNotBlank()) {
                                            busy = true
                                            scope.launch {
                                                val res = com.nothingtube.app.data.WatchPartyManager.joinRoom(activeFriend.currentRoomCode)
                                                res.onSuccess { st ->
                                                    NothingHaptics.confirm()
                                                    val realUrl = st.videoUrl.ifBlank { "https://www.youtube.com/watch?v=${st.videoId}" }
                                                    val roomCard = VideoCardItem(
                                                        id = realUrl,
                                                        url = realUrl,
                                                        title = st.title.ifBlank { activeFriend.currentVideoTitle.ifBlank { "Комната ${activeFriend.currentRoomCode}" } },
                                                        channel = st.channel.ifBlank { activeFriend.name },
                                                        avatarUrl = activeFriend.avatarUrl,
                                                        thumbnailUrl = st.thumbnailUrl.takeIf { it.isNotBlank() },
                                                        durationText = "",
                                                        metaText = "ВМЕСТЕ",
                                                        isLive = false
                                                    )
                                                    onJoinRoom(activeFriend.currentRoomCode, roomCard)
                                                }
                                                busy = false
                                            }
                                        } else if (currentVideo != null) {
                                            busy = true
                                            scope.launch {
                                                val res = SocialFriendsManager.sendWatchInvite(activeFriend, currentVideo, 0f, true, 1f)
                                                res.onSuccess { NothingHaptics.confirm(); GlassToastManager.show("Приглашение отправлено") }
                                                busy = false
                                            }
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                            ) {
                                val btnFg = if (activeFriend.currentRoomCode.isNotBlank()) Color.Black else expActiveFg
                                Icon(Icons.Rounded.Groups, contentDescription = null, tint = btnFg, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (activeFriend.currentRoomCode.isNotBlank()) "ВОЙТИ" else "ВМЕСТЕ",
                                    color = btnFg,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = cardBg,
                    border = cardBorder,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    if (msgs.isEmpty()) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(24.dp)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null, tint = NothingColors.TextMuted, modifier = Modifier.size(34.dp))
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Начни переписку с ${activeFriend.name}",
                                    color = NothingColors.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Можно писать сообщения и отправлять видео из YouTube прямо сюда",
                                    color = NothingColors.TextMuted,
                                    fontSize = 11.5.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            state = chatListState,
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(msgs, key = { _, m -> m.id }, contentType = { _, m -> if (m.videoId.length == 11) "video" else "text" }) { idx, msg ->
                                val isMine = msg.senderCode == myCode
                                val tStr = if (msg.timestampMs > 0L) timeFmt.format(Date(msg.timestampMs)) else ""
                                val isReadByPeer = isMine && peerReadTs > 0L && msg.timestampMs > 0L && msg.timestampMs <= peerReadTs + 3_000L
                                val isLastMine = isMine && idx == lastOutgoingIdx
                                Column(
                                    horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(if (liteMode) Modifier else Modifier.animateItemPlacement(spring(dampingRatio = 0.82f, stiffness = 400f)))
                                ) {
                                    val bubbleShape = RoundedCornerShape(
                                        topStart = 20.dp,
                                        topEnd = 20.dp,
                                        bottomStart = if (isMine) 20.dp else 6.dp,
                                        bottomEnd = if (isMine) 6.dp else 20.dp
                                    )
                                    Column(
                                        modifier = Modifier
                                            .widthIn(max = 286.dp)
                                            .clip(bubbleShape)
                                            .background(
                                                if (isMine) NothingColors.Red
                                                else if (isLight) Color(0xFFE9E9E6)
                                                else Color(0xFF2B2D31)
                                            )
                                            .padding(horizontal = 13.dp, vertical = 9.dp)
                                    ) {
                                        if (msg.text.isNotBlank()) {
                                            Text(
                                                text = msg.text,
                                                color = if (isMine) Color.White else NothingColors.White,
                                                fontSize = 13.5.sp,
                                                lineHeight = 18.sp
                                            )
                                        }
                                        val vCard = msg.toVideoCard()
                                        if (vCard != null) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(Color(0x45000000))
                                                    .bounceClickable(scaleDown = 0.96f, haptic = false) {
                                                        NothingHaptics.tap()
                                                        onOpenVideo(vCard, 0f)
                                                    }
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .aspectRatio(16f / 9f)
                                                        .background(Color.Black)
                                                ) {
                                                    if (!vCard.thumbnailUrl.isNullOrBlank()) {
                                                        AsyncImage(
                                                            model = vCard.thumbnailUrl,
                                                            contentDescription = vCard.title,
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier.fillMaxSize()
                                                        )
                                                    }
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier
                                                            .align(Alignment.Center)
                                                            .size(34.dp)
                                                            .clip(CircleShape)
                                                            .background(Color(0xCC0A0A0F))
                                                    ) {
                                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                                    }
                                                }
                                                Text(
                                                    text = vCard.title,
                                                    color = Color.White,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 11.5.sp,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
                                                )
                                            }
                                        }
                                        if (tStr.isNotBlank() || isMine) {
                                            Spacer(modifier = Modifier.height(3.dp))
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.align(Alignment.End)
                                            ) {
                                                if (tStr.isNotBlank()) {
                                                    Text(
                                                        text = tStr,
                                                        color = if (isMine) Color(0xCCFFFFFF) else NothingColors.TextMuted,
                                                        fontFamily = FontFamily.Monospace,
                                                        fontSize = 8.5.sp
                                                    )
                                                }
                                                if (isMine) {
                                                    Icon(
                                                        imageVector = if (isReadByPeer) Icons.Rounded.DoneAll else Icons.Rounded.Done,
                                                        contentDescription = if (isReadByPeer) "Прочитано" else "Доставлено",
                                                        tint = if (isReadByPeer) ReadCheckColor else Color(0xBBFFFFFF),
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (isLastMine) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = if (isReadByPeer) "Прочитано" else "Доставлено",
                                            color = if (isReadByPeer) ReadCheckColor else NothingColors.TextMuted,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.padding(end = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = showVideoPicker,
                    enter = expandVertically(tween(200)) + fadeIn(tween(160)),
                    exit = shrinkVertically(tween(170)) + fadeOut(tween(130))
                ) {
                    val pickPool = remember(currentVideo, history, watchLater) {
                        val out = ArrayList<VideoCardItem>()
                        val seen = HashSet<String>()
                        fun addIfOk(v: VideoCardItem?) {
                            if (v != null && !v.url.startsWith("file://") && seen.add(WatchHistoryManager.canonicalKey(v.url))) {
                                out.add(v)
                            }
                        }
                        addIfOk(currentVideo)
                        watchLater.take(8).forEach { addIfOk(it) }
                        history.take(12).forEach { addIfOk(it.video) }
                        out
                    }
                    Column {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = cardBg,
                            border = cardBorder,
                            modifier = Modifier.fillMaxWidth().heightIn(max = 170.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Отправить видео", color = NothingColors.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = NothingColors.TextSecondary, modifier = Modifier.size(16.dp).clickable { showVideoPicker = false })
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                if (pickPool.isEmpty()) {
                                    Text("Открой или посмотри любое видео, чтобы отправить его другу", color = NothingColors.TextMuted, fontSize = 11.sp)
                                } else {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(pickPool, key = { "pk_${it.id}" }) { v ->
                                            Column(
                                                modifier = Modifier
                                                    .width(142.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(wellBg)
                                                    .bounceClickable(scaleDown = 0.95f, haptic = false) {
                                                        NothingHaptics.confirm()
                                                        showVideoPicker = false
                                                        scope.launch {
                                                            SocialFriendsManager.sendDirectMessage(activeFriend.code, "Посмотри это видео!", v)
                                                        }
                                                    }
                                            ) {
                                                Box(modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)) {
                                                    if (!v.thumbnailUrl.isNullOrBlank()) {
                                                        AsyncImage(model = v.thumbnailUrl, contentDescription = v.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                                    }
                                                }
                                                Text(
                                                    text = v.title,
                                                    color = NothingColors.White,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(6.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("🔥", "😂", "❤️", "👍", "😱").forEach { em ->
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(cardBg)
                                .bounceClickable(scaleDown = 0.90f) {
                                    scope.launch { SocialFriendsManager.sendDirectMessage(activeFriend.code, em) }
                                }
                                .padding(vertical = 6.dp)
                        ) {
                            Text(em, fontSize = 14.sp)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (showVideoPicker) expActiveBg else cardBg)
                            .bounceClickable(scaleDown = 0.90f) { showVideoPicker = !showVideoPicker }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VideoLibrary,
                            contentDescription = "Отправить видео",
                            tint = if (showVideoPicker) expActiveFg else NothingColors.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    OutlinedTextField(
                        value = chatInput,
                        onValueChange = { chatInput = it.take(240) },
                        placeholder = { Text("Сообщение...", color = NothingColors.TextMuted, fontSize = 13.sp) },
                        singleLine = true,
                        shape = CircleShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = cardBg,
                            unfocusedContainerColor = cardBg,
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
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(sendBtnBg)
                            .bounceClickable(enabled = chatInput.isNotBlank(), scaleDown = 0.90f) {
                                val textToSend = chatInput
                                chatInput = ""
                                scope.launch { SocialFriendsManager.sendDirectMessage(activeFriend.code, textToSend) }
                            }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Send,
                            contentDescription = "Отправить",
                            tint = if (chatInput.isNotBlank()) expActiveFg else NothingColors.TextSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = bottomPad),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Чаты",
                                color = NothingColors.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(cardBg)
                                    .bounceClickable(scaleDown = 0.94f, haptic = false) {
                                        clipboard.setText(AnnotatedString(myCode))
                                        NothingHaptics.confirm()
                                        GlassToastManager.show("Код $myCode скопирован")
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = myCode,
                                    color = NothingColors.White,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.5.sp
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Копировать", tint = NothingColors.TextSecondary, modifier = Modifier.size(12.dp))
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(expActiveBg)
                                .bounceClickable(scaleDown = 0.94f) { showAddPanel = !showAddPanel }
                                .padding(horizontal = 13.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = expActiveFg, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Добавить",
                                color = expActiveFg,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                item {
                    AnimatedVisibility(
                        visible = showAddPanel,
                        enter = expandVertically(tween(210)) + fadeIn(tween(180)),
                        exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                    ) {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = cardBg,
                            border = cardBorder,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(14.dp)) {
                                Text("Добавить друга по коду", color = NothingColors.White, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                                Text(
                                    text = "Попроси у друга его 6-значный код из вкладки «Чаты» или отправь ему свой ($myCode)",
                                    color = NothingColors.TextSecondary,
                                    fontSize = 11.5.sp
                                )
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = codeInput,
                                        onValueChange = { codeInput = it.uppercase(Locale.US).take(10) },
                                        placeholder = { Text("6 символов", color = NothingColors.TextMuted, fontSize = 13.sp) },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = wellBg,
                                            unfocusedContainerColor = wellBg,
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
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(expActiveBg)
                                            .bounceClickable(enabled = !busy && codeInput.isNotBlank(), scaleDown = 0.94f, haptic = false) {
                                                busy = true
                                                scope.launch {
                                                    val res = SocialFriendsManager.addFriendByCode(codeInput)
                                                    res.onSuccess {
                                                        NothingHaptics.confirm()
                                                        codeInput = ""
                                                        showAddPanel = false
                                                        isErr = false
                                                        statusNote = null
                                                        GlassToastManager.show("Друг ${it.name} добавлен")
                                                    }.onFailure {
                                                        isErr = true
                                                        statusNote = it.message ?: "Неверный код"
                                                    }
                                                    busy = false
                                                }
                                            }
                                            .padding(horizontal = 16.dp, vertical = 14.dp)
                                    ) {
                                        Text("OK", color = expActiveFg, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                if (!statusNote.isNullOrBlank()) {
                    item {
                        Text(
                            text = statusNote ?: "",
                            color = if (isErr) Color(0xFFFF453A) else Color(0xFF34C759),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                if (invites.isNotEmpty()) {
                    items(invites, key = { "cinv_${it.id}" }) { inv ->
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = cardBg,
                            border = BorderStroke(1.dp, Color(0xFF34C759).copy(alpha = 0.65f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(12.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${inv.fromName} зовёт смотреть вместе", color = Color(0xFF34C759), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Text(inv.title, color = NothingColors.White, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color(0xFF34C759))
                                        .bounceClickable(scaleDown = 0.94f, haptic = false) {
                                            NothingHaptics.confirm()
                                            SocialFriendsManager.dismissInvite(inv.id)
                                            onJoinRoom(inv.roomCode, inv.toVideoCard())
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Text("Войти", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }

                if (requests.isNotEmpty()) {
                    items(requests, key = { "creq_${it.fromCode}" }) { req ->
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = cardBg,
                            border = cardBorder,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(12.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(req.fromName, color = NothingColors.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text("Хочет добавить тебя в друзья (${req.fromCode})", color = NothingColors.TextSecondary, fontSize = 11.sp)
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF34C759))
                                        .bounceClickable(scaleDown = 0.90f, haptic = false) {
                                            NothingHaptics.confirm()
                                            SocialFriendsManager.acceptFriendRequest(req)
                                        }
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = "Принять", tint = Color.Black, modifier = Modifier.size(18.dp))
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(wellBg)
                                        .bounceClickable(scaleDown = 0.90f) { SocialFriendsManager.declineFriendRequest(req.fromCode) }
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Отклонить", tint = NothingColors.TextSecondary, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }

                if (friends.isNotEmpty()) {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(friends, key = { "av_${it.code}" }) { f ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .width(64.dp)
                                        .bounceClickable(scaleDown = 0.92f, haptic = false) {
                                            NothingHaptics.tap()
                                            selectedFriendCode = f.code
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(56.dp)) {
                                        YouTubeAvatar(
                                            name = f.name,
                                            avatarUrl = f.avatarUrl,
                                            size = 54.dp,
                                            fontSize = 18.sp,
                                            borderColor = when {
                                                f.currentRoomCode.isNotBlank() -> Color(0xFF34C759)
                                                f.isOnline -> Color.White
                                                else -> NothingColors.Border
                                            }
                                        )
                                        if (f.isOnline) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .size(13.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF34C759))
                                                    .border(2.dp, NothingColors.Black, CircleShape)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(5.dp))
                                    val shortChipName = if (f.name.startsWith("Зритель ")) f.name.removePrefix("Зритель ").trim().ifBlank { f.code } else f.name
                                    Text(
                                        text = shortChipName,
                                        color = NothingColors.White,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }

                if (friends.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = cardBg,
                            border = cardBorder,
                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth().padding(24.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(wellBg)
                                ) {
                                    Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null, tint = NothingColors.White, modifier = Modifier.size(26.dp))
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = "Здесь будут чаты с друзьями",
                                    color = NothingColors.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Нажми «Добавить», введи 6-значный код друга — можно переписываться, кидать друг другу видео и смотреть их синхронно.",
                                    color = NothingColors.TextSecondary,
                                    fontSize = 12.5.sp,
                                    lineHeight = 18.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(friends, key = { "dl_${it.code}" }) { friend ->
                        val lastMsg = dmMap[friend.code]?.lastOrNull()
                        val seenAt = dmReads[friend.code] ?: 0L
                        val peerReadAt = peerReads[friend.code] ?: 0L
                        val hasUnread = lastMsg != null && lastMsg.senderCode != myCode && lastMsg.timestampMs > seenAt
                        val lastWasMine = lastMsg != null && lastMsg.senderCode == myCode
                        val lastReadByPeer = lastWasMine && peerReadAt > 0L && (lastMsg?.timestampMs ?: 0L) <= peerReadAt + 3_000L
                        val friendBadge = remember(friend.name, friend.code, aclList) {
                            resolveBadge(friend.name, friend.code)
                        }
                        val previewText = when {
                            friend.currentRoomCode.isNotBlank() -> "Смотрит: ${friend.currentVideoTitle.ifBlank { "комната ${friend.currentRoomCode}" }}"
                            lastMsg == null -> "Нажми, чтобы написать сообщение"
                            lastMsg.videoId.length == 11 -> "Видео: ${lastMsg.videoTitle.ifBlank { "YouTube" }}"
                            lastWasMine -> "Ты: ${lastMsg.text}"
                            else -> lastMsg.text
                        }
                        val timeStr = if (lastMsg != null && lastMsg.timestampMs > 0L) timeFmt.format(Date(lastMsg.timestampMs)) else ""

                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = cardBg,
                            border = if (hasUnread) BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)) else cardBorder,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .bounceClickable(scaleDown = 0.975f, haptic = false) {
                                    NothingHaptics.tap()
                                    selectedFriendCode = friend.code
                                }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 12.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(46.dp)) {
                                    YouTubeAvatar(
                                        name = friend.name,
                                        avatarUrl = friend.avatarUrl,
                                        size = 44.dp,
                                        fontSize = 16.sp,
                                        borderColor = if (friend.isOnline) Color(0xFF34C759) else NothingColors.Border
                                    )
                                    if (friend.isOnline) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .size(11.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF34C759))
                                                .border(2.dp, NothingColors.Black, CircleShape)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f).padding(end = 6.dp)
                                        ) {
                                            Text(
                                                text = friend.name,
                                                color = NothingColors.White,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (!friendBadge.isNullOrBlank()) {
                                                PremiumCommentBadge(badgeSpec = friendBadge)
                                            }
                                        }
                                        if (timeStr.isNotBlank()) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                if (lastWasMine) {
                                                    Icon(
                                                        imageVector = if (lastReadByPeer) Icons.Rounded.DoneAll else Icons.Rounded.Done,
                                                        contentDescription = null,
                                                        tint = if (lastReadByPeer) ReadCheckColor else NothingColors.TextMuted,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                }
                                                Text(
                                                    text = timeStr,
                                                    color = if (hasUnread) NothingColors.White else NothingColors.TextMuted,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 10.sp
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = previewText,
                                            color = if (hasUnread) NothingColors.White else NothingColors.TextSecondary,
                                            fontWeight = if (hasUnread) FontWeight.Medium else FontWeight.Normal,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (hasUnread) {
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.White)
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
    val targetToRename = renameFriendTarget
    if (targetToRename != null) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { renameFriendTarget = null }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = if (isLight) Color.White else Color(0xFF1C1D20),
                border = cardBorder,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(18.dp)) {
                    Text("Имя контакта (${targetToRename.code})", color = NothingColors.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    OutlinedTextField(
                        value = renameDraft,
                        onValueChange = { renameDraft = it.replace('\r', ' ').replace('\n', ' ').take(24) },
                        placeholder = { Text("Например: Влад", color = NothingColors.TextMuted, fontSize = 13.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = wellBg,
                            unfocusedContainerColor = wellBg,
                            focusedBorderColor = if (isLight) Color(0xFF141518) else Color(0x66FFFFFF),
                            unfocusedBorderColor = Color.Transparent,
                            focusedTextColor = NothingColors.White,
                            unfocusedTextColor = NothingColors.White,
                            cursorColor = NothingColors.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(wellBg)
                                .clickable { renameFriendTarget = null }
                                .padding(vertical = 10.dp)
                        ) {
                            Text("Отмена", color = NothingColors.TextSecondary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1.3f)
                                .clip(CircleShape)
                                .background(expActiveBg)
                                .clickable {
                                    SocialFriendsManager.renameFriend(targetToRename.code, renameDraft)
                                    NothingHaptics.confirm()
                                    GlassToastManager.show("Имя обновлено")
                                    renameFriendTarget = null
                                }
                                .padding(vertical = 10.dp)
                        ) {
                            Text("Сохранить", color = expActiveFg, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}
