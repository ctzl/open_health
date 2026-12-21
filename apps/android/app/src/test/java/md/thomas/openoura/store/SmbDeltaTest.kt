package md.thomas.openoura.store

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The incremental-mirror protocol shared with the desktop
 * (crates/oura-cli/src/db_sync.rs). The ZERO_BLOCK_SHA256 fixture is asserted
 * by the Rust tests too — it pins block size, hash algo and hex encoding
 * across the two implementations.
 */
class SmbDeltaTest {

    private fun tmp(name: String): File =
        File(System.getProperty("java.io.tmpdir"), "oura-smbdelta-$name-${System.nanoTime()}")
            .apply { mkdirs() }

    @Test
    fun blockHashes_matchTheSharedFixture() {
        val d = tmp("hash")
        val f = File(d, "z.bin")
        f.writeBytes(ByteArray(SMB_CHUNK))
        val hashes = SmbDb.blockHashes(f)!!
        assertEquals("one block per 64 KiB", 1, hashes.size)
        assertEquals(ZERO_BLOCK_SHA256, hashes[0])

        // partial tail block must be hashed and counted
        val g = File(d, "partial.bin")
        g.writeBytes(ByteArray(SMB_CHUNK + 5))
        assertEquals(2, SmbDb.blockHashes(g)!!.size)
        d.deleteRecursively()
    }

    @Test
    fun manifestRoundTripsAndRejectsInconsistency() {
        val d = tmp("manifest")
        val f = File(d, "m.bin")
        f.writeBytes(ByteArray(SMB_CHUNK * 2 + 1))
        val m = SmbDb.computeManifest(f)!!
        assertEquals(3, m.hashes.size)
        assertEquals(f.length(), m.size)
        assertEquals(SmbDb.localFp(f), m.fp)

        val back = SmbDb.parseManifest(SmbDb.manifestJson(m))!!
        assertEquals(m.hashes, back.hashes)
        assertEquals(m.size, back.size)
        assertEquals(m.fp, back.fp)

        // truncated hash list → rejected, forcing a full copy later
        val cut = SmbDb.manifestJson(m).replaceFirst(Regex(",\"[0-9a-f]{64}\""), "")
        assertNull(SmbDb.parseManifest(cut))
        // wrong version / chunk / algo → rejected
        assertNull(SmbDb.parseManifest(SmbDb.manifestJson(m).replace("\"v\":1", "\"v\":2")))
        assertNull(SmbDb.parseManifest(SmbDb.manifestJson(m).replace("65536", "32768")))
        d.deleteRecursively()
    }

    @Test
    fun deltaRanges_coverChangedAndGrownBlocksOnly() {
        fun manifest(hashes: List<String>, size: Long) = SmbDb.SyncManifest("1:1", size, hashes)
        val a = "a".repeat(64); val b = "b".repeat(64); val c = "c".repeat(64)
        val old = manifest(listOf(a, b, c), 3L * SMB_CHUNK)
        val grown = manifest(listOf(a, b, c, a), 4L * SMB_CHUNK)
        assertEquals(listOf(3L * SMB_CHUNK to SMB_CHUNK.toLong()), SmbDb.deltaRanges(old, grown))

        val middle = manifest(listOf(a, c, c), 3L * SMB_CHUNK)
        assertEquals(listOf(SMB_CHUNK.toLong() to SMB_CHUNK.toLong()), SmbDb.deltaRanges(old, middle))

        // adjacent changes merge into one range; shrink needs no special case
        val merged = manifest(listOf(b, c, c), 3L * SMB_CHUNK) // blocks 0 AND 1 differ
        assertEquals(listOf(0L to 2L * SMB_CHUNK), SmbDb.deltaRanges(old, merged))
        val smaller = manifest(listOf(a), 1L * SMB_CHUNK)
        assertEquals(emptyList<Pair<Long, Long>>(), SmbDb.deltaRanges(old, smaller))
    }

    @Test
    fun localManifestFileSitsBesideTheDatabase() {
        val db = File("x", "oura.db")
        assertEquals(
            File("x", "oura.db.sync.json").path,
            SmbDb.localManifestFile(db).path,
        )
    }

    companion object {
        private const val SMB_CHUNK = 64 * 1024
        // sha256 of 65536 zero bytes — identical constant in the Rust tests.
        private const val ZERO_BLOCK_SHA256 =
            "de2f256064a0af797747c2b97505dc0b9f3df0de4f489eac731c23ae9ca9cc31"
    }
}
