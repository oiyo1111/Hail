package com.aistra.hail.ui.settings

import android.Manifest.permission.CHANGE_COMPONENT_ENABLED_STATE
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import androidx.appcompat.content.res.AppCompatResources
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.view.MenuHost
import androidx.core.view.MenuProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.aistra.hail.HailApp.Companion.app
import com.aistra.hail.R
import com.aistra.hail.app.AppManager
import com.aistra.hail.app.HailApi
import com.aistra.hail.app.HailData
import com.aistra.hail.databinding.DialogInputBinding
import com.aistra.hail.ui.main.MainActivity
import com.aistra.hail.ui.main.MainFragment
import com.aistra.hail.ui.theme.AppTheme
import com.aistra.hail.utils.*
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textview.MaterialTextView
import com.rosan.dhizuku.api.Dhizuku
import com.rosan.dhizuku.api.DhizukuRequestPermissionListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.zhanghai.compose.preference.*
import rikka.shizuku.Shizuku

class SettingsFragment : MainFragment(), MenuProvider {
    private val requestPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    private val pickWallpaperLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri -> uri ?: return@registerForActivityResult; lifecycleScope.launch(Dispatchers.IO) { val ok = com.aistra.hail.app.ThemeCustomizer.saveWallpaperFromUri(requireContext(), uri); withContext(Dispatchers.Main) { if (ok) requireActivity().recreate() else HUI.showToast("壁纸加载失败") } } }
    private val exportBackupLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@registerForActivityResult
        lifecycleScope.launch(Dispatchers.IO) {
            val ok = runCatching { requireContext().contentResolver.openOutputStream(uri)?.use { it.write(HailData.exportBackupJson().toByteArray(Charsets.UTF_8)) } != null }.getOrDefault(false)
            withContext(Dispatchers.Main) { HUI.showToast(if (ok) "配置已导出" else "导出失败") }
        }
    }
    private val importBackupLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult
        lifecycleScope.launch(Dispatchers.IO) {
            val raw = runCatching { requireContext().contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } }.getOrNull()
            val ok = raw != null && HailData.importBackupJson(raw)
            withContext(Dispatchers.Main) {
                if (ok) { HUI.showToast("配置已恢复"); requireActivity().recreate() } else HUI.showToast("无效的配置文件")
            }
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val menuHost = requireActivity() as MenuHost
        menuHost.addMenuProvider(this, viewLifecycleOwner, Lifecycle.State.RESUMED)
        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                AppTheme {
                    ProvidePreferenceLocals {
                        SettingsScreen()
                    }
                }
            }
        }
    }

    @Composable
    private fun SettingsScreen() {
        val autoFreezeAfterLock = rememberPreferenceState(HailData.AUTO_FREEZE_AFTER_LOCK, false)
        val schedEnabled = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(HailData.scheduledFreezeEnabled) }
        val schedMinutes = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(HailData.scheduledFreezeMinutes) }
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            preferenceCategory(key = "cat_freeze", title = { Text(text = "智能冻结策略") })
            switchPreference(rememberState = { androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(HailData.defaultTempUnfreezeOnLaunch) } }, onValueChange = { state, value -> HailData.defaultTempUnfreezeOnLaunch = value; state.value = value; true }, titleId = R.string.temp_enable_on_launch, icon = Icons.Outlined.Refresh)
            switchPreference(rememberState = { autoFreezeAfterLock }, onValueChange = { _, value -> app.setAutoFreezeService(value); true }, titleId = R.string.auto_freeze_after_lock, icon = Icons.Outlined.Lock)
            item(key = "scheduled_freeze", contentType = "SwitchPreference") {
                SwitchPreference(
                    value = schedEnabled.value,
                    onValueChange = { value ->
                        HailData.scheduledFreezeEnabled = value
                        schedEnabled.value = value
                        com.aistra.hail.work.HWork.updateScheduledFreeze()
                    },
                    title = { Text(text = "每日定时冻结") },
                    summary = { Text(text = if (schedEnabled.value) "每天 %02d:%02d 自动清场冻结".format(schedMinutes.value / 60, schedMinutes.value % 60) else "在固定时刻自动执行全量冻结") },
                    icon = { Icon(imageVector = Icons.Outlined.DateRange, contentDescription = null) }
                )
            }
            if (schedEnabled.value) {
                preference(
                    key = "scheduled_freeze_time",
                    title = { Text(text = "定时执行时刻") },
                    summary = { Text(text = "当前设定：%02d:%02d（点击修改）".format(schedMinutes.value / 60, schedMinutes.value % 60)) },
                    icon = { Icon(imageVector = Icons.Outlined.Notifications, contentDescription = null) },
                    onClick = {
                        val curH = schedMinutes.value / 60
                        val curM = schedMinutes.value % 60
                        android.app.TimePickerDialog(requireContext(), { _, h, m ->
                            val total = h * 60 + m
                            HailData.scheduledFreezeMinutes = total
                            schedMinutes.value = total
                            com.aistra.hail.work.HWork.updateScheduledFreeze()
                        }, curH, curM, true).show()
                    }
                )
            }
            if (autoFreezeAfterLock.value) {
                sliderPreference(key = HailData.AUTO_FREEZE_DELAY, defaultValue = 0f, title = { Text(text = stringResource(R.string.auto_freeze_delay)) }, valueRange = 0f..30f, valueSteps = 29, icon = { Icon(imageVector = Icons.Outlined.DateRange, contentDescription = null) }, valueText = { Text(text = "%.0f".format(it)) })
                switchPreference(key = HailData.SKIP_WHILE_CHARGING, defaultValue = false, titleId = R.string.skip_while_charging, icon = Icons.Outlined.CheckCircle)
                switchPreference(key = HailData.SKIP_FOREGROUND_APP, defaultValue = false, onValueChange = { _, value -> if (value && !HSystem.checkOpUsageStats(requireContext())) { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); false } else true }, titleId = R.string.skip_foreground_app, icon = Icons.Outlined.AccountCircle)
                switchPreference(key = HailData.SKIP_NOTIFYING_APP, defaultValue = false, onValueChange = { _, value -> val isGranted = NotificationManagerCompat.getEnabledListenerPackages(requireContext()).contains(requireContext().packageName); if (value && !isGranted) { app.setAutoFreezeServiceEnabled(true); startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); false } else true }, titleId = R.string.skip_notifying_app, icon = Icons.Outlined.Notifications)
            }
            horizontalDivider()

            preferenceCategory(key = "cat_security", title = { Text(text = "安全与模式") })
            preference(key = HailData.WORKING_MODE, title = { Text(text = stringResource(R.string.working_mode)) }, summary = { val idx = HailData.WORKING_MODE_VALUES.indexOf(HailData.workingMode); val arr = androidx.compose.ui.res.stringArrayResource(R.array.working_mode_entries); Text(text = arr.getOrElse(idx) { arr[0] }) }, icon = { Icon(imageVector = Icons.Outlined.Build, contentDescription = null) }, onClick = { com.aistra.hail.utils.AdvancedModeSheet.showModePicker(requireActivity()) })
            switchPreference(key = HailData.BIOMETRIC_LOGIN, defaultValue = false, onValueChange = { _, value -> if (value) resetDynamicShortcuts(); true }, titleId = R.string.action_biometric, icon = Icons.Outlined.Lock)
            horizontalDivider()

            preferenceCategory(key = "cat_ui", title = { Text(text = "界面外观") })
            preference(key = "theme_customizer", title = { Text(text = "外观与壁纸") }, summary = { Text(text = com.aistra.hail.app.ThemeCustomizer.getSummary(requireContext())) }, icon = { Icon(imageVector = Icons.Outlined.Star, contentDescription = null) }, onClick = { com.aistra.hail.app.ThemeCustomizer.showThemeDialog(requireActivity()) { pickWallpaperLauncher.launch("image/*") } })
            item(key = HailData.ICON_PACK, contentType = "IconSettings") {
                val stPack = rememberPreferenceState(HailData.ICON_PACK, HailData.ACTION_NONE)
                val stGray = rememberPreferenceState(HailData.GRAYSCALE_ICON, true)
                val stCompact = rememberPreferenceState(HailData.COMPACT_ICON, false)
                val stAdaptive = rememberPreferenceState(HailData.SYNTHESIZE_ADAPTIVE_ICONS, false)
                val summaryParts = buildList {
                    add(iconPackName(stPack.value))
                    if (stGray.value) add(stringResource(R.string.grayscale_icon))
                    if (stCompact.value) add(stringResource(R.string.compact_icon))
                    if (stAdaptive.value) add(stringResource(R.string.synthesize_adaptive_icons))
                }
                Preference(
                    title = { Text(text = stringResource(R.string.icon_settings)) },
                    summary = { Text(text = summaryParts.joinToString(" · ")) },
                    icon = { Icon(imageVector = Icons.Outlined.Apps, contentDescription = null) },
                    onClick = { showIconSettingsSheet(stPack, stGray, stCompact, stAdaptive) }
                )
            }
            horizontalDivider()

            preferenceCategory(key = "cat_other", title = { Text(text = "其他") })
            preference(key = "backup_restore", title = { Text(text = "备份与恢复配置") }, summary = { Text(text = "导出或导入应用分组、冻结策略与外观配色") }, icon = { Icon(imageVector = Icons.Outlined.Share, contentDescription = null) }, onClick = {
                ActionSheet.showList(requireContext(), "备份与恢复配置", listOf(
                    "📤 导出配置到 JSON 文件" to {
                        val stamp = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date())
                        exportBackupLauncher.launch("Hail_Backup_$stamp.json")
                    },
                    "📥 从 JSON 文件恢复配置" to { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                    "♻️ 从最近自动快照恢复" to {
                        if (!HailData.hasAutoSnapshot()) {
                            HUI.showToast("暂无本地自动快照")
                        } else if (HailData.restoreAutoSnapshot()) {
                            HUI.showToast("已从最近自动快照恢复配置")
                            requireActivity().recreate()
                        } else {
                            HUI.showToast("自动快照读取失败")
                        }
                    },
                    "🧹 清理已卸载残留应用" to {
                        val cnt = HailData.pruneUninstalledApps()
                        HUI.showToast(if (cnt > 0) "已清理 $cnt 个无效残留项" else "列表很干净，无残留应用")
                    }
                ))
            })
            preference(key = "about_entry", title = { Text(text = stringResource(R.string.title_about)) }, summary = { Text(text = "版本 ${HailData.VERSION}") }, icon = { Icon(imageVector = Icons.Outlined.Info, contentDescription = null) }, onClick = { androidx.navigation.fragment.NavHostFragment.findNavController(this@SettingsFragment).navigate(R.id.nav_about) })
        }
    }

    private fun LazyListScope.horizontalDivider() = item { HorizontalDivider() }

    private fun LazyListScope.switchPreference(
        rememberState: @Composable () -> MutableState<Boolean>,
        onValueChange: (MutableState<Boolean>, Boolean) -> Boolean = { _, _ -> true },
        @StringRes titleId: Int,
        enabled: Boolean = true,
        icon: ImageVector,
    ) = item(key = titleId, contentType = "SwitchPreference") {
        val state = rememberState()
        SwitchPreference(
            value = state.value,
            onValueChange = { if (onValueChange(state, it)) state.value = it },
            title = { Text(text = stringResource(titleId)) },
            enabled = enabled,
            icon = { Icon(imageVector = icon, contentDescription = null) })
    }

    private fun LazyListScope.switchPreference(
        key: String,
        defaultValue: Boolean,
        onValueChange: (MutableState<Boolean>, Boolean) -> Boolean = { _, _ -> true },
        @StringRes titleId: Int,
        enabled: Boolean = true,
        icon: ImageVector,
    ) = switchPreference(
        rememberState = { rememberPreferenceState(key, defaultValue) },
        onValueChange = onValueChange,
        titleId = titleId,
        enabled = enabled,
        icon = icon
    )

    private fun LazyListScope.listPreference(
        key: String,
        defaultValue: String,
        onValueChange: (MutableState<String>, String) -> Boolean = { _, _ -> true },
        values: List<String>,
        @StringRes titleId: Int,
        icon: ImageVector,
        summary: @Composable (String) -> String,
        type: ListPreferenceType = ListPreferenceType.DROPDOWN_MENU,
        valueToText: (String) -> String
    ) = item(key = key, contentType = "ListPreference") {
        val state = rememberPreferenceState(key, defaultValue)
        ListPreference(
            value = state.value,
            onValueChange = { if (onValueChange(state, it)) state.value = it },
            values = values,
            title = { Text(text = stringResource(titleId)) },
            icon = { Icon(imageVector = icon, contentDescription = null) },
            summary = { Text(text = summary(state.value)) },
            type = type,
            valueToText = { AnnotatedString(valueToText(it)) })
    }

    private fun LazyListScope.listPreference(
        key: String,
        defaultValue: String,
        onValueChange: (MutableState<String>, String) -> Boolean = { _, _ -> true },
        values: List<String>,
        @ArrayRes entriesId: Int,
        @StringRes titleId: Int,
        icon: ImageVector,
        type: ListPreferenceType = ListPreferenceType.DROPDOWN_MENU
    ) = listPreference(
        key = key,
        defaultValue = defaultValue,
        onValueChange = onValueChange,
        values = values,
        titleId = titleId,
        icon = icon,
        summary = { it.toEntry(values, entriesId) },
        type = type,
        valueToText = { it.toEntry(values, entriesId) })

    private fun String.toEntry(values: List<String>, @ArrayRes entriesId: Int): String =
        resources.getStringArray(entriesId)[values.indexOf(this)]

    private fun resetDynamicShortcuts() {
        HShortcuts.removeAllDynamicShortcuts()
        HShortcuts.addDynamicShortcutAction(HailData.dynamicShortcutAction)
    }

    private fun showIconSettingsSheet(
        packState: MutableState<String>,
        grayState: MutableState<Boolean>,
        compactState: MutableState<Boolean>,
        adaptiveState: MutableState<Boolean>
    ) {
        val packs = mutableListOf(HailData.ACTION_NONE).apply { addAll(Intent(Intent.ACTION_MAIN).addCategory("com.anddoes.launcher.THEME").let { if (HTarget.T) app.packageManager.queryIntentActivities(it, PackageManager.ResolveInfoFlags.of(0)) else app.packageManager.queryIntentActivities(it, 0) }.map { it.activityInfo.packageName }) }
        val act = requireActivity(); val d = act.resources.displayMetrics.density
        val pri = com.google.android.material.color.MaterialColors.getColor(act, androidx.appcompat.R.attr.colorPrimary, android.graphics.Color.CYAN)
        val onS = com.google.android.material.color.MaterialColors.getColor(act, com.google.android.material.R.attr.colorOnSurface, android.graphics.Color.WHITE)
        val onSVar = com.google.android.material.color.MaterialColors.getColor(act, com.google.android.material.R.attr.colorOnSurfaceVariant, android.graphics.Color.GRAY)
        com.aistra.hail.utils.ActionSheet.create(act, getString(R.string.icon_settings)) { root, dialog ->
            fun addSectionLabel(label: String) {
                root.addView(android.widget.TextView(act).apply {
                    text = label; textSize = 12f; setTextColor(pri)
                    setPadding((8 * d).toInt(), (8 * d).toInt(), (8 * d).toInt(), (4 * d).toInt())
                })
            }
            fun addSwitchRow(titleRes: Int, key: String, state: MutableState<Boolean>) {
                val row = android.widget.LinearLayout(act).apply {
                    orientation = android.widget.LinearLayout.HORIZONTAL
                    gravity = android.view.Gravity.CENTER_VERTICAL
                    setPadding((8 * d).toInt(), (6 * d).toInt(), (8 * d).toInt(), (6 * d).toInt())
                }
                row.addView(android.widget.TextView(act).apply {
                    text = getString(titleRes); textSize = 15f; setTextColor(onS)
                    layoutParams = android.widget.LinearLayout.LayoutParams(0, -2, 1f)
                })
                val sw = com.google.android.material.materialswitch.MaterialSwitch(act).apply {
                    isChecked = state.value
                    setOnCheckedChangeListener { _, checked ->
                        HailData.sp.edit().putBoolean(key, checked).apply()
                        state.value = checked
                        AppIconCache.clear()
                    }
                }
                row.setOnClickListener { sw.toggle() }
                row.addView(sw)
                root.addView(row)
            }
            addSectionLabel(getString(R.string.icon_display_effects))
            addSwitchRow(R.string.grayscale_icon, HailData.GRAYSCALE_ICON, grayState)
            addSwitchRow(R.string.compact_icon, HailData.COMPACT_ICON, compactState)
            addSwitchRow(R.string.synthesize_adaptive_icons, HailData.SYNTHESIZE_ADAPTIVE_ICONS, adaptiveState)
            root.addView(android.view.View(act).apply {
                layoutParams = android.widget.LinearLayout.LayoutParams(-1, (1 * d).toInt().coerceAtLeast(1)).apply {
                    topMargin = (8 * d).toInt(); bottomMargin = (4 * d).toInt()
                }
                setBackgroundColor((onSVar and 0x00FFFFFF) or 0x22000000)
            })
            addSectionLabel(getString(R.string.icon_pack))
            packs.forEach { pkg ->
                val sel = packState.value == pkg
                val row = android.widget.LinearLayout(act).apply { orientation = android.widget.LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL; setPadding((8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt()) }
                row.addView(android.widget.ImageView(act).apply { layoutParams = android.widget.LinearLayout.LayoutParams((28 * d).toInt(), (28 * d).toInt()).apply { marginEnd = (12 * d).toInt() }; setImageDrawable(if (pkg == HailData.ACTION_NONE) AppCompatResources.getDrawable(act, R.mipmap.ic_launcher) else runCatching { app.packageManager.getApplicationIcon(pkg) }.getOrNull() ?: AppCompatResources.getDrawable(act, R.mipmap.ic_launcher)) })
                row.addView(android.widget.TextView(act).apply { text = iconPackName(pkg); textSize = 15f; setTextColor(if (sel) pri else onS); layoutParams = android.widget.LinearLayout.LayoutParams(0, -2, 1f) })
                if (sel) row.addView(android.widget.TextView(act).apply { text = "✓"; textSize = 16f; setTextColor(pri) })
                row.setOnClickListener { HailData.sp.edit().putString(HailData.ICON_PACK, pkg).apply(); packState.value = pkg; AppIconCache.clear(); dialog.dismiss() }
                root.addView(row)
            }
        }.show()
    }

    private fun iconPackName(pack: String): String = if (pack == HailData.ACTION_NONE) getString(R.string.action_none)
    else HPackages.getApplicationInfoOrNull(pack)?.loadLabel(app.packageManager)?.toString() ?: pack

    private fun addPinShortcut() {
        MaterialAlertDialogBuilder(requireActivity()).setTitle(R.string.action_add_pin_shortcut)
            .setItems(R.array.pin_shortcut_entries) { _, which ->
                when (which) {
                    0 -> MaterialAlertDialogBuilder(requireActivity()).setTitle(R.string.action_freeze_tag)
                        .setItems(HailData.tags.map { it.first }.toTypedArray()) { _, index ->
                            val tag = HailData.tags[index].first
                            HShortcuts.addPinShortcut(
                                AppCompatResources.getDrawable(
                                    requireContext(), R.drawable.ic_round_frozen_shortcut
                                )!!,
                                HailApi.ACTION_FREEZE_TAG + tag,
                                tag,
                                HailApi.getIntentForTag(HailApi.ACTION_FREEZE_TAG, tag)
                            )
                        }.setNegativeButton(android.R.string.cancel, null).show()

                    1 -> MaterialAlertDialogBuilder(requireActivity()).setTitle(R.string.action_unfreeze_tag)
                        .setItems(HailData.tags.map { it.first }.toTypedArray()) { _, index ->
                            val tag = HailData.tags[index].first
                            HShortcuts.addPinShortcut(
                                AppCompatResources.getDrawable(
                                    requireContext(), R.drawable.ic_round_unfrozen_shortcut
                                )!!,
                                HailApi.ACTION_UNFREEZE_TAG + tag,
                                tag,
                                HailApi.getIntentForTag(HailApi.ACTION_UNFREEZE_TAG, tag)
                            )
                        }.setNegativeButton(android.R.string.cancel, null).show()

                    2 -> HShortcuts.addPinShortcut(
                        AppCompatResources.getDrawable(
                            requireContext(), R.drawable.ic_round_frozen_shortcut
                        )!!,
                        HailApi.ACTION_FREEZE_ALL,
                        getString(R.string.action_freeze_all),
                        Intent(HailApi.ACTION_FREEZE_ALL)
                    )

                    3 -> HShortcuts.addPinShortcut(
                        AppCompatResources.getDrawable(
                            requireContext(), R.drawable.ic_round_unfrozen_shortcut
                        )!!,
                        HailApi.ACTION_UNFREEZE_ALL,
                        getString(R.string.action_unfreeze_all),
                        Intent(HailApi.ACTION_UNFREEZE_ALL)
                    )

                    4 -> HShortcuts.addPinShortcut(
                        AppCompatResources.getDrawable(
                            requireContext(), R.drawable.ic_round_frozen_shortcut
                        )!!,
                        HailApi.ACTION_FREEZE_NON_WHITELISTED,
                        getString(R.string.action_freeze_non_whitelisted),
                        Intent(HailApi.ACTION_FREEZE_NON_WHITELISTED)
                    )

                    5 -> HShortcuts.addPinShortcut(
                        AppCompatResources.getDrawable(
                            requireContext(), R.drawable.ic_outline_lock_shortcut
                        )!!, HailApi.ACTION_LOCK, getString(R.string.action_lock), Intent(HailApi.ACTION_LOCK)
                    )

                    6 -> HShortcuts.addPinShortcut(
                        AppCompatResources.getDrawable(
                            requireContext(), R.drawable.ic_outline_lock_shortcut
                        )!!,
                        HailApi.ACTION_LOCK_FREEZE,
                        getString(R.string.action_lock_freeze),
                        Intent(HailApi.ACTION_LOCK_FREEZE)
                    )
                }
            }.setNegativeButton(android.R.string.cancel, null).show()
    }

    fun onWorkingModeChange(rememberState: MutableState<String>, mode: String): Boolean {
        // Show/hide terminal menu.
        activity.invalidateOptionsMenu()
        when {
            mode.startsWith(HailData.OWNER) -> if (!HPolicy.isDeviceOwnerActive) {
                MaterialAlertDialogBuilder(requireActivity()).setTitle(R.string.title_set_owner)
                    .setMessage(getString(R.string.msg_set_owner, HPolicy.ADB_COMMAND))
                    .setPositiveButton(android.R.string.ok, null)
                    .setNeutralButton(android.R.string.copy) { _, _ -> HUI.copyText(HPolicy.ADB_COMMAND) }.show()
                    .findViewById<MaterialTextView>(android.R.id.message)?.setTextIsSelectable(true)
                return false
            }

            mode.startsWith(HailData.DHIZUKU) -> return runCatching {
                Dhizuku.init(app)
                when {
                    Dhizuku.isPermissionGranted() -> true
                    else -> {
                        lifecycleScope.launch {
                            val result = callbackFlow {
                                Dhizuku.requestPermission(object : DhizukuRequestPermissionListener() {
                                    override fun onRequestPermission(grantResult: Int) {
                                        trySendBlocking(grantResult == PackageManager.PERMISSION_GRANTED)
                                    }
                                })
                                awaitClose()
                            }.first()
                            if (result) {
                                rememberState.value = mode
                                if (HTarget.O) HDhizuku.setDelegatedScopes()
                            }
                        }
                        false
                    }
                }
            }.getOrElse {
                HLog.e(it)
                HUI.showToast(R.string.permission_denied)
                false
            }

            mode.startsWith(HailData.SU) -> if (!HShell.checkSU) {
                HUI.showToast(R.string.permission_denied)
                return false
            }

            mode == HailData.MODE_JAILBREAK_DISABLE -> if (
                ContextCompat.checkSelfPermission(
                    requireContext(),
                    CHANGE_COMPONENT_ENABLED_STATE
                ) == PackageManager.PERMISSION_DENIED
                && !HShell.grantPermission(requireContext().packageName, CHANGE_COMPONENT_ENABLED_STATE)
            ) {
                HUI.showToast(R.string.permission_denied)
                return false
            }

            mode.startsWith(HailData.SHIZUKU) -> return runCatching {
                when {
                    Shizuku.isPreV11() -> throw IllegalStateException("unsupported shizuku version")
                    Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> true
                    Shizuku.shouldShowRequestPermissionRationale() -> {
                        HUI.showToast(R.string.permission_denied)
                        false
                    }

                    else -> {
                        lifecycleScope.launch {
                            val result = callbackFlow {
                                val shizukuRequestCode = 0
                                val listener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
                                    if (requestCode != shizukuRequestCode) return@OnRequestPermissionResultListener
                                    trySendBlocking(grantResult == PackageManager.PERMISSION_GRANTED)
                                }
                                Shizuku.addRequestPermissionResultListener(listener)
                                Shizuku.requestPermission(shizukuRequestCode)
                                awaitClose {
                                    Shizuku.removeRequestPermissionResultListener(listener)
                                }
                            }.first()
                            if (result) rememberState.value = mode
                        }
                        false
                    }
                }
            }.getOrElse {
                HLog.e(it)
                HUI.showToast(R.string.shizuku_missing)
                false
            }

            mode.startsWith(HailData.ISLAND) -> return runCatching {
                when {
                    mode == HailData.MODE_ISLAND_HIDE && HIsland.freezePermissionGranted() -> true
                    mode == HailData.MODE_ISLAND_SUSPEND && HIsland.suspendPermissionGranted() -> true
                    else -> {
                        lifecycleScope.launch {
                            requestPermissionLauncher.launch(
                                if (mode == HailData.MODE_ISLAND_HIDE) HIsland.PERMISSION_FREEZE_PACKAGE
                                else HIsland.PERMISSION_SUSPEND_PACKAGE
                            )
                        }
                        false
                    }
                }
            }.getOrElse {
                HLog.e(it)
                HUI.showToast(R.string.permission_denied)
                false
            }.also {
                if (it) {
                    HIsland.checkOwnerApp()
                }
            }

            mode.startsWith(HailData.PRIVAPP) -> if (!HPackages.isPrivilegedApp(app.packageName)) {
                HUI.showToast(R.string.permission_denied)
                return false
            }
        }

        return true
    }

    private suspend fun onTerminalResult(exitValue: Int, msg: String?) = withContext(Dispatchers.Main) {
        if (exitValue == 0 && msg.isNullOrBlank()) return@withContext
        MaterialAlertDialogBuilder(requireActivity()).apply {
            if (!msg.isNullOrBlank()) {
                if (exitValue != 0) {
                    setTitle(getString(R.string.operation_failed, exitValue.toString()))
                }
                setMessage(msg)
                setNeutralButton(android.R.string.copy) { _, _ -> HUI.copyText(msg) }
            } else if (exitValue != 0) {
                setMessage(getString(R.string.operation_failed, exitValue.toString()))
            }
        }.setPositiveButton(android.R.string.ok, null).show().findViewById<MaterialTextView>(android.R.id.message)
            ?.setTextIsSelectable(true)
    }

    override fun onMenuItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.action_remove_owner -> (requireActivity() as MainActivity).ownerRemoveDialog()
            R.id.action_help -> showUsageGuideSheet()
        }
        return false
    }

    private fun showUsageGuideSheet() {
        val act = requireActivity(); val d = act.resources.displayMetrics.density
        val cardBg = com.aistra.hail.app.ThemeCustomizer.getElevatedSurfaceColor(act)
        val onS = com.google.android.material.color.MaterialColors.getColor(act, com.google.android.material.R.attr.colorOnSurface, android.graphics.Color.WHITE)
        val pri = com.google.android.material.color.MaterialColors.getColor(act, androidx.appcompat.R.attr.colorPrimary, android.graphics.Color.CYAN)
        val guides = listOf(
            "1. 底部悬浮 Dock 五键操作" to "• 应用库（左一）：打开「应用探查」抽屉；长按快速切换分组\n• 全局搜索（左二）：支持跨标签实时过滤，胶囊内可直接切换「模糊 / T9」\n• 中心雪花键：一键冻结未白名单应用（带撤销）；长按冻结当前分组\n• 多选模式（右二）：批量勾选冻结/分组；多选时按住图标可直接拖入顶部标签\n• 控制中心（右一）：查看冻结统计、分组整理、导入导出备份与批量管理",
            "2. 智能临时启用与熄屏冻回" to "• 长按任意应用图标可设「熄屏自动冻回」或「15 / 30 分钟后自动冻回」\n• 临时启用中的应用带有 ⏳ 角标，再次长按可 +15 分钟续期或立即冻回\n• 熄屏瞬间自动捕获关联唤醒的受管应用一并冻回，彻底杜绝后台偷跑",
            "3. 个性化外观与本地壁纸定制" to "• 设置 → 外观与壁纸：支持动态取色、7 种精选预设色及自定义 RGB 调色\n• 支持导入本地背景壁纸与 0%~85% 遮罩浓度调节，自动匹配文字深浅与柔光衬底"
        )
        com.aistra.hail.utils.ActionSheet.create(act, "功能速查与使用指导") { root, dialog ->
            guides.forEach { (title, body) ->
                val card = android.widget.LinearLayout(act).apply {
                    orientation = android.widget.LinearLayout.VERTICAL
                    setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
                    layoutParams = android.widget.LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = (10 * d).toInt() }
                    background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = 14 * d; setColor(cardBg) }
                }
                card.addView(android.widget.TextView(act).apply { text = title; textSize = 14f; setTypeface(null, android.graphics.Typeface.BOLD); setTextColor(pri); setPadding(0, 0, 0, (6 * d).toInt()) })
                card.addView(android.widget.TextView(act).apply { text = body; textSize = 13f; setLineSpacing(4 * d, 1f); setTextColor(onS) })
                root.addView(card)
            }
            val btnRow = android.widget.LinearLayout(act).apply { orientation = android.widget.LinearLayout.HORIZONTAL; layoutParams = android.widget.LinearLayout.LayoutParams(-1, -2).apply { topMargin = (6 * d).toInt() } }
            val btnOrig = android.widget.TextView(act).apply {
                text = "原版文档"; gravity = android.view.Gravity.CENTER; textSize = 14f; setTextColor(pri)
                layoutParams = android.widget.LinearLayout.LayoutParams(0, (42 * d).toInt(), 1f).apply { marginEnd = (10 * d).toInt() }
                background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = 21 * d; setStroke((1 * d).toInt(), pri) }
                setOnClickListener { dialog.dismiss(); HUI.openLink(HailData.URL_README) }
            }
            val btnOk = android.widget.TextView(act).apply {
                text = "我知道了"; gravity = android.view.Gravity.CENTER; textSize = 14f; setTextColor(android.graphics.Color.WHITE)
                layoutParams = android.widget.LinearLayout.LayoutParams(0, (42 * d).toInt(), 1f)
                background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = 21 * d; setColor(pri) }
                setOnClickListener { dialog.dismiss() }
            }
            btnRow.addView(btnOrig); btnRow.addView(btnOk); root.addView(btnRow)
        }.show()
    }

    override fun onCreateMenu(menu: Menu, inflater: MenuInflater) {
        inflater.inflate(R.menu.menu_settings, menu)
    }

    override fun onPrepareMenu(menu: Menu) {
        super.onPrepareMenu(menu)
        if (HPolicy.isDeviceOwnerActive) menu.findItem(R.id.action_remove_owner).isVisible = true
    }

    private fun showTerminalDialog() {
        val binding = DialogInputBinding.inflate(layoutInflater)
        binding.inputLayout.setHint(R.string.command)
        binding.editText.run {
            setSingleLine()
            filters = arrayOf()
        }
        MaterialAlertDialogBuilder(requireActivity()).setTitle(R.string.action_terminal).setView(binding.root)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                lifecycleScope.launch {
                    val result = AppManager.execute(binding.editText.text.toString())
                    onTerminalResult(result.first, result.second)
                }
            }.setNegativeButton(android.R.string.cancel, null).show()
    }
}
