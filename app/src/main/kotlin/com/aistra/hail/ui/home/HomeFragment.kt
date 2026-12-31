package com.aistra.hail.ui.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import com.aistra.hail.R
import com.aistra.hail.app.AppInfo
import com.aistra.hail.app.HailData
import com.aistra.hail.app.HailData.tags
import com.aistra.hail.databinding.DialogInputBinding
import com.aistra.hail.databinding.FragmentHomeBinding
import com.aistra.hail.extensions.applyDefaultInsetter
import com.aistra.hail.extensions.isLandscape
import com.aistra.hail.extensions.isRtl
import com.aistra.hail.extensions.paddingRelative
import com.aistra.hail.ui.main.MainFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayoutMediator

class HomeFragment : MainFragment() {
    var multiselect: Boolean = false
    val selectedList: MutableList<AppInfo> = mutableListOf()
    private var _binding: FragmentHomeBinding? = null
    val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        HailData.ensureBuiltInTags()
        applyTabCapsuleTheme()
        fun syncTabs() {
            binding.tabs.isVisible = tags.isNotEmpty()
            binding.tabs.tabMode = if (tags.size in 2..3) com.google.android.material.tabs.TabLayout.MODE_FIXED else com.google.android.material.tabs.TabLayout.MODE_SCROLLABLE
        }; syncTabs()
        binding.pager.adapter = HomeAdapter(this)
        binding.pager.offscreenPageLimit = 2
        binding.btnManageTags.setOnClickListener {
            val hiddenEntries = HailData.getHiddenTagEntries()
            val items = mutableListOf<Pair<String, () -> Unit>>(
                "新建分组" to { showAddTagDialog() },
                "分组整理与排序" to { (activity as? com.aistra.hail.ui.main.MainActivity)?.let { com.aistra.hail.utils.OrganizeSheet.show(it) } }
            )
            if (hiddenEntries.isNotEmpty()) items.add("恢复隐藏分组 (${hiddenEntries.size})" to { showRestoreHiddenTagsDialog() })
            com.aistra.hail.utils.ActionSheet.showList(requireContext(), "分组管理", items)
        }
        TabLayoutMediator(binding.tabs, binding.pager) { tab, position ->
            tab.text = tags[position].first
            tab.view.setOnDragListener { v, e ->
                when (e.action) {
                    android.view.DragEvent.ACTION_DRAG_ENTERED -> {
                        val rawEnter = e.clipData?.getItemAt(0)?.text?.toString()
                        val fromEnter = (e.localState as? Int) ?: rawEnter?.removePrefix("TAG_MOVE:")?.toIntOrNull() ?: -1
                        val isTagEnter = rawEnter?.startsWith("TAG_MOVE:") == true || e.localState is Int
                        if (isTagEnter && fromEnter in tags.indices && tab.position != fromEnter) {
                            val indicator = android.graphics.drawable.GradientDrawable().apply {
                                setColor(com.google.android.material.color.MaterialColors.getColor(v, androidx.appcompat.R.attr.colorPrimary))
                                cornerRadius = 4f
                            }
                            val w = (3 * v.resources.displayMetrics.density).toInt()
                            val h = (v.height * 0.55f).toInt().coerceAtLeast(16)
                            val top = (v.height - h) / 2
                            val left = if (fromEnter < tab.position) v.width - w else 0
                            indicator.setBounds(left, top, left + w, top + h)
                            v.overlay.clear()
                            v.overlay.add(indicator)
                            v.alpha = 0.75f
                        } else {
                            v.alpha = 0.45f; v.scaleX = 1.08f; v.scaleY = 1.08f
                        }
                        v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    }
                    android.view.DragEvent.ACTION_DRAG_EXITED, android.view.DragEvent.ACTION_DRAG_ENDED -> {
                        v.overlay.clear()
                        v.alpha = 1.0f; v.scaleX = 1.0f; v.scaleY = 1.0f
                    }
                    android.view.DragEvent.ACTION_DROP -> {
                        v.overlay.clear(); v.alpha = 1.0f; v.scaleX = 1.0f; v.scaleY = 1.0f
                        val raw = e.clipData?.getItemAt(0)?.text?.toString()
                        val fromIdx = (e.localState as? Int) ?: raw?.removePrefix("TAG_MOVE:")?.toIntOrNull() ?: -1
                        if (raw?.startsWith("TAG_MOVE:") == true || e.localState is Int) {
                            val toIdx = tab.position
                            if (fromIdx in tags.indices && toIdx in tags.indices && fromIdx != toIdx) {
                                tags.add(toIdx, tags.removeAt(fromIdx))
                                HailData.saveTags()
                                binding.pager.adapter?.notifyDataSetChanged()
                                binding.tabs.post { binding.tabs.getTabAt(toIdx)?.select() }
                            }
                            return@setOnDragListener true
                        }
                        val t = tags.getOrNull(tab.position)
                        if (!raw.isNullOrEmpty() && t != null) {
                            val pkgs = raw.split(",").filter { it.isNotEmpty() }
                            val snapshots = pkgs.map { pkg ->
                                val existing = HailData.checkedList.find { it.packageName == pkg }
                                Triple(pkg, existing == null, existing?.tagIdList?.toList() ?: emptyList())
                            }
                            val fromId = tags.getOrNull(binding.tabs.selectedTabPosition)?.second
                            if (fromId == t.second) return@setOnDragListener true
                            pkgs.forEach { pkg ->
                                val info = HailData.checkedList.find { it.packageName == pkg } ?: AppInfo(pkg).also { HailData.checkedList.add(it) }
                                if (fromId != null) info.tagIdList.remove(fromId)
                                if (t.second !in info.tagIdList) info.tagIdList.add(t.second)
                            }
                            HailData.saveApps()
                            if (multiselect) { multiselect = false; selectedList.clear(); PagerAdapter.isMultiSelectMode = false }
                            for (idx in tags.indices) {
                                (childFragmentManager.findFragmentByTag("f$idx") as? PagerFragment)?.let {
                                    it.updateCurrentList(); if (idx == binding.pager.currentItem) it.updateBarTitle()
                                }
                            }
                            com.google.android.material.snackbar.Snackbar.make(binding.pager, "已将 ${pkgs.size} 个应用移至: ${t.first}", com.google.android.material.snackbar.Snackbar.LENGTH_LONG).apply { activity?.findViewById<View>(R.id.floating_dock)?.let { anchorView = it }; view.translationY = -14f * resources.displayMetrics.density }.setAction("撤销") {
                                snapshots.forEach { (pkg, wasNew, oldTags) ->
                                    if (wasNew) {
                                        HailData.removeCheckedApp(pkg, false)
                                    } else {
                                        HailData.checkedList.find { it.packageName == pkg }?.let { info ->
                                            info.tagIdList.clear()
                                            info.tagIdList.addAll(oldTags)
                                        }
                                    }
                                }
                                HailData.saveApps()
                                for (idx in tags.indices) { (childFragmentManager.findFragmentByTag("f$idx") as? PagerFragment)?.updateCurrentList() }
                            }.show()
                        }
                    }
                }; true
            }
            var downX = 0f; var downY = 0f; var ready = false; var started = false
            val slop = android.view.ViewConfiguration.get(requireContext()).scaledTouchSlop
            val readyRun = Runnable { ready = true; tab.view.parent?.requestDisallowInterceptTouchEvent(true); tab.view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS) }
            tab.view.setOnTouchListener { v, ev ->
                when (ev.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> { downX = ev.x; downY = ev.y; ready = false; started = false; v.parent?.requestDisallowInterceptTouchEvent(true); v.removeCallbacks(readyRun); v.postDelayed(readyRun, 180L) }
                    android.view.MotionEvent.ACTION_MOVE -> {
                        val dx = kotlin.math.abs(ev.x - downX); val dy = kotlin.math.abs(ev.y - downY)
                        if (!ready && (dx > slop || dy > slop)) { v.removeCallbacks(readyRun); v.parent?.requestDisallowInterceptTouchEvent(false) }
                        else if (ready && !started && (dx > slop * 0.35f || dy > slop * 0.35f)) { started = true; val idx = tab.position; v.startDragAndDrop(android.content.ClipData.newPlainText("tag_move", "TAG_MOVE:$idx"), android.view.View.DragShadowBuilder(v), idx, 0); return@setOnTouchListener true }
                    }
                    android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> { v.removeCallbacks(readyRun); v.parent?.requestDisallowInterceptTouchEvent(false); ready = false }
                }; false
            }
            tab.view.setOnLongClickListener {
                if (started) return@setOnLongClickListener true
                val idx = tab.position; val tid = tags[idx].second; val isBuiltIn = tid == HailData.TAG_DEFAULT
                val allInGroup = if (isBuiltIn) emptyList() else HailData.checkedList.filter { tid in it.tagIdList }
                val toFreeze = allInGroup.filter { !it.whitelisted && !com.aistra.hail.app.AppManager.isAppFrozen(it.packageName) }
                val toUnfreeze = allInGroup.filter { com.aistra.hail.app.AppManager.isAppFrozen(it.packageName) }
                val title = if (isBuiltIn) tags[idx].first else "${tags[idx].first}（${toUnfreeze.size}/${allInGroup.size} 已冻）"
                val actions = mutableListOf<Pair<String, () -> Unit>>()
                if (!isBuiltIn && toFreeze.isNotEmpty()) actions.add("冻结本组 (${toFreeze.size})" to { com.aistra.hail.app.AppManager.setListFrozen(true, *toFreeze.toTypedArray()); binding.pager.adapter?.notifyDataSetChanged() })
                if (!isBuiltIn && toUnfreeze.isNotEmpty()) actions.add("解冻本组 (${toUnfreeze.size})" to { com.aistra.hail.app.AppManager.setListFrozen(false, *toUnfreeze.toTypedArray()); binding.pager.adapter?.notifyDataSetChanged() })
                if (!isBuiltIn && allInGroup.isNotEmpty()) actions.add("归入默认 (${allInGroup.size})" to {
                    val backup = allInGroup.map { it.packageName to it.tagIdList.toList() }
                    allInGroup.forEach { it.tagIdList.clear(); it.tagIdList.add(HailData.TAG_DEFAULT) }
                    HailData.saveApps(); binding.pager.adapter?.notifyDataSetChanged()
                    com.google.android.material.snackbar.Snackbar.make(binding.pager, "已将 ${allInGroup.size} 个应用归入默认", com.google.android.material.snackbar.Snackbar.LENGTH_LONG).apply { activity?.findViewById<View>(R.id.floating_dock)?.let { anchorView = it }; view.translationY = -14f * resources.displayMetrics.density }
                        .setAction(R.string.action_undo) {
                            backup.forEach { (pkg, oldIds) -> HailData.checkedList.find { it.packageName == pkg }?.let { it.tagIdList.clear(); it.tagIdList.addAll(oldIds) } }
                            HailData.saveApps(); binding.pager.adapter?.notifyDataSetChanged()
                        }.show()
                })
                if (isBuiltIn) actions.add("修改名称" to { showRenameDefaultTagDialog(idx) })
                else actions.add("编辑分组" to { showEditCustomTagDialog(idx) })
                if (tags.size > 1) actions.add("隐藏分组" to { val r = tags[idx]; HailData.hideTag(r); syncTabs(); binding.pager.adapter?.notifyDataSetChanged(); com.aistra.hail.utils.HUI.showToast("已隐藏「${r.first}」") })
                val hiddenCnt = HailData.getHiddenTagEntries().size
                if (hiddenCnt > 0) actions.add("恢复隐藏分组 ($hiddenCnt)" to { showRestoreHiddenTagsDialog() })
                com.aistra.hail.utils.ActionSheet.showList(requireContext(), title, actions)
                true
            }
        }.attach()
        binding.tabs.applyDefaultInsetter { paddingRelative(isRtl, start = !activity.isLandscape, end = true) }
        com.aistra.hail.app.ThemeCustomizer.syncChromeForActivity(requireActivity())
        binding.pager.registerOnPageChangeCallback(object : androidx.viewpager2.widget.ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                if (multiselect) { multiselect = false; selectedList.clear(); PagerAdapter.isMultiSelectMode = false }
                activity?.let {
                    com.aistra.hail.app.ThemeCustomizer.syncChromeForActivity(it)
                    (it as? com.aistra.hail.ui.main.MainActivity)?.onHomePageChanged()
                    (childFragmentManager.findFragmentByTag("f$position") as? PagerFragment)?.updateBarTitle()
                }
            }
        })
        if (!HailData.gestureHintShown && HailData.checkedList.isNotEmpty()) {
            val ctx = requireContext()
            val d = resources.displayMetrics.density
            val surf = com.aistra.hail.app.ThemeCustomizer.getElevatedSurfaceColor(ctx)
            val onSurf = com.google.android.material.color.MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorOnSurface, android.graphics.Color.WHITE)
            val pri = com.google.android.material.color.MaterialColors.getColor(ctx, androidx.appcompat.R.attr.colorPrimary, android.graphics.Color.CYAN)
            val tipCard = android.widget.LinearLayout(ctx).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding((14 * d).toInt(), (10 * d).toInt(), (14 * d).toInt(), (10 * d).toInt())
                elevation = 2f * d
                alpha = 0f
                translationY = 12f * d
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(surf)
                    cornerRadius = 20 * d
                    setStroke((1 * d).toInt().coerceAtLeast(1), androidx.core.graphics.ColorUtils.setAlphaComponent(onSurf, 38))
                }
                addView(android.widget.TextView(ctx).apply {
                    text = "长按雪花冻结本组 · 拖动图标至顶部分组归类"
                    textSize = 12.5f
                    setTextColor(onSurf)
                    layoutParams = android.widget.LinearLayout.LayoutParams(0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                addView(android.widget.TextView(ctx).apply {
                    text = "知道了"
                    textSize = 12.5f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setTextColor(pri)
                    setPadding((10 * d).toInt(), (4 * d).toInt(), (2 * d).toInt(), (4 * d).toInt())
                })
            }
            val lp = android.widget.FrameLayout.LayoutParams(android.widget.FrameLayout.LayoutParams.MATCH_PARENT, android.widget.FrameLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = android.view.Gravity.BOTTOM
                setMargins((16 * d).toInt(), 0, (16 * d).toInt(), (88 * d).toInt())
            }
            binding.root.addView(tipCard, lp)
            fun dismissTip() {
                if (tipCard.parent == null) return
                HailData.gestureHintShown = true
                tipCard.animate().alpha(0f).translationY(10f * d).setDuration(200L).withEndAction { (tipCard.parent as? ViewGroup)?.removeView(tipCard) }.start()
            }
            tipCard.setOnClickListener { dismissTip() }
            tipCard.postDelayed({
                if (_binding != null && tipCard.parent != null) {
                    tipCard.animate().alpha(1f).translationY(0f).setDuration(260L).setInterpolator(androidx.interpolator.view.animation.FastOutSlowInInterpolator()).start()
                    tipCard.postDelayed({ dismissTip() }, 7000L)
                }
            }, 700L)
        }
        return binding.root
    }

    private fun showEditCustomTagDialog(idx: Int) {
        val current = tags.getOrNull(idx) ?: return
        val tid = current.second
        if (tid == HailData.TAG_DEFAULT) {
            showRenameDefaultTagDialog(idx)
            return
        }
        val b = DialogInputBinding.inflate(layoutInflater)
        b.inputLayout.setHint(R.string.tag)
        b.editText.setText(current.first)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.action_tag_set)
            .setView(b.root)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val n = b.editText.text.toString().trim()
                val realIdx = tags.indexOfFirst { it.second == tid }
                if (n.isNotEmpty() && realIdx != -1 && tags.none { it.second != tid && it.first == n }) {
                    tags[realIdx] = n to tid
                    HailData.saveTags()
                    binding.tabs.getTabAt(realIdx)?.text = n
                    binding.pager.adapter?.notifyItemChanged(realIdx)
                }
            }
            .setNeutralButton(R.string.action_tag_remove) { _, _ ->
                val realIdx = tags.indexOfFirst { it.second == tid }
                if (realIdx != -1 && tid != HailData.TAG_DEFAULT) {
                    val tName = tags[realIdx].first
                    val appCnt = HailData.checkedList.count { tid in it.tagIdList }
                    val msg = if (appCnt > 0) {
                        "删除后，组内 $appCnt 个应用将自动移入「${HailData.defaultTagName}」（仍保留纳管）。"
                    } else {
                        "删除后无法恢复；若仅需暂不显示，可选择「隐藏分组」。"
                    }
                    MaterialAlertDialogBuilder(requireContext())
                        .setTitle("移除「$tName」分组？")
                        .setMessage(msg)
                        .setPositiveButton("确认移除") { _, _ ->
                            val idxNow = tags.indexOfFirst { it.second == tid }
                            if (idxNow != -1) {
                                HailData.checkedList.forEach { info ->
                                    if (info.tagIdList.remove(tid) && info.tagIdList.isEmpty()) {
                                        info.tagIdList.add(HailData.TAG_DEFAULT)
                                    }
                                }
                                tags.removeAt(idxNow)
                                HailData.saveApps()
                                HailData.saveTags()
                                binding.tabs.isVisible = tags.isNotEmpty()
                                binding.tabs.tabMode = if (tags.size in 2..3) com.google.android.material.tabs.TabLayout.MODE_FIXED else com.google.android.material.tabs.TabLayout.MODE_SCROLLABLE
                                binding.pager.adapter?.notifyDataSetChanged()
                                binding.tabs.getTabAt(0)?.select()
                                com.aistra.hail.utils.HUI.showToast("已移除「$tName」分组")
                            }
                        }
                        .setNegativeButton(android.R.string.cancel, null)
                        .show()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    fun syncTabsAndPager(selectTagId: Int? = null) {
        if (_binding == null) return
        HailData.ensureBuiltInTags()
        val prevId = selectTagId ?: tags.getOrNull(binding.tabs.selectedTabPosition)?.second
        binding.tabs.isVisible = tags.isNotEmpty()
        binding.tabs.tabMode = if (tags.size in 2..3) com.google.android.material.tabs.TabLayout.MODE_FIXED else com.google.android.material.tabs.TabLayout.MODE_SCROLLABLE
        binding.pager.adapter?.notifyDataSetChanged()
        binding.tabs.post {
            if (_binding == null) return@post
            for (i in 0 until binding.tabs.tabCount) binding.tabs.getTabAt(i)?.text = tags.getOrNull(i)?.first
            val idx = prevId?.let { id -> tags.indexOfFirst { it.second == id } }?.takeIf { it >= 0 } ?: 0
            if (binding.tabs.selectedTabPosition != idx) binding.tabs.getTabAt(idx)?.select()
        }
    }


    private fun applyTabCapsuleTheme() {
        val ctx = requireContext()
        val d = resources.displayMetrics.density
        val isWp = com.aistra.hail.app.ThemeCustomizer.isWallpaperActive(ctx)
        val pri = com.google.android.material.color.MaterialColors.getColor(ctx, androidx.appcompat.R.attr.colorPrimary, android.graphics.Color.CYAN)
        val onSurf = com.google.android.material.color.MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorOnSurface, android.graphics.Color.WHITE)
        val onSurfVar = com.google.android.material.color.MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorOnSurfaceVariant, android.graphics.Color.GRAY)
        val pillBg = if (isWp) androidx.core.graphics.ColorUtils.setAlphaComponent(com.aistra.hail.app.ThemeCustomizer.getDockFrostedColor(ctx), 238)
        else androidx.core.graphics.ColorUtils.blendARGB(com.aistra.hail.app.ThemeCustomizer.getElevatedSurfaceColor(ctx), pri, 0.16f)
        val strokeCol = androidx.core.graphics.ColorUtils.setAlphaComponent(pri, if (isWp) 140 else 95)
        val insetH = (4 * d).toInt(); val insetV = (5 * d).toInt()
        val pill = android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = 18f * d
            setColor(pillBg)
            setStroke((1.1f * d).toInt().coerceAtLeast(1), strokeCol)
        }
        binding.tabs.setSelectedTabIndicator(android.graphics.drawable.InsetDrawable(pill, insetH, insetV, insetH, insetV))
        binding.tabs.setSelectedTabIndicatorColor(pillBg)
        binding.tabs.setTabTextColors(
            if (isWp) androidx.core.graphics.ColorUtils.setAlphaComponent(com.aistra.hail.app.DesignTokens.capsuleTextColor(ctx), 185) else onSurfVar,
            if (isWp) com.aistra.hail.app.DesignTokens.capsuleTextColor(ctx) else onSurf
        )
    }

    override fun onResume() {
        super.onResume()
        applyTabCapsuleTheme(); syncTabsAndPager()
    }

    private fun showRenameDefaultTagDialog(idx: Int) {
        val b = DialogInputBinding.inflate(layoutInflater)
        b.inputLayout.setHint(R.string.tag); b.editText.setText(HailData.defaultTagName)
        MaterialAlertDialogBuilder(requireContext()).setTitle("修改默认分组名称").setView(b.root).setPositiveButton(android.R.string.ok) { _, _ ->
            val n = b.editText.text.toString().trim()
            if (n.isNotEmpty() && tags.none { it.second != HailData.TAG_DEFAULT && it.first == n }) {
                HailData.defaultTagName = n; tags[idx] = n to HailData.TAG_DEFAULT; HailData.saveTags(); binding.tabs.getTabAt(idx)?.text = n
            }
        }.setNegativeButton(android.R.string.cancel, null).show()
    }

    private fun showAddTagDialog() {
        val dialogBinding = DialogInputBinding.inflate(layoutInflater)
        dialogBinding.inputLayout.setHint(R.string.tag)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.action_tag_add)
            .setView(dialogBinding.root)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val tagName = dialogBinding.editText.text.toString().trim()
                val tagId = HailData.nextCustomTagId()
                if (tagName.isNotEmpty() && tags.none { it.first == tagName }) {
                    tags.add(tagName to tagId)
                    binding.pager.adapter?.notifyItemInserted(tags.size - 1)
                    HailData.saveTags()
                    syncTabsAndPager(tagId)
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showRestoreHiddenTagsDialog() {
        val hiddenEntries = HailData.getHiddenTagEntries()
        if (hiddenEntries.isEmpty()) return
        val items = mutableListOf<Pair<String, () -> Unit>>()
        if (hiddenEntries.size > 1) {
            items.add("恢复全部隐藏分组 (${hiddenEntries.size})" to {
                HailData.restoreHiddenTags(hiddenEntries.map { it.first }.toSet())
                syncTabsAndPager()
                com.aistra.hail.utils.HUI.showToast("已恢复全部 ${hiddenEntries.size} 个分组")
            })
        }
        hiddenEntries.forEach { (key, _, name) ->
            items.add("恢复「$name」" to {
                HailData.restoreHiddenTags(setOf(key))
                syncTabsAndPager()
                com.aistra.hail.utils.HUI.showToast("已恢复「$name」分组")
            })
        }
        com.aistra.hail.utils.ActionSheet.showList(requireContext(), "恢复隐藏分组", items)
    }

    fun showQuickTabSwitcher() {
        val acts = tags.mapIndexed { i, p ->
            val c = HailData.checkedList.count { (p.second == HailData.TAG_DEFAULT || p.second in it.tagIdList) && !com.aistra.hail.app.AppManager.isAppFrozen(it.packageName) }
            "${if (binding.tabs.selectedTabPosition == i) "✓ " else ""}${p.first}（$c 运行中）" to { binding.tabs.getTabAt(i)?.select(); Unit }
        }.toMutableList()
        acts.add("+ 新建分组" to { showAddTagDialog() })
        val hiddenCnt = HailData.getHiddenTagEntries().size
        if (hiddenCnt > 0) acts.add("恢复隐藏分组 ($hiddenCnt)" to { showRestoreHiddenTagsDialog() })
        com.aistra.hail.utils.ActionSheet.showList(requireContext(), "切换与管理分组", acts)
    }
    override fun onDestroyView() {
        multiselect = false
        selectedList.clear()
        super.onDestroyView()
        _binding = null
    }
}
