package com.thekaveman.myshifts.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.thekaveman.myshifts.data.ScheduleRepository
import com.thekaveman.myshifts.ui.PalletShiftsTheme
import java.time.LocalDateTime

/**
 * "Widget settings" for one placed widget: opened from the launcher (long-press the widget on
 * Android 12+). Not shown when a widget is added; it starts with the brand colors.
 */
class WidgetStyleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)

        // Only act on one of our own widgets: this screen is reachable by any app that knows its name.
        val id = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        val manager = AppWidgetManager.getInstance(this)
        val ours = ComponentName(this, NextShiftWidget::class.java)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID || manager.getAppWidgetInfo(id)?.provider != ours) {
            finish()
            return
        }
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))

        // Preview at the widget's real size, scaled down to fit the screen if needed.
        val size = NextShiftWidget.sizesOf(manager.getAppWidgetOptions(id)).first()
        val schedule = ScheduleRepository.cached(this)

        enableEdgeToEdge()
        setContent {
            PalletShiftsTheme {
                StyleScreen(
                    initial = WidgetPrefs.dynamicColors(this, id),
                    previewWidth = size.width.coerceIn(60f, 320f),
                    previewHeight = size.height.coerceIn(60f, 280f),
                    preview = { frame, dynamic ->
                        frame.removeAllViews()
                        val views = NextShiftWidget.buildViews(
                            this, size.width.coerceIn(60f, 320f), size.height.coerceIn(60f, 280f),
                            schedule, LocalDateTime.now(), dynamic,
                        )
                        frame.addView(views.apply(this, frame))
                    },
                    onChange = { on ->
                        WidgetPrefs.setDynamicColors(this, id, on)
                        NextShiftWidget.update(this, id)
                    },
                    onDone = { finish() },
                )
            }
        }
    }
}

@Composable
private fun StyleScreen(
    initial: Boolean,
    previewWidth: Float,
    previewHeight: Float,
    preview: (FrameLayout, Boolean) -> Unit,
    onChange: (Boolean) -> Unit,
    onDone: () -> Unit,
) {
    var dynamic by remember { mutableStateOf(initial) }
    fun set(on: Boolean) {
        dynamic = on
        onChange(on)
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text("Widget style", style = MaterialTheme.typography.headlineSmall)

            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                AndroidView(
                    factory = { FrameLayout(it) },
                    update = { preview(it, dynamic) },
                    modifier = Modifier.size(previewWidth.dp, previewHeight.dp),
                )
            }

            if (WidgetPrefs.dynamicColorsSupported) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { set(!dynamic) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Match wallpaper colors", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Use your phone's Material You colors, light or dark with the system. " +
                                "Off: Pallet Shifts navy and red.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                    Switch(checked = dynamic, onCheckedChange = { set(it) })
                }
            } else {
                Text(
                    "Matching wallpaper colors needs Android 12 or newer.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Button(onClick = onDone) { Text("Done") }
            }
        }
    }
}
