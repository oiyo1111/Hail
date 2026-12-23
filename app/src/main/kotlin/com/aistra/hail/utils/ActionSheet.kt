package com.aistra.hail.utils

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.color.MaterialColors

object ActionSheet {
    fun create(context: Context, title: String? = null, contentBuilder: (LinearLayout, BottomSheetDialog) -> Unit): BottomSheetDialog {
        val d = context.resources.displayMetrics.density
        val dp = { v: Int -> (v * d).toInt() }
        val dialog = BottomSheetDialog(context)
        val surface = MaterialColors.getColor(context, com.google.android.material.R.attr.colorSurfaceContainerLow, Color.DKGRAY)
        val onSurface = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurface, Color.WHITE)
        val outline = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOutlineVariant, Color.GRAY)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(24))
            background = GradientDrawable().apply {
                setColor(surface)
                cornerRadii = floatArrayOf(24 * d, 24 * d, 24 * d, 24 * d, 0f, 0f, 0f, 0f)
            }
        }
        val handle = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(4)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(14) }
            background = GradientDrawable().apply { setColor(outline); cornerRadius = 2 * d }
        }
        root.addView(handle)
        if (!title.isNullOrEmpty()) {
            root.addView(TextView(context).apply {
                text = title; setTextColor(onSurface); textSize = 15f; typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(4), 0, dp(4), dp(10))
            })
        }
        contentBuilder(root, dialog)
        dialog.setContentView(root)
        dialog.window?.let { w ->
            w.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.setBackgroundColor(Color.TRANSPARENT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                w.attributes = w.attributes.apply { blurBehindRadius = 48 }
            }
        }
        return dialog
    }

    fun showList(context: Context, title: String? = null, items: List<Pair<String, () -> Unit>>) {
        val d = context.resources.displayMetrics.density
        val dp = { v: Int -> (v * d).toInt() }
        val onSurface = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurface, Color.WHITE)
        val rippleAttr = TypedValue().also { context.theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true) }.resourceId
        create(context, title) { root, dialog ->
            items.forEach { (label, action) ->
                root.addView(TextView(context).apply {
                    text = label; setTextColor(onSurface); textSize = 15f
                    gravity = Gravity.CENTER_VERTICAL
                    minHeight = dp(48); setPadding(dp(12), dp(10), dp(12), dp(10))
                    setBackgroundResource(rippleAttr)
                    setOnClickListener { dialog.dismiss(); action() }
                })
            }
        }.show()
    }
}