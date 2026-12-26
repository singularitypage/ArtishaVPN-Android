package com.artisha.vpn.core

import org.json.JSONArray
import org.json.JSONObject

/**
 * JSON codec for the persisted / backed-up [AppSettings]. Kept as pure top-level functions so the
 * defaults, backward compatibility and palette round-trip can be covered by plain JVM unit tests.
 */
internal fun encodeSettings(settings: AppSettings): String {
    return JSONObject()
        .put("selectedProfileId", settings.selectedProfileId ?: JSONObject.NULL)
        .put("routingMode", settings.routingMode.name)
        .put("bypassRu", settings.bypassRu)
        .put("blockAds", settings.blockAds)
        .put("splitMode", settings.splitMode.name)
        .put("splitPackages", JSONArray(settings.splitPackages.toList()))
        .put("autoConnect", settings.autoConnect)
        .put("autoSelectServer", settings.autoSelectServer)
        .put("killSwitch", settings.killSwitch)
        .put("showMemoryUsage", settings.showMemoryUsage)
        .put("themeMode", settings.themeMode.name)
        .put("newYearTheme", settings.newYearTheme)
        .put("dnsProvider", settings.dnsProvider.name)
        .put("customDns", settings.customDns)
        .put("appLock", settings.appLock)
        .put(
            "customRules",
            JSONArray().apply {
                settings.customRules.forEach { rule ->
                    put(JSONObject().put("value", rule.value).put("action", rule.action.name))
                }
            },
        )
        .put("autoConnectOnWifi", settings.autoConnectOnWifi)
        .put("backupSubscriptionId", settings.backupSubscriptionId)
        .put("autoRefreshOnVisit", settings.autoRefreshOnVisit)
        .put("refreshIntervalMinutes", SubscriptionRefreshPolicy.clampInterval(settings.refreshIntervalMinutes))
        .put("pingWithoutVpn", settings.pingWithoutVpn)
        .put("paletteEnabled", settings.paletteEnabled)
        .put("accentColor", AppPalette.normalizeHexColor(settings.accentColor, AppPalette.DEFAULT_ACCENT))
        .put("backgroundColor", AppPalette.normalizeHexColor(settings.backgroundColor, AppPalette.DEFAULT_BACKGROUND))
        .toString()
}

internal fun decodeSettings(raw: String?): AppSettings {
    if (raw.isNullOrBlank()) return AppSettings()
    val obj = JSONObject(raw)
    val packages = HashSet<String>()
    obj.optJSONArray("splitPackages")?.let { array ->
        for (i in 0 until array.length()) {
            val value = array.optString(i)
            if (value.isNotBlank()) packages.add(value)
        }
    }
    return AppSettings(
        selectedProfileId = if (obj.isNull("selectedProfileId")) null else obj.optString("selectedProfileId").ifBlank { null },
        routingMode = runCatching { RoutingMode.valueOf(obj.optString("routingMode")) }.getOrDefault(RoutingMode.SMART),
        bypassRu = obj.optBoolean("bypassRu", true),
        blockAds = obj.optBoolean("blockAds", false),
        splitMode = runCatching { SplitMode.valueOf(obj.optString("splitMode")) }.getOrDefault(SplitMode.OFF),
        splitPackages = packages,
        autoConnect = obj.optBoolean("autoConnect", false),
        autoSelectServer = obj.optBoolean("autoSelectServer", false),
        killSwitch = obj.optBoolean("killSwitch", false),
        showMemoryUsage = obj.optBoolean("showMemoryUsage", false),
        themeMode = runCatching { ThemeMode.valueOf(obj.optString("themeMode")) }.getOrDefault(ThemeMode.DARK),
        newYearTheme = obj.optBoolean("newYearTheme", true),
        dnsProvider = runCatching { DnsProvider.valueOf(obj.optString("dnsProvider")) }.getOrDefault(DnsProvider.CLOUDFLARE),
        customDns = obj.optString("customDns", "").ifBlank { "" },
        appLock = obj.optBoolean("appLock", false),
        customRules = runCatching {
            val array = obj.optJSONArray("customRules") ?: JSONArray()
            (0 until array.length()).mapNotNull { i ->
                val item = array.optJSONObject(i) ?: return@mapNotNull null
                val value = item.optString("value").trim()
                if (value.isEmpty()) return@mapNotNull null
                val action = runCatching { RouteAction.valueOf(item.optString("action")) }.getOrDefault(RouteAction.PROXY)
                RouteRule(value, action)
            }
        }.getOrDefault(emptyList()),
        autoConnectOnWifi = obj.optBoolean("autoConnectOnWifi", false),
        backupSubscriptionId = obj.optString("backupSubscriptionId", "").ifBlank { null },
        autoRefreshOnVisit = obj.optBoolean("autoRefreshOnVisit", true),
        refreshIntervalMinutes = SubscriptionRefreshPolicy.clampInterval(
            obj.optInt("refreshIntervalMinutes", SubscriptionRefreshPolicy.DEFAULT_INTERVAL_MINUTES),
        ),
        pingWithoutVpn = obj.optBoolean("pingWithoutVpn", true),
        paletteEnabled = obj.optBoolean("paletteEnabled", false),
        accentColor = AppPalette.normalizeHexColor(obj.optString("accentColor", AppPalette.DEFAULT_ACCENT), AppPalette.DEFAULT_ACCENT),
        backgroundColor = AppPalette.normalizeHexColor(
            obj.optString("backgroundColor", AppPalette.DEFAULT_BACKGROUND),
            AppPalette.DEFAULT_BACKGROUND,
        ),
    )
}
