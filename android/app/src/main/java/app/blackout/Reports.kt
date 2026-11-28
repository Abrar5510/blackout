package app.blackout

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.firestore
import org.json.JSONArray
import org.json.JSONObject

data class MyReport(val id: String, val sos: String, val status: String)

/**
 * Reports live in Firestore. Writes made offline are queued on the device by Firestore's
 * built-in cache and sync on their own when the network returns.
 *
 * Survivor and relayer never write `status`: missing status means "received", and only
 * coordinators set assigned/resolved. The phone shows "queued" while the write is pending.
 */
object Reports {
    private val db get() = Firebase.firestore
    val uid: String? get() = Firebase.auth.currentUser?.uid

    fun fields(f: SosFields, packet: String) = mapOf(
        "location" to mapOf("lat" to f.lat, "lng" to f.lng, "accuracyM" to f.accuracyM),
        "people" to f.people, "injured" to f.injured, "critical" to f.critical, "trapped" to f.trapped,
        "hazards" to f.hazards, "needs" to f.needs, "note" to f.note, "sos" to packet,
        "createdAt" to System.currentTimeMillis(),
        "syncedAt" to FieldValue.serverTimestamp(),
    )

    /**
     * Fire-and-forget: completes immediately in the local cache, syncs later.
     * Returns false if the phone has never signed in (needs network once), so the UI can say so.
     */
    fun save(reportId: String, f: SosFields, packet: String, triageSummary: String, photoTags: List<String>, sources: Map<String, String>): Boolean {
        val owner = uid ?: return false
        db.collection("reports").document(reportId).set(
            fields(f, packet) + mapOf(
                "ownerUid" to owner, "channel" to "app", "triageSummary" to triageSummary,
                "photoTags" to photoTags, "inferenceSources" to sources,
            ),
            SetOptions.merge(), // merge: if a neighbour relayed it first, this becomes an allowed update
        )
        return true
    }

    fun listenMine(onChange: (List<MyReport>) -> Unit): ListenerRegistration? {
        val owner = uid ?: return null
        return db.collection("reports").whereEqualTo("ownerUid", owner)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snap, _ ->
                onChange(snap?.documents.orEmpty().sortedByDescending { it.getLong("createdAt") ?: 0 }.map { d ->
                    MyReport(
                        d.id, d.getString("sos").orEmpty(),
                        if (d.metadata.hasPendingWrites()) "queued" else d.getString("status") ?: "received",
                    )
                })
            }
    }

    // ---- QR relay: the QR carries the packet plus the IDs; the relayer rebuilds fields with Sos.parse ----

    fun qrPayload(reportId: String, packet: String, triageSummary: String, photoTags: List<String>): String =
        JSONObject().put("v", 1).put("id", reportId).put("o", uid).put("sos", packet)
            .put("t", triageSummary).put("tags", JSONArray(photoTags)).toString()

    /** Returns the relayed report ID, or null if the QR isn't a Blackout SOS. */
    fun relay(qrText: String): String? {
        val me = uid ?: return null
        val o = runCatching { JSONObject(qrText) }.getOrNull() ?: return null
        val id = o.optString("id").ifEmpty { return null }
        val packet = o.optString("sos")
        val f = Sos.parse(packet) ?: return null
        val tags = o.optJSONArray("tags")?.let { a -> (0 until a.length()).map(a::getString) }.orEmpty()
        // Same document ID as the survivor's own write, so relaying twice or syncing later never duplicates.
        db.collection("reports").document(id).set(
            fields(f, packet) + mapOf(
                "ownerUid" to o.optString("o"), "relayedBy" to me, "channel" to "qr",
                "triageSummary" to o.optString("t"), "photoTags" to tags,
            ),
            SetOptions.merge(),
        )
        return id
    }
}
