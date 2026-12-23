package com.aistra.hail.ui.main

import android.app.Dialog
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.core.content.edit
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.lifecycleScope
import androidx.preference.PreferenceManager
import com.aistra.hail.HailApp.Companion.app
import com.aistra.hail.R
import com.aistra.hail.app.HailData
import com.aistra.hail.utils.*
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.rosan.dhizuku.api.Dhizuku
import com.rosan.dhizuku.api.DhizukuRequestPermissionListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku

class OnboardingDialogFragment : DialogFragment() {

    private val modes = arrayOf(
        "Shizuku - 停用（推荐 / 无线ADB免Root）",
        "Root - 停用（需超级用户权限）",
        "Dhizuku - 隐藏（需激活 Dhizuku）",
        "设备所有者 - 隐藏（需电脑 ADB 激活）"
    )

    private val modeValues = arrayOf(
        HailData.MODE_SHIZUKU_DISABLE,
        HailData.MODE_SU_DISABLE,
        HailData.MODE_DHIZUKU_HIDE,
        HailData.MODE_OWNER_HIDE
    )

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        isCancelable = false
        return MaterialAlertDialogBuilder(requireActivity())
            .setTitle("欢迎使用 · 选择工作模式")
            .setItems(modes) { _, which ->
                handleModeSelect(modeValues[which])
            }
            .setNegativeButton("暂不设置", null)
            .create()
    }

    private fun saveMode(activity: MainActivity, mode: String) {
        PreferenceManager.getDefaultSharedPreferences(app).edit {
            putString(HailData.WORKING_MODE, mode)
        }
        activity.invalidateOptionsMenu()
        HUI.showToast("工作模式已设置")
    }

    private fun handleModeSelect(mode: String) {
        val hostActivity = requireActivity() as MainActivity
        when {
            mode.startsWith(HailData.SHIZUKU) -> {
                runCatching {
                    when {
                        Shizuku.isPreV11() -> HUI.showToast("不支持的 Shizuku 版本")
                        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> saveMode(hostActivity, mode)
                        else -> {
                            hostActivity.lifecycleScope.launch {
                                val granted = callbackFlow {
                                    val code = 1001
                                    val listener = Shizuku.OnRequestPermissionResultListener { reqCode, res ->
                                        if (reqCode == code) trySendBlocking(res == PackageManager.PERMISSION_GRANTED)
                                    }
                                    Shizuku.addRequestPermissionResultListener(listener)
                                    Shizuku.requestPermission(code)
                                    awaitClose { Shizuku.removeRequestPermissionResultListener(listener) }
                                }.first()
                                if (granted) saveMode(hostActivity, mode) else HUI.showToast(R.string.permission_denied)
                            }
                        }
                    }
                }.onFailure {
                    HUI.showToast("请先安装并启动 Shizuku 服务")
                }
            }
            mode.startsWith(HailData.SU) -> {
                if (HShell.checkSU) saveMode(hostActivity, mode) else HUI.showToast(R.string.permission_denied)
            }
            mode.startsWith(HailData.DHIZUKU) -> {
                runCatching {
                    Dhizuku.init(app)
                    if (Dhizuku.isPermissionGranted()) {
                        saveMode(hostActivity, mode)
                    } else {
                        hostActivity.lifecycleScope.launch {
                            val granted = callbackFlow {
                                Dhizuku.requestPermission(object : DhizukuRequestPermissionListener() {
                                    override fun onRequestPermission(grantResult: Int) {
                                        trySendBlocking(grantResult == PackageManager.PERMISSION_GRANTED)
                                    }
                                })
                                awaitClose()
                            }.first()
                            if (granted) {
                                if (HTarget.O) HDhizuku.setDelegatedScopes()
                                saveMode(hostActivity, mode)
                            } else {
                                HUI.showToast(R.string.permission_denied)
                            }
                        }
                    }
                }.onFailure {
                    HUI.showToast("请先安装并激活 Dhizuku")
                }
            }
            mode.startsWith(HailData.OWNER) -> {
                if (HPolicy.isDeviceOwnerActive) {
                    saveMode(hostActivity, mode)
                } else {
                    MaterialAlertDialogBuilder(hostActivity)
                        .setTitle(R.string.title_set_owner)
                        .setMessage(hostActivity.getString(R.string.msg_set_owner, HPolicy.ADB_COMMAND))
                        .setPositiveButton(android.R.string.ok, null)
                        .setNeutralButton(android.R.string.copy) { _, _ -> HUI.copyText(HPolicy.ADB_COMMAND) }
                        .show()
                }
            }
        }
    }
}
