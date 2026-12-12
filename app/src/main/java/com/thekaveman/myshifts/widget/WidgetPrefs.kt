package com.thekaveman.myshifts.widget

import android.content.Context
import android.os.Build

/** Per-widget style choices, keyed by widget id (each placed widget can differ). */
object WidgetPrefs {
    private fun prefs(context: Context) = context.getSharedPreferences("widget", Context.MODE_PRIVATE)

    /** Material You colors are Android 12+ only, so this is false on older versions. */
    val dynamicColorsSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    fun dynamicColors(context: Context, id: Int): Boolean =
        dynamicColorsSupported && prefs(context).getBoolean("dynamic_$id", false)

    fun setDynamicColors(context: Context, id: Int, on: Boolean) {
        prefs(context).edit().putBoolean("dynamic_$id", on).apply()
    }

    /** Called when widgets are removed from the home screen. */
    fun forget(context: Context, ids: IntArray) {
        val edit = prefs(context).edit()
        for (id in ids) edit.remove("dynamic_$id")
        edit.apply()
    }
}
