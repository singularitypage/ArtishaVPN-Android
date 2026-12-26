package com.artisha.vpn.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class TelemetryLogTest {
    @Test
    fun configOriginRecognizesOnlyOfficialHosts() {
        assertEquals("own", Telemetry.originOf("https://artishavpn.hopto.org/sub/abc", false, "artishavpn.hopto.org"))
        assertEquals("own", Telemetry.originOf("https://sub.artishavpn.hopto.org/sub/abc", false, "node.example.org"))
        assertEquals("third_party", Telemetry.originOf("https://evil.artishavpn.hopto.org.attacker.net/sub", false, "evil.example"))
        assertEquals("third_party", Telemetry.originOf("https://provider.example/sub", false, "provider.example"))
        assertEquals("third_party", Telemetry.originOf(null, true, "artishavpn.hopto.org"))
        assertEquals("", Telemetry.originOf(null, false, ""))
    }

    @Test
    fun archiveKeepsOnlyLastThreeDaysAndIsClearedByUser() {
        val file = File.createTempFile("artisha-log-test", ".jsonl")
        val now = System.currentTimeMillis()
        val old = now - 3L * 24 * 60 * 60 * 1000 - 60_000
        file.writeText(
            JSONObject().put("t", old).put("l", 1).put("m", "old entry").toString() + "\n" +
                JSONObject().put("t", now).put("l", 1).put("m", "recent entry").toString() + "\n",
            Charsets.UTF_8,
        )
        val restored = LogArchive.attach(file)
        assertEquals(listOf("recent entry"), restored.map { it.message })
        assertTrue(file.readText(Charsets.UTF_8).contains("recent entry"))
        assertTrue(!file.readText(Charsets.UTF_8).contains("old entry"))
        LogArchive.append(LogLine(now + 1, 2, "new entry"))
        assertEquals("new entry", LogArchive.recent().last().message)
        LogArchive.clear()
        assertTrue(LogArchive.recent().isEmpty())
        file.delete()
    }

    @Test
    fun asyncArchiveAttachAndAppendAreSerializedOnBackgroundThread() {
        val file = File.createTempFile("artisha-log-async", ".jsonl")
        val now = System.currentTimeMillis()
        file.writeText(
            (0 until 25).joinToString("\n") {
                JSONObject().put("t", now - it * 10).put("l", 1).put("m", "entry $it").toString()
            } + "\n",
            Charsets.UTF_8,
        )
        val done = CountDownLatch(1)
        val callbackThread = arrayOfNulls<Thread>(1)
        LogArchive.attachAsync(file) { restored ->
            callbackThread[0] = Thread.currentThread()
            assertEquals(25, restored.size)
            done.countDown()
        }
        assertTrue("archive load callback timed out", done.await(5, TimeUnit.SECONDS))
        assertEquals("artisha-log-io", callbackThread[0]?.name)

        LogArchive.appendAsync(LogLine(now + 1, 2, "new async entry"))
        assertTrue(LogArchive.recent().any { it.message == "new async entry" && it.level == 2 })

        LogArchive.clearAsync()
        assertTrue(LogArchive.recent().isEmpty())
        file.delete()
    }
}
