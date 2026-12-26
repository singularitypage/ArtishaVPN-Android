package com.artisha.vpn.vpn

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.VpnService
import com.artisha.vpn.ArtishaApp
import com.artisha.vpn.core.ConnectionPhase
import com.artisha.vpn.core.VpnController
import com.artisha.vpn.core.VpnRuntime

/** Starts VPN when an unmetered (usually Wi-Fi) network appears, if the user opted in. */
class WifiAutoConnectJobService : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        val settings = ArtishaApp.repository(this).currentState().settings
        if (settings.autoConnectOnWifi && VpnRuntime.current().phase == ConnectionPhase.DISCONNECTED &&
            VpnService.prepare(this) == null
        ) {
            VpnController.connect(this)
        }
        return false
    }

    override fun onStopJob(params: JobParameters): Boolean = true

    companion object {
        private const val JOB_ID = 7321

        fun sync(context: Context, enabled: Boolean) {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            if (!enabled) {
                scheduler.cancel(JOB_ID)
                return
            }
            val job = JobInfo.Builder(JOB_ID, ComponentName(context, WifiAutoConnectJobService::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                .setPersisted(true)
                .build()
            runCatching { scheduler.schedule(job) }
        }
    }
}
