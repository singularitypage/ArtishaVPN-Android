package com.artisha.vpn.core

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import com.artisha.vpn.ArtishaApp
import com.artisha.vpn.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.security.MessageDigest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URI
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Small heartbeat + on-demand log upload. Heartbeats contain only the app/connection/config
 * metadata needed by the developer dashboard. The 3-day journal is sent only when the user
 * presses the send button in the mobile app.
 */
data class RemoteServiceState(val online: Boolean = true, val maintenance: Boolean = false, val maintenanceMessage: String = "", val blockedMessage: String? = null)

object Telemetry {
    private const val ENDPOINT = "https://artishavpn.hopto.org/api/desktop/telemetry"
    private const val OFFLINE_INTERVAL_MS = 15000L
    private const val RETENTION_MS = 3L * 24 * 60 * 60 * 1000L
    private val executor = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "artisha-telemetry").apply { isDaemon = true }
    }
    @Volatile private var started = false
    @Volatile private var appContext: Context? = null
    @Volatile private var clientId: String = ""
    @Volatile private var hardwareId: String = ""
    @Volatile private var pendingDetection: JSONObject? = null
    private val _remote = MutableStateFlow(RemoteServiceState())
    val remote: StateFlow<RemoteServiceState> = _remote.asStateFlow()

    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        appContext = app
        // SharedPreferences + hardware-id hashing are first done off the main thread. This init
        // task is queued before every heartbeat on the same single executor, so send() always sees
        // populated clientId/hardwareId without delaying Application.onCreate.
        executor.execute {
            runCatching {
                clientId = loadClientId(app)
                hardwareId = loadHardwareId(app)
                val savedBlock = app.getSharedPreferences("artisha_telemetry", Context.MODE_PRIVATE).getString("blocked_message", null)
                if (!savedBlock.isNullOrBlank()) _remote.value = _remote.value.copy(blockedMessage = savedBlock)
            }
        }
        executor.scheduleWithFixedDelay({ runCatching { send(includeLogs = false) } }, 1000L, OFFLINE_INTERVAL_MS, TimeUnit.MILLISECONDS)
    }

    /** Immediately refreshes presence (for app foreground / VPN state changes). Never sends the log file. */
    fun requestHeartbeat(context: Context) {
        if (!started) start(context)
        appContext = context.applicationContext
        executor.execute { runCatching { send(includeLogs = false) } }
    }

    /** Manual "Отправить лог" action. In addition to metadata uploads the last 3 days journal. */
    fun uploadLogs(context: Context, onDone: (Boolean) -> Unit) {
        if (!started) start(context)
        appContext = context.applicationContext
        executor.execute {
            val ok = runCatching { send(includeLogs = true) }.getOrDefault(false)
            Handler(Looper.getMainLooper()).post { onDone(ok) }
        }
    }

    internal fun originOf(subscriptionUrl: String?, subscriptionIsLocal: Boolean, profileServer: String?): String {
        RustBridge.configOrigin(profileServer, subscriptionUrl, subscriptionIsLocal)?.let { return it }
        if (subscriptionIsLocal) return "third_party"
        val host = profileServer?.trim()?.trimEnd('.')?.lowercase(Locale.ROOT).orEmpty()
        if (isOfficialHost(host)) return "own"
        val subHost = runCatching { URI(subscriptionUrl?.trim().orEmpty()).host }.getOrNull()
            ?.trimEnd('.')?.lowercase(Locale.ROOT).orEmpty()
        return if (isOfficialHost(subHost)) "own" else if (host.isNotEmpty() || subHost.isNotEmpty()) "third_party" else ""
    }

    private fun isOfficialHost(host: String): Boolean {
        if (host.isEmpty()) return false
        return host == "artishavpn.hopto.org" || host.endsWith(".artishavpn.hopto.org")
    }

    private fun loadClientId(context: Context): String {
        val prefs = context.getSharedPreferences("artisha_telemetry", Context.MODE_PRIVATE)
        val existing = prefs.getString("client_id", null)
        if (!existing.isNullOrBlank()) return existing
        val id = UUID.randomUUID().toString()
        prefs.edit().putString("client_id", id).apply()
        return id
    }

    private fun send(includeLogs: Boolean): Boolean {
        val context = appContext ?: return false
        val app = context.applicationContext as? ArtishaApp ?: return false
        val state = app.repository.currentState()
        val vpn = VpnRuntime.current()
        val activeId = vpn.activeProfileId ?: state.settings.selectedProfileId
        val profile = state.profiles.firstOrNull { it.id == activeId } ?: state.selectedProfile
        val sub = state.subscriptions.firstOrNull { subscription -> subscription.profiles.any { it.id == profile?.id } }
        val body = JSONObject()
        body.put("clientId", clientId)
        body.put("hostname", deviceName(context))
        body.put("os", "Android " + Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + ") · " + Build.MANUFACTURER + " " + Build.MODEL)
        body.put("version", BuildConfig.VERSION_NAME)
        body.put("hardwareId", hardwareId)
        body.put("deviceModel", (Build.MANUFACTURER + " " + Build.MODEL).trim().take(120))
        body.put("androidVersion", Build.VERSION.RELEASE)
        body.put("androidSdk", Build.VERSION.SDK_INT)
        body.put("buildNumber", Build.DISPLAY.take(120))
        val detectionSent = pendingDetection
        if (detectionSent != null) body.put("detection", detectionSent)
        body.put("phase", vpn.phase.name)
        body.put("connected", vpn.phase == ConnectionPhase.CONNECTED)
        body.put("mode", state.settings.routingMode.name)
        body.put("profile", profile?.name ?: "")
        body.put("configOrigin", originOf(sub?.url, sub?.isLocal == true, profile?.server))
        body.put("configServer", profile?.server ?: "")
        body.put("configProtocol", profile?.protocolLabel ?: "")
        body.put("configSubscription", if (sub == null) "" else
            RustBridge.subscriptionLabel(sub.title, sub.url, sub.isLocal) ?: when {
                sub.isLocal -> "локальный импорт"
                else -> {
                    val host = runCatching { URI(sub.url?.trim().orEmpty()).host }.getOrNull().orEmpty()
                    listOf(sub.title.orEmpty().trim(), host).filter { it.isNotEmpty() }.distinct().joinToString(" · ")
                        .take(200)
                }
            })
        // Privacy-safe account binding: the raw subscription URL/token never leaves the device.
        body.put("subscriptionHash", subscriptionHash(sub))
        if (includeLogs) {
            val list = JSONArray()
            val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
            val cutoff = System.currentTimeMillis() - RETENTION_MS
            val archived = LogArchive.recent().filter { it.timestamp >= cutoff }
            val selected = ArrayList<String>()
            var budget = 280000
            for (line in archived.asReversed()) {
                val level = when (line.level) { 3 -> "ERROR"; 2 -> "WARN"; 0 -> "DEBUG"; else -> "INFO" }
                val text = fmt.format(Date(line.timestamp)) + " [" + level + "] " + line.message
                if (selected.isNotEmpty() && budget - text.length < 0) break
                selected.add(text); budget -= text.length + 4
            }
            selected.reverse()
            list.put("Artisha Connect mobile " + BuildConfig.VERSION_NAME + " · журнал за последние 3 дня · событий: " + archived.size + (if (selected.size < archived.size) " · в отправке последних " + selected.size + " (лимит размера)" else ""))
            for (text in selected) list.put(text)
            body.put("logs", list)
        }
        val connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000; readTimeout = 8000; requestMethod = "POST"; doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("User-Agent", "ArtishaConnectMobile/" + BuildConfig.VERSION_NAME)
            setRequestProperty("X-Artisha-Client", "artisha-mobile")
        }
        try {
            val bytes = body.toString().toByteArray(Charsets.UTF_8)
            connection.outputStream.use { it.write(bytes) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code in 200..299) {
                val json = runCatching { JSONObject(raw) }.getOrNull()
                val vm = json?.optJSONObject("vpn_maintenance")
                _remote.value = RemoteServiceState(online = true, maintenance = vm?.optBoolean("enabled") == true, maintenanceMessage = vm?.optString("message").orEmpty(), blockedMessage = null)
                context.getSharedPreferences("artisha_telemetry", Context.MODE_PRIVATE).edit().remove("blocked_message").apply()
                if (detectionSent != null && pendingDetection === detectionSent) pendingDetection = null
                return true
            }
            if (code == 403 && raw.contains("\"blocked\":true")) {
                val message = runCatching { JSONObject(raw).optString("message") }.getOrDefault("").ifBlank { "Доступ к этому устройству ограничен по решению модерации." }
                _remote.value = _remote.value.copy(online = true, blockedMessage = message)
                context.getSharedPreferences("artisha_telemetry", Context.MODE_PRIVATE).edit().putString("blocked_message", message).apply()
                return false
            }
            _remote.value = _remote.value.copy(online = false)
            return false
        } catch (_: Exception) {
            _remote.value = _remote.value.copy(online = false)
            return false
        } finally {
            connection.disconnect()
        }
    }

    fun reportDetection(context: Context, packageName: String, label: String, evidence: String) {
        if (!started) start(context)
        pendingDetection = JSONObject().put("package", packageName).put("label", label).put("evidence", evidence)
        requestHeartbeat(context)
    }

    private fun loadHardwareId(context: Context): String {
        val prefs = context.getSharedPreferences("artisha_telemetry", Context.MODE_PRIVATE)
        val existing = prefs.getString("hardware_id", null)
        if (!existing.isNullOrBlank()) return existing
        val androidId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
        val seed = androidId + "|" + Build.BOARD + "|" + Build.BRAND + "|" + Build.DEVICE + "|" + Build.FINGERPRINT + "|" + context.packageName
        val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        prefs.edit().putString("hardware_id", digest).apply()
        return digest
    }

    private fun deviceName(context: Context): String {
        val global = runCatching {
            Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)
        }.getOrNull()?.takeIf { it.isNotBlank() }
        if (global != null) return global.take(120)
        return (Build.MANUFACTURER + " " + Build.MODEL).trim().take(120)
    }

    private fun subscriptionHash(sub: Subscription?): String {
        if (sub == null || sub.isLocal) return ""
        val normalized = sub.url?.trim().orEmpty().trimEnd('/')
        if (normalized.isEmpty()) return ""
        return MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }
}
