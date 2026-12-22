package md.thomas.openoura.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import md.thomas.openoura.core.Core
import md.thomas.openoura.data.EventStore
import md.thomas.openoura.data.Summary
import md.thomas.openoura.diag.Diagnostics.log
import md.thomas.openoura.health.HealthExport
import md.thomas.openoura.models.ModelPipeline
import kotlinx.coroutines.sync.withLock
import md.thomas.openoura.store.DB
import md.thomas.openoura.store.SmbDb
import md.thomas.openoura.store.SummaryCache

/**
 * The load pipeline, ported from RootView.load in apps/ios/OuraApp/OuraApp.swift:
 * show the cached summary instantly → compute the model-free summary off the main
 * thread → publish → run the on-device models → publish again.
 *
 * A generation counter guards against an older pass overwriting a newer one when the
 * user syncs while a model run is still going.
 */
class SummaryViewModel(app: Application) : AndroidViewModel(app) {

    var summary by mutableStateOf<Summary?>(null)
        private set
    var loading by mutableStateOf(false)
        private set

    /** e.g. "staging sleep · night 3/12" — the ModelProgress pill on iOS. */
    var modelProgress by mutableStateOf<String?>(null)
        private set

    private var generation = 0
    private var job: Job? = null
    /** max(events.id) the RUNNING pass was started against (see reload). */
    private var activeInputs: Long? = null

    init {
        summary = SummaryCache.load(app)
        // With the LAN/SMB share enabled, the authoritative database lives on the
        // server (SmbDb): fetch it before the first read. No-op when disabled,
        // and the pull runs on IO — the cache-rendered UI appears meanwhile.
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                // Away from home the share would just burn a socket timeout
                // here; skip silently and work from the local copy. (The
                // settings page's manual Pull still attempts regardless.)
                if (SmbDb.reachable(app)) {
                    md.thomas.openoura.DbGate.lock.withLock { SmbDb.pullIfStale(app) }
                }
            }
            reload()
        }
    }

    /** Recompute the summary + models — DE-BOUNCED BY IDENTITY, not by time.
     *  A failed sync retry, a background sync, or an open-screen recomposition
     *  calls this again; restarting a model pass that is already running on the
     *  very same data cancel-then-restart-loops the report forever (observed:
     *  passes died at model boundaries, the summary never finished updating).
     *  Same inputs + a live pass = ignore the re-trigger; changed inputs or no
     *  live pass = restart. */
    fun reload() {
        val app = getApplication<Application>()
        // The identity probe reads the db — take the gate if free (tryLock, never
        // block the caller thread); if it is busy something IS actively working on
        // the db, and a live pass means the re-trigger is noise.
        val gate = md.thomas.openoura.DbGate.lock
        val held = gate.tryLock()
        val inputs = try {
            if (held) EventStore.Windowed(DB.readPath(app)).use { it.maxRowKey()?.first }
            else null
        } catch (_: Exception) {
            null
        } finally {
            if (held) gate.unlock(owner = null)
        }
        if (inputs == null && !held && job?.isActive == true) {
            log("models",
                "reload skipped — the db is busy with an active pass on this data")
            return
        }
        if (inputs != null && inputs == activeInputs && job?.isActive == true) {
            log("models",
                "reload skipped — a model pass is already running on this exact data")
            return
        }
        activeInputs = inputs
        generation += 1
        val mine = generation
        job?.cancel()
        job = viewModelScope.launch {
            loading = true
            try {
                val base = withContext(Dispatchers.IO) {
                    // DbGate: Core.base reads the db through the native connection,
                    // and a concurrent sync — which CHECKPOINTS/TRUNCATEs the WAL
                    // after its inserts — can yank a WAL mapping out from under it.
                    // That race SIGBUSed inside liboura_core at 17:04 (the read
                    // side of the same discipline that gates sync's writes).
                    md.thomas.openoura.DbGate.lock.withLock { Core.base(app) }
                }
                if (mine != generation) return@launch
                if (base.error != null) {
                    log("core", "summary error: ${base.error}")
                    // Keep whatever is already on screen: an empty DB before the first
                    // sync is a normal state, not a reason to blank the UI.
                    if (summary == null) summary = base
                } else {
                    summary = base
                    SummaryCache.save(app, base)
                    HealthExport.push(app, base)
                }

                // The slow part: the on-device torch models. Absent in the `lite`
                // flavor, where ModelPipeline is a no-op and this returns immediately.
                val previous = summary
                val withModels = withContext(Dispatchers.Default) {
                    ModelPipeline.run(
                        context = app,
                        base = base,
                        previous = previous,
                        progress = { step -> viewModelScope.launch { modelProgress = step } },
                    )
                }
                if (mine != generation) return@launch
                if (withModels != null) {
                    summary = withModels
                    SummaryCache.save(app, withModels)
                    // Push again after the models land: the second pass is the one that
                    // carries sleep stages and detected sessions.
                    HealthExport.push(app, withModels)
                }
            } finally {
                if (mine == generation) {
                    loading = false
                    modelProgress = null
                }
            }
        }
    }
}
