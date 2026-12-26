package com.artisha.vpn.core

import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

fun formatTimer(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0)
    val hours = s / 3600
    val minutes = (s % 3600) / 60
    val seconds = s % 60
    return if (hours > 0) {
        String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

fun formatBytes(bytes: Long): String {
    val value = bytes.coerceAtLeast(0).toDouble()
    if (value < 1024) return "${bytes.coerceAtLeast(0)} Б"
    val units = arrayOf("КБ", "МБ", "ГБ", "ТБ")
    var v = value / 1024.0
    var index = 0
    while (v >= 1024 && index < units.lastIndex) {
        v /= 1024.0
        index++
    }
    val rounded = (v * 10).roundToInt() / 10.0
    val text = if (abs(rounded - rounded.toLong()) < 0.05) rounded.toLong().toString() else String.format(Locale.US, "%.1f", rounded).replace('.', ',')
    return "$text ${units[index]}"
}

fun formatSpeed(bytesPerSecond: Long): String {
    val mbps = bytesPerSecond.coerceAtLeast(0) * 8.0 / 1_000_000.0
    return String.format(Locale.US, "%.1f", mbps).replace('.', ',') + " Мбит/с"
}

/** Byte-rate label for the compact top row of the new connection button ("0 Б/с", "1,4 МБ/с"). */
fun formatByteRate(bytesPerSecond: Long): String = "${formatBytes(bytesPerSecond)}/с"

fun formatUpdatedAt(timestamp: Long, now: Long = System.currentTimeMillis()): String {
    if (timestamp <= 0L) return "ещё не обновлялась"
    val diff = now - timestamp
    return if (diff in 0 until 24 * 60 * 60 * 1000L) {
        val fmt = SimpleDateFormat("HH:mm", Locale("ru"))
        "сегодня, ${fmt.format(Date(timestamp))}"
    } else {
        val months = arrayOf("янв", "фев", "мар", "апр", "мая", "июн", "июл", "авг", "сен", "окт", "ноя", "дек")
        val cal = java.util.Calendar.getInstance()
        cal.timeInMillis = timestamp
        "${cal.get(java.util.Calendar.DAY_OF_MONTH)} ${months[cal.get(java.util.Calendar.MONTH)]}, ${
            SimpleDateFormat("HH:mm", Locale.US).format(Date(timestamp))
        }"
    }
}

fun formatUpdatedShort(timestamp: Long, now: Long = System.currentTimeMillis()): String {
    if (timestamp <= 0L) return "не обновлялась"
    val diff = now - timestamp
    return if (diff in 0 until 24 * 60 * 60 * 1000L) {
        val fmt = SimpleDateFormat("HH:mm", Locale.US)
        fmt.format(Date(timestamp))
    } else {
        val months = arrayOf("янв", "фев", "мар", "апр", "мая", "июн", "июл", "авг", "сен", "окт", "ноя", "дек")
        val cal = java.util.Calendar.getInstance()
        cal.timeInMillis = timestamp
        "${cal.get(java.util.Calendar.DAY_OF_MONTH)} ${months[cal.get(java.util.Calendar.MONTH)]}"
    }
}

fun maskSubscriptionUrl(url: String?): String {
    if (url.isNullOrBlank()) return "локальный импорт"
    return runCatching {
        val uri = URI(url)
        val scheme = uri.scheme ?: "https"
        val host = uri.host ?: return@runCatching "https://••••"
        val port = if (uri.port > 0) ":${uri.port}" else ""
        "$scheme://$host$port/••••"
    }.getOrDefault("https://••••")
}

fun cleanProfileName(raw: String?): String {
    val text = raw?.trim().orEmpty().ifBlank { "Профиль" }
    return text.replace(Regex("\\s+"), " ").take(64)
}

fun pingQuality(delayMs: Int): Int {
    return when {
        delayMs <= 0 -> 0
        delayMs < 120 -> 2
        delayMs < 300 -> 1
        else -> 0
    }
}

/** Mean absolute change between recent positive samples; null while there is not enough history. */
fun latencyJitter(history: List<Int>): Int? {
    val recent = history.filter { it > 0 }.takeLast(8)
    if (recent.size < 3) return null
    var sum = 0
    for (i in 1 until recent.size) sum += abs(recent[i] - recent[i - 1])
    return (sum.toDouble() / (recent.size - 1)).roundToInt()
}

fun latencyMedian(history: List<Int>): Int? {
    val recent = history.filter { it > 0 }.takeLast(16).sorted()
    if (recent.isEmpty()) return null
    val middle = recent.size / 2
    return if (recent.size % 2 == 0) ((recent[middle - 1] + recent[middle]) / 2) else recent[middle]
}

/** Percentage of configured profiles that did not answer the latest URLTest round. */
fun pingResponseLossPercent(totalProfiles: Int, latencies: Map<String, Int>): Int? {
    if (totalProfiles <= 0 || latencies.isEmpty()) return null
    val responded = latencies.values.count { it > 0 }
    return ((totalProfiles - responded).coerceAtLeast(0) * 100.0 / totalProfiles).roundToInt()
}
