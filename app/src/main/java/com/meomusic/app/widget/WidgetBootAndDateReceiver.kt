package com.meomusic.app.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Refreshes active Meo Music Smart Widgets after device boot, date change,
 * time adjustment, or timezone change so the Gregorian and Vietnamese Lunar
 * calendar display stays accurate without background polling.
 */
class WidgetBootAndDateReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        when (action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                XperiaMusicWidgetReceiver.requestUpdate(context)
            }
        }
    }
}
