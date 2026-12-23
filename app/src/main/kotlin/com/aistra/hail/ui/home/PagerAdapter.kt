package com.aistra.hail.ui.home

import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.aistra.hail.R
import com.aistra.hail.app.AppInfo
import com.aistra.hail.app.FrecencyManager
import com.aistra.hail.app.HailData
import com.aistra.hail.utils.AppIconCache
import com.aistra.hail.utils.HPackages.myUserId
import com.google.android.material.color.MaterialColors
import kotlinx.coroutines.Job

class PagerAdapter(
    private val selectedList: List<AppInfo>,
    private val flags: MutableMap<String, Int> = mutableMapOf()
) : ListAdapter<AppInfo, PagerAdapter.ViewHolder>(HomeDiff(selectedList, flags)) {
    lateinit var onItemClickListener: OnItemClickListener
    lateinit var onItemLongClickListener: OnItemLongClickListener
    var onToggleCollapse: (() -> Unit)? = null
    var showLowFreqBannerPkg: String? = null
    var lowFreqCollapsed: Boolean = false

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder = ViewHolder(
        LayoutInflater.from(parent.context).inflate(R.layout.item_home, parent, false)
    )

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val info = currentList[position]
        flags[info.packageName] = info.getFlag(selectedList)
                val iconView = holder.itemView.findViewById<ImageView>(R.id.app_icon)
        iconView?.apply {
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    outline.setOval(0, 0, view.width, view.height)
                }
            }
            clipToOutline = true
        }
        (holder.itemView as? com.google.android.material.card.MaterialCardView)?.apply {
            cardElevation = 0f
            strokeWidth = 0
            setCardBackgroundColor(android.graphics.Color.TRANSPARENT)
        }
        holder.itemView.run {
            setOnClickListener { onItemClickListener.onItemClick(info) }
            isLongClickable = false
            findViewById<ImageView>(R.id.app_icon).run {
                val frequent = FrecencyManager.isFrequent(info.packageName, info.pinned)
                alpha = when { info.packageName == showLowFreqBannerPkg -> 0.85f; !frequent -> 0.65f; else -> 1.0f }
                info.applicationInfo?.let {
                    holder.iconJob?.cancel()
                    holder.iconJob = AppIconCache.loadIconBitmapAsync(
                        context,
                        it,
                        myUserId,
                        this,
                        !FrecencyManager.isFrequent(info.packageName, info.pinned)
                    )
                } ?: run {
                    setImageDrawable(context.packageManager.defaultActivityIcon)
                    colorFilter = null
                }
            }
            val compact = HailData.compactIcon
            val dp = resources.displayMetrics.density
            (layoutParams as? ViewGroup.MarginLayoutParams)?.apply {
                val m = ((if (compact) 2 else 6) * dp).toInt()
                setMargins(m, m, m, m)
            }
            val p = ((if (compact) 6 else 12) * dp).toInt()
            setPadding(p, p, p, p)
            findViewById<TextView>(R.id.app_name).run {
                visibility = View.VISIBLE; textSize = if (compact) 10f else 12f; findViewById<ImageView>(R.id.app_icon)?.layoutParams?.apply { val s = ((if (compact) 36 else 48) * resources.displayMetrics.density).toInt(); width = s; height = s }
                text = buildString {
                    if (info.state == AppInfo.State.FROZEN) append("\u2744\uFE0F")
                    if (info.whitelisted) append("\uD83D\uDD12")
                    if (info.packageName == showLowFreqBannerPkg && lowFreqCollapsed) append("📂 展开低频 (${info.name})") else append(info.name)
                }
                isEnabled = !HailData.grayscaleIcon || info.state != AppInfo.State.FROZEN
                when {
                    info in selectedList -> setTextColor(
                        MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary)
                    )

                    info.state == AppInfo.State.NOT_FOUND -> setTextColor(
                        MaterialColors.getColor(this, androidx.appcompat.R.attr.colorError)
                    )

                    else -> setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium)
                }
                setTextSize(TypedValue.COMPLEX_UNIT_SP, HailData.homeFontSize)
            }
        }
    }

    override fun onViewRecycled(holder: ViewHolder) {
        holder.iconJob?.cancel()
        holder.iconJob = null
        super.onViewRecycled(holder)
    }

    fun onDestroy() {}

    private class HomeDiff(
        private val selectedList: List<AppInfo>, private val flags: Map<String, Int>
    ) : DiffUtil.ItemCallback<AppInfo>() {
        override fun areItemsTheSame(oldItem: AppInfo, newItem: AppInfo): Boolean = oldItem == newItem

        override fun areContentsTheSame(oldItem: AppInfo, newItem: AppInfo): Boolean =
            flags[oldItem.packageName] == newItem.getFlag(selectedList)
    }

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        var iconJob: Job? = null
    }

    interface OnItemClickListener {
        fun onItemClick(info: AppInfo)
    }

    interface OnItemLongClickListener {
        fun onItemLongClick(info: AppInfo): Boolean
    }
}

private fun AppInfo.getFlag(selectedList: List<AppInfo>) =
    (1 shl state.ordinal) or (this in selectedList).shl(3) or whitelisted.shl(4)

private fun Boolean.shl(bitCount: Int) = if (this) 1 shl bitCount else 0