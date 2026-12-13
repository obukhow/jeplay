package com.shilapi.xcertplay

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.shilapi.xcertplay.host.R

/**
 * Branded waiting face for the instrument-cluster Presentation until CarPlay stream 111 arrives:
 * light city-map backdrop, JePlay mark, and “waiting for connection”.
 */
internal object JaecooClusterWaitingOverlay {
    private val SCRIM = Color.argb(170, 248, 250, 252)
    private val TITLE = Color.rgb(28, 36, 48)
    private val SUBTITLE = Color.rgb(90, 102, 118)
    private val ACCENT = Color.rgb(110, 92, 168)

    fun create(context: android.content.Context): View {
        val density = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val root = FrameLayout(context).apply {
            contentDescription = context.getString(R.string.cluster_waiting_for_map)
            // Opaque so SurfaceView does not flash black through before the stream.
            setBackgroundColor(Color.rgb(236, 240, 245))
        }

        root.addView(
            ImageView(context).apply {
                setImageResource(R.drawable.cluster_waiting_map)
                scaleType = ImageView.ScaleType.CENTER_CROP
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            },
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )

        root.addView(
            View(context).apply { setBackgroundColor(SCRIM) },
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )

        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val logoSize = dp(72)
        column.addView(
            ImageView(context).apply {
                val icon = runCatching {
                    context.packageManager.getApplicationIcon(context.applicationInfo)
                }.getOrNull()
                if (icon != null) setImageDrawable(icon)
                else setImageResource(R.drawable.ic_carplay)
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = context.getString(R.string.app_name)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.WHITE)
                }
                setPadding(dp(10), dp(10), dp(10), dp(10))
                elevation = 4f * density
            },
            LinearLayout.LayoutParams(logoSize, logoSize).apply { bottomMargin = dp(14) },
        )

        column.addView(
            TextView(context).apply {
                text = context.getString(R.string.app_name)
                setTextColor(TITLE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                letterSpacing = 0.04f
                gravity = Gravity.CENTER
            },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = dp(6) },
        )

        column.addView(
            TextView(context).apply {
                text = context.getString(R.string.cluster_waiting_for_map)
                setTextColor(SUBTITLE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                gravity = Gravity.CENTER
                maxLines = 2
            },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                bottomMargin = dp(18)
                leftMargin = dp(24)
                rightMargin = dp(24)
            },
        )

        column.addView(
            ProgressBar(context).apply {
                isIndeterminate = true
                indeterminateTintList = ColorStateList.valueOf(ACCENT)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            },
            LinearLayout.LayoutParams(dp(28), dp(28)),
        )

        root.addView(
            column,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER,
            ),
        )
        return root
    }
}
