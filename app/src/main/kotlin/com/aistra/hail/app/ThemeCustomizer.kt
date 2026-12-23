package com.aistra.hail.app

import android.app.Activity
import android.app.Application
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.google.android.material.color.DynamicColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder

object ThemeCustomizer {
    private const val PREF_NAME = "hail_theme_prefs"
    private const val KEY_DYNAMIC = "use_dynamic_color"
    private const val KEY_BG_MODE = "bg_mode"
    private const val KEY_CUSTOM_COLOR = "custom_bg_color"

    fun applyToApplication(app: Application) {
        val prefs = app.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_DYNAMIC, true)) {
            DynamicColors.applyToActivitiesIfAvailable(app)
        }
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(a: Activity, s: Bundle?) = applyBackgroundColor(a)
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityResumed(a: Activity) = applyBackgroundColor(a)
            override fun onActivityPaused(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, out: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
    }

    fun getSummary(context: Context): String {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val dyn = if (prefs.getBoolean(KEY_DYNAMIC, true)) " · 动态取色" else ""
        val bg = when (prefs.getInt(KEY_BG_MODE, 0)) {
            1 -> "AMOLED 纯黑"
            2 -> when (prefs.getInt(KEY_CUSTOM_COLOR, 0)) {
                Color.parseColor("#16212E") -> "雾霾蓝"
                Color.parseColor("#F6F3EB") -> "暖米白"
                else -> String.format("#%06X", 0xFFFFFF and prefs.getInt(KEY_CUSTOM_COLOR, 0))
            }
            else -> "跟随系统"
        }
        return bg + dyn
    }

    fun applyBackgroundColor(activity: Activity) {
        val prefs = activity.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        when (prefs.getInt(KEY_BG_MODE, 0)) {
            1 -> setWinColor(activity, Color.BLACK)
            2 -> setWinColor(activity, prefs.getInt(KEY_CUSTOM_COLOR, Color.parseColor("#101418")))
            else -> androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        }
    }

    private fun setWinColor(activity: Activity, color: Int) {
        runCatching {
            val isLight = androidx.core.graphics.ColorUtils.calculateLuminance(color) > 0.5
            androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(
                if (isLight) androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
                else androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
            )
            activity.window?.setBackgroundDrawable(ColorDrawable(color))
            activity.window?.statusBarColor = color
            activity.window?.navigationBarColor = color
            activity.window?.let { w ->
                androidx.core.view.WindowInsetsControllerCompat(w, w.decorView).apply {
                    isAppearanceLightStatusBars = isLight
                    isAppearanceLightNavigationBars = isLight
                }
            }
        }
    }

    fun showThemeDialog(activity: Activity) {
        val prefs = activity.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val isDynamic = prefs.getBoolean(KEY_DYNAMIC, true)
        val bgMode = prefs.getInt(KEY_BG_MODE, 0)
        val customColor = prefs.getInt(KEY_CUSTOM_COLOR, Color.parseColor("#16212E"))
        val checked = when (bgMode) {
            0 -> 0
            1 -> 1
            2 -> when (customColor) {
                Color.parseColor("#16212E") -> 2
                Color.parseColor("#F6F3EB") -> 3
                else -> 4
            }
            else -> 0
        }
        val items = arrayOf("跟随系统", "AMOLED 纯黑", "雾霾蓝", "暖米白", "自定义颜色...")
        MaterialAlertDialogBuilder(activity)
            .setTitle("外观与背景色")
            .setSingleChoiceItems(items, checked) { dialog, which ->
                dialog.dismiss()
                when (which) {
                    0 -> { prefs.edit().putInt(KEY_BG_MODE, 0).apply(); activity.recreate() }
                    1 -> { prefs.edit().putInt(KEY_BG_MODE, 1).apply(); applyBackgroundColor(activity) }
                    2 -> { prefs.edit().putInt(KEY_BG_MODE, 2).putInt(KEY_CUSTOM_COLOR, Color.parseColor("#16212E")).apply(); applyBackgroundColor(activity) }
                    3 -> { prefs.edit().putInt(KEY_BG_MODE, 2).putInt(KEY_CUSTOM_COLOR, Color.parseColor("#F6F3EB")).apply(); applyBackgroundColor(activity) }
                    4 -> showRgbPickerDialog(activity)
                }
            }
            .setNeutralButton("动态取色：${if (isDynamic) "已开启" else "已关闭"}") { _, _ ->
                prefs.edit().putBoolean(KEY_DYNAMIC, !isDynamic).apply()
                activity.recreate()
            }
            .show()
    }

    private fun showRgbPickerDialog(activity: Activity) {
        val prefs = activity.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val initColor = prefs.getInt(KEY_CUSTOM_COLOR, Color.parseColor("#12161C"))
        var r = Color.red(initColor); var g = Color.green(initColor); var b = Color.blue(initColor)
        val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; setPadding(60, 40, 60, 20) }
        val preview = TextView(activity).apply { height = 120; gravity = Gravity.CENTER }
        fun refresh() {
            val c = Color.rgb(r, g, b)
            preview.setBackgroundColor(c)
            preview.text = String.format("#%02X%02X%02X", r, g, b)
            preview.setTextColor(if ((r * 0.299 + g * 0.587 + b * 0.114) > 150) Color.BLACK else Color.WHITE)
        }
        refresh(); box.addView(preview)
        listOf("R (红)" to r, "G (绿)" to g, "B (蓝)" to b).forEachIndexed { idx, (label, v) ->
            val tv = TextView(activity).apply { text = "$label: $v"; setPadding(0, 20, 0, 4) }
            val sb = SeekBar(activity).apply {
                max = 255; progress = v
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {
                        if (idx == 0) r = p else if (idx == 1) g = p else b = p
                        tv.text = "$label: $p"; refresh()
                    }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {}
                })
            }
            box.addView(tv); box.addView(sb)
        }
        MaterialAlertDialogBuilder(activity).setTitle("自定义背景色").setView(box)
            .setPositiveButton("应用") { _, _ ->
                prefs.edit().putInt(KEY_BG_MODE, 2).putInt(KEY_CUSTOM_COLOR, Color.rgb(r, g, b)).apply()
                applyBackgroundColor(activity)
            }.setNegativeButton("取消", null).show()
    }
}
