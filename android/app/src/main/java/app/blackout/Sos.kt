package app.blackout

import java.util.Locale

/**
 * The SOS packet: one SMS (≤160 GSM-7 characters), readable by people and parseable by code.
 *
 *   BLK1 #A7F3 28.61390,77.20900(15m) 14:32Z P4 I2(1C) T1 H:GAS,FIR N:MED,EXT "2F stairs blocked"
 *
 * Code builds it from structured fields; the model only writes [SosFields.note].
 * Pure Kotlin (no Android APIs) so it runs in plain JUnit.
 */
data class SosFields(
    val shortId: String,       // 4 uppercase hex chars, prefix of the report ID
    val lat: Double,
    val lng: Double,
    val accuracyM: Int,
    val timeUtc: String,       // "HH:mm"
    val people: Int,
    val injured: Int,
    val critical: Int,
    val trapped: Int,
    val hazards: List<String>, // subset of Sos.HAZARDS
    val needs: List<String>,   // subset of Sos.NEEDS
    val note: String = "",
)

object Sos {
    const val MAX_LEN = 160
    const val NOTE_MAX = 60
    val HAZARDS = listOf("GAS", "FIR", "FLD", "COL", "ELE", "CHM")
    val NEEDS = listOf("MED", "EXT", "H2O", "SHL", "EVA")

    // GSM-7 basic set minus '"' (used as the note delimiter). Anything else is dropped.
    private val GSM_SAFE = Regex("[^A-Za-z0-9 .,:;!?'()/+\\-@#%&*=<>_]")

    fun sanitizeNote(raw: String): String =
        GSM_SAFE.replace(raw.replace('"', '\'').replace('\n', ' '), "")
            .replace(Regex(" +"), " ").trim().take(NOTE_MAX).trim()

    fun build(f: SosFields): String {
        fun n(v: Int) = v.coerceIn(0, 99)
        val head = buildString {
            append("BLK1 #").append(f.shortId.uppercase().take(4))
            append(String.format(Locale.US, " %.5f,%.5f", f.lat, f.lng))
            append("(").append(f.accuracyM.coerceIn(0, 9999)).append("m)")
            append(" ").append(f.timeUtc).append("Z")
            append(" P").append(n(f.people))
            append(" I").append(n(f.injured)).append("(").append(n(f.critical)).append("C)")
            append(" T").append(n(f.trapped))
            val h = HAZARDS.filter { it in f.hazards }
            if (h.isNotEmpty()) append(" H:").append(h.joinToString(","))
            val nd = NEEDS.filter { it in f.needs }
            if (nd.isNotEmpty()) append(" N:").append(nd.joinToString(","))
        }
        // Never trust the model to count: trim the note until the whole packet fits.
        var note = sanitizeNote(f.note)
        while (note.isNotEmpty() && head.length + note.length + 3 > MAX_LEN) note = note.dropLast(1).trimEnd()
        return if (note.isEmpty()) head else "$head \"$note\""
    }

    private val PACKET = Regex(
        "^BLK1 #([0-9A-F]{4}) (-?\\d+\\.\\d+),(-?\\d+\\.\\d+)\\((\\d+)m\\) (\\d{2}:\\d{2})Z " +
            "P(\\d+) I(\\d+)\\((\\d+)C\\) T(\\d+)(?: H:([A-Z,]+))?(?: N:([A-Z0-9,]+))?(?: \"(.*)\")?$"
    )

    /** Returns null if [packet] isn't a valid BLK1 packet. */
    fun parse(packet: String): SosFields? {
        val g = PACKET.matchEntire(packet.trim())?.groupValues ?: return null
        return SosFields(
            shortId = g[1], lat = g[2].toDouble(), lng = g[3].toDouble(), accuracyM = g[4].toInt(),
            timeUtc = g[5], people = g[6].toInt(), injured = g[7].toInt(), critical = g[8].toInt(),
            trapped = g[9].toInt(),
            hazards = g[10].split(',').filter { it.isNotEmpty() },
            needs = g[11].split(',').filter { it.isNotEmpty() },
            note = g[12],
        )
    }
}
