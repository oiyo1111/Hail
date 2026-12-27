package com.aistra.hail.ui.apps

import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.NavHostFragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.aistra.hail.R
import com.aistra.hail.app.AppManager
import com.aistra.hail.app.HailData
import com.aistra.hail.ui.home.HomeFragment
import com.aistra.hail.ui.home.PagerFragment
import com.aistra.hail.ui.main.MainActivity
import com.aistra.hail.utils.ActionSheet
import com.aistra.hail.utils.HPackages
import com.aistra.hail.utils.NameComparator
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.color.MaterialColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object AppsPickerSheet {
    private data class Entry(val info: ApplicationInfo, val label: String, val lLow: String, val pLow: String, val isSys: Boolean, val frozen: Boolean, val uninst: Boolean)
    @Volatile private var cache: List<Entry> = emptyList()
    private fun loadEntries(a: MainActivity) = HPackages.getInstalledApplications().asSequence().filter { it.packageName != a.packageName }.map { i ->
        val l = i.loadLabel(a.packageManager).toString()
        Entry(i, l, l.lowercase(), i.packageName.lowercase(), (i.flags and ApplicationInfo.FLAG_SYSTEM) != 0, AppManager.isAppFrozen(i.packageName), (i.flags and ApplicationInfo.FLAG_INSTALLED) != ApplicationInfo.FLAG_INSTALLED)
    }.sortedWith { x, y -> NameComparator.compare(x.label, y.label) }.toList()
    fun show(activity: MainActivity) {
        val dialog = BottomSheetDialog(activity)
        val dp = activity.resources.displayMetrics.density
        fun Int.dp() = (this * dp + 0.5f).toInt()

        val bgSurface = com.aistra.hail.app.ThemeCustomizer.getSurfaceColor(activity)
        val bgPill = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurfaceContainer, 0xFFF0F1F5.toInt())
        val bgSelected = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSecondaryContainer, 0xFFDCE4F9.toInt())
        val onSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.BLACK)
        val onSurfaceVar = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.DKGRAY)
        val onSelected = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSecondaryContainer, Color.BLACK)

        var showSystem = false
        var statusFilter = 0 // 0=全部状态, 1=已冻结, 2=未冻结
        var queryText = ""
        var entries = cache
        val adapter = AppsAdapter().apply { alwaysShowSnowflake = true; preloadedMeta = entries.associate { it.info.packageName to AppsAdapter.AppMeta(it.label, it.frozen, it.uninst) } }

        val outline = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOutlineVariant, Color.GRAY)
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16.dp(), 10.dp(), 16.dp(), 0)
            background = GradientDrawable().apply {
                setColor(bgSurface)
                setStroke(1, androidx.core.graphics.ColorUtils.setAlphaComponent(outline, 42))
                val r = 24.dp().toFloat()
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            }
        }
        dialog.window?.let { w ->
            w.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.setBackgroundColor(Color.TRANSPARENT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                w.attributes = w.attributes.apply { blurBehindRadius = 48 }
            }
        }
        root.addView(View(activity).apply {
            background = GradientDrawable().apply { setColor(onSurfaceVar); alpha = 80; cornerRadius = 2.dp().toFloat() }
            layoutParams = LinearLayout.LayoutParams(36.dp(), 4.dp()).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = 10.dp() }
        })

        val titleView = TextView(activity).apply {
            text = "应用"; textSize = 19f; setTypeface(null, Typeface.BOLD); setTextColor(onSurface)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        val searchBox = EditText(activity).apply {
            hint = "搜索应用名称或包名"; textSize = 14f; visibility = View.GONE; isSingleLine = true
            setTextColor(onSurface); setHintTextColor(onSurfaceVar)
            background = GradientDrawable().apply { setColor(bgPill); cornerRadius = 14.dp().toFloat() }
            setPadding(14.dp(), 8.dp(), 14.dp(), 8.dp())
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 10.dp() }
        }
        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 12.dp() }
        }
        header.addView(titleView)
        header.addView(android.widget.ImageView(activity).apply {
            setImageResource(R.drawable.ic_outline_search); imageTintList = android.content.res.ColorStateList.valueOf(onSurfaceVar)
            setPadding(7.dp(), 7.dp(), 7.dp(), 7.dp())
            layoutParams = LinearLayout.LayoutParams(36.dp(), 36.dp()).apply { marginEnd = 4.dp() }
            setOnClickListener {
                val show = searchBox.visibility != View.VISIBLE
                searchBox.visibility = if (show) View.VISIBLE else View.GONE
                if (!show) searchBox.setText("") else { searchBox.requestFocus(); searchBox.postDelayed({ (activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager)?.showSoftInput(searchBox, 0) }, 60L) }
            }
        })
        header.addView(TextView(activity).apply {
            text = "✕"; textSize = 18f; gravity = Gravity.CENTER; setTextColor(onSurfaceVar)
            layoutParams = LinearLayout.LayoutParams(36.dp(), 36.dp())
            setOnClickListener { dialog.dismiss() }
        })
        root.addView(header)
        root.addView(searchBox)

        // 分段切换胶囊（用户应用 / 系统应用） + 右侧状态下拉胶囊
        val filterRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 10.dp() }
        }
        val segWrap = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL; setPadding(3.dp(), 3.dp(), 3.dp(), 3.dp())
            background = GradientDrawable().apply { setColor(bgPill); cornerRadius = 20.dp().toFloat() }
        }
        val tabUser = TextView(activity).apply { text = "用户应用"; textSize = 13f; setPadding(14.dp(), 7.dp(), 14.dp(), 7.dp()) }
        val tabSys = TextView(activity).apply { text = "系统应用"; textSize = 13f; setPadding(14.dp(), 7.dp(), 14.dp(), 7.dp()) }
        segWrap.addView(tabUser); segWrap.addView(tabSys)

        val statusBtn = TextView(activity).apply {
            text = "全部状态 ▾"; textSize = 13f; setTextColor(onSurface)
            setPadding(14.dp(), 7.dp(), 14.dp(), 7.dp())
            background = GradientDrawable().apply { setColor(bgPill); cornerRadius = 20.dp().toFloat() }
        }
        filterRow.addView(segWrap)
        filterRow.addView(View(activity).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        filterRow.addView(statusBtn)
        root.addView(filterRow)

        fun refreshFilterUI() {
            val userBg = GradientDrawable().apply { setColor(if (!showSystem) bgSelected else Color.TRANSPARENT); cornerRadius = 18.dp().toFloat() }
            val sysBg = GradientDrawable().apply { setColor(if (showSystem) bgSelected else Color.TRANSPARENT); cornerRadius = 18.dp().toFloat() }
            tabUser.background = userBg; tabUser.setTextColor(if (!showSystem) onSelected else onSurfaceVar)
            tabSys.background = sysBg; tabSys.setTextColor(if (showSystem) onSelected else onSurfaceVar)
            statusBtn.text = when (statusFilter) { 1 -> "已冻结 ▾"; 2 -> "未冻结 ▾"; else -> "全部状态 ▾" }
            val q = queryText.trim().lowercase()
            val filtered = entries.filter {
                (showSystem == it.isSys) &&
                (statusFilter != 1 || it.frozen) &&
                (statusFilter != 2 || !it.frozen) &&
                (q.isEmpty() || it.pLow.contains(q) || it.lLow.contains(q))
            }.map { it.info }
            titleView.text = if (entries.isEmpty()) "应用" else "应用 (${filtered.size})"
            adapter.submitList(filtered)
        }

        tabUser.setOnClickListener { if (showSystem) { showSystem = false; refreshFilterUI() } }
        tabSys.setOnClickListener {
            if (!showSystem) {
                val prefs = androidx.preference.PreferenceManager.getDefaultSharedPreferences(activity)
                if (prefs.getBoolean("skip_sys_app_warn", false)) { showSystem = true; refreshFilterUI() }
                else {
                    val cb = android.widget.CheckBox(activity).apply { text = "不再显示此提醒"; setPadding(8.dp(), 8.dp(), 8.dp(), 0) }
                    val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; setPadding(22.dp(), 8.dp(), 22.dp(), 0); addView(cb) }
                    com.google.android.material.dialog.MaterialAlertDialogBuilder(activity)
                        .setTitle("系统应用冻结安全提醒")
                        .setMessage("系统组件涉及核心服务与硬件驱动，误冻可能导致卡死或无法开机。建议仅操作确认安全的预装应用。")
                        .setView(box)
                        .setNegativeButton("取消", null)
                        .setPositiveButton("继续查看") { _, _ ->
                            if (cb.isChecked) prefs.edit().putBoolean("skip_sys_app_warn", true).apply()
                            showSystem = true; refreshFilterUI()
                        }.show()
                }
            }
        }
        statusBtn.setOnClickListener {
            ActionSheet.showList(activity, "筛选状态", listOf(
                (if (statusFilter == 0) "✓ " else "") + "全部状态" to { statusFilter = 0; refreshFilterUI() },
                (if (statusFilter == 1) "✓ " else "") + "已冻结" to { statusFilter = 1; refreshFilterUI() },
                (if (statusFilter == 2) "✓ " else "") + "未冻结" to { statusFilter = 2; refreshFilterUI() }
            ))
        }
        searchBox.doAfterTextChanged { queryText = it?.toString().orEmpty(); refreshFilterUI() }

        val rv = RecyclerView(activity).apply {
            layoutManager = LinearLayoutManager(activity); itemAnimator = null; setItemViewCacheSize(16)
            this.adapter = adapter
            layoutParams = LinearLayout.LayoutParams(-1, (activity.resources.displayMetrics.heightPixels * 0.78f).toInt())
        }
        adapter.onItemClickListener = object : AppsAdapter.OnItemClickListener {
            override fun onItemClick(buttonView: CompoundButton) { buttonView.toggle() }
        }
        adapter.onItemCheckedChangeListener = object : AppsAdapter.OnItemCheckedChangeListener {
            override fun onItemCheckedChange(buttonView: CompoundButton, isChecked: Boolean, packageName: String) {
                if (isChecked) HailData.addCheckedApp(packageName) else HailData.removeCheckedApp(packageName, false)
            }
        }
        root.addView(rv)

        dialog.setOnDismissListener {
            val navHost = activity.supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as? NavHostFragment
            val homeFrag = navHost?.childFragmentManager?.fragments?.firstOrNull { it is HomeFragment } as? HomeFragment
            (homeFrag?.childFragmentManager?.fragments?.firstOrNull { it.isVisible } as? PagerFragment)?.updateCurrentList()
        }

        dialog.setContentView(root)
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            dialog.window?.attributes?.blurBehindRadius = 24
        }
        if (entries.isNotEmpty()) refreshFilterUI()
        dialog.show()
        activity.lifecycleScope.launch {
            val fresh = withContext(Dispatchers.IO) { loadEntries(activity) }
            cache = fresh; entries = fresh
            adapter.preloadedMeta = fresh.associate { it.info.packageName to AppsAdapter.AppMeta(it.label, it.frozen, it.uninst) }
            refreshFilterUI()
        }
    }
}
