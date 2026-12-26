package com.artisha.vpn.updates

import com.artisha.vpn.core.RustBridge
import org.json.JSONException
import org.json.JSONObject
import java.util.Locale

/** One downloadable APK from the update channel. */
data class UpdateApk(
    val abi: String,
    val url: String,
    val sha256: String,
    val sizeBytes: Long? = null,
)

/** Update metadata published as `latest.json` in the public update repository. */
data class UpdateManifest(
    val versionName: String,
    val versionCode: Int,
    val publishedAt: String?,
    val notes: String?,
    val apks: Map<String, UpdateApk>,
) {
    fun isNewerThan(currentVersionCode: Int): Boolean = versionCode > currentVersionCode

    /**
     * Picks the best APK for the device. [abis] is ordered by preference (as Build.SUPPORTED_ABIS is);
     * an exact ABI split always wins, then the universal APK is used as a fallback.
     */
    fun apkForAbis(abis: List<String>): UpdateApk? {
        for (abi in abis) {
            apks[abi]?.let { return it }
        }
        return apks["universal"]
    }
}

class UpdateFormatException(message: String) : Exception(message)

object UpdateManifestParser {
    const val SCHEMA_VERSION = 1
    private val SHA256 = Regex("^[0-9a-fA-F]{64}$")

    fun parse(json: String): UpdateManifest {
        RustBridge.parseUpdateManifest(json)?.let { return it }
        val root = try {
            JSONObject(json)
        } catch (_: JSONException) {
            throw UpdateFormatException("Сервер обновлений вернул некорректный JSON")
        }
        val schema = root.optInt("schema", SCHEMA_VERSION)
        if (schema != SCHEMA_VERSION) {
            throw UpdateFormatException("Неподдерживаемый формат манифеста обновлений: $schema")
        }
        val versionName = root.optString("versionName").trim()
        if (versionName.isEmpty()) throw UpdateFormatException("В манифесте не указана версия")
        val versionCode = root.optInt("versionCode", 0)
        if (versionCode <= 0) throw UpdateFormatException("В манифесте не указан versionCode")

        val apkObject = root.optJSONObject("apks") ?: throw UpdateFormatException("В манифесте нет списка APK")
        val apks = linkedMapOf<String, UpdateApk>()
        val keys = apkObject.keys()
        while (keys.hasNext()) {
            val abi = keys.next()
            val item = apkObject.optJSONObject(abi) ?: throw UpdateFormatException("Некорректная запись APK «$abi»")
            val url = item.optString("url").trim()
            if (!url.startsWith("https://")) throw UpdateFormatException("Ссылка на APK должна начинаться с https://")
            val sha = item.optString("sha256").trim().lowercase(Locale.US)
            if (!SHA256.matches(sha)) throw UpdateFormatException("Некорректная SHA-256 для APK «$abi»")
            val size = if (item.has("sizeBytes") && !item.isNull("sizeBytes")) {
                item.optLong("sizeBytes", 0L).takeIf { it > 0L }
            } else {
                null
            }
            apks[abi] = UpdateApk(abi = abi, url = url, sha256 = sha, sizeBytes = size)
        }
        if (apks.isEmpty()) throw UpdateFormatException("В манифесте нет доступных APK")

        val notes = root.optString("notes").trim().takeIf { it.isNotEmpty() }?.take(4000)
        val publishedAt = root.optString("publishedAt").trim().takeIf { it.isNotEmpty() }
        return UpdateManifest(
            versionName = versionName,
            versionCode = versionCode,
            publishedAt = publishedAt,
            notes = notes,
            apks = apks,
        )
    }
}
