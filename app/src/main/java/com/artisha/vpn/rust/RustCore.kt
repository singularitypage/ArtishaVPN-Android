package com.artisha.vpn.rust

import com.artisha.vpn.BuildConfig

/**
 * JNI entry points of ArtishaCore (`libartisha_core.so`).
 *
 * The library is optional: on the JVM/Robolectric host it cannot be loaded, and on Android any
 * loading problem is caught by [isAvailable]. Kotlin callers then transparently use the proven
 * Kotlin implementation. Native methods are kept by the R8 rule in proguard-rules.pro.
 */
object RustCore {
    private val availability: Lazy<Boolean> = lazy {
        try {
            System.loadLibrary("artisha_core")
            true
        } catch (_: Throwable) {
            false
        }
    }
    val isAvailable: Boolean get() = availability.value
    /** True only after a background preload (or another caller) has already opened the library. */
    val isReady: Boolean get() = availability.isInitialized()
    fun preload() { availability.value }

    @JvmStatic
    external fun nativeVersion(): String

    /** "own" / "third_party" / "" using the shared Rust host + provenance rules. */
    @JvmStatic
    external fun nativeConfigOrigin(profileServer: String, subscriptionUrl: String, localImport: Boolean): String

    /** Title + host label with pasted URLs sanitized; never contains path or tokens. */
    @JvmStatic
    external fun nativeSubscriptionLabel(title: String, subscriptionUrl: String, localImport: Boolean): String

    /** Input subscription text + sourceId → JSON {ok:true, profiles:[...]} or {ok:false, error}. */
    @JvmStatic
    external fun nativeParseText(input: String, sourceId: String): String

    /** selectedId, profiles JSON, settings JSON, ruleDir → JSON {ok:true, config} or {ok:false, error}. */
    @JvmStatic
    external fun nativeBuildConfig(
        selectedId: String,
        profilesJson: String,
        settingsJson: String,
        ruleDir: String,
    ): String

    /** latest.json text → JSON {ok:true, manifest:{...}} or {ok:false, error}. */
    @JvmStatic
    external fun nativeParseUpdateManifest(json: String): String

    /** Subscription-Userinfo / Profile-Update-Interval values → JSON metadata. */
    @JvmStatic
    external fun nativeParseRemoteMetadata(userinfo: String, updateInterval: String): String

    /** Masks secrets and URL paths in one log line. */
    @JvmStatic
    external fun nativeRedactLog(message: String): String

    /** Streaming SHA-256 of a file; empty string on an I/O error. */
    @JvmStatic
    external fun nativeSha256File(path: String): String

    fun version(): String? = if (isAvailable) runCatching { nativeVersion() }.getOrNull() else null

    fun displayVersion(): String = version() ?: "ArtishaCore ${BuildConfig.ARTISHA_CORE_VERSION}"
}
