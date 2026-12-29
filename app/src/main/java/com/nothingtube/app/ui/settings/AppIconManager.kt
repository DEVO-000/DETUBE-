package com.nothingtube.app.ui.settings

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nothingtube.app.R
import com.nothingtube.app.data.NothingHaptics

data class AppIconOption(
    val id: String,
    val label: String,
    val aliasName: String,
    @DrawableRes val bgRes: Int,
    @DrawableRes val fgRes: Int
)

object AppIconManager {
    private const val PREFS = "nothingtube_app_icon_v1"
    private const val KEY_ICON = "selected_icon"

    val options: List<AppIconOption> = listOf(
        AppIconOption("default", "Nothing", "com.nothingtube.app.LauncherDefault", R.drawable.ic_launcher_background, R.drawable.ic_launcher_foreground),
        AppIconOption("newyear", "Новый год", "com.nothingtube.app.LauncherNewYear", R.drawable.ic_launcher_bg_newyear, R.drawable.ic_launcher_fg_newyear),
        AppIconOption("expressive", "Expressive", "com.nothingtube.app.LauncherExpressive", R.drawable.ic_launcher_bg_expressive, R.drawable.ic_launcher_fg_expressive),
        AppIconOption("light", "Светлая", "com.nothingtube.app.LauncherLight", R.drawable.ic_launcher_bg_light, R.drawable.ic_launcher_fg_light),
        AppIconOption("youtube", "YouTube", "com.nothingtube.app.LauncherYouTube", R.drawable.ic_launcher_bg_youtube, R.drawable.ic_launcher_fg_youtube),
        AppIconOption("mono", "Монохром", "com.nothingtube.app.LauncherMono", R.drawable.ic_launcher_bg_mono, R.drawable.ic_launcher_fg_mono),
        AppIconOption("gold", "Золото", "com.nothingtube.app.LauncherGold", R.drawable.ic_launcher_bg_gold, R.drawable.ic_launcher_fg_gold),
        AppIconOption("ocean", "Океан", "com.nothingtube.app.LauncherOcean", R.drawable.ic_launcher_bg_ocean, R.drawable.ic_launcher_fg_ocean),
        AppIconOption("emerald", "Изумруд", "com.nothingtube.app.LauncherEmerald", R.drawable.ic_launcher_bg_emerald, R.drawable.ic_launcher_fg_emerald),
        AppIconOption("sakura", "Сакура", "com.nothingtube.app.LauncherSakura", R.drawable.ic_launcher_bg_sakura, R.drawable.ic_launcher_fg_sakura)
    )

    fun ensureValidIconEnabled(context: Context) {
        try {
            val pm = context.packageManager
            val pkg = context.packageName
            val anyEnabled = options.any { opt ->
                pm.getComponentEnabledSetting(ComponentName(pkg, opt.aliasName)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            }
            if (!anyEnabled) {
                val defState = pm.getComponentEnabledSetting(ComponentName(pkg, options.first().aliasName))
                if (defState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                    applyIcon(context, "default")
                }
            }
        } catch (_: Throwable) {
        }
    }

    fun getActiveIconId(context: Context): String {
        val pm = context.packageManager
        val pkg = context.packageName
        for (opt in options) {
            val state = try {
                pm.getComponentEnabledSetting(ComponentName(pkg, opt.aliasName))
            } catch (_: Throwable) {
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            }
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) return opt.id
        }
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ICON, "default")
        return options.firstOrNull { it.id == saved }?.id ?: "default"
    }

    fun applyIcon(context: Context, iconId: String): Boolean {
        val target = options.firstOrNull { it.id == iconId } ?: return false
        return try {
            val pm = context.packageManager
            val pkg = context.packageName
            pm.setComponentEnabledSetting(
                ComponentName(pkg, target.aliasName),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
            for (opt in options) {
                if (opt.id != target.id) {
                    pm.setComponentEnabledSetting(
                        ComponentName(pkg, opt.aliasName),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP
                    )
                }
            }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_ICON, target.id)
                .apply()
            true
        } catch (_: Throwable) {
            false
        }
    }
}

@Composable
fun AppIconPickerRow(
    isLight: Boolean,
    primaryFg: Color,
    secondaryFg: Color,
    accent: Color,
    onIconChanged: (String) -> Unit
) {
    val context = LocalContext.current
    var selectedId by remember { mutableStateOf(AppIconManager.getActiveIconId(context)) }
    val activeBorder = if (isLight) Color(0xFF141518) else Color(0xFFFFFFFF)
    val checkFg = if (isLight) Color(0xFFFFFFFF) else Color(0xFF121316)

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(AppIconManager.options, key = { it.id }) { opt ->
                val isSel = opt.id == selectedId
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(70.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            if (!isSel) {
                                NothingHaptics.confirm()
                                if (AppIconManager.applyIcon(context, opt.id)) {
                                    selectedId = opt.id
                                    onIconChanged(opt.label)
                                }
                            }
                        }
                        .padding(vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .border(
                                width = if (isSel) 2.2.dp else 0.8.dp,
                                color = if (isSel) activeBorder else if (isLight) Color(0xFFD6D6D2) else Color(0x28FFFFFF),
                                shape = RoundedCornerShape(18.dp)
                            )
                    ) {
                        Image(
                            painter = painterResource(id = opt.bgRes),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = 1.5f
                                    scaleY = 1.5f
                                }
                        )
                        Image(
                            painter = painterResource(id = opt.fgRes),
                            contentDescription = opt.label,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = 1.5f
                                    scaleY = 1.5f
                                }
                        )
                        if (isSel) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(4.dp)
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(activeBorder)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = checkFg,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = opt.label,
                        color = if (isSel) primaryFg else secondaryFg,
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Лаунчер обновит значок на рабочем столе за 1–3 секунды",
            color = secondaryFg,
            fontSize = 11.5.sp,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
    }
}
