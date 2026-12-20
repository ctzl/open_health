package md.thomas.openoura.store

import android.content.Context
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SMBClientConfig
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
 *           be) and uploads it.
 *
 * Conflict rule, deliberately simple and stated in the settings UI: the server
 * copy wins. If the share's file changed since the last pull (another client
 * wrote it), the phone does not push — it pulls the newer copy and the ring
 * re-syncs from the store's cursor. Two devices syncing the SAME ring in
 * parallel therefore converge to whoever pushed last plus a re-sync, never to
 * a merge.
 */
object SmbDb {

    // Connection settings. The password is stored encrypted with the same
    // Keystore-backed Crypto the ring key uses; nothing secret is ever logged.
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

    sealed class Outcome {
        data object Disabled : Outcome
        data class Skipped(val why: String) : Outcome
        data class Pulled(val bytes: Long) : Outcome
        data class Pushed(val bytes: Long) : Outcome
        data class Failed(val error: String) : Outcome
    }

    fun configured(context: Context): Boolean = config(context) != null

    fun config(context: Context): Config? {
        val p = Prefs.of(context)
        if (!p.getBoolean(PREF_ENABLED, false)) return null
        val host = p.getString(PREF_HOST, "")?.trim().orEmpty()
        val share = p.getString(PREF_SHARE, "")?.trim().orEmpty()
        val file = p.getString(PREF_FILE, "")?.trim().orEmpty()
        if (host.isEmpty() || share.isEmpty() || file.isEmpty()) return null
        val enc = p.getString(PREF_PASS_ENC, "").orEmpty()
        val pass = if (enc.isEmpty()) "" else try {
            String(Crypto.decrypt(enc), Charsets.UTF_8)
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

    /** Run before any local database read (app start) or a ring sync. IO-safe. */
    fun pullIfStale(context: Context): Outcome = pull(context, force = false)

    // ---------------------------------------------------------------------------------

    private fun fpOf(size: Long, modifiedMs: Long): String = "$size:${modifiedMs / 1000L}"

    private fun pull(context: Context, force: Boolean): Outcome {
        val cfg = config(context) ?: return Outcome.Disabled
        if (!force && !SmbSession.beginPull()) return Outcome.Skipped("a pull already ran in this process")
        var client: SMBClient? = null
        return try {
            client = SMBClient(SMBClientConfig().apply { timeout = TimeUnit.SECONDS.toMillis(30) })
            val connection = client.connect(cfg.host)
            val session = connection.authenticate(AuthenticationContext(cfg.user, cfg.password.toCharArray(), null))
            val disk = session.connectShare(cfg.share) as DiskShare
            val info = disk.getFileInformation(cfg.file)
            val fp = fpOf(info.standardInformation.endOfFile, info.standardInformation.lastWriteTime.dateTime)
            val stored = Prefs.of(context).getString(PREF_SERVER_FP, null)
            val local = DB.file(context)
            if (stored == fp && local.exists()) {
                log("smb", "pull: up to date (${info.standardInformation.endOfFile / 1024} KiB)")
                return Outcome.Skipped("up to date")
            }
            val tmp = File(context.filesDir, DB.FILE + ".smb-tmp")
            disk.openFile(cfg.file, EnumSet.of(AccessMask.READ_DATA), null,
                SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OPEN, null)
                .use { remote -> remote.copyTo(tmp.outputStream()) }
            // Replace the local store wholesale; WAL sidecars must go with the old copy.
            for (suffix in listOf("-wal", "-shm", "-journal")) {
                File(context.filesDir, DB.FILE + suffix).takeIf { it.exists() }?.delete()
            }
            java.nio.file.Files.move(tmp.toPath(), local.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            Prefs.of(context).edit().putString(PREF_SERVER_FP, fp).apply()
            SummaryCache.clear(context) // the next render must read the new store
            log("smb", "pull: downloaded ${tmp.length() / 1024} KiB (fp $fp)")
            Outcome.Pulled(info.standardInformation.endOfFile)
        } catch (e: Exception) {
            log("smb", "pull failed: ${e.javaClass.simpleName}: ${e.message}")
            Outcome.Failed(e.message ?: e.javaClass.simpleName)
        } finally {
            runCatching { client?.close() }
        }
    }

    /** After a successful ring sync: snapshot with the shared core, upload atomically. */
    fun pushAfterSync(context: Context): Outcome {
        val cfg = config(context) ?: return Outcome.Disabled
        var client: SMBClient? = null
        return try {
            val local = DB.file(context)
            if (!local.exists()) return Outcome.Skipped("no local database yet")
            // Build the consistent snapshot first — VACUUM INTO, so WAL state is
            // folded in and the file the desktop opens is never half-written.
            val snap = File(context.cacheDir, "smb-push.db")
            if (snap.exists()) snap.delete()
            uniffi.oura_core.backupDatabase(local.absolutePath, snap.absolutePath)
            client = SMBClient(SMBClientConfig().apply { timeout = TimeUnit.SECONDS.toMillis(30) })
            val connection = client.connect(cfg.host)
            val session = connection.authenticate(AuthenticationContext(cfg.user, cfg.password.toCharArray(), null))
            val disk = session.connectShare(cfg.share) as DiskShare
            val info = disk.getFileInformation(cfg.file).all()
            val nowFp = fpOf(info.standardInformation.endOfFile, info.standardInformation.lastWriteTime.dateTime)
            val stored = Prefs.of(context).getString(PREF_SERVER_FP, null)
            if (stored != null && stored != nowFp) {
                // The server moved since our pull: another client owns the newer
                // data. Keep it; the next launch pulls and re-syncs. (docs/clients.md)
                log("smb", "push skipped: share changed since last pull")
                return Outcome.Skipped("share changed since last pull — pull first")
            }
            val uploadName = cfg.file + ".upload"
            disk.openFile(uploadName,
                EnumSet.of(AccessMask.GENERIC_WRITE, AccessMask.DELETE), null,
                SMB2ShareAccess.NONE, SMB2CreateDisposition.FILE_OVERWRITE_IF, null).use { remote ->
                snap.inputStream().use { it.copyTo(remote) }
            }
            // Replace the authoritative file only once the upload fully landed.
            runCatching { disk.deleteFile(cfg.file) } // best-effort; rename replaces anyway
            disk.rename(uploadName, cfg.file)
            val after = disk.getFileInformation(cfg.file)
            val newFp = fpOf(after.standardInformation.endOfFile, after.standardInformation.lastWriteTime.dateTime)
            Prefs.of(context).edit().putString(PREF_SERVER_FP, newFp).apply()
            snap.delete()
            log("smb", "push: uploaded ${after.standardInformation.endOfFile / 1024} KiB (fp $newFp)")
            Outcome.Pushed(after.standardInformation.endOfFile)
        } catch (e: Exception) {
            log("smb", "push failed: ${e.javaClass.simpleName}: ${e.message}")
            Outcome.Failed(e.message ?: e.javaClass.simpleName)
        } finally {
            runCatching { client?.close() }
        }
    }

    /** Manual pull from the settings screen (force, to recover after conflicts). */
    fun pullManual(context: Context): Outcome = pull(context, force = true)
}

/** Process-lifetime guard: launch-time pulls happen once per app process. */
private object SmbSession {
    private var pulled = false
    @Synchronized
    fun beginPull(): Boolean {
        if (pulled) return false
        pulled = true
        return true
    }
}
