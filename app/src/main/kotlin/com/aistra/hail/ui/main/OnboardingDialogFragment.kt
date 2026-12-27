package com.aistra.hail.ui.main

import android.app.Dialog
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.edit
import androidx.core.graphics.ColorUtils
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.lifecycleScope
import androidx.preference.PreferenceManager
import com.aistra.hail.HailApp.Companion.app
import com.aistra.hail.R
import com.aistra.hail.app.HailData
import com.aistra.hail.utils.*
import com.google.android.material.color.MaterialColors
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

    private data class ModeOption(val title: String, val subtitle: String, val value: String, val recommended: Boolean = false)

    private val options = listOf(
        ModeOption("Shizuku · 停用", "推荐 · 无线 ADB 免 Root 即可使用", HailData.MODE_SHIZUKU_DISABLE, true),
        ModeOption("Root · 停用", "需设备已获取超级用户权限", HailData.MODE_SU_DISABLE),
        ModeOption("Dhizuku · 隐藏", "需预先安装并激活 Dhizuku 服务", HailData.MODE_DHIZUKU_HIDE),
        ModeOption("设备所有者 · 隐藏", "需通过电脑 ADB 激活设备管理员", HailData.MODE_OWNER_HIDE)
    )

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        isCancelable = false
        val host = requireActivity() as MainActivity
        val d = host.resources.displayMetrics.density
        val dp = { v: Int -> (v * d).toInt() }
        val cardBg = MaterialColors.getColor(host, com.google.android.material.R.attr.colorSurfaceContainerHigh, Color.DKGRAY)
        val onSurface = MaterialColors.getColor(host, com.google.android.material.R.attr.colorOnSurface, Color.WHITE)
        val onSurfaceVar = MaterialColors.getColor(host, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.LTGRAY)
        val primary = MaterialColors.getColor(host, androidx.appcompat.R.attr.colorPrimary, Color.CYAN)
        val rip = ColorUtils.setAlphaComponent(onSurface, 22)

        return ActionSheet.create(host, "欢迎使用 · 选择工作模式") { root, dialog ->
            dialog.setCancelable(false)
            dialog.setCanceledOnTouchOutside(false)
            root.addView(TextView(host).apply {
                text = "选择一种冻结方式以开始管理应用，稍后也可在设置中随时切换"
                textSize = 13f
                setTextColor(onSurfaceVar)
                setPadding(dp(4), 0, dp(4), dp(14))
            })
            val card = LinearLayout(host).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(6), dp(6), dp(6), dp(6))
                background = GradientDrawable().apply { setColor(cardBg); cornerRadius = dp(18).toFloat() }
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
            }
            options.forEach { opt ->
                val mask = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(14).toFloat() }
                val row = LinearLayout(host).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), dp(11), dp(14), dp(11))
                    background = RippleDrawable(ColorStateList.valueOf(rip), null, mask)
                    HUI.bindPressScale(this, 0.97f)
                    setOnClickListener { dialog.dismiss(); dismissAllowingStateLoss(); handleModeSelect(host, opt.value) }
                }
                val titleRow = LinearLayout(host).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                titleRow.addView(TextView(host).apply {
                    text = opt.title; textSize = 15f; typeface = Typeface.DEFAULT_BOLD
                    setTextColor(if (opt.recommended) primary else onSurface)
                })
                if (opt.recommended) {
                    titleRow.addView(TextView(host).apply {
                        text = "推荐"; textSize = 11f; typeface = Typeface.DEFAULT_BOLD; setTextColor(primary)
                        setPadding(dp(7), dp(2), dp(7), dp(2))
                        layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(8) }
                        background = GradientDrawable().apply { cornerRadius = dp(8).toFloat(); setColor(ColorUtils.setAlphaComponent(primary, 32)) }
                    })
                }
                row.addView(titleRow)
                row.addView(TextView(host).apply { text = opt.subtitle; textSize = 12.5f; setTextColor(onSurfaceVar); setPadding(0, dp(2), 0, 0) })
                card.addView(row)
            }
            root.addView(card)
            val skipMask = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(16).toFloat() }
            root.addView(TextView(host).apply {
                text = "暂不设置"; textSize = 14f; gravity = Gravity.CENTER; setTextColor(onSurfaceVar)
                layoutParams = LinearLayout.LayoutParams(-1, dp(44))
                background = RippleDrawable(ColorStateList.valueOf(rip), GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setColor(ColorUtils.setAlphaComponent(onSurface, 16)) }, skipMask)
                HUI.bindPressScale(this, 0.97f)
                setOnClickListener { dialog.dismiss(); dismissAllowingStateLoss() }
            })
        }
    }

    private fun saveMode(activity: MainActivity, mode: String) {
        PreferenceManager.getDefaultSharedPreferences(app).edit {
            putString(HailData.WORKING_MODE, mode)
        }
        activity.invalidateOptionsMenu()
        HUI.showToast("工作模式已设置")
    }

    private fun handleModeSelect(hostActivity: MainActivity, mode: String) {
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
                }.onFailure { HUI.showToast("请先安装并启动 Shizuku 服务") }
            }
            mode.startsWith(HailData.SU) -> {
                if (HShell.checkSU) saveMode(hostActivity, mode) else HUI.showToast(R.string.permission_denied)
            }
            mode.startsWith(HailData.DHIZUKU) -> {
                runCatching {
                    Dhizuku.init(app)
                    if (Dhizuku.isPermissionGranted()) saveMode(hostActivity, mode) else {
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
                            } else HUI.showToast(R.string.permission_denied)
                        }
                    }
                }.onFailure { HUI.showToast("请先安装并激活 Dhizuku") }
            }
            mode.startsWith(HailData.OWNER) -> {
                if (HPolicy.isDeviceOwnerActive) saveMode(hostActivity, mode) else {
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
