package com.artisha.vpn.updates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

class UpdateManifestTest {
    private val shaA = "a".repeat(64)
    private val shaB = "0123456789abcdef".repeat(4)

    private fun manifestJson(
        versionName: String = "1.4.0",
        versionCode: Int = 5,
        apks: String = """
    "arm64-v8a": {"url":"https://github.com/singularitypage/ArtishaVPN-updates/releases/download/v1.4.0/ArtishaConnect-1.4.0-arm64-v8a.apk","sha256":"${"A".repeat(64)}","sizeBytes":29030000},
    "armeabi-v7a": {"url":"https://github.com/singularitypage/ArtishaVPN-updates/releases/download/v1.4.0/ArtishaConnect-1.4.0-armeabi-v7a.apk","sha256":"$shaB"},
    "x86_64": {"url":"https://github.com/singularitypage/ArtishaVPN-updates/releases/download/v1.4.0/ArtishaConnect-1.4.0-x86_64.apk","sha256":"$shaB"},
    "universal": {"url":"https://github.com/singularitypage/ArtishaVPN-updates/releases/download/v1.4.0/ArtishaConnect-1.4.0-universal.apk","sha256":"$shaB","sizeBytes":86270000}
        """,
        schema: Int = 1,
    ): String = """
        {
          "schema": $schema,
          "versionName": "$versionName",
          "versionCode": $versionCode,
          "publishedAt": "2026-12-28T09:00:00Z",
          "notes": "• Новый экран обновлений\n• Исправления",
          "apks": { $apks }
        }
    """.trimIndent()

    @Test
    fun parsesValidManifest() {
        val manifest = UpdateManifestParser.parse(manifestJson())
        assertEquals("1.4.0", manifest.versionName)
        assertEquals(5, manifest.versionCode)
        assertEquals("2026-12-28T09:00:00Z", manifest.publishedAt)
        assertEquals("• Новый экран обновлений\n• Исправления", manifest.notes)
        assertEquals(setOf("arm64-v8a", "armeabi-v7a", "x86_64", "universal"), manifest.apks.keys)
        val arm64 = manifest.apks.getValue("arm64-v8a")
        assertEquals(shaA, arm64.sha256)
        assertEquals(29_030_000L, arm64.sizeBytes)
        assertNull(manifest.apks.getValue("armeabi-v7a").sizeBytes)
    }

    @Test
    fun choosesMatchingAbiSplitThenUniversal() {
        val manifest = UpdateManifestParser.parse(manifestJson())
        assertEquals("arm64-v8a", manifest.apkForAbis(listOf("arm64-v8a", "armeabi-v7a", "armeabi"))?.abi)
        assertEquals("armeabi-v7a", manifest.apkForAbis(listOf("armeabi-v7a", "armeabi"))?.abi)
        assertEquals("x86_64", manifest.apkForAbis(listOf("x86_64", "x86"))?.abi)
        assertEquals("universal", manifest.apkForAbis(listOf("riscv64"))?.abi)
        assertEquals("universal", manifest.apkForAbis(emptyList())?.abi)

        val withoutUniversal = UpdateManifestParser.parse(
            manifestJson(apks = """ "arm64-v8a": {"url":"https://example.org/a.apk","sha256":"$shaA"} """),
        )
        assertEquals("arm64-v8a", withoutUniversal.apkForAbis(listOf("arm64-v8a"))?.abi)
        assertNull(withoutUniversal.apkForAbis(listOf("x86_64")))
    }

    @Test
    fun comparesVersionCodesNotVersionNames() {
        val manifest = UpdateManifestParser.parse(manifestJson(versionName = "1.9.0", versionCode = 4))
        assertFalse(manifest.isNewerThan(4))
        assertFalse(manifest.isNewerThan(5))
        val newer = UpdateManifestParser.parse(manifestJson(versionName = "1.10.0-beta", versionCode = 5))
        assertTrue(newer.isNewerThan(4))
        assertFalse(newer.isNewerThan(5))
    }

    @Test
    fun rejectsInsecureOrMalformedManifests() {
        val insecure = manifestJson(apks = """ "universal": {"url":"http://example.org/app.apk","sha256":"$shaA"} """)
        assertFormatError(insecure)
        val badHash = manifestJson(apks = """ "universal": {"url":"https://example.org/app.apk","sha256":"not-a-sha"} """)
        assertFormatError(badHash)
        assertFormatError(manifestJson(versionCode = 0))
        assertFormatError(manifestJson(schema = 2))
        assertFormatError("""{"versionName":"2.0.0","versionCode":6,"apks":{}}""")
        assertFormatError("not json")
        assertFormatError("""{"versionName":"2.0.0","versionCode":6}""")
        val emptyName = manifestJson(versionName = " ")
        assertFormatError(emptyName)
    }

    @Test
    fun computesAndMatchesSha256() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", UpdateHashes.sha256Hex("abc".toByteArray()))
        val file = File.createTempFile("artisha-update-", ".apk")
        try {
            file.writeBytes("abc".toByteArray())
            assertEquals(UpdateHashes.sha256Hex("abc".toByteArray()), UpdateHashes.sha256Hex(file))
            assertTrue(UpdateHashes.matches(file, "BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD"))
            assertFalse(UpdateHashes.matches(file, "0".repeat(64)))
            assertEquals(64, UpdateHashes.sha256Hex(ByteArray(0)).length)
        } finally {
            file.delete()
        }
    }

    private fun assertFormatError(json: String) {
        try {
            val parsed = UpdateManifestParser.parse(json)
            fail("Ожидалась ошибка формата, получено: $parsed")
        } catch (expected: UpdateFormatException) {
            assertNotNull(expected.message)
        }
    }
}
