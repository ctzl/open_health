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
    fun pullIfStale(context: Context): Outcome = pull(context)

    /** Manual pull from the settings screen. */
    fun pullManual(context: Context): Outcome = pull(context)

    private fun pull(context: Context): Outcome {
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
                log("smb", "pull: up to date (${info.size / 1024} KiB)")
                return Outcome.Skipped("up to date")
            }
            val tmp = File(context.filesDir, DB.FILE + ".smb-tmp")
            var wire = 0L
            var delta = false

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

    /** Run after a SUCCESSFUL ring sync: snapshot + upload (server-authoritative flow). */
    fun pushAfterSync(context: Context): Outcome {
        val cfg = config(context) ?: return Outcome.Disabled
        val local = DB.file(context)
        if (!local.exists()) return Outcome.Skipped("no local database")
        var client: SMBClient? = null
        return try {
            // A consistent single-file snapshot of the WAL-mode store (shared core).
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
            val uploadName = cfg.file + ".upload"
            val targetName = cfg.file.substringAfterLast('/')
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
                    while (true) {
                        val n = ins.read(buf)
                        if (n <= 0) break
                        remote.write(buf, pos, 0, n)
                        pos += n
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
