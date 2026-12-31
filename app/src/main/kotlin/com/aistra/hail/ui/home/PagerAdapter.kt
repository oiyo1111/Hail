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
    var frequentPkgs: Set<String> = emptySet()
    companion object { var isMultiSelectMode: Boolean = false }

    init {
        setHasStableIds(true)
    }

    override fun getItemId(position: Int): Long =
        getItem(position).packageName.hashCode().toLong()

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
        holder.itemView.run {
            com.aistra.hail.utils.HUI.bindPressScale(this, 0.94f)
            setOnClickListener { onItemClickListener.onItemClick(info) }
            isLongClickable = false
            findViewById<ImageView>(R.id.app_icon).run {
                val isFrozen = info.state == AppInfo.State.FROZEN
                val isFreqColor = info.packageName in frequentPkgs
                val useGray = HailData.grayscaleIcon && !isFreqColor
                alpha = when { info.packageName == showLowFreqBannerPkg -> 0.88f; !isFreqColor && info !in selectedList -> 0.68f; isFrozen && info !in selectedList -> 0.85f; else -> 1.0f }
                info.applicationInfo?.let {
                    holder.iconJob?.cancel()
                    holder.iconJob = AppIconCache.loadIconBitmapAsync(
                        context,
                        it,
                        myUserId,
                        this,
                        useGray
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
                visibility = View.VISIBLE; setTextSize(TypedValue.COMPLEX_UNIT_SP, if (compact) 11f else 13f); findViewById<ImageView>(R.id.app_icon)?.layoutParams?.apply { val s = ((if (compact) 36 else 48) * resources.displayMetrics.density).toInt(); width = s; height = s }
                val isTemp = info.state != AppInfo.State.FROZEN && info.packageName in HailData.getTempUnfrozenPkgs()
                text = buildString {
                    if (info.state == AppInfo.State.FROZEN && (!HailData.grayscaleIcon || info.packageName in frequentPkgs)) append("\u2744\uFE0F ")
                    if (isTemp) { val rm = HailData.getTempUnfrozenRemainingMin(info.packageName); append(if (rm > 0) "\u23F3${rm}m " else "\u23F3") }
                    if (info.whitelisted) append("\uD83D\uDD12")
                    if (info.packageName == showLowFreqBannerPkg && lowFreqCollapsed) append("📂 展开低频 (${info.name})") else append(info.name)
                }
                isEnabled = true
                alpha = if ((info.state == AppInfo.State.FROZEN || (HailData.grayscaleIcon && info.packageName !in frequentPkgs)) && info !in selectedList) 0.68f else 1.0f; if (com.aistra.hail.app.ThemeCustomizer.isWallpaperActive(context)) setShadowLayer(3f, 0f, 1f, 0x66000000) else setShadowLayer(0f, 0f, 0f, 0)
                val isSelected = info in selectedList
                val inMulti = isMultiSelectMode || selectedList.isNotEmpty()
                holder.itemView.findViewById<ImageView>(R.id.app_icon)?.apply {
                    scaleX = if (isSelected) 0.90f else 1.0f
                    scaleY = if (isSelected) 0.90f else 1.0f
                }
                holder.itemView.findViewById<ImageView>(R.id.app_check)?.apply {
                    if (!inMulti) {
                        visibility = View.GONE
                        setImageDrawable(null)
                    } else {
                        visibility = View.VISIBLE
                        val d = resources.displayMetrics.density
                        val pri = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary)
                        val sur = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface, android.graphics.Color.WHITE)
                        val out = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutline, android.graphics.Color.LTGRAY)
                        val sz = ((if (HailData.compactIcon) 16 else 19) * d).toInt()
                        layoutParams = layoutParams.apply { width = sz; height = sz }
                        setImageDrawable(object : android.graphics.drawable.Drawable() {
                            private val bg = android.graphics.Paint(1).apply { color = if (isSelected) pri else android.graphics.Color.argb(120, 28, 28, 30) }
                            private val rg = android.graphics.Paint(1).apply { color = if (isSelected) sur else out; style = android.graphics.Paint.Style.STROKE; strokeWidth = 1.6f * d }
                            private val ck = android.graphics.Paint(1).apply { color = android.graphics.Color.WHITE; style = android.graphics.Paint.Style.STROKE; strokeWidth = 2.0f * d; strokeCap = android.graphics.Paint.Cap.ROUND; strokeJoin = android.graphics.Paint.Join.ROUND }
                            override fun draw(c: android.graphics.Canvas) {
                                val cx = bounds.exactCenterX(); val cy = bounds.exactCenterY(); val r = bounds.width() / 2f - 0.5f * d
                                c.drawCircle(cx, cy, r, bg); c.drawCircle(cx, cy, r - rg.strokeWidth / 2f, rg)
                                if (isSelected) c.drawPath(android.graphics.Path().apply { moveTo(cx - r * 0.42f, cy + r * 0.02f); lineTo(cx - r * 0.10f, cy + r * 0.34f); lineTo(cx + r * 0.44f, cy - r * 0.28f) }, ck)
                            }
                            override fun setAlpha(a: Int) {}
                            override fun setColorFilter(cf: android.graphics.ColorFilter?) {}
                            @Deprecated("Deprecated in Java") override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
                        })
                    }
                }
                holder.itemView.findViewById<TextView>(R.id.app_name)?.apply {
                    when {
                        isSelected -> setTextColor(
                        MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary)
                    )

                    info.state == AppInfo.State.NOT_FOUND -> setTextColor(
                        MaterialColors.getColor(this, androidx.appcompat.R.attr.colorError)
                    )

                    else -> setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium)
                }
                }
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

        override fun areContentsTheSame(oldItem: AppInfo, newItem: AppInfo): Boolean {
            val tempPkgs = HailData.getTempUnfrozenPkgs()
            return flags[oldItem.packageName] == newItem.getFlag(selectedList) &&
                (oldItem.packageName in tempPkgs) == (newItem.packageName in tempPkgs)
        }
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
