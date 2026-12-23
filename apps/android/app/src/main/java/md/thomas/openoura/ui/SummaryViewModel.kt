package md.thomas.openoura.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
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
import md.thomas.openoura.store.Prefs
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
            // What the phone already shows (memory, else the on-disk cache): if it
            // carries model output, the base step below must not overwrite that
            // cache, and a cancellation must requeue rather than strand it.
            val hadModelsAtStart = (summary ?: SummaryCache.load(app)).hasModelOutput()
            var publishedModels = false
            // Snapshot BEFORE the base step overwrites `summary`: the pipeline's
            // fallbacks (and the cache-replay branch, which carries illness
            // forward from `previous`) must see the last MODEL-BEARING summary,
            // not the model-free base computed moments ago in this same pass.
            val previous = summary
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
                    // Never clobber a model-bearing cache with the model-free base:
                    // a pass superseded before its models land would otherwise
                    // strand the phone (and the next launch) showing NO model
                    // output — exactly the state a rapid run of syncs caused on
                    // Dec 22 (18:46 base-only save, models pass superseded, and
                    // nothing re-triggered). The models pass replaces the cache
                    // with the full result shortly after.
                    if (!hadModelsAtStart) SummaryCache.save(app, base)
                    HealthExport.push(app, base)
                }

                // The slow part: the on-device torch models. Absent in the `lite`
                // flavor, where ModelPipeline is a no-op and this returns immediately.
                // Progress is tracked STRUCTURED (which model, how long, phase
                // fraction) and re-rendered once a second so elapsed time ticks
                // honestly even when a model emits nothing between its markers.
                // `previous` was snapshotted before the base step — it must carry
                // the last model-bearing summary, not the base just assigned above.
                passStartedAt = System.currentTimeMillis()
                ticker?.cancel()
                ticker = viewModelScope.launch {
                    while (isActive) {
                        renderModelLine()
                        delay(1_000)
                    }
                }
                val withModels = withContext(Dispatchers.Default) {
                    ModelPipeline.run(
                        context = app,
                        base = base,
                        previous = previous,
                        progress = { step -> viewModelScope.launch { onModelProgress(step) } },
                    )
                }
                if (mine != generation) return@launch
                if (withModels != null) {
                    summary = withModels
                    SummaryCache.save(app, withModels)
                    publishedModels = true
                    log("models", "summary view refreshed with model output " +
                        "(${(System.currentTimeMillis() - passStartedAt) / 1000}s)")
                    // Push again after the models land: the second pass is the one that
                    // carries sleep stages and detected sessions.
                    HealthExport.push(app, withModels)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                // A pass superseded WITHOUT any replacement that publishes would
                // strand the summary model-free forever (nothing else re-triggers
                // while the user just sits on the screen). Requeue exactly once;
                // a legitimate supersession has already bumped the generation and
                // is not retried here.
                if (!publishedModels && mine == generation && ModelPipeline.AVAILABLE) {
                    log("models", "pass cancelled before publishing — requeueing once")
                    viewModelScope.launch {
                        delay(2_000)
                        if (mine == generation) reload()
                    }
                }
                throw e
            } finally {
                ticker?.cancel()
                ticker = null
                act = null
                if (mine == generation) {
                    loading = false
                    modelProgress = null
                }
            }
        }
    }

    // ── live model-run reporting ────────────────────────────────────────────
    // The pipeline tags every emission with its owning model; anything with an
    // "x/y" phase fraction gets a linear ETA, everything else falls back to the
    // exponential moving average of that model's recent measured durations.
    // No invented percentages: when neither is known, only elapsed time shows.

    private var passStartedAt = 0L
    private var modelStartedAt = 0L
    private var act: md.thomas.openoura.models.ModelProgress? = null
    private var ticker: Job? = null

    private fun onModelProgress(mp: md.thomas.openoura.models.ModelProgress) {
        val prev = act
        if (prev?.model != null && prev.model != mp.model) {
            recordModelDuration(prev.model, System.currentTimeMillis() - modelStartedAt)
        }
        if (mp.model != null && prev?.model != mp.model) modelStartedAt = System.currentTimeMillis()
        act = mp
        renderModelLine()
    }

    private fun recordModelDuration(name: String, ms: Long) {
        if (ms < 200) return // stage markers, not measured work
        val prefs = Prefs.of(getApplication<Application>())
        val old = prefs.getLong("model-ema.$name", 0L)
        prefs.edit().putLong("model-ema.$name", if (old == 0L) ms else (old * 3 + ms) / 4).apply()
    }

    private fun renderModelLine() {
        val a = act ?: return
        val now = System.currentTimeMillis()
        val since = if (a.model != null) modelStartedAt else passStartedAt
        val sb = StringBuilder(a.label)
        sb.append("  ·  ${fmtDur((now - since) / 1000)} in")
        if (a.total > 0 && a.done in 0 until a.total) {
            val rem = (a.total - a.done).toLong() * (now - since) / a.done.coerceAtLeast(1) / 1000
            sb.append("  ·  ~${fmtDur(rem)} left")
        } else if (a.model != null) {
            val ema = Prefs.of(getApplication<Application>()).getLong("model-ema.${a.model}", 0L)
            if (ema > 0) {
                val rem = ((ema - (now - since)) / 1000).coerceAtLeast(5)
                sb.append("  ·  ~${fmtDur(rem)} left")
            }
        }
        modelProgress = sb.toString()
    }

    private fun fmtDur(s: Long) =
        if (s < 60) "${s}s" else "${s / 60}m${"%02d".format(s % 60)}s"
}

/** Does this summary carry model output (hypnograms, sessions, CVA, illness)?
 *  Used to protect the model-bearing cache from a model-free overwrite. */
private fun Summary?.hasModelOutput(): Boolean = this != null && (
    illness != null || cardio != null || workouts.isNotEmpty() ||
        nights.any { it.hasHypnogram }
)
