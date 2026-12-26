package com.artisha.vpn.updates

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.artisha.vpn.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException

enum class UpdatePhase { IDLE, CHECKING, UP_TO_DATE, AVAILABLE, DOWNLOADING, READY_TO_INSTALL, ERROR }

data class UpdateUiState(
    val phase: UpdatePhase = UpdatePhase.IDLE,
    val manifest: UpdateManifest? = null,
    val apk: UpdateApk? = null,
    val progress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val error: String? = null,
    val lastCheckedAt: Long = 0L,
) {
    /** A newer version exists and is not ready to install yet (or its download failed). */
    val updateOffered: Boolean
        get() = manifest?.isNewerThan(BuildConfig.VERSION_CODE) == true &&
            phase in setOf(UpdatePhase.AVAILABLE, UpdatePhase.DOWNLOADING, UpdatePhase.READY_TO_INSTALL, UpdatePhase.ERROR)

    /** The user can retry downloading the already-known newer APK. */
    val canRetryDownload: Boolean
        get() = apk != null && manifest?.isNewerThan(BuildConfig.VERSION_CODE) == true
}

private class UpdateException(message: String) : Exception(message)

/**
 * Self-hosted OTA updater.
 *
 * 1. GET https://github.com/<owner>/<repo>/releases/latest/download/latest.json (HTTPS only).
 * 2. Compare versionCode with BuildConfig.VERSION_CODE and pick the ABI split (universal fallback).
 * 3. Download the APK into app-private storage while reporting progress.
 * 4. Verify size, SHA-256, package name, versionCode and that the signing certificate matches the
 *    installed app before offering installation.
 * 5. Hand the file to Android's package installer. Android always asks the user to confirm;
 *    silently installing an update would require device-owner privileges.
 */
class AppUpdater private constructor(context: Context) {
    private val appContext: Context = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(UpdateUiState())
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()
    private val _rollbackState = MutableStateFlow(RollbackUiState())
    val rollbackState: StateFlow<RollbackUiState> = _rollbackState.asStateFlow()

    private val updatesDir = File(appContext.filesDir, "updates")
    private val rollbackDir = File(appContext.filesDir, "rollbacks")
    private var checkJob: Job? = null
    private var downloadJob: Job? = null
    private var rollbackJob: Job? = null
    private var pendingInstall = false
    private var pendingRollback = false
    @Volatile
    private var autoCheckRequested = false

    /** Called once per process from the root screen: checks quietly; a found update shows a banner. */
    fun autoCheckOnLaunch() {
        if (autoCheckRequested) return
        autoCheckRequested = true
        if (_state.value.phase == UpdatePhase.IDLE) checkForUpdates()
    }

    fun checkForUpdates() {
        if (checkJob?.isActive == true || downloadJob?.isActive == true) return
        val currentPhase = _state.value.phase
        if (currentPhase == UpdatePhase.CHECKING || currentPhase == UpdatePhase.DOWNLOADING || currentPhase == UpdatePhase.READY_TO_INSTALL) return
        val previous = _state.value
        checkJob = scope.launch {
            _state.update { it.copy(phase = UpdatePhase.CHECKING, error = null) }
            try {
                val manifest = fetchManifest()
                val now = System.currentTimeMillis()
                if (manifest.isNewerThan(BuildConfig.VERSION_CODE)) {
                    val apk = manifest.apkForAbis(Build.SUPPORTED_ABIS.toList())
                        ?: throw UpdateException("В релизе ${manifest.versionName} нет APK для этого устройства")
                    val file = apkFile(manifest)
                    val oldDownload = cleanupOldDownloads(keep = file)
                    val ready = file.isFile && oldDownload && isVerified(file, manifest, apk)
                    _state.value = UpdateUiState(
                        phase = if (ready) UpdatePhase.READY_TO_INSTALL else UpdatePhase.AVAILABLE,
                        manifest = manifest,
                        apk = apk,
                        progress = if (ready) 1f else 0f,
                        downloadedBytes = if (ready) file.length() else 0L,
                        totalBytes = apk.sizeBytes ?: if (ready) file.length() else 0L,
                        lastCheckedAt = now,
                    )
                } else {
                    cleanupOldDownloads(keep = null)
                    _state.value = UpdateUiState(
                        phase = UpdatePhase.UP_TO_DATE,
                        manifest = manifest,
                        lastCheckedAt = now,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = previous.copy(phase = UpdatePhase.ERROR, error = userMessage(e))
            }
        }
    }

    fun downloadUpdate() {
        val snapshot = _state.value
        val manifest = snapshot.manifest ?: return
        val apk = snapshot.apk ?: return
        if (!manifest.isNewerThan(BuildConfig.VERSION_CODE)) return
        if (snapshot.phase != UpdatePhase.AVAILABLE && snapshot.phase != UpdatePhase.ERROR) return
        if (downloadJob?.isActive == true) return

        downloadJob = scope.launch {
            updatesDir.mkdirs()
            val target = apkFile(manifest)
            val part = File(updatesDir, target.name + ".part")
            cleanupOldDownloads(keep = target)
            part.delete()
            _state.update {
                it.copy(
                    phase = UpdatePhase.DOWNLOADING,
                    progress = 0f,
                    downloadedBytes = 0L,
                    totalBytes = apk.sizeBytes ?: it.totalBytes,
                    error = null,
                )
            }
            try {
                val connection = openHttps(apk.url, "application/vnd.android.package-archive")
                try {
                    val headerTotal = connection.contentLengthLong.takeIf { it > 0L }
                    val total = maxOf(headerTotal ?: 0L, apk.sizeBytes ?: 0L)
                    _state.update { it.copy(totalBytes = total) }
                    var downloaded = 0L
                    var lastReport = 0L
                    connection.inputStream.use { input ->
                        FileOutputStream(part).use { output ->
                            val buffer = ByteArray(32 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastReport >= 120L) {
                                    lastReport = now
                                    val fraction = if (total > 0L) (downloaded.toFloat() / total).coerceIn(0f, 0.995f) else 0f
                                    _state.update {
                                        it.copy(progress = fraction, downloadedBytes = downloaded, totalBytes = total)
                                    }
                                }
                            }
                        }
                    }
                    if (apk.sizeBytes != null && part.length() != apk.sizeBytes) {
                        throw UpdateException("Размер скачанного APK не совпадает с манифестом — файл удалён")
                    }
                    if (!apk.sizeBytesMatches(part.length())) {
                        throw UpdateException("Размер скачанного APK не совпадает с манифестом — файл удалён")
                    }
                    if (!UpdateHashes.matches(part, apk.sha256)) {
                        throw UpdateException("Контрольная сумма APK не совпала — файл удалён")
                    }
                    validateApk(part, manifest.versionCode)
                    if (target.exists() && !target.delete()) {
                        throw UpdateException("Не удалось заменить предыдущую загрузку")
                    }
                    if (!part.renameTo(target)) {
                        part.copyTo(target, overwrite = true)
                        part.delete()
                    }
                    _state.update {
                        it.copy(
                            phase = UpdatePhase.READY_TO_INSTALL,
                            progress = 1f,
                            downloadedBytes = target.length(),
                            totalBytes = target.length(),
                            error = null,
                        )
                    }
                } finally {
                    connection.disconnect()
                }
            } catch (e: CancellationException) {
                part.delete()
                throw e
            } catch (e: Exception) {
                part.delete()
                _state.update {
                    it.copy(
                        phase = UpdatePhase.ERROR,
                        error = userMessage(e),
                        progress = 0f,
                        downloadedBytes = 0L,
                    )
                }
            }
        }
    }

    /**
     * Loads the history of OTA-capable releases from the public GitHub Releases API. Only versions
     * that have an OTA manifest and an APK for this device are shown; versions older than
     * [MIN_OTA_VERSION_CODE] (1.3.0) never supported OTA and are filtered out.
     */
    fun loadRollbacks() {
        if (rollbackJob?.isActive == true) return
        val previous = _rollbackState.value
        if (previous.phase == RollbackPhase.LOADING || previous.phase == RollbackPhase.DOWNLOADING) return
        if (previous.phase == RollbackPhase.READY && previous.releases.isNotEmpty()) return
        rollbackJob = scope.launch {
            _rollbackState.update { it.copy(phase = RollbackPhase.LOADING, error = null) }
            try {
                val url = "https://api.github.com/repos/${BuildConfig.UPDATE_REPO_SLUG}/releases?per_page=100"
                val body = fetchText(url, "application/vnd.github+json", 512 * 1024)
                val history = parseGitHubReleases(body)
                val abis = Build.SUPPORTED_ABIS.toList()
                val loaded = history.mapNotNull { release ->
                    val manifestAsset = release.manifestAsset ?: return@mapNotNull null
                    val manifest = runCatching { fetchManifestFrom(manifestAsset.url) }.getOrNull()
                        ?: return@mapNotNull null
                    if (manifest.versionCode < MIN_OTA_VERSION_CODE) return@mapNotNull null
                    val apk = manifest.apkForAbis(abis) ?: return@mapNotNull null
                    RollbackRelease(
                        tag = release.tag,
                        versionName = manifest.versionName,
                        versionCode = manifest.versionCode,
                        publishedAt = release.publishedAt,
                        apk = apk,
                        prerelease = release.prerelease ||
                            release.tag.contains("experimental", ignoreCase = true) ||
                            manifest.versionName.contains("experimental", ignoreCase = true),
                        notes = manifest.notes,
                    )
                }.distinctBy { it.versionCode }.sortedByDescending { it.versionCode }
                _rollbackState.value = RollbackUiState(
                    phase = RollbackPhase.READY,
                    releases = loaded,
                    selectedVersionCode = previous.selectedVersionCode?.takeIf { code -> loaded.any { it.versionCode == code } },
                    error = if (loaded.isEmpty()) "Не найдено версий с поддержкой OTA" else null,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _rollbackState.value = previous.copy(phase = RollbackPhase.ERROR, error = userMessage(e))
            }
        }
    }

    /** Downloads and verifies an older OTA-capable build. Installation is attempted by [installRollback]. */
    fun downloadRollback(versionCode: Int) {
        val snapshot = _rollbackState.value
        val release = snapshot.releases.firstOrNull { it.versionCode == versionCode } ?: return
        val apk = release.apk ?: return
        if (versionCode >= BuildConfig.VERSION_CODE) return
        if (snapshot.phase == RollbackPhase.DOWNLOADING || rollbackJob?.isActive == true) return
        if (snapshot.phase != RollbackPhase.READY && snapshot.phase != RollbackPhase.READY_TO_INSTALL && snapshot.phase != RollbackPhase.ERROR) return
        rollbackJob = scope.launch {
            rollbackDir.mkdirs()
            val target = rollbackFile(release)
            val part = File(rollbackDir, target.name + ".part")
            cleanupRollbackDownloads(keep = target)
            part.delete()
            _rollbackState.update {
                it.copy(
                    phase = RollbackPhase.DOWNLOADING,
                    selectedVersionCode = versionCode,
                    progress = 0f,
                    downloadedBytes = 0L,
                    totalBytes = apk.sizeBytes ?: 0L,
                    error = null,
                )
            }
            try {
                val connection = openHttps(apk.url, "application/vnd.android.package-archive")
                try {
                    val headerTotal = connection.contentLengthLong.takeIf { it > 0L }
                    val total = maxOf(headerTotal ?: 0L, apk.sizeBytes ?: 0L)
                    _rollbackState.update { it.copy(totalBytes = total) }
                    var downloaded = 0L
                    var lastReport = 0L
                    connection.inputStream.use { input ->
                        FileOutputStream(part).use { output ->
                            val buffer = ByteArray(32 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastReport >= 120L) {
                                    lastReport = now
                                    val fraction = if (total > 0L) (downloaded.toFloat() / total).coerceIn(0f, 0.995f) else 0f
                                    _rollbackState.update {
                                        it.copy(progress = fraction, downloadedBytes = downloaded, totalBytes = total)
                                    }
                                }
                            }
                        }
                    }
                    if (apk.sizeBytes != null && part.length() != apk.sizeBytes) {
                        throw UpdateException("Размер скачанного APK не совпадает с манифестом — файл удалён")
                    }
                    if (!apk.sizeBytesMatches(part.length())) {
                        throw UpdateException("Размер скачанного APK не совпадает с манифестом — файл удалён")
                    }
                    if (!UpdateHashes.matches(part, apk.sha256)) {
                        throw UpdateException("Контрольная сумма APK не совпала — файл удалён")
                    }
                    validateApk(part, release.versionCode)
                    if (target.exists() && !target.delete()) {
                        throw UpdateException("Не удалось заменить предыдущую загрузку")
                    }
                    if (!part.renameTo(target)) {
                        part.copyTo(target, overwrite = true)
                        part.delete()
                    }
                    _rollbackState.update {
                        it.copy(
                            phase = RollbackPhase.READY_TO_INSTALL,
                            progress = 1f,
                            downloadedBytes = target.length(),
                            totalBytes = target.length(),
                            error = null,
                        )
                    }
                } finally {
                    connection.disconnect()
                }
            } catch (e: CancellationException) {
                part.delete()
                throw e
            } catch (e: Exception) {
                part.delete()
                _rollbackState.update {
                    it.copy(
                        phase = RollbackPhase.ERROR,
                        selectedVersionCode = versionCode,
                        error = userMessage(e),
                        progress = 0f,
                        downloadedBytes = 0L,
                    )
                }
            }
        }
    }

    /**
     * Opens Android's package installer for the downloaded older APK. Android may refuse a
     * downgrade without uninstalling the current app; this flow never bypasses that system rule.
     */
    fun installRollback(context: Context): Boolean {
        val snapshot = _rollbackState.value
        if (snapshot.phase != RollbackPhase.READY_TO_INSTALL) return false
        val release = snapshot.selected ?: return false
        val file = rollbackFile(release)
        if (!file.isFile) {
            _rollbackState.update { it.copy(phase = RollbackPhase.ERROR, error = "Файл отката не найден — скачайте его заново") }
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            pendingInstall = true
            pendingRollback = true
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
            } catch (_: Exception) {
                pendingInstall = false
                pendingRollback = false
                _rollbackState.update { it.copy(phase = RollbackPhase.ERROR, error = "Не удалось открыть разрешение на установку") }
            }
            return false
        }
        pendingInstall = false
        pendingRollback = false
        return try {
            launchInstaller(context, file)
            true
        } catch (_: Exception) {
            _rollbackState.update { it.copy(phase = RollbackPhase.ERROR, error = "Не удалось открыть установщик Android") }
            false
        }
    }

    private fun rollbackFile(release: RollbackRelease): File =
        File(rollbackDir, "ArtishaConnect-rollback-${release.versionCode}.apk")

    private fun cleanupRollbackDownloads(keep: File?) {
        val files = rollbackDir.listFiles() ?: return
        for (file in files) {
            if (file.name != keep?.name && (file.name.endsWith(".apk") || file.name.endsWith(".apk.part"))) {
                file.delete()
            }
        }
    }

    /**
     * Opens the Android package installer. On Android 8+ the "install unknown apps" permission for
     * Artisha Connect may be needed first; we lead the user to the Android settings page and remember
     * the pending install so that [onHostResumed] opens the installer when they come back.
     */
    fun installUpdate(context: Context): Boolean {
        val snapshot = _state.value
        if (snapshot.phase != UpdatePhase.READY_TO_INSTALL) return false
        val manifest = snapshot.manifest ?: return false
        val file = apkFile(manifest)
        if (!file.isFile) {
            _state.update { it.copy(phase = UpdatePhase.ERROR, error = "Файл обновления не найден — скачайте его заново") }
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            pendingInstall = true
            pendingRollback = false
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            )
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
            } catch (_: Exception) {
                pendingInstall = false
                _state.update { it.copy(phase = UpdatePhase.ERROR, error = "Не удалось открыть разрешение на установку") }
            }
            return false
        }
        pendingInstall = false
        pendingRollback = false
        return try {
            launchInstaller(context, file)
            true
        } catch (_: Exception) {
            _state.update { it.copy(phase = UpdatePhase.ERROR, error = "Не удалось открыть установщик Android") }
            false
        }
    }

    /** Called from MainActivity.onResume; continues a pending install after the permission screen. */
    fun onHostResumed(activity: Activity) {
        if (!pendingInstall) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !activity.packageManager.canRequestPackageInstalls()
        ) return
        pendingInstall = false
        val isRollback = pendingRollback
        pendingRollback = false
        if (isRollback) {
            val release = _rollbackState.value.selected
            if (release == null || _rollbackState.value.phase != RollbackPhase.READY_TO_INSTALL) return
            val rollbackFile = rollbackFile(release)
            if (!rollbackFile.isFile) {
                _rollbackState.update { it.copy(phase = RollbackPhase.ERROR, error = "Файл отката не найден — скачайте его заново") }
                return
            }
            try {
                launchInstaller(activity, rollbackFile)
            } catch (_: Exception) {
                _rollbackState.update { it.copy(phase = RollbackPhase.ERROR, error = "Не удалось открыть установщик Android") }
            }
            return
        }
        val manifest = _state.value.manifest ?: return
        val file = apkFile(manifest)
        if (!file.isFile) {
            _state.update { it.copy(phase = UpdatePhase.ERROR, error = "Файл обновления не найден — скачайте его заново") }
            return
        }
        try {
            launchInstaller(activity, file)
        } catch (_: Exception) {
            _state.update { it.copy(phase = UpdatePhase.ERROR, error = "Не удалось открыть установщик Android") }
        }
    }

    private fun launchInstaller(context: Context, file: File) {
        val authority = "${context.packageName}.fileprovider"
        val uri = try {
            FileProvider.getUriForFile(context, authority, file)
        } catch (e: IllegalArgumentException) {
            // Defensive fallback: if a build's FileProvider paths forget the rollback directory,
            // copy the already verified APK into the updates directory that has always been exposed.
            val fallback = File(updatesDir, "rollback-install.apk")
            file.copyTo(fallback, overwrite = true)
            FileProvider.getUriForFile(context, authority, fallback)
        }
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, APK_MIME)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        intent.clipData = ClipData.newRawUri("Artisha Connect update", uri)
        context.startActivity(intent)
    }

    private fun fetchManifest(): UpdateManifest {
        return UpdateManifestParser.parse(fetchText(BuildConfig.UPDATE_MANIFEST_URL, "application/json", 64 * 1024))
    }

    private fun fetchManifestFrom(url: String): UpdateManifest {
        return UpdateManifestParser.parse(fetchText(url, "application/json", 64 * 1024))
    }

    private fun fetchText(url: String, accept: String, limitChars: Int): String {
        val connection = openHttps(url, accept)
        try {
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val builder = StringBuilder()
                val buffer = CharArray(4096)
                while (true) {
                    val read = reader.read(buffer)
                    if (read < 0) break
                    builder.append(buffer, 0, read)
                    if (builder.length > limitChars) throw UpdateException("Ответ сервера обновлений слишком большой")
                }
                builder.toString()
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun openHttps(urlString: String, accept: String): HttpURLConnection {
        var current = URL(urlString)
        var redirects = 0
        while (true) {
            if (current.protocol != "https") throw UpdateException("Обновления загружаются только по HTTPS")
            val connection = current.openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", accept)
            connection.setRequestProperty("Cache-Control", "no-cache")
            connection.setRequestProperty("User-Agent", "ArtishaConnect/${BuildConfig.VERSION_NAME} (Android ${Build.VERSION.SDK_INT})")
            val code = connection.responseCode
            if (code in 300..399) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (location.isNullOrBlank() || ++redirects > 7) {
                    throw UpdateException("Сервер обновлений вернул некорректный редирект")
                }
                current = URL(current, location)
                continue
            }
            if (code != HttpURLConnection.HTTP_OK) {
                connection.disconnect()
                throw UpdateException(
                    when (code) {
                        HttpURLConnection.HTTP_NOT_FOUND -> "Обновления ещё не опубликованы (404)"
                        HttpURLConnection.HTTP_FORBIDDEN -> "Доступ к обновлениям ограничен сервером (403)"
                        else -> "Сервер обновлений вернул ошибку $code"
                    },
                )
            }
            return connection
        }
    }

    private fun apkFile(manifest: UpdateManifest): File =
        File(updatesDir, "ArtishaConnect-update-${manifest.versionCode}.apk")

    /** Removes stale APK and partial downloads, keeping [keep] when supplied. Returns true if a kept APK existed. */
    private fun cleanupOldDownloads(keep: File?): Boolean {
        val files = updatesDir.listFiles() ?: return false
        var keptExists = false
        for (file in files) {
            if (file.name == keep?.name) {
                keptExists = file.isFile
            } else if (file.name.endsWith(".apk") || file.name.endsWith(".apk.part")) {
                file.delete()
            }
        }
        return keptExists
    }

    private fun isVerified(file: File, manifest: UpdateManifest, apk: UpdateApk): Boolean {
        if (apk.sizeBytes != null && file.length() != apk.sizeBytes) return false
        if (!UpdateHashes.matches(file, apk.sha256)) return false
        return try {
            validateApk(file, manifest.versionCode)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun validateApk(file: File, expectedVersionCode: Int) {
        val pm = appContext.packageManager
        val flags = certificateFlags()
        val archive = pm.getPackageArchiveInfo(file.absolutePath, flags)
            ?: throw UpdateException("Скачанный файл не является корректным APK")
        if (archive.packageName != appContext.packageName) {
            throw UpdateException("Скачанный APK принадлежит другому приложению")
        }
        val archiveCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archive.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            archive.versionCode.toLong()
        }
        if (archiveCode != expectedVersionCode.toLong()) {
            throw UpdateException("Версия скачанного APK не совпадает с манифестом")
        }
        val current = pm.getPackageInfo(appContext.packageName, flags)
        val currentSigners = certificateDigests(current)
        val newSigners = certificateDigests(archive)
        if (currentSigners.isEmpty() || newSigners.isEmpty() || currentSigners.none { it in newSigners }) {
            throw UpdateException("Подпись скачанного APK не совпадает с установленным приложением")
        }
    }

    private fun certificateFlags(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }

    private fun certificateDigests(info: PackageInfo): Set<String> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signing = info.signingInfo ?: return emptySet()
            val signatures = signing.apkContentsSigners.takeIf { it.isNotEmpty() } ?: signing.signingCertificateHistory ?: emptyArray()
            return signatures.mapNotNull { signature ->
                runCatching { UpdateHashes.sha256Hex(signature.toByteArray()) }.getOrNull()
            }.toSet()
        }
        @Suppress("DEPRECATION")
        val signatures = info.signatures ?: return emptySet()
        return signatures.mapNotNull { signature ->
            runCatching { UpdateHashes.sha256Hex(signature.toByteArray()) }.getOrNull()
        }.toSet()
    }

    private fun userMessage(e: Exception): String {
        val raw = e.message?.trim().orEmpty()
        return when (e) {
            is UpdateFormatException, is UpdateException -> raw.ifEmpty { "Некорректные данные обновления" }
            is UnknownHostException, is ConnectException -> "Нет связи с сервером обновлений. Проверьте интернет и повторите."
            is SocketTimeoutException -> "Сервер обновлений не отвечает. Попробуйте позже."
            is SSLException -> "Не удалось установить защищённое соединение с сервером обновлений."
            else -> raw.ifEmpty { "Не удалось проверить обновления. Попробуйте позже." }
        }
    }

    companion object {
        private const val APK_MIME = "application/vnd.android.package-archive"

        @Volatile
        private var instance: AppUpdater? = null

        fun get(context: Context): AppUpdater =
            instance ?: synchronized(this) {
                instance ?: AppUpdater(context.applicationContext).also { instance = it }
            }
    }
}

private fun UpdateApk.sizeBytesMatches(actual: Long): Boolean = sizeBytes == null || sizeBytes == actual

/** Returns the hosting Activity for a Context, if any. Used only for package-installer flows. */
fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}
