package com.aistra.hail.utils

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.res.ColorStateList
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
import com.aistra.hail.app.DesignTokens
import com.aistra.hail.app.ThemeCustomizer
import java.lang.ref.WeakReference

object HUI {
    val INSETS_TYPE_DEFAULT = WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeBannerRef: WeakReference<View>? = null
    private var activeBannerStyler: (() -> Unit)? = null
    private var dismissRunnable: Runnable? = null

    fun showToast(text: CharSequence, isLengthLong: Boolean = false) {
        val run: () -> Unit = {
            val activity = ThemeCustomizer.currentActivity()
            if (activity != null && showCapsuleBanner(activity, text, isLengthLong, null, null)) Unit
            else Toast.makeText(app, text, if (isLengthLong) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
        }
        if (Looper.myLooper() == Looper.getMainLooper()) run() else mainHandler.post(run)
    }

    fun showToast(resId: Int, isLengthLong: Boolean = false) = showToast(app.getString(resId), isLengthLong)

    fun showToast(resId: Int, text: CharSequence, isLengthLong: Boolean = false) =
        showToast(app.getString(resId, text), isLengthLong)

    fun showActionBanner(
        text: CharSequence,
        actionText: CharSequence,
        isLengthLong: Boolean = true,
        durationMs: Long? = null,
        onAction: () -> Unit
    ) {
        val run: () -> Unit = {
            val activity = ThemeCustomizer.currentActivity()
            if (activity != null) showCapsuleBanner(activity, text, isLengthLong, actionText to onAction, durationMs)
            else Toast.makeText(app, text, Toast.LENGTH_LONG).show()
        }
        if (Looper.myLooper() == Looper.getMainLooper()) run() else mainHandler.post(run)
    }

    fun refreshActiveBannerTheme() {
        val run: () -> Unit = { activeBannerStyler?.invoke() }
        if (Looper.myLooper() == Looper.getMainLooper()) run() else mainHandler.post(run)
    }

    private fun dismissCapsule(capsule: View, d: Float) {
        capsule.animate().cancel()
        capsule.animate().alpha(0f).translationY(8f * d).scaleX(0.96f).scaleY(0.96f).setDuration(180L)
            .withEndAction {
                (capsule.parent as? ViewGroup)?.removeView(capsule)
                if (activeBannerRef?.get() === capsule) { activeBannerRef = null; activeBannerStyler = null }
            }.start()
    }

    private fun showCapsuleBanner(
        activity: Activity,
        text: CharSequence,
        isLengthLong: Boolean,
        action: Pair<CharSequence, () -> Unit>?,
        customDurationMs: Long?
    ): Boolean = runCatching {
        val decor = activity.window?.decorView as? ViewGroup ?: return false
        val d = activity.resources.displayMetrics.density
        val dp = { v: Float -> (v * d).toInt() }
        dismissRunnable?.let { mainHandler.removeCallbacks(it) }
        activeBannerRef?.get()?.let { old -> old.animate().cancel(); (old.parent as? ViewGroup)?.removeView(old) }

        val capsule = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14f), dp(10f), if (action != null) dp(10f) else dp(18f), dp(10f))
            elevation = 8f * d
            isClickable = true
        }
        val iconView = ImageView(activity).apply {
            setImageResource(R.drawable.ic_dock_snowflake)
            layoutParams = FrameLayout.LayoutParams(dp(13f), dp(13f), Gravity.CENTER)
        }
        val iconBg = FrameLayout(activity).apply {
            layoutParams = LinearLayout.LayoutParams(dp(22f), dp(22f)).apply { marginEnd = dp(9f) }
            addView(iconView)
        }
        val msgView = TextView(activity).apply {
            this.text = text
            textSize = 13.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = if (action != null) LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8f) }
            else LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val actionBtn = action?.let { (actTxt, onAct) ->
            TextView(activity).apply {
                this.text = actTxt; textSize = 13.5f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setPadding(dp(12f), dp(6f), dp(12f), dp(6f)); isClickable = true; isFocusable = true
                setOnClickListener { dismissRunnable?.let { mainHandler.removeCallbacks(it) }; dismissCapsule(capsule, d); onAct() }
            }.also { bindPressScale(it, 0.92f) }
        }
        val applyStyle = {
            val txtCol = DesignTokens.capsuleTextColor(activity); val actCol = DesignTokens.capsuleActionColor(activity)
            capsule.background = DesignTokens.frostedCapsuleDrawable(activity)
            iconBg.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(ColorUtils.setAlphaComponent(actCol, 38)) }
            iconView.imageTintList = ColorStateList.valueOf(actCol); msgView.setTextColor(txtCol)
            actionBtn?.apply { setTextColor(actCol); background = GradientDrawable().apply { cornerRadius = 14f * d; setColor(ColorUtils.setAlphaComponent(actCol, 32)) } }
            Unit
        }
        applyStyle(); capsule.addView(iconBg); capsule.addView(msgView); actionBtn?.let { capsule.addView(it) }

        val sysBottom = ViewCompat.getRootWindowInsets(decor)?.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())?.bottom ?: 0
        val decorHeight = decor.height; var highestBottomBarOffset = 0
        fun checkBottomAnchor(v: View?) {
            if (v != null && v.visibility == View.VISIBLE && v.height > 0 && decorHeight > 0) {
                val loc = IntArray(2); v.getLocationInWindow(loc)
                if (loc[1] in 1 until decorHeight) highestBottomBarOffset = maxOf(highestBottomBarOffset, (decorHeight - loc[1]) + dp(22f))
            }
        }
        checkBottomAnchor(activity.findViewById(R.id.floating_dock)); checkBottomAnchor(activity.findViewById(R.id.fab))
        fun scanVisibleBottomCards(vg: ViewGroup) {
            for (i in 0 until vg.childCount) {
                val c = vg.getChildAt(i)
                if (c.visibility == View.VISIBLE && c.alpha > 0.5f && c is com.google.android.material.card.MaterialCardView && c.height in dp(44f)..dp(160f)) {
                    val loc = IntArray(2); c.getLocationInWindow(loc)
                    val bottomGap = decorHeight - (loc[1] + c.height)
                    if (loc[1] > decorHeight / 2 && bottomGap <= sysBottom + dp(100f)) checkBottomAnchor(c)
                } else if (c is ViewGroup && c.visibility == View.VISIBLE) scanVisibleBottomCards(c)
            }
        }
        scanVisibleBottomCards(decor)
        val lp = FrameLayout.LayoutParams(
            if (action != null) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        ).apply { leftMargin = dp(20f); rightMargin = dp(20f); bottomMargin = if (highestBottomBarOffset > 0) highestBottomBarOffset else sysBottom + dp(104f) }

        capsule.alpha = 0f; capsule.translationY = 12f * d; capsule.scaleX = 0.95f; capsule.scaleY = 0.95f
        decor.addView(capsule, lp); activeBannerRef = WeakReference(capsule); activeBannerStyler = applyStyle
        capsule.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f).setDuration(200L).setInterpolator(FastOutSlowInInterpolator()).start()
        val task = Runnable { dismissCapsule(capsule, d) }; dismissRunnable = task
        mainHandler.postDelayed(task, customDurationMs ?: if (action != null) 4500L else if (isLengthLong) 3400L else 2100L)
        true
    }.getOrDefault(false)

    fun startActivity(action: String = Intent.ACTION_VIEW, uri: String): Boolean = runCatching {
        app.startActivity(Intent(action, Uri.parse(uri)).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    }.getOrDefault(false)
    fun openLink(url: String): Boolean = startActivity(uri = url)
    fun copyText(text: String) = app.getSystemService<ClipboardManager>()?.setPrimaryClip(ClipData.newPlainText(app.getString(R.string.app_name), text))
    fun pasteText(): String? = app.getSystemService<ClipboardManager>()?.primaryClip?.getItemAt(0)?.text?.toString()
    fun bindPressScale(view: View, downScale: Float = 0.95f) {
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> { v.animate().cancel(); v.animate().scaleX(downScale).scaleY(downScale).setDuration(100L).setInterpolator(FastOutSlowInInterpolator()).start() }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> { v.animate().cancel(); v.animate().scaleX(1f).scaleY(1f).setDuration(180L).setInterpolator(FastOutSlowInInterpolator()).start() }
            }; false
        }
    }
}
