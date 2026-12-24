package com.aistra.hail.ui.home

import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.*
import android.widget.EditText
import androidx.appcompat.widget.SearchView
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
import com.aistra.hail.app.HailApi.addTag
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
    private var query: String = String()
    private var collapseLowFreq: Boolean = false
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
    private val tag: Pair<String, Int>? get() = tabs?.let { HailData.tags.getOrNull(it.selectedTabPosition) }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        val menuHost = requireActivity() as MenuHost
        menuHost.addMenuProvider(this, viewLifecycleOwner, Lifecycle.State.RESUMED)
        _binding = FragmentPagerBinding.inflate(inflater, container, false)
        pagerAdapter = PagerAdapter(selectedList).apply {
            onItemClickListener = this@PagerFragment
            onItemLongClickListener = this@PagerFragment
        }
        binding.recyclerView.run {
            layoutManager = GridLayoutManager(
                activity, resources.getInteger(
                    if (HailData.compactIcon) R.integer.home_span_compact else R.integer.home_span
                )
            )
            adapter = pagerAdapter
            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                    super.onScrollStateChanged(recyclerView, newState)
                    when (newState) {
                        RecyclerView.SCROLL_STATE_IDLE -> activity.fab.run {
                            postDelayed({ if (tag != null) show() }, 1000)
                        }

                        RecyclerView.SCROLL_STATE_DRAGGING -> activity.fab.hide()
                    }
                }
            })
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
                                if (!longPressTriggered && (multiselect || holdTime >= 150L)) {
                                    val pos = rv.getChildAdapterPosition(v)
                                    val info = pagerAdapter.currentList.getOrNull(pos) ?: return false
                                    val pkgs = if (multiselect && selectedList.isNotEmpty()) {
                                        (if (info in selectedList) selectedList else selectedList + info).joinToString(",") { it.packageName }
                                    } else info.packageName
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
        (binding.recyclerView.layoutManager as? GridLayoutManager)?.spanCount = resources.getInteger(
            if (HailData.compactIcon) R.integer.home_span_compact else R.integer.home_span
        )
        pagerAdapter.notifyDataSetChanged()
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
        if (multiselect) activity.fab.hide() else activity.fab.show()
    }

    private fun updateCurrentList() {
        val currentQuery = query
        loadListJob?.cancel()
        loadListJob = viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val checkedMap = HailData.checkedList.associateBy { it.packageName }
            val sourceList: List<AppInfo> = when {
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
                    .thenByDescending { FrecencyManager.getScore(it.packageName) }
                    .thenComparing(NameComparator)
            )

            withContext(Dispatchers.Main) {
                if (_binding == null) return@withContext
                binding.empty.isVisible = resultList.isEmpty()
                val freqList = resultList.filter { FrecencyManager.isFrequent(it.packageName, it.pinned) }
                val lowList = resultList.filterNot { FrecencyManager.isFrequent(it.packageName, it.pinned) }
                val displayList = if (freqList.isNotEmpty() && lowList.isNotEmpty() && collapseLowFreq) freqList + lowList.take(1) else resultList
                pagerAdapter.showLowFreqBannerPkg = if (freqList.isNotEmpty() && lowList.isNotEmpty()) lowList.first().packageName else null
                pagerAdapter.lowFreqCollapsed = collapseLowFreq
                pagerAdapter.submitList(displayList)
                app.setAutoFreezeService()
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
        val card = com.google.android.material.card.MaterialCardView(ctx).apply {
            radius = 24f * dp
            cardElevation = 4f * dp
            setCardBackgroundColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorSecondaryContainer))
            strokeWidth = 0
            visibility = View.GONE
        }
        val row = android.widget.LinearLayout(ctx).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding((10 * dp).toInt(), (4 * dp).toInt(), (10 * dp).toInt(), (4 * dp).toInt())
        }
        val btnTag = com.google.android.material.button.MaterialButton(
            ctx, null, androidx.appcompat.R.attr.borderlessButtonStyle
        ).apply {
            text = "批量分组"
            setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSecondaryContainer))
            setOnClickListener { if (selectedList.isNotEmpty()) triStateTagDialog() }
        }
        val btnMore = com.google.android.material.button.MaterialButton(
            ctx, null, androidx.appcompat.R.attr.borderlessButtonStyle
        ).apply {
            text = "更多操作"
            setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSecondaryContainer))
            setOnClickListener { if (selectedList.isNotEmpty()) onMultiSelect() }
        }
        val btnFreeze = com.google.android.material.button.MaterialButton(
            ctx, null, androidx.appcompat.R.attr.borderlessButtonStyle
        ).apply {
            text = "冻结"
            setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSecondaryContainer))
            setOnClickListener {
                if (selectedList.isNotEmpty()) {
                    setListFrozen(true, selectedList.toList(), false)
                    deselect()
                }
            }
        }
        row.addView(btnTag)
        row.addView(btnFreeze)
        row.addView(btnMore)
        card.addView(row)
        val lp = android.widget.FrameLayout.LayoutParams(
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
            android.view.Gravity.BOTTOM or android.view.Gravity.START
        ).apply {
            setMargins((16 * dp).toInt(), 0, (16 * dp).toInt(), (20 * dp).toInt())
        }
        (binding.root as? android.view.ViewGroup)?.addView(card, lp)
        multiSelectBar = card
        return card
    }

    private fun updateBarTitle() {
        activity.supportActionBar?.title = when {
            multiselect -> getString(R.string.msg_selected, selectedList.size.toString())
            else -> getString(R.string.app_name)
        }
        if (_binding != null) {
            val bar = ensureMultiSelectBar()
            val showBar = multiselect && selectedList.isNotEmpty()
            bar.isVisible = showBar
            if (showBar) activity.fab.hide() else activity.fab.show()
        }
    }

    override fun onItemClick(info: AppInfo) {
        if (!multiselect && info.packageName == pagerAdapter.showLowFreqBannerPkg && collapseLowFreq) { collapseLowFreq = false; updateCurrentList(); return }
        if (multiselect) {
            if (info in selectedList) selectedList.remove(info)
            else selectedList.add(info)
            updateCurrentList()
            updateBarTitle()
            return
        }
        if (info.applicationInfo == null) {
            Snackbar.make(activity.fab, R.string.app_not_installed, Snackbar.LENGTH_LONG)
                .setAction(R.string.action_remove_home) { removeCheckedApp(info.packageName) }.show()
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
        val pkg = info.packageName
        val frozen = AppManager.isAppFrozen(pkg)
        val action = getString(if (frozen) R.string.action_unfreeze else R.string.action_freeze)
        val actions = mutableListOf<Pair<String, () -> Unit>>()
        if (pkg in HailData.getTempUnfrozenPkgs()) {
            actions.add("取消临时（保持常驻）" to {
                HailData.removeTempUnfrozenPkg(pkg)
                updateCurrentList()
                HUI.showToast("已取消临时状态，熄屏不再自动冻回")
            })
        }
        actions.addAll(listOf(
            getString(R.string.action_launch) to { launchApp(pkg) },
            "临时打开（熄屏自动冻回）" to {
                HailData.addTempUnfrozenPkg(pkg)
                app.setAutoFreezeService()
                launchApp(pkg)
            },
            "临时打开（15分钟后冻回）" to {
                HWork.setDeferredFrozen(pkg, true, 15L)
                launchApp(pkg)
            },
            "临时打开（30分钟后冻回）" to {
                HWork.setDeferredFrozen(pkg, true, 30L)
                launchApp(pkg)
            },
            action to {
                if (!frozen) HailData.removeTempUnfrozenPkg(pkg)
                setListFrozen(!frozen, listOf(info))
            },
            getString(R.string.action_deferred_task) to {
                val values = resources.getIntArray(R.array.deferred_task_values)
                com.aistra.hail.utils.ActionSheet.showList(activity, getString(R.string.action_deferred_task), values.map { v ->
                    resources.getQuantityString(R.plurals.deferred_task_entry, v, v) to {
                        HWork.setDeferredFrozen(pkg, !frozen, v.toLong())
                        Snackbar.make(activity.fab, resources.getQuantityString(R.plurals.msg_deferred_task, v, v, action, info.name), Snackbar.LENGTH_INDEFINITE)
                            .setAction(R.string.action_undo) { HWork.cancelWork(pkg) }.show()
                    }
                })
            },
            getString(if (info.pinned) R.string.action_unpin else R.string.action_pin) to {
                info.pinned = !info.pinned; ensureInCheckedList(info); HailData.saveApps(); updateCurrentList()
            },
            getString(if (info.whitelisted) R.string.action_remove_whitelist else R.string.action_whitelist) to {
                info.whitelisted = !info.whitelisted; ensureInCheckedList(info); HailData.saveApps(); updateCurrentList()
            },
            getString(R.string.action_tag_set) to { tagDialog(info) },
            "创建快捷方式" to {
                tabs?.takeIf { it.tabCount > 1 }?.let {
                    val items = mutableListOf<Pair<String, () -> Unit>>()
                    HailData.tags.forEach { t -> items.add(t.first to { HShortcuts.addPinShortcut(info, pkg, info.name, HailApi.getIntentForPackage(HailApi.ACTION_LAUNCH, pkg).addTag(t.first)) }) }
                    items.add(getString(R.string.action_skip) to { HShortcuts.addPinShortcut(info, pkg, info.name, HailApi.getIntentForPackage(HailApi.ACTION_LAUNCH, pkg)) })
                    com.aistra.hail.utils.ActionSheet.showList(requireActivity(), getString(R.string.action_unfreeze_tag), items)
                } ?: run { HShortcuts.addPinShortcut(info, pkg, info.name, HailApi.getIntentForPackage(HailApi.ACTION_LAUNCH, pkg)) }
            },
            getString(R.string.action_details) to { HUI.startActivity(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, HPackages.packageUri(pkg)) },
            getString(R.string.action_export_clipboard) to { exportToClipboard(listOf(info)) },
            getString(R.string.action_remove_home) to { removeCheckedApp(pkg) }
        ))
        if (frozen) actions.add(getString(R.string.action_unfreeze_remove_home) to {
            setListFrozen(false, listOf(info), false); if (!AppManager.isAppFrozen(pkg)) removeCheckedApp(pkg)
        })
        com.aistra.hail.utils.ActionSheet.showList(activity, info.name.toString(), actions)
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
        }.setNeutralButton(R.string.action_tag_add) { _, _ ->
            showTagDialog(listOf(info))
        }.setNegativeButton(android.R.string.cancel, null).show()
    }

    private fun deselect(update: Boolean = true) {
        selectedList.clear()
        if (!update) return
        updateCurrentList()
        updateBarTitle()
    }

    private fun onMultiSelect() {
        val tid = tag?.second ?: HailData.TAG_DEFAULT
        val sheetItems = mutableListOf<Pair<String, () -> Unit>>(
            getString(R.string.action_freeze) to { setListFrozen(true, selectedList, false); deselect() },
            getString(R.string.action_unfreeze) to { setListFrozen(false, selectedList, false); deselect() },
            getString(R.string.action_tag_set) to { triStateTagDialog() }
        )
        if (tid != HailData.TAG_DEFAULT && selectedList.isNotEmpty()) {
            sheetItems.add("归入默认 (${selectedList.size})" to {
                val targets = selectedList.toList()
                val backup = targets.map { it.packageName to it.tagIdList.toList() }
                targets.forEach { it.tagIdList.clear(); it.tagIdList.add(HailData.TAG_DEFAULT) }
                HailData.saveApps(); deselect(); pagerAdapter.notifyDataSetChanged(); updateCurrentList()
                com.google.android.material.snackbar.Snackbar.make(binding.root, "已将 ${targets.size} 个应用归入默认", com.google.android.material.snackbar.Snackbar.LENGTH_LONG)
                    .setAction(R.string.action_undo) {
                        backup.forEach { (pkg, oldIds) -> HailData.checkedList.find { it.packageName == pkg }?.let { it.tagIdList.clear(); it.tagIdList.addAll(oldIds) } }
                        HailData.saveApps(); pagerAdapter.notifyDataSetChanged(); updateCurrentList()
                    }.show()
            })
        }
        sheetItems.addAll(listOf(
            "反选" to {
                val inv = pagerAdapter.currentList.filterNot { it in selectedList }; selectedList.clear(); selectedList.addAll(inv); pagerAdapter.notifyDataSetChanged(); updateBarTitle(); if (selectedList.isNotEmpty()) onMultiSelect()
            },
            getString(R.string.action_select_all) to {
                selectedList.addAll(pagerAdapter.currentList.filterNot { it in selectedList }); updateCurrentList(); updateBarTitle(); onMultiSelect()
            },
            getString(R.string.action_export_clipboard) to { exportToClipboard(selectedList); deselect() },
            getString(R.string.action_remove_home) to { selectedList.forEach { removeCheckedApp(it.packageName, false) }; HailData.saveApps(); deselect() },
            getString(R.string.action_unfreeze_remove_home) to {
                setListFrozen(false, selectedList, false); selectedList.forEach { if (!AppManager.isAppFrozen(it.packageName)) removeCheckedApp(it.packageName, false) }; HailData.saveApps(); deselect()
            }
        ))
        com.aistra.hail.utils.ActionSheet.showList(activity, getString(R.string.msg_selected, selectedList.size.toString()), sheetItems)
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
        }.setNeutralButton(R.string.action_tag_add) { _, _ ->
            showTagDialog(selectedList)
        }.setNegativeButton(android.R.string.cancel, null).show()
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
                app.setAutoFreezeService()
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
        frozen: Boolean, list: List<AppInfo> = HailData.checkedList, updateList: Boolean = true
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
                HUI.showToast(
                    if (frozen) R.string.msg_freeze else R.string.msg_unfreeze, result
                )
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
                val tagName = binding.editText.text.toString()
                val tagId = tagName.hashCode()
                if (HailData.tags.any { it.first == tagName || it.second == tagId }) return@setPositiveButton
                if (list != null) { // Add tag
                    HailData.tags.add(tagName to tagId)
                    homeAdapter.notifyItemInserted(homeAdapter.itemCount - 1)
                    if (query.isEmpty() && tabLayout.tabCount == 2) tabLayout.isVisible = true
                    if (list == selectedList) triStateTagDialog() else tagDialog(list.first())
                } else { // Rename tag
                    val position = tabLayout.selectedTabPosition
                    val oldTagId = HailData.tags[position].second
                    val isBuiltIn = oldTagId <= 0
                    HailData.tags[position] = tagName to if (isBuiltIn) oldTagId else tagId
                    if (!isBuiltIn) {
                        pagerAdapter.currentList.forEach {
                            val index = it.tagIdList.indexOf(oldTagId)
                            if (index != -1) it.tagIdList[index] = tagId
                        }
                        HailData.saveApps()
                    }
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
            }.setNegativeButton(android.R.string.cancel, null).show()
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

    private fun MenuItem.updateIcon() = icon?.setTint(
        MaterialColors.getColor(
            activity.findViewById(R.id.toolbar),
            if (multiselect) androidx.appcompat.R.attr.colorPrimary else com.google.android.material.R.attr.colorOnSurface
        )
    )

    override fun onMenuItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.action_multiselect -> {
                multiselect = !multiselect
                item.updateIcon()
                if (multiselect) {
                    updateBarTitle()
                    HUI.showToast(R.string.tap_to_select)
                } else deselect()
            }

            9991 -> { collapseLowFreq = !collapseLowFreq; updateCurrentList() }
            R.id.action_freeze_current -> setListFrozen(true, pagerAdapter.currentList.filterNot { it.whitelisted })

            R.id.action_unfreeze_current -> setListFrozen(false, pagerAdapter.currentList)
            R.id.action_freeze_all -> setListFrozen(true, HailData.checkedList.filterNot { it.whitelisted })
            R.id.action_unfreeze_all -> setListFrozen(false)
            R.id.action_freeze_non_whitelisted -> setListFrozen(true, HailData.checkedList.filterNot { it.whitelisted })

            R.id.action_import_clipboard -> importFromClipboard()
            R.id.action_import_frozen -> viewLifecycleOwner.lifecycleScope.launch {
                val size = importFrozenApp()
                if (size > 0) {
                    HailData.saveApps()
                    updateCurrentList()
                }
                HUI.showToast(getString(R.string.msg_imported, size.toString()))
            }

            R.id.action_export_current -> exportToClipboard(pagerAdapter.currentList)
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
                        pagerAdapter.notifyDataSetChanged()
                        updateCurrentList()
                        HUI.showToast("已从备份恢复 $count 个应用及分组")
                    },
                    onFailure = { e -> HUI.showToast("恢复失败: ${e.message}") }
                )
                return true
            }
            9991 -> { collapseLowFreq = !collapseLowFreq; updateCurrentList() }
            R.id.action_freeze_current -> setListFrozen(true, pagerAdapter.currentList.filterNot { it.whitelisted })

            R.id.action_unfreeze_current -> setListFrozen(false, pagerAdapter.currentList)
            R.id.action_freeze_all -> setListFrozen(true, HailData.checkedList.filterNot { it.whitelisted })
            R.id.action_unfreeze_all -> setListFrozen(false)
            R.id.action_freeze_non_whitelisted -> setListFrozen(true, HailData.checkedList.filterNot { it.whitelisted })

            R.id.action_import_clipboard -> importFromClipboard()
            R.id.action_import_frozen -> viewLifecycleOwner.lifecycleScope.launch {
                val size = importFrozenApp()
                if (size > 0) {
                    HailData.saveApps()
                    updateCurrentList()
                }
                HUI.showToast(getString(R.string.msg_imported, size.toString()))
            }

            R.id.action_export_current -> exportToClipboard(pagerAdapter.currentList)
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
                        pagerAdapter.notifyDataSetChanged()
                        updateCurrentList()
                        HUI.showToast("已从备份恢复 $count 个应用及分组")
                    },
                    onFailure = { e -> HUI.showToast("恢复失败: ${e.message}") }
                )
                return true
            }
            9991 -> { collapseLowFreq = !collapseLowFreq; updateCurrentList() }
            R.id.action_freeze_current -> setListFrozen(true, pagerAdapter.currentList.filterNot { it.whitelisted })

            R.id.action_unfreeze_current -> setListFrozen(false, pagerAdapter.currentList)
            R.id.action_freeze_all -> setListFrozen(true, HailData.checkedList.filterNot { it.whitelisted })
            R.id.action_unfreeze_all -> setListFrozen(false)
            R.id.action_freeze_non_whitelisted -> setListFrozen(true, HailData.checkedList.filterNot { it.whitelisted })

            R.id.action_import_clipboard -> importFromClipboard()
            R.id.action_import_frozen -> viewLifecycleOwner.lifecycleScope.launch {
                val size = importFrozenApp()
                if (size > 0) {
                    HailData.saveApps()
                    updateCurrentList()
                }
                HUI.showToast(getString(R.string.msg_imported, size.toString()))
            }

            R.id.action_export_current -> exportToClipboard(pagerAdapter.currentList)
            R.id.action_export_all -> exportToClipboard(HailData.checkedList)
        }
        return false
    }

    override fun onPrepareMenu(menu: Menu) {
        super.onPrepareMenu(menu)
        val tid = tag?.second ?: HailData.TAG_DEFAULT
        val isGlobalPool = false
        menu.findItem(R.id.action_freeze_current)?.isVisible = !isGlobalPool
        menu.findItem(R.id.action_freeze_all)?.isVisible = !isGlobalPool
        menu.findItem(R.id.action_freeze_non_whitelisted)?.isVisible = !isGlobalPool
    }

    override fun onCreateMenu(menu: Menu, inflater: MenuInflater) {
        inflater.inflate(R.menu.menu_home, menu)
        menu.add(0, 9991, 0, "显隐低频")
        val tid = tag?.second ?: HailData.TAG_DEFAULT
        menu.add(0, 9994, 0, "导出备份")
        menu.add(0, 9995, 0, "恢复备份")
        val searchView = menu.findItem(R.id.action_search).actionView as SearchView
        if (HailData.nineKeySearch) {
            val editText = searchView.findViewById<EditText>(androidx.appcompat.R.id.search_src_text)
            editText.inputType = InputType.TYPE_CLASS_PHONE
        }
        searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            private var inited = false
            override fun onQueryTextChange(newText: String): Boolean {
                if (inited) {
                    query = newText
                    tabs?.run {
                        isVisible = query.isEmpty() && tabCount > 1
                    }
                    updateCurrentList()
                } else inited = true
                return true
            }

            override fun onQueryTextSubmit(query: String): Boolean {
                val list = pagerAdapter.currentList
                if (list.size == 1) {
                    launchApp(list[0].packageName)
                    this@PagerFragment.query = String()
                    menu.findItem(R.id.action_search)?.collapseActionView()
                    tabs?.isVisible = (tabs?.tabCount ?: 0) > 1
                    updateCurrentList()
                    return true
                }
                return true
            }
        })
        menu.findItem(R.id.action_multiselect).updateIcon()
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
