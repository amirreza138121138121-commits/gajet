package com.worldclock.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class ClockWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (id in appWidgetIds) {
            updateWidget(context, appWidgetManager, id)
        }
        scheduleNextRefresh(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        // Called when the widget is resized: recompute text sizes.
        updateWidget(context, appWidgetManager, appWidgetId)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            ClockStore.remove(context, id)
        }
    }

    override fun onEnabled(context: Context) {
        scheduleNextRefresh(context)
    }

    override fun onDisabled(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(refreshIntent(context))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_REFRESH,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                refreshAll(context)
                scheduleNextRefresh(context)
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.worldclock.widget.ACTION_REFRESH"

        private val TIME_IDS = intArrayOf(R.id.time1, R.id.time2, R.id.time3)
        private val CITY_IDS = intArrayOf(R.id.city1, R.id.city2, R.id.city3)
        private val DATE_IDS = intArrayOf(R.id.date1, R.id.date2, R.id.date3)

        private fun widgetIds(context: Context): IntArray {
            val manager = AppWidgetManager.getInstance(context)
            return manager.getAppWidgetIds(ComponentName(context, ClockWidgetProvider::class.java))
        }

        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            for (id in widgetIds(context)) {
                updateWidget(context, manager, id)
            }
        }

        fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_clock)

            // --- Text sizes follow the widget size ---
            val options = manager.getAppWidgetOptions(widgetId)
            var minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
            var minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 180)
            if (minW <= 0) minW = 250
            if (minH <= 0) minH = 180
            val usableW = (minW - 24).coerceAtLeast(60).toFloat()
            val usableH = (minH - 24).coerceAtLeast(60).toFloat()
            val rowH = usableH / 3f
            val timeSize = minOf(rowH / 1.75f, usableW / 5.0f).coerceIn(12f, 56f)
            val citySize = (timeSize * 0.42f).coerceIn(9f, 24f)
            val dateSize = (citySize * 0.85f).coerceAtLeast(8f)

            val dateFormat = SimpleDateFormat("d MMM yyyy", Locale.ENGLISH)

            for (i in 0 until 3) {
                val zoneId = ClockStore.getZone(context, widgetId, i)
                val zone = TimeZone.getTimeZone(zoneId)
                dateFormat.timeZone = zone

                // The clock itself is a TextClock: Android keeps it ticking and
                // applies daylight-saving rules for the zone automatically.
                views.setString(TIME_IDS[i], "setTimeZone", zoneId)
                views.setTextViewTextSize(TIME_IDS[i], TypedValue.COMPLEX_UNIT_SP, timeSize)

                views.setTextViewText(CITY_IDS[i], ClockStore.getLabel(context, widgetId, i))
                views.setTextViewTextSize(CITY_IDS[i], TypedValue.COMPLEX_UNIT_SP, citySize)

                views.setTextViewText(DATE_IDS[i], dateFormat.format(Date()))
                views.setTextViewTextSize(DATE_IDS[i], TypedValue.COMPLEX_UNIT_SP, dateSize)
            }

            // Tapping the widget opens the settings screen.
            val configIntent = Intent(context, ConfigActivity::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                data = Uri.parse("worldclock://widget/$widgetId")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val configPending = PendingIntent.getActivity(
                context,
                widgetId,
                configIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.root, configPending)

            manager.updateAppWidget(widgetId, views)
        }

        private fun refreshIntent(context: Context): PendingIntent {
            val intent = Intent(context, ClockWidgetProvider::class.java).setAction(ACTION_REFRESH)
            return PendingIntent.getBroadcast(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun nextMidnight(zone: TimeZone, now: Long): Long {
            val cal = Calendar.getInstance(zone)
            cal.timeInMillis = now
            cal.add(Calendar.DAY_OF_YEAR, 1)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            return cal.timeInMillis
        }

        /**
         * Only the date line needs refreshing (the clocks tick by themselves).
         * Refresh at the next midnight of any of the selected zones, and at
         * least every 30 minutes as a safety net.
         */
        fun scheduleNextRefresh(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val now = System.currentTimeMillis()
            var next = now + 30 * 60 * 1000L
            for (id in widgetIds(context)) {
                for (i in 0 until 3) {
                    val zone = TimeZone.getTimeZone(ClockStore.getZone(context, id, i))
                    val midnight = nextMidnight(zone, now)
                    if (midnight < next) next = midnight
                }
            }
            alarmManager.set(AlarmManager.RTC, next + 1000L, refreshIntent(context))
        }
    }
}
