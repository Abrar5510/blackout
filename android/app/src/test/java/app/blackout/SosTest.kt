package app.blackout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SosTest {
    private val sample = SosFields(
        shortId = "A7F3", lat = 28.6139, lng = 77.209, accuracyM = 15, timeUtc = "14:32",
        people = 4, injured = 2, critical = 1, trapped = 1,
        hazards = listOf("FIR", "GAS"), needs = listOf("MED", "EXT"), note = "2F stairs blocked, child w/ leg wound",
    )

    @Test fun buildsTheDocumentedFormat() {
        assertEquals(
            "BLK1 #A7F3 28.61390,77.20900(15m) 14:32Z P4 I2(1C) T1 H:GAS,FIR N:MED,EXT \"2F stairs blocked, child w/ leg wound\"",
            Sos.build(sample),
        )
    }

    @Test fun roundTrips() {
        assertEquals(sample.copy(hazards = listOf("GAS", "FIR")), Sos.parse(Sos.build(sample)))
        val empty = sample.copy(hazards = emptyList(), needs = emptyList(), note = "")
        assertEquals(empty, Sos.parse(Sos.build(empty)))
    }

    @Test fun worstCaseFitsOneSms() {
        val worst = SosFields(
            "FFFF", -89.123456, -179.123456, 99999, "23:59", 500, 500, 500, 500,
            Sos.HAZARDS, Sos.NEEDS, "x".repeat(500),
        )
        val p = Sos.build(worst)
        assertTrue("${p.length} > 160: $p", p.length <= Sos.MAX_LEN)
        assertTrue(Sos.parse(p) != null)
    }

    @Test fun stripsNonGsmCharacters() {
        val p = Sos.build(sample.copy(note = "Help “now” 🚨 ±5 \"quoted\"\nnewline"))
        assertEquals("Help now 5 'quoted' newline", Sos.parse(p)!!.note)
        assertTrue(p.all { it.code < 128 })
    }

    @Test fun rejectsGarbage() {
        assertNull(Sos.parse("hello"))
        assertNull(Sos.parse("BLK2 #A7F3 1.0,2.0(1m) 00:00Z P1 I0(0C) T0"))
    }
}
