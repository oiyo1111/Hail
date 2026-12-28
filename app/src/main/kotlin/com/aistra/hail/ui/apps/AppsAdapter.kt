package com.aistra.hail.ui.apps

import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.CompoundButton
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.aistra.hail.app.AppManager
import com.aistra.hail.app.HailData
import com.aistra.hail.databinding.ItemAppsBinding
import com.aistra.hail.utils.AppIconCache
import com.aistra.hail.utils.HPackages
import com.google.android.material.color.MaterialColors
import kotlinx.coroutines.Job

class AppsAdapter : ListAdapter<ApplicationInfo, AppsAdapter.ViewHolder>(DIFF) {
    companion object {
        const val PAYLOAD_SELECT = "sel"
        val DIFF = object : DiffUtil.ItemCallback<ApplicationInfo>() {
            override fun areItemsTheSame(o: ApplicationInfo, n: ApplicationInfo) = o.packageName == n.packageName
            override fun areContentsTheSame(o: ApplicationInfo, n: ApplicationInfo) =
                o.flags and ApplicationInfo.FLAG_INSTALLED == n.flags and ApplicationInfo.FLAG_INSTALLED
        }
    }

    data class AppMeta(val label: CharSequence, val frozen: Boolean, val uninstalled: Boolean)
    var preloadedMeta: Map<String, AppMeta> = emptyMap()
    var alwaysShowSnowflake: Boolean = false
    var highlightSelection: Boolean = false
    var targetTagId: Int? = null
    fun isPkgSelected(pkg: String): Boolean {
        val tid = targetTagId
        return if (tid == null || tid == HailData.TAG_DEFAULT) HailData.isChecked(pkg)
        else HailData.checkedList.any { it.packageName == pkg && tid in it.tagIdList }
    }
    lateinit var onItemClickListener: OnItemClickListener
    lateinit var onItemCheckedChangeListener: OnItemCheckedChangeListener

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ViewHolder(ItemAppsBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ViewHolder, position: Int) = holder.bindInfo(currentList[position])

    override fun onBindViewHolder(holder: ViewHolder, position: Int, payloads: MutableList<Any>) {
        if (payloads.contains(PAYLOAD_SELECT)) holder.bindSelectionOnly(currentList[position])
        else super.onBindViewHolder(holder, position, payloads)
    }

    override fun onViewRecycled(holder: ViewHolder) {
        holder.iconJob?.cancel(); holder.iconJob = null; super.onViewRecycled(holder)
    }

    fun onDestroy() {}

    inner class ViewHolder(private val binding: ItemAppsBinding) : RecyclerView.ViewHolder(binding.root) {
        lateinit var info: ApplicationInfo
        var iconJob: Job? = null
        private val pkg get() = info.packageName
        private var updating = false

        init {
            binding.root.setOnClickListener { onItemClickListener.onItemClick(binding.appStar) }
            binding.root.isLongClickable = true
            binding.appStar.setOnCheckedChangeListener { btn, checked ->
                if (!updating) {
                    applyHighlight(checked)
                    onItemCheckedChangeListener.onItemCheckedChange(btn, checked, pkg)
                }
            }
        }

        private fun applyHighlight(checked: Boolean) {
            if (!highlightSelection) return
            if (checked) {
                val c = MaterialColors.getColor(binding.root, com.google.android.material.R.attr.colorSecondaryContainer, 0xFFDCE4F9.toInt())
                binding.root.background = GradientDrawable().apply {
                    setColor(ColorUtils.setAlphaComponent(c, 115))
                    cornerRadius = 12f * binding.root.resources.displayMetrics.density
                }
            } else binding.root.setBackgroundColor(Color.TRANSPARENT)
        }

        fun bindSelectionOnly(info: ApplicationInfo) {
            updating = true; this.info = info
            val checked = isPkgSelected(pkg)
            binding.appStar.isChecked = checked
            applyHighlight(checked)
            updating = false
        }

        fun bindInfo(info: ApplicationInfo) {
            updating = true; this.info = info
            val meta = preloadedMeta[pkg]
            val frozen = meta?.frozen ?: AppManager.isAppFrozen(pkg)
            val checked = isPkgSelected(pkg)
            binding.appIcon.apply {
                iconJob?.cancel()
                iconJob = AppIconCache.loadIconBitmapAsync(context, info, HPackages.myUserId, this, HailData.grayscaleIcon && frozen)
            }
            binding.appName.apply {
                val name = meta?.label ?: info.loadLabel(context.packageManager)
                text = if ((alwaysShowSnowflake || !HailData.grayscaleIcon) && frozen) "❄️ $name" else name
                isEnabled = !HailData.grayscaleIcon || !frozen
                if (meta?.uninstalled ?: HPackages.isAppUninstalled(pkg))
                    setTextColor(MaterialColors.getColor(this, androidx.appcompat.R.attr.colorError))
                else setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium)
            }
            val tid = targetTagId
            val otherTagHint = if (tid != null && tid != HailData.TAG_DEFAULT && !checked) {
                HailData.checkedList.find { it.packageName == pkg }?.let { entry ->
                    val names = entry.tagIdList.mapNotNull { id -> HailData.tags.find { it.second == id }?.first }
                    if (names.isNotEmpty()) "[已纳管 · ${names.joinToString("/")}] · " else "[已纳管] · "
                }.orEmpty()
            } else ""
            binding.appDesc.apply { text = "$otherTagHint$pkg"; isEnabled = !HailData.grayscaleIcon || !frozen }
            binding.appStar.isChecked = checked
            applyHighlight(checked)
            updating = false
        }
    }

    interface OnItemClickListener { fun onItemClick(buttonView: CompoundButton) }
    interface OnItemCheckedChangeListener { fun onItemCheckedChange(buttonView: CompoundButton, isChecked: Boolean, packageName: String) }
}
