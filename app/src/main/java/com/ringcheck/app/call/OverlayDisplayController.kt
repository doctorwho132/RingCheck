package com.ringcheck.app.call

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.ringcheck.app.domain.LookupResult
import com.ringcheck.app.domain.RiskLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

/**
 * Manages a lightweight, high-contrast draggable floating caller-ID overlay card
 * over the incoming call screen using WindowManager TYPE_APPLICATION_OVERLAY.
 */
class OverlayDisplayController(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var overlayView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var refs: OverlayViewRefs? = null

    private val _isShowing = MutableStateFlow(false)
    val isShowing: StateFlow<Boolean> = _isShowing.asStateFlow()

    fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(context)

    fun showOrUpdate(result: LookupResult, isSimulated: Boolean = false) {
        if (!canDrawOverlays()) return
        mainHandler.post {
            if (overlayView == null) {
                createAndAttachOverlay(result, isSimulated)
            } else {
                bindOverlay(result, isSimulated)
            }
        }
    }

    fun dismiss() {
        mainHandler.post {
            overlayView?.let { view ->
                try {
                    windowManager.removeViewImmediate(view)
                } catch (_: Exception) {
                    try {
                        windowManager.removeView(view)
                    } catch (_: Exception) {
                    }
                }
            }
            overlayView = null
            layoutParams = null
            refs = null
            _isShowing.value = false
        }
    }

    private fun createAndAttachOverlay(result: LookupResult, isSimulated: Boolean) {
        val density = context.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val root = FrameLayout(context).apply {
            setPadding(dp(14), dp(8), dp(14), dp(8))
        }

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            elevation = dp(10).toFloat()
            clipToPadding = false
        }

        val accentBar = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(6)
            )
        }

        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(14))
        }

        // Top row: risk badge + simulated tag + close button
        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val badgeView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(10), dp(4), dp(10), dp(4))
        }

        val brandTag = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(dp(8), 0, dp(8), 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val closeBtn = TextView(context).apply {
            text = "✕"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(dp(10), dp(2), dp(4), dp(2))
            setOnClickListener { dismiss() }
        }

        topRow.addView(badgeView)
        topRow.addView(brandTag)
        topRow.addView(closeBtn)

        val labelView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(8), 0, dp(2))
        }

        val numberRegionView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(Color.parseColor("#CBD5E1"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        val detailView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(Color.parseColor("#E2E8F0"))
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(6), 0, 0)
        }

        val footerView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, dp(8), 0, 0)
        }

        body.addView(topRow)
        body.addView(labelView)
        body.addView(numberRegionView)
        body.addView(detailView)
        body.addView(footerView)

        card.addView(accentBar)
        card.addView(body)
        root.addView(
            card,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )

        @Suppress("DEPRECATION")
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(76)
        }

        // Enable smooth vertical dragging so user can reposition card if desired
        var initialY = 0
        var initialTouchY = 0f
        var dragging = false
        card.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialY = params.y
                    initialTouchY = event.rawY
                    dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val deltaY = (event.rawY - initialTouchY).toInt()
                    if (abs(deltaY) > dp(4)) dragging = true
                    params.y = (initialY + deltaY).coerceAtLeast(dp(24))
                    try {
                        windowManager.updateViewLayout(root, params)
                    } catch (_: Exception) {
                    }
                    true
                }
                MotionEvent.ACTION_UP -> dragging
                else -> false
            }
        }

        refs = OverlayViewRefs(
            card = card,
            accentBar = accentBar,
            badgeView = badgeView,
            brandTag = brandTag,
            labelView = labelView,
            numberRegionView = numberRegionView,
            detailView = detailView,
            footerView = footerView
        )
        overlayView = root
        layoutParams = params

        bindOverlay(result, isSimulated)

        try {
            windowManager.addView(root, params)
            _isShowing.value = true
        } catch (_: Exception) {
            overlayView = null
            layoutParams = null
            refs = null
            _isShowing.value = false
        }
    }

    private fun bindOverlay(result: LookupResult, isSimulated: Boolean) {
        val r = refs ?: return
        val density = context.resources.displayMetrics.density
        fun dpF(value: Int): Float = value * density

        val (accentColor, badgeBg, badgeText) = when (result.riskLevel) {
            RiskLevel.HIGH -> Triple(
                Color.parseColor("#EF4444"),
                Color.parseColor("#7F1D1D"),
                Color.parseColor("#FEE2E2")
            )
            RiskLevel.MEDIUM -> Triple(
                Color.parseColor("#F59E0B"),
                Color.parseColor("#78350F"),
                Color.parseColor("#FEF3C7")
            )
            RiskLevel.CAUTION -> Triple(
                Color.parseColor("#A855F7"),
                Color.parseColor("#581C87"),
                Color.parseColor("#F3E8FF")
            )
            RiskLevel.SAFE -> Triple(
                Color.parseColor("#22C55E"),
                Color.parseColor("#14532D"),
                Color.parseColor("#DCFCE7")
            )
            RiskLevel.UNKNOWN -> Triple(
                Color.parseColor("#38BDF8"),
                Color.parseColor("#0C4A6E"),
                Color.parseColor("#E0F2FE")
            )
        }

        r.card.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(18)
            setColor(Color.parseColor("#F20F172A"))
            setStroke((1.5f * density).toInt(), accentColor)
        }

        r.accentBar.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadii = floatArrayOf(dpF(18), dpF(18), dpF(18), dpF(18), 0f, 0f, 0f, 0f)
            setColor(accentColor)
        }

        r.badgeView.text = result.riskLevel.displayName
        r.badgeView.setTextColor(badgeText)
        r.badgeView.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(20)
            setColor(badgeBg)
        }

        r.brandTag.text = if (isSimulated) "響查・模擬測試" else "響查 RingCheck"
        r.labelView.text = result.label

        r.numberRegionView.text = buildString {
            append(result.displayNumber)
            if (result.regionInfo.isNotBlank()) {
                append("  •  ").append(result.regionInfo)
            }
        }

        if (result.detailNote.isNotBlank()) {
            r.detailView.visibility = View.VISIBLE
            r.detailView.text = result.detailNote
        } else {
            r.detailView.visibility = View.GONE
        }

        r.footerView.text = buildString {
            append("來源：").append(result.source.displayName)
            if (result.reportCount > 1) {
                append("（").append(result.reportCount).append(" 次通報）")
            }
            if (result.isOnlineChecking) {
                append("  •  正在查詢線上 API…")
            } else {
                append("  •  可上下拖曳・接聽或掛斷自動關閉")
            }
        }
    }

    private data class OverlayViewRefs(
        val card: LinearLayout,
        val accentBar: View,
        val badgeView: TextView,
        val brandTag: TextView,
        val labelView: TextView,
        val numberRegionView: TextView,
        val detailView: TextView,
        val footerView: TextView
    )
}
