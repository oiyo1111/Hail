package com.aistra.hail.ui.apps

import android.content.pm.ApplicationInfo
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.*
import android.widget.*
import androidx.core.graphics.ColorUtils
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.NavHostFragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.aistra.hail.R
import com.aistra.hail.app.HailData
import com.aistra.hail.ui.home.*
import com.aistra.hail.ui.main.MainActivity
import com.aistra.hail.utils.ActionSheet
import com.google.android.material.bottomsheet.*
import com.google.android.material.color.MaterialColors
import kotlinx.coroutines.launch
import kotlin.math.abs

object AppsPickerSheet {
    fun show(activity: MainActivity, targetTagId: Int = HailData.TAG_DEFAULT) {
        val targetTagName = if (targetTagId != HailData.TAG_DEFAULT) HailData.tags.find { it.second == targetTagId }?.first else null
        val dialog = BottomSheetDialog(activity)
        val dp = activity.resources.displayMetrics.density
        fun Int.dp() = (this * dp + 0.5f).toInt()

        val bgSurface = com.aistra.hail.app.ThemeCustomizer.getSurfaceColor(activity)
        val bgPill = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurfaceContainer, 0xFFF0F1F5.toInt())
        val bgSelected = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSecondaryContainer, 0xFFDCE4F9.toInt())
        val onSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.BLACK)
        val onSurfaceVar = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.DKGRAY)
        val onSelected = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSecondaryContainer, Color.BLACK)
        val outline = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOutlineVariant, Color.GRAY)

        var showSystem = false; var statusFilter = 0; var queryText = ""
        var entries = com.aistra.hail.app.AppRepository.cachedEntries
        var filtered: List<ApplicationInfo> = emptyList(); var pendingSave = false
        val adapter = AppsAdapter().apply {
            alwaysShowSnowflake = true; highlightSelection = true; targetTagId = this@AppsPickerSheet.run { targetTagId }
            preloadedMeta = com.aistra.hail.app.AppRepository.metaMap
        }

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL; setPadding(16.dp(), 10.dp(), 16.dp(), 0)
            background = GradientDrawable().apply {
                setColor(bgSurface); setStroke(1, ColorUtils.setAlphaComponent(outline, 42))
                val r = 24.dp().toFloat(); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            }
        }
        dialog.window?.let { w ->
            w.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.setBackgroundColor(Color.TRANSPARENT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND); w.attributes = w.attributes.apply { blurBehindRadius = 48 }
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
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 10.dp() }
        }
        header.addView(titleView)
        header.addView(ImageView(activity).apply {
            setImageResource(R.drawable.ic_outline_search); imageTintList = android.content.res.ColorStateList.valueOf(onSurfaceVar)
            setPadding(7.dp(), 7.dp(), 7.dp(), 7.dp())
            layoutParams = LinearLayout.LayoutParams(36.dp(), 36.dp()).apply { marginEnd = 4.dp() }
            setOnClickListener {
                val show = searchBox.visibility != View.VISIBLE; searchBox.visibility = if (show) View.VISIBLE else View.GONE
                if (!show) searchBox.setText("") else { searchBox.requestFocus(); searchBox.postDelayed({ (activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager)?.showSoftInput(searchBox, 0) }, 60L) }
            }
        })
        header.addView(TextView(activity).apply {
            text = "✕"; textSize = 18f; gravity = Gravity.CENTER; setTextColor(onSurfaceVar)
            layoutParams = LinearLayout.LayoutParams(36.dp(), 36.dp()); setOnClickListener { dialog.dismiss() }
        })
        root.addView(header); root.addView(searchBox)
        val filterRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 8.dp() }
        }
        val segWrap = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL; setPadding(3.dp(), 3.dp(), 3.dp(), 3.dp())
            background = GradientDrawable().apply { setColor(bgPill); cornerRadius = 20.dp().toFloat() }
        }
        val tabUser = TextView(activity).apply { text = "用户应用"; textSize = 13f; setPadding(14.dp(), 6.dp(), 14.dp(), 6.dp()) }
        val tabSys = TextView(activity).apply { text = "系统应用"; textSize = 13f; setPadding(14.dp(), 6.dp(), 14.dp(), 6.dp()) }
        segWrap.addView(tabUser); segWrap.addView(tabSys)

        val statusBtn = TextView(activity).apply {
            text = "全部状态 ▾"; textSize = 13f; setTextColor(onSurface); setPadding(14.dp(), 6.dp(), 14.dp(), 6.dp())
            background = GradientDrawable().apply { setColor(bgPill); cornerRadius = 20.dp().toFloat() }
        }
        filterRow.addView(segWrap); filterRow.addView(View(activity).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) }); filterRow.addView(statusBtn)
        root.addView(filterRow)

        val batchRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 8.dp() }
        }
        fun chip(label: String) = TextView(activity).apply {
            text = label; textSize = 12f; setTextColor(onSurface); setPadding(11.dp(), 5.dp(), 11.dp(), 5.dp())
            background = GradientDrawable().apply { setColor(bgPill); setStroke(1, ColorUtils.setAlphaComponent(outline, 55)); cornerRadius = 16.dp().toFloat() }
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginEnd = 6.dp() }
        }
        val btnAll = chip("全选"); val btnInv = chip("反选"); val btnRange = chip("区间连选")
        val tip = TextView(activity).apply {
            text = "右侧滑选 / 长按拖选"; textSize = 11f; setTextColor(ColorUtils.setAlphaComponent(onSurfaceVar, 175))
            gravity = Gravity.END; layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        batchRow.addView(btnAll); batchRow.addView(btnInv); batchRow.addView(btnRange); batchRow.addView(tip)
        root.addView(batchRow)

        fun isItemSelected(pkg: String) = adapter.isPkgSelected(pkg)
        fun updateTitle() {
            val prefix = if (targetTagName != null) "添加到「$targetTagName」" else "应用"
            if (filtered.isEmpty()) { titleView.text = prefix; btnAll.text = "全选"; return }
            val sel = filtered.count { isItemSelected(it.packageName) }
            titleView.text = "$prefix ($sel/${filtered.size})"
            btnAll.text = if (sel == filtered.size) "取消全选" else "全选"
        }
        fun setChecked(pkg: String, checked: Boolean, saveNow: Boolean = false) {
            if (isItemSelected(pkg) == checked) return
            if (targetTagId == HailData.TAG_DEFAULT) {
                if (checked) HailData.addCheckedApp(pkg, HailData.TAG_DEFAULT, saveNow)
                else HailData.removeCheckedApp(pkg, saveNow)
            } else {
                val existing = HailData.checkedList.find { it.packageName == pkg }
                if (checked) {
                    if (existing == null) HailData.addCheckedApp(pkg, targetTagId, false)
                    else {
                        if (existing.tagIdList.size == 1 && existing.tagIdList[0] == HailData.TAG_DEFAULT) existing.tagIdList.clear()
                        if (targetTagId !in existing.tagIdList) existing.tagIdList.add(targetTagId)
                    }
                } else if (existing != null) {
                    existing.tagIdList.remove(targetTagId)
                    if (existing.tagIdList.isEmpty()) existing.tagIdList.add(HailData.TAG_DEFAULT)
                }
                if (saveNow) HailData.saveApps()
            }
            if (!saveNow) pendingSave = true
        }
        fun flushSave() { if (pendingSave) { pendingSave = false; HailData.saveApps() } }

        fun refreshFilterUI() {
            tabUser.background = GradientDrawable().apply { setColor(if (!showSystem) bgSelected else Color.TRANSPARENT); cornerRadius = 18.dp().toFloat() }
            tabSys.background = GradientDrawable().apply { setColor(if (showSystem) bgSelected else Color.TRANSPARENT); cornerRadius = 18.dp().toFloat() }
            tabUser.setTextColor(if (!showSystem) onSelected else onSurfaceVar); tabSys.setTextColor(if (showSystem) onSelected else onSurfaceVar)
            statusBtn.text = when (statusFilter) { 1 -> "已冻结 ▾"; 2 -> "未冻结 ▾"; else -> "全部状态 ▾" }
            val q = queryText.trim().lowercase()
            filtered = entries.filter {
                (showSystem == it.isSystem) && (statusFilter != 1 || it.frozen) && (statusFilter != 2 || !it.frozen) &&
                (q.isEmpty() || it.pkgLow.contains(q) || it.labelLow.contains(q))
            }.map { it.info }
            updateTitle(); adapter.submitList(filtered)
        }

        btnAll.setOnClickListener {
            if (filtered.isEmpty()) return@setOnClickListener
            val target = !filtered.all { isItemSelected(it.packageName) }
            filtered.forEach { setChecked(it.packageName, target, false) }
            flushSave(); adapter.notifyDataSetChanged(); updateTitle()
        }
        btnInv.setOnClickListener {
            if (filtered.isEmpty()) return@setOnClickListener
            filtered.forEach { setChecked(it.packageName, !isItemSelected(it.packageName), false) }
            flushSave(); adapter.notifyDataSetChanged(); updateTitle()
        }
        btnRange.setOnClickListener {
            val first = filtered.indexOfFirst { isItemSelected(it.packageName) }
            val last = filtered.indexOfLast { isItemSelected(it.packageName) }
            if (first == -1 || first == last) { Toast.makeText(activity, "请先勾选区间首尾两项应用", Toast.LENGTH_SHORT).show(); return@setOnClickListener }
            for (i in first..last) setChecked(filtered[i].packageName, true, false)
            flushSave(); adapter.notifyItemRangeChanged(first, last - first + 1, AppsAdapter.PAYLOAD_SELECT); updateTitle()
        }
        tabUser.setOnClickListener { if (showSystem) { showSystem = false; refreshFilterUI() } }
        tabSys.setOnClickListener {
            if (!showSystem) {
                val prefs = androidx.preference.PreferenceManager.getDefaultSharedPreferences(activity)
                if (prefs.getBoolean("skip_sys_app_warn", false)) { showSystem = true; refreshFilterUI() }
                else {
                    val cb = CheckBox(activity).apply { text = "不再显示此提醒"; setPadding(8.dp(), 8.dp(), 8.dp(), 0) }
                    val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; setPadding(22.dp(), 8.dp(), 22.dp(), 0); addView(cb) }
                    com.google.android.material.dialog.MaterialAlertDialogBuilder(activity)
                        .setTitle("系统应用冻结安全提醒").setMessage("系统组件涉及核心服务与硬件驱动，误冻可能导致卡死或无法开机。建议仅操作确认安全的预装应用。")
                        .setView(box).setNegativeButton("取消", null)
                        .setPositiveButton("继续查看") { _, _ -> if (cb.isChecked) prefs.edit().putBoolean("skip_sys_app_warn", true).apply(); showSystem = true; refreshFilterUI() }.show()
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
            this.adapter = adapter; layoutParams = LinearLayout.LayoutParams(-1, (activity.resources.displayMetrics.heightPixels * 0.74f).toInt())
        }
        val slop = ViewConfiguration.get(activity).scaledTouchSlop; val hotW = 68.dp(); val edgeH = 48.dp(); val maxSpd = 18.dp()
        rv.addOnItemTouchListener(object : RecyclerView.OnItemTouchListener {
            var dx0 = 0f; var dy0 = 0f; var lastY = 0f; var hot = false; var dragging = false; var targetState = true
            var startPos = -1; var lastPos = -1; var scrollVel = 0
            val lpRun = Runnable {
                val p = rv.findChildViewUnder(dx0, dy0)?.let { rv.getChildAdapterPosition(it) } ?: -1
                if (p in filtered.indices) {
                    dragging = true; startPos = p; lastPos = p; targetState = !isItemSelected(filtered[p].packageName)
                    setChecked(filtered[p].packageName, targetState, false); adapter.notifyItemChanged(p, AppsAdapter.PAYLOAD_SELECT); updateTitle()
                    rv.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); rv.parent?.requestDisallowInterceptTouchEvent(true)
                }
            }
            val scrollRun = object : Runnable { override fun run() { if (dragging && scrollVel != 0) { rv.scrollBy(0, scrollVel); applyAt(lastY); rv.postOnAnimation(this) } } }
            fun applyTo(pos: Int) {
                if (pos !in filtered.indices || pos == lastPos) return
                var hit = false
                for (i in minOf(lastPos, pos)..maxOf(lastPos, pos)) {
                    val pkg = filtered[i].packageName
                    if (isItemSelected(pkg) != targetState) { setChecked(pkg, targetState, false); adapter.notifyItemChanged(i, AppsAdapter.PAYLOAD_SELECT); hit = true }
                }
                lastPos = pos; if (hit) { updateTitle(); rv.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
            }
            fun applyAt(y: Float) {
                val p = rv.findChildViewUnder(rv.width / 2f, y.coerceIn(1f, (rv.height - 1).coerceAtLeast(1).toFloat()))?.let { rv.getChildAdapterPosition(it) } ?: -1
                if (p >= 0) applyTo(p)
            }
            fun endDrag() { rv.removeCallbacks(lpRun); rv.removeCallbacks(scrollRun); scrollVel = 0; if (dragging) { dragging = false; flushSave() }; hot = false; startPos = -1; lastPos = -1; rv.parent?.requestDisallowInterceptTouchEvent(false) }
            override fun onInterceptTouchEvent(v: RecyclerView, e: MotionEvent): Boolean {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { dx0 = e.x; dy0 = e.y; lastY = e.y; dragging = false; hot = e.x >= v.width - hotW; startPos = v.findChildViewUnder(e.x, e.y)?.let { v.getChildAdapterPosition(it) } ?: -1; if (!hot && startPos >= 0) v.postDelayed(lpRun, 260L) }
                    MotionEvent.ACTION_MOVE -> {
                        if (dragging) return true
                        val dx = abs(e.x - dx0); val dy = abs(e.y - dy0)
                        if (hot && dy > slop && dy > dx && startPos in filtered.indices) {
                            dragging = true; lastPos = startPos; targetState = !isItemSelected(filtered[startPos].packageName)
                            setChecked(filtered[startPos].packageName, targetState, false); adapter.notifyItemChanged(startPos, AppsAdapter.PAYLOAD_SELECT); updateTitle()
                            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); v.parent?.requestDisallowInterceptTouchEvent(true); return true
                        }
                        if (dx > slop || dy > slop) v.removeCallbacks(lpRun)
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> endDrag()
                }
                return dragging
            }
            override fun onTouchEvent(v: RecyclerView, e: MotionEvent) {
                when (e.actionMasked) {
                    MotionEvent.ACTION_MOVE -> { lastY = e.y; if (dragging) { applyAt(e.y); val vel = when { e.y < edgeH -> -((edgeH - e.y) / edgeH * maxSpd).toInt().coerceAtLeast(4); e.y > v.height - edgeH -> (((e.y - (v.height - edgeH)) / edgeH) * maxSpd).toInt().coerceAtLeast(4); else -> 0 }; if (vel != 0 && scrollVel == 0) { scrollVel = vel; v.postOnAnimation(scrollRun) } else scrollVel = vel } }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> endDrag()
                }
            }
            override fun onRequestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {}
        })

        adapter.onItemClickListener = object : AppsAdapter.OnItemClickListener { override fun onItemClick(buttonView: CompoundButton) { buttonView.toggle() } }
        adapter.onItemCheckedChangeListener = object : AppsAdapter.OnItemCheckedChangeListener {
            override fun onItemCheckedChange(buttonView: CompoundButton, isChecked: Boolean, packageName: String) {
                setChecked(packageName, isChecked, true); buttonView.post { adapter.notifyDataSetChanged() }; updateTitle()
            }
        }
        root.addView(rv)
        dialog.setOnDismissListener {
            flushSave()
            val navHost = activity.supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as? NavHostFragment
            val homeFrag = navHost?.childFragmentManager?.fragments?.firstOrNull { it is HomeFragment } as? HomeFragment
            homeFrag?.childFragmentManager?.fragments?.filterIsInstance<PagerFragment>()?.forEach { it.updateCurrentList() }
        }
        dialog.setContentView(root); dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED; dialog.behavior.skipCollapsed = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) { dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND); dialog.window?.attributes?.blurBehindRadius = 24 }
        if (entries.isNotEmpty()) refreshFilterUI(); dialog.show()
        activity.lifecycleScope.launch {
            val fresh = com.aistra.hail.app.AppRepository.refreshNow()
            if (fresh != entries) { entries = fresh; adapter.preloadedMeta = com.aistra.hail.app.AppRepository.metaMap; refreshFilterUI() }
        }
    }
}
