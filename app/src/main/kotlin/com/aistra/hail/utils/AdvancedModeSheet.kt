package com.aistra.hail.utils

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.navigation.fragment.NavHostFragment
import com.aistra.hail.R
import com.aistra.hail.app.HailData
import com.aistra.hail.ui.main.MainActivity
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.color.MaterialColors

object AdvancedModeSheet {
    private data class ModeGroup(
        val title: String,
        val subtitle: String,
        val prefix: String,
        val options: List<Pair<String, String>>
    )

    fun show(activity: MainActivity) {
        val dialog = BottomSheetDialog(activity)
        val dp = activity.resources.displayMetrics.density
        fun Int.dp() = (this * dp + 0.5f).toInt()

        val bgSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurfaceContainerLow, Color.WHITE)
        val bgCard = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurfaceContainer, 0xFFF2F3F5.toInt())
        val bgSelected = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSecondaryContainer, 0xFFDCE4F9.toInt())
        val onSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.BLACK)
        val onSurfaceVar = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.DKGRAY)
        val primary = MaterialColors.getColor(activity, androidx.appcompat.R.attr.colorPrimary, 0xFF1976D2.toInt())

        val groups = listOf(
            ModeGroup("Shizuku", "推荐 · 无线 ADB 免 Root 冻结", HailData.SHIZUKU, listOf(
                "停用 (Disable)" to HailData.MODE_SHIZUKU_DISABLE,
                "隐藏 (Hide)" to HailData.MODE_SHIZUKU_HIDE,
                "暂停 (Suspend)" to HailData.MODE_SHIZUKU_SUSPEND,
                "仅浏览 (默认)" to HailData.MODE_DEFAULT
            )),
            ModeGroup("Root", "需超级用户权限", HailData.SU, listOf(
                "停用 (Disable)" to HailData.MODE_SU_DISABLE,
                "隐藏 (Hide)" to HailData.MODE_SU_HIDE,
                "暂停 (Suspend)" to HailData.MODE_SU_SUSPEND,
                "仅浏览 (默认)" to HailData.MODE_DEFAULT
            )),
            ModeGroup("Dhizuku", "需激活 Dhizuku 设备管理", HailData.DHIZUKU, listOf(
                "隐藏 (Hide)" to HailData.MODE_DHIZUKU_HIDE,
                "暂停 (Suspend)" to HailData.MODE_DHIZUKU_SUSPEND
            )),
            ModeGroup("设备所有者", "需电脑 ADB 激活 Device Owner", HailData.OWNER, listOf(
                "隐藏 (Hide)" to HailData.MODE_OWNER_HIDE,
                "暂停 (Suspend)" to HailData.MODE_OWNER_SUSPEND
            ))
        )
        var expandedIdx = groups.indexOfFirst { HailData.workingMode.startsWith(it.prefix) }.coerceAtLeast(0)

        rebuildAccordion()
        sheetRoot.addView(ScrollView(activity).apply { addView(accordionBox) })
        dialog.setContentView(sheetRoot)
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            dialog.window?.attributes?.blurBehindRadius = 24
        }
        dialog.show()
    }
}
