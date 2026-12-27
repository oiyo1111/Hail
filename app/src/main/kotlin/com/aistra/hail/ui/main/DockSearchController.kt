package com.aistra.hail.ui.main

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import com.aistra.hail.R
import com.aistra.hail.app.DesignTokens
import com.aistra.hail.app.HailData
import com.aistra.hail.app.ThemeCustomizer
import com.aistra.hail.ui.home.PagerFragment
import com.aistra.hail.utils.HUI
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors

class DockSearchController(
    private val activity: MainActivity,
    private val floatingDock: View,
    private val dockButtons: List<View>,
    private val isOnHomePage: () -> Boolean,
    private val onSearchStateChanged: (Boolean) -> Unit,
    private val pagerProvider: () -> PagerFragment?
) {
    private var searchCapsule: MaterialCardView? = null
    private var inputView: EditText? = null

    val backCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() { dismiss() }
    }

    init { activity.onBackPressedDispatcher.addCallback(activity, backCallback) }

    fun toggleOrShow() {
        val parent = floatingDock.parent as? ConstraintLayout ?: return
        val dp = activity.resources.displayMetrics.density
        val cap = searchCapsule ?: buildCapsule(parent, dp).also { searchCapsule = it }
        onSearchStateChanged(true)
        cap.setCardBackgroundColor(ThemeCustomizer.getDockFrostedColor(activity))
        floatingDock.visibility = View.GONE
        cap.alpha = 0f; cap.scaleX = 0.94f; cap.scaleY = 0.94f; cap.translationY = 16f * dp
        cap.visibility = View.VISIBLE
        ViewCompat.requestApplyInsets(cap)
        cap.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
            .setDuration(DesignTokens.DURATION_SHEET_MS)
            .setInterpolator(FastOutSlowInInterpolator()).start()
        backCallback.isEnabled = true

        inputView?.let { ed ->
            ed.inputType = if (HailData.nineKeySearch) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_TEXT
            ed.requestFocus()
            ed.postDelayed({
                (activity.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)
                    ?.showSoftInput(ed, 0)
            }, 60L)
        }
    }

    fun dismiss() {
        if (!backCallback.isEnabled) return
        onSearchStateChanged(false)
        backCallback.isEnabled = false
        inputView?.let { ed ->
            ed.setText("")
            PagerFragment.globalSearchQuery = ""
            PagerFragment.filterUnfrozenOnly = false
            pagerProvider()?.updateCurrentList()
            (activity.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)
                ?.hideSoftInputFromWindow(ed.windowToken, 0)
        }
        searchCapsule?.let { cap ->
            cap.animate().alpha(0f).scaleX(0.95f).scaleY(0.95f).setDuration(140L).withEndAction {
                cap.visibility = View.GONE
                if (isOnHomePage()) {
                    floatingDock.visibility = View.VISIBLE
                    dockButtons.forEach { it.isEnabled = true }
                }
            }.start()
        }
    }

    private fun buildCapsule(parent: ConstraintLayout, dp: Float): MaterialCardView {
        val primaryC = MaterialColors.getColor(activity, androidx.appcompat.R.attr.colorPrimary, Color.CYAN)
        val onSurfC = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.WHITE)
        return MaterialCardView(activity).apply {
            id = View.generateViewId(); radius = DesignTokens.RADIUS_SHEET_DP * dp; cardElevation = 2f * dp; elevation = 8f * dp
            strokeWidth = (1f * dp).toInt().coerceAtLeast(1); strokeColor = ColorUtils.setAlphaComponent(onSurfC, 36)
            val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding((10 * dp).toInt(), (8 * dp).toInt(), (10 * dp).toInt(), (6 * dp).toInt()) }
            val chips = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; setPadding((6 * dp).toInt(), 0, (6 * dp).toInt(), (4 * dp).toInt()) }
            val badge = TextView(context).apply {
                textSize = 11f; setTextColor(primaryC); visibility = View.GONE; setPadding((6 * dp).toInt(), (2 * dp).toInt(), (6 * dp).toInt(), (2 * dp).toInt())
                background = GradientDrawable().apply { cornerRadius = 10f * dp; setColor(ColorUtils.setAlphaComponent(primaryC, 28)) }
            }
            val input = EditText(context).apply {
                hint = activity.getString(R.string.action_search); background = null; isSingleLine = true; textSize = 15f
                setTextColor(onSurfC); setHintTextColor(ColorUtils.setAlphaComponent(onSurfC, 140))
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins((6 * dp).toInt(), 0, (6 * dp).toInt(), 0) }
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
                    override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) { PagerFragment.globalSearchQuery = s?.toString().orEmpty(); pagerProvider()?.updateCurrentList() }
                    override fun afterTextChanged(s: Editable?) {
                        postDelayed({
                            val q = PagerFragment.globalSearchQuery; val n = pagerProvider()?.getFilteredCount() ?: 0
                            badge.visibility = if (q.isNotEmpty() || PagerFragment.filterUnfrozenOnly) View.VISIBLE else View.GONE
                            badge.text = "${n}项"
                        }, 120L)
                    }
                })
            }.also { inputView = it }
            val onPrimaryC = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnPrimary, Color.WHITE)
        fun chip(txt: String, get: () -> Boolean, set: (Boolean) -> Unit) = TextView(context).apply {
            textSize = 12f; typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding((11 * dp).toInt(), (5 * dp).toInt(), (11 * dp).toInt(), (5 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginEnd = (7 * dp).toInt() }
            fun draw() {
                val on = get(); text = if (on) "✓ $txt" else txt
                setTextColor(if (on) onPrimaryC else ColorUtils.setAlphaComponent(onSurfC, 190))
                background = GradientDrawable().apply {
                    cornerRadius = 12f * dp
                    setColor(if (on) primaryC else ColorUtils.setAlphaComponent(onSurfC, 22))
                }
            }
            draw(); HUI.bindPressScale(this, 0.94f); setOnClickListener { set(!get()); draw(); pagerProvider()?.updateCurrentList() }
        }
        chips.addView(chip(activity.getString(R.string.fuzzy_search), { HailData.fuzzySearch }) { HailData.sp.edit().putBoolean(HailData.FUZZY_SEARCH, it).apply() })
            chips.addView(chip(activity.getString(R.string.nine_key), { HailData.nineKeySearch }) { HailData.sp.edit().putBoolean(HailData.NINE_KEY_SEARCH, it).apply(); input.inputType = if (it) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_TEXT; input.setSelection(input.text?.length ?: 0) })
            chips.addView(chip("仅看运行中", { PagerFragment.filterUnfrozenOnly }) { PagerFragment.filterUnfrozenOnly = it })
            val backBtn = TextView(context).apply { text = "←"; textSize = 18f; setTextColor(onSurfC); gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams((36 * dp).toInt(), (36 * dp).toInt()); HUI.bindPressScale(this, 0.88f); setOnClickListener { dismiss() } }
            val clearBtn = TextView(context).apply { text = "✕"; textSize = 15f; setTextColor(onSurfC); gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams((36 * dp).toInt(), (36 * dp).toInt()); HUI.bindPressScale(this, 0.88f); setOnClickListener { if (input.text.isNotEmpty()) input.setText("") else dismiss() } }
            input.background = null
            input.setPadding((6 * dp).toInt(), (8 * dp).toInt(), (6 * dp).toInt(), (8 * dp).toInt())
            input.imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
            input.setOnEditorActionListener { _, actionId, _ ->
                if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH && pagerProvider()?.launchSingleSearchMatch() == true) { dismiss(); true } else false
            }
            val matchTag = TextView(context).apply {
                textSize = 11.5f; setTextColor(primaryC); visibility = View.GONE
                setPadding((8 * dp).toInt(), (3 * dp).toInt(), (8 * dp).toInt(), (3 * dp).toInt())
                background = GradientDrawable().apply { cornerRadius = 10f * dp; setColor(ColorUtils.setAlphaComponent(primaryC, 24)) }
                layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginEnd = (4 * dp).toInt() }
            }
            pagerProvider()?.onSearchCountChanged = { cnt ->
                if (cnt >= 0) { matchTag.text = "匹配 $cnt 项"; matchTag.visibility = View.VISIBLE } else { matchTag.visibility = View.GONE }
            }
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; addView(backBtn); addView(input); addView(matchTag); addView(badge); addView(clearBtn) }
            box.addView(chips); box.addView(row); addView(box)
            val baseLp = floatingDock.layoutParams as? ViewGroup.MarginLayoutParams
            val lp = ConstraintLayout.LayoutParams(0, -2).apply { startToStart = ConstraintLayout.LayoutParams.PARENT_ID; endToEnd = ConstraintLayout.LayoutParams.PARENT_ID; bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID; setMargins((20 * dp).toInt(), 0, (20 * dp).toInt(), baseLp?.bottomMargin ?: (20 * dp).toInt()) }
            ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
                val imeBottom = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
                val sysBottom = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom
                val dockOffset = if (imeBottom == 0 && floatingDock.visibility == View.VISIBLE) (floatingDock.height.takeIf { it > 0 } ?: (62 * dp).toInt()) + (10 * dp).toInt() else 0
                (v.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin = maxOf(imeBottom, sysBottom) + dockOffset + (12 * dp).toInt()
                v.requestLayout(); insets
            }
            parent.addView(this, lp)
        }
    }
}
