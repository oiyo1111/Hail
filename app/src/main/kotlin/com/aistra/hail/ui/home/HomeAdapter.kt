package com.aistra.hail.ui.home

import android.os.Bundle
import androidx.fragment.app.Fragment
import androidx.viewpager2.adapter.FragmentStateAdapter
import com.aistra.hail.app.HailData.tags

class HomeAdapter(fragment: HomeFragment) : FragmentStateAdapter(fragment) {
    override fun getItemCount(): Int = tags.size

    override fun getItemId(position: Int): Long =
        tags.getOrNull(position)?.second?.toLong() ?: super.getItemId(position)

    override fun containsItem(itemId: Long): Boolean =
        tags.any { it.second.toLong() == itemId }

    override fun createFragment(position: Int): Fragment = PagerFragment().apply {
        arguments = Bundle().apply { putInt("tagId", tags.getOrNull(position)?.second ?: 0) }
    }
}
