package md.thomas.openoura.store

import android.content.Context
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import md.thomas.openoura.diag.Diagnostics.log
import java.io.File
import java.util.EnumSet
import java.util.concurrent.TimeUnit

/**
 * The LAN/SMB database option (docs/clients.md: same DB, every client).
 *
 * Android cannot mount a SMB share as a filesystem, and SQLite over a network
 * share is corruption-prone, so the phone never opens the share's file.
 * Instead the share holds the AUTHORITATIVE copy:
 *
 *   pull  — on app start (before the first read) the phone downloads the
 *           share's `oura.db` and works on that local copy;
 *   push  — after a successful ring sync the phone writes a consistent
 *           snapshot with the shared core's `backup_database` (a `VACUUM INTO`,
 *           WAL included — a raw file copy of a live WAL database would not
 *           be) and uploads it, replacing the share's copy atomically.
 *
 * Conflict rule, deliberately simple and stated in the settings UI: the server
 * wins. Losing local ring data is recoverable — the ring still holds its
 * events and the next sync re-reads them — while trampling another client's
 * already-published work is not. A push whose remote fingerprint moved since
 * our pull is refused rather than blindly overwriting.
 *
 * Credentials live in the same Keystore-backed Crypto the ring key uses;
 * nothing secret is ever logged.
 */
object SmbDb {

    const val PREF_ENABLED = "smb.enabled"
    const val PREF_HOST = "smb.host"
    const val PREF_SHARE = "smb.share"
    const val PREF_FILE = "smb.file"          // path inside the share, e.g. "Oura/oura.db"
    const val PREF_USER = "smb.user"
    const val PREF_PASS_ENC = "smb.pass"
    private const val PREF_SERVER_FP = "smb.server-fp"

    data class Config(
        val host: String,
        val share: String,
        val file: String,
        val user: String,
        val password: String,
    )

    sealed interface Outcome {
        data object Disabled : Outcome
        data class Skipped(val why: String) : Outcome
        data class Pulled(
            val bytes: Long,
            val wire: Long = bytes,
            val delta: Boolean = false,
        ) : Outcome
        data class Pushed(val bytes: Long) : Outcome
        data class Conflict(val why: String) : Outcome
        data class Failed(val error: String) : Outcome
    }

    private const val IO_TIMEOUT_S = 30L
    private const val CHUNK = 64 * 1024

    // --- Incremental mirror (protocol twin of crates/oura-cli/src/db_sync.rs).
    //
    // A writer publishes `<file>.sync.json` beside the share's database: one
    // SHA-256 per 64 KiB-aligned block, plus the fingerprint those bytes had
    // when published. A puller keeps the manifest of ITS current copy next to
    // the local db and, when the remote manifest is valid and matches the
    // current remote fp, downloads only the blocks whose hashes differ.
    // Missing/stale/inconsistent manifests always fall back to the full copy:
    // this is purely a transfer optimization, never a correctness dependency.

    internal class SyncManifest(val fp: String, val size: Long, val hashes: List<String>)

    internal fun localManifestFile(db: File) = File(db.parentFile, db.name + ".sync.json")

    /** "size:mtime_epoch_s" of a LOCAL file — same string shape as fpOf(). */
    internal fun localFp(f: File) = "${f.length()}:${f.lastModified() / 1000}"

    /** lowercase hex, explicit: format()/joinToString variants and Byte
     *  sign-extension traps have cost enough compile rounds globally. */
    private val HEX = "0123456789abcdef".toCharArray()

    private fun hexOf(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xff
            sb.append(HEX[v ushr 4]).append(HEX[v and 0xf])
        }
        return sb.toString()
    }

    /** SHA-256, lowercase hex, per 64 KiB-aligned block (fixture-pinned in tests). */
    internal fun blockHashes(f: File): List<String>? = try {
        java.security.MessageDigest.getInstance("SHA-256").let { sha ->
            f.inputStream().use { input ->
                val out = ArrayList<String>()
                val buf = ByteArray(CHUNK)
                while (true) {
                    var got = 0
                    while (got < CHUNK) {
                        val n = input.read(buf, got, CHUNK - got)
                        if (n <= 0) break
                        got += n
                    }
                    if (got == 0) break
                    sha.update(buf, 0, got)
                    out.add(hexOf(sha.digest()))
                    sha.reset()
                    if (got < CHUNK) break
                }
                out
            }
        }
    } catch (_: Exception) {
        null
    }

    internal fun computeManifest(f: File): SyncManifest? {
        if (!f.exists()) return null
        val hashes = blockHashes(f) ?: return null
        return SyncManifest(localFp(f), f.length(), hashes)
    }

    /** Regex-level JSON reading so this needs no serialization dependency. */
    internal fun parseManifest(text: String): SyncManifest? {
        if (!Regex("\"v\"\\s*:\\s*1").containsMatchIn(text)) return null
        if (!Regex("\"algo\"\\s*:\\s*\"sha2-256\"").containsMatchIn(text)) return null
        if (!Regex("\"chunk\"\\s*:\\s*65536").containsMatchIn(text)) return null
        val size = Regex("\"size\"\\s*:\\s*(\\d+)").find(text)?.groupValues?.get(1)?.toLongOrNull()
            ?: return null
        val fp = Regex("\"fp\"\\s*:\\s*\"([^\"]+)\"").find(text)?.groupValues?.get(1) ?: return null
        val body = Regex("\"hashes\"\\s*:\\s*\\[([^\\]]*)\\]").find(text)?.groupValues?.get(1)
            ?: return null
        val hashes = Regex("\"([0-9a-f]{64})\"").findAll(body).map { it.groupValues[1] }.toList()
        val blocks = ((size + CHUNK - 1) / CHUNK).toInt()
        if (hashes.size != blocks) return null
        return SyncManifest(fp, size, hashes)
    }

    internal fun manifestJson(m: SyncManifest): String {
        val sb = StringBuilder("{\"v\":1,\"algo\":\"sha2-256\",\"chunk\":65536,")
        sb.append("\"fp\":\"").append(m.fp).append("\",\"size\":").append(m.size)
        sb.append(",\"hashes\":[")
        sb.append(m.hashes.joinToString(",") { "\"$it\"" })
        sb.append("]}")
        return sb.toString()
    }

    internal fun saveLocalManifest(db: File, m: SyncManifest) = try {
        localManifestFile(db).writeText(manifestJson(m))
    } catch (_: Exception) {
    }

    /** (start,len) ranges of NEW bytes that differ from OLD, merged adjacently. */
    internal fun deltaRanges(old: SyncManifest, new: SyncManifest): List<Pair<Long, Long>> {
        val out = ArrayList<Pair<Long, Long>>()
        for (i in new.hashes.indices) {
            if (i < old.hashes.size && old.hashes[i] == new.hashes[i]) continue
            val start = i.toLong() * CHUNK
            val len = minOf(CHUNK.toLong(), new.size - start)
            if (out.isNotEmpty() && out.last().first + out.last().second == start) {
                out[out.size - 1] = out.last().first to out.last().second + len
            } else {
                out.add(start to len)
            }
        }
        return out
    }

    private fun newClient(): SMBClient = SMBClient(
        SmbConfig.builder()
            .withTimeout(IO_TIMEOUT_S, TimeUnit.SECONDS)
            .withSoTimeout(IO_TIMEOUT_S * 2, TimeUnit.SECONDS)
            .build(),
    )

    private fun openShare(client: SMBClient, cfg: Config): DiskShare =
        client.connect(cfg.host)
            .authenticate(AuthenticationContext(cfg.user, cfg.password.toCharArray(), null))
            .connectShare(cfg.share) as DiskShare

    /**
     * Quick TCP probe (3 s) for the SMB port — the cheap question the sync
     * asks before committing to an SMB conversation. Away from home an SMB
     * connect to an absent LAN peer burns minutes in SYN retries and held a
     * whole ring sync hostage once; a refused/unroutable connect here is
     * immediate. False just means "publish/pull will not be attempted this
     * round" — never an error for the ring sync itself.
     */
    fun reachable(context: Context): Boolean {
        val cfg = config(context) ?: return false
        return try {
            java.net.Socket().use { s ->
                s.connect(java.net.InetSocketAddress(cfg.host, 445), 3_000)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Re-hash the local block-manifest after LOCAL writes (a ring sync
     * inserts rows the manifest never saw). Without this the next pull has
     * no trustworthy diff baseline and silently degrades to the full
     * multi-hundred-MB download — which is what turned one at-home catch-up
     * into a seven-minute stall.
     */
    fun refreshLocalManifest(context: Context) {
        val local = DB.file(context)
        if (!local.exists()) return
        computeManifest(local)?.let { saveLocalManifest(local, it) }
    }

    /** (end-of-file size, last-write epoch seconds) — the share-change fingerprint. */
    private class RemoteInfo(val size: Long, val mtimeEpochS: Long)

    private fun remoteInfo(disk: DiskShare, file: String): RemoteInfo {
        val all = disk.getFileInformation(file)
        return RemoteInfo(
            all.standardInformation.endOfFile,
            all.basicInformation.lastWriteTime.toInstant().epochSecond,
        )
    }

    private fun fpOf(info: RemoteInfo): String = "${info.size}:${info.mtimeEpochS}"

    /** Whole small file (the sync manifest JSON) as text; null if absent. */
    private fun readRemoteText(disk: DiskShare, file: String): String? = try {
        disk.openFile(
            file,
            EnumSet.of(AccessMask.FILE_READ_DATA),
            null,
            SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN,
            null,
        ).use { it.inputStream.readBytes().toString(Charsets.UTF_8) }
    } catch (_: Exception) {
        null
    }

    private fun copyRange(
        from: java.io.RandomAccessFile,
        offset: Long,
        len: Long,
        out: java.io.OutputStream,
    ) {
        from.seek(offset)
        var left = len
        val buf = ByteArray(CHUNK)
        while (left > 0L) {
            val want = minOf(CHUNK.toLong(), left).toInt()
            val n = from.read(buf, 0, want)
            if (n <= 0) throw java.io.IOException("short local read at ${from.filePointer}")
            out.write(buf, 0, n)
            left -= n
        }
    }

    fun enabled(context: Context): Boolean = Prefs.of(context).getBoolean(PREF_ENABLED, false)

    fun configured(context: Context): Boolean = config(context) != null

    /** Null unless enabled and host/share/file are filled in. */
    fun config(context: Context): Config? {
        val p = Prefs.of(context)
        if (!p.getBoolean(PREF_ENABLED, false)) return null
        val host = p.getString(PREF_HOST, "").orEmpty().trim()
        val share = p.getString(PREF_SHARE, "").orEmpty().trim()
        val file = p.getString(PREF_FILE, "").orEmpty().trim()
        if (host.isEmpty() || share.isEmpty() || file.isEmpty()) return null
        val sealedPw = p.getString(PREF_PASS_ENC, "").orEmpty()
        val pass = if (sealedPw.isEmpty()) "" else try {
            String(Crypto.decrypt(sealedPw), Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
        return Config(host, share, file, p.getString(PREF_USER, "").orEmpty(), pass)
    }

    fun saveConfig(
        context: Context,
        enabled: Boolean,
        host: String,
        share: String,
        file: String,
        user: String,
        password: String,
    ) {
        val e = Prefs.of(context).edit()
            .putBoolean(PREF_ENABLED, enabled)
            .putString(PREF_HOST, host.trim())
            .putString(PREF_SHARE, share.trim())
            .putString(PREF_FILE, file.trim())
            .putString(PREF_USER, user.trim())
        e.putString(PREF_PASS_ENC, if (password.isEmpty()) "" else Crypto.encrypt(password.toByteArray(Charsets.UTF_8)))
        // Treat a settings edit as a fresh target: the next start pulls again.
        e.remove(PREF_SERVER_FP)
        e.apply()
    }

    /** Run before any local database read (app start) or a ring sync. IO-thread only. */
    fun pullIfStale(context: Context, onProgress: (String) -> Unit = {}): Outcome = pull(context, onProgress)

    /** Manual pull from the settings screen. */
    fun pullManual(context: Context, onProgress: (String) -> Unit = {}): Outcome = pull(context, onProgress)

    private fun pull(context: Context, onProgress: (String) -> Unit): Outcome {
        val cfg = config(context) ?: return Outcome.Disabled
        var client: SMBClient? = null
        return try {
            client = newClient()
            val disk = openShare(client, cfg)
            val info = remoteInfo(disk, cfg.file)
            val fp = fpOf(info)
            val stored = Prefs.of(context).getString(PREF_SERVER_FP, null)
            val local = DB.file(context)
            if (stored == fp && local.exists()) {
                // Base is current — but other clients may have published JOURNALS
                // (delta files) on top of it since our last pull. Journals are
                // always applied, base current or not.
                applyJournals(disk, cfg, local, context)
                log("smb", "pull: up to date (${info.size / 1024} KiB)")
                return Outcome.Skipped("up to date")
            }
            val tmp = File(context.filesDir, DB.FILE + ".smb-tmp")
            var wire = 0L
            var delta = false
            // Live transfer reporting (the UI shows exactly what the network
            // meter should show — and stays honest while no bytes move).
            val tNet = System.nanoTime()
            var lastEmit = 0L

            // Incremental attempt: the remote manifest must describe the
            // CURRENT remote bytes AND our local manifest must describe our
            // CURRENT local copy. Otherwise: full download, same result.
            val rm = readRemoteText(disk, cfg.file + ".sync.json")
                ?.let { parseManifest(it) }
                ?.takeIf { it.fp == fp && it.size == info.size }
            val lm = localManifestFile(local).takeIf { it.exists() }
                ?.let { runCatching { parseManifest(it.readText()) }.getOrNull() }
                ?.takeIf { it.fp == localFp(local) }
            if (rm != null && lm != null) {
                try {
                    onProgress("updating from the share (changed blocks only)…")
                    val ranges = deltaRanges(lm, rm)
                    disk.openFile(
                        cfg.file,
                        EnumSet.of(AccessMask.FILE_READ_DATA),
                        null,
                        SMB2ShareAccess.ALL,
                        SMB2CreateDisposition.FILE_OPEN,
                        null,
                    ).use { remote ->
                        java.io.RandomAccessFile(local, "r").use { base ->
                            tmp.outputStream().buffered().use { out ->
                                var cursor = 0L
                                for ((start, len) in ranges) {
                                    if (start > cursor) {
                                        // unchanged stretch: reuse our own bytes
                                        copyRange(base, cursor, start - cursor, out)
                                        cursor = start
                                    }
                                    var off = start
                                    val end = start + len
                                    val buf = ByteArray(CHUNK)
                                    while (off < end) {
                                        val n = remote.read(buf, off)
                                        if (n <= 0) throw java.io.IOException("short read at $off")
                                        out.write(buf, 0, n)
                                        off += n
                                        wire += n
                                        netProgress(onProgress, tNet, lastEmit, wire, rm.size, "downloading")
                                        lastEmit = System.nanoTime()
                                    }
                                    cursor = end
                                }
                                if (cursor < rm.size) copyRange(base, cursor, rm.size - cursor, out)
                            }
                        }
                    }
                    if (tmp.length() == rm.size) {
                        delta = true
                    } else {
                        tmp.delete()
                    }
                } catch (e: Exception) {
                    log("smb", "delta attempt failed (${e.javaClass.simpleName}); full pull")
                    tmp.delete()
                }
            }
            if (!delta) {
                onProgress("downloading the full database…")
                tmp.outputStream().use { out ->
                    disk.openFile(
                        cfg.file,
                        EnumSet.of(AccessMask.FILE_READ_DATA),
                        null,
                        SMB2ShareAccess.ALL,
                        SMB2CreateDisposition.FILE_OPEN,
                        null,
                    ).use { remote ->
                        val buf = ByteArray(CHUNK)
                        var pos = 0L
                        while (true) {
                            val n = remote.read(buf, pos)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            pos += n
                            netProgress(onProgress, tNet, lastEmit, pos, info.size, "downloading")
                            lastEmit = System.nanoTime()
                        }
                    }
                }
                wire = info.size
            }
            if (tmp.length() != info.size) {
                tmp.delete()
                return Outcome.Failed("short read: ${tmp.length()} of ${info.size} bytes")
            }
            // Install as the local database. Drop any WAL sidecars first: they
            // belong to the file being replaced, not to the freshly pulled one.
            File(context.filesDir, DB.FILE + "-wal").delete()
            File(context.filesDir, DB.FILE + "-shm").delete()
            local.delete()
            if (!tmp.renameTo(local)) {
                // rename() fails when the target is still held open by a concurrent
                // core call (the UI renders a summary while the user pulls). A stream
                // copy installs over an open target regardless; the old inode keeps
                // serving that reader until it closes.
                tmp.inputStream().use { input ->
                    local.outputStream().use { out -> input.copyTo(out) }
                }
                if (local.length() != info.size) {
                    local.delete()
                    return Outcome.Failed("could not install the downloaded database")
                }
            }
            tmp.delete()
            SummaryCache.clear(context)
            Prefs.of(context).edit().putString(PREF_SERVER_FP, fp).apply()
            // Record what OUR copy now is, so the next pull can diff against it.
            val own = if (delta && rm != null) {
                SyncManifest(localFp(local), rm.size, rm.hashes)
            } else computeManifest(local)
            own?.let { saveLocalManifest(local, it) }
            // Journals carry what other clients published on top of the base;
            // apply them after the base is settled, then re-hash so the next
            // delta pull starts from truth about our actual bytes.
            if (applyJournals(disk, cfg, local, context) > 0) {
                computeManifest(local)?.let { m ->
                    saveLocalManifest(local, SyncManifest(localFp(local), m.size, m.hashes))
                }
            }
            log(
                "smb",
                if (delta) "pull: delta ${wire / 1024} KiB of ${info.size / 1024} KiB file (fp $fp)"
                else "pull: downloaded ${info.size / 1024} KiB (fp $fp)",
            )
            Outcome.Pulled(info.size, wire, delta)
        } catch (e: Exception) {
            log("smb", "pull failed: ${e.javaClass.simpleName}: ${e.message}")
            Outcome.Failed(e.message ?: e.javaClass.simpleName)
        } finally {
            runCatching { client?.close() }
        }
    }

    // Throttled one-line transfer status: bytes moved over the wire, pace,
    // and (when the total is known) how far along we are. Emitted at most
    // every 2 s so the UI is legible and the callback stays cheap.
    private fun netProgress(
        onProgress: (String) -> Unit,
        t0: Long,
        lastEmit: Long,
        done: Long,
        total: Long,
        verb: String,
    ) {
        val now = System.nanoTime()
        if (now - lastEmit < 2_000_000_000L) return
        val secs = ((now - t0) / 1_000_000_000.0).coerceAtLeast(0.2)
        val mbps = done / 1_048_576.0 / secs
        val line = if (total > 0) {
            "%s %d of %d MB (%d%%) · %.1f MB/s".format(
                verb, done / 1_048_576, total / 1_048_576,
                (done * 100 / total).coerceAtMost(100L), mbps,
            )
        } else {
            "%s %d MB · %.1f MB/s".format(verb, done / 1_048_576, mbps)
        }
        onProgress(line)
    }

    // ---- journals: apply deltas other clients published over the base -----
    //
    // Files are named delta-<serial>-<endCursor>.db. Applying one is a local
    // ATTACH + INSERT OR IGNORE (id-preserving, content-unique, cursor-
    // forward-only) in the shared core, so replay is always safe: applying a
    // journal twice, or out of order, or after a base pull that already
    // folded it in, changes nothing new. A failed journal is not fatal — the
    // base pull already succeeded, and journals retry on the next pull.
    private fun applyJournals(disk: DiskShare, cfg: Config, local: File, context: Context): Long {
        var rows = 0L
        try {
            val dir = cfg.file.substringBeforeLast('/', "")
            val listing = disk.list(if (dir.isEmpty()) "*" else dir)
            val prefix = if (dir.isEmpty()) "" else "$dir/"
            for (entry in listing) {
                val nm = entry.fileName
                if (!nm.startsWith("delta-") || !nm.endsWith(".db")) continue
                val tmp = File(context.cacheDir, "delta-apply.db")
                tmp.delete()
                disk.openFile(
                    "$prefix$nm",
                    EnumSet.of(AccessMask.FILE_READ_DATA),
                    null,
                    SMB2ShareAccess.ALL,
                    SMB2CreateDisposition.FILE_OPEN,
                    null,
                ).use { remote ->
                    tmp.outputStream().use { out ->
                        val buf = ByteArray(CHUNK)
                        var pos = 0L
                        while (true) {
                            val n = remote.read(buf, pos)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            pos += n
                        }
                    }
                }
                rows += uniffi.oura_core.applyJournal(
                    local.absolutePath, tmp.absolutePath,
                ).toLong()
                tmp.delete()
            }
        } catch (e: Exception) {
            log("smb", "journal apply failed (will retry next pull): ${e.javaClass.simpleName}: ${e.message}")
        }
        if (rows > 0) log("smb", "journal: applied $rows rows onto the local store")
        return rows
    }

    /** Run after a SUCCESSFUL ring sync: snapshot + upload (server-authoritative flow). */
    fun pushAfterSync(context: Context, onProgress: (String) -> Unit = {}): Outcome {
        val cfg = config(context) ?: return Outcome.Disabled
        val local = DB.file(context)
        if (!local.exists()) return Outcome.Skipped("no local database")

        // Journal-first publish (docs/clients.md): routine syncs add thousands
        // of rows to a ~1 GB base — uploading the base again is both absurd on
        // this network (sustained TX dies at ~100 MB) and unnecessary. A
        // delta-<serial>-<end>.db journal carries exactly what is new, is
        // applied idempotently by every client, and never touches the base,
        // so it needs no conflict guard. If no serial is known yet, fall back
        // to the whole-file path below — it stays as the rebase/fallback.
        val serial = Prefs.of(context).getString(Prefs.RING_SERIAL, null)?.trim()
        val lastPush = Prefs.of(context).getLong(Prefs.DB_LAST_PUSH_UNIX, 0L)
        if (!serial.isNullOrEmpty() && lastPush > 0L) {
            var jclient: SMBClient? = null
            try {
                onProgress("building delta journal…")
                val jrn = File(context.cacheDir, "journal-out.db")
                jrn.delete()
                val info = uniffi.oura_core.createJournal(
                    local.absolutePath, jrn.absolutePath, serial, lastPush.toULong(),
                )
                if (info.rows == 0UL) {
                    log("smb", "push: nothing new since last publish")
                    return Outcome.Skipped("nothing new")
                }
                onProgress("uploading ${info.rows} new rows (${jrn.length() / 1024} KiB)…")
                val nm = "delta-$serial-${info.lastCapture}.db"
                val dir = cfg.file.substringBeforeLast('/', "")
                val prefix = if (dir.isEmpty()) "" else "$dir/"
                jclient = newClient()
                val disk = openShare(jclient, cfg)
                disk.openFile(
                    "$prefix$nm.upload",
                    EnumSet.of(AccessMask.GENERIC_WRITE, AccessMask.DELETE),
                    null,
                    emptySet(),
                    SMB2CreateDisposition.FILE_OVERWRITE_IF,
                    null,
                ).use { remote ->
                    jrn.inputStream().use { ins ->
                        val buf = ByteArray(CHUNK)
                        var pos = 0L
                        while (true) {
                            val n = ins.read(buf)
                            if (n <= 0) break
                            remote.write(buf, pos, 0, n)
                            pos += n
                        }
                    }
                    // NB: rename target must be the full path under the share —
                    // a bare name resolves to the share ROOT, where no client's
                    // applyJournals listing would ever find it.
                    remote.rename("$prefix$nm", true)
                }
                val sent = jrn.length()
                jrn.delete()
                // Everything captured up to now is now on the share; the next
                // journal starts here. DbGate guarantees nothing was inserting
                // while we built and shipped this one.
                Prefs.of(context).edit()
                    .putLong(Prefs.DB_LAST_PUSH_UNIX, System.currentTimeMillis() / 1000)
                    .apply()
                log("smb", "push: journal $nm (${info.rows} rows, ${sent / 1024} KiB)")
                return Outcome.Pushed(sent)
            } catch (e: Exception) {
                log("smb", "journal push failed: ${e.javaClass.simpleName}: ${e.message} — falling back to whole-file")
                // deliberately fall through to the whole-file path
            } finally {
                runCatching { jclient?.close() }
            }
        }

        var client: SMBClient? = null
        return try {
            // A consistent single-file snapshot of the WAL-mode store (shared core).
            onProgress("building a consistent snapshot (local work — no network yet)…")
            val snap = File(context.cacheDir, "oura-push.db")
            snap.delete()
            uniffi.oura_core.backupDatabase(local.absolutePath, snap.absolutePath)

            client = newClient()
            val disk = openShare(client, cfg)
            val exists = try {
                remoteInfo(disk, cfg.file)
            } catch (_: Exception) {
                null
            }
            val stored = Prefs.of(context).getString(PREF_SERVER_FP, null)
            if (exists != null && stored != null && fpOf(exists) != stored) {
                // The share changed since our pull (another client published). The
                // server stays authoritative: re-pull instead of overwriting.
                log("smb", "push: refused, remote fp ${fpOf(exists)} != last-seen $stored")
                return Outcome.Conflict("the share changed since the last pull; pull first")
            }

            // Upload under a temp name, then rename over the target from the open
            // handle (ReplaceIfExists): the desktop never sees a half-written file.
            // The name is UNIQUE per attempt (docs/clients.md): a fixed ".upload"
            // name gets owned by one SMB session and then every later push —
            // here or on the desktop — fails with a sharing violation until that
            // session dies (observed twice: 101 MB of orphaned upload bytes).
            val uploadName = "${cfg.file}.upload-${System.nanoTime().toString(36)}"
            // smbj resolves a rename target from the SHARE ROOT, not from the
            // directory of the open handle: the full path is required, or the
            // finished file lands beside the base instead of on top of it
            // (a root-level oura.db from every phone push was this bug).
            val targetName = cfg.file
            var uploaded = 0L
            snap.inputStream().use { ins ->
                disk.openFile(
                    uploadName,
                    EnumSet.of(AccessMask.GENERIC_WRITE, AccessMask.DELETE),
                    null,
                    emptySet(),
                    SMB2CreateDisposition.FILE_OVERWRITE_IF,
                    null,
                ).use { remote ->
                    val buf = ByteArray(CHUNK)
                    var pos = 0L
                    val tUp = System.nanoTime()
                    var lastUp = 0L
                    val total = snap.length()
                    onProgress("uploading 0 of ${total / 1_048_576} MB…")
                    while (true) {
                        val n = ins.read(buf)
                        if (n <= 0) break
                        remote.write(buf, pos, 0, n)
                        pos += n
                        netProgress(onProgress, tUp, lastUp, pos, total, "uploading")
                        lastUp = System.nanoTime()
                    }
                    uploaded = pos
                    remote.rename(targetName, true)
                }
            }
            // Publish the manifest for the new authoritative bytes (best-effort):
            // the uploaded snapshot IS what the share now holds. A missing
            // manifest only costs the next reader a full pull, never safety.
            val after = remoteInfo(disk, cfg.file)
            val newFp = fpOf(after)
            runCatching {
                computeManifest(snap)?.let { m ->
                    val text = manifestJson(SyncManifest(newFp, m.size, m.hashes))
                        .toByteArray(Charsets.UTF_8)
                    disk.openFile(
                        cfg.file + ".sync.json",
                        EnumSet.of(AccessMask.GENERIC_WRITE),
                        null,
                        emptySet(),
                        SMB2CreateDisposition.FILE_OVERWRITE_IF,
                        null,
                    ).use { r -> r.write(text, 0L, 0, text.size) }
                }
            }
            snap.delete()
            Prefs.of(context).edit().putString(PREF_SERVER_FP, newFp).apply()
            // A whole-file publish carries EVERYTHING — journals resume from now.
            Prefs.of(context).edit()
                .putLong(Prefs.DB_LAST_PUSH_UNIX, System.currentTimeMillis() / 1000)
                .apply()
            log("smb", "push: uploaded ${uploaded / 1024} KiB (fp $newFp)")
            Outcome.Pushed(uploaded)
        } catch (e: Exception) {
            log("smb", "push failed: ${e.javaClass.simpleName}: ${e.message}")
            Outcome.Failed(e.message ?: e.javaClass.simpleName)
        } finally {
            runCatching { client?.close() }
        }
    }
}
