package com.aistra.hail.ui.home

import android.os.Bundle
import android.provider.Settings
import android.view.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.core.view.MenuHost
import androidx.core.view.MenuProvider
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.aistra.hail.HailApp.Companion.app
import com.aistra.hail.R
import com.aistra.hail.app.AppInfo
import com.aistra.hail.app.AppManager
import com.aistra.hail.app.HailApi
import com.aistra.hail.app.FrecencyManager
import com.aistra.hail.app.HailData
import com.aistra.hail.databinding.DialogInputBinding
import com.aistra.hail.databinding.FragmentPagerBinding
import com.aistra.hail.extensions.*
import com.aistra.hail.ui.main.MainFragment
import com.aistra.hail.ui.theme.AppTheme
import com.aistra.hail.utils.*
import com.aistra.hail.work.HWork
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.tabs.TabLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

class PagerFragment : MainFragment(), PagerAdapter.OnItemClickListener, PagerAdapter.OnItemLongClickListener,
    MenuProvider {
    companion object { var globalSearchQuery: String = ""; var filterUnfrozenOnly: Boolean = false }
    fun getFilteredCount(): Int = pagerAdapter.currentList.size
    fun setSearchQuery(q: String) { globalSearchQuery = q; if (isResumed) updateCurrentList() }
    var collapseLowFreq: Boolean = false
    fun toggleLowFreq(): Boolean { collapseLowFreq = !collapseLowFreq; updateCurrentList(); return collapseLowFreq }
    private var loadListJob: kotlinx.coroutines.Job? = null
    private var _binding: FragmentPagerBinding? = null
    private var multiSelectBar: android.view.View? = null
    private val binding get() = _binding!!
    private lateinit var pagerAdapter: PagerAdapter
    private var multiselect: Boolean
        set(value) {
            (parentFragment as HomeFragment).multiselect = value
        }
        get() = (parentFragment as HomeFragment).multiselect
    private val selectedList get() = (parentFragment as HomeFragment).selectedList
    private val tabs: TabLayout? get() = (parentFragment as? HomeFragment)?.binding?.tabs
    private val adapter: HomeAdapter? get() = (parentFragment as? HomeFragment)?.binding?.pager?.adapter as? HomeAdapter
    private val tag: Pair<String, Int>? get() = arguments?.takeIf { it.containsKey("tagId") }?.getInt("tagId")?.let { id -> HailData.tags.find { it.second == id } } ?: tabs?.let { HailData.tags.getOrNull(it.selectedTabPosition) }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        val menuHost = requireActivity() as MenuHost
        menuHost.addMenuProvider(this, viewLifecycleOwner, Lifecycle.State.RESUMED)
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, object : androidx.activity.OnBackPressedCallback(true) { override fun handleOnBackPressed() { if (multiselect) deselect() else { isEnabled = false; requireActivity().onBackPressedDispatcher.onBackPressed() } } })
        _binding = FragmentPagerBinding.inflate(inflater, container, false)
        pagerAdapter = PagerAdapter(selectedList).apply {
            PagerAdapter.isMultiSelectMode = multiselect
            onItemClickListener = this@PagerFragment
            onItemLongClickListener = this@PagerFragment
        }
        binding.recyclerView.run {
            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                    val act = activity as? com.aistra.hail.ui.main.MainActivity ?: return
                    if (dy > 18) act.setDockScrollHidden(true) else if (dy < -12) act.setDockScrollHidden(false)
                }
            })
            layoutManager = GridLayoutManager(
                activity, resources.getInteger(
                    if (HailData.compactIcon) R.integer.home_span_compact else R.integer.home_span
                )
            )
            adapter = pagerAdapter
            itemAnimator = null
            applyDefaultInsetter { paddingRelative(isRtl, bottom = isLandscape) }
            addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
                private var downX = 0f
                private var downY = 0f
                private var downView: View? = null
                private var longPressTriggered = false
                private val handler = android.os.Handler(android.os.Looper.getMainLooper())
                private val longPressRunnable = Runnable {
                    val v = downView ?: return@Runnable
                    val pos = binding.recyclerView.getChildAdapterPosition(v)
                    val info = pagerAdapter.currentList.getOrNull(pos) ?: return@Runnable
                    longPressTriggered = true
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                    onItemLongClick(info)
                    downView = null
                }

                override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                    val slop = android.view.ViewConfiguration.get(rv.context).scaledTouchSlop
                    when (e.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            handler.removeCallbacks(longPressRunnable)
                            downX = e.x
                            downY = e.y
                            longPressTriggered = false
                            downView = rv.findChildViewUnder(e.x, e.y)
                            if (downView != null) {
                                handler.postDelayed(longPressRunnable, 420L)
                            }
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val v = downView ?: return false
                            val dx = kotlin.math.abs(e.x - downX)
                            val dy = kotlin.math.abs(e.y - downY)
                            if (dx > slop || dy > slop) {
                                handler.removeCallbacks(longPressRunnable)
                                val holdTime = e.eventTime - e.downTime
                                // 按住超过 150ms 后移动，或处于多选模式移动 -> 启动拖拽分组
                                if (!longPressTriggered && holdTime >= 150L) {
                                    val pos = rv.getChildAdapterPosition(v)
                                    val info = pagerAdapter.currentList.getOrNull(pos) ?: return false
                                    val pkgs = if (multiselect && selectedList.isNotEmpty()) {
                                        (if (info in selectedList) selectedList else selectedList + info).joinToString(",") { it.packageName }
                                    } else info.packageName
                                    if (!multiselect) { multiselect = true; selectedList.clear(); selectedList.add(info); PagerAdapter.isMultiSelectMode = true; notifyAllPagers(); updateBarTitle() }
                                    v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                                    v.startDragAndDrop(
                                        android.content.ClipData.newPlainText("pkgs", pkgs),
                                        View.DragShadowBuilder(v),
                                        info,
                                        0
                                    )
                                    downView = null
                                    return true
                                } else {
                                    // 快速滑动（<150ms）视为正常上下滚动列表
                                    downView = null
                                }
                            }
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            handler.removeCallbacks(longPressRunnable)
                            downView = null
                        }
                    }
                    return false
                }
            })
        }

        binding.refresh.apply {
            setOnRefreshListener {
                updateCurrentList()
                binding.refresh.isRefreshing = false
            }
            applyDefaultInsetter { marginRelative(isRtl, start = !isLandscape, end = true) }
        }
        return binding.root
    }

    override fun onResume() {
        super.onResume()
        if (::pagerAdapter.isInitialized && PagerAdapter.isMultiSelectMode != multiselect) {
            PagerAdapter.isMultiSelectMode = multiselect
            notifyAllPagers()
        }
        (binding.recyclerView.layoutManager as? GridLayoutManager)?.spanCount = resources.getInteger(
            if (HailData.compactIcon) R.integer.home_span_compact else R.integer.home_span
        )
        HailData.ensureBuiltInTags()
        updateCurrentList()
        updateBarTitle()
        activity.appbar.setLiftOnScrollTargetView(binding.recyclerView)
        activity.fab.setOnClickListener {
            setListFrozen(true, HailData.checkedList.filterNot { it.whitelisted })
        }
        activity.fab.setOnLongClickListener {
            val tid = tag?.second ?: HailData.TAG_DEFAULT
            if (tid == HailData.TAG_DEFAULT) {
                setListFrozen(true, HailData.checkedList.filterNot { it.whitelisted })
            } else {
                val target = HailData.checkedList.filter { tid in it.tagIdList && !it.whitelisted }
                if (target.isEmpty()) HUI.showToast("当前分组无可冻结应用")
                else setListFrozen(true, target)
            }
            true
        }
    }

    fun updateCurrentList() {
        val currentQuery = globalSearchQuery
        val onlyUnfrozen = filterUnfrozenOnly
        loadListJob?.cancel()
        loadListJob = viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val checkedMap = HailData.checkedList.associateBy { it.packageName }
            val sourceList: List<AppInfo> = when {
                onlyUnfrozen -> HailData.checkedList.filter { !AppManager.isAppFrozen(it.packageName) }
                currentQuery.isNotEmpty() || (tag?.second ?: HailData.TAG_DEFAULT) in listOf(
                    HailData.TAG_USER, HailData.TAG_SYSTEM
                ) -> {
                    HPackages.getInstalledApplications()
                        .asSequence()
                        .filter { it.packageName != app.packageName }
                        .map { checkedMap[it.packageName] ?: AppInfo(it.packageName) }
                        .toList()
                }
                else -> HailData.checkedList
            }

            val resultList = sourceList.filter {
                if (currentQuery.isEmpty()) {
                    (tag?.second ?: HailData.TAG_DEFAULT) == HailData.TAG_DEFAULT || (tag?.second ?: HailData.TAG_DEFAULT) in it.tagIdList
                } else {
                    (HailData.nineKeySearch && NineKeySearch.search(
                        currentQuery, it.packageName, it.name.toString()
                    )) || FuzzySearch.search(it.packageName, currentQuery) || FuzzySearch.search(
                        it.name.toString(), currentQuery
                    ) || PinyinSearch.searchPinyinAll(it.name.toString(), currentQuery)
                }
            }.sortedWith(
                compareByDescending<AppInfo> { it.pinned }
                    .thenBy { AppManager.isAppFrozen(it.packageName) }
                    .thenByDescending { FrecencyManager.getScore(it.packageName) }
                    .thenComparing(NameComparator)
            )

            withContext(Dispatchers.Main) {
                if (_binding == null) return@withContext
                val isEmptyList = resultList.isEmpty()
                binding.empty.isVisible = isEmptyList
                binding.refresh.isVisible = !isEmptyList
                if (isEmptyList) binding.empty.bringToFront()
                val isSearching = currentQuery.isNotEmpty()
                binding.btnEmptyAdd.isVisible = !isSearching
                (binding.empty.getChildAt(0) as? android.widget.TextView)?.text =
                    if (isSearching) "未找到匹配的应用" else getString(R.string.nothing_here)
                binding.btnEmptyAdd.setOnClickListener {
                    activity.findViewById<View>(R.id.dock_apps)?.performClick()
                }
                val baseFreq = resultList.filter { FrecencyManager.isFrequent(it.packageName, it.pinned) }
                val freqSet = if (baseFreq.isNotEmpty() || resultList.size <= 4) baseFreq.map { it.packageName }.toSet()
                else resultList.take(maxOf(4, (resultList.size * 0.3).toInt())).map { it.packageName }.toSet()
                pagerAdapter.frequentPkgs = freqSet
                val freqList = resultList.filter { it.packageName in freqSet }
                val lowList = resultList.filterNot { it.packageName in freqSet }
                val displayList = if (freqList.isNotEmpty() && lowList.isNotEmpty() && collapseLowFreq) freqList + lowList.take(1) else resultList
                pagerAdapter.showLowFreqBannerPkg = if (freqList.isNotEmpty() && lowList.isNotEmpty()) lowList.first().packageName else null
                pagerAdapter.lowFreqCollapsed = collapseLowFreq
                PagerAdapter.isMultiSelectMode = multiselect; pagerAdapter.submitList(displayList); notifyAllPagers()
                onSearchCountChanged?.invoke(if (isSearching) resultList.size else -1)
                app.setAutoFreezeService(); (activity as? com.aistra.hail.ui.main.MainActivity)?.refreshFreezeBadge()
            }
        }
    }

    private fun ensureInCheckedList(info: AppInfo) {
        if (!HailData.isChecked(info.packageName)) {
            HailData.checkedList.add(info)
        }
    }

    private fun ensureMultiSelectBar(): android.view.View {
        multiSelectBar?.let { return it }
        val ctx = requireContext()
        val dp = resources.displayMetrics.density
        val iDp = { v: Int -> (v * dp).toInt() }
        val card = com.google.android.material.card.MaterialCardView(ctx).apply {
            radius = 24f * dp
            cardElevation = 6f * dp
            setCardBackgroundColor(androidx.core.graphics.ColorUtils.setAlphaComponent(com.aistra.hail.app.ThemeCustomizer.getElevatedSurfaceColor(ctx), 250))
            strokeWidth = (0.5f * dp).toInt()
            strokeColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutlineVariant)
            visibility = View.GONE
        }
        val wrap = android.widget.LinearLayout(ctx).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(iDp(10), iDp(8), iDp(10), iDp(8))
        }
        val onSurf = MaterialColors.getColor(card, com.google.android.material.R.attr.colorOnSurface)
        val pri = MaterialColors.getColor(card, androidx.appcompat.R.attr.colorPrimary)
        val errCol = MaterialColors.getColor(card, androidx.appcompat.R.attr.colorError)
        val rip = androidx.core.graphics.ColorUtils.setAlphaComponent(onSurf, 24)

        fun chip(label: String, textColor: Int, bgColor: Int, weight: Float, endDp: Int, padV: Int = 8, onClick: () -> Unit) = android.widget.TextView(ctx).apply {
            text = label; textSize = 12.5f; setTypeface(null, android.graphics.Typeface.BOLD); setTextColor(textColor)
            gravity = android.view.Gravity.CENTER; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(iDp(6), iDp(padV), iDp(6), iDp(padV))
            val bg = android.graphics.drawable.GradientDrawable().apply { setColor(bgColor); cornerRadius = 12f * dp }
            background = android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(rip), bg, bg)
            layoutParams = if (weight > 0f) android.widget.LinearLayout.LayoutParams(0, -2, weight).apply { marginEnd = iDp(endDp) }
            else android.widget.LinearLayout.LayoutParams(-2, -2).apply { marginEnd = iDp(endDp) }
            setOnClickListener { onClick() }
        }

        // 第一排：高频安全操作（全选/反选 | 冻结 | 仅解冻 | 分组 | ✕）
        val r1 = android.widget.LinearLayout(ctx).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL
            layoutParams = android.widget.LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = iDp(6) }
        }
        val btnSelectAll = chip("全选", onSurf, androidx.core.graphics.ColorUtils.setAlphaComponent(onSurf, 14), 1f, 5) {
            val all = pagerAdapter.currentList
            if (selectedList.size >= all.size) {
                val inv = all.filterNot { it in selectedList }
                if (inv.isEmpty()) deselect() else { selectedList.clear(); selectedList.addAll(inv); notifyAllPagers(); updateBarTitle() }
            } else {
                selectedList.clear(); selectedList.addAll(all); notifyAllPagers(); updateBarTitle()
            }
        }.apply { tag = "btn_select_all" }
        r1.addView(btnSelectAll)
        r1.addView(chip("冻结", pri, androidx.core.graphics.ColorUtils.setAlphaComponent(pri, 26), 1f, 5) {
            if (selectedList.isNotEmpty()) { setListFrozen(true, selectedList.toList(), false); deselect() }
        })
        r1.addView(chip("临时启用", pri, androidx.core.graphics.ColorUtils.setAlphaComponent(pri, 18), 1.25f, 5) {
            if (selectedList.isNotEmpty()) {
                val list = selectedList.toList()
                list.forEach { HailData.addTempUnfrozenPkg(it.packageName) }
                setListFrozen(false, list, false); app.setAutoFreezeService(); deselect()
                HUI.showToast("已临时启用 ${list.size} 个应用（熄屏自动冻回）")
            }
        }.apply { tag = "need_sel" })
        r1.addView(chip("分组", onSurf, androidx.core.graphics.ColorUtils.setAlphaComponent(onSurf, 14), 1f, 5) {
            if (selectedList.isNotEmpty()) triStateTagDialog()
        }.apply { tag = "need_sel" })
        r1.addView(chip("✕", onSurf, androidx.core.graphics.ColorUtils.setAlphaComponent(onSurf, 14), 0f, 0) { deselect() }.apply {
            setPadding(iDp(11), iDp(8), iDp(11), iDp(8))
        })
        wrap.addView(r1)

        // 第二排：整理与移出纳管操作（自定义组内展示：移出本组 | 移出冰镇 | 解冻并移出；默认页展示：移出冰镇 | 解冻并移出）
        val r2 = android.widget.LinearLayout(ctx).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL
            layoutParams = android.widget.LinearLayout.LayoutParams(-1, -2)
        }
        val tid = tag?.second ?: HailData.TAG_DEFAULT
        val tagName = tag?.first ?: HailData.defaultTagName
        val errBg = androidx.core.graphics.ColorUtils.setAlphaComponent(errCol, 22)
        if (tid != HailData.TAG_DEFAULT) {
            r2.addView(chip("移出「$tagName」", pri, androidx.core.graphics.ColorUtils.setAlphaComponent(pri, 22), 1.1f, 5, 7) {
                if (selectedList.isNotEmpty()) {
                    val cnt = selectedList.size
                    selectedList.forEach { info ->
                        if (info.tagIdList.remove(tid) && info.tagIdList.isEmpty()) info.tagIdList.add(HailData.TAG_DEFAULT)
                    }
                    HailData.saveApps(); deselect(); HUI.showToast("已将 $cnt 个应用移出「$tagName」")
                }
            })
            r2.addView(chip("移出冰镇", errCol, errBg, 1f, 5, 7) {
                if (selectedList.isNotEmpty()) {
                    selectedList.forEach { removeCheckedApp(it.packageName, false) }; HailData.saveApps(); deselect()
                }
            })
            r2.addView(chip("解冻并移出", errCol, errBg, 1.1f, 0, 7) {
                if (selectedList.isNotEmpty()) {
                    setListFrozen(false, selectedList.toList(), false)
                    selectedList.forEach { if (!AppManager.isAppFrozen(it.packageName)) removeCheckedApp(it.packageName, false) }
                    HailData.saveApps(); deselect()
                }
            })
        } else {
            r2.addView(chip("移出冰镇（保留状态）", errCol, errBg, 1f, 6, 7) {
                if (selectedList.isNotEmpty()) {
                    selectedList.forEach { removeCheckedApp(it.packageName, false) }; HailData.saveApps(); deselect()
                }
            })
            r2.addView(chip("解冻并移出纳管", errCol, errBg, 1f, 0, 7) {
                if (selectedList.isNotEmpty()) {
                    setListFrozen(false, selectedList.toList(), false)
                    selectedList.forEach { if (!AppManager.isAppFrozen(it.packageName)) removeCheckedApp(it.packageName, false) }
                    HailData.saveApps(); deselect()
                }
            })
        }
        wrap.addView(r2)
        card.addView(wrap)

        val lp = android.widget.FrameLayout.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
            android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL
        ).apply {
            setMargins(iDp(14), 0, iDp(14), iDp(18))
        }
        (binding.root as? android.view.ViewGroup)?.addView(card, lp)
        multiSelectBar = card
        return card
    }

    var onSearchCountChanged: ((Int) -> Unit)? = null
    fun launchFirstSearchMatch(): Boolean {
        val list = if (::pagerAdapter.isInitialized) pagerAdapter.currentList else return false
        val first = list.firstOrNull { it.applicationInfo != null } ?: return false
        launchApp(first.packageName); return true
    }

    fun updateBarTitle() {
        activity.supportActionBar?.title = when {
            multiselect && selectedList.isNotEmpty() -> getString(R.string.msg_selected, selectedList.size.toString())
            multiselect -> "请选择应用"
            else -> getString(R.string.app_name)
        }
        if (_binding != null) {
            if (PagerAdapter.isMultiSelectMode != multiselect) { PagerAdapter.isMultiSelectMode = multiselect; notifyAllPagers() }
            val bar = ensureMultiSelectBar()
            val showBar = multiselect
            val hasSel = selectedList.isNotEmpty(); (bar as? android.view.ViewGroup)?.let { vg -> fun upd(v: View) { if (v.tag == "need_sel") { v.isEnabled = hasSel; v.alpha = if (hasSel) 1f else 0.42f }; if (v is android.view.ViewGroup) for (i in 0 until v.childCount) upd(v.getChildAt(i)) }; upd(vg) }
            bar.findViewWithTag<android.widget.TextView>("btn_select_all")?.text =
                if (pagerAdapter.currentList.isNotEmpty() && selectedList.size >= pagerAdapter.currentList.size) "反选" else "全选"
            val dock = activity.findViewById<View>(R.id.floating_dock)
            dock?.isVisible = !showBar
            if (showBar && !bar.isVisible) {
                val dy = 72f * resources.displayMetrics.density
                bar.alpha = 0f
                bar.translationY = dy
                bar.isVisible = true
                bar.animate().alpha(1f).translationY(0f).setDuration(220L)
                    .setInterpolator(androidx.interpolator.view.animation.FastOutSlowInInterpolator()).start()
            } else if (!showBar && bar.isVisible) {
                val dy = 72f * resources.displayMetrics.density
                bar.animate().alpha(0f).translationY(dy).setDuration(160L)
                    .withEndAction { if (!multiselect) bar.isVisible = false }.start()
            }
        }
    }

    override fun onItemClick(info: AppInfo) {
        if (!multiselect && info.packageName == pagerAdapter.showLowFreqBannerPkg && collapseLowFreq) { collapseLowFreq = false; updateCurrentList(); return }
        if (multiselect) {
            if (info in selectedList) selectedList.remove(info)
            else selectedList.add(info)
            PagerAdapter.isMultiSelectMode = true; notifyAllPagers()
            updateBarTitle()
            return
        }
        if (info.applicationInfo == null) {
            showDockSnackbar(getString(R.string.app_not_installed), Snackbar.LENGTH_LONG, getString(R.string.action_remove_home)) { removeCheckedApp(info.packageName) }
            return
        }
        launchApp(info.packageName)
    }

    override fun onItemLongClick(info: AppInfo): Boolean {
        if (info.applicationInfo == null && (!multiselect || info !in selectedList)) {
            exportToClipboard(listOf(info))
            return true
        }
        if (info in selectedList) {
            onMultiSelect()
            return true
        }
        val pkg = info.packageName; val frozen = AppManager.isAppFrozen(pkg)
        val action = getString(if (frozen) R.string.action_unfreeze else R.string.action_freeze)
        val d = resources.displayMetrics.density; val dp = { v: Int -> (v * d).toInt() }
        val cardBg = MaterialColors.getColor(requireView(), com.google.android.material.R.attr.colorSurfaceContainerHigh, android.graphics.Color.DKGRAY)
        val onSurf = MaterialColors.getColor(requireView(), com.google.android.material.R.attr.colorOnSurface, android.graphics.Color.WHITE)
        val pri = MaterialColors.getColor(requireView(), androidx.appcompat.R.attr.colorPrimary, android.graphics.Color.CYAN)
        val errCol = MaterialColors.getColor(requireView(), androidx.appcompat.R.attr.colorError, android.graphics.Color.RED)
        val rip = androidx.core.graphics.ColorUtils.setAlphaComponent(onSurf, 24)
        val tid = tag?.second ?: HailData.TAG_DEFAULT
        val tagName = tag?.first ?: HailData.defaultTagName
        com.aistra.hail.utils.ActionSheet.create(activity, info.name.toString()) { root, dialog ->
            val metaRow = android.widget.LinearLayout(activity).apply { orientation = android.widget.LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL; layoutParams = android.widget.LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) } }
            metaRow.addView(android.widget.TextView(activity).apply { text = if (frozen) "状态：已冻结" else "状态：运行中"; textSize = 12f; setTextColor(onSurf); alpha = 0.7f; layoutParams = android.widget.LinearLayout.LayoutParams(0, -2, 1f) })
            fun miniChip(l: String, eDp: Int, fn: () -> Unit) = android.widget.TextView(activity).apply { text = l; textSize = 12f; setTextColor(onSurf); setPadding(dp(10), dp(5), dp(10), dp(5)); background = android.graphics.drawable.GradientDrawable().apply { setColor(cardBg); cornerRadius = dp(10).toFloat() }; layoutParams = android.widget.LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(eDp) }; setOnClickListener { dialog.dismiss(); fn() } }
            metaRow.addView(miniChip("应用详情", 6) { HUI.startActivity(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, HPackages.packageUri(pkg)) })
            metaRow.addView(miniChip("复制包名", 0) { exportToClipboard(listOf(info)) })
            root.addView(metaRow)
            fun pill(t: String, c: Int, bg: Int, w: Float, mE: Int, a: () -> Unit) = android.widget.TextView(activity).apply {
                text = t; textSize = 14f; setTypeface(null, android.graphics.Typeface.BOLD); setTextColor(c); gravity = android.view.Gravity.CENTER; setPadding(dp(8), dp(12), dp(8), dp(12))
                val m = android.graphics.drawable.GradientDrawable().apply { setColor(bg); cornerRadius = dp(14).toFloat() }
                background = android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(rip), m, m)
                layoutParams = android.widget.LinearLayout.LayoutParams(0, -2, w).apply { marginEnd = dp(mE) }; setOnClickListener { dialog.dismiss(); a() }
            }
            if (pkg in HailData.getTempUnfrozenPkgs()) {
                val rem = HailData.getTempUnfrozenRemainingMin(pkg)
                val tb = android.widget.LinearLayout(activity).apply { orientation = android.widget.LinearLayout.VERTICAL; setPadding(dp(12), dp(10), dp(12), dp(10)); background = android.graphics.drawable.GradientDrawable().apply { setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(pri, 24)); cornerRadius = dp(16).toFloat() }; layoutParams = android.widget.LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) } }
                tb.addView(android.widget.TextView(activity).apply { text = if (rem > 0) "⏳ 临时启用中（剩余约 ${rem} 分钟）" else "⏳ 临时启用中（熄屏自动冻回）"; textSize = 12f; setTextColor(pri); setPadding(dp(2), 0, 0, dp(8)) })
                val tr = android.widget.LinearLayout(activity)
                tr.addView(pill("+15分钟", pri, cardBg, 1f, 6) { val n = (rem + 15).toLong(); HailData.addTempUnfrozenPkg(pkg, n); HWork.setDeferredFrozen(pkg, true, n); updateCurrentList(); HUI.showToast("已续期至 ${n} 分钟后冻回") })
                tr.addView(pill("立即冻回", errCol, cardBg, 1f, 6) { HWork.cancelWork(pkg); HailData.removeTempUnfrozenPkg(pkg); setListFrozen(true, listOf(info)) })
                tr.addView(pill("转为常驻", onSurf, cardBg, 1f, 0) { HWork.cancelWork(pkg); HailData.removeTempUnfrozenPkg(pkg); updateCurrentList(); HUI.showToast("已转为常驻") })
                tb.addView(tr); root.addView(tb)
            }
            val r1 = android.widget.LinearLayout(activity).apply { layoutParams = android.widget.LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) } }
            r1.addView(pill(getString(R.string.action_launch), pri, androidx.core.graphics.ColorUtils.setAlphaComponent(pri, 32), 1.15f, 8) { launchApp(pkg) })
            r1.addView(pill(action, onSurf, cardBg, 1f, 0) { if (!frozen) { HWork.cancelWork(pkg); HailData.removeTempUnfrozenPkg(pkg) }; setListFrozen(!frozen, listOf(info)) })
            root.addView(r1)
            val tc = android.widget.LinearLayout(activity).apply { orientation = android.widget.LinearLayout.VERTICAL; setPadding(dp(12), dp(6), dp(12), dp(6)); background = android.graphics.drawable.GradientDrawable().apply { setColor(cardBg); cornerRadius = dp(16).toFloat() }; layoutParams = android.widget.LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) } }
            val th = android.widget.LinearLayout(activity).apply { gravity = android.view.Gravity.CENTER_VERTICAL }
            val sp = android.widget.LinearLayout(activity).apply { orientation = android.widget.LinearLayout.VERTICAL; visibility = View.GONE; setPadding(0, dp(4), 0, dp(8)) }
            th.addView(android.widget.TextView(activity).apply { text = "临时启用 · 熄屏冻回"; textSize = 14f; setTypeface(null, android.graphics.Typeface.BOLD); setTextColor(onSurf); setPadding(dp(4), dp(10), dp(4), dp(10)); layoutParams = android.widget.LinearLayout.LayoutParams(0, -2, 1f); setOnClickListener { dialog.dismiss(); HailData.addTempUnfrozenPkg(pkg); app.setAutoFreezeService(); (activity as? com.aistra.hail.ui.main.MainActivity)?.refreshFreezeBadge(); updateCurrentList(); launchApp(pkg) } })
            th.addView(android.widget.TextView(activity).apply { text = "定时冻回 ▾"; textSize = 12f; setTextColor(pri); setPadding(dp(10), dp(6), dp(10), dp(6)); background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(10).toFloat(); setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(pri, 26)) }; setOnClickListener { val ex = sp.visibility != View.VISIBLE; sp.visibility = if (ex) View.VISIBLE else View.GONE; text = if (ex) "定时冻回 ▴" else "定时冻回 ▾" } })
            tc.addView(th)
            val cr = android.widget.LinearLayout(activity); fun runT(m: Long) { HailData.addTempUnfrozenPkg(pkg, m); HWork.setDeferredFrozen(pkg, true, m); updateCurrentList(); launchApp(pkg) }
            listOf("15分钟" to 15L, "30分钟" to 30L, "60分钟" to 60L, "自定义" to -1L).forEachIndexed { i, (tx, m) ->
                cr.addView(android.widget.TextView(activity).apply { text = tx; textSize = 13f; setTextColor(if (m > 0) pri else onSurf); gravity = android.view.Gravity.CENTER; setPadding(dp(4), dp(8), dp(4), dp(8)); layoutParams = android.widget.LinearLayout.LayoutParams(0, -2, 1f).apply { if (i < 3) marginEnd = dp(6) }; background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(10).toFloat(); setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(if (m > 0) pri else onSurf, 24)) }; setOnClickListener { dialog.dismiss(); if (m > 0) runT(m) else { val b = DialogInputBinding.inflate(layoutInflater); b.inputLayout.hint = "输入分钟数（1~1440）"; b.editText.inputType = android.text.InputType.TYPE_CLASS_NUMBER; b.editText.setText("45"); MaterialAlertDialogBuilder(activity).setTitle("自定义临时启用时长").setView(b.root).setPositiveButton(android.R.string.ok) { _, _ -> b.editText.text?.toString()?.toLongOrNull()?.coerceIn(1L, 1440L)?.let { runT(it) } }.show() } } })
            }
            sp.addView(cr); sp.addView(android.widget.TextView(activity).apply { text = "⏱ ${getString(R.string.action_deferred_task)} ›"; textSize = 12f; setTextColor(onSurf); alpha = 0.8f; setPadding(dp(4), dp(10), dp(4), dp(2)); setOnClickListener { dialog.dismiss(); val vs = resources.getIntArray(R.array.deferred_task_values); com.aistra.hail.utils.ActionSheet.showList(activity, getString(R.string.action_deferred_task), vs.map { v -> resources.getQuantityString(R.plurals.deferred_task_entry, v, v) to { HWork.setDeferredFrozen(pkg, !frozen, v.toLong()); showDockSnackbar(resources.getQuantityString(R.plurals.msg_deferred_task, v, v, action, info.name), Snackbar.LENGTH_INDEFINITE, getString(R.string.action_undo)) { HWork.cancelWork(pkg) } } }) } })
            tc.addView(sp); root.addView(tc)
            val fourthAct: Pair<String, () -> Unit> = if (tid != HailData.TAG_DEFAULT) {
                "移出「$tagName」" to { if (info.tagIdList.remove(tid) && info.tagIdList.isEmpty()) info.tagIdList.add(HailData.TAG_DEFAULT); HailData.saveApps(); updateCurrentList(); HUI.showToast("已移出「$tagName」并保留纳管") }
            } else {
                "多选批量" to { multiselect = true; PagerAdapter.isMultiSelectMode = true; if (info !in selectedList) selectedList.add(info); notifyAllPagers(); updateBarTitle() }
            }
            val tools = listOf(
                getString(if (info.pinned) R.string.action_unpin else R.string.action_pin) to { info.pinned = !info.pinned; ensureInCheckedList(info); HailData.saveApps(); updateCurrentList() },
                getString(if (info.whitelisted) R.string.action_remove_whitelist else R.string.action_whitelist) to { info.whitelisted = !info.whitelisted; ensureInCheckedList(info); HailData.saveApps(); updateCurrentList() },
                "创建快捷方式" to { HShortcuts.addPinShortcut(info, pkg, info.name, HailApi.getIntentForPackage(HailApi.ACTION_LAUNCH, pkg)) },
                fourthAct
            )
            val tagScroll = android.widget.HorizontalScrollView(activity).apply { isHorizontalScrollBarEnabled = false; layoutParams = android.widget.LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) } }
            val tagRow = android.widget.LinearLayout(activity).apply { orientation = android.widget.LinearLayout.HORIZONTAL }
            HailData.tags.filter { it.second >= 0 }.forEach { (tName, tId) ->
                val chipTv = android.widget.TextView(activity).apply {
                    textSize = 12.5f; setTypeface(null, android.graphics.Typeface.BOLD); setPadding(dp(11), dp(6), dp(11), dp(6))
                    layoutParams = android.widget.LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(6) }
                    fun render() {
                        val active = tId in info.tagIdList
                        text = if (active) "✓ $tName" else tName
                        setTextColor(if (active) pri else onSurf)
                        background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(if (active) androidx.core.graphics.ColorUtils.setAlphaComponent(pri, 34) else cardBg) }
                    }
                    render()
                    setOnClickListener {
                        if (tId in info.tagIdList) { if (info.tagIdList.size > 1) info.tagIdList.remove(tId) } else info.tagIdList.add(tId)
                        ensureInCheckedList(info); HailData.saveApps(); updateCurrentList(); render()
                    }
                }
                tagRow.addView(chipTv)
            }
            tagScroll.addView(tagRow); root.addView(tagScroll)
            val gb = android.widget.LinearLayout(activity).apply { orientation = android.widget.LinearLayout.VERTICAL; setPadding(dp(8), dp(8), dp(8), dp(4)); background = android.graphics.drawable.GradientDrawable().apply { setColor(cardBg); cornerRadius = dp(16).toFloat() }; layoutParams = android.widget.LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) } }
            tools.chunked(2).forEach { pair ->
                val r = android.widget.LinearLayout(activity).apply { layoutParams = android.widget.LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) } }
                pair.forEachIndexed { idx, (lb, act) -> r.addView(android.widget.TextView(activity).apply { text = lb; textSize = 13f; setTextColor(onSurf); gravity = android.view.Gravity.CENTER; setPadding(dp(6), dp(11), dp(6), dp(11)); layoutParams = android.widget.LinearLayout.LayoutParams(0, -2, 1f).apply { if (idx == 0 && pair.size > 1) marginEnd = dp(6) }; val m = android.graphics.drawable.GradientDrawable().apply { setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(onSurf, 14)); cornerRadius = dp(11).toFloat() }; background = android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(rip), m, m); setOnClickListener { dialog.dismiss(); act() } }) }
                gb.addView(r)
            }
            root.addView(gb)
            val rm = android.widget.LinearLayout(activity)
            rm.addView(pill("移出冰镇", errCol, androidx.core.graphics.ColorUtils.setAlphaComponent(errCol, 24), 1f, if (frozen) 8 else 0) { removeCheckedApp(pkg) })
            if (frozen) rm.addView(pill("解冻并移出", errCol, androidx.core.graphics.ColorUtils.setAlphaComponent(errCol, 24), 1.15f, 0) { setListFrozen(false, listOf(info), false); if (!AppManager.isAppFrozen(pkg)) removeCheckedApp(pkg) })
            root.addView(rm)
        }.show()
        return true
    }


    private fun tagDialog(info: AppInfo) {
        val assignable = HailData.tags.filter { it.second >= 0 }
        val checkedItems = BooleanArray(assignable.size) { index -> assignable[index].second in info.tagIdList }
        MaterialAlertDialogBuilder(activity).setTitle(R.string.action_tag_set).setMultiChoiceItems(
            assignable.map { it.first }.toTypedArray(), checkedItems
        ) { _, index, isChecked -> checkedItems[index] = isChecked }
        .setPositiveButton(android.R.string.ok) { _, _ ->
            info.tagIdList.clear()
            checkedItems.forEachIndexed { index, checked -> if (checked) info.tagIdList.add(assignable[index].second) }
            if (info.tagIdList.isEmpty()) info.tagIdList.add(HailData.TAG_DEFAULT)
            ensureInCheckedList(info)
            HailData.saveApps()
            updateCurrentList()
        }.setNegativeButton(R.string.action_tag_add) { _, _ ->
            showTagDialog(listOf(info))
        }.show()
    }

    private fun deselect(update: Boolean = true) {
        selectedList.clear()
        multiselect = false
        if (::pagerAdapter.isInitialized) { PagerAdapter.isMultiSelectMode = false; notifyAllPagers() }
        if (!update) return
        updateCurrentList()
        updateBarTitle()
    }

    private fun onMultiSelect() {
        val d = resources.displayMetrics.density; val dp = { v: Int -> (v * d).toInt() }
        val cardBg = MaterialColors.getColor(requireView(), com.google.android.material.R.attr.colorSurfaceContainerHigh, android.graphics.Color.DKGRAY)
        val onSurf = MaterialColors.getColor(requireView(), com.google.android.material.R.attr.colorOnSurface, android.graphics.Color.WHITE)
        val pri = MaterialColors.getColor(requireView(), androidx.appcompat.R.attr.colorPrimary, android.graphics.Color.CYAN)
        val errCol = MaterialColors.getColor(requireView(), androidx.appcompat.R.attr.colorError, android.graphics.Color.RED)
        val tid = tag?.second ?: HailData.TAG_DEFAULT
        val tagName = tag?.first ?: HailData.defaultTagName
        com.aistra.hail.utils.ActionSheet.create(activity, getString(R.string.msg_selected, selectedList.size.toString())) { root, dialog ->
            fun itemRow(lbl: String, color: Int, bg: Int, bottomDp: Int = 8, fn: () -> Unit) = android.widget.TextView(activity).apply {
                text = lbl; textSize = 14f; setTypeface(null, android.graphics.Typeface.BOLD); setTextColor(color)
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = android.graphics.drawable.GradientDrawable().apply { setColor(bg); cornerRadius = dp(14).toFloat() }
                layoutParams = android.widget.LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(bottomDp) }
                setOnClickListener { dialog.dismiss(); view?.postDelayed({ fn() }, 120L) ?: fn() }
            }
            if (tid != HailData.TAG_DEFAULT && selectedList.isNotEmpty()) {
                root.addView(itemRow("移出当前「$tagName」分组 (${selectedList.size})  ›", pri, androidx.core.graphics.ColorUtils.setAlphaComponent(pri, 24), 10) {
                    val cnt = selectedList.size
                    selectedList.forEach { info ->
                        if (info.tagIdList.remove(tid) && info.tagIdList.isEmpty()) info.tagIdList.add(HailData.TAG_DEFAULT)
                    }
                    HailData.saveApps(); deselect(); HUI.showToast("已将 $cnt 个应用移出「$tagName」")
                })
            }
            val frozenCount = selectedList.count { AppManager.isAppFrozen(it.packageName) }
            root.addView(itemRow("批量移出冰镇 (${selectedList.size}) · 取消纳管", errCol, androidx.core.graphics.ColorUtils.setAlphaComponent(errCol, 22), if (frozenCount > 0) 8 else 10) {
                selectedList.forEach { removeCheckedApp(it.packageName, false) }; HailData.saveApps(); deselect()
            })
            if (frozenCount > 0) {
                root.addView(itemRow("批量解冻并移出冰镇 ($frozenCount 个已冻结)", errCol, androidx.core.graphics.ColorUtils.setAlphaComponent(errCol, 22), 10) {
                    setListFrozen(false, selectedList.toList(), false)
                    selectedList.forEach { if (!AppManager.isAppFrozen(it.packageName)) removeCheckedApp(it.packageName, false) }
                    HailData.saveApps(); deselect()
                })
            }
            root.addView(itemRow("反选当前列表", onSurf, cardBg, 8) {
                val inv = pagerAdapter.currentList.filterNot { it in selectedList }
                selectedList.clear(); selectedList.addAll(inv); notifyAllPagers(); updateBarTitle()
            })
            root.addView(itemRow(getString(R.string.action_export_clipboard), onSurf, cardBg, 0) {
                exportToClipboard(selectedList); deselect()
            })
        }.show()
    }

    private fun triStateTagDialog() {
        val initialStates = Array(HailData.tags.size) { index ->
            val tagId = HailData.tags[index].second
            when (selectedList.count { tagId in it.tagIdList }) {
                selectedList.size -> ToggleableState.On
                0 -> ToggleableState.Off
                else -> ToggleableState.Indeterminate
            }
        }
        val states = mutableStateListOf(*initialStates)
        MaterialAlertDialogBuilder(activity).setTitle(R.string.action_tag_set).setView(ComposeView(activity).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { AppTheme { TriStateTagList(initialStates, states) } }
        }).setNeutralButton("移动至...") { _, _ ->
            val targets = HailData.tags.filter { it.second != tag?.second }
            if (targets.isNotEmpty()) {
                MaterialAlertDialogBuilder(activity).setTitle("移动 ${selectedList.size} 个应用至")
                    .setItems(targets.map { it.first }.toTypedArray()) { _, w ->
                        val destId = targets[w].second
                        selectedList.forEach { tag?.second?.let { cur -> it.tagIdList.remove(cur) }; if (destId !in it.tagIdList) it.tagIdList.add(destId) }
                        HailData.saveApps(); deselect(); updateCurrentList()
                    }.show()
            }
        }.setPositiveButton(android.R.string.ok) { _, _ ->
            selectedList.forEach {
                states.forEachIndexed { index, state ->
                    val tagId = HailData.tags[index].second
                    when (state) {
                        ToggleableState.On -> {
                            if (tagId !in it.tagIdList) it.tagIdList.add(tagId)
                        }

                        ToggleableState.Off -> it.tagIdList.remove(tagId)
                        ToggleableState.Indeterminate -> {}
                    }
                }
                if (it.tagIdList.isEmpty()) removeCheckedApp(it.packageName, false)
            }
            HailData.saveApps()
            deselect()
        }.setNegativeButton(R.string.action_tag_add) { _, _ ->
            showTagDialog(selectedList)
        }.show()
    }

    @Composable
    private fun TriStateTagList(initialStates: Array<ToggleableState>, states: MutableList<ToggleableState>) = Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        HailData.tags.forEachIndexed { index, tag ->
            Row(modifier = Modifier.fillMaxWidth().clickable {
                states[index] = if (initialStates[index] == ToggleableState.Indeterminate) when (states[index]) {
                    ToggleableState.On -> ToggleableState.Off
                    ToggleableState.Off -> ToggleableState.Indeterminate
                    ToggleableState.Indeterminate -> ToggleableState.On
                }
                else if (states[index] == ToggleableState.On) ToggleableState.Off
                else ToggleableState.On
            }.padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                TriStateCheckbox(
                    state = states[index],
                    onClick = null,
                    colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.secondary)
                )
                Spacer(modifier = Modifier.width(24.dp))
                Text(
                    text = tag.first,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
    }

    private fun launchApp(packageName: String) {
        FrecencyManager.recordLaunch(packageName)
        val wasFrozen = AppManager.isAppFrozen(packageName)
        if (wasFrozen && AppManager.setAppFrozen(packageName, false)) {
            if (HailData.defaultTempUnfreezeOnLaunch) {
                HailData.addTempUnfrozenPkg(packageName)
                app.setAutoFreezeService(); (activity as? com.aistra.hail.ui.main.MainActivity)?.refreshFreezeBadge()
            }
            updateCurrentList()
        }
        if (HailData.workingMode == HailData.MODE_ISLAND_HIDE) {
            HIsland.ensureLaunchIntentExists(packageName)
        }
        app.packageManager.getLaunchIntentForPackage(packageName)?.let {
            HShortcuts.addDynamicShortcut(packageName)
            startActivity(it)
        } ?: HUI.showToast(R.string.activity_not_found)
    }

    private fun setListFrozen(
        frozen: Boolean, list: List<AppInfo> = HailData.checkedList, updateList: Boolean = true, showToast: Boolean = true
    ) {
        if (HailData.workingMode == HailData.MODE_DEFAULT) {
            MaterialAlertDialogBuilder(activity).setMessage(R.string.msg_guide)
                .setPositiveButton(android.R.string.ok, null).show()
            return
        } else if (HailData.workingMode == HailData.MODE_SHIZUKU_HIDE) {
            runCatching { HShizuku.isRoot }.onSuccess {
                if (!it) {
                    MaterialAlertDialogBuilder(activity).setMessage(R.string.shizuku_hide_adb)
                        .setPositiveButton(android.R.string.ok, null).show()
                    return
                }
            }
        }
        val filtered = list.filter { AppManager.isAppFrozen(it.packageName) != frozen }
        when (val result = AppManager.setListFrozen(frozen, *filtered.toTypedArray())) {
            null -> HUI.showToast(R.string.permission_denied)
            else -> {
                if (updateList) updateCurrentList()
                if (showToast) HUI.showToast(if (frozen) R.string.msg_freeze else R.string.msg_unfreeze, result)
            }
        }
    }

    fun showTagDialog(list: List<AppInfo>? = null) {
        val tabLayout = tabs ?: return  // The view has been destroyed; return directly.
        val homeAdapter = adapter ?: return

        val binding = DialogInputBinding.inflate(layoutInflater)
        binding.inputLayout.setHint(R.string.tag)
        list ?: binding.editText.setText(tag?.first ?: "")
        MaterialAlertDialogBuilder(activity).setTitle(if (list != null) R.string.action_tag_add else R.string.action_tag_set)
            .setView(binding.root).setPositiveButton(android.R.string.ok) { _, _ ->
                val tagName = binding.editText.text.toString().trim()
                val tagId = HailData.nextCustomTagId()
                if (tagName.isBlank() || HailData.tags.any { it.first == tagName }) return@setPositiveButton
                if (list != null) { // Add tag
                    HailData.tags.add(tagName to tagId)
                    homeAdapter.notifyItemInserted(homeAdapter.itemCount - 1)
                    if (globalSearchQuery.isEmpty() && tabLayout.tabCount == 2) tabLayout.isVisible = true
                    if (list == selectedList) triStateTagDialog() else tagDialog(list.first())
                } else { // Rename tag (keep original tagId intact)
                    val position = tabLayout.selectedTabPosition
                    val oldTagId = HailData.tags[position].second
                    HailData.tags[position] = tagName to oldTagId
                    tabLayout.getTabAt(position)?.text = tagName
                    homeAdapter.notifyItemChanged(position)
                }
                HailData.saveTags()
            }.apply {
                val position = tabLayout.selectedTabPosition
                if (list != null || (HailData.tags.getOrNull(position)?.second ?: 0) <= 0) return@apply
                setNeutralButton(R.string.action_tag_remove) { _, _ ->
                    val tagIdToRemove = HailData.tags[position].second
                    pagerAdapter.currentList.forEach {
                        if (it.tagIdList.remove(tagIdToRemove) && it.tagIdList.isEmpty()) {
                            removeCheckedApp(it.packageName, false)
                        }
                    }
                    HailData.tags.removeAt(position)
                    homeAdapter.notifyItemRemoved(position)
                    if (tabLayout.tabCount == 1) tabLayout.isVisible = false
                    HailData.saveApps()
                    HailData.saveTags()
                }
            }.show()
    }

    private fun exportToClipboard(list: List<AppInfo>) {
        if (list.isEmpty()) return
        HUI.copyText(if (list.size > 1) JSONArray().run {
            list.forEach { put(it.packageName) }
            toString()
        } else list[0].packageName)
        HUI.showToast(
            R.string.msg_exported, if (list.size > 1) list.size.toString() else list[0].name
        )
    }

    private fun importFromClipboard() = runCatching {
        val str = HUI.pasteText() ?: throw IllegalArgumentException()
        val json = if (str.contains('[')) JSONArray(
            str.substring(
                str.indexOf('[')..str.indexOf(']', str.indexOf('['))
            )
        )
        else JSONArray().put(str)
        var i = 0
        for (index in 0 until json.length()) {
            val pkg = json.getString(index)
            if (HPackages.getApplicationInfoOrNull(pkg) != null && !HailData.isChecked(pkg)) {
                HailData.addCheckedApp(pkg, tag?.second ?: 0, false)
                i++
            }
        }
        if (i > 0) {
            HailData.saveApps()
            updateCurrentList()
        }
        HUI.showToast(getString(R.string.msg_imported, i.toString()))
    }

    private suspend fun importFrozenApp() = withContext(Dispatchers.IO) {
        HPackages.getInstalledApplications().map { it.packageName }
            .filter { AppManager.isAppFrozen(it) && !HailData.isChecked(it) }
            .onEach { HailData.addCheckedApp(it, tag?.second ?: 0, false) }.size
    }

    private fun removeCheckedApp(packageName: String, saveApps: Boolean = true) {
        HailData.removeCheckedApp(packageName, saveApps)
        if (saveApps) updateCurrentList()
    }

    override fun onMenuItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {

            9994 -> {
                com.aistra.hail.app.BackupManager.exportToDownloads(activity).fold(
                    onSuccess = { p -> HUI.showToast("已导出至 $p") },
                    onFailure = { e -> HUI.showToast("导出失败: ${e.message}") }
                )
                return true
            }
            9995 -> {
                com.aistra.hail.app.BackupManager.restoreFromDownloads(activity).fold(
                    onSuccess = { count ->
                        notifyAllPagers()
                        updateCurrentList()
                        HUI.showToast("已从备份恢复 $count 个应用及分组")
                    },
                    onFailure = { e -> HUI.showToast("恢复失败: ${e.message}") }
                )
                return true
            }
            R.id.action_settings -> { androidx.navigation.fragment.NavHostFragment.findNavController(this).navigate(R.id.nav_settings); return true }
        }
        return false
    }

    override fun onPrepareMenu(menu: Menu) {
        super.onPrepareMenu(menu)
        
    }

    override fun onCreateMenu(menu: Menu, inflater: MenuInflater) {
        inflater.inflate(R.menu.menu_home, menu)
    }

    private fun notifyAllPagers() {
        (parentFragment?.childFragmentManager?.fragments?.filterIsInstance<PagerFragment>() ?: listOf(this)).forEach { it.refreshAdapterSafe() }
    }
    private fun refreshAdapterSafe() { if (::pagerAdapter.isInitialized) pagerAdapter.notifyDataSetChanged() }
    fun toggleMultiSelectFromDock(selectAllOnEnter: Boolean = false) {
        if (!::pagerAdapter.isInitialized) return
        if (multiselect && !selectAllOnEnter) {
            deselect()
            return
        }
        val list = pagerAdapter.currentList
        if (list.isEmpty()) {
            HUI.showToast("当前分组暂无可选择的应用")
            return
        }
        multiselect = true
        PagerAdapter.isMultiSelectMode = true
        if (selectAllOnEnter) {
            selectedList.clear()
            selectedList.addAll(list)
        }
        notifyAllPagers()
        updateBarTitle()
    }
    private fun showDockSnackbar(msg: String, len: Int, actTxt: String, act: () -> Unit) {
        val anchor = multiSelectBar?.takeIf { it.visibility == View.VISIBLE } ?: activity.findViewById<View>(R.id.floating_dock)?.takeIf { it.visibility == View.VISIBLE }
        val d = resources.displayMetrics.density
        val bgCol = androidx.core.graphics.ColorUtils.setAlphaComponent(com.aistra.hail.app.ThemeCustomizer.getDockFrostedColor(activity), 244)
        val isDark = androidx.core.graphics.ColorUtils.calculateLuminance(androidx.core.graphics.ColorUtils.setAlphaComponent(bgCol, 255)) < 0.48
        val txtCol = if (isDark) android.graphics.Color.parseColor("#F4F7FA") else android.graphics.Color.parseColor("#1A1D21")
        val priCol = com.google.android.material.color.MaterialColors.getColor(activity, androidx.appcompat.R.attr.colorPrimary, android.graphics.Color.CYAN)
        Snackbar.make(binding.root, msg, len).apply {
            anchor?.let { anchorView = it }
            view.translationY = -14f * d
            view.background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 22f * d
                setColor(bgCol)
                setStroke((1 * d).toInt().coerceAtLeast(1), androidx.core.graphics.ColorUtils.setAlphaComponent(if (isDark) android.graphics.Color.WHITE else android.graphics.Color.BLACK, 64))
            }
            setTextColor(txtCol)
            setActionTextColor(priCol)
            setAction(actTxt) { act() }
        }.show()
    }

    fun resetViewToTop() {
        if (_binding != null) { binding.recyclerView.smoothScrollToPosition(0); updateCurrentList(); updateBarTitle() }
    }
    fun triggerFreezeAction(longPress: Boolean) {
        if (multiselect && selectedList.isNotEmpty() && !longPress) { setListFrozen(true, selectedList.toList(), false); deselect(); return }
        val tid = tag?.second ?: HailData.TAG_DEFAULT
        if (!longPress) {
            val targets = HailData.checkedList.filter { !it.whitelisted && !AppManager.isAppFrozen(it.packageName) }
            if (targets.isEmpty()) { HUI.showToast(getString(R.string.msg_freeze, "0")); return }
            setListFrozen(true, targets, showToast = false)
            val frozenNow = targets.filter { AppManager.isAppFrozen(it.packageName) }
            if (frozenNow.isNotEmpty() && _binding != null) {
                showDockSnackbar(getString(R.string.msg_freeze, frozenNow.size.toString()), Snackbar.LENGTH_LONG, getString(R.string.action_undo)) { setListFrozen(false, frozenNow) }
            }
            return
        }
        if (tid != HailData.TAG_DEFAULT) {
            val t = HailData.checkedList.filter { tid in it.tagIdList && !it.whitelisted }
            if (t.isEmpty()) HUI.showToast("当前分组无可冻结应用") else setListFrozen(true, t)
        } else com.aistra.hail.utils.ActionSheet.showList(requireContext(), "快捷冻结操作", listOf(
            "冻结全部常规应用" to { setListFrozen(true, HailData.checkedList.filterNot { it.whitelisted }) },
            "解冻全部应用" to { setListFrozen(false, HailData.checkedList) },
            "冻结当前可见列表" to { setListFrozen(true, pagerAdapter.currentList.filterNot { it.whitelisted }) }
        ))
    }
    override fun onDestroyView() {
        activity?.fab?.setOnClickListener(null)
        activity?.fab?.setOnLongClickListener(null)
        loadListJob?.cancel()
        pagerAdapter.onDestroy()
        multiSelectBar = null
        super.onDestroyView()
        _binding = null
    }
}
