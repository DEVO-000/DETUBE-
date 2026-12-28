package com.nothingtube.app.ui.components

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.BatteryManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nothingtube.app.BuildConfig
import com.nothingtube.app.ui.theme.isAndroidTvDevice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val RELEASES_PAGE_URL = "https://github.com/goglasima704-png/NothingTube/releases"
private const val RELEASES_API = "https://api.github.com/repos/goglasima704-png/NothingTube/releases?per_page=15"

fun isTvBuildOnPhoneOrTablet(context: Context): Boolean {
    if (!BuildConfig.IS_TV_BUILD) return false
    if (isAndroidTvDevice(context)) return false
    val pm = context.packageManager
    val hasTelephony = try {
        pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
    } catch (_: Throwable) {
        false
    }
    if (hasTelephony) return true
    val hasTouch = try {
        pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
    } catch (_: Throwable) {
        false
    }
    if (!hasTouch) return false
    val hasBattery = try {
        val intent = context.applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        intent?.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true) ?: true
    } catch (_: Throwable) {
        true
    }
    return hasBattery
}

private suspend fun resolveDirectMobileApkUrl(): String = withContext(Dispatchers.IO) {
    try {
        val client = OkHttpClient.Builder()
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
        val req = Request.Builder()
            .url(RELEASES_API)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "NothingTube-Android")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext RELEASES_PAGE_URL
            val raw = resp.body?.string().orEmpty().trim()
            if (!raw.startsWith("[")) return@withContext RELEASES_PAGE_URL
            val arr = JSONArray(raw)
            var fallbackUrl: String? = null
            for (i in 0 until arr.length()) {
                val rel = arr.optJSONObject(i) ?: continue
                if (rel.optBoolean("draft", false)) continue
                val isPre = rel.optBoolean("prerelease", false)
                val assets = rel.optJSONArray("assets") ?: continue
                for (j in 0 until assets.length()) {
                    val a = assets.optJSONObject(j) ?: continue
                    val name = a.optString("name", "").trim().lowercase(Locale.US)
                    val url = a.optString("browser_download_url", "").trim()
                    val isTv = name.startsWith("tv-") || name.startsWith("tv_") || name.contains("-tv-") || name.contains("_tv_")
                    if (name.endsWith(".apk") && !isTv && url.startsWith("https://")) {
                        if (!isPre) return@withContext url
                        if (fallbackUrl == null) fallbackUrl = url
                    }
                }
            }
            fallbackUrl ?: RELEASES_PAGE_URL
        }
    } catch (_: Throwable) {
        RELEASES_PAGE_URL
    }
}

@Composable
fun TvWrongDeviceGuardScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loadingLink by remember { mutableStateOf(false) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0B0F))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = Color(0xFF141720),
            border = BorderStroke(1.2.dp, Color(0xFFD71921).copy(alpha = 0.75f)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(24.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Color(0x28D71921))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Block,
                        contentDescription = null,
                        tint = Color(0xFFD71921),
                        modifier = Modifier.size(34.dp)
                    )
                }
                Text(
                    text = "ЭТО ВЕРСИЯ ДЛЯ ТЕЛЕВИЗОРА",
                    color = Color(0xFFD71921),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = 1.4.sp
                )
                Text(
                    text = "Неверный файл для телефона",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 21.sp,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Вы установили NothingTube TV (com.nothingtube.tv) на смартфон или планшет. Она предназначена только для Android TV и не работает на телефонах.\n\nСкачайте обычную версию NothingTube (без слова TV в названии) и удалите эту.",
                    color = Color(0xFFB8BCC8),
                    fontSize = 13.5.sp,
                    lineHeight = 19.5.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(Color(0xFFD71921))
                        .clickable(enabled = !loadingLink) {
                            loadingLink = true
                            scope.launch {
                                val url = resolveDirectMobileApkUrl()
                                loadingLink = false
                                try {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    )
                                } catch (_: Throwable) {
                                }
                            }
                        }
                        .padding(vertical = 14.dp, horizontal = 16.dp)
                ) {
                    if (loadingLink) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    } else {
                        Text(
                            text = "Скачать версию для телефона",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(Color(0xFF222633))
                        .clickable {
                            try {
                                context.startActivity(
                                    Intent(Intent.ACTION_DELETE, Uri.parse("package:${context.packageName}")).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                )
                            } catch (_: Throwable) {
                            }
                        }
                        .padding(vertical = 13.dp, horizontal = 16.dp)
                ) {
                    Text(
                        text = "Удалить эту ТВ-версию",
                        color = Color(0xFFE5E7EF),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp
                    )
                }
            }
        }
    }
}
