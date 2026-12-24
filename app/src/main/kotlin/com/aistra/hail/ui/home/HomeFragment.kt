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
import com.aistra.hail.app.ThemeCustomizer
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
        fun syncTabs() {
            binding.tabs.isVisible = tags.isNotEmpty()
            binding.tabs.tabMode = if (tags.size in 2..3) com.google.android.material.tabs.TabLayout.MODE_FIXED else com.google.android.material.tabs.TabLayout.MODE_SCROLLABLE
        }; syncTabs()
        binding.pager.adapter = HomeAdapter(this)
        binding.pager.registerOnPageChangeCallback(object : androidx.viewpager2.widget.ViewPager2.OnPageChangeCallback() {
            override fun onPageScrolled(pos: Int, offset: Float, offsetPx: Int) {
                for (i in 0 until binding.tabs.tabCount) {
                    val scale = when (i) { pos -> 1.08f - 0.08f * offset; pos + 1 -> 1.0f + 0.08f * offset; else -> 1.0f }
                    binding.tabs.getTabAt(i)?.view?.apply { scaleX = scale; scaleY = scale }
                }
            }
        })
        requireActivity().findViewById<View>(R.id.toolbar)?.setOnLongClickListener { v ->
            v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            ThemeCustomizer.showThemeDialog(requireActivity())
            true
        }
        binding.btnManageTags.setOnClickListener {
            val hiddenEntries = HailData.getHiddenTagEntries()
            val sheetItems = mutableListOf<Pair<String, () -> Unit>>(
                "新建分组" to { showAddTagDialog() }
            )
            if (hiddenEntries.isNotEmpty()) {
                sheetItems.add("恢复隐藏标签 (${hiddenEntries.size})" to {
                    val labels = hiddenEntries.map { it.third }.toTypedArray()
                    val checked = BooleanArray(hiddenEntries.size) { true }
                    MaterialAlertDialogBuilder(requireContext())
                        .setTitle("选择要恢复的标签")
                        .setMultiChoiceItems(labels, checked) { _, idx, isChecked -> checked[idx] = isChecked }
                        .setPositiveButton(android.R.string.ok) { _, _ ->
                            val pickedKeys = hiddenEntries.filterIndexed { idx, _ -> checked[idx] }.map { it.first }.toSet()
                            val firstId = hiddenEntries.firstOrNull { it.first in pickedKeys }?.second
                            if (pickedKeys.isNotEmpty()) {
                                HailData.restoreHiddenTags(pickedKeys)
                                binding.pager.adapter?.notifyDataSetChanged()
                                syncTabs(); binding.tabs.post {
                                    for (i in 0 until binding.tabs.tabCount) binding.tabs.getTabAt(i)?.text = tags.getOrNull(i)?.first
                                    val idx = tags.indexOfFirst { it.second == firstId }
                                    if (idx >= 0) binding.tabs.getTabAt(idx)?.select()
                                }
                            }
                        }.setNegativeButton(android.R.string.cancel, null).show()
                })
            }
            val scenes = com.aistra.hail.app.SceneManager.getScenes(requireContext())
            val activeScene = com.aistra.hail.app.SceneManager.getActiveScene(requireContext())
            sheetItems.add(
                (if (scenes.isEmpty()) "保存当前运行状态为场景" else "场景模式快照 (${scenes.size}个)") to {
                    val sceneActions = mutableListOf<Pair<String, () -> Unit>>(
                        "保存当前运行状态为新场景" to {
                            val inputBinding = DialogInputBinding.inflate(layoutInflater)
                            inputBinding.inputLayout.setHint("场景名称（如：通勤出门 / 夜间休眠）")
                            MaterialAlertDialogBuilder(requireContext())
                                .setTitle("保存场景快照")
                                .setView(inputBinding.root)
                                .setPositiveButton(android.R.string.ok) { _, _ ->
                                    val name = inputBinding.editText.text?.toString()?.trim().orEmpty()
                                    if (name.isNotEmpty()) {
                                        com.aistra.hail.app.SceneManager.saveCurrentAsScene(name, requireContext())
                                        com.aistra.hail.utils.HUI.showToast("已保存场景「$name」")
                                    }
                                }.setNegativeButton(android.R.string.cancel, null).show()
                        }
                    )
                    scenes.forEach { (sName, sPkgs) ->
                        val mark = if (sName == activeScene) " ✓" else ""
                        sceneActions.add("切换：$sName (${sPkgs.size}个保持运行)$mark" to {
                            com.aistra.hail.app.SceneManager.applyScene(sName, requireContext())
                            binding.pager.adapter?.notifyDataSetChanged()
                            com.aistra.hail.utils.HUI.showToast("已切换至场景「$sName」")
                        })
                    }
                    if (scenes.isNotEmpty()) {
                        val isTileBound = HailData.tileAction == com.aistra.hail.app.SceneManager.TILE_ACTION_SCENE
                        sceneActions.add((if (isTileBound) "快捷磁贴：已绑定轮换场景 ✓" else "将系统快捷磁贴设为轮换场景") to {
                            HailData.tileAction = com.aistra.hail.app.SceneManager.TILE_ACTION_SCENE
                            com.aistra.hail.utils.HUI.showToast("系统下拉磁贴已绑定为轮换场景")
                        })
                        sceneActions.add("删除场景" to {
                            val names = scenes.map { it.first }.toTypedArray()
                            MaterialAlertDialogBuilder(requireContext())
                                .setTitle("选择要删除的场景")
                                .setItems(names) { _, idx ->
                                    com.aistra.hail.app.SceneManager.deleteScene(names[idx], requireContext())
                                    com.aistra.hail.utils.HUI.showToast("已删除「${names[idx]}」")
                                }.setNegativeButton(android.R.string.cancel, null).show()
                        })
                    }
                    com.aistra.hail.utils.ActionSheet.showList(requireContext(), "场景模式（零常驻自动切换）", sceneActions)
                }
            )
            sheetItems.add("导出配置快照 (Hail_Backup.json)" to {
                com.aistra.hail.app.BackupManager.exportToDownloads(requireContext()).fold(
                    onSuccess = { path -> com.aistra.hail.utils.HUI.showToast("已导出至 $path") },
                    onFailure = { e -> com.aistra.hail.utils.HUI.showToast("导出失败: ${e.message}") }
                )
            })
            sheetItems.add("从备份恢复配置 (Hail_Backup.json)" to {
                com.aistra.hail.app.BackupManager.restoreFromDownloads(requireContext()).fold(
                    onSuccess = { count ->
                        binding.pager.adapter?.notifyDataSetChanged()
                        syncTabs(); binding.tabs.post {
                            for (i in 0 until binding.tabs.tabCount) binding.tabs.getTabAt(i)?.text = tags.getOrNull(i)?.first
                        }
                        com.aistra.hail.utils.HUI.showToast("已恢复 ${tags.size} 个分组及 $count 个应用")
                    },
                    onFailure = { e -> com.aistra.hail.utils.HUI.showToast("恢复失败: ${e.message}") }
                )
            })
            com.aistra.hail.utils.ActionSheet.showList(requireContext(), "分组与配置管理", sheetItems)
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
                            binding.pager.adapter?.notifyDataSetChanged()
                            com.google.android.material.snackbar.Snackbar.make(
                                binding.pager,
                                "已将 ${pkgs.size} 个应用移至: ${t.first}",
                                com.google.android.material.snackbar.Snackbar.LENGTH_LONG
                            ).setAction("撤销") {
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
                                binding.pager.adapter?.notifyDataSetChanged()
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
                if (isBuiltIn) actions.add("修改名称" to { showRenameDefaultTagDialog(idx) })
                else actions.add("编辑标签" to { binding.tabs.getTabAt(idx)?.select(); binding.tabs.post { (childFragmentManager.fragments.firstOrNull { it.isVisible } as? PagerFragment)?.showTagDialog() } })
                if (tags.size > 1) actions.add("隐藏标签" to { val r = tags[idx]; HailData.hideTag(r); binding.pager.adapter?.notifyDataSetChanged(); com.aistra.hail.utils.HUI.showToast("已隐藏「${r.first}」") })
                com.aistra.hail.utils.ActionSheet.showList(requireContext(), title, actions)
                true
            }
        }.attach()
        binding.tabs.applyDefaultInsetter { paddingRelative(isRtl, start = !activity.isLandscape, end = true) }
        return binding.root
    }

    private fun showRenameDefaultTagDialog(idx: Int) {
        val b = DialogInputBinding.inflate(layoutInflater)
        b.inputLayout.setHint(R.string.tag); b.editText.setText(HailData.defaultTagName)
        MaterialAlertDialogBuilder(requireContext()).setTitle("修改默认标签名称").setView(b.root).setPositiveButton(android.R.string.ok) { _, _ ->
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
                val tagId = tagName.hashCode()
                if (tagName.isNotEmpty() && tags.none { it.first == tagName || it.second == tagId }) {
                    tags.add(tagName to tagId)
                    binding.pager.adapter?.notifyItemInserted(tags.size - 1)
                    if (binding.tabs.tabCount > 1) binding.tabs.isVisible = true
                    HailData.saveTags()
                    binding.tabs.getTabAt(tags.size - 1)?.select()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    override fun onDestroyView() {
        activity?.findViewById<View>(R.id.toolbar)?.setOnLongClickListener(null)
        multiselect = false
        selectedList.clear()
        super.onDestroyView()
        _binding = null
    }
}
