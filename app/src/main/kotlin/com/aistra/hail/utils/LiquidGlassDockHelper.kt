package com.aistra.hail.utils

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.graphics.*
import android.view.*
import android.view.animation.OvershootInterpolator
import androidx.core.graphics.ColorUtils
import com.aistra.hail.R
import com.aistra.hail.app.DesignTokens
import com.google.android.material.color.MaterialColors
import kotlin.math.abs
import kotlin.math.sign

object LiquidGlassDockHelper {
    @SuppressLint("ClickableViewAccessibility")
    fun attach(dock: ViewGroup) {
        val slots: List<View> = intArrayOf(R.id.dock_apps, R.id.dock_search, R.id.dock_freeze, R.id.dock_select, R.id.dock_more)
            .mapNotNull { dock.findViewById<View>(it) }
        if (slots.size != 5) return
        val parent = dock.parent as? ViewGroup ?: return
        val d = dock.resources.displayMetrics.density
        val slop = ViewConfiguration.get(dock.context).scaledTouchSlop.toFloat()

        var lensView: LensOverlayView? = null
        var snapAnim: ValueAnimator? = null
        var downX = 0f
        var lastX = 0f
        var dragging = false
        var lastTickIdx = -1

        fun unmountLens() {
            snapAnim?.cancel()
            lensView?.let { parent.removeView(it) }
            lensView = null
        }

        fun ensureLens(): LensOverlayView {
            lensView?.let { return it }
            return LensOverlayView(dock, d).also { v ->
                lensView = v
                parent.addView(v, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            }
        }

        fun slotCenterX(idx: Int): Float {
            val s = slots[idx]
            return dock.x + (s.parent as View).left + s.left + s.width / 2f
        }

        fun nearestIndex(rawX: Float): Int {
            var best = 0; var minD = Float.MAX_VALUE
            for (i in slots.indices) {
                val dist = abs(rawX - slotCenterX(i))
                if (dist < minD) { minD = dist; best = i }
            }
            return best
        }

        fun dampedX(rawX: Float): Float {
            val minX = slotCenterX(0); val maxX = slotCenterX(4)
            return when {
                rawX < minX -> minX - (minX - rawX) * 0.28f
                rawX > maxX -> maxX + (rawX - maxX) * 0.28f
                else -> rawX
            }
        }

        val listener = object : View.OnTouchListener {
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                val rawX = dock.x + e.x + (if (v !== dock) ((v.parent as View).left + v.left).toFloat() else 0f)
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        snapAnim?.cancel()
                        downX = rawX; lastX = rawX; dragging = false
                        lastTickIdx = nearestIndex(rawX)
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (!dragging && abs(rawX - downX) > slop * 1.15f) {
                            dragging = true
                            v.parent?.requestDisallowInterceptTouchEvent(true)
                            slots.forEach { it.isPressed = false }
                            ensureLens()
                        }
                        if (dragging) {
                            val vx = (rawX - lastX).coerceIn(-48f * d, 48f * d)
                            lastX = rawX
                            val curX = dampedX(rawX)
                            val idx = nearestIndex(curX)
                            if (idx != lastTickIdx) {
                                lastTickIdx = idx
                                dock.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                            lensView?.updateState(curX, vx, 1f)
                            return true
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (dragging) {
                            dragging = false
                            val curLens = lensView ?: return true
                            val targetIdx = nearestIndex(curLens.centerX)
                            val startX = curLens.centerX
                            val endX = slotCenterX(targetIdx)
                            val startVx = curLens.velX
                            snapAnim = ValueAnimator.ofFloat(0f, 1f).apply {
                                duration = 260L
                                interpolator = OvershootInterpolator(1.35f)
                                addUpdateListener { anim ->
                                    val t = anim.animatedValue as Float
                                    val x = startX + (endX - startX) * t
                                    curLens.updateState(x, startVx * (1f - t), 1f - t * 0.35f)
                                }
                                addListener(object : android.animation.AnimatorListenerAdapter() {
                                    override fun onAnimationEnd(animation: android.animation.Animator) {
                                        unmountLens()
                                        if (e.actionMasked == MotionEvent.ACTION_UP) {
                                            slots[targetIdx].performClick()
                                        }
                                    }
                                })
                                start()
                            }
                            return true
                        }
                    }
                }
                return false
            }
        }

        dock.setOnTouchListener(listener)
        slots.forEach { it.setOnTouchListener(listener) }
    }

    private class LensOverlayView(private val dock: ViewGroup, private val d: Float) : View(dock.context) {
        var centerX = 0f; private set
        var velX = 0f; private set
        private var intensity = 1f
        private val clipPath = Path()
        private val rect = RectF()
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f * d }
        private val dispPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.0f * d }

        init { isClickable = false; isFocusable = false }

        fun updateState(cx: Float, vx: Float, alphaFactor: Float) {
            centerX = cx; velX = vx; intensity = alphaFactor.coerceIn(0f, 1f)
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            if (dock.visibility != VISIBLE || dock.alpha <= 0.05f) return
            val stretch = (abs(velX) / (48f * d)).coerceIn(0f, 1f) * 0.16f
            val baseW = 64f * d * (1f + stretch)
            val baseH = 74f * d * (1f - stretch * 0.55f)
            val cy = dock.y + dock.height / 2f
            rect.set(centerX - baseW / 2f, cy - baseH / 2f, centerX + baseW / 2f, cy + baseH / 2f)
            val rx = baseW * 0.46f

            // 1. 1.24x 实时放大折射内容
            clipPath.reset()
            clipPath.addRoundRect(rect, rx, rx, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(clipPath)
            val scale = 1f + 0.24f * intensity
            canvas.translate(centerX, cy)
            canvas.scale(scale, scale)
            canvas.translate(-centerX + dock.x, -cy + dock.y)
            dock.draw(canvas)
            canvas.restore()

            // 2. 玻璃微光填充 + RGB 微色散 + 45° 菲涅尔高光亮边
            val pureBlack = DesignTokens.isPureBlackMode(context)
            val isDark = pureBlack || DesignTokens.isCapsuleDark(context)
            val pri = MaterialColors.getColor(context, androidx.appcompat.R.attr.colorPrimary, Color.CYAN)

            fillPaint.shader = LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                ColorUtils.setAlphaComponent(Color.WHITE, if (pureBlack) 18 else if (isDark) 34 else 90),
                ColorUtils.setAlphaComponent(Color.WHITE, 4),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(rect, rx, rx, fillPaint)

            if (!pureBlack) {
                val shift = (1.1f * d) * (1f + sign(velX) * 0.3f)
                dispPaint.color = ColorUtils.setAlphaComponent(pri, (75 * intensity).toInt())
                rect.offset(shift, 0f)
                canvas.drawRoundRect(rect, rx, rx, dispPaint)
                rect.offset(-shift, 0f)
            }

            rimPaint.shader = LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                intArrayOf(
                    ColorUtils.setAlphaComponent(Color.WHITE, ((if (pureBlack) 95 else if (isDark) 165 else 235) * intensity).toInt()),
                    ColorUtils.setAlphaComponent(pri, (60 * intensity).toInt()),
                    ColorUtils.setAlphaComponent(Color.WHITE, ((if (isDark) 30 else 65) * intensity).toInt())
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(rect, rx, rx, rimPaint)
        }
    }
}
