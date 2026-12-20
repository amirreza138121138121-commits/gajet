package com.worldclock.widget

import android.content.Context

/** Saves which time zone and label each of the 3 clocks uses, per widget. */
object ClockStore {
    private const val PREFS = "world_clock_prefs"

    val DEFAULT_ZONES = arrayOf("America/New_York", "Europe/London", "Europe/Berlin")
    val DEFAULT_LABELS = arrayOf("New York", "London", "Berlin")

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun getZone(context: Context, widgetId: Int, index: Int): String =
        prefs(context).getString("zone_${widgetId}_$index", null) ?: DEFAULT_ZONES[index]

    fun getLabel(context: Context, widgetId: Int, index: Int): String =
        prefs(context).getString("label_${widgetId}_$index", null) ?: DEFAULT_LABELS[index]

    fun save(context: Context, widgetId: Int, zones: List<String>, labels: List<String>) {
        val editor = prefs(context).edit()
        for (i in 0 until 3) {
            editor.putString("zone_${widgetId}_$i", zones[i])
            editor.putString("label_${widgetId}_$i", labels[i])
        }
        editor.apply()
    }

    fun remove(context: Context, widgetId: Int) {
        val editor = prefs(context).edit()
        for (i in 0 until 3) {
            editor.remove("zone_${widgetId}_$i")
            editor.remove("label_${widgetId}_$i")
        }
        editor.apply()
    }
}
