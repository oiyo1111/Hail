package com.aistra.hail.ui.apps
import android.content.pm.ApplicationInfo

import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.*
import android.widget.CompoundButton
import android.widget.EditText
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.appcompat.widget.SearchView
import androidx.core.view.MenuHost
import androidx.core.view.MenuProvider
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import com.aistra.hail.HailApp.Companion.app
import com.aistra.hail.R
import com.aistra.hail.app.AppManager
import com.aistra.hail.app.HailData
import com.aistra.hail.databinding.FragmentAppsBinding
import com.aistra.hail.extensions.*
import com.aistra.hail.ui.main.MainFragment
import com.aistra.hail.utils.HFiles
import com.aistra.hail.utils.HPackages
import com.aistra.hail.utils.HPolicy
import com.aistra.hail.utils.HUI
import com.aistra.hail.views.HRecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileInputStream

class AppsFragment : MainFragment(), AppsAdapter.OnItemClickListener, AppsAdapter.OnItemCheckedChangeListener,
    MenuProvider {

    private val model: AppsViewModel by viewModels()

    private var _binding: FragmentAppsBinding? = null
    private val binding get() = _binding!!
    private lateinit var appsAdapter: AppsAdapter

    // Prevent the same data from being filtered twice in `onCreateView`
    private var lastAppsHash: Int = 0
    private lateinit var lastQuery: String
    private val isAppsChanged get() = model.apps.value.hashCode() != lastAppsHash
    private val isQueryChanged get() = model.query.value != lastQuery


    private var exportApkPkg: String? = null
    private val exportApk =
        registerForActivityResult(CreateDocument("application/vnd.android.package-archive")) { uri ->
            val exportApkPkg = exportApkPkg
            this.exportApkPkg = null
            if (exportApkPkg == null || uri == null) return@registerForActivityResult
            lifecycleScope.launch {
                val applicationInfo = HPackages.getApplicationInfoOrNull(exportApkPkg) ?: return@launch
                val dialog =
                    MaterialAlertDialogBuilder(activity).setView(R.layout.dialog_progress).setCancelable(false).show()
                runCatching {
                    withContext(Dispatchers.IO) {
                        FileInputStream(applicationInfo.sourceDir).use { source ->
                            activity.contentResolver.openOutputStream(uri, "rwt").use { target ->
                                if (target == null) return@withContext
                                HFiles.copy(source, target)
                            }
                        }
                    }
                }.onSuccess {
                    HUI.showToast(R.string.msg_extract_apk, uri.toString())
                }.onFailure {
                    HUI.showToast(R.string.operation_failed, it.localizedMessage ?: "Unknown", true)
                }
                dialog.dismiss()
            }
        }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        val menuHost = requireActivity() as MenuHost
        menuHost.addMenuProvider(this, viewLifecycleOwner, Lifecycle.State.RESUMED)
        _binding = FragmentAppsBinding.inflate(inflater, container, false)
        appsAdapter = AppsAdapter().apply {
            onItemClickListener = this@AppsFragment
            onItemCheckedChangeListener = this@AppsFragment
        }
        binding.refresh.apply {
            setOnRefreshListener { updateAppList() }
            applyDefaultInsetter { marginRelative(isRtl, start = !isLandscape, end = true) }
        }
        binding.recyclerView.apply {
            activity.appbar.setLiftOnScrollTargetView(this)
            layoutManager = GridLayoutManager(activity, resources.getInteger(R.integer.apps_span))
            adapter = appsAdapter
            applyDefaultInsetter { paddingRelative(isRtl, bottom = isLandscape) }
            registerForContextMenu(this)
        }

        model.isRefreshing.observe(viewLifecycleOwner) {
            binding.refresh.isRefreshing = it
        }
        model.apps.apply {
            lastAppsHash = value.hashCode()
            observe(viewLifecycleOwner) {
                if (isAppsChanged) updateDisplayAppList()
                lastAppsHash = it.hashCode()
            }
        }
        model.query.apply {
            lastQuery = value ?: ""
            observe(viewLifecycleOwner) {
                if (isQueryChanged) updateDisplayAppList()
                lastQuery = it
            }
        }
        model.displayApps.observe(viewLifecycleOwner) {
            appsAdapter.preloadedMeta = com.aistra.hail.app.AppRepository.metaMap
            appsAdapter.submitList(it)
            activity.supportActionBar?.title = "${getString(R.string.title_apps)} (${HailData.checkedList.size})"
        }

        return binding.root
    }

    override fun onItemClick(buttonView: CompoundButton) {
//        buttonView.toggle()
    }

    override fun onCreateContextMenu(
        menu: ContextMenu, v: View, menuInfo: ContextMenu.ContextMenuInfo?
    ) {
        val viewHolder = ((menuInfo as? HRecyclerView.RecyclerViewContextMenuInfo)?.viewHolder as? AppsAdapter.ViewHolder) ?: return
        val info = viewHolder.info
        val name = info.loadLabel(activity.packageManager).toString()
        val pkg = info.packageName
                val d = resources.displayMetrics.density; val dp = { v: Int -> (v * d).toInt() }
        val cardBg = com.google.android.material.color.MaterialColors.getColor(requireView(), com.google.android.material.R.attr.colorSurfaceContainerHigh, android.graphics.Color.DKGRAY)
        val onSurf = com.google.android.material.color.MaterialColors.getColor(requireView(), com.google.android.material.R.attr.colorOnSurface, android.graphics.Color.WHITE)
        val pri = com.google.android.material.color.MaterialColors.getColor(requireView(), androidx.appcompat.R.attr.colorPrimary, android.graphics.Color.CYAN)
        val errCol = com.google.android.material.color.MaterialColors.getColor(requireView(), androidx.appcompat.R.attr.colorError, android.graphics.Color.RED)
        val rip = androidx.core.graphics.ColorUtils.setAlphaComponent(onSurf, 24)
        com.aistra.hail.utils.ActionSheet.create(activity, name.toString()) { root, dialog ->
            fun pill(t: String, c: Int, bg: Int, w: Float, mE: Int, a: () -> Unit) = android.widget.TextView(activity).apply {
                text = t; textSize = 14f; setTypeface(null, android.graphics.Typeface.BOLD); setTextColor(c); gravity = android.view.Gravity.CENTER; setPadding(dp(8), dp(12), dp(8), dp(12))
                val m = android.graphics.drawable.GradientDrawable().apply { setColor(bg); cornerRadius = dp(14).toFloat() }
                background = android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(rip), m, m)
                layoutParams = android.widget.LinearLayout.LayoutParams(0, -2, w).apply { marginEnd = dp(mE) }; setOnClickListener { dialog.dismiss(); a() }
            }
            val r1 = android.widget.LinearLayout(activity).apply { layoutParams = android.widget.LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) } }
            val isM = HailData.isChecked(pkg); val isF = com.aistra.hail.app.AppManager.isAppFrozen(pkg); val pLbl = when { !isM -> "纳管并立即冻结"; isF -> "解冻应用"; else -> "立即冻结" }; r1.addView(pill(pLbl, pri, androidx.core.graphics.ColorUtils.setAlphaComponent(pri, 32), 1.15f, 8) { if (!isM) HailData.addCheckedApp(pkg); AppManager.setAppFrozen(pkg, !isF); appsAdapter.notifyDataSetChanged() })
            val ts = android.widget.LinearLayout(activity).apply { orientation = android.widget.LinearLayout.VERTICAL; visibility = View.GONE; setPadding(dp(10), dp(4), dp(10), dp(10)) }
            r1.addView(android.widget.TextView(activity).apply { text = "加入分组 ▾"; textSize = 14f; setTypeface(null, android.graphics.Typeface.BOLD); setTextColor(onSurf); gravity = android.view.Gravity.CENTER; setPadding(dp(8), dp(12), dp(8), dp(12)); val m = android.graphics.drawable.GradientDrawable().apply { setColor(cardBg); cornerRadius = dp(14).toFloat() }; background = android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(rip), m, m); layoutParams = android.widget.LinearLayout.LayoutParams(0, -2, 1f); setOnClickListener { val ex = ts.visibility != View.VISIBLE; ts.visibility = if (ex) View.VISIBLE else View.GONE; text = if (ex) "加入分组 ▴" else "加入分组 ▾" } })
            root.addView(r1)
            val tc = android.widget.LinearLayout(activity).apply { orientation = android.widget.LinearLayout.VERTICAL; background = android.graphics.drawable.GradientDrawable().apply { setColor(cardBg); cornerRadius = dp(16).toFloat() }; layoutParams = android.widget.LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) } }
            HailData.tags.filter { it.second >= 0 }.chunked(2).forEach { pair ->
                val r = android.widget.LinearLayout(activity).apply { layoutParams = android.widget.LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) } }
                pair.forEachIndexed { idx, (tName, tId) -> r.addView(android.widget.TextView(activity).apply { text = tName; textSize = 13f; setTextColor(pri); gravity = android.view.Gravity.CENTER; setPadding(dp(6), dp(9), dp(6), dp(9)); layoutParams = android.widget.LinearLayout.LayoutParams(0, -2, 1f).apply { if (idx == 0 && pair.size > 1) marginEnd = dp(6) }; background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(10).toFloat(); setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(pri, 24)) }; setOnClickListener { dialog.dismiss(); if (!HailData.isChecked(pkg)) { HailData.addCheckedApp(pkg, tId); HUI.showToast("已纳管并加入「$tName」") } else { HailData.checkedList.find { it.packageName == pkg }?.let { itm -> if (tId in itm.tagIdList) { if (itm.tagIdList.size > 1) { itm.tagIdList.remove(tId); HUI.showToast("已移出「$tName」") } else HUI.showToast("至少保留一个所属分组") } else { itm.tagIdList.add(tId); HUI.showToast("已加入「$tName」") }; HailData.saveApps() } }; appsAdapter.notifyDataSetChanged() } }) }
                ts.addView(r)
            }
            tc.addView(ts); root.addView(tc)
            val tools = listOf(getString(R.string.action_details) to { HUI.startActivity(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, HPackages.packageUri(pkg)) }, getString(R.string.action_export_clipboard) to { HUI.copyText(pkg); HUI.showToast(R.string.msg_text_copied, pkg) }, getString(R.string.action_extract_apk) to { extractApk(pkg) })
            val gb = android.widget.LinearLayout(activity).apply { orientation = android.widget.LinearLayout.VERTICAL; setPadding(dp(8), dp(8), dp(8), dp(4)); background = android.graphics.drawable.GradientDrawable().apply { setColor(cardBg); cornerRadius = dp(16).toFloat() }; layoutParams = android.widget.LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) } }
            tools.chunked(2).forEach { pair ->
                val r = android.widget.LinearLayout(activity).apply { layoutParams = android.widget.LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) } }
                pair.forEachIndexed { idx, (lb, act) -> r.addView(android.widget.TextView(activity).apply { text = lb; textSize = 13f; setTextColor(onSurf); gravity = android.view.Gravity.CENTER; setPadding(dp(6), dp(11), dp(6), dp(11)); layoutParams = android.widget.LinearLayout.LayoutParams(0, -2, 1f).apply { if (idx == 0 && pair.size > 1) marginEnd = dp(6) }; val m = android.graphics.drawable.GradientDrawable().apply { setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(onSurf, 14)); cornerRadius = dp(11).toFloat() }; background = android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(rip), m, m); setOnClickListener { dialog.dismiss(); act() } }) }
                gb.addView(r)
            }
            root.addView(gb)
            val rm = android.widget.LinearLayout(activity); val un = HPackages.isAppUninstalled(pkg)
            rm.addView(pill(getString(R.string.action_uninstall), errCol, androidx.core.graphics.ColorUtils.setAlphaComponent(errCol, 24), 1f, if (un) 8 else 0) { uninstallApp(name, pkg) })
            if (un) rm.addView(pill(getString(R.string.action_reinstall), pri, androidx.core.graphics.ColorUtils.setAlphaComponent(pri, 24), 1f, 0) { if (AppManager.reinstallApp(pkg)) updateAppList() else HUI.showToast(R.string.operation_failed, name) })
            root.addView(rm)
        }
    }


    private fun extractApk(pkg: String) {
        exportApkPkg = pkg
        exportApk.launch(HPackages.getUnhiddenPackageInfoOrNull(pkg)?.exportFileName ?: pkg)
    }

    private fun uninstallApp(name: CharSequence, pkg: String) {
        when {
            HPackages.isAppUninstalled(pkg) -> HUI.showToast(R.string.app_not_installed)

            pkg == app.packageName -> {
                when {
                    HPolicy.isDeviceOwnerActive -> activity.ownerRemoveDialog()
                    HPolicy.isProfileOwner -> HPolicy.removeProfileOwner()
                    HPolicy.isAdminActive -> HPolicy.removeActiveAdmin()
                    else -> showUninstallDialog(name, pkg)
                }
            }

            HPackages.isSystemApp(pkg) -> showUninstallDialog(name, pkg, true)
            HailData.workingMode == HailData.MODE_DEFAULT -> AppManager.uninstallApp(pkg)
            else -> showUninstallDialog(name, pkg)
        }
    }

    private fun showUninstallDialog(name: CharSequence, pkg: String, isSys: Boolean = false) {
        val title = if (isSys) "⚠️ 卸载系统应用「$name」" else name
        val msg = if (isSys) "【高危警告】该应用为系统预装应用！卸载后可能导致系统异常或无法开机，且通常需 Root / Shizuku 才能恢复。确定仍要卸载吗？" else getString(R.string.msg_uninstall)
        MaterialAlertDialogBuilder(activity).setTitle(title).setMessage(msg)
            .setPositiveButton(if (isSys) "仍要卸载" else getString(android.R.string.ok)) { _, _ ->
                if (AppManager.uninstallApp(pkg)) updateAppList()
            }.setNegativeButton(android.R.string.cancel, null).show()
    }

    override fun onItemCheckedChange(
        buttonView: CompoundButton, isChecked: Boolean, packageName: String
    ) {
        if (isChecked) HailData.addCheckedApp(packageName)
        else HailData.removeCheckedApp(packageName)
        buttonView.isChecked = HailData.isChecked(packageName)
    }

    override fun onCreateMenu(menu: Menu, inflater: MenuInflater) {
        inflater.inflate(R.menu.menu_apps, menu)
        val searchView = menu.findItem(R.id.action_search).actionView as SearchView
        if (HailData.nineKeySearch) {
            val editText = searchView.findViewById<EditText>(androidx.appcompat.R.id.search_src_text)
            editText.inputType = InputType.TYPE_CLASS_PHONE
        }
        searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextChange(newText: String): Boolean {
                model.postQuery(newText, if (newText.isEmpty()) 0L else 300L)
                return true
            }

            override fun onQueryTextSubmit(query: String): Boolean {
                model.postQuery(query, 0L)
                return true
            }
        })
    }

    override fun onPrepareMenu(menu: Menu) {
        super.onPrepareMenu(menu)
        menu.findItem(
            when (HailData.sortBy) {
                HailData.SORT_INSTALL -> R.id.sort_by_install
                HailData.SORT_UPDATE -> R.id.sort_by_update
                else -> R.id.sort_by_name
            }
        ).isChecked = true
        menu.findItem(R.id.filter_user_apps).isChecked = HailData.filterUserApps
        menu.findItem(R.id.filter_system_apps).isChecked = HailData.filterSystemApps
        val allChecked = appsAdapter.currentList.isNotEmpty() &&
            appsAdapter.currentList.all { HailData.isChecked(it.packageName) }
        menu.findItem(R.id.action_toggle_select_all)?.title = "全选/反选" 
        menu.findItem(R.id.filter_frozen_apps).isChecked = HailData.filterFrozenApps
        menu.findItem(R.id.filter_unfrozen_apps).isChecked = HailData.filterUnfrozenApps
    }

    override fun onMenuItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.sort_by_name -> changeAppsSort(HailData.SORT_NAME, item)
            R.id.sort_by_install -> changeAppsSort(HailData.SORT_INSTALL, item)
            R.id.sort_by_update -> changeAppsSort(HailData.SORT_UPDATE, item)
            R.id.filter_user_apps -> { changeAppsFilter(HailData.FILTER_USER_APPS, item); return true }
            R.id.filter_system_apps -> {
                val willEnable = !item.isChecked
                changeAppsFilter(HailData.FILTER_SYSTEM_APPS, item)
                if (willEnable) HUI.showToast("已显示系统应用，请谨慎勾选核心系统组件")
            }

            R.id.filter_frozen_apps -> { changeAppsFilter(HailData.FILTER_FROZEN_APPS, item); return true }
            R.id.filter_unfrozen_apps -> { changeAppsFilter(HailData.FILTER_UNFROZEN_APPS, item); return true }
            R.id.action_toggle_select_all -> {
                val allSelected = appsAdapter.currentList.isNotEmpty() &&
                    appsAdapter.currentList.all { HailData.isChecked(it.packageName) }
                handleBatchSelect(invert = allSelected)
                return true
            }
        }
        return false
    }

    private fun changeAppsSort(sort: String, item: MenuItem) {
        item.isChecked = true
        HailData.changeAppsSort(sort)
        updateDisplayAppList()
    }

    private fun changeAppsFilter(filter: String, item: MenuItem) {
        val nextState = !item.isChecked
        if (!nextState) {
            if ((filter == HailData.FILTER_USER_APPS && !HailData.filterSystemApps) ||
                (filter == HailData.FILTER_SYSTEM_APPS && !HailData.filterUserApps)
            ) {
                HUI.showToast("至少保留一种应用类型")
                return
            }
            if ((filter == HailData.FILTER_FROZEN_APPS && !HailData.filterUnfrozenApps) ||
                (filter == HailData.FILTER_UNFROZEN_APPS && !HailData.filterFrozenApps)
            ) {
                HUI.showToast("至少保留一种状态过滤")
                return
            }
        }
        item.isChecked = nextState
        HailData.changeAppsFilter(filter, nextState)
        updateDisplayAppList()
    }

    private fun updateAppList() = model.updateAppList()
    private fun updateDisplayAppList() = model.updateDisplayAppList()

    override fun onDestroy() {
        appsAdapter.onDestroy()
        super.onDestroy()
        _binding = null
    }

    private fun handleBatchSelect(invert: Boolean) {
        val list = appsAdapter.currentList
        if (list.isEmpty()) return
        val sysCount = list.count { (it.flags and ApplicationInfo.FLAG_SYSTEM) != 0 }
        val executeBatchWithTag = { targetTagId: Int ->
            var changed = false
            list.forEach { info ->
                val pkg = info.packageName
                val isChecked = HailData.isChecked(pkg)
                val targetState = if (invert) !isChecked else true
                if (targetState && !isChecked) {
                    HailData.addCheckedApp(pkg, targetTagId)
                    changed = true
                } else if (!targetState && isChecked) {
                    HailData.removeCheckedApp(pkg, false)
                    changed = true
                }
            }
            if (changed) {
                HailData.saveApps()
        activity.supportActionBar?.title = "${getString(R.string.title_apps)} (${HailData.checkedList.size})"
                appsAdapter.notifyDataSetChanged()
            }
            if (invert) {
                HUI.showToast("已完成反选")
            } else {
                HUI.showActionBanner("已全选当前列表 (${list.size} 个)", "反选") {
                    list.forEach { info ->
                        val pkg = info.packageName
                        if (HailData.isChecked(pkg)) HailData.removeCheckedApp(pkg, false)
                        else HailData.addCheckedApp(pkg, HailData.TAG_DEFAULT)
                    }
                    HailData.saveApps()
        activity.supportActionBar?.title = "${getString(R.string.title_apps)} (${HailData.checkedList.size})"
                    appsAdapter.notifyDataSetChanged()
                    HUI.showToast("已完成反选")
                }
            }
        }
        val runBatch = {
            val customTags = HailData.tags.filter { it.second > 0 }
            if (!invert && customTags.isNotEmpty()) {
                val items = HailData.tags.filter { it.second >= 0 }.map { (tName, tId) ->
                    "归入「$tName」" to { executeBatchWithTag(tId) }
                }
                com.aistra.hail.utils.ActionSheet.showList(requireActivity(), "全选并加入分组 (${list.size})", items)
            } else {
                executeBatchWithTag(HailData.TAG_DEFAULT)
            }
        }
        if (sysCount > 0) {
            com.google.android.material.dialog.MaterialAlertDialogBuilder(requireActivity())
                .setTitle("批量操作提示")
                .setMessage("当前列表中包含 $sysCount 个系统应用，批量勾选并冻结系统核心组件可能导致系统异常，确认继续吗？")
                .setPositiveButton(android.R.string.ok) { _, _ -> runBatch() }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        } else {
            runBatch()
        }
    }
}
