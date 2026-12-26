package com.artisha.vpn.core

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AppTraffic(val label: String, val packageName: String, val rxBytes: Long, val txBytes: Long) {
    val total: Long get() = rxBytes + txBytes
}

data class TrafficDay(val day: String, val rxBytes: Long, val txBytes: Long) {
    val total: Long get() = rxBytes + txBytes
}

/**
 * Local-only traffic history. Daily totals and the top apps of the latest VPN session are
 * stored in SharedPreferences; nothing leaves the device.
 */
object TrafficUsageStore {
    private const val PREFS = "artisha_traffic_history"
    private const val KEY_DAYS = "days"
    private const val KEY_APPS = "last_session_apps"
    private const val MAX_DAYS = 30

    var days by mutableStateOf<List<TrafficDay>>(emptyList())
        private set
    var lastSessionApps by mutableStateOf<List<AppTraffic>>(emptyList())
        private set
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        days = runCatching {
            val array = JSONArray(prefs.getString(KEY_DAYS, "[]"))
            (0 until array.length()).mapNotNull { i ->
                val item = array.optJSONObject(i) ?: return@mapNotNull null
                TrafficDay(item.optString("day"), item.optLong("rx"), item.optLong("tx"))
            }.filter { it.day.isNotBlank() }.sortedByDescending { it.day }.take(MAX_DAYS)
        }.getOrDefault(emptyList())
        lastSessionApps = runCatching {
            val array = JSONArray(prefs.getString(KEY_APPS, "[]"))
            (0 until array.length()).mapNotNull { i ->
                val item = array.optJSONObject(i) ?: return@mapNotNull null
                AppTraffic(item.optString("label"), item.optString("packageName"), item.optLong("rx"), item.optLong("tx"))
            }.filter { it.total > 0 }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun addSession(context: Context, apps: List<AppTraffic>, rxBytes: Long, txBytes: Long) {
        load(context)
        if (rxBytes <= 0 && txBytes <= 0 && apps.all { it.total == 0L }) return
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val updated = days.toMutableList()
        val existing = updated.indexOfFirst { it.day == day }
        if (existing >= 0) {
            val item = updated[existing]
            updated[existing] = item.copy(rxBytes = item.rxBytes + rxBytes, txBytes = item.txBytes + txBytes)
        } else {
            updated.add(TrafficDay(day, rxBytes, txBytes))
        }
        days = updated.sortedByDescending { it.day }.take(MAX_DAYS)
        if (apps.isNotEmpty()) lastSessionApps = apps.filter { it.total > 0 }.sortedByDescending { it.total }.take(12)
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val dayArray = JSONArray()
        days.forEach { dayArray.put(JSONObject().put("day", it.day).put("rx", it.rxBytes).put("tx", it.txBytes)) }
        val appArray = JSONArray()
        lastSessionApps.forEach { appArray.put(JSONObject().put("label", it.label).put("packageName", it.packageName).put("rx", it.rxBytes).put("tx", it.txBytes)) }
        prefs.edit().putString(KEY_DAYS, dayArray.toString()).putString(KEY_APPS, appArray.toString()).apply()
    }

    fun clear(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        days = emptyList(); lastSessionApps = emptyList()
    }
}
