package md.thomas.openoura.data

import android.database.sqlite.SQLiteDatabase
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Shared DB reader for the on-device models. Sleep staging and activity detection both
 * need the same decoded-JSON event stream and time anchor; this is that read in one
 * place (the CVA model reads raw PPG blobs instead, so it opens the DB itself).
 *
 * Port of apps/ios/OuraApp/EventStore.swift.
 */
object EventStore {

    /**
     * A failed read must never masquerade as "no data": a truncated event list would wipe
     * every model-derived panel and get persisted by the summary cache.
     */
    class ReadException(message: String, cause: Throwable? = null) : Exception(message, cause)

    /**
     * A decoded event row: ring timestamp (ds), tag, compacted JSON fields, capture unix time.
     *
     * `fields` is a COMPACT view of the decoded JSON, not a JsonElement tree: numbers become
     * Long/Double, numeric arrays become DoubleArray, strings stay strings, and everything no
     * numeric reader can use (nested objects) is dropped. A 73-day history holds ~3M event
     * rows whose raw JSON is ~240 MB; kotlinx tree objects for that are several GB and the
     * model pass OOM'd at 01:2x on a real phone (256 MB heap, "1% free after GC"). The
     * compact form is ~10x smaller and keeps the per-key access semantics the models used:
     * non-numeric array slots survive as NaN so element positions never shift.
     */
    class Ev(
        val ds: Long,
        val tag: Int,
        val fields: Map<String, Any?>?,
        val cu: Long,
        val body: ByteArray?,
    ) {
        /** A numeric field of the decoded JSON, or null when absent/not a number. */
        fun num(key: String): Double? = when (val v = fields?.get(key)) {
            is Long -> v.toDouble()
            is Double -> v
            else -> null
        }

        /** An integral JSON literal, or null (a fractional number is not a long). */
        fun long(key: String): Long? = fields?.get(key) as? Long

        fun string(key: String): String? = fields?.get(key) as? String

        /** A numeric JSON array, or null when absent/not an array of numbers. */
        fun doubles(key: String): DoubleArray? = fields?.get(key) as? DoubleArray
    }

    /**
     * Parse decoded JSON once into the compact form described on [Ev].
     * Returns null for unparseable or non-object payloads — the reader skips those rows,
     * exactly as the old tree-parsing path did.
     *
     * Hot path (~1M rows per model pass): [fastFields] parses the flat-object grammar
     * directly into the compact map — the kotlinx tree path cost ~50 heap objects per
     * row and dominated the whole pipeline. fastFields covers every payload the tags in
     * this database produce and falls back to the tree parser for anything outside its
     * grammar; the parity test pins that both paths return identical maps.
     */
    internal fun compactify(text: String): Map<String, Any?>? =
        fastFields(text) ?: compactifyTree(text)

    internal fun fastFields(text: String): Map<String, Any?>? = try {
        FastJson(text).parseDoc()
    } catch (_: Exception) {
        null
    }

    /**
     * Recursive-descent reader for the object grammar decoded payloads use, emitting
     * the compact map directly: numbers (exact, via the JVM's own parsers) → Long for
     * integral tokens and Double otherwise; strings with standard JSON escapes → String;
     * arrays → DoubleArray with NaN in non-numeric slots (empty arrays kept, all-NaN
     * arrays dropped); booleans, nulls, and object-valued members dropped — entry for
     * entry the same map [compactifyTree] builds. Returns null (caller falls back to
     * the tree parser) on malformed JSON of any kind.
     */
    private class FastJson(private val s: String) {
        private var i = 0
        private var bad = false

        fun parseDoc(): Map<String, Any?>? {
            ws()
            if (i >= s.length || s[i] != '{') return null
            i++
            val out = HashMap<String, Any?>()
            ws()
            if (peek() == '}') { i++; ws(); return if (i == s.length) out else null }
            while (!bad) {
                ws()
                val key = readString() ?: return null
                ws()
                if (peek() != ':') return null
                i++
                ws()
                when (val c = peek()) {
                    '{' -> { if (!skipAny()) return null; dropKey(key) }
                    '[' -> {
                        val arr = readArray() ?: return null
                        if (arr.isEmpty() || arr.any { !it.isNaN() }) out[key] = arr
                    }
                    '"' -> { out[key] = readString() ?: return null }
                    't', 'f', 'n' -> { if (!skipLiteral()) return null; dropKey(key) }
                    else -> {
                        val v = readNumber() ?: return null
                        if (v != null) out[key] = v
                    }
                }
                ws()
                when (peek()) {
                    ',' -> { i++; continue }
                    '}' -> { i++; ws(); return if (i == s.length) out else null }
                    else -> return null
                }
            }
            return null
        }

        private fun dropKey(@Suppress("UNUSED_PARAMETER") k: String) { /* dropped member */ }

        private fun peek(): Char = if (i < s.length) s[i] else '\u0000'
        private fun ws() { while (i < s.length && s[i].let { it == ' ' || it == '\t' || it == '\n' || it == '\r' }) i++ }

        /**
         * Long/Double exactly as the tree path's longOrNull-then-doubleOrNull ladder:
         * tokens with '.' are always Double ("18.0" included — probed against kotlinx);
         * tokens without '.' that evaluate to an integral value ("18e0", "0e5", "-0",
         * "018") are Long when they fit a Long, and Double otherwise ("1e19", "18E-1").
         */
        private fun readNumber(): Any? {
            val start = i
            var neg = false
            if (peek() == '-' || peek() == '+') { neg = peek() == '-'; i++ }
            var digits = 0
            var mantissa = 0L
            var mantissaOverflow = false
            while (i < s.length && s[i].isDigit()) {
                val d = s[i] - '0'
                if (mantissa <= Long.MAX_VALUE / 10) mantissa = mantissa * 10 + d else mantissaOverflow = true
                i++; digits++
            }
            var hasFrac = false
            if (peek() == '.') {
                hasFrac = true; i++
                while (i < s.length && s[i].isDigit()) {
                    val d = s[i] - '0'
                    if (mantissa <= Long.MAX_VALUE / 10) mantissa = mantissa * 10 + d else mantissaOverflow = true
                    i++; digits++
                }
            }
            var exp = 0
            var hasExp = false
            if (peek() == 'e' || peek() == 'E') {
                hasExp = true; i++
                var expNeg = false
                if (peek() == '-' || peek() == '+') { expNeg = peek() == '-'; i++ }
                var expDigits = 0
                while (i < s.length && s[i].isDigit()) {
                    exp = (exp * 10 + (s[i] - '0')).coerceAtMost(10000)
                    i++; expDigits++
                }
                if (expDigits == 0) return null
                if (expNeg) exp = -exp
            }
            if (digits == 0) return null
            val token = { s.substring(start, i) }
            if (!hasFrac && !mantissaOverflow) {
                val m = if (neg) -mantissa else mantissa
                if (!hasExp) return m
                if (exp >= 0) {
                    var v = m
                    var fits = true
                    repeat(exp) { if (fits && (v > Long.MAX_VALUE / 10 || v < Long.MIN_VALUE / 10)) fits = false else v *= 10L }
                    if (fits) return v
                } else {
                    var div = 1L
                    var over = false
                    repeat(-exp) { if (!over && div <= Long.MAX_VALUE / 10) div *= 10L else over = true }
                    if (!over && m % div == 0L) return m / div
                }
            }
            return token().toDoubleOrNull() ?: null
        }

        private fun readString(): String? {
            if (peek() != '"') return null
            i++
            val sb = StringBuilder()
            while (true) {
                if (i >= s.length) return null
                val c = s[i]
                when {
                    c == '"' -> { i++; return sb.toString() }
                    c == '\\' -> {
                        i++
                        when (val e = s.getOrNull(i)) {
                            '"', '\\', '/' -> { sb.append(e); i++ }
                            'b' -> { sb.append('\b'); i++ }
                            'f' -> { sb.append('\u000C'); i++ }
                            'n' -> { sb.append('\n'); i++ }
                            'r' -> { sb.append('\r'); i++ }
                            't' -> { sb.append('\t'); i++ }
                            'u' -> {
                                if (i + 4 >= s.length) return null
                                val hex = s.substring(i + 1, i + 5)
                                val cp = hex.toIntOrNull(16) ?: return null
                                sb.append(cp.toChar()); i += 5
                            }
                            else -> return null
                        }
                    }
                    c.code < 0x20 -> return null
                    else -> { sb.append(c); i++ }
                }
            }
        }

        /** Array of values; numbers become doubles, every other element is NaN. */
        private fun readArray(): DoubleArray? {
            if (peek() != '[') return null
            i++
            var values = DoubleArray(8)
            var size = 0
            ws()
            if (peek() == ']') { i++; return values.copyOf(size) }
            while (true) {
                ws()
                val more = size >= values.size
                if (more) values = values.copyOf(size * 2)
                when (val c = peek()) {
                    '{', '[' -> { if (!skipAny()) return null; values[size] = Double.NaN }
                    '"' -> { if (readString() == null) return null; values[size] = Double.NaN }
                    't', 'f', 'n' -> { if (!skipLiteral()) return null; values[size] = Double.NaN }
                    else -> {
                        val v = readNumber() ?: return null
                        values[size] = when (v) {
                            is Long -> v.toDouble()
                            is Double -> v
                            else -> Double.NaN
                        }
                    }
                }
                size++
                ws()
                when (peek()) {
                    ',' -> { i++; continue }
                    ']' -> { i++; return values.copyOf(size) }
                    else -> return null
                }
            }
        }

        private fun skipLiteral(): Boolean {
            for (lit in arrayOf("true", "false", "null")) {
                if (s.startsWith(lit, i)) { i += lit.length; return true }
            }
            return false
        }

        /** Consume exactly one complete value of any kind, at any nesting depth. */
        private fun skipAny(): Boolean {
            ws()
            when (peek()) {
                '{' -> {
                    i++; ws()
                    if (peek() == '}') { i++; return true }
                    while (true) {
                        ws()
                        if (readString() == null) return false
                        ws()
                        if (peek() != ':') return false
                        i++
                        if (!skipAny()) return false
                        ws()
                        when (peek()) {
                            ',' -> { i++; continue }
                            '}' -> { i++; return true }
                            else -> return false
                        }
                    }
                }
                '[' -> {
                    i++; ws()
                    if (peek() == ']') { i++; return true }
                    while (true) {
                        if (!skipAny()) return false
                        ws()
                        when (peek()) {
                            ',' -> { i++; continue }
                            ']' -> { i++; return true }
                            else -> return false
                        }
                    }
                }
                '"' -> return readString() != null
                't', 'f', 'n' -> return skipLiteral()
                else -> return readNumber() != null
            }
        }
    }

    internal fun compactifyTree(text: String): Map<String, Any?>? = try {
        val obj = SummaryJson.parseToJsonElement(text) as? JsonObject
        obj?.mapNotNull { (k, v) ->
            when (v) {
                is JsonPrimitive -> when {
                    v.isString -> v.contentOrNull?.let { k to it as Any? }
                    else -> v.longOrNull?.let { k to it as Any? }
                        ?: v.doubleOrNull?.let { k to it as Any? }
                }
                is JsonArray -> {
                    val arr = DoubleArray(v.size) { i ->
                        ((v[i] as? JsonPrimitive)?.doubleOrNull) ?: Double.NaN
                    }
                    // Arrays with no numeric content at all ({"peaks":[{...}]} style)
                    // carry nothing any numeric reader can use: drop the key rather
                    // than keeping a NaN block. Mixed arrays stay — positions matter.
                    if (arr.isEmpty() || arr.any { !it.isNaN() }) k to (arr as Any?) else null
                }
                else -> null
            }
        }?.toMap()
    } catch (_: Exception) {
        null
    }

    /**
     * One open read handle for a whole model pass. Three access shapes, chosen by cost:
     *
     *  - [clockRows]: the sync-ordered full stream RingClock walks, as a LAZY merged
     *    sequence: `events` via its (captured_unix,id) index plus the tiny phone_anchors
     *    branch — never the events_with_anchors VIEW, which cannot use indexes and made
     *    every reader sort the whole 3.4M-row union (that is what took "forever").
     *    JSON is decoded only for anchor tags; rows are never retained.
     *
     *  - [window]: tag-filtered rows inside a ds window (idx_events_tag_time), raw table.
     *
     *  - [stream]: one tag-filtered pass (idx_events_decoded_tag), raw table, one row live
     *    at a time. Night/day windows hold thousands of rows; streams hold one.
     *
     * The row FILTER matches the original full read exactly (`decoded_json IS NOT NULL
     * OR (tag = 65 AND LENGTH(body) >= 14)`), so epoch splitting sees the identical
     * stream it always has (docs/clients.md: three implementations must agree).
     */
    class Windowed(dbPath: String) : AutoCloseable {
        private val db = try {
            SQLiteDatabase.openDatabase(dbPath, null, SQLiteDatabase.OPEN_READONLY)
        } catch (e: Exception) {
            throw ReadException("couldn't open the ring database: ${e.message}", e)
        }

        /** Same condition the view uses to synthesize phone-side time_sync anchors. */
        private val hasPhoneAnchors: Boolean = try {
            db.rawQuery(
                "SELECT 1 FROM sqlite_master WHERE type='table' AND name='phone_anchors' LIMIT 1",
                null,
            ).use { it.moveToFirst() }
        } catch (_: Exception) {
            false
        }

        private fun placeholders(n: Int) = (0 until n).joinToString(",") { "?" }

        private fun row(c: android.database.Cursor): Ev? {
            val fields = if (c.isNull(2)) null else compactify(c.getString(2)) ?: return null
            val body = if (c.isNull(4)) null else c.getBlob(4)
            return Ev(c.getLong(0), c.getInt(1), fields, c.getLong(3), body)
        }

        /** ((captured_unix, global sort id), row), the cursor already in that order. */
        private fun keyed(c: android.database.Cursor, idOffset: Long): Pair<Pair<Long, Long>, Ev> {
            val cu = c.getLong(3)
            val sortId = idOffset + c.getLong(5)
            return (cu to sortId) to requireNotNull(row(c))
        }

        private inner class RowCursor(
            private val c: android.database.Cursor,
            private val idOffset: Long,
        ) : Iterator<Pair<Pair<Long, Long>, Ev>> {
            private var nextRow: Pair<Pair<Long, Long>, Ev>? = advance()
            private fun advance(): Pair<Pair<Long, Long>, Ev>? {
                if (!c.moveToNext()) {
                    c.close()
                    return null
                }
                return keyed(c, idOffset)
            }
            override fun hasNext() = nextRow != null
            override fun next(): Pair<Pair<Long, Long>, Ev> {
                val r = nextRow ?: throw NoSuchElementException()
                nextRow = advance()
                return r
            }
        }

        /**
         * Sync-ordered clock stream as (global key, row) pairs, lazily. The `events`
         * branch is index-ordered (idx_events_capture is exactly (captured_unix,id), no
         * sorter); phone anchors are a handful of rows; the two merge in key order,
         * matching the view's global (captured_unix, id) order — with the view's +2^52
         * id offset for anchors. When [after] is given (the last key a caller already
         * consumed), the read starts at that captured_unix via the index and ties at the
         * watermark are dropped — the continuation is byte-identical to the tail of a
         * full walk, which is what lets RingClock state be cached instead of re-derived.
         */
        fun clockKeyed(after: Pair<Long, Long>? = null): Sequence<Pair<Pair<Long, Long>, Ev>> = sequence {
            fun cmp(x: Pair<Long, Long>, y: Pair<Long, Long>): Int = when {
                x.first != y.first -> x.first.compareTo(y.first)
                else -> x.second.compareTo(y.second)
            }
            val afterCu = after?.first ?: Long.MIN_VALUE
            val args = if (after == null) null else arrayOf(afterCu.toString())
            // body is deliberately NULL here: RingClock never touches sensor payloads, and
            // dragging 3.4M raw blobs through the heap is what OOM'd and stalled the pass.
            val sqlMain = "SELECT ring_timestamp, tag, " +
                "CASE WHEN tag IN (66,133) THEN decoded_json ELSE NULL END, captured_unix, CAST(NULL AS BLOB), id " +
                "FROM events " +
                "WHERE captured_unix >= ? AND (decoded_json IS NOT NULL OR (tag = 65 AND LENGTH(body) >= 14)) " +
                "ORDER BY captured_unix, id"
            val main = RowCursor(db.rawQuery(sqlMain, args ?: arrayOf(afterCu.toString())), 0L)
            fun take(key: Pair<Long, Long>) = after == null || cmp(key, after) > 0
            if (!hasPhoneAnchors) {
                for ((k, e) in main) if (take(k)) yield(k to e)
                return@sequence
            }
            val anchors = RowCursor(
                db.rawQuery(
                    "SELECT ring_timestamp, 66, " +
                        """'{"unix_time":' || unix_time || ',"source":"phone"}', captured_unix, NULL, id """ +
                        "FROM phone_anchors WHERE captured_unix >= ? ORDER BY captured_unix, id",
                    arrayOf(afterCu.toString()),
                ),
                4503599627370496L, // the view's anchor id offset — tie order must match
            )
            var a = if (anchors.hasNext()) anchors.next() else null
            for (m in main) {
                while (a != null && cmp(a.first, m.first) < 0) {
                    if (take(a.first)) yield(a); a = if (anchors.hasNext()) anchors.next() else null
                }
                if (take(m.first)) yield(m)
            }
            while (a != null) {
                if (take(a.first)) yield(a); a = if (anchors.hasNext()) anchors.next() else null
            }
        }

        /** Lowest events.id among rows captured at/after [cutoffUnix]. Derived
         *  fresh per run (never persisted): valid against ANY base file, since
         *  captured_unix is wall time and a row's capture always follows the
         *  real time it records. Consumers that only use rows newer than a
         *  horizon safely scan from here when cutoffUnix sits well below that
         *  horizon's start. */
        fun minIdSince(cutoffUnix: Long): Long? {
            db.rawQuery(
                "SELECT min(id) FROM events WHERE captured_unix >= ?",
                arrayOf(cutoffUnix.toString()),
            ).use {
                return if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null
            }
        }

        /** Highest global clock key currently in the store (both branches). */
        fun maxRowKey(): Pair<Long, Long>? {
            var best: Pair<Long, Long>? = null
            db.rawQuery(
                "SELECT captured_unix, id FROM events ORDER BY captured_unix DESC, id DESC LIMIT 1",
                null,
            ).use { if (it.moveToFirst()) best = it.getLong(0) to it.getLong(1) }
            if (hasPhoneAnchors) {
                db.rawQuery(
                    "SELECT captured_unix, id FROM phone_anchors " +
                        "ORDER BY captured_unix DESC, id DESC LIMIT 1",
                    null,
                ).use {
                    if (it.moveToFirst()) {
                        val k = it.getLong(0) to (4503599627370496L + it.getLong(1))
                        if (best == null || RingClock.keyCmp(best!!, k) < 0) best = k
                    }
                }
            }
            return best
        }

        /** Tag-filtered rows with ring timestamps in [loDs, hiDs]. Raw table, indexed. */
        fun window(tags: List<Int>, loDs: Long, hiDs: Long): List<Ev> {
            val args = (tags.map { it.toString() } + listOf(loDs.toString(), hiDs.toString()))
                .toTypedArray()
            val sql = "SELECT ring_timestamp, tag, decoded_json, captured_unix, body FROM events " +
                "WHERE tag IN (${placeholders(tags.size)}) AND ring_timestamp BETWEEN ? AND ?"
            val out = ArrayList<Ev>()
            try {
                db.rawQuery(sql, args).use { c ->
                    while (c.moveToNext()) row(c)?.let(out::add)
                }
            } catch (e: Exception) {
                throw ReadException("windowed ring read failed: ${e.message}", e)
            }
            return out
        }

        /**
         * One tag-filtered pass; the consumer sees each row exactly once, none retained.
         * [withFields]=false projects decoded_json as NULL — for body-only tags (step
         * packets) it skips per-row JSON parsing entirely, which is ~2/3 of the row cost.
         * [sinceId] bounds the scan to events inserted at or after that events.id
         * (insertion order — monotonic within one db file, unlike ring_timestamp,
         * which is a per-boot decisecond counter and RESETS on ring reboots, and
         * unlike file identity, which a delta-journal merge legitimately grows).
         * Callers must invalidate a floor whenever the base db FILE is replaced
         * (a pull), since the replacement renumbers ids. Correctness with a floor
         * rests on event rows being append-only per decoder build: a model's older
         * days cannot gain rows, and a decode-version change bumps the model
         * cache's global key (it embeds the app build) anyway.
         */
        fun <R> stream(
            tags: List<Int>,
            withFields: Boolean = true,
            sinceId: Long? = null,
            process: (Sequence<Ev>) -> R,
        ): R {
            val args = (tags.map { it.toString() } +
                if (sinceId != null) listOf(sinceId.toString()) else emptyList()).toTypedArray()
            val jsonCol = if (withFields) "decoded_json" else "CAST(NULL AS TEXT)"
            val sql = "SELECT ring_timestamp, tag, $jsonCol, captured_unix, body FROM events " +
                "WHERE tag IN (${placeholders(tags.size)}) AND decoded_json IS NOT NULL" +
                if (sinceId != null) " AND id >= ?" else ""
            val t0 = android.os.SystemClock.elapsedRealtime()
            var rows = 0L
            var nextBeacon = 250_000L
            return db.rawQuery(sql, args).use { c ->
                val r = process(Sequence {
                    object : Iterator<Ev> {
                        private var nextRow: Ev? = advance()
                        private fun advance(): Ev? {
                            while (c.moveToNext()) {
                                row(c)?.let {
                                    rows++
                                    if (rows >= nextBeacon) {
                                        nextBeacon += 250_000L
                                        md.thomas.openoura.diag.Diagnostics.log(
                                            "db",
                                            "stream tags=${tags.joinToString(",")} progress rows=$rows " +
                                                "at ${android.os.SystemClock.elapsedRealtime() - t0}ms",
                                        )
                                    }
                                    return it
                                }
                            }
                            return null
                        }
                        override fun hasNext() = nextRow != null
                        override fun next(): Ev {
                            val e = nextRow ?: throw NoSuchElementException()
                            nextRow = advance()
                            return e
                        }
                    }
                })
                md.thomas.openoura.diag.Diagnostics.log(
                    "db",
                    "stream tags=${tags.joinToString(",")} rows=$rows in " +
                        "${android.os.SystemClock.elapsedRealtime() - t0}ms",
                )
                r
            }
        }

        override fun close() = db.close()
    }

    class Epoch(
        var minDs: Long,
        var maxDs: Long,
        var captureMin: Long,
        var captureMax: Long,
        var fallbackAnchorUnix: Long,
        val anchors: MutableList<Anchor>,
        val ringAnchors: MutableList<Anchor> = ArrayList(),
        val boots: MutableList<Long> = ArrayList(),
    ) {
        /** boots sorted, built once per pass; boot segmentation is a binary search. */
        var bootDs: LongArray = LongArray(0)
    }

    data class Anchor(val ds: Long, val unix: Long)

    /**
     * `ds` (ring_timestamp) is a per-boot relative deciseconds counter — it resets to ~0
     * every time the ring reboots. A single global anchor therefore mis-dates older boots
     * (data scattered months off). Recover each boot "epoch" by walking events in real
     * sync order (captured_unix, then insertion id) and splitting on backward jumps in
     * ds, then anchor each epoch independently.
     *
     * This is one of THREE implementations that must agree — see docs/clients.md:
     * `crates/oura-summary/src/ring_time.rs`, `tools/epoch_time.py`, and this file
     * (plus its iOS twin in EventStore.swift).
     *
     * Epoch construction and replay recovery are paid once per model run rather than
     * once per sample.
     */
    class RingClock(rows: Sequence<Ev>, resumeEpochs: List<Epoch> = emptyList()) {

        /** Test seam: the same walk over an in-memory list. */
        constructor(events: Iterable<Ev>, resumeEpochs: List<Epoch> = emptyList())
            : this(events.asSequence(), resumeEpochs)

        private val epochs: List<Epoch>
        private val anchorOffsetsDs: LongArray

        init {
            val it = rows.iterator()
            require(it.hasNext() || resumeEpochs.isNotEmpty()) {
                "RingClock needs at least one event"
            }
            // The walk is a pure stream consumer: seeded with a previous run's epochs and
            // fed only rows after the cached watermark, it produces state identical to a
            // from-scratch full walk. That is the entire basis of the clock cache.
            val built = ArrayList(resumeEpochs)
            for (event in Sequence { it }) {
                val last = built.lastOrNull()
                if (last != null && event.ds >= last.maxDs - EPOCH_RESET_SLACK_DS) {
                    if (event.ds >= last.maxDs) {
                        last.maxDs = event.ds
                        last.fallbackAnchorUnix = event.cu
                    }
                    last.minDs = min(last.minDs, event.ds)
                    last.captureMin = min(last.captureMin, event.cu)
                    last.captureMax = maxOf(last.captureMax, event.cu)
                    if (event.tag == 0x42 || event.tag == 0x85) {
                        event.long("unix_time")?.let { unix ->
                            val a = Anchor(event.ds, unix)
                            last.anchors.add(a)
                            if (event.string("source") != "phone") {
                                last.ringAnchors.add(a)
                            }
                        }
                    }
                    if (event.tag == 0x41) {
                        last.boots.add(event.ds)
                    }
                } else {
                    val anchors = ArrayList<Anchor>()
                    val ringAnchors = ArrayList<Anchor>()
                    val boots = ArrayList<Long>()
                    if (event.tag == 0x42 || event.tag == 0x85) {
                        event.long("unix_time")?.let { unix ->
                            val a = Anchor(event.ds, unix)
                            anchors.add(a)
                            if (event.string("source") != "phone") {
                                ringAnchors.add(a)
                            }
                        }
                    }
                    if (event.tag == 0x41) {
                        boots.add(event.ds)
                    }
                    built.add(
                        Epoch(
                            minDs = event.ds,
                            maxDs = event.ds,
                            captureMin = event.cu,
                            captureMax = event.cu,
                            fallbackAnchorUnix = event.cu,
                            anchors = anchors,
                            ringAnchors = ringAnchors,
                            boots = boots,
                        )
                    )
                }
            }
            for (ep in built) {
                ep.anchors.sortBy { it.ds }
                ep.ringAnchors.sortBy { it.ds }
                ep.bootDs = ep.boots.sorted().toLongArray()
            }
            epochs = built
            anchorOffsetsDs = built
                .flatMap { it.anchors }
                .map { it.unix * 10 - it.ds }
                .sorted()
                .toLongArray()
        }

        private fun activeAnchors(epoch: Epoch, ds: Long): List<Anchor> {
            if (epoch.ringAnchors.isEmpty()) return epoch.anchors
            // First boot ds strictly greater than ds; bootBefore is the one before it.
            // Equivalent to the old filter{it<=ds}.max / filter{it>ds}.min, but O(log n)
            // — this runs per event, and epochs carry thousands of boot records.
            val b = epoch.bootDs
            var lo = 0
            var hi = b.size
            while (lo < hi) {
                val mid = (lo + hi) / 2
                if (b[mid] <= ds) lo = mid + 1 else hi = mid
            }
            val bootBefore = if (lo > 0) b[lo - 1] else null
            val bootAfter = if (lo < b.size) b[lo] else null
            val ringInSameSegment = epoch.ringAnchors.any { a ->
                (bootBefore == null || a.ds >= bootBefore) && (bootAfter == null || a.ds < bootAfter)
            }
            return if (ringInSameSegment) epoch.ringAnchors else epoch.anchors
        }

        private fun interpolateIfConsistent(anchors: List<Anchor>, ds: Long, fallback: Double): Double {
            var low = 0
            var high = anchors.size
            while (low < high) {
                val mid = (low + high) / 2
                if (anchors[mid].ds < ds) low = mid + 1 else high = mid
            }
            if (low == 0 || low >= anchors.size) return fallback
            val next = anchors[low]
            val prev = anchors[low - 1]
            if (next.ds == ds) return next.unix.toDouble()
            if (next.ds <= prev.ds) return fallback
            val wall = (next.unix - prev.unix).toDouble()
            val counter = (next.ds - prev.ds) / 10.0
            val tolerance = max(ANCHOR_AGREEMENT_SECONDS, counter * ANCHOR_AGREEMENT_FRACTION)
            if (wall < counter - tolerance || wall > counter + tolerance) return fallback
            val frac = (ds - prev.ds).toDouble() / (next.ds - prev.ds).toDouble()
            return prev.unix.toDouble() + frac * (next.unix - prev.unix).toDouble()
        }

        /**
         * Map a raw ds to wall-clock seconds via the ring's authoritative time-sync.
         * [capturedUnix] selects the right boot when ds ranges overlap.
         */
        fun unixSeconds(ds: Long, capturedUnix: Long? = null): Double {
            // Inline scan preserving the old filter+minByOrNull semantics exactly
            // (first strict minimum in epoch order), but without a per-call
            // ArrayList — this runs once per event.
            var selCap: Epoch? = null
            var selCapDist = Long.MAX_VALUE
            var selSpan: Epoch? = null
            var selSpanLen = Long.MIN_VALUE
            for (ep in epochs) {
                if (ds >= ep.minDs - EPOCH_RESET_SLACK_DS && ds <= ep.maxDs + EPOCH_RESET_SLACK_DS) {
                    if (capturedUnix != null) {
                        val d = captureDistance(capturedUnix, ep)
                        if (d < selCapDist) { selCapDist = d; selCap = ep }
                    } else {
                        val len = ep.maxDs - ep.minDs
                        if (len < selSpanLen) { selSpanLen = len; selSpan = ep }
                    }
                }
            }
            val epoch: Epoch = if (capturedUnix != null) selCap ?: epochs.last() else selSpan ?: epochs.last()

            val active = activeAnchors(epoch, ds)
            active.minByOrNull { abs(it.ds - ds) }?.let { anchor ->
                val nearest = anchor.unix.toDouble() + (ds - anchor.ds) / 10.0
                val predicted = interpolateIfConsistent(active, ds, nearest)
                if (capturedUnix == null ||
                    predicted <= (capturedUnix + FUTURE_SLACK_SECONDS).toDouble()
                ) {
                    return predicted
                }
            }

            // A from-zero recovery drain may replay an older boot after a newer one is
            // already stored. If the selected epoch projects an event more than six hours
            // beyond its phone capture time, fall back to the newest globally plausible
            // time_sync projection — otherwise replay fragments fabricate future days.
            if (capturedUnix != null) {
                latestPlausibleProjection(ds, capturedUnix)?.let { return it }
            }

            val fallback = epoch.fallbackAnchorUnix.toDouble() - (epoch.maxDs - ds) / 10.0
            return if (capturedUnix != null) {
                min(fallback, (capturedUnix + FUTURE_SLACK_SECONDS).toDouble())
            } else {
                fallback
            }
        }

        val latestUnix: Long
            get() = epochs.flatMap { it.anchors }.maxOfOrNull { it.unix }
                ?: epochs.maxOf { it.fallbackAnchorUnix }

        /** Persist the completed walk (see companion [snapshot]). */
        fun snapshotJson(): String = snapshot(epochs)

        private fun captureDistance(capturedUnix: Long, epoch: Epoch): Long = when {
            capturedUnix < epoch.captureMin -> epoch.captureMin - capturedUnix
            capturedUnix > epoch.captureMax -> capturedUnix - epoch.captureMax
            else -> 0
        }

        private fun latestPlausibleProjection(ds: Long, capturedUnix: Long): Double? {
            val maxOffset = (capturedUnix + FUTURE_SLACK_SECONDS) * 10 - ds
            var low = 0
            var high = anchorOffsetsDs.size
            while (low < high) {
                val middle = low + (high - low) / 2
                if (anchorOffsetsDs[middle] <= maxOffset) low = middle + 1 else high = middle
            }
            if (low == 0) return null
            return (ds + anchorOffsetsDs[low - 1]) / 10.0
        }

        companion object {
            private const val EPOCH_RESET_SLACK_DS = 6L * 3600 * 10
            private const val FUTURE_SLACK_SECONDS = 6L * 3600
            private const val ANCHOR_AGREEMENT_SECONDS = 30.0 * 60.0
            private const val ANCHOR_AGREEMENT_FRACTION = 0.02

            /** Order on global clock keys (captured_unix, then insertion id). */
            fun keyCmp(a: Pair<Long, Long>, b: Pair<Long, Long>): Int =
                if (a.first != b.first) a.first.compareTo(b.first) else a.second.compareTo(b.second)

            /**
             * The epoch list is the whole resumable state (anchorOffsetsDs is re-derived
             * in init), so a clock cache is just this array plus the watermark. Kept as
             * plain JSON so a format bump can never crash an upgrade — [restore] returns
             * null on anything unexpected and the caller rebuilds from scratch.
             */
            fun snapshot(epochs: List<Epoch>): String {
                val sb = StringBuilder("[")
                epochs.forEachIndexed { i, e ->
                    if (i > 0) sb.append(',')
                    sb.append("{")
                      .append("\"mn\":").append(e.minDs).append(',')
                      .append("\"mx\":").append(e.maxDs).append(',')
                      .append("\"ca\":").append(e.captureMin).append(',')
                      .append("\"cb\":").append(e.captureMax).append(',')
                      .append("\"fa\":").append(e.fallbackAnchorUnix).append(',')
                      .append("\"an\":[").append(e.anchors.joinToString(",") { "[${it.ds},${it.unix}]" }).append("],")
                      .append("\"ra\":[").append(e.ringAnchors.joinToString(",") { "[${it.ds},${it.unix}]" }).append("],")
                      .append("\"bo\":[").append(e.boots.joinToString(",")).append("]")
                      .append("}")
                }
                return sb.append(']').toString()
            }

            fun restore(text: String): List<Epoch>? {
                return try {
                    val arr = kotlinx.serialization.json.Json.parseToJsonElement(text) as? JsonArray
                        ?: return null
                    arr.map { el ->
                        val o = el as? JsonObject ?: throw IllegalStateException()
                        fun longs(key: String): MutableList<Long> =
                            ((o[key] as? JsonArray) ?: JsonArray(emptyList()))
                                .map { (it as JsonPrimitive).content.toLong() }.toMutableList()
                        fun anchors(key: String): MutableList<Anchor> =
                            ((o[key] as? JsonArray) ?: JsonArray(emptyList())).map {
                                val p = it as JsonArray
                                Anchor((p[0] as JsonPrimitive).content.toLong(), (p[1] as JsonPrimitive).content.toLong())
                            }.toMutableList()
                        Epoch(
                            minDs = (o["mn"] as JsonPrimitive).content.toLong(),
                            maxDs = (o["mx"] as JsonPrimitive).content.toLong(),
                            captureMin = (o["ca"] as JsonPrimitive).content.toLong(),
                            captureMax = (o["cb"] as JsonPrimitive).content.toLong(),
                            fallbackAnchorUnix = (o["fa"] as JsonPrimitive).content.toLong(),
                            anchors = anchors("an"),
                            ringAnchors = anchors("ra"),
                            boots = longs("bo"),
                        )
                    }
                } catch (_: Exception) {
                    null
                }
            }
        }
    }
}
