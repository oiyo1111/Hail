package com.aistra.hail.app

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import androidx.core.graphics.ColorUtils
import com.google.android.material.color.MaterialColors

object DesignTokens {
    const val RADIUS_SHEET_DP = 24f
    const val RADIUS_CAPSULE_DP = 22f
    const val RADIUS_CARD_DP = 18f
    const val RADIUS_ITEM_DP = 14f

    const val DURATION_PRESS_MS = 100L
    const val DURATION_RELEASE_MS = 180L
    const val DURATION_SHEET_MS = 220L

    fun capsuleBgColor(context: Context): Int =
        ColorUtils.setAlphaComponent(ThemeCustomizer.getDockFrostedColor(context), 248)

    fun isCapsuleDark(context: Context): Boolean =
        ColorUtils.calculateLuminance(ColorUtils.setAlphaComponent(ThemeCustomizer.getDockFrostedColor(context), 255)) < 0.48

    fun capsuleTextColor(context: Context): Int =
        if (isCapsuleDark(context)) Color.parseColor("#F5F8FA") else Color.parseColor("#14181D")

    fun capsuleActionColor(context: Context): Int {
        val isDark = isCapsuleDark(context)
        val raw = MaterialColors.getColor(context, androidx.appcompat.R.attr.colorPrimary, if (isDark) Color.parseColor("#7CC8FF") else Color.parseColor("#005FB8"))
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(raw, hsl)
        hsl[1] = hsl[1].coerceAtLeast(0.42f)
        hsl[2] = if (isDark) hsl[2].coerceIn(0.68f, 0.86f) else hsl[2].coerceIn(0.26f, 0.42f)
        return ColorUtils.HSLToColor(hsl)
    }

    fun frostedCapsuleDrawable(context: Context, radiusDp: Float = RADIUS_CAPSULE_DP): GradientDrawable {
        val d = context.resources.displayMetrics.density
        val bg = capsuleBgColor(context)
        val isDark = isCapsuleDark(context)
        val outline = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOutlineVariant, Color.GRAY)
        val stroke = ColorUtils.setAlphaComponent(
            if (ThemeCustomizer.isWallpaperActive(context)) (if (isDark) Color.WHITE else Color.BLACK) else outline,
            if (isDark) 108 else 128
        )
        return GradientDrawable().apply {
            cornerRadius = radiusDp * d
            setColor(bg)
            setStroke((1.1f * d).toInt().coerceAtLeast(1), stroke)
        }
    }
}
