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
import java.util.Collections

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
        binding.tabs.isVisible = true
        binding.pager.adapter = HomeAdapter(this)
        binding.tabs.isTabIndicatorFullWidth = false
        requireActivity().findViewById<View>(R.id.toolbar)?.setOnLongClickListener {
            ThemeCustomizer.showThemeDialog(requireActivity())
            true
        }
        binding.btnManageTags.setOnClickListener {
            val hidden = HailData.sp.getStringSet("hidden_tags", emptySet())?.mapNotNull { it.toIntOrNull() }?.filter { it in HailData.builtInTagNames } ?: emptyList()
            if (hidden.isEmpty()) showAddTagDialog()
            else MaterialAlertDialogBuilder(requireContext()).setTitle("分组管理").setItems(arrayOf("新建分组", "恢复隐藏标签 (${hidden.size})")) { _, w ->
                if (w == 0) showAddTagDialog() else {
                    val labels = hidden.map { HailData.builtInTagNames[it] ?: it.toString() }.toTypedArray()
                    val checked = BooleanArray(hidden.size) { true }
                    MaterialAlertDialogBuilder(requireContext())
                        .setTitle("选择要恢复的标签")
                        .setMultiChoiceItems(labels, checked) { _, idx, isChecked -> checked[idx] = isChecked }
                        .setPositiveButton(android.R.string.ok) { _, _ ->
                            val picked = hidden.filterIndexed { idx, _ -> checked[idx] }.toSet()
                            if (picked.isNotEmpty()) {
                                HailData.restoreBuiltInTags(picked)
                                binding.pager.adapter?.notifyDataSetChanged()
                                binding.tabs.post {
                                    for (i in 0 until binding.tabs.tabCount) {
                                        binding.tabs.getTabAt(i)?.text = tags.getOrNull(i)?.first
                                    }
                                    val targetIdx = tags.indexOfFirst { it.second in picked }
                                    if (targetIdx >= 0) binding.tabs.getTabAt(targetIdx)?.select()
                                }
                            }
                        }
                        .setNegativeButton(android.R.string.cancel, null)
                        .show()
                }
            }.show()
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
                        if (!raw.isNullOrEmpty() && t != null && t.second != HailData.TAG_USER && t.second != HailData.TAG_SYSTEM) {
                            val pkgs = raw.split(",").filter { it.isNotEmpty() }
                            val snapshots = pkgs.map { pkg ->
                                val existing = HailData.checkedList.find { it.packageName == pkg }
                                Triple(pkg, existing == null, existing?.tagIdList?.toList() ?: emptyList())
                            }
                            pkgs.forEach { pkg ->
                                val info = HailData.checkedList.find { it.packageName == pkg } ?: AppInfo(pkg).also { HailData.checkedList.add(it) }
                                if (t.second !in info.tagIdList) info.tagIdList.add(t.second)
                            }
                            HailData.saveApps()
                            binding.pager.adapter?.notifyDataSetChanged()
                            com.google.android.material.snackbar.Snackbar.make(
                                binding.pager,
                                "已将 ${pkgs.size} 个应用加入: ${t.first}",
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
            val readyRun = Runnable { ready = true; tab.view.parent?.requestDisallowInterceptTouchEvent(true); tab.view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK) }
            tab.view.setOnTouchListener { v, ev ->
                when (ev.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> { downX = ev.x; downY = ev.y; ready = false; started = false; v.removeCallbacks(readyRun); v.postDelayed(readyRun, 160L) }
                    android.view.MotionEvent.ACTION_MOVE -> if (ready && !started && (kotlin.math.abs(ev.x - downX) > slop * 0.6f || kotlin.math.abs(ev.y - downY) > slop * 0.6f)) {
                        started = true; val idx = tab.position
                        v.startDragAndDrop(android.content.ClipData.newPlainText("tag_move", "TAG_MOVE:$idx"), android.view.View.DragShadowBuilder(v), idx, 0)
                        return@setOnTouchListener true
                    }
                    android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> { v.removeCallbacks(readyRun); ready = false }
                }; false
            }
            tab.view.setOnLongClickListener {
                if (started) return@setOnLongClickListener true
                val idx = tab.position
                val tid = tags[idx].second
                val isBuiltIn = tid <= 0
                val allInGroup = if (isBuiltIn) emptyList() else HailData.checkedList.filter { tid in it.tagIdList }
                val toFreeze = allInGroup.filter { !it.whitelisted && !com.aistra.hail.app.AppManager.isAppFrozen(it.packageName) }
                val toUnfreeze = allInGroup.filter { com.aistra.hail.app.AppManager.isAppFrozen(it.packageName) }
                val title = if (isBuiltIn) tags[idx].first else "${tags[idx].first}（${toUnfreeze.size}/${allInGroup.size} 已冻）"
                val actions = mutableListOf<Pair<String, () -> Unit>>()
                if (!isBuiltIn && toFreeze.isNotEmpty()) {
                    actions.add("冻结本组 (${toFreeze.size})" to {
                        com.aistra.hail.app.AppManager.setListFrozen(true, *toFreeze.toTypedArray())
                        binding.pager.adapter?.notifyDataSetChanged()
                    })
                }
                if (!isBuiltIn && toUnfreeze.isNotEmpty()) {
                    actions.add("解冻本组 (${toUnfreeze.size})" to {
                        com.aistra.hail.app.AppManager.setListFrozen(false, *toUnfreeze.toTypedArray())
                        binding.pager.adapter?.notifyDataSetChanged()
                    })
                }
                if (idx > 0) {
                    actions.add("左移一位" to {
                        Collections.swap(tags, idx, idx - 1)
                        HailData.saveTags()
                        binding.pager.adapter?.notifyDataSetChanged()
                        binding.tabs.getTabAt(idx - 1)?.select()
                    })
                }
                if (idx < tags.lastIndex) {
                    actions.add("右移一位" to {
                        Collections.swap(tags, idx, idx + 1)
                        HailData.saveTags()
                        binding.pager.adapter?.notifyDataSetChanged()
                        binding.tabs.getTabAt(idx + 1)?.select()
                    })
                }
                if (isBuiltIn && tags.size > 1) {
                    actions.add("隐藏标签" to {
                        val removed = tags.removeAt(idx)
                        val hidden = HailData.sp.getStringSet("hidden_tags", emptySet())?.toMutableSet() ?: mutableSetOf()
                        hidden.add(removed.second.toString())
                        HailData.sp.edit().putStringSet("hidden_tags", hidden).apply()
                        HailData.saveTags()
                        binding.pager.adapter?.notifyDataSetChanged()
                    })
                } else if (!isBuiltIn) {
                    actions.add("编辑标签" to {
                        binding.tabs.getTabAt(idx)?.select()
                        binding.tabs.post { (childFragmentManager.fragments.firstOrNull { it.isVisible } as? PagerFragment)?.showTagDialog() }
                    })
                }
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(title)
                    .setItems(actions.map { it.first }.toTypedArray()) { _, which ->
                        actions[which].second.invoke()
                    }.show()
                true
            }
        }.attach()
        binding.tabs.applyDefaultInsetter { paddingRelative(isRtl, start = !activity.isLandscape, end = true) }
        return binding.root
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
        multiselect = false
        selectedList.clear()
        super.onDestroyView()
        _binding = null
    }
}
