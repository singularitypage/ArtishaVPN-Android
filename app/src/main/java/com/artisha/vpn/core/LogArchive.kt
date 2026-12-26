package com.artisha.vpn.core

import org.json.JSONObject
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/**
 * Persistent on-device journal for the last 3 days. Only already-redacted LogLine messages
 * are written. The archive is maintained locally so the user can send it on demand.
 *
 * All file work runs on one daemon thread. Reading/parsing a large 3-day journal and rewriting it
 * during pruning used to execute on the main thread in Application.onCreate and visibly delayed
 * the first frame. Public synchronous methods remain for tests and explicit snapshots.
 */
object LogArchive {
    private const val RETENTION_MS = 3L * 24 * 60 * 60 * 1000L
    private const val PRUNE_INTERVAL_MS = 30L * 60 * 1000L

    private val io = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "artisha-log-io").apply { isDaemon = true }
    }

    // Only touch these from the single io thread (or inside onIo, which serializes through it).
    private var logFile: File? = null
    private var lastPruneAt = 0L

    private fun <T> onIo(block: () -> T): T = io.submit(Callable { block() }).get()

    /**
     * Loads the journal without blocking the caller. The callback runs on the log-io thread
     * after the retained entries have been pruned; VpnRuntime updates its StateFlow safely.
     */
    fun attachAsync(file: File, onLoaded: ((List<LogLine>) -> Unit)? = null) {
        io.execute {
            val valid = runCatching { doAttach(file) }.getOrDefault(emptyList())
            runCatching { onLoaded?.invoke(valid) }
        }
    }

    /** Synchronous attach kept for tests and other non-UI callers; uses the same serialized IO. */
    fun attach(file: File): List<LogLine> = onIo { doAttach(file) }

    /** Fire-and-forget append used by VpnRuntime.addLog during normal UI and engine events. */
    fun appendAsync(entry: LogLine) {
        io.execute { doAppend(entry) }
    }

    /** Synchronous append kept for tests. */
    fun append(entry: LogLine) = onIo { doAppend(entry) }

    fun recent(): List<LogLine> = onIo {
        val file = logFile ?: return@onIo emptyList()
        readValid(file, System.currentTimeMillis())
    }

    /** Fire-and-forget clear used by the Logs screen so file rewriting never freezes UI. */
    fun clearAsync() {
        io.execute { doClear() }
    }

    /** Synchronous clear kept for tests. */
    fun clear() = onIo { doClear() }

    private fun doAttach(file: File): List<LogLine> {
        runCatching { file.parentFile?.mkdirs() }
        logFile = file
        val now = System.currentTimeMillis()
        val valid = readValid(file, now)
        write(file, valid)
        lastPruneAt = now
        return valid
    }

    private fun doAppend(entry: LogLine) {
        val file = logFile ?: return
        runCatching { file.appendText(encode(entry) + "\n", Charsets.UTF_8) }
        val now = System.currentTimeMillis()
        if (now - lastPruneAt >= PRUNE_INTERVAL_MS) {
            write(file, readValid(file, now))
            lastPruneAt = now
        }
    }

    private fun doClear() {
        val file = logFile ?: return
        write(file, emptyList())
    }

    private fun readValid(file: File, now: Long): List<LogLine> {
        if (!file.isFile) return emptyList()
        return runCatching {
            file.readLines(Charsets.UTF_8).mapNotNull { raw ->
                if (raw.isBlank()) return@mapNotNull null
                val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return@mapNotNull null
                val timestamp = obj.optLong("t", 0L)
                if (timestamp <= 0L || now - timestamp > RETENTION_MS) return@mapNotNull null
                LogLine(timestamp, obj.optInt("l", 1).coerceIn(0, 3), obj.optString("m"))
            }.filter { it.message.isNotEmpty() }.sortedBy { it.timestamp }
        }.getOrDefault(emptyList())
    }

    private fun encode(entry: LogLine): String =
        JSONObject().put("t", entry.timestamp).put("l", entry.level).put("m", entry.message).toString()

    private fun write(file: File, entries: List<LogLine>) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(entries.joinToString("\n") { encode(it) } + if (entries.isEmpty()) "" else "\n", Charsets.UTF_8)
        }
    }
}
