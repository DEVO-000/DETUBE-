package com.nothingtube.app.ui.components

import android.app.Activity
import android.os.SystemClock
import android.view.View
import android.webkit.WebView
import android.widget.FrameLayout

/**
 * DETUBE+ launch splash: a transparent WebView playing assets/splash.html (the same animated
 * splash as the earlier DETUBE+ builds) over the activity content for ~1.4 s, then a fade-out
 * animation (window.playOut) and removal.
 */
object DetubeSplash {
    @Volatile
    private var shown = false

    fun install(activity: Activity) {
        if (shown) return
        shown = true
        try {
            val root = activity.findViewById<FrameLayout>(android.R.id.content) ?: return
            val isDark = (activity.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) !=
                android.content.res.Configuration.UI_MODE_NIGHT_NO
            val web = WebView(activity)
            web.setBackgroundColor(0)
            web.settings.javaScriptEnabled = true
            web.isVerticalScrollBarEnabled = false
            web.isHorizontalScrollBarEnabled = false
            web.overScrollMode = View.OVER_SCROLL_NEVER

            val holder = FrameLayout(activity)
            holder.setBackgroundColor(if (isDark) 0xFF0F0F0F.toInt() else 0xFFFFFFFF.toInt())
            holder.isClickable = true
            holder.elevation = 100f
            holder.addView(web, FrameLayout.LayoutParams(-1, -1))
            root.addView(holder, FrameLayout.LayoutParams(-1, -1))

            val startedAt = SystemClock.uptimeMillis()
            try {
                web.loadUrl("file:///android_asset/splash.html?theme=" + if (isDark) "dark" else "light")
            } catch (_: Throwable) {
            }
            root.postDelayed({
                try {
                    web.evaluateJavascript("window.playOut&&window.playOut()", null)
                } catch (_: Throwable) {
                }
                holder.postDelayed({
                    try {
                        root.removeView(holder)
                    } catch (_: Throwable) {
                    }
                    try {
                        web.destroy()
                    } catch (_: Throwable) {
                    }
                }, 520L)
            }, (1400L - (SystemClock.uptimeMillis() - startedAt)).coerceAtLeast(0L))
        } catch (_: Throwable) {
        }
    }
}
