package com.aistra.hail.utils
import android.content.Context; import android.content.res.ColorStateList; import android.graphics.*
import android.graphics.drawable.*; import android.os.Build; import android.view.*; import android.widget.*
import androidx.core.graphics.ColorUtils; import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.color.MaterialColors
object ActionSheet {
    fun create(context: Context, title: String? = null, contentBuilder: (LinearLayout, BottomSheetDialog) -> Unit): BottomSheetDialog {
        val d = context.resources.displayMetrics.density; val dp = { v: Int -> (v * d).toInt() }
        val dialog = BottomSheetDialog(context)
        val surface = com.aistra.hail.app.ThemeCustomizer.getSurfaceColor(context)
        val onSurface = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurface, Color.WHITE)
        val outline = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOutlineVariant, Color.GRAY)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(12), dp(20), dp(24))
            background = GradientDrawable().apply { setColor(surface); setStroke(1, ColorUtils.setAlphaComponent(outline, 42)); cornerRadii = floatArrayOf(24*d,24*d,24*d,24*d,0f,0f,0f,0f) }
        }
        root.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(4)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(14) }
            background = GradientDrawable().apply { setColor(ColorUtils.setAlphaComponent(outline, 115)); cornerRadius = 2 * d }
        })
        if (!title.isNullOrEmpty()) root.addView(TextView(context).apply { text = title; setTextColor(onSurface); textSize = 15.5f; typeface = Typeface.DEFAULT_BOLD; setPadding(dp(4), 0, dp(4), dp(12)) })
        contentBuilder(root, dialog); dialog.setContentView(root)
        dialog.window?.let { w ->
            w.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.setBackgroundColor(Color.TRANSPARENT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) { w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND); w.attributes = w.attributes.apply { blurBehindRadius = 48 } }
        }
        return dialog
    }
    fun showList(context: Context, title: String? = null, items: List<Pair<String, () -> Unit>>) {
        val d = context.resources.displayMetrics.density; val dp = { v: Int -> (v * d).toInt() }
        val cardBg = MaterialColors.getColor(context, com.google.android.material.R.attr.colorSurfaceContainerHigh, Color.DKGRAY)
        val onSurface = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurface, Color.WHITE)
        val primary = MaterialColors.getColor(context, androidx.appcompat.R.attr.colorPrimary, Color.CYAN)
        val errorCol = MaterialColors.getColor(context, androidx.appcompat.R.attr.colorError, Color.RED)
        val rip = ColorUtils.setAlphaComponent(onSurface, 22)
        create(context, title) { root, dialog ->
            val danger = listOf("移除", "卸载", "清除", "立即冻回", "隐藏标签")
            listOf(false to items.filterNot { (l, _) -> danger.any { l.contains(it) } }, true to items.filter { (l, _) -> danger.any { l.contains(it) } }).filter { it.second.isNotEmpty() }.forEachIndexed { gIdx, (isD, grp) ->
                val box = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL; setPadding(dp(6), dp(4), dp(6), dp(4))
                    background = GradientDrawable().apply { setColor(if (isD) ColorUtils.setAlphaComponent(errorCol, 20) else cardBg); cornerRadius = dp(16).toFloat() }
                    layoutParams = LinearLayout.LayoutParams(-1, -2).apply { if (gIdx == 0) bottomMargin = dp(10) }
                }
                grp.forEach { (label, act) ->
                    val sel = label.startsWith("●") || label.startsWith("✓")
                    val mask = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(12).toFloat() }
                    box.addView(TextView(context).apply {
                        text = label; setTextColor(if (isD) errorCol else if (sel) primary else onSurface); textSize = 14.5f
                        if (sel || isD) typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER_VERTICAL; minHeight = dp(46); setPadding(dp(12), dp(10), dp(12), dp(10))
                        background = RippleDrawable(ColorStateList.valueOf(rip), null, mask); HUI.bindPressScale(this, 0.97f); setOnClickListener { dialog.dismiss(); act() }
                    })
                }
                root.addView(box)
            }
        }.show()
    }
    fun showIconList(context: Context, title: String? = null, items: List<Triple<Int, String, () -> Unit>>) {
        val d = context.resources.displayMetrics.density; val dp = { v: Int -> (v * d).toInt() }
        val cardBg = MaterialColors.getColor(context, com.google.android.material.R.attr.colorSurfaceContainerHigh, Color.DKGRAY)
        val onSurface = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurface, Color.WHITE)
        val errorCol = MaterialColors.getColor(context, androidx.appcompat.R.attr.colorError, Color.RED)
        val rip = ColorUtils.setAlphaComponent(onSurface, 22)
        create(context, title) { root, dialog ->
            val danger = listOf("移除", "卸载", "清除", "清理", "立即冻回")
            listOf(false to items.filterNot { (_, l, _) -> danger.any { l.contains(it) } }, true to items.filter { (_, l, _) -> danger.any { l.contains(it) } }).filter { it.second.isNotEmpty() }.forEachIndexed { gIdx, (isD, grp) ->
                val box = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL; setPadding(dp(6), dp(4), dp(6), dp(4))
                    background = GradientDrawable().apply { setColor(if (isD) ColorUtils.setAlphaComponent(errorCol, 20) else cardBg); cornerRadius = dp(16).toFloat() }
                    layoutParams = LinearLayout.LayoutParams(-1, -2).apply { if (gIdx == 0) bottomMargin = dp(10) }
                }
                grp.forEach { (iconRes, label, act) ->
                    val col = if (isD) errorCol else onSurface
                    val mask = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(12).toFloat() }
                    val row = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(46); setPadding(dp(12), dp(10), dp(12), dp(10))
                        background = RippleDrawable(ColorStateList.valueOf(rip), null, mask); HUI.bindPressScale(this, 0.97f); setOnClickListener { dialog.dismiss(); act() }
                    }
                    row.addView(ImageView(context).apply { setImageResource(iconRes); imageTintList = ColorStateList.valueOf(col); layoutParams = LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(12) } })
                    row.addView(TextView(context).apply { text = label; setTextColor(col); textSize = 14.5f; if (isD) typeface = Typeface.DEFAULT_BOLD })
                    box.addView(row)
                }
                root.addView(box)
            }
        }.show()
    }
}
