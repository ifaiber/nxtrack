package com.saldoclaro.app

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val AUTO_BACKUP_JOB = 501

/** Daily automatic copy. Android decides the exact hour. */
class AutoBackupService : JobService() {
    private var running: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val container = (application as SaldoClaroApplication).container
        running = CoroutineScope(Dispatchers.Main).launch {
            try {
                container.autoBackups.run(LocalDateTime.now())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("AutoBackup", "Could not run the automatic copy", error)
            }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running?.cancel()
        return true
    }

    companion object {
        /** Scheduling an already pending job would restart its period, so it is left alone. */
        internal fun schedule(context: Context, enabled: Boolean) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            if (!enabled) {
                scheduler.cancel(AUTO_BACKUP_JOB)
            } else if (scheduler.getPendingJob(AUTO_BACKUP_JOB) == null) {
                val service = ComponentName(context, AutoBackupService::class.java)
                scheduler.schedule(
                    JobInfo.Builder(AUTO_BACKUP_JOB, service)
                        .setPeriodic(TimeUnit.HOURS.toMillis(24))
                        .setPersisted(true)
                        .build()
                )
            }
        }
    }
}
