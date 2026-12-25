package com.aistra.hail.utils

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.navigation.fragment.NavHostFragment
import com.aistra.hail.R
import com.aistra.hail.app.HailData
import com.aistra.hail.ui.home.HomeFragment
import com.aistra.hail.ui.home.PagerFragment
import com.aistra.hail.ui.main.MainActivity
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder

object OrganizeSheet {
    fun show(activity: MainActivity) {
        val dialog = BottomSheetDialog(activity)
        val dp = activity.resources.displayMetrics.density
        fun Int.dp() = (this * dp + 0.5f).toInt()

        val bgSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurfaceContainerLow, Color.WHITE)
        val bgCard = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurfaceContainer, 0xFFF2F3F5.toInt())
        val onSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.BLACK)
        val onSurfaceVar = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.DKGRAY)
        val primary = MaterialColors.getColor(activity, androidx.appcompat.R.attr.colorPrimary, 0xFF1976D2.toInt())
        val errorCol = MaterialColors.getColor(activity, androidx.appcompat.R.attr.colorError, 0xFFDC2626.toInt())

        fun syncHome() {
            val nh = activity.supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as? NavHostFragment
            val hf = nh?.childFragmentManager?.fragments?.firstOrNull { it is HomeFragment } as? HomeFragment
            hf?.view?.findViewById<androidx.viewpager2.widget.ViewPager2>(R.id.pager)?.adapter?.notifyDataSetChanged()
            (hf?.childFragmentManager?.fragments?.firstOrNull { it.isVisible } as? PagerFragment)?.updateCurrentList()
        }

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL; setPadding(20.dp(), 12.dp(), 20.dp(), 24.dp())
            background = GradientDrawable().apply { setColor(bgSurface); val r = 26.dp().toFloat(); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f) }
        }
        root.addView(View(activity).apply {
            background = GradientDrawable().apply { setColor(onSurfaceVar); alpha = 80; cornerRadius = 2.dp().toFloat() }
            layoutParams = LinearLayout.LayoutParams(36.dp(), 4.dp()).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = 14.dp() }
        })
        val header = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 16.dp() } }
        header.addView(TextView(activity).apply { text = "分组整理"; textSize = 20f; setTypeface(null, Typeface.BOLD); setTextColor(onSurface); layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
        header.addView(TextView(activity).apply { text = "✕"; textSize = 18f; gravity = Gravity.CENTER; setTextColor(onSurfaceVar); layoutParams = LinearLayout.LayoutParams(36.dp(), 36.dp()); setOnClickListener { dialog.dismiss() } })
        root.addView(header)

        val contentCol = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        fun rebuild() {
            contentCol.removeAllViews()
            val ungrouped = HailData.checkedList.filter { HailData.TAG_DEFAULT in it.tagIdList && it.tagIdList.size == 1 }
            val customTags = HailData.tags.filter { it.second > 0 }
            val uninstalled = HailData.checkedList.filter { HPackages.isAppUninstalled(it.packageName) }

            // 1. 待归类收纳池
            val poolCard = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(16.dp(), 14.dp(), 16.dp(), 14.dp())
                background = GradientDrawable().apply { setColor(bgCard); cornerRadius = 18.dp().toFloat() }
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 12.dp() }
                setOnClickListener {
                    if (ungrouped.isEmpty()) { HUI.showToast("所有应用均已分配分组"); return@setOnClickListener }
                    if (customTags.isEmpty()) { HUI.showToast("请先在下方新建一个分组"); return@setOnClickListener }
                    val items = customTags.map { (tName, tId) ->
                        "全部归入「$tName」(${ungrouped.size})" to {
                            ungrouped.forEach { it.tagIdList.clear(); it.tagIdList.add(tId) }
                            HailData.saveApps(); syncHome(); rebuild()
                            HUI.showToast("已将 ${ungrouped.size} 个应用归入「$tName」")
                        }
                    }
                    ActionSheet.showList(activity, "批量归类未分组应用", items)
                }
            }
            val poolText = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
            poolText.addView(TextView(activity).apply { text = "未分组应用 · ${ungrouped.size} 个"; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(onSurface) })
            poolText.addView(TextView(activity).apply { text = if (ungrouped.isEmpty()) "全部应用已归类完毕" else "点击一键批量移入指定分组"; textSize = 12f; setTextColor(onSurfaceVar); setPadding(0, 2.dp(), 0, 0) })
            poolCard.addView(poolText); poolCard.addView(TextView(activity).apply { text = "›"; textSize = 18f; setTextColor(primary) })
            contentCol.addView(poolCard)

            // 2. 清理已卸载幽灵残留
            if (uninstalled.isNotEmpty()) {
                val cleanCard = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(16.dp(), 14.dp(), 16.dp(), 14.dp())
                    background = GradientDrawable().apply { setColor(bgCard); cornerRadius = 18.dp().toFloat(); setStroke((1.2f * dp).toInt(), errorCol) }
                    layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 14.dp() }
                    setOnClickListener {
                        uninstalled.forEach { HailData.removeCheckedApp(it.packageName, false) }
                        HailData.saveApps(); syncHome(); rebuild()
                        HUI.showToast("已清理 ${uninstalled.size} 个已卸载残留")
                    }
                }
                cleanCard.addView(TextView(activity).apply { text = "清理 ${uninstalled.size} 个已卸载幽灵应用"; textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(errorCol); layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
                cleanCard.addView(TextView(activity).apply { text = "立即清理"; textSize = 13f; setTextColor(errorCol) })
                contentCol.addView(cleanCard)
            }

            // 3. 分组管理中心
            val tagHeader = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = 4.dp(); bottomMargin = 10.dp() } }
            tagHeader.addView(TextView(activity).apply { text = "自定义分组 (${customTags.size})"; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(primary); layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
            tagHeader.addView(TextView(activity).apply {
                text = "+ 新建分组"; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(primary)
                setOnClickListener {
                    val input = EditText(activity).apply { hint = "输入分组名称" }
                    MaterialAlertDialogBuilder(activity).setTitle("新建分组").setView(input).setPositiveButton(android.R.string.ok) { _, _ ->
                        val n = input.text.toString().trim()
                        if (n.isNotEmpty() && HailData.tags.none { it.first == n }) {
                            val nextId = (HailData.tags.maxOfOrNull { it.second } ?: 0) + 1
                            HailData.tags.add(n to nextId); HailData.saveTags(); syncHome(); rebuild()
                        }
                    }.setNegativeButton(android.R.string.cancel, null).show()
                }
            })
            contentCol.addView(tagHeader)

            customTags.forEachIndexed { cIdx, (tName, tId) ->
                val cnt = HailData.checkedList.count { tId in it.tagIdList }
                val row = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(14.dp(), 12.dp(), 12.dp(), 12.dp())
                    background = GradientDrawable().apply { setColor(bgCard); cornerRadius = 16.dp().toFloat() }
                    layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 8.dp() }
                }
                val infoCol = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
                infoCol.addView(TextView(activity).apply { text = tName; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(onSurface) })
                infoCol.addView(TextView(activity).apply { text = "$cnt 个应用"; textSize = 12f; setTextColor(onSurfaceVar) })
                row.addView(infoCol)

                fun actionTxt(label: String, col: Int = onSurfaceVar, onClick: () -> Unit) = TextView(activity).apply {
                    text = label; textSize = 14f; setTextColor(col); gravity = Gravity.CENTER
                    setPadding(8.dp(), 6.dp(), 8.dp(), 6.dp()); setOnClickListener { onClick() }
                }
                if (cIdx > 0) row.addView(actionTxt("↑") {
                    val realIdx = HailData.tags.indexOfFirst { it.second == tId }
                    if (realIdx > 1) { HailData.tags.add(realIdx - 1, HailData.tags.removeAt(realIdx)); HailData.saveTags(); syncHome(); rebuild() }
                })
                if (cIdx < customTags.lastIndex) row.addView(actionTxt("↓") {
                    val realIdx = HailData.tags.indexOfFirst { it.second == tId }
                    if (realIdx in 1 until HailData.tags.lastIndex) { HailData.tags.add(realIdx + 1, HailData.tags.removeAt(realIdx)); HailData.saveTags(); syncHome(); rebuild() }
                })
                row.addView(actionTxt("桌面", primary) {
                    val launchIntent = android.content.Intent(activity, com.aistra.hail.ui.api.TagPopupActivity::class.java).apply {
                        action = android.content.Intent.ACTION_VIEW
                        putExtra("tag_id", tId)
                        putExtra("tag_name", tName)
                    }
                    val info = androidx.core.content.pm.ShortcutInfoCompat.Builder(activity, "hail_tag_$tId")
                        .setShortLabel(tName)
                        .setIcon(androidx.core.graphics.drawable.IconCompat.createWithResource(activity, R.mipmap.ic_launcher))
                        .setIntent(launchIntent)
                        .build()
                    androidx.core.content.pm.ShortcutManagerCompat.requestPinShortcut(activity, info, null)
                    HUI.showToast("已请求添加「$tName」到桌面")
                })
                row.addView(actionTxt("改名", primary) {
                    val input = EditText(activity).apply { setText(tName) }
                    MaterialAlertDialogBuilder(activity).setTitle("重命名分组").setView(input).setPositiveButton(android.R.string.ok) { _, _ ->
                        val n = input.text.toString().trim()
                        val realIdx = HailData.tags.indexOfFirst { it.second == tId }
                        if (n.isNotEmpty() && realIdx != -1 && HailData.tags.none { it.first == n }) {
                            HailData.tags[realIdx] = n to tId; HailData.saveTags(); syncHome(); rebuild()
                        }
                    }.setNegativeButton(android.R.string.cancel, null).show()
                })
                row.addView(actionTxt("解散", errorCol) {
                    HailData.checkedList.filter { tId in it.tagIdList }.forEach { it.tagIdList.remove(tId); if (it.tagIdList.isEmpty()) it.tagIdList.add(HailData.TAG_DEFAULT) }
                    HailData.tags.removeAll { it.second == tId }
                    HailData.saveApps(); HailData.saveTags(); syncHome(); rebuild()
                    HUI.showToast("已解散「$tName」，应用已归入默认")
                })
                contentCol.addView(row)
            }
        }
        rebuild()
        root.addView(ScrollView(activity).apply { addView(contentCol) })
        dialog.setContentView(root)
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            dialog.window?.attributes?.blurBehindRadius = 24
        }
        dialog.show()
    }
}
