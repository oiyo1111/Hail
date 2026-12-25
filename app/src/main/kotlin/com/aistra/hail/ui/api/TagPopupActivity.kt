package com.aistra.hail.ui.api

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.aistra.hail.HailApp.Companion.app
import com.aistra.hail.R
import com.aistra.hail.app.AppInfo
import com.aistra.hail.app.AppManager
import com.aistra.hail.app.FrecencyManager
import com.aistra.hail.app.HailData
import com.aistra.hail.utils.AppIconCache
import com.aistra.hail.utils.HPackages
import com.aistra.hail.utils.HUI
import com.aistra.hail.utils.NameComparator
import com.google.android.material.color.MaterialColors
import kotlinx.coroutines.launch

class TagPopupActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tagId = intent.getIntExtra("tag_id", HailData.TAG_DEFAULT)
        val tagName = intent.getStringExtra("tag_name") ?: HailData.tags.find { it.second == tagId }?.first ?: getString(R.string.app_name)
        val dp = resources.displayMetrics.density
        fun Int.dp() = (this * dp + 0.5f).toInt()

        val bgCard = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurfaceContainerLow, Color.WHITE)
        val onSurface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.BLACK)
        val primary = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary, 0xFF1976D2.toInt())

        val backdrop = FrameLayout(this).apply { setBackgroundColor(0x66000000); setOnClickListener { finish() } }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(18.dp(), 16.dp(), 18.dp(), 18.dp()); isClickable = true
            background = GradientDrawable().apply { setColor(bgCard); cornerRadius = 24.dp().toFloat() }
            layoutParams = FrameLayout.LayoutParams((resources.displayMetrics.widthPixels * 0.88f).toInt(), -2, Gravity.CENTER)
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 14.dp() } }
        header.addView(TextView(this).apply { text = tagName; textSize = 18f; setTypeface(null, Typeface.BOLD); setTextColor(onSurface); layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
        val apps = HailData.checkedList.filter { it.tagId == tagId }.sortedWith(
            compareByDescending<AppInfo> { it.pinned }.thenBy { AppManager.isAppFrozen(it.packageName) }.thenByDescending { FrecencyManager.getScore(it.packageName) }.thenComparing(NameComparator)
        )
        header.addView(TextView(this).apply {
            text = "❄️ 冻本组"; textSize = 13f; setTextColor(primary); setPadding(10.dp(), 6.dp(), 10.dp(), 6.dp())
            setOnClickListener {
                AppManager.setListFrozen(true, *apps.filterNot { it.whitelisted || AppManager.isAppFrozen(it.packageName) }.toTypedArray())?.let { HUI.showToast(R.string.msg_freeze, it) }
                finish()
            }
        })
        header.addView(TextView(this).apply { text = "✕"; textSize = 17f; setTextColor(onSurface); setPadding(10.dp(), 4.dp(), 4.dp(), 4.dp()); setOnClickListener { finish() } })
        card.addView(header)

        val grid = GridLayout(this).apply { columnCount = 4 }
        val cellW = ((resources.displayMetrics.widthPixels * 0.88f) - 36.dp()).toInt() / 4
        apps.forEach { info ->
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(4.dp(), 8.dp(), 4.dp(), 8.dp())
                layoutParams = GridLayout.LayoutParams().apply { width = cellW }
            }
            val iv = ImageView(this).apply { layoutParams = LinearLayout.LayoutParams(46.dp(), 46.dp()).apply { bottomMargin = 6.dp() } }
            lifecycleScope.launch { iv.setImageBitmap(AppIconCache.getOrLoad(this@TagPopupActivity, info.packageName, 46.dp())) }
            val frozen = AppManager.isAppFrozen(info.packageName)
            val tv = TextView(this).apply {
                text = if (frozen) "❄️${info.name}" else info.name; textSize = 11.5f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END; gravity = Gravity.CENTER; setTextColor(onSurface)
                alpha = if (frozen) 0.65f else 1.0f
            }
            cell.addView(iv); cell.addView(tv)
            cell.setOnClickListener {
                if (frozen) {
                    AppManager.setAppFrozen(info.packageName, false)
                    if (HailData.defaultTempUnfreezeOnLaunch) { HailData.addTempUnfrozenPkg(info.packageName); app.setAutoFreezeService() }
                }
                FrecencyManager.recordLaunch(info.packageName)
                HPackages.getLaunchIntentForPackage(info.packageName)?.let { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                finish()
            }
            grid.addView(cell)
        }
        card.addView(ScrollView(this).apply { addView(grid); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { height = minOf(380.dp(), -2) } })
        backdrop.addView(card)
        setContentView(backdrop)
    }
}
