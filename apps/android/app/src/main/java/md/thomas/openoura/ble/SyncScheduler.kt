package md.thomas.openoura.ble

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.flow.Flow
import md.thomas.openoura.store.Prefs
import java.util.concurrent.TimeUnit

/**
 * Enqueues [RingSyncWorker] and exposes its state for the UI. Every sync path funnels
 * through here so there is a single WorkManager work item per kind.
 *
 * "Only if a background sync isn't already running" is enforced twice over: [ExistingWorkPolicy.KEEP]
 * stops a second one-shot stacking while one is enqueued/running, and the process-wide lock
 * in [SyncEngine.run] stops a one-shot overlapping the periodic run (it returns immediately
 * instead of contending for the ring's single BLE link).
 */
object SyncScheduler {
    private const val PERIODIC_NAME = "ring-sync-periodic"
    private const val ONESHOT_NAME = "ring-sync-now"
    private const val TAG = "ring-sync"

    const val DEFAULT_INTERVAL_HOURS = 6L
    val INTERVAL_CHOICES_HOURS = listOf(1L, 6L, 12L, 24L)

    fun autoSyncEnabled(context: Context): Boolean =
        Prefs.of(context).getBoolean(Prefs.AUTO_SYNC_ENABLED, true)

    fun autoSyncIntervalHours(context: Context): Long =
        Prefs.of(context).getLong(Prefs.AUTO_SYNC_INTERVAL_HOURS, DEFAULT_INTERVAL_HOURS)

    /**
     * Register the recurring background sync at the configured interval (on by
     * default, 6 h). Idempotent — safe to call every launch: KEEP keeps the
     * existing period intact; only a settings change (or the switch off) moves it.
     */
    fun schedulePeriodic(context: Context) {
        if (!autoSyncEnabled(context)) {
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_NAME)
            return
        }
        enqueuePeriodic(context, autoSyncIntervalHours(context), ExistingPeriodicWorkPolicy.KEEP)
    }

    /** Settings toggle/interval change: persists and re-applies immediately. */
    fun setAutoSync(context: Context, enabled: Boolean, hours: Long) {
        Prefs.of(context).edit()
            .putBoolean(Prefs.AUTO_SYNC_ENABLED, enabled)
            .putLong(Prefs.AUTO_SYNC_INTERVAL_HOURS, hours.coerceAtLeast(1L))
            .apply()
        if (!enabled) {
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_NAME)
        } else {
            // REPLACE: an explicit settings change means the user wants the new
            // cadence, so the period restarts from now.
            enqueuePeriodic(context, hours, ExistingPeriodicWorkPolicy.REPLACE)
        }
    }

    private fun enqueuePeriodic(context: Context, hours: Long, policy: ExistingPeriodicWorkPolicy) {
        val request = PeriodicWorkRequestBuilder<RingSyncWorker>(hours.coerceAtLeast(1L), TimeUnit.HOURS)
            .setInputData(workDataOf(RingSyncWorker.KEY_SOURCE to RingSyncWorker.SOURCE_SCHEDULED))
            .addTag(TAG)
            .build()
        // KEEP (launch path): don't reset the period clock on every app start.
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(PERIODIC_NAME, policy, request)
    }

    /**
     * Run a sync now. `source` is [RingSyncWorker.SOURCE_AUTOMATIC] (app start — honours the
     * cooldown/resume decision) or [RingSyncWorker.SOURCE_MANUAL] (the Sync button).
     * Expedited so it starts promptly, falling back to a normal job if the app is out of
     * expedited quota.
     */
    fun syncNow(context: Context, source: String) {
        val request = OneTimeWorkRequestBuilder<RingSyncWorker>()
            .setInputData(workDataOf(RingSyncWorker.KEY_SOURCE to source))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .addTag(TAG)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(ONESHOT_NAME, ExistingWorkPolicy.KEEP, request)
    }

    /** All sync work items (periodic + one-shot), for the UI to derive busy/status from. */
    fun observe(context: Context): Flow<List<WorkInfo>> =
        WorkManager.getInstance(context).getWorkInfosByTagFlow(TAG)
}
