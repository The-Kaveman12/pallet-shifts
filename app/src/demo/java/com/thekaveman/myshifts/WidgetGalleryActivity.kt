package com.thekaveman.myshifts

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.thekaveman.myshifts.data.DemoData
import com.thekaveman.myshifts.widget.NextShiftWidget
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.roundToInt

/**
 * Demo build only: draws the home-screen widget at many exact sizes, with the same RemoteViews the
 * launcher gets, to check that nothing is cropped. Each box's grey edge is the widget's bounds.
 * Open with: adb shell am start -n com.thekaveman.myshifts.demo/com.thekaveman.myshifts.WidgetGalleryActivity
 * Add --es set empty for the no-shifts state, or --es set tall for the large sizes; add --ez dynamic true
 * for the wallpaper-colors style.
 */
class WidgetGalleryActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val set = intent.getStringExtra("set") ?: "small"
        val schedule = if (set == "empty") null else DemoData.schedule(LocalDate.now(), 0)
        val now = LocalDateTime.now()
        val dynamic = intent.getBooleanExtra("dynamic", false)
        val sizes = when (set) {
            "tall" -> listOf(110 to 200, 180 to 200, 250 to 260, 180 to 330, 320 to 330, 400 to 420)
            else -> listOf(
                40 to 40, 60 to 60, 75 to 75, 110 to 60, 110 to 110, 140 to 75,
                180 to 50, 180 to 75, 180 to 110, 250 to 60, 250 to 90, 250 to 110,
                320 to 75, 320 to 110, 140 to 140, 400 to 110,
            )
        }

        val density = resources.displayMetrics.density
        fun px(dp: Int) = (dp * density).roundToInt()
        val screenW = resources.displayMetrics.widthPixels / density - 16

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(8), px(36), px(8), px(8))
            setBackgroundColor(Color.rgb(40, 44, 52))
        }
        var row: LinearLayout? = null
        var rowW = 0
        for ((w, h) in sizes) {
            if (row == null || rowW + w + 8 > screenW) {
                row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                column.addView(row)
                rowW = 0
            }
            val cell = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            cell.addView(TextView(this).apply {
                text = "${w}×$h"; setTextColor(Color.LTGRAY); textSize = 10f
            })
            val box = FrameLayout(this).apply { setBackgroundColor(Color.GRAY); setPadding(1, 1, 1, 1) }
            val inner = FrameLayout(this)
            box.addView(inner, FrameLayout.LayoutParams(px(w), px(h)))
            inner.addView(NextShiftWidget.buildViews(this, w.toFloat(), h.toFloat(), schedule, now, dynamic).apply(this, inner))
            cell.addView(box, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
            row.addView(cell, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                setMargins(0, 0, px(8), px(8)); gravity = Gravity.TOP
            })
            rowW += w + 8
        }
        setContentView(ScrollView(this).apply { addView(column, MATCH_PARENT, WRAP_CONTENT) })
    }
}
