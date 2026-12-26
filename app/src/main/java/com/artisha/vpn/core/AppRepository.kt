package com.artisha.vpn.core

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

class AppRepository private constructor(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val writeLock = Mutex()
    private val refreshMutex = Mutex()
    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = _state.asStateFlow()

    init {
        loadFromDisk()
    }

    private fun loadFromDisk() {
        val loadedSubscriptions = runCatching { decodeSubscriptions(prefs.getString(KEY_SUBSCRIPTIONS, null)) }.getOrElse { emptyList() }
        val loadedSettings = runCatching { decodeSettings(prefs.getString(KEY_SETTINGS, null)) }.getOrElse { AppSettings() }
        var fixedSettings = loadedSettings
        val allIds = loadedSubscriptions.flatMap { it.profiles }.map { it.id }.toSet()
        if (fixedSettings.selectedProfileId != null && fixedSettings.selectedProfileId !in allIds) {
            fixedSettings = fixedSettings.copy(selectedProfileId = pickPreferred(loadedSubscriptions.flatMap { it.profiles })?.id)
        }
        if (fixedSettings.selectedProfileId == null) {
            fixedSettings = fixedSettings.copy(selectedProfileId = pickPreferred(loadedSubscriptions.flatMap { it.profiles })?.id)
        }
        _state.value = AppState(loadedSubscriptions, fixedSettings, loaded = true)
    }

    fun currentState(): AppState = _state.value
    fun selectedProfile(): Profile? = _state.value.selectedProfile
    fun currentSettings(): AppSettings = _state.value.settings

    suspend fun importSubscription(rawInput: String, customTitle: String?): ParsedSubscription {
        val parsed = try {
            SubscriptionParser.fetch(rawInput, customTitle)
        } catch (e: SubscriptionException) {
            throw e
        } catch (e: Exception) {
            throw SubscriptionException("Не удалось разобрать ответ подписки")
        }
        val id = if (parsed.isLocal) {
            "local-" + SubscriptionParser.sha256(rawInput.trim()).take(12)
        } else {
            "sub-" + SubscriptionParser.sha256(rawInput.trim()).take(12)
        }
        val subscription = Subscription(
            id = id,
            title = parsed.title,
            url = parsed.url,
            updatedAt = System.currentTimeMillis(),
            profiles = parsed.profiles,
            isLocal = parsed.isLocal,
            usedBytes = parsed.remote.usedBytes,
            totalBytes = parsed.remote.totalBytes,
            expiresAt = parsed.remote.expiresAt,
            updateIntervalHours = if (parsed.isLocal) 0 else parsed.remote.updateIntervalHours,
        )
        writeLock.withLock {
            val current = _state.value
            val updatedList = if (current.subscriptions.any { it.id == id }) {
                current.subscriptions.map { if (it.id == id) subscription else it }
            } else {
                current.subscriptions + subscription
            }
            // An explicit import/re-import must activate the new subscription. The old code only
            // changed selection when the old profile id disappeared; because an older subscription
            // with its own ids stayed in the list, the UI showed the new servers while the tunnel
            // kept using the old (revoked) profile — looks like the new config does not work.
            val preferred = pickPreferred(parsed.profiles)?.id
            val settings = if (preferred != null) current.settings.copy(selectedProfileId = preferred) else current.settings
            _state.value = current.copy(subscriptions = updatedList, settings = settings)
            persistSubscriptionsLocked(updatedList)
            persistSettingsLocked(settings)
        }
        return parsed
    }

    suspend fun refreshSubscription(subscriptionId: String): Int {
        val subscription = _state.value.subscriptions.firstOrNull { it.id == subscriptionId }
            ?: throw SubscriptionException("Подписка не найдена")
        val url = subscription.url ?: throw SubscriptionException("Локальный профиль нельзя обновить по ссылке")
        val parsed = try {
            SubscriptionParser.fetch(url, subscription.title)
        } catch (e: SubscriptionException) {
            throw e
        } catch (e: Exception) {
            throw SubscriptionException("Не удалось обновить подписку")
        }
        writeLock.withLock {
            val current = _state.value
            val refreshed = subscription.copy(
                profiles = parsed.profiles,
                updatedAt = System.currentTimeMillis(),
                title = subscription.title.ifBlank { parsed.title },
                usedBytes = parsed.remote.usedBytes,
                totalBytes = parsed.remote.totalBytes,
                expiresAt = parsed.remote.expiresAt,
                updateIntervalHours = parsed.remote.updateIntervalHours,
            )
            val updatedList = current.subscriptions.map { if (it.id == subscriptionId) refreshed else it }
            val allIds = updatedList.flatMap { it.profiles }.map { it.id }.toSet()
            val settings = current.settings.copy(
                selectedProfileId = if (current.settings.selectedProfileId in allIds) {
                    current.settings.selectedProfileId
                } else {
                    pickPreferred(updatedList.flatMap { it.profiles })?.id
                }
            )
            _state.value = current.copy(subscriptions = updatedList, settings = settings)
            persistSubscriptionsLocked(updatedList)
            persistSettingsLocked(settings)
        }
        return parsed.profiles.size
    }

    suspend fun removeSubscription(subscriptionId: String) {
        writeLock.withLock {
            val current = _state.value
            val updatedList = current.subscriptions.filterNot { it.id == subscriptionId }
            val allIds = updatedList.flatMap { it.profiles }.map { it.id }.toSet()
            val settings = if (current.settings.selectedProfileId in allIds) {
                current.settings
            } else {
                current.settings.copy(selectedProfileId = pickPreferred(updatedList.flatMap { it.profiles })?.id)
            }
            _state.value = current.copy(subscriptions = updatedList, settings = settings)
            persistSubscriptionsLocked(updatedList)
            persistSettingsLocked(settings)
        }
    }

    fun selectProfile(profileId: String) {
        if (_state.value.profiles.none { it.id == profileId }) return
        updateSettings { it.copy(selectedProfileId = profileId, autoSelectServer = false) }
    }

    /**
     * Called when the app comes to the foreground. Uses the client's own interval setting (minimum
     * five minutes, default 60) instead of the provider's Profile-Update-Interval header. Can be
     * disabled by the user with "Обновлять подписку при заходе автоматически". Failures are isolated
     * per subscription; the mutex prevents two RESUME events from racing the same refresh.
     */
    suspend fun refreshStaleSubscriptions(now: Long = System.currentTimeMillis()): Int = refreshMutex.withLock {
        val settings = _state.value.settings
        if (!settings.autoRefreshOnVisit) return@withLock 0
        val stale = _state.value.subscriptions.filter { sub ->
            !sub.isLocal && sub.url != null &&
                SubscriptionRefreshPolicy.isDue(
                    lastUpdatedAt = sub.updatedAt,
                    now = now,
                    intervalMinutes = settings.refreshIntervalMinutes,
                    enabled = true,
                )
        }
        var refreshed = 0
        for (sub in stale) {
            runCatching { refreshSubscription(sub.id) }.onSuccess { refreshed++ }
        }
        refreshed
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val newSettings = transform(_state.value.settings)
        if (newSettings == _state.value.settings) return
        _state.value = _state.value.copy(settings = newSettings)
        persistSettingsLocked(newSettings)
    }

    fun exportSettingsBackup(): String = BACKUP_PREFIX + encodeSettings(_state.value.settings)

    fun importSettingsBackup(raw: String): Result<Unit> = runCatching {
        val text = raw.trim()
        require(text.startsWith(BACKUP_PREFIX)) { "Это не резервная копия Artisha Connect" }
        val incoming = decodeSettings(text.removePrefix(BACKUP_PREFIX))
        updateSettings { current ->
            incoming.copy(selectedProfileId = current.selectedProfileId, backupSubscriptionId = incoming.backupSubscriptionId?.takeIf { id -> _state.value.subscriptions.any { it.id == id } })
        }
    }

    /** Prefer a TCP Reality profile (usually VLESS+Reality) as the first choice, then other Reality/TCP profiles. */
    private fun pickPreferred(profiles: List<Profile>): Profile? {
        return profiles.firstOrNull { it.isReality && it.type == "vless" }
            ?: profiles.firstOrNull { it.isReality && it.type == "trojan" }
            ?: profiles.firstOrNull { it.isReality }
            ?: profiles.firstOrNull { it.type == "vless" || it.type == "trojan" }
            ?: profiles.firstOrNull()
    }

    private fun persistSubscriptionsLocked(subscriptions: List<Subscription>) {
        prefs.edit().putString(KEY_SUBSCRIPTIONS, encodeSubscriptions(subscriptions)).apply()
    }

    private fun persistSettingsLocked(settings: AppSettings) {
        prefs.edit().putString(KEY_SETTINGS, encodeSettings(settings)).apply()
    }

    private fun encodeSubscriptions(subscriptions: List<Subscription>): String {
        val array = JSONArray()
        for (sub in subscriptions) {
            val profiles = JSONArray()
            for (profile in sub.profiles) {
                profiles.put(
                    JSONObject()
                        .put("id", profile.id)
                        .put("name", profile.name)
                        .put("type", profile.type)
                        .put("server", profile.server)
                        .put("port", profile.port)
                        .put("outboundJson", profile.outboundJson)
                        .put("subscriptionId", profile.subscriptionId),
                )
            }
            array.put(
                JSONObject()
                    .put("id", sub.id)
                    .put("title", sub.title)
                    .put("url", sub.url ?: JSONObject.NULL)
                        .put("updatedAt", sub.updatedAt)
                        .put("isLocal", sub.isLocal)
                        .put("usedBytes", sub.usedBytes)
                        .put("totalBytes", sub.totalBytes)
                        .put("expiresAt", sub.expiresAt)
                        .put("updateIntervalHours", sub.updateIntervalHours)
                        .put("profiles", profiles),
            )
        }
        return array.toString()
    }

    private fun decodeSubscriptions(raw: String?): List<Subscription> {
        if (raw.isNullOrBlank()) return emptyList()
        val array = JSONArray(raw)
        val result = ArrayList<Subscription>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val profileArray = obj.optJSONArray("profiles") ?: JSONArray()
            val profiles = ArrayList<Profile>()
            for (j in 0 until profileArray.length()) {
                val p = profileArray.optJSONObject(j) ?: continue
                val id = p.optString("id")
                val type = p.optString("type")
                val server = p.optString("server")
                val port = p.optInt("port", -1)
                val outbound = p.optString("outboundJson")
                if (id.isBlank() || type.isBlank() || server.isBlank() || port !in 1..65535 || outbound.isBlank()) continue
                profiles.add(
                    Profile(
                        id = id,
                        name = cleanProfileName(p.optString("name")),
                        type = type,
                        server = server,
                        port = port,
                        outboundJson = outbound,
                        subscriptionId = p.optString("subscriptionId", obj.optString("id")),
                    ),
                )
            }
            if (profiles.isEmpty()) continue
            result.add(
                Subscription(
                    id = obj.optString("id"),
                    title = obj.optString("title").ifBlank { "Подписка" },
                    url = if (obj.isNull("url")) null else obj.optString("url").ifBlank { null },
                    updatedAt = obj.optLong("updatedAt", 0L),
                    profiles = profiles,
                    isLocal = obj.optBoolean("isLocal", false),
                    usedBytes = obj.optLong("usedBytes", 0L).coerceAtLeast(0L),
                    totalBytes = obj.optLong("totalBytes", 0L).coerceAtLeast(0L),
                    expiresAt = obj.optLong("expiresAt", 0L).coerceAtLeast(0L),
                    updateIntervalHours = obj.optInt(
                        "updateIntervalHours",
                        if (obj.optBoolean("isLocal", false)) 0 else 24,
                    ).coerceIn(0, 720),
                ),
            )
        }
        return result
    }

    companion object {
        private const val PREFS_NAME = "artisha_private_prefs"
        private const val KEY_SUBSCRIPTIONS = "subscriptions_v1"
        private const val KEY_SETTINGS = "settings_v1"
        private const val BACKUP_PREFIX = "ARTISHA_CONNECT_SETTINGS_V1:"

        @Volatile
        private var instance: AppRepository? = null

        fun get(context: Context): AppRepository {
            return instance ?: synchronized(this) {
                instance ?: AppRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
