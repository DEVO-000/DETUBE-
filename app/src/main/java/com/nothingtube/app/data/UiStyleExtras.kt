package com.nothingtube.app.data

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream

object UiStyleExtras {
    private const val PREFS = "nothingtube_style_extras_v1"
    private const val KEY_DYNAMIC_COLORS = "dynamic_colors_m3"
    private const val KEY_FONT_STYLE = "app_font_style"
    private const val KEY_CUSTOM_FONT_PATH = "custom_font_path_v1"
    private const val KEY_CUSTOM_FONT_NAME = "custom_font_name_v1"
    private const val KEY_HIDE_FEED_VIEWS = "hide_feed_views"
    private const val KEY_AVATAR_SHAPE = "avatar_shape_v1"
    private const val KEY_AVATAR_SPIN = "avatar_spin_v1"
    private const val KEY_HIDE_LIVE_STREAMS = "hide_live_streams_v1"
    private const val KEY_HIDE_OLD_VIDEOS = "hide_old_videos_v1"

    @Volatile private var prefs: SharedPreferences? = null

    private val _dynamicColorsEnabled = MutableStateFlow(false)
    val dynamicColorsEnabled: StateFlow<Boolean> = _dynamicColorsEnabled.asStateFlow()

    private val _appFontStyle = MutableStateFlow("default")
    val appFontStyle: StateFlow<String> = _appFontStyle.asStateFlow()

    private val _customFontPath = MutableStateFlow("")
    val customFontPath: StateFlow<String> = _customFontPath.asStateFlow()

    private val _customFontName = MutableStateFlow("")
    val customFontName: StateFlow<String> = _customFontName.asStateFlow()

    private val _hideFeedViews = MutableStateFlow(false)
    val hideFeedViews: StateFlow<Boolean> = _hideFeedViews.asStateFlow()

    private val _avatarShape = MutableStateFlow("circle")
    val avatarShape: StateFlow<String> = _avatarShape.asStateFlow()

    private val _avatarSpinEnabled = MutableStateFlow(false)
    val avatarSpinEnabled: StateFlow<Boolean> = _avatarSpinEnabled.asStateFlow()

    private val _hideLiveStreams = MutableStateFlow(false)
    val hideLiveStreams: StateFlow<Boolean> = _hideLiveStreams.asStateFlow()

    private val _hideOldVideos = MutableStateFlow(false)
    val hideOldVideos: StateFlow<Boolean> = _hideOldVideos.asStateFlow()

    fun ensureInit(context: Context) {
        if (prefs != null) return
        synchronized(this) {
            if (prefs != null) return
            val sp = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            prefs = sp
            _dynamicColorsEnabled.value = sp.getBoolean(KEY_DYNAMIC_COLORS, false)
            val savedFontPath = sp.getString(KEY_CUSTOM_FONT_PATH, "").orEmpty()
            val savedFontName = sp.getString(KEY_CUSTOM_FONT_NAME, "").orEmpty()
            val hasValidCustom = savedFontPath.isNotBlank() && File(savedFontPath).exists()
            _customFontPath.value = if (hasValidCustom) savedFontPath else ""
            _customFontName.value = if (hasValidCustom) savedFontName else ""
            val savedFont = sp.getString(KEY_FONT_STYLE, "default") ?: "default"
            _appFontStyle.value = when {
                savedFont == "custom" && hasValidCustom -> "custom"
                savedFont in listOf("default", "serif", "mono") -> savedFont
                else -> "default"
            }
            _hideFeedViews.value = sp.getBoolean(KEY_HIDE_FEED_VIEWS, false)
            val savedShape = sp.getString(KEY_AVATAR_SHAPE, "circle") ?: "circle"
            _avatarShape.value = if (savedShape in listOf("circle", "squircle", "cookie", "wave")) savedShape else "circle"
            _avatarSpinEnabled.value = sp.getBoolean(KEY_AVATAR_SPIN, false)
            _hideLiveStreams.value = sp.getBoolean(KEY_HIDE_LIVE_STREAMS, false)
            _hideOldVideos.value = sp.getBoolean(KEY_HIDE_OLD_VIDEOS, false)
        }
    }

    fun setDynamicColorsEnabled(context: Context, enabled: Boolean) {
        ensureInit(context)
        _dynamicColorsEnabled.value = enabled
        prefs?.edit()?.putBoolean(KEY_DYNAMIC_COLORS, enabled)?.apply()
    }

    fun setAppFontStyle(context: Context, style: String) {
        ensureInit(context)
        val safe = if (style in listOf("default", "serif", "mono", "custom")) style else "default"
        _appFontStyle.value = safe
        prefs?.edit()?.putString(KEY_FONT_STYLE, safe)?.apply()
    }

    fun importCustomFontFromUri(context: Context, uri: Uri): Result<String> {
        ensureInit(context)
        return try {
            val cr = context.contentResolver
            var displayName = "Свой шрифт"
            try {
                cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val n = c.getString(0)?.trim().orEmpty()
                        if (n.isNotBlank()) displayName = n
                    }
                }
            } catch (_: Throwable) {}
            val ext = displayName.substringAfterLast('.', "").lowercase().takeIf { it in listOf("ttf", "otf", "ttc") } ?: "ttf"
            val dir = File(context.applicationContext.filesDir, "custom_fonts").apply { if (!exists()) mkdirs() }
            val tmp = File(dir, "tmp_${System.currentTimeMillis()}.$ext")
            val copiedBytes = cr.openInputStream(uri)?.use { ins ->
                FileOutputStream(tmp).use { fos ->
                    val buf = ByteArray(16_384)
                    var total = 0L
                    while (true) {
                        val n = ins.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > 20L * 1024L * 1024L) {
                            throw IllegalArgumentException("Файл шрифта слишком большой (макс. 20 МБ)")
                        }
                        fos.write(buf, 0, n)
                    }
                    fos.flush()
                    total
                }
            } ?: throw IllegalArgumentException("Не удалось прочитать файл")
            if (copiedBytes < 64L) {
                tmp.delete()
                return Result.failure(IllegalArgumentException("Файл слишком маленький для шрифта"))
            }
            val hdr = ByteArray(4)
            tmp.inputStream().use { it.read(hdr) }
            val b0 = hdr[0].toInt() and 0xFF
            val b1 = hdr[1].toInt() and 0xFF
            val b2 = hdr[2].toInt() and 0xFF
            val b3 = hdr[3].toInt() and 0xFF
            val tag = String(hdr, Charsets.US_ASCII)
            val validMagic = (b0 == 0x00 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00) ||
                tag == "OTTO" || tag == "true" || tag == "ttcf"
            if (!validMagic) {
                tmp.delete()
                return Result.failure(IllegalArgumentException("Выбери файл шрифта .ttf или .otf"))
            }
            val tf = try {
                Typeface.createFromFile(tmp)
            } catch (t: Throwable) {
                tmp.delete()
                return Result.failure(IllegalArgumentException("Повреждённый файл шрифта"))
            }
            if (tf == null) {
                tmp.delete()
                return Result.failure(IllegalArgumentException("Android не смог открыть этот шрифт"))
            }
            dir.listFiles()?.forEach { old ->
                if (old.isFile && old.absolutePath != tmp.absolutePath) old.delete()
            }
            val finalFile = File(dir, "user_font_${System.currentTimeMillis()}.$ext")
            if (!tmp.renameTo(finalFile)) {
                tmp.copyTo(finalFile, overwrite = true)
                tmp.delete()
            }
            val cleanName = displayName.substringBeforeLast('.').ifBlank { "Свой шрифт" }.take(36)
            _customFontPath.value = finalFile.absolutePath
            _customFontName.value = cleanName
            _appFontStyle.value = "custom"
            prefs?.edit()
                ?.putString(KEY_CUSTOM_FONT_PATH, finalFile.absolutePath)
                ?.putString(KEY_CUSTOM_FONT_NAME, cleanName)
                ?.putString(KEY_FONT_STYLE, "custom")
                ?.apply()
            Result.success(cleanName)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    fun clearCustomFont(context: Context) {
        ensureInit(context)
        val oldPath = _customFontPath.value
        if (oldPath.isNotBlank()) {
            try { File(oldPath).delete() } catch (_: Throwable) {}
        }
        _customFontPath.value = ""
        _customFontName.value = ""
        val ed = prefs?.edit()?.remove(KEY_CUSTOM_FONT_PATH)?.remove(KEY_CUSTOM_FONT_NAME)
        if (_appFontStyle.value == "custom") {
            _appFontStyle.value = "default"
            ed?.putString(KEY_FONT_STYLE, "default")
        }
        ed?.apply()
    }

    fun setHideFeedViews(context: Context, hide: Boolean) {
        ensureInit(context)
        _hideFeedViews.value = hide
        prefs?.edit()?.putBoolean(KEY_HIDE_FEED_VIEWS, hide)?.apply()
    }

    fun setAvatarShape(context: Context, shape: String) {
        ensureInit(context)
        val safe = if (shape in listOf("circle", "squircle", "cookie", "wave")) shape else "circle"
        _avatarShape.value = safe
        prefs?.edit()?.putString(KEY_AVATAR_SHAPE, safe)?.apply()
    }

    fun setAvatarSpinEnabled(context: Context, enabled: Boolean) {
        ensureInit(context)
        _avatarSpinEnabled.value = enabled
        prefs?.edit()?.putBoolean(KEY_AVATAR_SPIN, enabled)?.apply()
    }

    fun setHideLiveStreams(context: Context, hide: Boolean) {
        ensureInit(context)
        _hideLiveStreams.value = hide
        prefs?.edit()?.putBoolean(KEY_HIDE_LIVE_STREAMS, hide)?.apply()
    }

    fun setHideOldVideos(context: Context, hide: Boolean) {
        ensureInit(context)
        _hideOldVideos.value = hide
        prefs?.edit()?.putBoolean(KEY_HIDE_OLD_VIDEOS, hide)?.apply()
    }

    fun isOldVideoMeta(meta: String): Boolean {
        if (meta.isBlank()) return false
        val low = meta.lowercase()
        return low.contains("год назад") ||
            low.contains("года назад") ||
            low.contains("лет назад") ||
            low.contains("г. назад") ||
            low.contains("year ago") ||
            low.contains("years ago")
    }

    fun stripViewsFromMeta(meta: String): String {
        if (meta.isBlank()) return ""
        val parts = meta.split("•", "·").map { it.trim() }.filter { it.isNotEmpty() }
        val filtered = parts.filterNot { p ->
            p.contains("просм", ignoreCase = true) ||
                p.contains("view", ignoreCase = true) ||
                p.contains("смотрят", ignoreCase = true) ||
                p.contains("watching", ignoreCase = true)
        }
        return filtered.joinToString(" · ")
    }
}
