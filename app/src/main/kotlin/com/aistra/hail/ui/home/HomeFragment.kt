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
            val hidden = HailData.sp.getStringSet("hidden_tags", emptySet())?.toMutableSet() ?: mutableSetOf()
            if (hidden.isEmpty()) showAddTagDialog()
            else MaterialAlertDialogBuilder(requireContext()).setTitle("分组管理").setItems(arrayOf("新建分组", "恢复隐藏的内置标签 (${hidden.size})")) { _, w ->
                if (w == 0) showAddTagDialog() else {
                    HailData.sp.edit().remove("hidden_tags").apply()
                    HailData.ensureBuiltInTags()
                    binding.pager.adapter?.notifyDataSetChanged()
                }
            }.show()
        }
        TabLayoutMediator(binding.tabs, binding.pager) { tab, position ->
            tab.text = tags[position].first
            tab.view.setOnDragListener { v, e ->
                when (e.action) {
                    android.view.DragEvent.ACTION_DRAG_ENTERED -> {
                        v.alpha = 0.45f; v.scaleX = 1.08f; v.scaleY = 1.08f
                        v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    }
                    android.view.DragEvent.ACTION_DRAG_EXITED, android.view.DragEvent.ACTION_DRAG_ENDED -> {
                        v.alpha = 1.0f; v.scaleX = 1.0f; v.scaleY = 1.0f
                    }
                    android.view.DragEvent.ACTION_DROP -> {
                        v.alpha = 1.0f; v.scaleX = 1.0f; v.scaleY = 1.0f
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
            val readyRun = Runnable { ready = true; tab.view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK) }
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
                val isBuiltIn = tags[idx].second < 0
                val items = if (isBuiltIn) arrayOf("向左移动分组", "向右移动分组", "隐藏此标签") else arrayOf("向左移动分组", "向右移动分组", "冻结本组应用", "解冻本组应用")
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(tags[idx].first)
                    .setItems(items) { _, which ->
                        val target = if (which == 0) idx - 1 else idx + 1
                        if (!isBuiltIn && (which == 2 || which == 3)) {
                            val tid = tags[idx].second
                            val groupApps = HailData.checkedList.filter { tid in it.tagIdList && (which == 3 || !it.whitelisted) }
                            com.aistra.hail.app.AppManager.setListFrozen(which == 2, *groupApps.toTypedArray())
                            binding.pager.adapter?.notifyDataSetChanged()
                        } else if (isBuiltIn && which == 2 && tags.size > 1) {
                            val removed = tags.removeAt(idx)
                            val hidden = HailData.sp.getStringSet("hidden_tags", emptySet())?.toMutableSet() ?: mutableSetOf()
                            hidden.add(removed.second.toString())
                            HailData.sp.edit().putStringSet("hidden_tags", hidden).apply()
                            HailData.saveTags()
                            binding.pager.adapter?.notifyDataSetChanged()
                        } else if (target in tags.indices) {
                            Collections.swap(tags, idx, target)
                            HailData.saveTags()
                            binding.pager.adapter?.notifyDataSetChanged()
                            binding.tabs.getTabAt(target)?.select()
                        }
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
