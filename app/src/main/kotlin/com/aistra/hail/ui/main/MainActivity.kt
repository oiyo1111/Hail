package com.aistra.hail.ui.main

import android.os.Bundle
import android.view.Menu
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
import androidx.navigation.ui.setupWithNavController
import com.aistra.hail.R
import com.aistra.hail.app.HailData
import com.aistra.hail.databinding.ActivityMainBinding
import com.aistra.hail.extensions.*
import com.aistra.hail.utils.HPolicy
import com.aistra.hail.utils.HUI
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton

class MainActivity : AppCompatActivity(), NavController.OnDestinationChangedListener {
    lateinit var fab: ExtendedFloatingActionButton
    lateinit var appbar: AppBarLayout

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

        val navHostFragment = supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHostFragment.navController
        navController.addOnDestinationChangedListener(this@MainActivity)
        val appBarConfiguration = AppBarConfiguration.Builder(
            R.id.nav_home, R.id.nav_apps, R.id.nav_settings, R.id.nav_about
        ).build()
        setupActionBarWithNavController(navController, appBarConfiguration)
        bottomNav?.setupWithNavController(navController)
        fun homeFrag() = navHostFragment.childFragmentManager.fragments.firstOrNull { it is com.aistra.hail.ui.home.HomeFragment } as? com.aistra.hail.ui.home.HomeFragment
        fun pagerFrag() = homeFrag()?.childFragmentManager?.fragments?.firstOrNull { it.isVisible } as? com.aistra.hail.ui.home.PagerFragment
        bottomNav?.setOnItemSelectedListener { item ->
            if (item.itemId == R.id.nav_freeze) {
                bottomNav?.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                pagerFrag()?.triggerFreezeAction(false) ?: com.aistra.hail.app.AppManager.setListFrozen(
                    true, *HailData.checkedList.filterNot { it.whitelisted || com.aistra.hail.app.AppManager.isAppFrozen(it.packageName) }.toTypedArray()
                )?.let { HUI.showToast(R.string.msg_freeze, it) }
                false
            } else androidx.navigation.ui.NavigationUI.onNavDestinationSelected(item, navController)
        }
        bottomNav?.setOnItemReselectedListener { if (it.itemId == R.id.nav_home) homeFrag()?.scrollToTopAndReset() }
        bottomNav?.post {
            bottomNav?.findViewById<android.view.View>(R.id.nav_home)?.setOnLongClickListener { v ->
                if (navController.currentDestination?.id == R.id.nav_home) { v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); homeFrag()?.showQuickTabSwitcher(); true } else false
            }
            bottomNav?.findViewById<android.view.View>(R.id.nav_freeze)?.setOnLongClickListener { v ->
                v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                pagerFrag()?.triggerFreezeAction(true) ?: com.aistra.hail.utils.ActionSheet.showList(this@MainActivity, "快捷冻结操作", listOf(
                    "冻结全部（非白名单）" to { com.aistra.hail.app.AppManager.setListFrozen(true, *HailData.checkedList.filterNot { it.whitelisted || com.aistra.hail.app.AppManager.isAppFrozen(it.packageName) }.toTypedArray())?.let { HUI.showToast(R.string.msg_freeze, it) } },
                    "解冻全部应用" to { com.aistra.hail.app.AppManager.setListFrozen(false, *HailData.checkedList.filter { com.aistra.hail.app.AppManager.isAppFrozen(it.packageName) }.toTypedArray())?.let { HUI.showToast(R.string.msg_unfreeze, it) } }
                ))
                true
            }
        }
        navRail?.setupWithNavController(navController)
        if (HailData.workingMode == HailData.MODE_DEFAULT && supportFragmentManager.findFragmentByTag("onboarding") == null) {
            OnboardingDialogFragment().show(supportFragmentManager, "onboarding")
        }

        val isRtl = isRtl
        val isLandscape = isLandscape
        appBarMain.appBarLayout.applyDefaultInsetter {
            paddingRelative(isRtl, start = !isLandscape, end = true, top = true)
        }
        bottomNav?.applyDefaultInsetter { paddingRelative(isRtl, start = true, end = true, bottom = true) }
        navRail?.applyDefaultInsetter { paddingRelative(isRtl, start = true, top = true, bottom = true) }
        fab.applyDefaultInsetter { marginRelative(isRtl, end = true, bottom = isLandscape) }
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menu?.let { MenuCompat.setGroupDividerEnabled(it, true) }
        return super.onCreateOptionsMenu(menu)
    }

    fun ownerRemoveDialog() {
        MaterialAlertDialogBuilder(this).setTitle(R.string.title_remove_owner).setMessage(R.string.msg_remove_owner)
            .setPositiveButton(R.string.action_continue) { _, _ ->
                HPolicy.setOrganizationName()
                HPolicy.removeDeviceOwner()
            }.setNegativeButton(android.R.string.cancel, null).show()
    }

    /* override fun onStop() {
        super.onStop()
        if (HailData.biometricLogin) finishAndRemoveTask()
    } */

    override fun onDestinationChanged(
        controller: NavController, destination: NavDestination, arguments: Bundle?
    ) {
        fab.tag = false
        fab.hide()
        fab.isVisible = false
    }
}
