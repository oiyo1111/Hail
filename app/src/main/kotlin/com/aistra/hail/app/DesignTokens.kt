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

    fun capsuleBgColor(context: Context): Int = ColorUtils.setAlphaComponent(ThemeCustomizer.getDockFrostedColor(context), 244)
    fun capsuleTextColor(context: Context): Int { val isDark = ColorUtils.calculateLuminance(ColorUtils.setAlphaComponent(ThemeCustomizer.getDockFrostedColor(context), 255)) < 0.48; return if (isDark) Color.parseColor("#F5F8FA") else Color.parseColor("#14181D") }
    fun frostedCapsuleDrawable(context: Context, radiusDp: Float = RADIUS_CAPSULE_DP): GradientDrawable {
        val d = context.resources.displayMetrics.density
        val bg = ColorUtils.setAlphaComponent(ThemeCustomizer.getDockFrostedColor(context), 244)
        val isDark = ColorUtils.calculateLuminance(ColorUtils.setAlphaComponent(bg, 255)) < 0.48
        val outline = MaterialColors.getColor(
            context, com.google.android.material.R.attr.colorOutlineVariant, Color.GRAY
        )
        val stroke = ColorUtils.setAlphaComponent(
            if (ThemeCustomizer.isWallpaperActive(context)) (if (isDark) Color.WHITE else Color.BLACK) else outline,
            if (isDark) 96 else 120
        )
        return GradientDrawable().apply {
            cornerRadius = radiusDp * d
            setColor(bg)
            setStroke((1f * d).toInt().coerceAtLeast(1), stroke)
        }
    }
}
