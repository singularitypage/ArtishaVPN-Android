package com.artisha.vpn

import android.app.Application
import com.artisha.vpn.core.AppRepository
import com.artisha.vpn.core.VpnRuntime
import com.artisha.vpn.core.Telemetry
import com.artisha.vpn.core.VpnDetectGuard
import com.artisha.vpn.rust.RustCore
import java.io.File
import com.artisha.vpn.vpn.NotificationHelper

class ArtishaApp : Application() {
    lateinit var repository: AppRepository
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        repository = AppRepository.get(this)
        if (isMainProcess()) {
            // Reading/pruning the 3-day journal is disk + JSON work: never run it in onCreate.
            VpnRuntime.attachLogFileAsync(File(filesDir, "artisha-connect-logs-3days.jsonl"))
            VpnRuntime.addLog(1, "Запуск Artisha Connect " + BuildConfig.VERSION_NAME)
            // Loading libartisha_core.so takes time; warm it off the main thread. Until ready,
            // log redaction transparently uses the Kotlin masker (RustBridge checks isReady).
            Thread({ RustCore.preload() }, "artishacore-preload").apply {
                isDaemon = true
                priority = Thread.NORM_PRIORITY - 1
                start()
            }
            Telemetry.start(this)
            VpnDetectGuard.start(this)
        }
        NotificationHelper.createChannel(this)
    }

    private fun isMainProcess(): Boolean {
        val name = if (android.os.Build.VERSION.SDK_INT >= 28) getProcessName() else {
            val am = getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
            am.runningAppProcesses?.firstOrNull { it.pid == android.os.Process.myPid() }?.processName ?: packageName
        }
        return name == packageName
    }

    companion object {
        lateinit var instance: ArtishaApp
            private set

        fun repository(context: android.content.Context): AppRepository = get(context).repository

        private fun get(context: android.content.Context): ArtishaApp =
            context.applicationContext as ArtishaApp
    }
}
