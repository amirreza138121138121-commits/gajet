package com.worldclock.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.TimeZone

/**
 * Lets the user pick a city/country (time zone) and a label for each of the 3 clocks.
 * Every country's time zones are listed; type a city or a country name to search.
 */
class ConfigActivity : Activity() {

    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private val zoneFields = ArrayList<AutoCompleteTextView>()
    private val labelFields = ArrayList<EditText>()
    private val displayToId = LinkedHashMap<String, String>()
    private val idToDisplay = HashMap<String, String>()

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun cityName(zoneId: String): String =
        zoneId.substringAfterLast('/').replace('_', ' ')

    private fun fallbackDisplay(zoneId: String): String =
        if (zoneId.contains('/')) "${cityName(zoneId)} ($zoneId)" else "$zoneId ($zoneId)"

    private fun displayFor(zoneId: String): String = idToDisplay[zoneId] ?: fallbackDisplay(zoneId)

    private fun register(display: String, zoneId: String) {
        var name = display
        if (displayToId.containsKey(name)) {
            name = "$display ($zoneId)"
        }
        if (!displayToId.containsKey(name)) {
            displayToId[name] = zoneId
            idToDisplay[zoneId] = name
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)

        widgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        buildZoneList()

        val scroll = ScrollView(this)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(24))
        }
        scroll.addView(
            column,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        column.addView(TextView(this).apply {
            text = "Type a city or a country name to search, then pick it from the list. " +
                "Daylight saving changes are handled automatically."
            textSize = 14f
        })

        val items = ArrayList(displayToId.keys)

        for (i in 0 until 3) {
            val currentZone = ClockStore.getZone(this, widgetId, i)

            column.addView(TextView(this).apply {
                text = "Clock ${i + 1}"
                textSize = 17f
                setTypeface(typeface, Typeface.BOLD)
                setPadding(0, dp(20), 0, 0)
            })

            val adapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, items)

            val labelField = EditText(this).apply {
                hint = "Name shown under the time"
                setSingleLine(true)
                setText(ClockStore.getLabel(this@ConfigActivity, widgetId, i))
            }

            val zoneField = AutoCompleteTextView(this).apply {
                hint = "Search city or country, e.g. Tokyo or Japan"
                setSingleLine(true)
                threshold = 1
                setAdapter(adapter)
                setSelectAllOnFocus(true)
                setText(displayFor(currentZone), false)
                setOnClickListener { showDropDown() }
                setOnItemClickListener { parent, _, position, _ ->
                    val selected = parent.getItemAtPosition(position) as String
                    val zoneId = displayToId[selected]
                    if (zoneId != null) {
                        labelField.setText(cityName(zoneId))
                    }
                }
            }

            zoneFields.add(zoneField)
            labelFields.add(labelField)
            column.addView(zoneField)
            column.addView(labelField)
        }

        column.addView(Button(this).apply {
            text = "Save"
            setOnClickListener { save() }
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(28) })

        setContentView(scroll)
    }

    /** Reads assets/zones.txt: lines of  zoneId|olderZoneId|City|Country */
    private fun buildZoneList() {
        val available = HashSet<String>()
        for (id in TimeZone.getAvailableIDs()) available.add(id)

        val entries = ArrayList<Pair<String, String>>() // display to zoneId
        try {
            assets.open("zones.txt").bufferedReader().useLines { lines ->
                for (line in lines) {
                    val parts = line.split("|")
                    if (parts.size < 4) continue
                    val zoneId: String? = when {
                        available.contains(parts[0]) -> parts[0]
                        parts[1].isNotEmpty() && available.contains(parts[1]) -> parts[1]
                        else -> null
                    }
                    if (zoneId != null) {
                        entries.add("${parts[2]}, ${parts[3]}" to zoneId)
                    }
                }
            }
        } catch (e: Exception) {
            // If the list can't be read, fall back to plain time zone names below.
        }

        if (entries.isEmpty()) {
            for (id in available) {
                if (id.contains('/') && !id.startsWith("Etc/") && !id.startsWith("SystemV/")) {
                    entries.add(fallbackDisplay(id) to id)
                }
            }
        }
        entries.add("UTC (UTC)" to "UTC")
        // Make sure the currently saved zones are always selectable.
        for (i in 0 until 3) {
            val saved = ClockStore.getZone(this, widgetId, i)
            if (entries.none { it.second == saved }) {
                entries.add(fallbackDisplay(saved) to saved)
            }
        }

        for ((display, zoneId) in entries.sortedBy { it.first }) {
            register(display, zoneId)
        }
    }

    private fun save() {
        val zones = ArrayList<String>()
        val labels = ArrayList<String>()
        for (i in 0 until 3) {
            val typed = zoneFields[i].text.toString().trim()
            val zoneId = displayToId[typed]
            if (zoneId == null) {
                Toast.makeText(
                    this,
                    "Clock ${i + 1}: please pick a city from the list",
                    Toast.LENGTH_LONG
                ).show()
                return
            }
            zones.add(zoneId)
            var label = labelFields[i].text.toString().trim()
            if (label.isEmpty()) label = cityName(zoneId)
            labels.add(label)
        }

        ClockStore.save(this, widgetId, zones, labels)
        ClockWidgetProvider.updateWidget(this, AppWidgetManager.getInstance(this), widgetId)
        ClockWidgetProvider.scheduleNextRefresh(this)

        setResult(
            RESULT_OK,
            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        )
        finish()
    }
}
