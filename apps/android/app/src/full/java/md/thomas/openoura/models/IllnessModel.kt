package md.thomas.openoura.models

import android.content.Context
import md.thomas.openoura.data.EventStore
import md.thomas.openoura.data.IllnessBiomarker
import md.thomas.openoura.data.IllnessResult
import md.thomas.openoura.data.Profile
import md.thomas.openoura.diag.Diagnostics.log
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * On-device Symptom Radar: assemble the 30-day biometric matrix + long-term baselines the
 * illness-detection model expects and run illness_detection_0_5_1 through the LibTorch
 * lite bridge. A faithful port of tools/run_illness_model.py and of
 * apps/ios/OuraApp/IllnessModel.swift (see docs/algorithms/illness-detection.md for the
 * full I/O contract). The model bakes in all normalization / calibration / thresholds — we
 * feed raw physiological values.
 *
 * HR/HRV come from the ring's own hrv_event (5-min rmssd_ms + hr_bpm); breathing rate is
 * reconstructed from the IBI stream (respiratory sinus arrhythmia), matching the Python
 * runner's respiratory_rate.py.
 */
object IllnessModel {

    const val N_DAYS = 30
    private const val MODEL = "illness_detection_0_5_1"
    private val IBI_TAGS = setOf(0x44, 0x60, 0x71)
    private val TEMP_TAGS = setOf(0x46, 0x69, 0x75)
    private const val DAY = 86400.0

    private class Nightly(
        val breath: Double,
        val avgHr: Double,
        val lowHr: Double,
        val hrv: Double,
        val skinTemp: Double,
        val dur: Double,
    )

    class Outcome(val result: IllnessResult?, val error: String?)

    fun run(
        context: Context,
        profile: Profile?,
        store: EventStore.Windowed,
        clock: EventStore.RingClock,
    ): Outcome {
        val tRun = System.currentTimeMillis()
        val modelPath = ModelAssets.path(context, MODEL)
            ?: return Outcome(null, "illness model file missing from the app assets")

        fun u(ds: Long, cu: Long) = clock.unixSeconds(ds, cu)
        val tz = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 1000.0

        // ── gather raw signals with absolute times ────────────────────────────
        val ibiT = ArrayList<Double>(); val ibiV = ArrayList<Double>()
        val hrvT = ArrayList<Double>(); val hrvR = ArrayList<Double>(); val hrvH = ArrayList<Double>()
        val tempT = ArrayList<Double>(); val tempV = ArrayList<Double>()
        val windows = ArrayList<Pair<Double, Double>>()
        val sed = HashMap<Int, Double>()
        val rest = HashMap<Int, Double>()

        // BOUNDED WINDOW, derived from captured_unix (wall time): the model's own
        // horizon is 30 wake-days, so rows for sleeps starting >45 days back cannot
        // affect its output at all — and a row's capture always follows the real
        // time it records, so every in-horizon sleep lies entirely above this cut.
        // (ring_timestamp would be the wrong axis: it is a per-boot counter.)
        val sinceId = store.maxRowKey()?.first?.let { maxCu ->
            store.minIdSince(maxCu - (DAY * 45).toLong())
        }
        log(
            "models",
            if (sinceId != null) "illness: streaming signal tags from id $sinceId"
            else "illness: streaming signal tags (full history)",
        )
        store.stream(listOf(0x44, 0x60, 0x71, 0x5D, 0x46, 0x69, 0x75, 0x76, 0x50), sinceId = sinceId) { events ->
        for (e in events) {
            when {
                e.tag in IBI_TAGS -> {
                    val arr = e.doubles("ibi_ms") ?: continue
                    var acc = 0.0
                    val base = u(e.ds, e.cu)
                    for (x0 in arr) {
                        val v = if (x0.isNaN()) 0.0 else x0
                        if (v > 0) {
                            acc += v / 1000.0
                            ibiT.add(base + acc)
                            ibiV.add(v)
                        }
                    }
                }
                e.tag == 0x5D -> { // hrv_event: 5-min avg RMSSD + HR
                    val rm = e.doubles("rmssd_ms") ?: continue
                    val hb = e.doubles("hr_bpm")
                    val step = (e.num("interval_min") ?: 5.0) * 60.0
                    val base = u(e.ds, e.cu)
                    rm.forEachIndexed { i, r0 ->
                        val r = if (r0.isNaN()) 0.0 else r0
                        if (r > 0) {
                            hrvT.add(base + i * step)
                            hrvR.add(r)
                            hrvH.add(
                                hb?.getOrNull(i) ?: Double.NaN
                            )
                        }
                    }
                }
                e.tag in TEMP_TAGS -> {
                    val arr = e.doubles("temps_c") ?: continue
                    val base = u(e.ds, e.cu)
                    for (x0 in arr) {
                        val v = if (x0.isNaN()) 0.0 else x0
                        if (v > 20) { tempT.add(base); tempV.add(v) }
                    }
                }
                e.tag == 0x76 -> { // bedtime_period
                    val s = e.long("bedtime_start_ds")
                    val en = e.long("bedtime_end_ds")
                    if (s != null && en != null && en > s) {
                        windows.add(u(s, e.cu) to u(en, e.cu))
                    }
                }
                else -> {
                    val met = e.doubles("met") ?: continue
                    val base = u(e.ds, e.cu)
                    met.forEachIndexed { i, m0 ->
                        val mv = if (m0.isNaN()) 1.0 else m0
                        val d = ((base + i * 60.0 + tz) / DAY).toInt()
                        if (mv < 1.05) rest[d] = (rest[d] ?: 0.0) + 60
                        else if (mv < 2.0) sed[d] = (sed[d] ?: 0.0) + 60
                    }
                }
            }
        }
        }

        // The per-window scans below are binary searches, so the signal arrays
        // must be time-sorted. Rows arrive in insertion order, which is NOT
        // chronological — one sort per array here (~0.2 s) replaces a full
        // linear scan per window in the hot loop (the 100M-iteration cost).
        sortByTime(ibiT, listOf(ibiV))
        sortByTime(hrvT, listOf(hrvR, hrvH))
        sortByTime(tempT, listOf(tempV))

        // ── per wake-day nightly biometrics (longest sleep wins) ──────────────
        log("models", "illness: signals gathered in ${System.currentTimeMillis() - tRun}ms " +
            "(${windows.size} windows) — biometrics+tensors")
        val perDay = HashMap<Int, Nightly>()
        for ((start, end) in windows) {
            val dur = end - start
            if (dur < 3600) continue
            val wakeDay = ((end + tz) / DAY).toInt()
            val hIdx = indicesInRange(hrvT, start, end)
            if (hIdx.count() < 3) continue
            val rmssd = median(hIdx.map { hrvR[it] })
            val hrs = hIdx.map { hrvH[it] }.filter { it.isFinite() }
            if (hrs.size < 3) continue
            val iIdx = indicesInRange(ibiT, start, end)
            val breath = if (iIdx.count() > 200) {
                respiratoryRate(iIdx.map { ibiT[it] }, iIdx.map { ibiV[it] })
            } else {
                Double.NaN
            }
            val tIdx = indicesInRange(tempT, start, end)
            val skin = if (tIdx.isEmpty()) Double.NaN else median(tIdx.map { tempV[it] })
            val n = Nightly(breath, median(hrs), hrs.min(), rmssd, skin, dur)
            val existing = perDay[wakeDay]
            if (existing == null || dur > existing.dur) perDay[wakeDay] = n
        }
        val anchor = perDay.keys.maxOrNull() ?: return Outcome(null, null)

        // ── 30-day columns (index 0 = today) ──────────────────────────────────
        fun col(pick: (Nightly) -> Double) = FloatArray(N_DAYS) { i ->
            perDay[anchor - i]?.let { pick(it).toFloat() } ?: Float.NaN
        }
        val breath = col { it.breath }
        val avgHr = col { it.avgHr }
        val lowHr = col { it.lowHr }
        val hrv = col { it.hrv }
        val skin = DoubleArray(N_DAYS) { i -> perDay[anchor - i]?.skinTemp ?: Double.NaN }
        val finiteSkin = skin.filter { it.isFinite() }
        val baseTemp = if (finiteSkin.isEmpty()) Double.NaN else median(finiteSkin)
        val tempDev = FloatArray(N_DAYS) { i ->
            if (skin[i].isFinite() && baseTemp.isFinite()) (skin[i] - baseTemp).toFloat()
            else Float.NaN
        }
        val sedC = FloatArray(N_DAYS) { i -> sed[anchor - i]?.toFloat() ?: Float.NaN }
        val restC = FloatArray(N_DAYS) { i -> rest[anchor - i]?.toFloat() ?: Float.NaN }

        // 301/302 guards (mirror the model's own input validator)
        if (!tempDev[0].isFinite()) {
            return Outcome(
                IllnessResult(
                    available = false, status = "MISSING_LAST_NIGHT_SLEEP", trafficLight = "",
                    score = 0.0, decision = 0, date = "", daysWithData = 0, biomarkers = emptyList(),
                ),
                null,
            )
        }
        if (tempDev.take(14).count { !it.isFinite() } > 7) {
            return Outcome(
                IllnessResult(
                    available = false, status = "MISSING_SLEEP_DATA", trafficLight = "",
                    score = 0.0, decision = 0, date = "", daysWithData = 0, biomarkers = emptyList(),
                ),
                null,
            )
        }

        // ── long-term baselines + demographics ────────────────────────────────
        val rhrF = lowHr.map { it.toDouble() }.filter { it.isFinite() }
        val hrvF = hrv.map { it.toDouble() }.filter { it.isFinite() }
        val sedF = sedC.map { it.toDouble() }.filter { it.isFinite() }
        val h = profile?.heightM ?: 1.78
        val w = profile?.weightKg ?: 75.0
        val bmi = w / (h * h)
        val sex = when (profile?.sex?.uppercase()) {
            "F" -> -1f
            "O" -> 0f
            else -> 1f
        }
        val (y, mo, dd) = civil(anchor)
        // Monday = 0, matching the Python runner and the Swift port.
        val dow = ((java.time.LocalDate.of(y, mo, dd).dayOfWeek.value + 6) % 7).toFloat()

        val scalars = floatArrayOf(
            (profile?.age ?: 30.0).toFloat(), bmi.toFloat(), sex, dow,
            avg(rhrF, 55.0).toFloat(), std(rhrF, 3.0).toFloat(),
            avg(hrvF, 45.0).toFloat(), std(hrvF, 6.0).toFloat(),
            (if (baseTemp.isFinite()) baseTemp else 36.0).toFloat(), std(finiteSkin, 0.2).toFloat(),
            avg(sedF, 30000.0).toFloat(), std(sedF, 4000.0).toFloat(),
        )

        // 7×30 row-major, in the order the model's validator expects
        val series = FloatArray(7 * N_DAYS)
        listOf(breath, avgHr, lowHr, hrv, tempDev, sedC, restC).forEachIndexed { k, c ->
            c.copyInto(series, k * N_DAYS)
        }

        log("models", "illness: tensors built in ${System.currentTimeMillis() - tRun}ms — inference")
        val out = TorchBridge.illness(modelPath, series, scalars)
            ?: return Outcome(null, "illness inference failed")
        log("models", "illness: inference returned in ${System.currentTimeMillis() - tRun}ms total")

        val score = out[0].toDouble()
        val decision = out[1].roundToInt()
        val light = listOf("NO_SIGNS", "MINOR_SIGNS", "MAJOR_SIGNS")[decision.coerceIn(0, 2)]
        val labels = listOf("AverageBreath", "LowestHeartRate", "AverageHrv", "TemperatureDeviation")
        val biomarkers = ArrayList<IllnessBiomarker>()
        labels.forEachIndexed { b, label ->
            val isOut = out[2 + b * 4]
            val value = out[2 + b * 4 + 1]
            val lo = out[2 + b * 4 + 2]
            val hi = out[2 + b * 4 + 3]
            if (listOf(isOut, value, lo, hi).any { !it.isFinite() }) return@forEachIndexed
            val flagged = isOut.roundToInt() == 1
            biomarkers.add(
                IllnessBiomarker(
                    type = label,
                    value = value.toDouble(),
                    lower = lo.toDouble(),
                    upper = hi.toDouble(),
                    indicatesSymptoms = flagged,
                    reason = if (!flagged) null else if (value > hi) "ELEVATED" else "DECREASED",
                )
            )
        }

        return Outcome(
            IllnessResult(
                available = true,
                status = light,
                trafficLight = light,
                score = score,
                decision = decision,
                date = "%04d-%02d-%02d".format(y, mo, dd),
                daysWithData = tempDev.count { it.isFinite() },
                biomarkers = biomarkers,
            ),
            null,
        )
    }

    // ── respiratory rate (RSA) — port of tools/respiratory_rate.py ────────────
    private const val FS = 4.0
    private const val RESP_LO = 0.15
    private const val RESP_HI = 0.40
    private const val WIN_S = 60.0
    private const val STEP_S = 30.0

    fun respiratoryRate(ts: List<Double>, ibi: List<Double>): Double {
        // ectopic filter: physiological range, then within 30% of the median
        val t = ArrayList<Double>()
        val v = ArrayList<Double>()
        ibi.forEachIndexed { i, x ->
            if (x in 300.0..2000.0) { t.add(ts[i]); v.add(x) }
        }
        if (v.size < 30) return Double.NaN
        val med = median(v)
        val t2 = ArrayList<Double>()
        val v2 = ArrayList<Double>()
        v.forEachIndexed { i, x ->
            if (abs(x - med) <= 0.30 * med) { t2.add(t[i]); v2.add(x) }
        }
        if (v2.size < 30 || (t2.last() - t2.first()) < WIN_S) return Double.NaN

        val span = t2.last() - t2.first()
        // A mis-dated bedtime (ring reboot on a long hike) can span days and allocate
        // tens of millions of samples. Cap at an implausible night.
        if (span > 18 * 3600) return Double.NaN
        val n = (span * FS).toInt()
        if (n < (WIN_S * FS).toInt()) return Double.NaN

        // 4 Hz resample (linear interpolation on the IBI tachogram)
        var x = DoubleArray(n)
        var j = 0
        for (k in 0 until n) {
            val tk = t2.first() + k / FS
            while (j < t2.size - 2 && t2[j + 1] < tk) j++
            val t0 = t2[j]
            val t1 = t2[j + 1]
            val f = if (t1 > t0) (tk - t0) / (t1 - t0) else 0.0
            x[k] = v2[j] + (v2[j + 1] - v2[j]) * f
        }
        x = bandpass(x)

        // per-window dominant respiratory frequency (direct DFT scan over the band)
        val win = (WIN_S * FS).toInt()
        val hop = (STEP_S * FS).toInt()
        val rr = ArrayList<Double>()
        var i = 0
        while (i + win <= x.size) {
            dominantFreq(x, i, win)?.let { rr.add(it * 60.0) }
            i += hop
        }
        return if (rr.size >= 3) median(rr) else Double.NaN
    }

    /** Windowed-sinc respiratory band-pass (scipy-free; matches the Python fallback). */
    private fun bandpass(x: DoubleArray): DoubleArray {
        val mean = x.average()
        val centered = DoubleArray(x.size) { x[it] - mean }
        val n = 129
        val kern = DoubleArray(n)
        for (i in 0 until n) {
            val t = i - (n - 1) / 2.0
            val lo = 2 * RESP_LO / FS * sinc(2 * RESP_LO / FS * t)
            val hi = 2 * RESP_HI / FS * sinc(2 * RESP_HI / FS * t)
            val hann = 0.5 - 0.5 * cos(2 * Math.PI * i / (n - 1))
            kern[i] = (hi - lo) * hann
        }
        val km = kern.average()
        for (i in 0 until n) kern[i] -= km

        // 'same' convolution
        val out = DoubleArray(centered.size)
        val half = n / 2
        for (i in centered.indices) {
            var acc = 0.0
            for (k in 0 until n) {
                val idx = i + k - half
                if (idx in centered.indices) acc += centered[idx] * kern[k]
            }
            out[i] = acc
        }
        return out
    }

    /** Dominant frequency in [RESP_LO, RESP_HI] via a direct DFT scan; null if no clear peak. */
    // The DFT's trig arguments depend only on (bin, k) — never on the hop —
    // so the whole frequency grid, Hann window and sin/cos tables are built
    // once per window length. dominantFreq is called ~400k times per model
    // run; this is what turns minutes of Math.sin/cos into a multiply-add
    // scan, bit-identically (same summation order and arguments as before).
    private class DftTables(
        val freqs: DoubleArray,
        val hann: DoubleArray,
        val cosT: Array<DoubleArray>,
        val sinT: Array<DoubleArray>,
    )

    private var dftCache: Pair<Int, DftTables>? = null
    private var dftScratch: DoubleArray = DoubleArray(0)

    private fun dftTables(len: Int): DftTables {
        dftCache?.let { if (it.first == len) return it.second }
        val freqs = ArrayList<Double>()
        var f = RESP_LO // same accumulation as the original loop (same rounding)
        while (f <= RESP_HI) {
            freqs.add(f)
            f += 0.005
        }
        val hann = DoubleArray(len) { 0.5 - 0.5 * cos(2 * Math.PI * it / (len - 1)) }
        val cosT = Array(freqs.size) { b ->
            DoubleArray(len) { k -> cos(2 * Math.PI * freqs[b] * k / FS) }
        }
        val sinT = Array(freqs.size) { b ->
            DoubleArray(len) { k -> sin(2 * Math.PI * freqs[b] * k / FS) }
        }
        dftScratch = DoubleArray(len)
        return DftTables(freqs.toDoubleArray(), hann, cosT, sinT).also {
            dftCache = len to it
        }
    }

    private fun dominantFreq(seg: DoubleArray, off: Int, len: Int): Double? {
        val t = dftTables(len)
        var m = 0.0
        for (k in 0 until len) m += seg[off + k]
        m /= len
        val s = dftScratch
        for (k in 0 until len) s[k] = (seg[off + k] - m) * t.hann[k]
        val powers = ArrayList<Double>(t.freqs.size)
        var maxP = -Double.MAX_VALUE
        var mi = -1
        for (b in t.freqs.indices) {
            var re = 0.0
            var im = 0.0
            val cs = t.cosT[b]
            val sn = t.sinT[b]
            for (k in 0 until len) {
                re += s[k] * cs[k]
                im -= s[k] * sn[k]
            }
            val p = re * re + im * im
            powers.add(p)
            if (p > maxP) { // first occurrence of the max, as indexOf(maxOrNull) did
                maxP = p
                mi = b
            }
        }
        if (maxP < 4.0 * median(powers)) return null // require a real peak
        return t.freqs[mi]
    }

    private fun sinc(x: Double): Double = if (x == 0.0) 1.0 else sin(Math.PI * x) / (Math.PI * x)

    // ── helpers ───────────────────────────────────────────────────────────────
    private fun indicesInRange(ts: List<Double>, lo: Double, hi: Double): IntRange {
        // Binary bounds on a time-sorted array (see sortByTime at the gather end);
        // returns the closed [lo,hi] slice as a half-open index range.
        var a = 0
        var b = ts.size
        while (a < b) {
            val m = (a + b) ushr 1
            if (ts[m] < lo) a = m + 1 else b = m
        }
        val from = a
        a = from
        b = ts.size
        while (a < b) {
            val m = (a + b) ushr 1
            if (ts[m] <= hi) a = m + 1 else b = m
        }
        return from until a
    }

    /** Sort [keys] ascending, permuting each column in [cols] identically. */
    private fun sortByTime(keys: ArrayList<Double>, cols: List<ArrayList<Double>>) {
        val n = keys.size
        if (n < 2) {
            keys.sort()
            return
        }
        val idx = Array(n) { it }
        java.util.Arrays.sort(idx, compareBy { keys[it] })
        for (col in cols) {
            val src = ArrayList(col)
            for (i in 0 until n) col[i] = src[idx[i]]
        }
        keys.sort()
    }

    internal fun median(a: List<Double>): Double {
        if (a.isEmpty()) return Double.NaN
        val s = a.sorted()
        val n = s.size
        return if (n % 2 == 1) s[n / 2] else (s[n / 2 - 1] + s[n / 2]) / 2
    }

    private fun avg(a: List<Double>, d: Double): Double = if (a.isEmpty()) d else a.average()

    private fun std(a: List<Double>, d: Double): Double {
        if (a.size <= 1) return d
        val m = a.average()
        return sqrt(a.sumOf { (it - m) * (it - m) } / a.size)
    }

    /** Howard Hinnant civil_from_days — matches oura-summary / run_illness_model.py. */
    internal fun civil(days: Int): Triple<Int, Int, Int> {
        val z = days + 719468
        val era = (if (z >= 0) z else z - 146096) / 146097
        val doe = z - era * 146097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val y = yoe + era * 400
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = doy - (153 * mp + 2) / 5 + 1
        val m = if (mp < 10) mp + 3 else mp - 9
        return Triple(y + if (m <= 2) 1 else 0, m, d)
    }
}
