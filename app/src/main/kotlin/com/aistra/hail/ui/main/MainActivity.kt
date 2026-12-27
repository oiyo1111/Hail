package com.aistra.hail.ui.main

import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.Menu
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.view.MenuCompat
import androidx.core.view.WindowCompat
import androidx.core.view.isVisible
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.AppBarConfiguration
import androidx.navigation.ui.setupActionBarWithNavController
import com.aistra.hail.R
import com.aistra.hail.app.AppManager
import com.aistra.hail.app.HailData
import com.aistra.hail.databinding.ActivityMainBinding
import com.aistra.hail.extensions.*
import com.aistra.hail.ui.home.HomeFragment
import com.aistra.hail.ui.home.PagerFragment
import com.aistra.hail.utils.*
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton

class MainActivity : AppCompatActivity(), NavController.OnDestinationChangedListener {
    lateinit var fab: ExtendedFloatingActionButton
    lateinit var appbar: AppBarLayout
    private var floatingDockView: View? = null
    private var isDockScrollHidden = false
    private var isSearchActive = false
    fun onHomePageChanged() { (supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as? NavHostFragment)?.childFragmentManager?.fragments?.filterIsInstance<HomeFragment>()?.firstOrNull()?.childFragmentManager?.fragments?.firstOrNull { it.isVisible }?.let { (it as? PagerFragment)?.updateCurrentList() } }
    fun setDockScrollHidden(hidden: Boolean) {
        if (isSearchActive) return
        val dock = floatingDockView ?: return
        if (isDockScrollHidden == hidden && (hidden || dock.visibility == View.VISIBLE)) return
        isDockScrollHidden = hidden
        val ids = intArrayOf(R.id.dock_apps, R.id.dock_search, R.id.dock_freeze, R.id.dock_select, R.id.dock_more)
        ids.forEach { dock.findViewById<View>(it)?.isEnabled = !hidden }
        val dy = if (hidden) 96f * resources.displayMetrics.density else 0f
        val sc = if (hidden) 0.92f else 1f
        dock.animate().cancel()
        if (!hidden && dock.visibility != View.VISIBLE) {
            dock.alpha = 0f
            dock.translationY = 96f * resources.displayMetrics.density
            dock.visibility = View.VISIBLE
        }
        dock.animate().translationY(dy).scaleX(sc).scaleY(sc).alpha(if (hidden) 0f else 1f)
            .setDuration(220L)
            .setInterpolator(androidx.interpolator.view.animation.FastOutSlowInInterpolator())
            .withEndAction { if (hidden && isDockScrollHidden) dock.visibility = View.INVISIBLE }
            .start()
    }
    private var dismissSearchAction: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val binding = initView()
        if (!HailData.biometricLogin || BiometricManager.from(this)
                .canAuthenticate(BIOMETRIC_STRONG or DEVICE_CREDENTIAL) != BiometricManager.BIOMETRIC_SUCCESS
        ) return
        binding.root.isVisible = false
        val biometricPrompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    HUI.showToast(errString)
                    finishAndRemoveTask()
                }
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    binding.root.isVisible = true
                }
            })
        val promptInfo = BiometricPrompt.PromptInfo.Builder().setTitle(getString(R.string.action_biometric))
            .setSubtitle(getString(R.string.msg_biometric)).setAllowedAuthenticators(BIOMETRIC_STRONG or DEVICE_CREDENTIAL)
            .build()
        biometricPrompt.authenticate(promptInfo)
    }

    private fun initView() = ActivityMainBinding.inflate(layoutInflater).apply {
        setContentView(root)
        setSupportActionBar(appBarMain.toolbar)
        fab = appBarMain.fab
        appbar = appBarMain.appBarLayout
        floatingDockView = floatingDock
        com.aistra.hail.app.ThemeCustomizer.syncDockForActivity(this@MainActivity)
        listOf(dockApps, dockSearch, dockFreeze, dockSelect, dockMore).forEach { HUI.bindPressScale(it, 0.90f) }

        val navHostFragment = supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHostFragment.navController
        navController.addOnDestinationChangedListener(this@MainActivity)
        val appBarConfiguration = AppBarConfiguration.Builder(
            R.id.nav_home, R.id.nav_apps, R.id.nav_settings, R.id.nav_about
        ).build()
        setupActionBarWithNavController(navController, appBarConfiguration)
        appBarMain.toolbar.setNavigationOnClickListener {
            val cur = navController.currentDestination?.id
            if (cur != null && cur != R.id.nav_home) navController.popBackStack()
            else onBackPressedDispatcher.onBackPressed()
        }

        fun homeFrag() = navHostFragment.childFragmentManager.fragments.firstOrNull { it is HomeFragment } as? HomeFragment
        fun pagerFrag() = homeFrag()?.childFragmentManager?.fragments?.firstOrNull { it.isVisible } as? PagerFragment

        dockApps.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            com.aistra.hail.ui.apps.AppsPickerSheet.show(this@MainActivity)
        }
        dockApps.setOnLongClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            homeFrag()?.showQuickTabSwitcher()
            true
        }
        var searchCapsule: View? = null
        val searchBackCb = object : androidx.activity.OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                isSearchActive = false
                searchCapsule?.let { cap -> (cap.tag as? android.widget.EditText)?.let { ed -> ed.setText(""); PagerFragment.globalSearchQuery = ""; PagerFragment.filterUnfrozenOnly = false; pagerFrag()?.updateCurrentList(); (getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager)?.hideSoftInputFromWindow(ed.windowToken, 0) }; cap.animate().alpha(0f).scaleX(0.95f).scaleY(0.95f).setDuration(140L).withEndAction { cap.visibility = View.GONE; if (navController.currentDestination?.id == R.id.nav_home) { setDockScrollHidden(false); floatingDock.visibility = View.VISIBLE; listOf(dockApps, dockSearch, dockFreeze, dockSelect, dockMore).forEach { it.isEnabled = true } } }.start() }
                isEnabled = false
            }
        }
        dismissSearchAction = { if (searchBackCb.isEnabled) searchBackCb.handleOnBackPressed() }
        onBackPressedDispatcher.addCallback(this@MainActivity, searchBackCb)
        dockSearch.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            val parent = floatingDock.parent as? androidx.constraintlayout.widget.ConstraintLayout ?: return@setOnClickListener
            val dp = resources.displayMetrics.density
            val primaryC = com.google.android.material.color.MaterialColors.getColor(this@MainActivity, androidx.appcompat.R.attr.colorPrimary, android.graphics.Color.CYAN)
            val onSurfC = com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorOnSurface, android.graphics.Color.WHITE)
            val cap = searchCapsule ?: com.google.android.material.card.MaterialCardView(this@MainActivity).apply {
                id = View.generateViewId(); radius = 24f * dp; cardElevation = 2f * dp; strokeWidth = (1 * dp).toInt().coerceAtLeast(1); strokeColor = androidx.core.graphics.ColorUtils.setAlphaComponent(onSurfC, 36)
                val box = android.widget.LinearLayout(context).apply { orientation = android.widget.LinearLayout.VERTICAL; setPadding((10 * dp).toInt(), (8 * dp).toInt(), (10 * dp).toInt(), (6 * dp).toInt()) }
                val chips = android.widget.LinearLayout(context).apply { orientation = android.widget.LinearLayout.HORIZONTAL; setPadding((6 * dp).toInt(), 0, (6 * dp).toInt(), (4 * dp).toInt()) }
                val input = android.widget.EditText(context).apply {
                    hint = getString(R.string.action_search); background = null; isSingleLine = true; textSize = 15f; setTextColor(onSurfC); setHintTextColor(androidx.core.graphics.ColorUtils.setAlphaComponent(onSurfC, 140))
                    layoutParams = android.widget.LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins((6 * dp).toInt(), 0, (6 * dp).toInt(), 0) }
                    addTextChangedListener(object : android.text.TextWatcher { override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}; override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) { PagerFragment.globalSearchQuery = s?.toString().orEmpty(); pagerFrag()?.updateCurrentList() }; override fun afterTextChanged(s: android.text.Editable?) {} })
                }
                fun chip(txt: String, get: () -> Boolean, set: (Boolean) -> Unit) = android.widget.TextView(context).apply {
                    textSize = 12f; setPadding((12 * dp).toInt(), (4 * dp).toInt(), (12 * dp).toInt(), (4 * dp).toInt()); layoutParams = android.widget.LinearLayout.LayoutParams(-2, -2).apply { marginEnd = (8 * dp).toInt() }
                    fun draw() { val on = get(); text = if (on) "✓ $txt" else txt; setTextColor(if (on) primaryC else androidx.core.graphics.ColorUtils.setAlphaComponent(onSurfC, 180)); background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = 14f * dp; setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(if (on) primaryC else onSurfC, if (on) 36 else 18)); setStroke((1 * dp).toInt(), if (on) primaryC else android.graphics.Color.TRANSPARENT) } }
                    draw(); setOnClickListener { set(!get()); draw(); pagerFrag()?.updateCurrentList() }
                }
                chips.addView(chip(getString(R.string.fuzzy_search), { HailData.fuzzySearch }) { HailData.sp.edit().putBoolean(HailData.FUZZY_SEARCH, it).apply() })
                chips.addView(chip(getString(R.string.nine_key), { HailData.nineKeySearch }) { HailData.sp.edit().putBoolean(HailData.NINE_KEY_SEARCH, it).apply(); input.inputType = if (it) android.text.InputType.TYPE_CLASS_NUMBER else android.text.InputType.TYPE_CLASS_TEXT; input.setSelection(input.text?.length ?: 0) })
                chips.addView(chip("仅看运行中", { PagerFragment.filterUnfrozenOnly }) { PagerFragment.filterUnfrozenOnly = it })
                val badge = android.widget.TextView(context).apply {
                    textSize = 11f; setTextColor(primaryC); visibility = View.GONE; setPadding((6 * dp).toInt(), (2 * dp).toInt(), (6 * dp).toInt(), (2 * dp).toInt())
                    background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = 10f * dp; setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(primaryC, 28)) }
                }
                input.addTextChangedListener(object : android.text.TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
                    override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
                    override fun afterTextChanged(s: android.text.Editable?) {
                        input.postDelayed({
                            val q = PagerFragment.globalSearchQuery
                            val n = pagerFrag()?.getFilteredCount() ?: 0
                            badge.visibility = if (q.isNotEmpty() || PagerFragment.filterUnfrozenOnly) View.VISIBLE else View.GONE
                            badge.text = "${n}项"
                        }, 120L)
                    }
                })
                val row = android.widget.LinearLayout(context).apply { orientation = android.widget.LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL }
                row.addView(android.widget.TextView(context).apply { text = "←"; textSize = 18f; setTextColor(onSurfC); gravity = android.view.Gravity.CENTER; layoutParams = android.widget.LinearLayout.LayoutParams((36 * dp).toInt(), (36 * dp).toInt()); setOnClickListener { searchBackCb.handleOnBackPressed() } })
                row.addView(input); row.addView(badge)
                row.addView(android.widget.TextView(context).apply { text = "✕"; textSize = 15f; setTextColor(onSurfC); gravity = android.view.Gravity.CENTER; layoutParams = android.widget.LinearLayout.LayoutParams((36 * dp).toInt(), (36 * dp).toInt()); setOnClickListener { if (input.text.isNotEmpty()) input.setText("") else searchBackCb.handleOnBackPressed() } })
                box.addView(chips); box.addView(row); addView(box)
                val baseLp = floatingDock.layoutParams as? android.view.ViewGroup.MarginLayoutParams
                val lp = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams(0, -2).apply { startToStart = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID; endToEnd = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID; bottomToBottom = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID; setMargins((20 * dp).toInt(), 0, (20 * dp).toInt(), baseLp?.bottomMargin ?: (20 * dp).toInt()) }
                elevation = 8f * dp
                androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
                    val imeBottom = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime()).bottom
                    val sysBottom = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars()).bottom
                    val dockOffset = if (imeBottom == 0 && floatingDock.visibility == View.VISIBLE) (floatingDock.height.takeIf { it > 0 } ?: (62 * dp).toInt()) + (10 * dp).toInt() else 0
                    (v.layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.bottomMargin = maxOf(imeBottom, sysBottom) + dockOffset + (12 * dp).toInt()
                    v.requestLayout(); insets
                }
                parent.addView(this, lp); tag = input
            }.also { searchCapsule = it }
            isSearchActive = true
            (cap as? com.google.android.material.card.MaterialCardView)?.setCardBackgroundColor(com.aistra.hail.app.ThemeCustomizer.getDockFrostedColor(this@MainActivity))
            floatingDock.visibility = View.GONE; cap.alpha = 0f; cap.scaleX = 0.94f; cap.scaleY = 0.94f; cap.translationY = 16f * dp; cap.visibility = View.VISIBLE; androidx.core.view.ViewCompat.requestApplyInsets(cap); cap.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setDuration(220L).setInterpolator(androidx.interpolator.view.animation.FastOutSlowInInterpolator()).start(); searchBackCb.isEnabled = true
            (cap.tag as? android.widget.EditText)?.let { ed -> ed.inputType = if (HailData.nineKeySearch) android.text.InputType.TYPE_CLASS_NUMBER else android.text.InputType.TYPE_CLASS_TEXT; ed.requestFocus(); ed.postDelayed({ (getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager)?.showSoftInput(ed, 0) }, 60L) }
        }
        dockFreeze.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            pagerFrag()?.triggerFreezeAction(false) ?: AppManager.setListFrozen(
                true, *HailData.checkedList.filterNot { a -> a.whitelisted || AppManager.isAppFrozen(a.packageName) }.toTypedArray()
            )?.let { cnt -> HUI.showToast(R.string.msg_freeze, cnt) }
        }
        dockFreeze.setOnLongClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            pagerFrag()?.triggerFreezeAction(true)
            true
        }
        dockSelect.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            pagerFrag()?.toggleMultiSelectFromDock()
        }
        dockMore.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            MoreControlSheet.show(this@MainActivity)
        }

        if (HailData.workingMode == HailData.MODE_DEFAULT && supportFragmentManager.findFragmentByTag("onboarding") == null) {
            OnboardingDialogFragment().show(supportFragmentManager, "onboarding")
        }

        val isRtl = isRtl
        val isLandscape = isLandscape
        appBarMain.appBarLayout.applyDefaultInsetter { paddingRelative(isRtl, start = !isLandscape, end = true, top = true) }
        floatingDock.applyDefaultInsetter { marginRelative(isRtl, bottom = true) }
        fab.applyDefaultInsetter { marginRelative(isRtl, end = true, bottom = isLandscape) }
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menu?.let { MenuCompat.setGroupDividerEnabled(it, true) }
        return super.onCreateOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: android.view.MenuItem): Boolean {
        val navHost = supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as? NavHostFragment
        val navController = navHost?.navController
        if (navController != null && navController.graph.findNode(item.itemId) != null && navController.currentDestination?.id != item.itemId) {
            val opts = androidx.navigation.NavOptions.Builder()
                .setLaunchSingleTop(true)
                .setRestoreState(true)
                .setEnterAnim(R.anim.hail_nav_enter)
                .setExitAnim(R.anim.hail_nav_exit)
                .setPopEnterAnim(R.anim.hail_nav_enter)
                .setPopExitAnim(R.anim.hail_nav_exit)
                .setPopUpTo(navController.graph.startDestinationId, false, true)
                .build()
            navController.navigate(item.itemId, null, opts)
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    fun ownerRemoveDialog() {
        MaterialAlertDialogBuilder(this).setTitle(R.string.title_remove_owner).setMessage(R.string.msg_remove_owner)
            .setPositiveButton(R.string.action_continue) { _, _ -> HPolicy.setOrganizationName(); HPolicy.removeDeviceOwner() }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    override fun onDestinationChanged(controller: NavController, destination: NavDestination, arguments: Bundle?) {
        fab.tag = false; fab.hide(); fab.isVisible = false
        if (destination.id != R.id.nav_home) { dismissSearchAction?.invoke(); floatingDockView?.isVisible = false } else floatingDockView?.isVisible = true
    }
}
