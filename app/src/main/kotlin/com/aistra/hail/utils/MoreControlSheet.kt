package com.aistra.hail.utils

import kotlinx.coroutines.launch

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
import android.widget.TextView
import androidx.core.view.setPadding
import androidx.navigation.fragment.NavHostFragment
import com.aistra.hail.R
import com.aistra.hail.app.AppManager
import com.aistra.hail.app.BackupManager
import com.aistra.hail.app.HailData
import com.aistra.hail.ui.home.HomeFragment
import com.aistra.hail.ui.home.PagerFragment
import com.aistra.hail.ui.main.MainActivity
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.color.MaterialColors
import com.rosan.dhizuku.api.Dhizuku
import rikka.shizuku.Shizuku

object MoreControlSheet {
    fun show(activity: MainActivity) {
        val dialog = BottomSheetDialog(activity)
        val dp = activity.resources.displayMetrics.density
        fun Int.dp() = (this * dp + 0.5f).toInt()
        val bgSurface = com.aistra.hail.app.ThemeCustomizer.getSurfaceColor(activity)
        val bgCard = com.aistra.hail.app.ThemeCustomizer.getElevatedSurfaceColor(activity)
        val onSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.BLACK)
        val onSurfaceVar = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.DKGRAY)
        val primary = MaterialColors.getColor(activity, androidx.appcompat.R.attr.colorPrimary, 0xFF1976D2.toInt())
        fun cardBg(rDp: Int = 18) = GradientDrawable().apply { setColor(bgCard); cornerRadius = rDp.dp().toFloat() }
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20.dp(), 12.dp(), 20.dp(), 24.dp())
            background = GradientDrawable().apply {
                setColor(bgSurface)
                val r = 26.dp().toFloat()
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            }
        }
        root.addView(View(activity).apply {
            background = GradientDrawable().apply { setColor(onSurfaceVar); alpha = 80; cornerRadius = 2.dp().toFloat() }
            layoutParams = LinearLayout.LayoutParams(36.dp(), 4.dp()).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = 14.dp() }
        })
        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 16.dp() }
        }
        header.addView(TextView(activity).apply {
            text = "控制中心"; textSize = 20f; setTypeface(null, Typeface.BOLD); setTextColor(onSurface)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        header.addView(TextView(activity).apply {
            text = "✕"; textSize = 18f; gravity = Gravity.CENTER; setTextColor(onSurfaceVar)
            layoutParams = LinearLayout.LayoutParams(36.dp(), 36.dp())
            setOnClickListener { dialog.dismiss() }
        })
        root.addView(header)
        val (modeTitle, isConnected) = resolveWorkingModeStatus()
        val modeCard = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = cardBg(18); setPadding(16.dp(), 14.dp(), 16.dp(), 14.dp())
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 18.dp() }
        }
        modeCard.addView(ImageView(activity).apply {
            setImageResource(R.drawable.ic_baseline_android); imageTintList = ColorStateList.valueOf(onSurface)
            layoutParams = LinearLayout.LayoutParams(24.dp(), 24.dp()).apply { marginEnd = 14.dp() }
        })
        val modeInfo = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            setOnClickListener {
                dialog.dismiss()
                val modes = listOf("Shizuku · 停用" to HailData.MODE_SHIZUKU_DISABLE, "Shizuku · 隐藏" to HailData.MODE_SHIZUKU_HIDE, "Shizuku · 暂停" to HailData.MODE_SHIZUKU_SUSPEND, "Root · 停用" to HailData.MODE_SU_DISABLE, "Root · 隐藏" to HailData.MODE_SU_HIDE, "Root · 暂停" to HailData.MODE_SU_SUSPEND, "Dhizuku · 隐藏" to HailData.MODE_DHIZUKU_HIDE, "设备所有者 · 隐藏" to HailData.MODE_OWNER_HIDE)
                ActionSheet.showList(activity, "切换工作模式", modes.map { (l, m) -> (if (HailData.workingMode == m) "● $l" else l) to { androidx.preference.PreferenceManager.getDefaultSharedPreferences(activity).edit().putString(HailData.WORKING_MODE, m).apply(); HUI.showToast("已切换至 $l") } })
            }
        }
        modeInfo.addView(TextView(activity).apply { text = modeTitle; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(onSurface) })
        modeInfo.addView(TextView(activity).apply {
            text = if (isConnected) "● 已连接" else "● 未激活 / 点击配置"
            textSize = 12f; setTextColor(if (isConnected) 0xFF10B981.toInt() else onSurfaceVar); setPadding(0, 2.dp(), 0, 0)
        })
        modeCard.addView(modeInfo)
        modeCard.addView(TextView(activity).apply { text = "高级 ›"; textSize = 13f; setTextColor(primary); setPadding(6.dp(), 6.dp(), 6.dp(), 6.dp()); setOnClickListener { dialog.dismiss(); AdvancedModeSheet.show(activity) } })
        val canTerm = HailData.workingMode.startsWith(HailData.SU) || HailData.workingMode.startsWith(HailData.SHIZUKU)
        if (canTerm) {
            modeCard.addView(TextView(activity).apply {
                text = ">_ 终端"; textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(primary)
                background = GradientDrawable().apply { setColor(bgSurface); cornerRadius = 10.dp().toFloat() }
                setPadding(10.dp(), 6.dp(), 10.dp(), 6.dp())
                layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginStart = 8.dp() }
                setOnClickListener {
                    dialog.dismiss()
                    val input = android.widget.EditText(activity).apply { hint = activity.getString(R.string.command); setSingleLine() }
                    val presets = listOf("编译优化" to "cmd package bg-dexopt-job", "清理缓存" to "pm trim-caches 999G", "已禁列表" to "pm list packages -d", "电池状态" to "dumpsys battery", "进程内存" to "dumpsys meminfo")
                    val chipRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, 8.dp()) }
                    presets.forEach { (label, cmd) ->
                        chipRow.addView(TextView(activity).apply {
                            text = label; textSize = 12f; setTextColor(primary)
                            background = GradientDrawable().apply { setColor(bgCard); cornerRadius = 12.dp().toFloat() }
                            setPadding(10.dp(), 5.dp(), 10.dp(), 5.dp())
                            layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginEnd = 6.dp() }
                            setOnClickListener { input.setText(cmd); input.setSelection(cmd.length) }
                        })
                    }
                    val scrollChips = android.widget.HorizontalScrollView(activity).apply { isHorizontalScrollBarEnabled = false; addView(chipRow) }
                    val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; setPadding(20.dp(), 10.dp(), 20.dp(), 0); addView(scrollChips); addView(input) }
                    com.google.android.material.dialog.MaterialAlertDialogBuilder(activity).setTitle(R.string.action_terminal).setView(box)
                        .setPositiveButton(android.R.string.ok) { _, _ ->
                            val cmdStr = input.text.toString().trim()
                            if (cmdStr.isNotEmpty()) kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                                val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { AppManager.execute(cmdStr) }
                                val msg = res.second?.trim().orEmpty().ifEmpty { if (res.first == 0) "执行成功 (Exit 0)" else "" }
                                ActionSheet.create(activity, if (res.first == 0) "终端执行完成" else activity.getString(R.string.operation_failed, res.first.toString())) { rBox, dlg ->
                                    if (msg.isNotBlank()) {
                                        rBox.addView(TextView(activity).apply { text = msg; textSize = 12.5f; setTextColor(onSurface); typeface = Typeface.MONOSPACE; setPadding(4.dp(), 4.dp(), 4.dp(), 14.dp()) })
                                        rBox.addView(TextView(activity).apply { text = "复制输出结果"; gravity = Gravity.CENTER; textSize = 14f; setTextColor(primary); layoutParams = LinearLayout.LayoutParams(-1, 40.dp()); background = GradientDrawable().apply { cornerRadius = 20.dp().toFloat(); setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(primary, 28)) }; setOnClickListener { HUI.copyText(msg); dlg.dismiss() } })
                                    }
                                }.show()
                            }
                        }.setNegativeButton(android.R.string.cancel, null).show()
                }
            })
        }
        root.addView(modeCard)
        val pm = activity.getSystemService(android.os.PowerManager::class.java)
        if (pm != null && !pm.isIgnoringBatteryOptimizations(activity.packageName)) {
            root.addView(LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                background = GradientDrawable().apply { setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(primary, 26)); cornerRadius = 14.dp().toFloat(); setStroke(1.dp(), androidx.core.graphics.ColorUtils.setAlphaComponent(primary, 90)) }
                setPadding(14.dp(), 10.dp(), 14.dp(), 10.dp())
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 14.dp() }
                addView(TextView(activity).apply { text = "⚡ 建议关闭电池优化以保障熄屏/定时冻回"; textSize = 12.5f; setTextColor(primary); layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
                addView(TextView(activity).apply { text = "去设置 ›"; textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(primary) })
                setOnClickListener { dialog.dismiss(); runCatching { activity.startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:${activity.packageName}"))) } }
            })
        }

        fun activeHome(): HomeFragment? = (activity.supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as? NavHostFragment)?.childFragmentManager?.fragments?.firstOrNull { it is HomeFragment } as? HomeFragment
        fun activePager(): PagerFragment? { val hf = activeHome() ?: return null; return (hf.childFragmentManager.findFragmentByTag("f${hf.binding.pager.currentItem}") as? PagerFragment) ?: hf.childFragmentManager.fragments.filterIsInstance<PagerFragment>().firstOrNull { it.isResumed } }

        val controlGroup = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL; background = cardBg(18); setPadding(14.dp(), 14.dp(), 14.dp(), 14.dp())
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 14.dp() }
        }
        val tempPkgs = HailData.getTempUnfrozenPkgs().filter { !AppManager.isAppFrozen(it) }
        val runningCnt = HailData.checkedList.count { !AppManager.isAppFrozen(it.packageName) }
        val countRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(2.dp(), 0, 2.dp(), 12.dp()) }
        countRow.addView(TextView(activity).apply { text = "受管应用 (${HailData.checkedList.size})"; textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(onSurface); layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
        countRow.addView(TextView(activity).apply {
            text = if (tempPkgs.isNotEmpty()) "⏳ 临时运行 ${tempPkgs.size} 个 ›" else "运行中 $runningCnt 个"
            textSize = 12.5f; setTypeface(null, if (tempPkgs.isNotEmpty()) Typeface.BOLD else Typeface.NORMAL)
            setTextColor(if (tempPkgs.isNotEmpty()) primary else onSurfaceVar)
            if (tempPkgs.isNotEmpty()) setOnClickListener {
                dialog.dismiss()
                val items = tempPkgs.map { p -> "${HailData.checkedList.find { it.packageName == p }?.name ?: p}（立即冻回）" to { com.aistra.hail.work.HWork.cancelWork(p); HailData.removeTempUnfrozenPkg(p); AppManager.setAppFrozen(p, true); activePager()?.updateCurrentList(); activity.refreshFreezeBadge(); HUI.showToast("已冻回") } } + ("全部立即冻回 (${tempPkgs.size} 个)" to { tempPkgs.forEach { p -> com.aistra.hail.work.HWork.cancelWork(p); HailData.removeTempUnfrozenPkg(p); AppManager.setAppFrozen(p, true) }; activePager()?.updateCurrentList(); activity.refreshFreezeBadge(); HUI.showToast("已全部冻回") })
                ActionSheet.showList(activity, "临时运行中应用", items)
            }
        })
        controlGroup.addView(countRow)

        val actionRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 10.dp() } }
        fun bigActionBtn(label: String, iconRes: Int, marginEndDp: Int, onClick: () -> Unit): LinearLayout = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(10.dp(), 14.dp(), 10.dp(), 14.dp())
            background = GradientDrawable().apply { setColor(bgSurface); cornerRadius = 14.dp().toFloat() }
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = marginEndDp.dp() }
            addView(ImageView(activity).apply { setImageResource(iconRes); imageTintList = ColorStateList.valueOf(onSurface); layoutParams = LinearLayout.LayoutParams(20.dp(), 20.dp()).apply { marginEnd = 6.dp() } })
            addView(TextView(activity).apply { text = label; textSize = 14.5f; setTypeface(null, Typeface.BOLD); setTextColor(onSurface) })
            setOnClickListener { dialog.dismiss(); onClick() }
        }
        actionRow.addView(bigActionBtn("全部冻结", R.drawable.ic_round_frozen, 8) {
            activePager()?.triggerFreezeAction(false) ?: AppManager.setListFrozen(true, *HailData.checkedList.filterNot { it.whitelisted || AppManager.isAppFrozen(it.packageName) }.toTypedArray())?.let { HUI.showToast(R.string.msg_freeze, it) }
        })
        actionRow.addView(bigActionBtn("全部解冻", R.drawable.ic_round_unfrozen, 0) {
            AppManager.setListFrozen(false, *HailData.checkedList.filter { AppManager.isAppFrozen(it.packageName) }.toTypedArray())?.let { HUI.showToast(R.string.msg_unfreeze, it) }
        })
        controlGroup.addView(actionRow)

        fun gridCell(label: String, iconRes: Int, endDp: Int, onClick: () -> Unit): LinearLayout = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(14.dp(), 13.dp(), 14.dp(), 13.dp())
            background = GradientDrawable().apply { setColor(bgSurface); cornerRadius = 14.dp().toFloat() }
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = endDp.dp() }
            addView(ImageView(activity).apply { setImageResource(iconRes); imageTintList = ColorStateList.valueOf(onSurface); layoutParams = LinearLayout.LayoutParams(19.dp(), 19.dp()).apply { marginEnd = 10.dp() } })
            addView(TextView(activity).apply { text = label; textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(onSurface) })
            setOnClickListener { dialog.dismiss(); onClick() }
        }
        val r1 = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 8.dp() } }
        r1.addView(gridCell("分组整理", R.drawable.ic_dock_organize, 8) { OrganizeSheet.show(activity) })
        r1.addView(gridCell("批量管理", R.drawable.ic_dock_grid, 0) { activePager()?.toggleMultiSelectFromDock() })
        controlGroup.addView(r1)
        val r2 = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        r2.addView(gridCell("快捷方式", R.drawable.ic_dock_check, 8) { OrganizeSheet.showShortcutsSheet(activity) })
        r2.addView(gridCell("备份恢复", R.drawable.ic_dock_export, 0) { ActionSheet.showList(activity, "数据备份与恢复", listOf("导出配置与分组至下载目录" to { BackupManager.exportToDownloads(activity).fold(onSuccess = { path -> HUI.showToast("已导出至 $path") }, onFailure = { err -> HUI.showToast("导出失败: ${err.message}") }) }, "从下载目录导入恢复" to { BackupManager.restoreFromDownloads(activity).fold(onSuccess = { c -> HUI.showToast("已恢复 $c 个应用及分组"); activeHome()?.syncTabsAndPager() }, onFailure = { err -> HUI.showToast("导入失败: ${err.message}") }) })) })
        controlGroup.addView(r2)
        root.addView(controlGroup)

        val viewGroup = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; background = cardBg(18); setPadding(14.dp(), 12.dp(), 14.dp(), 12.dp()); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 14.dp() } }
        val isLowCollapsed = activePager()?.collapseLowFreq == true
        val lowRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(12.dp(), 11.dp(), 12.dp(), 11.dp())
            background = GradientDrawable().apply { setColor(bgSurface); cornerRadius = 14.dp().toFloat() }
            setOnClickListener { dialog.dismiss(); val c = activePager()?.toggleLowFreq() ?: false; HUI.showToast(if (c) "已折叠低频应用" else "已展开全部应用") }
        }
        lowRow.addView(TextView(activity).apply { text = "显隐低频应用"; textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(onSurface); layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
        lowRow.addView(TextView(activity).apply { text = if (isLowCollapsed) "已折叠 ›" else "显示中 ›"; textSize = 13f; setTextColor(if (isLowCollapsed) primary else onSurfaceVar) })
        viewGroup.addView(lowRow)
        val staleApps = HailData.checkedList.filter { !it.whitelisted && com.aistra.hail.app.FrecencyManager.getDaysSinceLastLaunch(it.packageName) >= 30 }
        if (staleApps.isNotEmpty()) {
            val staleRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(12.dp(), 11.dp(), 12.dp(), 11.dp())
                background = GradientDrawable().apply { setColor(bgSurface); cornerRadius = 14.dp().toFloat() }; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = 10.dp() }
                setOnClickListener {
                    dialog.dismiss()
                    ActionSheet.showList(activity, "久未使用清理 (${staleApps.size} 个)", staleApps.map { info ->
                        val days = com.aistra.hail.app.FrecencyManager.getDaysSinceLastLaunch(info.packageName)
                        "${info.name} (${if (days >= 999) "从未记录" else "${days}天未用"}) · 移出纳管" to { HailData.removeCheckedApp(info.packageName); activePager()?.updateCurrentList(); HUI.showToast("已将 ${info.name} 移出冰镇列表") }
                    })
                }
            }
            staleRow.addView(TextView(activity).apply { text = "久未使用清理"; textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(onSurface); layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
            staleRow.addView(TextView(activity).apply { text = "${staleApps.size} 个久未启用 ›"; textSize = 13f; setTextColor(primary) })
            viewGroup.addView(staleRow)
        }
        root.addView(viewGroup)

        val policyGroup = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; background = cardBg(18); setPadding(14.dp(), 12.dp(), 14.dp(), 12.dp()); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 8.dp() } }
        val lockRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(12.dp(), 11.dp(), 12.dp(), 11.dp()); background = GradientDrawable().apply { setColor(bgSurface); cornerRadius = 14.dp().toFloat() }; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 10.dp() } }
        val lockTxt = TextView(activity).apply { text = if (HailData.autoFreezeAfterLock) "已开启 ›" else "已关闭 ›"; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(if (HailData.autoFreezeAfterLock) primary else onSurfaceVar) }
        lockRow.addView(TextView(activity).apply { text = "锁屏后自动冻结"; textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(onSurface); layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
        lockRow.addView(lockTxt)
        lockRow.setOnClickListener {
            val next = !HailData.autoFreezeAfterLock
            androidx.preference.PreferenceManager.getDefaultSharedPreferences(activity).edit().putBoolean(HailData.AUTO_FREEZE_AFTER_LOCK, next).apply()
            com.aistra.hail.HailApp.app.setAutoFreezeService(next)
            lockTxt.text = if (next) "已开启 ›" else "已关闭 ›"; lockTxt.setTextColor(if (next) primary else onSurfaceVar)
            HUI.showToast(if (next) "已开启锁屏自动冻结" else "已关闭锁屏自动冻结")
        }
        policyGroup.addView(lockRow)
        val snapPkgs = HailData.getFocusSnapshotPkgs()
        val isFocusing = snapPkgs.isNotEmpty()
        val focusRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(12.dp(), 11.dp(), 12.dp(), 11.dp()); background = GradientDrawable().apply { setColor(bgSurface); cornerRadius = 14.dp().toFloat() }
            setOnClickListener {
                dialog.dismiss()
                if (isFocusing) {
                    val toRestore = HailData.checkedList.filter { it.packageName in snapPkgs && AppManager.isAppFrozen(it.packageName) }
                    HailData.setFocusSnapshotPkgs(emptySet())
                    val cnt = AppManager.setListFrozen(false, *toRestore.toTypedArray()) ?: 0
                    activePager()?.updateCurrentList(); activity.refreshFreezeBadge(); HUI.showToast("已结束专注，恢复 $cnt 个活跃应用")
                } else {
                    val running = HailData.checkedList.filter { !it.whitelisted && !AppManager.isAppFrozen(it.packageName) }
                    if (running.isEmpty()) { HUI.showToast("当前没有运行中的受管应用"); return@setOnClickListener }
                    HailData.setFocusSnapshotPkgs(running.map { it.packageName }.toSet())
                    val cnt = AppManager.setListFrozen(true, *running.toTypedArray()) ?: 0
                    activePager()?.updateCurrentList(); activity.refreshFreezeBadge(); HUI.showToast("已开启专注深冻，冻结并保存 $cnt 个活跃快照")
                }
            }
        }
        val focusInfo = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        focusInfo.addView(TextView(activity).apply { text = if (isFocusing) "结束专注并恢复 (${snapPkgs.size} 个)" else "专注深冻（保存活跃快照）"; textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(if (isFocusing) primary else onSurface) })
        focusInfo.addView(TextView(activity).apply { text = if (isFocusing) "点击仅解冻开启专注前正在运行的软件" else "冻结全部运行中软件，稍后一键原地恢复"; textSize = 11.5f; setTextColor(onSurfaceVar); setPadding(0, 2.dp(), 0, 0) })
        focusRow.addView(focusInfo)
        focusRow.addView(TextView(activity).apply { text = if (isFocusing) "恢复 ›" else "开启 ›"; textSize = 13f; setTextColor(primary) })
        policyGroup.addView(focusRow)
        root.addView(policyGroup)

        dialog.setContentView(root)
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            dialog.window?.attributes?.blurBehindRadius = 24
        }
        dialog.show()
    }

    private fun resolveWorkingModeStatus(): Pair<String, Boolean> {
        val m = HailData.workingMode
        return when {
            m.startsWith(HailData.SHIZUKU) -> {
                val ok = runCatching { !Shizuku.isPreV11() && Shizuku.pingBinder() }.getOrDefault(false)
                val sub = when (m) { HailData.MODE_SHIZUKU_HIDE -> "隐藏"; HailData.MODE_SHIZUKU_SUSPEND -> "暂停"; else -> "停用" }
                "Shizuku · $sub" to ok
            }
            m.startsWith(HailData.SU) -> "Root · 超级用户" to HShell.checkSU
            m.startsWith(HailData.DHIZUKU) -> "Dhizuku · 设备管理" to runCatching { Dhizuku.isPermissionGranted() }.getOrDefault(false)
            m.startsWith(HailData.OWNER) -> "设备所有者" to HPolicy.isDeviceOwnerActive
            else -> "未配置工作模式" to false
        }
    }
}
