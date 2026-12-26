package com.aistra.hail.app

import android.animation.ValueAnimator
import android.app.Activity
import android.app.Application
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.aistra.hail.utils.ActionSheet
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.MaterialColors
import com.google.android.material.materialswitch.MaterialSwitch

object ThemeCustomizer {
    private const val PREF_NAME = "hail_theme_prefs"
    private const val KEY_DYNAMIC = "use_dynamic_color"
    private const val KEY_BG_MODE = "bg_mode"
    private const val KEY_CUSTOM_COLOR = "custom_bg_color"

    fun applyToApplication(app: Application) {
        val prefs = app.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val opts = com.google.android.material.color.DynamicColorsOptions.Builder()
            .setPrecondition { _, _ -> prefs.getBoolean(KEY_DYNAMIC, true) }.build()
        DynamicColors.applyToActivitiesIfAvailable(app, opts)
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(a: Activity, s: Bundle?) { applyBackgroundColor(a, false); a.window?.decorView?.post { applyBackgroundColor(a, false) } }
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityResumed(a: Activity) { applyBackgroundColor(a, false); a.window?.decorView?.post { applyBackgroundColor(a, false) } }
            override fun onActivityPaused(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, out: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
    }

    fun isDynamicColorEnabled(c: Context) = c.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getBoolean(KEY_DYNAMIC, true)
    fun getCustomBaseColor(c: Context): Int? = c.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).let { when (it.getInt(KEY_BG_MODE, 0)) { 1 -> Color.BLACK; 2 -> it.getInt(KEY_CUSTOM_COLOR, Color.parseColor("#16212E")); else -> null } }
    fun getSurfaceColor(c: Context): Int { val b = getCustomBaseColor(c) ?: return MaterialColors.getColor(c, com.google.android.material.R.attr.colorSurfaceContainerLow, Color.DKGRAY); val l = androidx.core.graphics.ColorUtils.calculateLuminance(b) > 0.5; return androidx.core.graphics.ColorUtils.blendARGB(b, if (l) Color.BLACK else Color.WHITE, if (l) 0.05f else 0.08f) }
    fun getElevatedSurfaceColor(c: Context): Int { val b = getCustomBaseColor(c) ?: return MaterialColors.getColor(c, com.google.android.material.R.attr.colorSurfaceContainerHigh, Color.DKGRAY); val l = androidx.core.graphics.ColorUtils.calculateLuminance(b) > 0.5; return androidx.core.graphics.ColorUtils.blendARGB(b, if (l) Color.BLACK else Color.WHITE, if (l) 0.08f else 0.13f) }

    fun getSummary(context: Context): String {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val dyn = if (prefs.getBoolean(KEY_DYNAMIC, true)) " · 动态取色" else ""
        val bg = when (prefs.getInt(KEY_BG_MODE, 0)) {
            1 -> "纯黑"
            2 -> when (prefs.getInt(KEY_CUSTOM_COLOR, 0)) {
                Color.parseColor("#16212E") -> "雾霾蓝"
                Color.parseColor("#F6F3EB") -> "暖米白"
                else -> "自定义"
            }
            else -> "跟随系统"
        }
        return bg + dyn
    }
    fun applyBackgroundColor(activity: Activity, animate: Boolean = false) {
        val prefs = activity.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        when (prefs.getInt(KEY_BG_MODE, 0)) {
            1 -> setWinColor(activity, Color.BLACK, animate)
            2 -> setWinColor(activity, prefs.getInt(KEY_CUSTOM_COLOR, Color.parseColor("#101418")), animate)
            else -> androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        }
    }

    private fun setWinColor(activity: Activity, targetColor: Int, animate: Boolean) {
        runCatching {
            val isLight = androidx.core.graphics.ColorUtils.calculateLuminance(targetColor) > 0.5
            androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(
                if (isLight) androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO else androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
            )
            val w = activity.window ?: return
            val startColor = (w.decorView.background as? ColorDrawable)?.color ?: targetColor
            fun paintChrome(c: Int) {
                w.setBackgroundDrawable(ColorDrawable(c)); w.statusBarColor = c; w.navigationBarColor = c
                activity.findViewById<View>(com.aistra.hail.R.id.app_bar_layout)?.setBackgroundColor(c)
                activity.findViewById<View>(com.aistra.hail.R.id.tabs)?.setBackgroundColor(c)
            }
            if (animate && startColor != targetColor) {
                ValueAnimator.ofArgb(startColor, targetColor).apply {
                    duration = 200L
                    addUpdateListener { anim -> paintChrome(anim.animatedValue as Int) }; start()
                }
            } else paintChrome(targetColor)
            androidx.core.view.WindowInsetsControllerCompat(w, w.decorView).apply { isAppearanceLightStatusBars = isLight; isAppearanceLightNavigationBars = isLight }
        }
    }

    fun showThemeDialog(activity: Activity) {
        val prefs = activity.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val isDynamic = prefs.getBoolean(KEY_DYNAMIC, true); val bgMode = prefs.getInt(KEY_BG_MODE, 0)
        val customColor = prefs.getInt(KEY_CUSTOM_COLOR, Color.parseColor("#16212E"))
        val d = activity.resources.displayMetrics.density
        val primary = MaterialColors.getColor(activity, androidx.appcompat.R.attr.colorPrimary, Color.CYAN)
        val onSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.WHITE)
        val options = listOf(
            Triple("系统", Color.parseColor("#7E8A97"), bgMode == 0), Triple("纯黑", Color.BLACK, bgMode == 1),
            Triple("雾蓝", Color.parseColor("#16212E"), bgMode == 2 && customColor == Color.parseColor("#16212E")),
            Triple("暖白", Color.parseColor("#F6F3EB"), bgMode == 2 && customColor == Color.parseColor("#F6F3EB")),
            Triple("自定", customColor, bgMode == 2 && customColor != Color.parseColor("#16212E") && customColor != Color.parseColor("#F6F3EB"))
        )
        ActionSheet.create(activity, "界面外观") { root, dialog ->
            val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, (6 * d).toInt(), 0, (14 * d).toInt()) }
            options.forEachIndexed { idx, (label, swatchColor, selected) ->
                val item = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
                val dot = View(activity).apply { layoutParams = LinearLayout.LayoutParams((38 * d).toInt(), (38 * d).toInt()); background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(swatchColor); setStroke(if (selected) (3 * d).toInt() else (1 * d).toInt(), if (selected) primary else Color.parseColor("#44888888")) } }
                val tv = TextView(activity).apply { text = label; textSize = 12f; setTextColor(if (selected) primary else onSurface); setPadding(0, (6 * d).toInt(), 0, 0) }
                item.addView(dot); item.addView(tv)
                item.setOnClickListener {
                    dialog.dismiss()
                    when (idx) {
                        0 -> { prefs.edit().putInt(KEY_BG_MODE, 0).apply(); activity.recreate() }
                        1 -> { prefs.edit().putInt(KEY_BG_MODE, 1).apply(); applyBackgroundColor(activity, true) }
                        2 -> { prefs.edit().putInt(KEY_BG_MODE, 2).putInt(KEY_CUSTOM_COLOR, Color.parseColor("#16212E")).apply(); applyBackgroundColor(activity, true) }
                        3 -> { prefs.edit().putInt(KEY_BG_MODE, 2).putInt(KEY_CUSTOM_COLOR, Color.parseColor("#F6F3EB")).apply(); applyBackgroundColor(activity, true) }
                        4 -> showRgbPickerDialog(activity)
                    }
                }; row.addView(item)
            }
            root.addView(row)
            root.addView(MaterialSwitch(activity).apply { text = "动态取色"; isChecked = isDynamic; setTextColor(onSurface); textSize = 15f; setPadding((6 * d).toInt(), (6 * d).toInt(), (6 * d).toInt(), (4 * d).toInt()); setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean(KEY_DYNAMIC, checked).apply(); dialog.dismiss(); activity.recreate() } })
        }.show()
    }

    private fun showRgbPickerDialog(activity: Activity) {
        val prefs = activity.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE); val initColor = prefs.getInt(KEY_CUSTOM_COLOR, Color.parseColor("#16212E"))
        val onS = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.WHITE); val pri = MaterialColors.getColor(activity, androidx.appcompat.R.attr.colorPrimary, Color.CYAN); val d = activity.resources.displayMetrics.density
        var r = Color.red(initColor); var g = Color.green(initColor); var b = Color.blue(initColor)
        ActionSheet.create(activity, "自定义背景色") { root, dialog ->
            val pv = TextView(activity).apply { height = (46 * d).toInt(); gravity = Gravity.CENTER; text = "预览效果"; background = GradientDrawable().apply { cornerRadius = 12 * d; setColor(initColor) } }
            fun upd() { val c = Color.rgb(r, g, b); (pv.background as? GradientDrawable)?.setColor(c); pv.setTextColor(if ((r * 0.299 + g * 0.587 + b * 0.114) > 150) Color.BLACK else Color.WHITE) }
            upd(); root.addView(pv)
            listOf("红 (R)" to r, "绿 (G)" to g, "蓝 (B)" to b).forEachIndexed { i, (lb, v) ->
                val tv = TextView(activity).apply { text = "$lb: $v"; setTextColor(onS); textSize = 13f; setPadding(0, (10 * d).toInt(), 0, (2 * d).toInt()) }
                val sb = SeekBar(activity).apply { max = 255; progress = v; setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener { override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) { if (i == 0) r = p else if (i == 1) g = p else b = p; tv.text = "$lb: $p"; upd() }; override fun onStartTrackingTouch(s: SeekBar?) {}; override fun onStopTrackingTouch(s: SeekBar?) {} }) }
                root.addView(tv); root.addView(sb)
            }
            root.addView(TextView(activity).apply { text = "应用配色"; gravity = Gravity.CENTER; textSize = 15f; setTextColor(Color.WHITE); layoutParams = LinearLayout.LayoutParams(-1, (44 * d).toInt()).apply { topMargin = (16 * d).toInt() }; background = GradientDrawable().apply { cornerRadius = 22 * d; setColor(pri) }; setOnClickListener { prefs.edit().putInt(KEY_BG_MODE, 2).putInt(KEY_CUSTOM_COLOR, Color.rgb(r, g, b)).apply(); applyBackgroundColor(activity, true); dialog.dismiss() } })
        }.show()
    }
}