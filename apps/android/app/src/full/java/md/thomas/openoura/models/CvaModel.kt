package md.thomas.openoura.models

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import md.thomas.openoura.store.DB
import kotlin.math.roundToLong

/**
 * On-device cardiovascular age: decode the ring's raw PPG (cva_raw_ppg_data, tag 0x81 /
 * 129) the same way the official app does, segment it into 1500-sample windows, and run
 * cva_2_1_0 — a faithful port of tools/run_cva_model.py and of
 * apps/ios/OuraApp/CvaModel.swift.
 *
 * This one reads the DB itself rather than sharing EventStore's decoded-JSON pass,
 * because it needs the raw `body` blobs.
 */
object CvaModel {

    private const val SEG_LEN = 1500
    private const val GAP_DS = 20L    // >2 s splits two PPG measurements
    // Raw-PPG v1 pipeline — the same model family the desktop/Python runners use.
    // cva_2_* is "cva-from-emb": it takes 128-dim embeddings, not raw waveforms,
    // and the upstream embedding model is not in the asset set — feeding it raw
    // PPG makes its own validator reject the batch (torch code 112). Exported to
    // .ptl with tools/export_mobile.py cva_1_3_0 (asset is gitignored like the
    // other .ptl files). Bridge signature: docs/cva-cardiovascular-age.md.
    private const val MODEL = "cva_1_3_0"

    /**
     * A long PPG archive can be tens of thousands of 1500-sample windows. Keep the most
     * recent 4000 (enough for the daily CVA estimate) so a hiking-heavy history does not
     * feed a 60 MB tensor into LibTorch.
     */
    private const val MAX_SEGS = 4000

    class Result(
        val vascularAge: Double,
        val pwv: Double,
        val segments: Int,
        val quality: Double = 0.0,
        val variance: Double = 0.0,
    )

    class Outcome(val result: Result?, val error: String?)

    /**
     * The CVA result (null when there is simply no usable PPG), plus a non-null error only
     * for genuine failures (model missing / inference failed despite having data).
     */
    fun run(
        context: Context,
        sex: String,
        age: Double,
        heightM: Double,
        weightKg: Double,
        ringSize: Double,
        serial: String? = null,
    ): Outcome {
        val modelPath = ModelAssets.path(context, MODEL)
            ?: return Outcome(null, "cardiovascular model file missing from the app assets")

        // Segments stream into a window capped at the model's own MAX_SEGS: the raw PPG
        // blobs and the decoded waveform are consumed run by run, never kept whole. The
        // window keeps the LAST MAX_SEGS segments — byte-for-byte what the old
        // read-everything-then-slice-tail produced — but memory is now one measurement
        // run plus 24 MB, not the whole history (an all-`Float` boxed list of every
        // segment dominated the heap on a real 73-day history).
        val segments = ArrayDeque<FloatArray>()
        var totalSegments = 0
        fun keep(seg: FloatArray) {
            segments.addLast(seg)
            totalSegments++
            if (segments.size > MAX_SEGS) segments.removeFirst()
        }
        fun decodeInto(r: List<ByteArray>) {
            val wave = decode(r)
            var s = 0
            while (s + SEG_LEN <= wave.size) {
                keep(wave.copyOfRange(s, s + SEG_LEN))
                s += SEG_LEN
            }
        }

        try {
            // Read-only: a partial PPG read during a sync must fail loudly, never feed the
            // model a truncated waveform. tag=129 ordered by ring_timestamp is exactly
            // idx_events_tag_time — index-ordered scan, no sorter.
            SQLiteDatabase.openDatabase(
                DB.readPath(context), null, SQLiteDatabase.OPEN_READONLY
            ).use { db ->
                // Filter to the ring the summary is about, like the desktop's
                // RustRunner (cva.rs build_segments takes serial): the shared DB
                // also carries another ring's PPG, and a batch of two people's
                // waveforms fails the model's own quality gate (torch code 112)
                // — "rejected the PPG" — while each subject alone passes it.
                db.rawQuery(
                    "SELECT ring_timestamp, body FROM events " +
                        "WHERE tag=129 AND body IS NOT NULL" +
                        (if (serial != null) " AND serial = ?" else "") +
                        " ORDER BY ring_timestamp",
                    if (serial != null) arrayOf(serial) else null,
                ).use { c ->
                    var prevDs: Long? = null
                    var run: ArrayList<ByteArray>? = null
                    while (c.moveToNext()) {
                        val ds = c.getLong(0)
                        val body = c.getBlob(1) ?: continue
                        if (body.isEmpty()) continue
                        val last = prevDs
                        if (run != null && last != null && ds - last > GAP_DS) {
                            decodeInto(run)
                            run = null
                        }
                        run = (run ?: ArrayList()).apply { add(body) }
                        prevDs = ds
                    }
                    run?.let { decodeInto(it) }
                }
            }
        } catch (e: Exception) {
            return Outcome(null, "couldn't read the database for CVA: ${e.message}")
        }

        if (totalSegments == 0) return Outcome(null, null) // no usable PPG — benign

        val nSegs = segments.size
        val flat = FloatArray(nSegs * SEG_LEN)
        var at = 0
        for (seg in segments) {
            System.arraycopy(seg, 0, flat, at * SEG_LEN, SEG_LEN)
            at++
        }

        val sexVal = when (sex.uppercase()) {
            "F" -> -1f
            "O" -> 0f
            else -> 1f
        }
        val demo = floatArrayOf(
            // v1 demographics: [sex, height_m, age_years, ring_size] — no weight
            // (the model never consumes it; keep this in sync with the bridge).
            sexVal, heightM.toFloat(), age.toFloat(), ringSize.toFloat()
        )

        val out = TorchBridge.cva(modelPath, flat, nSegs, demo)
            // A null return means the model raised its own validation error (e.g. code
            // 112 — PPG quality/coverage insufficient), not that it failed to run. That
            // needs `cva_ppg` enabled on the ring plus a proper PPG-bearing measurement,
            // exactly as on iOS (docs/cva-cardiovascular-age.md). Word it as a data gate,
            // not a crash, so it does not read as a broken build.
            ?: return Outcome(
                null,
                if (nSegs < 8) "not enough clean PPG for cardiovascular age yet " +
                    "($nSegs segment${if (nSegs == 1) "" else "s"}) — enable cva_ppg and measure"
                else "cardiovascular model rejected the PPG ($nSegs segments) — " +
                    "quality too low for an estimate",
            )

        return Outcome(
            Result(
                vascularAge = (out[0] * 10).roundToLong() / 10.0,
                pwv = (out[1] * 100).roundToLong() / 100.0,
                segments = nSegs,
                quality = (out[2] * 100).roundToLong() / 100.0,
                variance = (out[3] * 100).roundToLong() / 100.0,
            ),
            null,
        )
    }

    /**
     * PPG delta stream: 0x80 marks the next 3 bytes as an absolute 24-bit sample;
     * otherwise a signed int8 delta from the previous sample.
     */
    internal fun decode(bodies: List<ByteArray>): FloatArray {
        var total = 0
        for (b in bodies) total += b.size
        val samples = FloatArray(total)
        var out = 0
        var acc = 0
        for (data in bodies) {
            var i = 0
            val n = data.size
            while (i < n) {
                val b = data[i].toInt() and 0xff
                if (b == 0x80 && i + 3 < n) {
                    var raw = (data[i + 1].toInt() and 0xff) or
                        ((data[i + 2].toInt() and 0xff) shl 8) or
                        ((data[i + 3].toInt() and 0xff) shl 16)
                    if (raw and 0x800000 != 0) raw -= 0x1000000
                    acc = raw
                    samples[out++] = acc.toFloat()
                    i += 4
                } else {
                    acc += data[i].toInt() // already sign-extended by Kotlin's Byte
                    samples[out++] = acc.toFloat()
                    i += 1
                }
            }
        }
        return if (out == samples.size) samples else samples.copyOf(out)
    }
}
