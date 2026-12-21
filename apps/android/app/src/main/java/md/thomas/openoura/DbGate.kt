package md.thomas.openoura

import kotlinx.coroutines.sync.Mutex

/**
 * App-wide mutual exclusion over database-file activity.
 *
 * Motivation (2026-12-21 crash, SIGBUS in libsqlite walFindFrame): the model
 * pass keeps read cursors open over the store for minutes while the SMB push
 * runs its VACUUM INTO snapshot and the sync drain inserts — concurrent
 * WAL mutation under the framework SQLite's WAL mapping kills the process
 * outright. The models write no db rows themselves; sync writes and push
 * snapshots are pure writers. None of those may run concurrently, and one
 * shared mutex is the smallest enforceable contract: acquire it around the
 * FFI sync() call, around SmbDb push/pull, and around ModelPipeline.run.
 */
object DbGate {
    val lock = Mutex()
}
