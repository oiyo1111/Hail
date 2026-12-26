package com.aistra.hail.utils

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.aistra.hail.R
import com.aistra.hail.app.HailData
import com.aistra.hail.ui.main.MainActivity
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.color.MaterialColors

object AdvancedModeSheet {

    fun showModePicker(activity: android.app.Activity, onChanged: ((String) -> Unit)? = null) {
        val act = activity as? MainActivity ?: return
        show(act)
    }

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

        val bgSurface = com.aistra.hail.app.ThemeCustomizer.getSurfaceColor(activity)
        val bgCard = com.aistra.hail.app.ThemeCustomizer.getElevatedSurfaceColor(activity)
        val bgSelected = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSecondaryContainer, 0xFFDCE4F9.toInt())
        val onSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.BLACK)
        val onSurfaceVar = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.DKGRAY)
        val primary = MaterialColors.getColor(activity, androidx.appcompat.R.attr.colorPrimary, 0xFF1976D2.toInt())

        val groups = listOf(
            ModeGroup("Shizuku", "推荐 · 无线 ADB 免 Root 冻结", HailData.SHIZUKU, listOf(
                "停用 (Disable)" to HailData.MODE_SHIZUKU_DISABLE,
                "隐藏 (Hide)" to HailData.MODE_SHIZUKU_HIDE,
                "暂停 (Suspend)" to HailData.MODE_SHIZUKU_SUSPEND,
                "强行停止 (Stop)" to HailData.MODE_SHIZUKU_STOP
            )),
            ModeGroup("Root", "需超级用户权限", HailData.SU, listOf(
                "停用 (Disable)" to HailData.MODE_SU_DISABLE,
                "隐藏 (Hide)" to HailData.MODE_SU_HIDE,
                "暂停 (Suspend)" to HailData.MODE_SU_SUSPEND,
                "强行停止 (Stop)" to HailData.MODE_SU_STOP
            )),
            ModeGroup("Dhizuku", "需激活 Dhizuku 设备管理", HailData.DHIZUKU, listOf(
                "隐藏 (Hide)" to HailData.MODE_DHIZUKU_HIDE,
                "暂停 (Suspend)" to HailData.MODE_DHIZUKU_SUSPEND
            )),
            ModeGroup("设备所有者", "需电脑 ADB 激活 Device Owner", HailData.OWNER, listOf(
                "隐藏 (Hide)" to HailData.MODE_OWNER_HIDE,
                "暂停 (Suspend)" to HailData.MODE_OWNER_SUSPEND
            )),
            ModeGroup("Island 炼妖壶", "通过工作资料隔离冻结", HailData.ISLAND, listOf(
                "隐藏 (Hide)" to HailData.MODE_ISLAND_HIDE,
                "暂停 (Suspend)" to HailData.MODE_ISLAND_SUSPEND
            )),
            ModeGroup("系统特权 / 越狱", "Priv-App 系统授权或越狱环境", HailData.PRIVAPP, listOf(
                "特权停用 (PrivApp)" to HailData.MODE_PRIVAPP_DISABLE,
                "特权强停 (PrivApp)" to HailData.MODE_PRIVAPP_STOP,
                "越狱停用 (Jailbreak)" to HailData.MODE_JAILBREAK_DISABLE
            ))
        )
        var expandedIdx = groups.indexOfFirst { HailData.workingMode.startsWith(it.prefix) }.coerceAtLeast(0)

        val sheetRoot = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL; setPadding(20.dp(), 12.dp(), 20.dp(), 24.dp())
            background = GradientDrawable().apply { setColor(bgSurface); val r = 26.dp().toFloat(); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f) }
        }
        sheetRoot.addView(View(activity).apply {
            background = GradientDrawable().apply { setColor(onSurfaceVar); alpha = 80; cornerRadius = 2.dp().toFloat() }
            layoutParams = LinearLayout.LayoutParams(36.dp(), 4.dp()).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = 14.dp() }
        })
        val header = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 16.dp() } }
        header.addView(TextView(activity).apply { text = "高级功能"; textSize = 20f; setTypeface(null, Typeface.BOLD); setTextColor(onSurface); layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
        header.addView(TextView(activity).apply { text = "✕"; textSize = 18f; gravity = Gravity.CENTER; setTextColor(onSurfaceVar); layoutParams = LinearLayout.LayoutParams(36.dp(), 36.dp()); setOnClickListener { dialog.dismiss() } })
        sheetRoot.addView(header)
        sheetRoot.addView(TextView(activity).apply { text = "自动化"; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(primary); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 8.dp() } })
        val autoText = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        val autoTitle = TextView(activity).apply { text = "锁屏后自动冻结"; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(onSurface) }
        val autoSub = TextView(activity).apply { text = if (HailData.autoFreezeAfterLock) "已开启 · 锁屏后自动冻结受管应用" else "已关闭 · 点击原位开启"; textSize = 12f; setTextColor(if (HailData.autoFreezeAfterLock) primary else onSurfaceVar); setPadding(0, 2.dp(), 0, 0) }
        val autoBadge = TextView(activity).apply { text = if (HailData.autoFreezeAfterLock) "已开启" else "已关闭"; textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(if (HailData.autoFreezeAfterLock) primary else onSurfaceVar) }
        autoText.addView(autoTitle); autoText.addView(autoSub)
        val autoCard = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = GradientDrawable().apply { setColor(bgCard); cornerRadius = 18.dp().toFloat() }; setPadding(16.dp(), 14.dp(), 16.dp(), 14.dp()); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 18.dp() }
            setOnClickListener {
                val next = !HailData.autoFreezeAfterLock
                androidx.preference.PreferenceManager.getDefaultSharedPreferences(activity).edit().putBoolean(HailData.AUTO_FREEZE_AFTER_LOCK, next).apply()
                com.aistra.hail.HailApp.app.setAutoFreezeService(next)
                autoSub.text = if (next) "已开启 · 锁屏后自动冻结受管应用" else "已关闭 · 点击原位开启"
                autoSub.setTextColor(if (next) primary else onSurfaceVar); autoBadge.text = if (next) "已开启" else "已关闭"; autoBadge.setTextColor(if (next) primary else onSurfaceVar)
            }
        }
        autoCard.addView(autoText); autoCard.addView(autoBadge)
        sheetRoot.addView(autoCard)
        sheetRoot.addView(TextView(activity).apply { text = "工作模式"; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(primary); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 8.dp() } })
        val accordionBox = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        fun rebuildAccordion() {
            accordionBox.removeAllViews()
            val curMode = HailData.workingMode
            val isDef = curMode == HailData.MODE_DEFAULT
            accordionBox.addView(TextView(activity).apply {
                text = if (isDef) "● 仅浏览（默认 · 不冻结）" else "○ 仅浏览（默认 · 不冻结）"; textSize = 14f; setTypeface(null, Typeface.BOLD)
                setTextColor(if (isDef) primary else onSurface); setPadding(16.dp(), 14.dp(), 16.dp(), 14.dp())
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 10.dp() }
                background = GradientDrawable().apply { setColor(bgCard); cornerRadius = 18.dp().toFloat(); if (isDef) setStroke((1.5f * dp).toInt(), primary) }
                setOnClickListener { HailData.sp.edit().putString(HailData.WORKING_MODE, HailData.MODE_DEFAULT).apply(); HUI.showToast("已切换至 仅浏览（默认）"); rebuildAccordion() }
            })
            groups.forEachIndexed { idx, grp ->
                val isExp = idx == expandedIdx
                val isActiveGrp = curMode.startsWith(grp.prefix) || (grp.prefix == HailData.PRIVAPP && curMode == HailData.MODE_JAILBREAK_DISABLE)
                val card = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL; setPadding(16.dp(), 14.dp(), 16.dp(), 14.dp())
                    layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 10.dp() }
                    background = GradientDrawable().apply { setColor(bgCard); cornerRadius = 18.dp().toFloat(); if (isActiveGrp) setStroke((1.5f * dp).toInt(), primary) }
                }
                val topRow = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    setOnClickListener { expandedIdx = if (expandedIdx == idx) -1 else idx; rebuildAccordion() }
                }
                val titleCol = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
                titleCol.addView(TextView(activity).apply { text = if (isActiveGrp) "${grp.title} · 当前使用" else grp.title; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(if (isActiveGrp) primary else onSurface) })
                titleCol.addView(TextView(activity).apply { text = grp.subtitle; textSize = 12f; setTextColor(onSurfaceVar); setPadding(0, 2.dp(), 0, 0) })
                topRow.addView(titleCol); topRow.addView(TextView(activity).apply { text = if (isExp) "▴" else "▾"; textSize = 16f; setTextColor(onSurfaceVar) })
                card.addView(topRow)
                if (isExp) {
                    val grid = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = 12.dp() } }
                    grp.options.chunked(2).forEach { pair ->
                        val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 8.dp() } }
                        pair.forEachIndexed { cIdx, (optLabel, optVal) ->
                            val selected = curMode == optVal
                            row.addView(TextView(activity).apply {
                                text = (if (selected) "● " else "○ ") + optLabel; textSize = 13f; gravity = Gravity.CENTER_VERTICAL
                                setTextColor(if (selected) primary else onSurface); setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
                                setPadding(12.dp(), 10.dp(), 12.dp(), 10.dp())
                                background = GradientDrawable().apply { setColor(if (selected) bgSelected else bgSurface); cornerRadius = 12.dp().toFloat(); if (selected) setStroke((1.2f * dp).toInt(), primary) }
                                layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { if (cIdx == 0 && pair.size > 1) marginEnd = 8.dp() }
                                setOnClickListener { HailData.sp.edit().putString(HailData.WORKING_MODE, optVal).apply(); HUI.showToast("已切换至 $optLabel"); rebuildAccordion() }
                            })
                        }
                        grid.addView(row)
                    }
                    card.addView(grid)
                }
                accordionBox.addView(card)
            }
        }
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
