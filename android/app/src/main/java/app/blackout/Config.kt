package app.blackout

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.remoteconfig.remoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings
import org.json.JSONObject

data class Card(
    val id: String,
    val title: String,
    val steps: List<String>,
    val doNot: List<String>,
    val source: String,
)

/**
 * Remote Config with in-app defaults, so everything works on first launch with no network.
 * The default cards come from shared/protocol_cards.json (mounted as assets).
 */
object Config {
    private val rc get() = Firebase.remoteConfig

    fun init(ctx: Context) {
        val cardsJson = ctx.assets.open("protocol_cards.json").bufferedReader().use { it.readText() }
        rc.setConfigSettingsAsync(remoteConfigSettings { minimumFetchIntervalInSeconds = 3600 })
        rc.setDefaultsAsync(
            mapOf(
                "protocol_cards_json" to cardsJson,
                "battery_fast_threshold" to 25L,
                "emergency_number" to "112",
                "cloud_model_name" to "gemini-3.8-flash",
            )
        )
        rc.fetchAndActivate() // no-op offline; cached values survive restarts
    }

    val emergencyNumber: String get() = rc.getString("emergency_number")
    val cloudModel: String get() = rc.getString("cloud_model_name")
    val batteryFastThreshold: Int get() = rc.getLong("battery_fast_threshold").toInt()

    private var cached: Pair<String, Pair<Int, List<Card>>>? = null

    /** (version, cards) parsed from the active protocol_cards_json. */
    fun cards(): Pair<Int, List<Card>> {
        val json = rc.getString("protocol_cards_json")
        cached?.let { if (it.first == json) return it.second }
        val o = JSONObject(json)
        val arr = o.getJSONArray("cards")
        fun strings(c: JSONObject, k: String) = c.getJSONArray(k).let { a -> (0 until a.length()).map(a::getString) }
        val cards = (0 until arr.length()).map { i ->
            val c = arr.getJSONObject(i)
            Card(c.getString("id"), c.getString("title"), strings(c, "steps"), strings(c, "do_not"), c.getString("source"))
        }
        return (o.getInt("version") to cards).also { cached = json to it }
    }

    val disclaimer: String get() = JSONObject(rc.getString("protocol_cards_json")).optString("disclaimer")
}
