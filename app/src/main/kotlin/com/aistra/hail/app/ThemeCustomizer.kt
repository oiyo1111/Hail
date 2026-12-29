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
    private const val KEY_WALLPAPER_DIM = "wallpaper_dim"
    private const val KEY_WALLPAPER_LIGHT = "wallpaper_light"
    private var cachedWallpaper: android.graphics.Bitmap? = null
    private var activeActivityRef: java.lang.ref.WeakReference<Activity>? = null
    fun currentActivity(): Activity? = activeActivityRef?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }
    fun wallpaperFile(c: Context) = java.io.File(c.filesDir, "custom_wallpaper.jpg")
    fun isWallpaperActive(c: Context) = c.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getInt(KEY_BG_MODE, 0) == 3 && wallpaperFile(c).exists()
    fun saveWallpaperFromUri(c: Context, uri: android.net.Uri): Boolean = runCatching {
        val dm = c.resources.displayMetrics
        val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        c.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, opts) }
        var sample = 1
        while (opts.outWidth / sample > dm.widthPixels * 2 || opts.outHeight / sample > dm.heightPixels * 2) sample *= 2
        val bmp = c.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return false
        wallpaperFile(c).outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, it) }
        val sc = android.graphics.Bitmap.createScaledBitmap(bmp, 16, 16, true)
        var lum = 0.0; for (x in 0 until 16) for (y in 0 until 16) lum += androidx.core.graphics.ColorUtils.calculateLuminance(sc.getPixel(x, y))
        sc.recycle(); cachedWallpaper = bmp
        c.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().putInt(KEY_BG_MODE, 3).putBoolean(KEY_WALLPAPER_LIGHT, (lum / 256.0) > 0.55).apply()
        true
    }.getOrDefault(false)
    private fun setWinWallpaper(activity: Activity) {
        val f = wallpaperFile(activity); if (!f.exists()) return
        val bmp = cachedWallpaper?.takeIf { !it.isRecycled } ?: android.graphics.BitmapFactory.decodeFile(f.absolutePath)?.also { cachedWallpaper = it } ?: return
        val prefs = activity.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val dim = prefs.getInt(KEY_WALLPAPER_DIM, 45).coerceIn(0, 85)
        val isLight = prefs.getBoolean(KEY_WALLPAPER_LIGHT, false) && dim < 55
        androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(if (isLight) androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO else androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES)
        val w = activity.window ?: return
        val mask = androidx.core.graphics.ColorUtils.setAlphaComponent(if (isLight) Color.WHITE else Color.BLACK, dim * 255 / 100)
        val bd = object : android.graphics.drawable.BitmapDrawable(activity.resources, bmp) {
            override fun draw(c: android.graphics.Canvas) {
                if (bounds.isEmpty) return
                val sc = maxOf(bounds.width().toFloat() / bmp.width, bounds.height().toFloat() / bmp.height)
                val m = android.graphics.Matrix().apply { setScale(sc, sc); postTranslate((bounds.width() - bmp.width * sc) / 2f, (bounds.height() - bmp.height * sc) / 2f) }
                c.drawBitmap(bmp, m, paint)
            }
        }
        w.setBackgroundDrawable(android.graphics.drawable.LayerDrawable(arrayOf(bd, ColorDrawable(mask))))
        w.statusBarColor = Color.TRANSPARENT; w.navigationBarColor = Color.TRANSPARENT
        syncChromeForActivity(activity)
        androidx.core.view.WindowInsetsControllerCompat(w, w.decorView).apply { isAppearanceLightStatusBars = isLight; isAppearanceLightNavigationBars = isLight }
    }

    fun syncDockForActivity(activity: Activity) {
        val dock = activity.findViewById<com.google.android.material.card.MaterialCardView>(com.aistra.hail.R.id.floating_dock) ?: return
        val prefs = activity.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val mode = prefs.getInt(KEY_BG_MODE, 0)
        val dp = activity.resources.displayMetrics.density
        var baseTone: Int? = null
        var accentTone: Int? = null

        if (mode == 3 && wallpaperFile(activity).exists()) {
            val bmp = cachedWallpaper?.takeIf { !it.isRecycled } ?: android.graphics.BitmapFactory.decodeFile(wallpaperFile(activity).absolutePath)?.also { cachedWallpaper = it }
            if (bmp != null) {
                val sc = android.graphics.Bitmap.createScaledBitmap(bmp, 16, 16, true)
                var rSum = 0L; var gSum = 0L; var bSum = 0L; var cnt = 0
                var bestSat = -1f; var bestColor = 0
                for (y in 11 until 16) {
                    for (x in 1 until 15) {
                        val px = sc.getPixel(x, y)
                        rSum += Color.red(px); gSum += Color.green(px); bSum += Color.blue(px); cnt++
                        val hsl = FloatArray(3)
                        androidx.core.graphics.ColorUtils.colorToHSL(px, hsl)
                        if (hsl[1] > bestSat && hsl[2] in 0.20f..0.82f) { bestSat = hsl[1]; bestColor = px }
                    }
                }
                sc.recycle()
                if (cnt > 0) {
                    val avg = Color.rgb((rSum / cnt).toInt(), (gSum / cnt).toInt(), (bSum / cnt).toInt())
                    val dim = prefs.getInt(KEY_WALLPAPER_DIM, 45).coerceIn(0, 85)
                    val isLightMask = prefs.getBoolean(KEY_WALLPAPER_LIGHT, false) && dim < 55
                    val masked = androidx.core.graphics.ColorUtils.blendARGB(avg, if (isLightMask) Color.WHITE else Color.BLACK, dim / 100f)
                    val isBgLight = androidx.core.graphics.ColorUtils.calculateLuminance(masked) > 0.48
                    baseTone = androidx.core.graphics.ColorUtils.blendARGB(masked, if (isBgLight) Color.WHITE else Color.parseColor("#182026"), 0.14f)
                    val rawAccent = if (bestColor != 0 && bestSat > 0.12f) bestColor else avg
                    val aHsl = FloatArray(3)
                    androidx.core.graphics.ColorUtils.colorToHSL(rawAccent, aHsl)
                    aHsl[1] = (aHsl[1] * 1.15f).coerceIn(0.24f, 0.65f)
                    aHsl[2] = if (isBgLight) 0.42f else 0.64f
                    accentTone = androidx.core.graphics.ColorUtils.HSLToColor(aHsl)
                }
            }
        } else if (mode == 1 || mode == 2) {
            val c = if (mode == 1) Color.BLACK else prefs.getInt(KEY_CUSTOM_COLOR, Color.parseColor("#101418"))
            val isLight = androidx.core.graphics.ColorUtils.calculateLuminance(c) > 0.5
            baseTone = androidx.core.graphics.ColorUtils.blendARGB(c, if (isLight) Color.BLACK else Color.WHITE, 0.12f)
        }

        val containerColor: Int
        val iconColor: Int
        val strokeCol: Int
        val btnBgColor: Int
        val btnIconColor: Int

        if (baseTone != null) {
            val isDark = androidx.core.graphics.ColorUtils.calculateLuminance(baseTone) < 0.48
            val alpha = if (mode == 3) 166 else 208
            containerColor = androidx.core.graphics.ColorUtils.setAlphaComponent(baseTone, alpha)
            iconColor = if (isDark) Color.parseColor("#F4F7FA") else Color.parseColor("#1A1D21")
            strokeCol = androidx.core.graphics.ColorUtils.setAlphaComponent(if (isDark) Color.WHITE else Color.BLACK, if (isDark) 64 else 38)
            val pri = accentTone ?: MaterialColors.getColor(activity, androidx.appcompat.R.attr.colorPrimary, Color.CYAN)
            btnBgColor = androidx.core.graphics.ColorUtils.setAlphaComponent(pri, if (mode == 3) 96 else 160)
            btnIconColor = if (isDark) androidx.core.graphics.ColorUtils.blendARGB(pri, Color.WHITE, 0.55f) else androidx.core.graphics.ColorUtils.blendARGB(pri, Color.BLACK, 0.35f)
        } else {
            val surf = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurfaceContainerHigh, Color.DKGRAY)
            val onSurf = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.WHITE)
            val outVar = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOutlineVariant, Color.GRAY)
            containerColor = androidx.core.graphics.ColorUtils.setAlphaComponent(surf, 196)
            iconColor = onSurf
            strokeCol = androidx.core.graphics.ColorUtils.setAlphaComponent(outVar, 140)
            btnBgColor = androidx.core.graphics.ColorUtils.setAlphaComponent(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimaryContainer, Color.BLUE), 210)
            btnIconColor = MaterialColors.getColor(activity, androidx.appcompat.R.attr.colorPrimary, Color.WHITE)
        }

        dock.setCardBackgroundColor(containerColor)
        dock.strokeColor = strokeCol
        dock.strokeWidth = (1.2f * dp).toInt().coerceAtLeast(1)
        dock.cardElevation = if (mode == 3) 0f else 4f * dp
        val tintList = android.content.res.ColorStateList.valueOf(iconColor)
        listOf(com.aistra.hail.R.id.dock_apps, com.aistra.hail.R.id.dock_search, com.aistra.hail.R.id.dock_select, com.aistra.hail.R.id.dock_more).forEach { id ->
            activity.findViewById<android.widget.ImageButton>(id)?.imageTintList = tintList
        }
        activity.findViewById<com.google.android.material.card.MaterialCardView>(com.aistra.hail.R.id.dock_freeze)?.let { btn ->
            btn.setCardBackgroundColor(btnBgColor)
            (btn.getChildAt(0) as? android.widget.ImageView)?.imageTintList = android.content.res.ColorStateList.valueOf(btnIconColor)
        }
        com.aistra.hail.utils.HUI.refreshActiveBannerTheme()
    }

    fun getDockFrostedColor(c: Context): Int {
        val prefs = c.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        if (prefs.getInt(KEY_BG_MODE, 0) == 3 && wallpaperFile(c).exists()) {
            val bmp = cachedWallpaper?.takeIf { !it.isRecycled } ?: android.graphics.BitmapFactory.decodeFile(wallpaperFile(c).absolutePath)?.also { cachedWallpaper = it }
            if (bmp != null) {
                val sc = android.graphics.Bitmap.createScaledBitmap(bmp, 8, 8, true)
                var r = 0; var g = 0; var b = 0
                for (y in 6 until 8) for (x in 1 until 7) { val p = sc.getPixel(x, y); r += Color.red(p); g += Color.green(p); b += Color.blue(p) }
                sc.recycle()
                val avg = Color.rgb(r / 12, g / 12, b / 12)
                val dim = prefs.getInt(KEY_WALLPAPER_DIM, 45).coerceIn(0, 85)
                val isLight = prefs.getBoolean(KEY_WALLPAPER_LIGHT, false) && dim < 55
                val masked = androidx.core.graphics.ColorUtils.blendARGB(avg, if (isLight) Color.WHITE else Color.BLACK, dim / 100f)
                return androidx.core.graphics.ColorUtils.setAlphaComponent(masked, 195)
            }
        }
        return androidx.core.graphics.ColorUtils.setAlphaComponent(getElevatedSurfaceColor(c), 210)
    }

    fun syncChromeForActivity(activity: Activity) {
        val prefs = activity.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        when (prefs.getInt(KEY_BG_MODE, 0)) {
            1 -> {
                activity.findViewById<View>(com.aistra.hail.R.id.app_bar_layout)?.setBackgroundColor(Color.BLACK)
                activity.findViewById<View>(com.aistra.hail.R.id.tabs)?.setBackgroundColor(Color.BLACK)
            }
            2 -> {
                val c = prefs.getInt(KEY_CUSTOM_COLOR, Color.parseColor("#101418"))
                activity.findViewById<View>(com.aistra.hail.R.id.app_bar_layout)?.setBackgroundColor(c)
                activity.findViewById<View>(com.aistra.hail.R.id.tabs)?.setBackgroundColor(c)
            }
            3 -> {
                if (wallpaperFile(activity).exists()) {
                    activity.findViewById<com.google.android.material.appbar.AppBarLayout>(com.aistra.hail.R.id.app_bar_layout)?.apply {
                        setBackgroundColor(Color.TRANSPARENT)
                        statusBarForeground = null
                        elevation = 0f
                    }
                    activity.findViewById<View>(com.aistra.hail.R.id.tabs)?.setBackgroundColor(Color.TRANSPARENT)
                }
            }
        }
        syncDockForActivity(activity)
    }

    fun applyToApplication(app: Application) {
        val prefs = app.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val opts = com.google.android.material.color.DynamicColorsOptions.Builder()
            .setPrecondition { _, _ -> prefs.getBoolean(KEY_DYNAMIC, true) }.build()
        DynamicColors.applyToActivitiesIfAvailable(app, opts)
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(a: Activity, s: Bundle?) { activeActivityRef = java.lang.ref.WeakReference(a); applyBackgroundColor(a, false); a.window?.decorView?.post { applyBackgroundColor(a, false) } }
            override fun onActivityStarted(a: Activity) { activeActivityRef = java.lang.ref.WeakReference(a) }
            override fun onActivityResumed(a: Activity) { activeActivityRef = java.lang.ref.WeakReference(a); applyBackgroundColor(a, false); a.window?.decorView?.post { applyBackgroundColor(a, false) } }
            override fun onActivityPaused(a: Activity) { if (activeActivityRef?.get() === a) activeActivityRef = null }
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, out: Bundle) {}
            override fun onActivityDestroyed(a: Activity) { if (activeActivityRef?.get() === a) activeActivityRef = null }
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
                Color.parseColor("#181A1F") -> "玄武深灰"
                Color.parseColor("#141F1C") -> "松烟墨绿"
                Color.parseColor("#EDF2F0") -> "青瓷浅灰"
                Color.parseColor("#F6F3EB") -> "暖米白"
                else -> "自定义纯色"
            }
            3 -> if (wallpaperFile(context).exists()) "背景壁纸 (遮罩 ${prefs.getInt(KEY_WALLPAPER_DIM, 45)}%)" else "跟随系统"
            else -> "跟随系统"
        }
        return bg + dyn
    }

    fun applyBackgroundColor(activity: Activity, animate: Boolean = false) {
        val prefs = activity.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        when (prefs.getInt(KEY_BG_MODE, 0)) {
            1 -> setWinColor(activity, Color.BLACK, animate)
            2 -> setWinColor(activity, prefs.getInt(KEY_CUSTOM_COLOR, Color.parseColor("#101418")), animate)
            3 -> setWinWallpaper(activity)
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
            syncDockForActivity(activity)
            androidx.core.view.WindowInsetsControllerCompat(w, w.decorView).apply { isAppearanceLightStatusBars = isLight; isAppearanceLightNavigationBars = isLight }
        }
    }

    fun showThemeDialog(activity: Activity, onPickWallpaper: (() -> Unit)? = null) {
        val prefs = activity.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val isDynamic = prefs.getBoolean(KEY_DYNAMIC, true); val bgMode = prefs.getInt(KEY_BG_MODE, 0)
        val customColor = prefs.getInt(KEY_CUSTOM_COLOR, Color.parseColor("#16212E"))
        val d = activity.resources.displayMetrics.density
        val primary = MaterialColors.getColor(activity, androidx.appcompat.R.attr.colorPrimary, Color.CYAN)
        val onSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.WHITE)
        val presets = listOf(
            Triple("系统", Color.parseColor("#7E8A97"), bgMode == 0),
            Triple("纯黑", Color.BLACK, bgMode == 1),
            Triple("玄武", Color.parseColor("#181A1F"), bgMode == 2 && customColor == Color.parseColor("#181A1F")),
            Triple("松烟", Color.parseColor("#141F1C"), bgMode == 2 && customColor == Color.parseColor("#141F1C")),
            Triple("青瓷", Color.parseColor("#EDF2F0"), bgMode == 2 && customColor == Color.parseColor("#EDF2F0")),
            Triple("暖白", Color.parseColor("#F6F3EB"), bgMode == 2 && customColor == Color.parseColor("#F6F3EB")),
            Triple("自定", customColor, bgMode == 2 && customColor !in listOf(Color.parseColor("#181A1F"), Color.parseColor("#141F1C"), Color.parseColor("#EDF2F0"), Color.parseColor("#F6F3EB")))
        )
        ActionSheet.create(activity, "外观与壁纸") { root, dialog ->
            val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, (6 * d).toInt(), 0, (14 * d).toInt()) }
            presets.forEachIndexed { idx, (label, swatchColor, selected) ->
                val item = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
                val dot = View(activity).apply { layoutParams = LinearLayout.LayoutParams((32 * d).toInt(), (32 * d).toInt()); background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(swatchColor); setStroke(if (selected) (2.5f * d).toInt() else (1 * d).toInt(), if (selected) primary else Color.parseColor("#44888888")) } }
                val tv = TextView(activity).apply { text = label; textSize = 11f; setTextColor(if (selected) primary else onSurface); setPadding(0, (5 * d).toInt(), 0, 0) }
                item.addView(dot); item.addView(tv)
                item.setOnClickListener {
                    dialog.dismiss()
                    when (idx) {
                        0 -> { prefs.edit().putInt(KEY_BG_MODE, 0).apply(); activity.recreate() }
                        1 -> { prefs.edit().putInt(KEY_BG_MODE, 1).apply(); applyBackgroundColor(activity, true) }
                        2, 3, 4, 5 -> { prefs.edit().putInt(KEY_BG_MODE, 2).putInt(KEY_CUSTOM_COLOR, swatchColor).apply(); applyBackgroundColor(activity, true) }
                        6 -> showRgbPickerDialog(activity)
                    }
                }; row.addView(item)
            }
            root.addView(row)
            if (onPickWallpaper != null) {
                root.addView(TextView(activity).apply {
                    text = if (isWallpaperActive(activity)) "更换本地背景壁纸" else "选择本地背景壁纸"; gravity = Gravity.CENTER; textSize = 14f; setTextColor(primary)
                    layoutParams = LinearLayout.LayoutParams(-1, (40 * d).toInt()).apply { bottomMargin = (10 * d).toInt() }
                    background = GradientDrawable().apply { cornerRadius = 20 * d; setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(primary, 28)); setStroke((1 * d).toInt(), primary) }
                    setOnClickListener { dialog.dismiss(); onPickWallpaper() }
                })
            }
            if (isWallpaperActive(activity)) {
                val initDim = prefs.getInt(KEY_WALLPAPER_DIM, 45)
                val dimTv = TextView(activity).apply { text = "壁纸遮罩浓度: $initDim%"; setTextColor(onSurface); textSize = 13f; setPadding((4 * d).toInt(), (4 * d).toInt(), 0, (2 * d).toInt()) }
                val dimSb = SeekBar(activity).apply { max = 85; progress = initDim; setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener { override fun onProgressChanged(sb: SeekBar?, p: Int, u: Boolean) { dimTv.text = "壁纸遮罩浓度: $p%"; prefs.edit().putInt(KEY_WALLPAPER_DIM, p).apply(); setWinWallpaper(activity) }; override fun onStartTrackingTouch(sb: SeekBar?) {}; override fun onStopTrackingTouch(sb: SeekBar?) {} }) }
                root.addView(dimTv); root.addView(dimSb)
            }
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
            root.addView(TextView(activity).apply { text = "应用配色"; gravity = Gravity.CENTER; textSize = 15f; setTextColor(if (androidx.core.graphics.ColorUtils.calculateLuminance(pri) > 0.52) Color.parseColor("#14181D") else Color.WHITE); layoutParams = LinearLayout.LayoutParams(-1, (44 * d).toInt()).apply { topMargin = (16 * d).toInt() }; background = GradientDrawable().apply { cornerRadius = 22 * d; setColor(pri) }; setOnClickListener { prefs.edit().putInt(KEY_BG_MODE, 2).putInt(KEY_CUSTOM_COLOR, Color.rgb(r, g, b)).apply(); applyBackgroundColor(activity, true); dialog.dismiss() } })
        }.show()
    }
}