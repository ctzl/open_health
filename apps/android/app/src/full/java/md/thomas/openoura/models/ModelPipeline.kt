package md.thomas.openoura.models

import android.content.Context
import md.thomas.openoura.data.Cardio
import md.thomas.openoura.data.EventStore
import md.thomas.openoura.data.Summary
import md.thomas.openoura.data.stagedSleepDebt
import md.thomas.openoura.diag.Diagnostics.log
import md.thomas.openoura.store.DB
import md.thomas.openoura.store.Prefs
import kotlin.math.roundToLong
import kotlin.coroutines.coroutineContext
import kotlin.system.measureTimeMillis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.withLock

/**
 * The slow part: run the on-device torch models and fold their results into the summary.
 * Port of `Core.withModels` in apps/ios/OuraApp/Core.swift.
 *
 * Models share one LibTorch runtime, so they run one after another (the JNI bridge also
 * serializes `forward()`). Concurrent inference raced the interpreter and peaked RAM on
 * hiking-heavy histories. Each reports a per-model error for genuine failures; those
 * surface in `modelErrors`.
 */
object ModelPipeline {
    const val AVAILABLE = true

    /** Tag a progress emission with its owning model and parse any "x/y" phase
     *  fraction the model's own progress text carries. */
    private val FRACTION = Regex("""(\d+)\s*/\s*(\d+)""")
    private fun emit(progress: (ModelProgress) -> Unit, model: String?, text: String) {
        val m = FRACTION.find(text)
        progress(ModelProgress(
            model,
            m?.groupValues?.get(1)?.toIntOrNull() ?: -1,
            m?.groupValues?.get(2)?.toIntOrNull() ?: -1,
            text,
        ))
    }

    suspend fun run(
        context: Context,
        base: Summary,
        previous: Summary?,
        progress: (ModelProgress) -> Unit,
    ): Summary? = md.thomas.openoura.DbGate.lock.withLock {
        val t0 = System.currentTimeMillis()
        val s = runLocked(context, base, previous, progress)
        // The pass is only observable without this: models finish quietly today,
        // and "is it done? did anything update?" is invisible from the logs too.
        log("models", "pass complete in ${System.currentTimeMillis() - t0}ms" +
            if (s == null) " (superseded — no result)" else "")
        s
    }

    private suspend fun runLocked(
        context: Context,
        base: Summary,
        previous: Summary?,
        progress: (ModelProgress) -> Unit,
    ): Summary? {
        TorchBridge.loadError?.let {
            log("models", it)
            return base.copy(modelErrors = listOf(it))
        }

        var s = base
        val profile = base.profile

        var staged: Map<String, List<Int>> = emptyMap()
        var cva: CvaModel.Result? = null
        var workouts = emptyList<md.thomas.openoura.data.WorkoutSession>()
        var illness: md.thomas.openoura.data.IllnessResult? = null
        var sleepErr: String? = null
        var skippedAll = false
        var stampForThisRun: String? = null
        var cvaErr: String? = null
        var actErr: String? = null
        var illErr: String? = null

        // Windowed reads, not one giant list, and INCREMENTAL state, not re-derived
        // state. The clock walk consumes only rows captured since the last run (epoch
        // state + watermark persist in ring-clock-cache.json — the walk is a pure
        // stream consumer, so resuming is identical to a full scan); each model reads
        // only its own tags via the tag indexes and its per-day cache; CVA streams PPG
        // into a bounded segment window. This is the same strategy the official client
        // uses — history length must not be a cost per run. The old full-union view
        // scan + 3.4M-row materialized list is what took "forever" and OOM'd.
        progress(ModelProgress(null, label = "reading ring data…"))
        var readErr: String? = null
        try {
            EventStore.Windowed(DB.readPath(context)).use { store ->
                val clockCache = java.io.File(context.filesDir, "ring-clock-cache.json")
                var resumeEpochs: List<EventStore.Epoch> = emptyList()
                var watermark: Pair<Long, Long>? = null
                runCatching {
                    if (clockCache.isFile) {
                        val text = clockCache.readText()
                        val nl = text.indexOf('\n')
                        val parts = if (nl > 0) text.substring(0, nl).split(",") else emptyList()
                        if (parts.size == 2) {
                            val wm = parts[0].toLong() to parts[1].toLong()
                            val eps = EventStore.RingClock.restore(text.substring(nl + 1))
                            val maxKey = store.maxRowKey()
                            // Resume only while the store still contains everything the
                            // cache consumed (a rolled-back/replaced DB rebuilds).
                            if (!eps.isNullOrEmpty() && maxKey != null &&
                                EventStore.RingClock.keyCmp(maxKey, wm) >= 0) {
                                watermark = wm
                                resumeEpochs = eps
                            }
                        }
                    }
                }
                val keyed = store.clockKeyed(watermark).iterator()
                // Whole-path skip: the clock walk is a superset of every model's input
                // stream, so if maxRowKey still equals the stamp of the last completed
                // pass (same event count, same model/profile key), NO model input can
                // have changed — events are append-only. Replay the caches instead of
                // re-validating 1.6M rows the models already fingerprinted.
                val stampFile = java.io.File(context.filesDir, "models-stamp.json")
                // Whole-path key: build/db identity + the profile. The profile is in
                // the PATH stamp on purpose (an edit must re-validate activity days),
                // but per-model cache keys are scoped to what each model consumes —
                // staging (SleepNet ignores the profile) survives profile edits.
                val globalKey = ModelCacheStore.modelKey(
                    context, "stamp", ModelCacheStore.profileFields(profile)
                )
                val maxKey = store.maxRowKey()
                val stamp = maxKey?.let { "${it.first},${it.second} $globalKey" }
                stampForThisRun = stamp
                val prevStamp = runCatching { stampFile.readText() }.getOrNull()
                val fresh = stamp != null && prevStamp == stamp
                // Bound the activity input scan only when the last completed pass ran
                // over this same store and only appends happened since (rowids grow).
                // A lower max rowid = a replaced base file: re-validate everything.
                val horizonCu = runCatching {
                    val prevRow = prevStamp?.substringBefore(' ')?.substringAfter(',')?.toLong()
                    if (prevRow != null && maxKey != null && maxKey.second > prevRow)
                        maxKey.first - 90L * 86400
                    else null
                }.getOrNull()
                if (fresh) {
                    staged = ModelCacheStore.load(
                        context, ModelCacheStore.STAGING_FILE, SleepStaging.cacheKey(context),
                        StagedNightEntry.serializer()
                    ).mapNotNull { (k, e) -> e.stages.ifEmpty { null }?.let { k to it } }.toMap()
                    workouts = ModelCacheStore.load(
                        context, ModelCacheStore.ACTIVITY_FILE, ActivityModel.cacheKey(context, profile),
                        ActivityDayEntry.serializer()
                    ).values.flatMap { it.sessions }
                    illness = previous?.illness
                    skippedAll = true
                    log(
                        "models",
                        "no new events since last completed pass (wm ${maxKey!!.first}) — replaying caches",
                    )
                    // The stamp+globalKey are unified now, so a fresh stamp means
                    // these caches came from the same key the last FULL pass
                    // completed with. This guard is the belt-and-braces against a
                    // deleted or truncated cache file: if coverage is clearly off
                    // (under half the nights, or everything empty), run real
                    // models instead of silently showing a hollow summary.
                    val wanted = base.nights.count { it.startDs != null }
                    if (staged.size * 2 < wanted ||
                        (staged.isEmpty() && workouts.isEmpty() && illness == null)) {
                        skippedAll = false
                        log("models", "replay covers ${staged.size}/$wanted staged nights — running models instead")
                    }
                } else if (keyed.hasNext() || resumeEpochs.isNotEmpty()) {
                    // A newer reload cancelled this one: bail at the next phase
                    // boundary instead of grinding out models nobody will display.
                    coroutineContext.ensureActive()
                    var lastKey = watermark ?: (0L to 0L)
                    val evs = Sequence {
                        object : Iterator<EventStore.Ev> {
                            private var nx: EventStore.Ev? = advance()
                            private fun advance(): EventStore.Ev? {
                                if (!keyed.hasNext()) return null
                                val (k, e) = keyed.next()
                                lastKey = k
                                return e
                            }
                            override fun hasNext() = nx != null
                            override fun next(): EventStore.Ev {
                                val e = nx ?: throw NoSuchElementException()
                                nx = advance()
                                return e
                            }
                        }
                    }
                    var clock: EventStore.RingClock? = null
                    val tClock = measureTimeMillis {
                        clock = EventStore.RingClock(evs, resumeEpochs)
                    }
                    log(
                        "models",
                        "ring clock ready in ${tClock}ms " +
                            "(${resumeEpochs.size} epochs resumed from watermark ${watermark?.first ?: 0})",
                    )
                    if (lastKey.first > 0) {
                        runCatching {
                            clockCache.writeText("${lastKey.first},${lastKey.second}\n" + clock!!.snapshotJson())
                        }
                    }

                    coroutineContext.ensureActive()
                    emit(progress, "sleep", "sleep staging model…")
                    val tSleep = measureTimeMillis {
                        val rSleep = SleepStaging.run(context, base.nights, store, clock!!) { emit(progress, "sleep", it) }
                        staged = rSleep.staged
                        sleepErr = rSleep.error
                    }
                    log("models", "sleep staging done in ${tSleep}ms")

                    coroutineContext.ensureActive()
                    emit(progress, "activity", "activity model…")
                    val tAct = measureTimeMillis {
                        val rAct = ActivityModel.run(context, profile, store, clock!!, horizonCu) { emit(progress, "activity", it) }
                        workouts = rAct.sessions
                        actErr = rAct.error
                    }
                    log("models", "activity done in ${tAct}ms")

                    coroutineContext.ensureActive()
                    emit(progress, "illness", "illness model (symptom radar)…")
                    val tIll = measureTimeMillis {
                        val rIll = IllnessModel.run(context, profile, store, clock!!)
                        illness = rIll.result
                        illErr = rIll.error
                    }
                    log("models", "illness done in ${tIll}ms")
                }
            }
        } catch (e: CancellationException) {
            // Superseded by a newer reload: no partial stamp, no result.
            throw e
        } catch (e: Exception) {
            readErr = e.message ?: e.toString()
        }
        // Stamp a fully completed pass: the next launch with an unchanged DB
        // (maxRowKey equal) and unchanged model/profile key must run no model work.
        if (readErr == null && !skippedAll) {
            stampForThisRun?.let {
                runCatching { java.io.File(context.filesDir, "models-stamp.json").writeText(it) }
            }
        }
        if (readErr != null) {
            // The shared read failed: every event-fed model is unavailable this pass.
            // Surface one error; the publish below falls back to `previous`.
            sleepErr = readErr
            actErr = readErr
            illErr = readErr
        }

        coroutineContext.ensureActive()
        // (This segment was the pipeline's silent gap: instrumented so the
        // slow model is a measurement, not a guess.)
        val rCva = if (skippedAll) CvaModel.Outcome(null, null) else {
            emit(progress, "cva", "cardiovascular age model…")
            var out: CvaModel.Outcome? = null
            val tCva = measureTimeMillis {
                out = CvaModel.run(
                    context,
                    sex = profile?.sex ?: "M",
                    age = profile?.age ?: 30.0,
                    heightM = profile?.heightM ?: 1.78,
                    weightKg = profile?.weightKg ?: 75.0,
                    ringSize = profile?.ringSize ?: 10.0,
                    serial = Prefs.of(context).getString(Prefs.RING_SERIAL, null),
                )
            }
            log("models", "cva done in ${tCva}ms")
            out!!
        }
        cva = rCva.result
        cvaErr = rCva.error

        // If staging failed outright, refill from the last published summary so a
        // transient read failure can't strip hypnograms that were already on screen.
        if (sleepErr != null && staged.isEmpty() && previous != null) {
            staged = previous.nights.mapNotNull { night ->
                val sds = night.startDs ?: return@mapNotNull null
                val stages = night.stages?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                sds.toString() to stages
            }.toMap()
        }

        // Fold SleepNet's hypnogram + stage breakdown into each night, keyed by the exact
        // bedtime start_ds so two sleeps on one calendar day don't collide.
        s = s.copy(
            nights = s.nights.map { night ->
                val stages = night.startDs?.let { staged[it.toString()] }
                if (stages.isNullOrEmpty()) return@map night
                val total = stages.size.toDouble()
                fun pct(code: Int) = (stages.count { it == code } / total * 100).roundToLong().toDouble()
                val asleep = total - stages.count { it == 4 }
                night.copy(
                    stages = stages,
                    deepPct = pct(1),
                    lightPct = pct(2),
                    remPct = pct(3),
                    wakePct = pct(4),
                    efficiency = (asleep / total * 100).roundToLong().toDouble(),
                )
            }
        )

        // Staging can be partial while model inputs are still arriving. Never replace a
        // more complete model-free debt window with a transient "0 of 5" result; prefer
        // staged sleep only when it covers at least as many distinct days.
        s.stagedSleepDebt()?.let { stagedDebt ->
            if (stagedDebt.validDays >= (s.sleepDebt?.validDays ?: 0)) {
                s = s.copy(sleepDebt = stagedDebt)
            }
        }

        s = when {
            cva != null -> s.copy(
                cardio = Cardio(
                    vascularAge = cva.vascularAge,
                    chronologicalAge = profile?.age ?: 30.0,
                    pwvMs = cva.pwv,
                    segments = cva.segments,
                )
            )
            cvaErr != null -> s.copy(cardio = previous?.cardio)
            skippedAll -> s.copy(cardio = previous?.cardio ?: s.cardio)
            else -> s
        }

        // Never let a failed run replace real results with emptiness (the same principle
        // as the staged-sleep-debt coverage guard above).
        s = s.copy(
            workouts = if (actErr == null || workouts.isNotEmpty()) workouts
            else previous?.workouts ?: emptyList(),
            illness = if (illErr == null || illness != null) illness else previous?.illness,
            // Deduplicated: a failed shared read sets the same message on three models.
            modelErrors = listOfNotNull(sleepErr, cvaErr, actErr, illErr).distinct(),
        )
        // Silent emptiness is what stranded the phone with no model output once:
        // if every model came up empty while claiming no error, say so loudly.
        if (s.modelErrors.isEmpty() && !skippedAll &&
            staged.isEmpty() && workouts.isEmpty() && illness == null && cva == null) {
            log("models", "WARNING: every model produced no output and none reported an error")
        }
        return s
    }
}
