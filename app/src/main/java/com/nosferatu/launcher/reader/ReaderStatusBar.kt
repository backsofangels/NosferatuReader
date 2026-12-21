package com.nosferatu.launcher.reader

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import com.nosferatu.launcher.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Clock and battery strip at the top of the reader, refreshed by the minute tick and battery broadcasts (no timer). */
class ReaderStatusBar(private val activity: Activity) {
    private lateinit var clock: TextView
    private lateinit var percent: TextView
    private lateinit var fill: View
    private lateinit var battery: View
    private val format = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val batteryWidthPx = (18 * activity.resources.displayMetrics.density).toInt()

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = refresh(intent)
    }

    fun attach(container: FrameLayout) {
        val bar = LayoutInflater.from(activity).inflate(R.layout.reader_status_bar, container, false)
        container.addView(bar)
        container.visibility = View.VISIBLE
        clock = bar.findViewById(R.id.reader_status_clock)
        percent = bar.findViewById(R.id.reader_battery_percentage)
        fill = bar.findViewById(R.id.reader_battery_fill)
        battery = bar.findViewById(R.id.reader_status_battery)
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED).apply { addAction(Intent.ACTION_TIME_TICK) }
        refresh(activity.registerReceiver(receiver, filter))
    }

    /** Hides an item without moving the others or the strip's height. */
    fun showItems(showClock: Boolean, showBattery: Boolean) {
        clock.visibility = if (showClock) View.VISIBLE else View.INVISIBLE
        battery.visibility = if (showBattery) View.VISIBLE else View.INVISIBLE
    }

    fun detach() {
        try { activity.unregisterReceiver(receiver) } catch (_: IllegalArgumentException) { /* never attached */ }
    }

    private fun refresh(intent: Intent?) {
        clock.text = format.format(Date())
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        if (level < 0 || scale <= 0) return // a minute tick carries no battery data
        val pct = level * 100 / scale
        percent.text = "$pct%"
        fill.layoutParams = fill.layoutParams.apply { width = batteryWidthPx * pct / 100 }
    }
}
