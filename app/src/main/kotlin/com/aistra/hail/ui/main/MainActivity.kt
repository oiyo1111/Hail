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

        val navHostFragment = supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHostFragment.navController
        navController.addOnDestinationChangedListener(this@MainActivity)
        val appBarConfiguration = AppBarConfiguration.Builder(
            R.id.nav_home, R.id.nav_apps, R.id.nav_settings, R.id.nav_about
        ).build()
        setupActionBarWithNavController(navController, appBarConfiguration)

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
                searchCapsule?.let { cap ->
                    (cap.tag as? android.widget.EditText)?.let { ed ->
                        ed.setText(""); pagerFrag()?.setSearchQuery("")
                        (getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager)?.hideSoftInputFromWindow(ed.windowToken, 0)
                    }
                    cap.visibility = View.GONE; floatingDock.visibility = View.VISIBLE
                }
                isEnabled = false
            }
        }
        onBackPressedDispatcher.addCallback(this@MainActivity, searchBackCb)
        dockSearch.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            val parent = floatingDock.parent as? androidx.constraintlayout.widget.ConstraintLayout ?: return@setOnClickListener
            val dp = resources.displayMetrics.density
            val cap = searchCapsule ?: com.google.android.material.card.MaterialCardView(this@MainActivity).apply {
                id = View.generateViewId(); radius = 28f * dp; cardElevation = 6f * dp; strokeWidth = 0
                setCardBackgroundColor(com.google.android.material.color.MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurfaceContainerHigh))
                val row = android.widget.LinearLayout(context).apply { orientation = android.widget.LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL; setPadding((10 * dp).toInt(), (4 * dp).toInt(), (10 * dp).toInt(), (4 * dp).toInt()) }
                val input = android.widget.EditText(context).apply {
                    hint = getString(R.string.action_search); background = null; isSingleLine = true; textSize = 15f
                    layoutParams = android.widget.LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins((6 * dp).toInt(), 0, (6 * dp).toInt(), 0) }
                    addTextChangedListener(object : android.text.TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
                        override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) { pagerFrag()?.setSearchQuery(s?.toString().orEmpty()) }
                        override fun afterTextChanged(s: android.text.Editable?) {}
                    })
                }
                val btnBack = android.widget.TextView(context).apply {
                    text = "←"; textSize = 18f; gravity = android.view.Gravity.CENTER; layoutParams = android.widget.LinearLayout.LayoutParams((36 * dp).toInt(), (36 * dp).toInt())
                    setOnClickListener { searchBackCb.handleOnBackPressed() }
                }
                val btnClear = android.widget.TextView(context).apply {
                    text = "✕"; textSize = 15f; gravity = android.view.Gravity.CENTER; layoutParams = android.widget.LinearLayout.LayoutParams((36 * dp).toInt(), (36 * dp).toInt())
                    setOnClickListener { if (input.text.isNotEmpty()) input.setText("") else searchBackCb.handleOnBackPressed() }
                }
                row.addView(btnBack); row.addView(input); row.addView(btnClear); addView(row)
                val baseLp = floatingDock.layoutParams as? android.view.ViewGroup.MarginLayoutParams
                val lp = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams(0, -2).apply {
                    startToStart = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
                    endToEnd = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
                    bottomToBottom = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
                    setMargins((20 * dp).toInt(), 0, (20 * dp).toInt(), baseLp?.bottomMargin ?: (20 * dp).toInt())
                }
                androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
                    val imeBottom = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime()).bottom
                    val navBottom = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars()).bottom
                    (v.layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.bottomMargin = maxOf(imeBottom, navBottom) + (12 * dp).toInt()
                    v.requestLayout(); insets
                }
                parent.addView(this, lp); tag = input
            }.also { searchCapsule = it }
            floatingDock.visibility = View.GONE; cap.visibility = View.VISIBLE; searchBackCb.isEnabled = true
            (cap.tag as? android.widget.EditText)?.let { ed -> ed.requestFocus(); ed.postDelayed({ (getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager)?.showSoftInput(ed, 0) }, 60L) }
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

    fun ownerRemoveDialog() {
        MaterialAlertDialogBuilder(this).setTitle(R.string.title_remove_owner).setMessage(R.string.msg_remove_owner)
            .setPositiveButton(R.string.action_continue) { _, _ -> HPolicy.setOrganizationName(); HPolicy.removeDeviceOwner() }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    override fun onDestinationChanged(controller: NavController, destination: NavDestination, arguments: Bundle?) {
        fab.tag = false; fab.hide(); fab.isVisible = false
        floatingDockView?.isVisible = destination.id == R.id.nav_home
    }
}
