package com.devxrohan.smusic.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.devxrohan.smusic.App
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

/** Refresh persisted Pulse learning in background; fetch recommendation candidates only on demand. */
class PulseRefreshWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            (applicationContext as App).pulseEngine.backfillIfNeeded()
            Result.success()
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled
        } catch (t: Exception) {
            Timber.w(t, "Pulse background refresh failed")
            Result.retry()
        }
    }
}
