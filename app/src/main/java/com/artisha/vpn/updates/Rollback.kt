package com.artisha.vpn.updates

import org.json.JSONArray
import org.json.JSONObject

/**
 * Oldest versionCode that shipped the built-in OTA checker. The rollback list only includes
 * releases at or above this code that have a valid OTA manifest and a matching APK.
 */
const val MIN_OTA_VERSION_CODE = 4

data class RollbackRelease(
    val tag: String,
    val versionName: String,
    val versionCode: Int,
    val publishedAt: String?,
    val apk: UpdateApk?,
    val prerelease: Boolean,
    val notes: String? = null,
)

enum class RollbackPhase { IDLE, LOADING, READY, DOWNLOADING, READY_TO_INSTALL, ERROR }

data class RollbackUiState(
    val phase: RollbackPhase = RollbackPhase.IDLE,
    val releases: List<RollbackRelease> = emptyList(),
    val selectedVersionCode: Int? = null,
    val progress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val error: String? = null,
) {
    val selected: RollbackRelease?
        get() = releases.firstOrNull { it.versionCode == selectedVersionCode }

    val canRollback: Boolean
        get() = selected?.let { it.versionCode < com.artisha.vpn.BuildConfig.VERSION_CODE && it.apk != null } == true
}

/** Parses the GitHub Releases API array into release candidates (draft releases are skipped). */
fun parseGitHubReleases(json: String): List<GitHubRelease> {
    val array = JSONArray(json)
    val result = ArrayList<GitHubRelease>(array.length())
    for (index in 0 until array.length()) {
        val item = array.optJSONObject(index) ?: continue
        if (item.optBoolean("draft", false)) continue
        val tag = item.optString("tag_name").trim()
        if (tag.isEmpty()) continue
        val assets = ArrayList<GitHubAsset>()
        item.optJSONArray("assets")?.let { list ->
            for (assetIndex in 0 until list.length()) {
                val asset = list.optJSONObject(assetIndex) ?: continue
                val name = asset.optString("name").trim()
                val url = asset.optString("browser_download_url").trim()
                if (name.isNotEmpty() && url.isNotEmpty()) {
                    assets.add(GitHubAsset(name = name, url = url, sizeBytes = asset.optLong("size", 0L).takeIf { it > 0L }))
                }
            }
        }
        result.add(
            GitHubRelease(
                tag = tag,
                name = item.optString("name").trim(),
                prerelease = item.optBoolean("prerelease", false),
                publishedAt = item.optString("published_at").trim().takeIf { it.isNotEmpty() },
                body = item.optString("body").trim().takeIf { it.isNotEmpty() },
                assets = assets,
            ),
        )
    }
    return result
}

data class GitHubAsset(val name: String, val url: String, val sizeBytes: Long?)
data class GitHubRelease(
    val tag: String,
    val name: String,
    val prerelease: Boolean,
    val publishedAt: String?,
    val body: String?,
    val assets: List<GitHubAsset>,
) {
    val manifestAsset: GitHubAsset? get() = assets.firstOrNull { it.name == "latest.json" }
    val isOtaCapable: Boolean get() = manifestAsset != null
}

internal fun rollbackDateLabel(publishedAt: String?): String {
    if (publishedAt.isNullOrBlank()) return "GitHub Releases"
    return publishedAt.take(10).let { date ->
        val parts = date.split('-')
        if (parts.size == 3) "${parts[2]}.${parts[1]}.${parts[0]}" else date
    }
}
