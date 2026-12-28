package com.aistra.hail.utils

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.getSystemService
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import com.aistra.hail.HailApp.Companion.app
import com.aistra.hail.R
import com.aistra.hail.app.ThemeCustomizer
import com.google.android.material.color.MaterialColors
import java.lang.ref.WeakReference

object HUI {
    /**
     * The types of edges that the UI will avoid by default,
     * including the status bar, navigation bar, and camera area.
     * */
    val INSETS_TYPE_DEFAULT = WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()

    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeBannerRef: WeakReference<View>? = null
    private var dismissRunnable: Runnable? = null

    fun showToast(text: CharSequence, isLengthLong: Boolean = false) {
        val run = {
            val activity = ThemeCustomizer.currentActivity()
            if (activity != null && showCapsuleBanner(activity, text, isLengthLong)) {
                Unit
            } else {
                Toast.makeText(
                    app, text, if (isLengthLong) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
                ).show()
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) run() else mainHandler.post(run)
    }

    fun showToast(resId: Int, isLengthLong: Boolean = false) = showToast(app.getString(resId), isLengthLong)

    fun showToast(resId: Int, text: CharSequence, isLengthLong: Boolean = false) =
        showToast(app.getString(resId, text), isLengthLong)

    private fun showCapsuleBanner(activity: Activity, text: CharSequence, isLengthLong: Boolean): Boolean = runCatching {
        val decor = activity.window?.decorView as? ViewGroup ?: return false
        val d = activity.resources.displayMetrics.density
        val dp = { v: Float -> (v * d).toInt() }

        dismissRunnable?.let { mainHandler.removeCallbacks(it) }
        activeBannerRef?.get()?.let { old ->
            old.animate().cancel()
            (old.parent as? ViewGroup)?.removeView(old)
        }

        val bgColor = ThemeCustomizer.getDockFrostedColor(activity)
        val isDarkBg = ColorUtils.calculateLuminance(ColorUtils.setAlphaComponent(bgColor, 255)) < 0.48
        val onSurface = MaterialColors.getColor(
            activity, com.google.android.material.R.attr.colorOnSurface,
            if (isDarkBg) Color.WHITE else Color.BLACK
        )
        val textColor = com.aistra.hail.app.DesignTokens.capsuleTextColor(activity)
        val primary = MaterialColors.getColor(activity, androidx.appcompat.R.attr.colorPrimary, Color.CYAN)
        val outline = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOutlineVariant, Color.GRAY)
        val strokeColor = ColorUtils.setAlphaComponent(
            if (ThemeCustomizer.isWallpaperActive(activity)) (if (isDarkBg) Color.WHITE else Color.BLACK) else outline,
            if (isDarkBg) 72 else 96
        )

        val capsule = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14f), dp(10f), dp(18f), dp(10f))
            elevation = 8f * d
            background = com.aistra.hail.app.DesignTokens.frostedCapsuleDrawable(activity)
        }

        val iconBg = FrameLayout(activity).apply {
            layoutParams = LinearLayout.LayoutParams(dp(22f), dp(22f)).apply { marginEnd = dp(9f) }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(ColorUtils.setAlphaComponent(primary, 36))
            }
            addView(ImageView(activity).apply {
                setImageResource(R.drawable.ic_dock_snowflake)
                imageTintList = ColorStateList.valueOf(primary)
                layoutParams = FrameLayout.LayoutParams(dp(13f), dp(13f), Gravity.CENTER)
            })
        }

        val msgView = TextView(activity).apply {
            this.text = text
            textSize = 13.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(textColor)
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        capsule.addView(iconBg)
        capsule.addView(msgView)

        val sysBottom = ViewCompat.getRootWindowInsets(decor)
            ?.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())?.bottom ?: 0
        val decorHeight = decor.height
        var highestBottomBarOffset = 0
        fun checkBottomAnchor(v: View?) {
            if (v != null && v.visibility == View.VISIBLE && v.height > 0 && decorHeight > 0) {
                val loc = IntArray(2); v.getLocationInWindow(loc)
                if (loc[1] in 1 until decorHeight) {
                    highestBottomBarOffset = maxOf(highestBottomBarOffset, (decorHeight - loc[1]) + dp(16f))
                }
            }
        }
        checkBottomAnchor(activity.findViewById(R.id.floating_dock))
        checkBottomAnchor(activity.findViewById(R.id.fab))
        fun scanVisibleBottomCards(vg: ViewGroup) {
            for (i in 0 until vg.childCount) {
                val c = vg.getChildAt(i)
                if (c.visibility == View.VISIBLE && c is com.google.android.material.card.MaterialCardView && c.height in dp(44f)..dp(150f)) {
                    val loc = IntArray(2); c.getLocationInWindow(loc)
                    if (loc[1] > decorHeight / 2) checkBottomAnchor(c)
                } else if (c is ViewGroup && c.visibility == View.VISIBLE) scanVisibleBottomCards(c)
            }
        }
        scanVisibleBottomCards(decor)
        val bottomOffset = if (highestBottomBarOffset > 0) highestBottomBarOffset else sysBottom + dp(104f)

        val lp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        ).apply {
            leftMargin = dp(24f)
            rightMargin = dp(24f)
            bottomMargin = bottomOffset
        }

        capsule.alpha = 0f
        capsule.translationY = 12f * d
        capsule.scaleX = 0.95f
        capsule.scaleY = 0.95f
        decor.addView(capsule, lp)
        activeBannerRef = WeakReference(capsule)

        capsule.animate()
            .alpha(1f)
            .translationY(0f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(200L)
            .setInterpolator(FastOutSlowInInterpolator())
            .start()

        val task = Runnable {
            capsule.animate()
                .alpha(0f)
                .translationY(8f * d)
                .scaleX(0.96f)
                .scaleY(0.96f)
                .setDuration(180L)
                .withEndAction {
                    (capsule.parent as? ViewGroup)?.removeView(capsule)
                    if (activeBannerRef?.get() === capsule) activeBannerRef = null
                }
                .start()
        }
        dismissRunnable = task
        mainHandler.postDelayed(task, if (isLengthLong) 3400L else 2100L)
        true
    }.getOrDefault(false)

    fun startActivity(action: String = Intent.ACTION_VIEW, uri: String): Boolean = runCatching {
        app.startActivity(
            Intent(action, Uri.parse(uri)).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        true
    }.getOrDefault(false)

    fun openLink(url: String): Boolean = startActivity(uri = url)

    fun copyText(text: String) = app.getSystemService<ClipboardManager>()
        ?.setPrimaryClip(ClipData.newPlainText(app.getString(R.string.app_name), text))

    fun pasteText(): String? = app.getSystemService<ClipboardManager>()?.primaryClip?.getItemAt(0)?.text?.toString()

    fun bindPressScale(view: View, downScale: Float = 0.95f) {
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    v.animate().cancel()
                    v.animate().scaleX(downScale).scaleY(downScale)
                        .setDuration(100L)
                        .setInterpolator(FastOutSlowInInterpolator())
                        .start()
                }
                android.view.MotionEvent.ACTION_UP,
                android.view.MotionEvent.ACTION_CANCEL -> {
                    v.animate().cancel()
                    v.animate().scaleX(1f).scaleY(1f)
                        .setDuration(180L)
                        .setInterpolator(FastOutSlowInInterpolator())
                        .start()
                }
            }
            false
        }
    }
}
