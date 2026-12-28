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
        ids.forEach { id ->
            dock.findViewById<View>(id)?.apply {
                isEnabled = !hidden
                isClickable = !hidden
            }
        }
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
        fun pagerFrag(): PagerFragment? {
            val hf = homeFrag() ?: return null
            val pos = hf.binding.pager.currentItem
            return (hf.childFragmentManager.findFragmentByTag("f$pos") as? PagerFragment)
                ?: hf.childFragmentManager.fragments.filterIsInstance<PagerFragment>().firstOrNull { it.isResumed }
        }

        dockApps.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            val curIdx = homeFrag()?.binding?.tabs?.selectedTabPosition ?: 0
            val curTid = HailData.tags.getOrNull(curIdx)?.second ?: HailData.TAG_DEFAULT
            com.aistra.hail.ui.apps.AppsPickerSheet.show(this@MainActivity, curTid)
        }
        dockApps.setOnLongClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            homeFrag()?.showQuickTabSwitcher()
            true
        }
        val searchController = DockSearchController(
            activity = this@MainActivity,
            floatingDock = floatingDock,
            dockButtons = listOf(dockApps, dockSearch, dockFreeze, dockSelect, dockMore),
            isOnHomePage = { navController.currentDestination?.id == R.id.nav_home },
            onSearchStateChanged = { active ->
                isSearchActive = active
                if (!active && navController.currentDestination?.id == R.id.nav_home) setDockScrollHidden(false)
            },
            pagerProvider = { pagerFrag() }
        )
        dismissSearchAction = { searchController.dismiss() }
        dockSearch.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            searchController.toggleOrShow()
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
            pagerFrag()?.toggleMultiSelectFromDock(false)
        }
        dockSelect.setOnLongClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            pagerFrag()?.toggleMultiSelectFromDock(true)
            true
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
