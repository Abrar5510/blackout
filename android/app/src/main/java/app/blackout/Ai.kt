package app.blackout

import android.content.Context
import android.graphics.Bitmap
import android.os.BatteryManager
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.InferenceMode
import com.google.firebase.ai.InferenceSource
import com.google.firebase.ai.OnDeviceConfig
import com.google.firebase.ai.OnDeviceModelOption
import com.google.firebase.ai.OnDeviceModelStatus
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.content

/** Where a result came from; drives the badge and is stored on the report. */
enum class Source { ON_DEVICE, IN_CLOUD, RULES }

data class AiResult(val text: String?, val source: Source)

/**
 * One model per feature, because an instance's inference mode is fixed for its lifetime.
 *
 * | Feature        | Mode             | Why                                                 |
 * |----------------|------------------|-----------------------------------------------------|
 * | Triage         | ONLY_ON_DEVICE   | must behave the same with zero connectivity         |
 * | SOS note       | ONLY_ON_DEVICE   | runs exactly when there is no network               |
 * | Photo tags     | PREFER_ON_DEVICE | photo stays on the phone; cloud only if no Nano     |
 * | Help chat      | PREFER_IN_CLOUD  | richer answers online, falls back to Nano offline   |
 */
object Ai {
    /** Battery-aware: below the Remote Config threshold use Nano 4 Fast to save power. */
    var powerSaver = false
        private set

    /** True when the phone has no Nano 4 preview and we use its regular (stable) Gemini Nano instead. */
    var stable = false
        private set

    /** Power-saver only applies to Nano 4 (there is no stable Fast variant). */
    val fast get() = powerSaver && !stable

    private val ai by lazy { Firebase.ai(backend = GenerativeBackend.googleAI()) }
    private val models = mutableMapOf<Pair<InferenceMode, OnDeviceModelOption>, GenerativeModel>()

    private fun option() = when {
        stable -> OnDeviceModelOption.STABLE
        powerSaver -> OnDeviceModelOption.PREVIEW_FAST
        else -> OnDeviceModelOption.PREVIEW
    }

    private fun model(mode: InferenceMode): GenerativeModel = models.getOrPut(mode to option()) {
        ai.generativeModel(
            modelName = Config.cloudModel, // required for PREFER_* modes; harmless for ONLY_ON_DEVICE
            onDeviceConfig = OnDeviceConfig(mode = mode, modelOption = option()),
        )
    }

    val triage get() = model(InferenceMode.ONLY_ON_DEVICE)
    val sos get() = model(InferenceMode.ONLY_ON_DEVICE)
    val photo get() = model(InferenceMode.PREFER_ON_DEVICE)
    val chat get() = model(InferenceMode.PREFER_IN_CLOUD)

    fun refreshBattery(ctx: Context) {
        val pct = ctx.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        powerSaver = pct in 1 until Config.batteryFastThreshold
    }

    suspend fun text(model: GenerativeModel, prompt: String): AiResult {
        val r = model.generateContent(prompt)
        return AiResult(r.text, if (r.inferenceSource == InferenceSource.ON_DEVICE) Source.ON_DEVICE else Source.IN_CLOUD)
    }

    suspend fun image(model: GenerativeModel, bitmap: Bitmap, prompt: String): AiResult {
        val r = model.generateContent(content { image(bitmap); text(prompt) })
        return AiResult(r.text, if (r.inferenceSource == InferenceSource.ON_DEVICE) Source.ON_DEVICE else Source.IN_CLOUD)
    }

    /**
     * On-device model status for the readiness screen (null = SDK has no on-device extension).
     * Tries the Nano 4 preview first; phones without it (e.g. Galaxy S24 series) fall back to stable Gemini Nano.
     */
    suspend fun onDeviceStatus(): OnDeviceModelStatus? {
        val s = triage.onDeviceExtension?.checkStatus()
        if (s != OnDeviceModelStatus.UNAVAILABLE || stable) return s
        stable = true
        return triage.onDeviceExtension?.checkStatus()
    }

    fun download() = triage.onDeviceExtension?.download()
}
