package com.nothingtube.app.ui.player

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.nothingtube.app.ui.theme.NothingColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference
import kotlin.coroutines.resume
import kotlin.math.roundToInt

private const val AMB_SRC_W = 64
private const val AMB_SRC_H = 36
private const val AMB_SIDE_BLEED = 18
private const val AMB_TOP_BLEED = 12
private const val AMB_BOT_BLEED = 32
private const val AMB_COMP_W = AMB_SIDE_BLEED + AMB_SRC_W + AMB_SIDE_BLEED
private const val AMB_COMP_H = AMB_TOP_BLEED + AMB_SRC_H + AMB_BOT_BLEED

internal object PlayerAmbientBridge {
    @Volatile
    private var exoSurfaceRef: WeakReference<View>? = null

    private val _liveAccentColor = kotlinx.coroutines.flow.MutableStateFlow(Color(0xFFD71921))
    val liveAccentColor: kotlinx.coroutines.flow.StateFlow<Color> = _liveAccentColor

    fun updateLiveAccent(color: Color) {
        _liveAccentColor.value = color
    }

    private val copyThread: HandlerThread by lazy {
        HandlerThread("AmbientPixelCopy", android.os.Process.THREAD_PRIORITY_BACKGROUND).apply {
            isDaemon = true
            start()
        }
    }

    val copyHandler: Handler by lazy { Handler(copyThread.looper) }

    fun setExoSurface(view: View?) {
        exoSurfaceRef = if (view != null) WeakReference(view) else null
    }

    fun getExoSurface(): View? = exoSurfaceRef?.get()
}

@Composable
internal fun rememberEffectivePipMode(isInPipMode: Boolean): Boolean {
    val cfg = LocalConfiguration.current
    val act = LocalContext.current as? Activity
    val byActivity = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
        act?.isInPictureInPictureMode == true
    val byTinyWindow = cfg.screenWidthDp in 1..310 && cfg.screenHeightDp in 1..300
    return isInPipMode || byActivity || byTinyWindow
}

private data class AmbientPalette(
    val left: Color = Color(0xFF3A1A22),
    val center: Color = Color(0xFF282032),
    val right: Color = Color(0xFF1A2838),
    val top: Color = Color(0xFF2B1C28)
)

@Composable
internal fun PlayerAmbientGlowBackdrop(
    thumbnailUrl: String?,
    isPlaying: Boolean,
    isVideoReady: Boolean = false,
    usingExo: Boolean = false,
    videoBoundsRect: Rect? = null,
    enabled: Boolean = true,
    intensity: Float = 0.58f,
    liveCapture: Boolean = true,
    mode: String = "video",
    reach: Float = 0.65f,
    blurDp: Int = 32,
    topInsetPx: Float = 0f,
    isFullscreen: Boolean = false,
    videoAspectRatio: Float = 16f / 9f,
    modifier: Modifier = Modifier
) {
    if (!enabled) return
    val context = LocalContext.current
    val activity = context as? Activity
    val latestBounds by rememberUpdatedState(videoBoundsRect)
    val latestBlurDp by rememberUpdatedState(blurDp)
    val isVideoContinuation = mode == "video"

    var palette by remember(thumbnailUrl) { mutableStateOf(AmbientPalette()) }
    val bmpRing = remember {
        Array(3) { Bitmap.createBitmap(AMB_COMP_W, AMB_COMP_H, Bitmap.Config.ARGB_8888) }
    }
    val imgRing = remember(bmpRing) { bmpRing.map { it.asImageBitmap() } }
    val sampleBitmap = remember { Bitmap.createBitmap(AMB_SRC_W, AMB_SRC_H, Bitmap.Config.ARGB_8888) }
    val rawPixels = remember { IntArray(AMB_SRC_W * AMB_SRC_H) }
    val smoothedRgb = remember(thumbnailUrl) { FloatArray(AMB_SRC_W * AMB_SRC_H * 3) }
    val targetRgb = remember(thumbnailUrl) { FloatArray(AMB_SRC_W * AMB_SRC_H * 3) }
    val compBuf = remember { IntArray(AMB_COMP_W * AMB_COMP_H) }
    val tempBuf = remember { IntArray(AMB_COMP_W * AMB_COMP_H) }
    val stateFlags = remember(thumbnailUrl) { IntArray(3) } // [0]=hasInit, [1]=ringIdx, [2]=blackStreak

    var activeFrame by remember(thumbnailUrl) { mutableStateOf<ImageBitmap?>(null) }
    var frameTick by remember(thumbnailUrl) { mutableIntStateOf(0) }

    fun publishSmoothedFrame(blurRadiusDp: Int) {
        val idx = stateFlags[1]
        stateFlags[1] = (idx + 1) % bmpRing.size
        renderSmoothedToBitmap(smoothedRgb, compBuf, tempBuf, bmpRing[idx], blurRadiusDp)
        activeFrame = imgRing[idx]
        frameTick++
    }

    LaunchedEffect(thumbnailUrl, isVideoContinuation, blurDp) {
        val url = thumbnailUrl?.trim().orEmpty()
        if (url.isBlank()) return@LaunchedEffect
        val extracted = withContext(Dispatchers.IO) {
            try {
                val req = ImageRequest.Builder(context)
                    .data(url)
                    .size(AMB_SRC_W, AMB_SRC_H)
                    .allowHardware(false)
                    .build()
                val res = Coil.imageLoader(context).execute(req)
                val bmp = ((res as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
                if (bmp != null && !bmp.isRecycled && (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || bmp.config != Bitmap.Config.HARDWARE)) {
                    val scaled = if (bmp.width == AMB_SRC_W && bmp.height == AMB_SRC_H) bmp else Bitmap.createScaledBitmap(bmp, AMB_SRC_W, AMB_SRC_H, true)
                    val px = IntArray(AMB_SRC_W * AMB_SRC_H)
                    scaled.getPixels(px, 0, AMB_SRC_W, 0, 0, AMB_SRC_W, AMB_SRC_H)
                    val pal = extractAmbientPaletteFromPixels(px, AMB_SRC_W, AMB_SRC_H)
                    if (scaled !== bmp) scaled.recycle()
                    Pair(pal, px)
                } else null
            } catch (_: Throwable) {
                null
            }
        }
        if (extracted != null) {
            extracted.first?.let {
                palette = it
                PlayerAmbientBridge.updateLiveAccent(it.center)
            }
            if (isVideoContinuation) {
                if (stateFlags[0] == 0) {
                    fillRgbFromPixels(extracted.second, smoothedRgb)
                    fillRgbFromPixels(extracted.second, targetRgb)
                    stateFlags[0] = 1
                    publishSmoothedFrame(blurDp)
                } else if (!isPlaying || !isVideoReady) {
                    publishSmoothedFrame(blurDp)
                }
            }
        }
    }

    LaunchedEffect(thumbnailUrl, isPlaying, isVideoReady, usingExo, liveCapture, isVideoContinuation) {
        if (!liveCapture || !isPlaying || !isVideoReady || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return@LaunchedEffect
        delay(220L)
        while (isActive) {
            val copied = copyLiveVideoFrame(
                usingExo = usingExo,
                activity = activity,
                bounds = latestBounds,
                dest = sampleBitmap
            )
            if (copied) {
                val frameValid = withContext(Dispatchers.Default) {
                    sampleBitmap.getPixels(rawPixels, 0, AMB_SRC_W, 0, 0, AMB_SRC_W, AMB_SRC_H)
                    val nonBlack = countNonBlackPixels(rawPixels)
                    if (nonBlack < 18 && stateFlags[0] == 1 && stateFlags[2] < 3) {
                        stateFlags[2]++
                        Pair(false, null)
                    } else {
                        stateFlags[2] = if (nonBlack < 18) stateFlags[2] + 1 else 0
                        if (isVideoContinuation) {
                            fillRgbFromPixels(rawPixels, targetRgb)
                            if (stateFlags[0] == 0) {
                                System.arraycopy(targetRgb, 0, smoothedRgb, 0, targetRgb.size)
                                stateFlags[0] = 1
                            }
                        }
                        val pal = extractAmbientPaletteFromPixels(rawPixels, AMB_SRC_W, AMB_SRC_H)
                        Pair(true, pal)
                    }
                }
                frameValid.second?.let {
                    palette = it
                    PlayerAmbientBridge.updateLiveAccent(it.center)
                }
                if (isVideoContinuation && stateFlags[0] == 1) {
                    repeat(3) {
                        if (!isActive) return@LaunchedEffect
                        val bDp = latestBlurDp
                        withContext(Dispatchers.Default) {
                            stepSmoothRgb(smoothedRgb, targetRgb, 0.24f)
                        }
                        publishSmoothedFrame(bDp)
                        delay(55L)
                    }
                } else {
                    delay(460L)
                }
            } else {
                delay(320L)
            }
        }
    }

    val leftColor by animateColorAsState(palette.left, tween(650), label = "ambLeft")
    val centerColor by animateColorAsState(palette.center, tween(650), label = "ambCenter")
    val rightColor by animateColorAsState(palette.right, tween(650), label = "ambRight")
    val topColor by animateColorAsState(palette.top, tween(650), label = "ambTop")
    val safeIntensity = intensity.coerceIn(0.15f, 1.0f)
    val safeReach = reach.coerceIn(0.25f, 1.0f)
    val targetAlpha = if (isVideoContinuation) {
        if (isPlaying) (0.30f + safeIntensity * 0.70f).coerceIn(0.28f, 1.0f) else (0.24f + safeIntensity * 0.50f)
    } else {
        if (isPlaying) safeIntensity else (safeIntensity * 0.52f)
    }
    val glowAlpha by animateFloatAsState(targetAlpha, tween(420), label = "ambAlpha")
    val baseBg = if (isFullscreen) Color.Black else NothingColors.Black
    val isLight = !isFullscreen && NothingColors.isLightTheme
    val safeAspect = videoAspectRatio.coerceIn(0.45f, 2.5f)

    Canvas(modifier = modifier) {
        @Suppress("UNUSED_VARIABLE")
        val tickGuard = frameTick
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas

        val frame = activeFrame
        if (isFullscreen) {
            val screenAspect = w / h
            val isPillarbox = screenAspect > safeAspect + 0.02f
            if (isVideoContinuation && frame != null) {
                val wPx = w.roundToInt().coerceAtLeast(1)
                val hPx = h.roundToInt().coerceAtLeast(1)
                if (isPillarbox) {
                    val vidW = (h * safeAspect).coerceAtMost(w)
                    val sideW = ((w - vidW) * 0.5f).coerceAtLeast(1f)
                    val sidePx = sideW.roundToInt().coerceAtLeast(1)
                    val vidWPx = vidW.roundToInt().coerceAtLeast(1)
                    val rightStartPx = (sidePx + vidWPx).coerceAtMost(wPx)
                    val rightW = (wPx - rightStartPx).coerceAtLeast(1)
                    drawImage(
                        image = frame,
                        srcOffset = IntOffset(0, AMB_TOP_BLEED),
                        srcSize = IntSize(AMB_SIDE_BLEED, AMB_SRC_H),
                        dstOffset = IntOffset(0, 0),
                        dstSize = IntSize(sidePx + 4, hPx),
                        alpha = glowAlpha,
                        filterQuality = FilterQuality.High
                    )
                    drawImage(
                        image = frame,
                        srcOffset = IntOffset(AMB_SIDE_BLEED, AMB_TOP_BLEED),
                        srcSize = IntSize(AMB_SRC_W, AMB_SRC_H),
                        dstOffset = IntOffset(sidePx, 0),
                        dstSize = IntSize(vidWPx, hPx),
                        alpha = glowAlpha,
                        filterQuality = FilterQuality.High
                    )
                    drawImage(
                        image = frame,
                        srcOffset = IntOffset(AMB_SIDE_BLEED + AMB_SRC_W, AMB_TOP_BLEED),
                        srcSize = IntSize(AMB_SIDE_BLEED, AMB_SRC_H),
                        dstOffset = IntOffset((rightStartPx - 4).coerceAtLeast(0), 0),
                        dstSize = IntSize(rightW + 4, hPx),
                        alpha = glowAlpha,
                        filterQuality = FilterQuality.High
                    )
                    val edgeFadeW = (sideW * (0.95f - safeReach * 0.55f)).coerceIn(6f, sideW)
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.26f), Color.Transparent),
                            startX = 0f,
                            endX = edgeFadeW
                        ),
                        topLeft = Offset.Zero,
                        size = Size(edgeFadeW, h)
                    )
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.26f)),
                            startX = w - edgeFadeW,
                            endX = w
                        ),
                        topLeft = Offset(w - edgeFadeW, 0f),
                        size = Size(edgeFadeW, h)
                    )
                } else {
                    val vidH = (w / safeAspect).coerceAtMost(h)
                    val barH = ((h - vidH) * 0.5f).coerceAtLeast(1f)
                    val barPx = barH.roundToInt().coerceAtLeast(1)
                    val vidHPx = vidH.roundToInt().coerceAtLeast(1)
                    val botStartPx = (barPx + vidHPx).coerceAtMost(hPx)
                    val botH = (hPx - botStartPx).coerceAtLeast(1)
                    drawImage(
                        image = frame,
                        srcOffset = IntOffset(AMB_SIDE_BLEED, 0),
                        srcSize = IntSize(AMB_SRC_W, AMB_TOP_BLEED),
                        dstOffset = IntOffset(0, 0),
                        dstSize = IntSize(wPx, barPx + 4),
                        alpha = glowAlpha,
                        filterQuality = FilterQuality.High
                    )
                    drawImage(
                        image = frame,
                        srcOffset = IntOffset(AMB_SIDE_BLEED, AMB_TOP_BLEED),
                        srcSize = IntSize(AMB_SRC_W, AMB_SRC_H),
                        dstOffset = IntOffset(0, barPx),
                        dstSize = IntSize(wPx, vidHPx),
                        alpha = glowAlpha,
                        filterQuality = FilterQuality.High
                    )
                    drawImage(
                        image = frame,
                        srcOffset = IntOffset(AMB_SIDE_BLEED, AMB_TOP_BLEED + AMB_SRC_H),
                        srcSize = IntSize(AMB_SRC_W, AMB_BOT_BLEED),
                        dstOffset = IntOffset(0, (botStartPx - 4).coerceAtLeast(0)),
                        dstSize = IntSize(wPx, botH + 4),
                        alpha = glowAlpha,
                        filterQuality = FilterQuality.High
                    )
                    val edgeFadeH = (barH * (0.95f - safeReach * 0.55f)).coerceIn(6f, barH)
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.26f), Color.Transparent),
                            startY = 0f,
                            endY = edgeFadeH
                        ),
                        topLeft = Offset.Zero,
                        size = Size(w, edgeFadeH)
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.26f)),
                            startY = h - edgeFadeH,
                            endY = h
                        ),
                        topLeft = Offset(0f, h - edgeFadeH),
                        size = Size(w, edgeFadeH)
                    )
                }
            } else {
                val rad = maxOf(w, h) * (0.38f + safeReach * 0.25f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(leftColor.copy(alpha = glowAlpha * 0.92f), Color.Transparent),
                        center = Offset(w * 0.08f, h * 0.50f),
                        radius = rad
                    ),
                    radius = rad,
                    center = Offset(w * 0.08f, h * 0.50f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(rightColor.copy(alpha = glowAlpha * 0.92f), Color.Transparent),
                        center = Offset(w * 0.92f, h * 0.50f),
                        radius = rad
                    ),
                    radius = rad,
                    center = Offset(w * 0.92f, h * 0.50f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(topColor.copy(alpha = glowAlpha * 0.65f), Color.Transparent),
                        center = Offset(w * 0.50f, h * 0.06f),
                        radius = rad * 0.85f
                    ),
                    radius = rad * 0.85f,
                    center = Offset(w * 0.50f, h * 0.06f)
                )
            }
            return@Canvas
        }

        val vTop = topInsetPx.coerceIn(0f, h * 0.25f)
        val vHeight = (w * 9f / 16f).coerceAtMost(h * 0.48f)
        val vBottom = (vTop + vHeight).coerceAtMost(h)

        if (isVideoContinuation && frame != null) {
            val wPx = w.roundToInt().coerceAtLeast(1)
            val topPx = vTop.roundToInt().coerceAtLeast(0)
            val vHPx = vHeight.roundToInt().coerceAtLeast(1)
            val botPx = vBottom.roundToInt().coerceAtLeast(1)
            val availBelow = (h - vBottom).coerceAtLeast(1f)
            val reachPx = (availBelow * safeReach).roundToInt().coerceAtLeast(96)

            if (topPx > 0) {
                drawImage(
                    image = frame,
                    srcOffset = IntOffset(AMB_SIDE_BLEED, 0),
                    srcSize = IntSize(AMB_SRC_W, AMB_TOP_BLEED),
                    dstOffset = IntOffset(0, 0),
                    dstSize = IntSize(wPx, topPx + 3),
                    alpha = glowAlpha,
                    filterQuality = FilterQuality.High
                )
            }
            drawImage(
                image = frame,
                srcOffset = IntOffset(AMB_SIDE_BLEED, AMB_TOP_BLEED),
                srcSize = IntSize(AMB_SRC_W, AMB_SRC_H),
                dstOffset = IntOffset(0, topPx),
                dstSize = IntSize(wPx, vHPx + 3),
                alpha = glowAlpha,
                filterQuality = FilterQuality.High
            )
            drawImage(
                image = frame,
                srcOffset = IntOffset(AMB_SIDE_BLEED, AMB_TOP_BLEED + AMB_SRC_H),
                srcSize = IntSize(AMB_SRC_W, AMB_BOT_BLEED),
                dstOffset = IntOffset(0, botPx),
                dstSize = IntSize(wPx, reachPx),
                alpha = glowAlpha,
                filterQuality = FilterQuality.High
            )

            if (vTop > 1f) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            (if (isLight) Color.White else Color.Black).copy(alpha = 0.24f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = vTop
                    ),
                    topLeft = Offset.Zero,
                    size = Size(w, vTop)
                )
            }
            val fadeEnd = (vBottom + reachPx.toFloat()).coerceAtMost(h)
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.00f to Color.Transparent,
                        0.22f to baseBg.copy(alpha = if (isLight) 0.14f else 0.18f),
                        0.55f to baseBg.copy(alpha = if (isLight) 0.52f else 0.56f),
                        0.84f to baseBg.copy(alpha = 0.90f),
                        1.00f to baseBg
                    ),
                    startY = vBottom,
                    endY = fadeEnd
                ),
                topLeft = Offset(0f, vBottom),
                size = Size(w, (fadeEnd - vBottom).coerceAtLeast(1f))
            )
            if (fadeEnd < h) {
                drawRect(
                    color = baseBg,
                    topLeft = Offset(0f, fadeEnd),
                    size = Size(w, h - fadeEnd)
                )
            }
        } else {
            val radScale = 0.65f + safeReach * 0.55f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(topColor.copy(alpha = glowAlpha * 0.65f), Color.Transparent),
                    center = Offset(w * 0.50f, vTop + vHeight * 0.14f),
                    radius = w * 0.78f * radScale
                ),
                radius = w * 0.78f * radScale,
                center = Offset(w * 0.50f, vTop + vHeight * 0.14f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(leftColor.copy(alpha = glowAlpha), Color.Transparent),
                    center = Offset(w * 0.14f, vBottom * 0.98f),
                    radius = w * 0.78f * radScale
                ),
                radius = w * 0.78f * radScale,
                center = Offset(w * 0.14f, vBottom * 0.98f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(centerColor.copy(alpha = glowAlpha * 0.95f), Color.Transparent),
                    center = Offset(w * 0.50f, vBottom + vHeight * 0.16f),
                    radius = w * 0.88f * radScale
                ),
                radius = w * 0.88f * radScale,
                center = Offset(w * 0.50f, vBottom + vHeight * 0.16f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(rightColor.copy(alpha = glowAlpha), Color.Transparent),
                    center = Offset(w * 0.86f, vBottom * 0.98f),
                    radius = w * 0.78f * radScale
                ),
                radius = w * 0.78f * radScale,
                center = Offset(w * 0.86f, vBottom * 0.98f)
            )
        }
    }
}

private fun countNonBlackPixels(pixels: IntArray): Int {
    var count = 0
    var i = 0
    while (i < pixels.size) {
        val px = pixels[i]
        val sum = ((px ushr 16) and 0xFF) + ((px ushr 8) and 0xFF) + (px and 0xFF)
        if (sum >= 18) count++
        i += 2
    }
    return count
}

private fun fillRgbFromPixels(pixels: IntArray, outRgb: FloatArray) {
    var idx = 0
    for (i in pixels.indices) {
        val px = pixels[i]
        outRgb[idx++] = ((px ushr 16) and 0xFF).toFloat()
        outRgb[idx++] = ((px ushr 8) and 0xFF).toFloat()
        outRgb[idx++] = (px and 0xFF).toFloat()
    }
}

private fun stepSmoothRgb(smoothed: FloatArray, target: FloatArray, factor: Float) {
    val keep = 1f - factor
    for (i in smoothed.indices) {
        smoothed[i] = smoothed[i] * keep + target[i] * factor
    }
}

private fun renderSmoothedToBitmap(
    smoothedRgb: FloatArray,
    comp: IntArray,
    temp: IntArray,
    dest: Bitmap,
    blurDp: Int
) {
    // 1. Заполняем центр кадра
    for (y in 0 until AMB_SRC_H) {
        val dstRow = (AMB_TOP_BLEED + y) * AMB_COMP_W + AMB_SIDE_BLEED
        var srcBase = y * AMB_SRC_W * 3
        for (x in 0 until AMB_SRC_W) {
            val r = smoothedRgb[srcBase++].toInt().coerceIn(0, 255)
            val g = smoothedRgb[srcBase++].toInt().coerceIn(0, 255)
            val b = smoothedRgb[srcBase++].toInt().coerceIn(0, 255)
            comp[dstRow + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }
    // 2. Зеркальное продолжение вверх и вниз
    for (y in 0 until AMB_TOP_BLEED) {
        val sy = (AMB_TOP_BLEED - 1 - y).coerceIn(0, AMB_SRC_H - 1)
        System.arraycopy(
            comp, (AMB_TOP_BLEED + sy) * AMB_COMP_W + AMB_SIDE_BLEED,
            comp, y * AMB_COMP_W + AMB_SIDE_BLEED,
            AMB_SRC_W
        )
    }
    for (y in 0 until AMB_BOT_BLEED) {
        val sy = (AMB_SRC_H - 1 - y).coerceIn(0, AMB_SRC_H - 1)
        System.arraycopy(
            comp, (AMB_TOP_BLEED + sy) * AMB_COMP_W + AMB_SIDE_BLEED,
            comp, (AMB_TOP_BLEED + AMB_SRC_H + y) * AMB_COMP_W + AMB_SIDE_BLEED,
            AMB_SRC_W
        )
    }
    // 3. Зеркальное продолжение влево и вправо по всей высоте
    for (y in 0 until AMB_COMP_H) {
        val row = y * AMB_COMP_W
        for (x in 0 until AMB_SIDE_BLEED) {
            val lx = (AMB_SIDE_BLEED + (AMB_SIDE_BLEED - 1 - x)).coerceIn(AMB_SIDE_BLEED, AMB_SIDE_BLEED + AMB_SRC_W - 1)
            comp[row + x] = comp[row + lx]
            val rx = (AMB_SIDE_BLEED + AMB_SRC_W - 1 - x).coerceIn(AMB_SIDE_BLEED, AMB_SIDE_BLEED + AMB_SRC_W - 1)
            comp[row + AMB_SIDE_BLEED + AMB_SRC_W + x] = comp[row + rx]
        }
    }
    val radius = ((blurDp - 6) / 5.5f).roundToInt().coerceIn(1, 10)
    repeat(2) {
        boxBlurHorizontal(comp, temp, AMB_COMP_W, AMB_COMP_H, radius)
        boxBlurVertical(temp, comp, AMB_COMP_W, AMB_COMP_H, radius)
    }
    dest.setPixels(comp, 0, AMB_COMP_W, 0, 0, AMB_COMP_W, AMB_COMP_H)
}

private fun boxBlurHorizontal(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
    val div = r * 2 + 1
    for (y in 0 until h) {
        val row = y * w
        var rs = 0
        var gs = 0
        var bs = 0
        for (kx in -r..r) {
            val p = src[row + kx.coerceIn(0, w - 1)]
            rs += (p ushr 16) and 0xFF
            gs += (p ushr 8) and 0xFF
            bs += p and 0xFF
        }
        for (x in 0 until w) {
            dst[row + x] = (0xFF shl 24) or ((rs / div) shl 16) or ((gs / div) shl 8) or (bs / div)
            val outP = src[row + (x - r).coerceIn(0, w - 1)]
            val inP = src[row + (x + r + 1).coerceIn(0, w - 1)]
            rs += ((inP ushr 16) and 0xFF) - ((outP ushr 16) and 0xFF)
            gs += ((inP ushr 8) and 0xFF) - ((outP ushr 8) and 0xFF)
            bs += (inP and 0xFF) - (outP and 0xFF)
        }
    }
}

private fun boxBlurVertical(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
    val div = r * 2 + 1
    for (x in 0 until w) {
        var rs = 0
        var gs = 0
        var bs = 0
        for (ky in -r..r) {
            val p = src[ky.coerceIn(0, h - 1) * w + x]
            rs += (p ushr 16) and 0xFF
            gs += (p ushr 8) and 0xFF
            bs += p and 0xFF
        }
        for (y in 0 until h) {
            dst[y * w + x] = (0xFF shl 24) or ((rs / div) shl 16) or ((gs / div) shl 8) or (bs / div)
            val outP = src[(y - r).coerceIn(0, h - 1) * w + x]
            val inP = src[(y + r + 1).coerceIn(0, h - 1) * w + x]
            rs += ((inP ushr 16) and 0xFF) - ((outP ushr 16) and 0xFF)
            gs += ((inP ushr 8) and 0xFF) - ((outP ushr 8) and 0xFF)
            bs += (inP and 0xFF) - (outP and 0xFF)
        }
    }
}

private suspend fun copyLiveVideoFrame(
    usingExo: Boolean,
    activity: Activity?,
    bounds: Rect?,
    dest: Bitmap
): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
    if (usingExo) {
        val surfaceView = PlayerAmbientBridge.getExoSurface()
        if (surfaceView is TextureView && surfaceView.isAvailable && surfaceView.width > 0 && surfaceView.height > 0) {
            return try {
                surfaceView.getBitmap(dest)
                true
            } catch (_: Throwable) {
                false
            }
        }
        if (surfaceView is SurfaceView && surfaceView.isAttachedToWindow && surfaceView.width > 0 && surfaceView.height > 0 && surfaceView.holder?.surface?.isValid == true) {
            return suspendCancellableCoroutine { cont ->
                try {
                    PixelCopy.request(
                        surfaceView,
                        dest,
                        { result ->
                            if (cont.isActive) cont.resume(result == PixelCopy.SUCCESS)
                        },
                        PlayerAmbientBridge.copyHandler
                    )
                } catch (_: Throwable) {
                    if (cont.isActive) cont.resume(false)
                }
            }
        }
    }
    val win = activity?.window ?: return false
    val decor = win.decorView
    if (decor.width <= 16 || decor.height <= 16 || bounds == null) return false
    val left = bounds.left.coerceIn(0, (decor.width - 2).coerceAtLeast(0))
    val top = bounds.top.coerceIn(0, (decor.height - 2).coerceAtLeast(0))
    val right = bounds.right.coerceIn(left + 1, decor.width.coerceAtLeast(left + 1))
    val bottom = bounds.bottom.coerceIn(top + 1, decor.height.coerceAtLeast(top + 1))
    if (right - left < 16 || bottom - top < 16) return false
    val safeRect = Rect(left, top, right, bottom)
    return suspendCancellableCoroutine { cont ->
        try {
            PixelCopy.request(
                win,
                safeRect,
                dest,
                { result ->
                    if (cont.isActive) cont.resume(result == PixelCopy.SUCCESS)
                },
                PlayerAmbientBridge.copyHandler
            )
        } catch (_: Throwable) {
            if (cont.isActive) cont.resume(false)
        }
    }
}

private fun extractAmbientPaletteFromPixels(pixels: IntArray, w: Int, h: Int): AmbientPalette? {
    if (w < 3 || h < 3 || pixels.size < w * h) return null
    val stepX = (w / 16).coerceAtLeast(1)
    val stepY = (h / 10).coerceAtLeast(1)
    val t1 = w / 3
    val t2 = (w * 2) / 3
    val midY = (h / 2).coerceIn(1, h - 1)

    var nonBlackPixels = 0
    val hsv = FloatArray(3)
    fun sampleZone(x0: Int, x1: Int, y0: Int, y1: Int): Color {
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var cnt = 0L
        var allR = 0L
        var allG = 0L
        var allB = 0L
        var allCnt = 0L
        var y = y0
        while (y < y1) {
            val row = y * w
            var x = x0
            while (x < x1) {
                val px = pixels[row + x]
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                if (r + g + b >= 18) nonBlackPixels++
                allR += r
                allG += g
                allB += b
                allCnt++
                if (r + g + b >= 38) {
                    rSum += r
                    gSum += g
                    bSum += b
                    cnt++
                }
                x += stepX
            }
            y += stepY
        }
        val useR = if (cnt > 0L) (rSum / cnt).toInt() else if (allCnt > 0L) (allR / allCnt).toInt() else 48
        val useG = if (cnt > 0L) (gSum / cnt).toInt() else if (allCnt > 0L) (allG / allCnt).toInt() else 34
        val useB = if (cnt > 0L) (bSum / cnt).toInt() else if (allCnt > 0L) (allB / allCnt).toInt() else 54
        android.graphics.Color.RGBToHSV(useR, useG, useB, hsv)
        hsv[1] = (hsv[1] * 1.45f).coerceIn(0.28f, 0.94f)
        hsv[2] = hsv[2].coerceIn(0.36f, 0.88f)
        return Color(android.graphics.Color.HSVToColor(hsv))
    }

    val topColor = sampleZone(0, w, 0, midY)
    val leftColor = sampleZone(0, t1, midY, h)
    val centerColor = sampleZone(t1, t2, midY, h)
    val rightColor = sampleZone(t2, w, midY, h)
    if (nonBlackPixels < 4) return null
    return AmbientPalette(left = leftColor, center = centerColor, right = rightColor, top = topColor)
}
