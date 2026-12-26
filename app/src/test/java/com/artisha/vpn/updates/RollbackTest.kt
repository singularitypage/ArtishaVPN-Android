package com.artisha.vpn.updates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RollbackTest {
    @Test
    fun parsesGitHubReleaseListAndSkipsDrafts() {
        val json = """
            [
              {"tag_name":"v1.8.0","name":"1.8.0","draft":false,"prerelease":false,"published_at":"2026-12-22T00:00:00Z",
               "assets":[{"name":"ArtishaConnect-1.8.0-arm64-v8a.apk","browser_download_url":"https://github.com/example/app.apk","size":33500000},
                         {"name":"latest.json","browser_download_url":"https://github.com/example/latest.json","size":1900}]},
              {"tag_name":"v9.9.9","name":"draft","draft":true,"prerelease":false,
               "assets":[{"name":"latest.json","browser_download_url":"https://github.com/example/draft.json","size":10}]},
              {"tag_name":"v1.5.0-experimental","name":"experimental","draft":false,"prerelease":true,"published_at":"2026-12-20T00:00:00Z",
               "assets":[{"name":"latest.json","browser_download_url":"https://github.com/example/old.json","size":1800}]},
              {"tag_name":"v1.0.0","name":"no manifest","draft":false,"prerelease":false,"assets":[]}
            ]
        """.trimIndent()
        val releases = parseGitHubReleases(json)
        assertEquals(3, releases.size)
        assertEquals("v1.8.0", releases[0].tag)
        assertTrue(releases[0].isOtaCapable)
        assertNotNull(releases[0].manifestAsset)
        assertEquals(2, releases[0].assets.size)
        assertTrue(releases[1].prerelease)
        assertTrue(releases[1].isOtaCapable)
        assertFalse(releases[2].isOtaCapable)
        assertNull(releases[2].manifestAsset)
    }

    @Test
    fun rollbackDateAndOtaMinimumAreStable() {
        assertEquals("22.12.2026", rollbackDateLabel("2026-12-22T00:00:00Z"))
        assertEquals("GitHub Releases", rollbackDateLabel(null))
        assertEquals(4, MIN_OTA_VERSION_CODE)
        val releases = listOf(
            RollbackRelease("v1.8.0", "1.8.0", 15, "2026-12-22", null, false),
            RollbackRelease("v1.7.2", "1.7.2", 14, "2026-12-22", null, false),
        )
        val state = RollbackUiState(phase = RollbackPhase.READY, releases = releases, selectedVersionCode = 14)
        assertEquals("1.7.2", state.selected?.versionName)
        assertTrue(state.selected!!.versionCode < 15)
        assertFalse(state.canRollback) // no APK attached to this synthetic release
    }
}
