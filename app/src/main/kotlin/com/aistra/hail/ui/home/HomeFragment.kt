package com.aistra.hail.ui.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import com.aistra.hail.app.AppInfo
import com.aistra.hail.app.HailData
import com.aistra.hail.app.ThemeCustomizer
import com.aistra.hail.app.HailData
import com.aistra.hail.app.HailData.tags
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Collections
import com.aistra.hail.databinding.FragmentHomeBinding
import com.aistra.hail.extensions.applyDefaultInsetter
import com.aistra.hail.extensions.isLandscape
import com.aistra.hail.extensions.isRtl
import com.aistra.hail.extensions.paddingRelative
import com.aistra.hail.ui.main.MainFragment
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
        if (tags.size == 1) binding.tabs.isVisible = false
        binding.pager.adapter = HomeAdapter(this)
        binding.tabs.isTabIndicatorFullWidth = false
        requireActivity().findViewById<android.view.View>(com.aistra.hail.R.id.toolbar)?.setOnLongClickListener { ThemeCustomizer.showThemeDialog(requireActivity()); true }
        TabLayoutMediator(binding.tabs, binding.pager) { tab, position ->
            tab.text = tags[position].first
            tab.view.setOnLongClickListener {
                val idx = tab.position
                val items = arrayOf("向左移动分组", "向右移动分组")
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(tags[idx].first)
                    .setItems(items) { _, which ->
                        val target = if (which == 0) idx - 1 else idx + 1
                        if (target in tags.indices) {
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

    override fun onDestroyView() {
        multiselect = false
        selectedList.clear()
        super.onDestroyView()
        _binding = null
    }
}