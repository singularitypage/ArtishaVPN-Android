package com.artisha.vpn.core

import com.artisha.vpn.rust.RustCore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import com.artisha.vpn.updates.UpdateApk
import com.artisha.vpn.updates.UpdateManifest

/**
 * Safe Kotlin↔Rust bridge for the experimental 1.4.0 build.
 * Every native call is wrapped; null means "use the Kotlin fallback" and never breaks VPN startup.
 */
internal object RustBridge {
    fun parseText(input: String, sourceId: String): List<Profile>? {
        if (!RustCore.isAvailable) return null
        val response = runCatching { JSONObject(RustCore.nativeParseText(input, sourceId)) }.getOrNull()
            ?: return null
        if (!response.optBoolean("ok", false)) return null
        val profiles = response.optJSONArray("profiles") ?: return null
        return runCatching {
            (0 until profiles.length()).map { index ->
                val item = profiles.getJSONObject(index)
                Profile(
                    id = item.getString("id"),
                    name = item.getString("name"),
                    type = item.getString("type"),
                    server = item.getString("server"),
                    port = item.getInt("port"),
                    outboundJson = item.getJSONObject("outbound").toString(),
                    subscriptionId = item.optString("subscriptionId", sourceId),
                )
            }
        }.getOrNull()
    }

    fun buildConfig(selected: Profile, allProfiles: List<Profile>, settings: AppSettings, ruleDir: File): String? {
        if (!RustCore.isAvailable) return null
        return runCatching {
            val profilesArray = JSONArray()
            val seen = HashSet<String>()
            for (profile in allProfiles + selected) {
                if (seen.add(profile.id)) profilesArray.put(profileJson(profile))
            }
            val settingsJson = JSONObject()
                .put("routingMode", settings.routingMode.name)
                .put("bypassRu", settings.bypassRu)
                .put("blockAds", settings.blockAds)
                .put("autoSelectServer", settings.autoSelectServer)
                .put("killSwitch", settings.killSwitch)
                .put("showMemoryUsage", settings.showMemoryUsage)
                .put("dnsProvider", settings.dnsProvider.name)
                .put("customDns", settings.customDns)
                .put(
                    "customRules",
                    JSONArray().apply {
                        settings.customRules.forEach { rule ->
                            put(JSONObject().put("value", rule.value).put("action", rule.action.name))
                        }
                    },
                )
                .toString()
            val response = JSONObject(
                RustCore.nativeBuildConfig(
                    selected.id,
                    profilesArray.toString(),
                    settingsJson,
                    ruleDir.absolutePath,
                ),
            )
            if (response.optBoolean("ok", false)) response.optString("config").takeIf { it.isNotBlank() } else null
        }.getOrNull()
    }

    private fun profileJson(profile: Profile): JSONObject = JSONObject()
        .put("id", profile.id)
        .put("name", profile.name)
        .put("type", profile.type)
        .put("server", profile.server)
        .put("port", profile.port)
        .put("subscriptionId", profile.subscriptionId)
        .put("outbound", JSONObject(profile.outboundJson))

    fun parseUpdateManifest(json: String): UpdateManifest? {
        if (!RustCore.isAvailable) return null
        return runCatching {
            val response = JSONObject(RustCore.nativeParseUpdateManifest(json))
            if (!response.optBoolean("ok", false)) return null
            val manifest = response.optJSONObject("manifest") ?: return null
            val apksObject = manifest.optJSONObject("apks") ?: return null
            val apks = linkedMapOf<String, UpdateApk>()
            val keys = apksObject.keys()
            while (keys.hasNext()) {
                val abi = keys.next()
                val item = apksObject.optJSONObject(abi) ?: continue
                apks[abi] = UpdateApk(
                    abi = abi,
                    url = item.optString("url"),
                    sha256 = item.optString("sha256"),
                    sizeBytes = if (item.isNull("sizeBytes")) null else item.optLong("sizeBytes").takeIf { it > 0L },
                )
            }
            UpdateManifest(
                versionName = manifest.optString("versionName"),
                versionCode = manifest.optInt("versionCode"),
                publishedAt = if (manifest.isNull("publishedAt")) null else manifest.optString("publishedAt"),
                notes = if (manifest.isNull("notes")) null else manifest.optString("notes"),
                apks = apks,
            )
        }.getOrNull()
    }

    fun parseRemoteMetadata(userinfo: String, updateInterval: String): SubscriptionRemoteMeta? {
        if (!RustCore.isAvailable) return null
        return runCatching {
            val value = JSONObject(RustCore.nativeParseRemoteMetadata(userinfo, updateInterval))
            SubscriptionRemoteMeta(
                usedBytes = value.optLong("usedBytes", 0L),
                totalBytes = value.optLong("totalBytes", 0L),
                expiresAt = value.optLong("expiresAt", 0L),
                updateIntervalHours = value.optInt("updateIntervalHours", 24),
            )
        }.getOrNull()
    }

    fun redactLog(message: String): String? {
        if (!RustCore.isReady || !RustCore.isAvailable) return null
        return runCatching { RustCore.nativeRedactLog(message) }.getOrNull()
    }

    /** Shared origin/host rules from Rust; null keeps the proven Kotlin fallback. */
    fun configOrigin(profileServer: String?, subscriptionUrl: String?, localImport: Boolean): String? {
        if (!RustCore.isAvailable) return null
        return runCatching {
            RustCore.nativeConfigOrigin(profileServer.orEmpty(), subscriptionUrl.orEmpty(), localImport)
        }.getOrNull()
    }

    /** Shared, privacy-safe subscription label; null keeps the Kotlin fallback. */
    fun subscriptionLabel(title: String?, subscriptionUrl: String?, localImport: Boolean): String? {
        if (!RustCore.isAvailable) return null
        return runCatching {
            RustCore.nativeSubscriptionLabel(title.orEmpty(), subscriptionUrl.orEmpty(), localImport)
        }.getOrNull()
    }

    fun sha256File(path: String): String? {
        if (!RustCore.isAvailable) return null
        return runCatching { RustCore.nativeSha256File(path) }.getOrNull()?.takeIf { it.length == 64 }
    }
}
