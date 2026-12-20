package com.worldclock.widget

import android.app.Activity
import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (20 * resources.displayMetrics.density).toInt()
        val text = TextView(this).apply {
            setPadding(pad, pad, pad, pad)
            textSize = 16f
            text = "World Clock\n\n" +
                "How to add the widget:\n" +
                "1. Long-press an empty spot on your home screen.\n" +
                "2. Tap Widgets.\n" +
                "3. Find the World Clock widget and drag it to the screen.\n" +
                "4. Pick your three cities and tap Save.\n\n" +
                "Tap the widget at any time to change the cities.\n" +
                "Pinch the widget edges (long-press, then drag the handles) to resize it.\n\n" +
                "Xiaomi tip: so the date line always refreshes, open Settings > Apps > " +
                "Manage apps > World Clock, turn on Autostart, and set Battery saver to No restrictions."
        }
        setContentView(ScrollView(this).apply { addView(text) })
    }
}
