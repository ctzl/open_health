package md.thomas.openoura.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The compact event form the model pass runs on (EventStore.Ev.fields). The full
 * JsonElement tree of a real 73-day history (~240 MB of JSON, ~3M rows) OOM'd a
 * phone heap; these pin the compact replacement's semantics — which values survive,
 * as what type, and how non-numeric array slots behave (NaN, never shifted).
 */
class EventCompactTest {

    @Test
    fun scalarsKeepNumericAndStringAccess() {
        val f = EventStore.compactify(
            """{"n":42,"x":-592.5,"s":"inferred","b":true}"""
        )!!
        assertEquals(42L, f["n"] as Long)              // integral literal -> Long
        assertEquals(-592.5, f["x"] as Double, 0.0)    // fractional -> Double
        assertEquals("inferred", f["s"] as String)
        assertNull(f["b"])                              // booleans: no numeric reader
        val ev = EventStore.Ev(0L, 0x47, f, 0L, null)
        assertEquals(42.0, ev.num("n")!!, 0.0)          // num() reads the Long
        assertEquals(42L, ev.long("n"))
        assertNull(ev.long("x"))                        // fractional is not a long
        assertEquals(-592.5, ev.num("x")!!, 0.0)
        assertEquals("inferred", ev.string("s"))
    }

    @Test
    fun numericArraysBecomeDoubleArraysPositionPreserved() {
        val f = EventStore.compactify(
            """{"ibi_ms":[1387,1528.5,"nope",null,1440]}"""
        )!!
        val arr = EventStore.Ev(0L, 0x60, f, 0L, null).doubles("ibi_ms")!!
        assertEquals(5, arr.size)                       // positions never shift
        assertEquals(1387.0, arr[0], 0.0)
        assertEquals(1528.5, arr[1], 0.0)
        assertTrue(arr[2].isNaN() && arr[3].isNaN())    // non-numeric slots: NaN
        assertEquals(1440.0, arr[4], 0.0)
    }

    @Test
    fun mixedAndNestedJsonNeverBreaksTheArrayContract() {
        val f = EventStore.compactify(
            """{"peaks":[{"freq1":90}],"temps_c":[35.65,35.0]}"""
        )!!
        assertNull(f["peaks"] as? DoubleArray)          // arrays of objects are dropped
        assertArrayEquals(doubleArrayOf(35.65, 35.0), f["temps_c"] as DoubleArray, 0.0)
    }

    @Test
    fun unparseableOrNonObjectPayloadsAreNull() {
        assertNull(EventStore.compactify("not json at all"))
        assertNull(EventStore.compactify("""["array","at","root"]"""))
        assertNull(EventStore.compactify("42"))
    }

    /**
     * The fast parser is an optimization only when it cannot change results. Generated
     * valid documents (shapes modeled on real decoded payloads, values synthetic) must
     * map identically through both parsers.
     */
    @Test
    fun fastParserMatchesTheTreeParserOnGeneratedDocuments() {
        val rnd = java.util.Random(12345)
        val shapes = listOf(
            listOf("unix_time", "met"),
            listOf("hr_bpm"),
            listOf("orientation", "motion_seconds", "avg_x", "avg_y", "avg_z"),
            listOf("temps_c"),
            listOf("ibi_ms"),
            listOf("steps", "source", "flag"),
        )
        repeat(800) {
            val keys = shapes[rnd.nextInt(shapes.size)]
            val sb = StringBuilder("{")
            keys.forEachIndexed { n, k ->
                if (n > 0) sb.append(',')
                sb.append('"').append(k).append("\":")
                when (rnd.nextInt(9)) {
                    0 -> sb.append(rnd.nextLong(2_000_000_000))
                    1 -> sb.append(rnd.nextInt(100000) / 1000.0)
                    2 -> sb.append(rnd.nextInt(64) * (1 + rnd.nextInt(3) * 3)).append(if (rnd.nextBoolean()) 'e' else 'E')
                        .append(-rnd.nextInt(4))
                    3 -> { // numeric array with non-numeric slots in it
                        sb.append('[')
                        for (j in 0 until 1 + rnd.nextInt(5)) {
                            if (j > 0) sb.append(',')
                            when (rnd.nextInt(4)) {
                                0 -> sb.append(rnd.nextInt(1000))
                                1 -> sb.append(rnd.nextInt(1000) / 100.0)
                                2 -> sb.append("\"x\"")
                                else -> sb.append("null")
                            }
                        }
                        sb.append(']')
                    }
                    4 -> sb.append("\"a b \\\"c\\\" \\u0041 \\t\"")
                    5 -> sb.append(if (rnd.nextBoolean()) "true" else "false")
                    6 -> sb.append("null")
                    7 -> sb.append("{}")
                    else -> sb.append("""{"o":[1,{"p":2}],"s":"t"}""")
                }
            }
            sb.append('}')
            val doc = sb.toString()
            assertSameMap(EventStore.compactifyTree(doc), EventStore.fastFields(doc), doc)
        }
    }

    private fun assertSameMap(a: Map<String, Any?>?, b: Map<String, Any?>?, doc: String) {
        if (a == null || b == null) {
            org.junit.Assert.assertEquals("both must accept generated docs ($doc)", a == null, b == null)
            return
        }
        org.junit.Assert.assertEquals("keys differ for $doc", a.keys.toSet(), b.keys.toSet())
        for (k in a.keys) {
            val (x, y) = a[k] to b[k]
            when {
                x is DoubleArray && y is DoubleArray -> assertArrayEquals("$k of $doc", x, y, 0.0)
                else -> assertEquals("$k of $doc", x, y)
            }
        }
    }
}
