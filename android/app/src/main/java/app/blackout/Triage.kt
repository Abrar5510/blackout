package app.blackout

import org.json.JSONObject

data class Answer(val question: String, val answer: String)

/** One triage turn. Same shape whether it came from the model or from [DecisionTree]. */
data class TriageStep(
    val question: String,
    val options: List<String>,
    val urgency: String,          // critical | urgent | stable
    val cardIds: List<String>,
    val done: Boolean,
)

val URGENCIES = listOf("stable", "urgent", "critical")

/**
 * Fixed safety net: takes over whenever the on-device model is missing or returns bad JSON,
 * so triage never dead-ends. Pure Kotlin, unit-tested.
 */
object DecisionTree {
    private data class Q(val text: String, val card: String, val urgency: String, val injuryOnly: Boolean, val stopIfYes: Boolean = false)

    const val INJURED_Q = "Is anyone injured?"
    private val OPTIONS = listOf("Yes", "No", "Not sure")
    private val QUESTIONS = listOf(
        Q("Is anyone not breathing normally?", "not_breathing", "critical", injuryOnly = true, stopIfYes = true),
        Q("Is there heavy bleeding?", "bleeding_severe", "critical", injuryOnly = true),
        Q("Is anyone trapped under debris?", "trapped_crush", "critical", injuryOnly = false),
        Q("Do you smell gas?", "gas_leak", "urgent", injuryOnly = false),
        Q("Is there fire or smoke?", "smoke_fire", "urgent", injuryOnly = false),
        Q("Are there burns?", "burns", "urgent", injuryOnly = true),
        Q("Could a bone be broken?", "fracture", "urgent", injuryOnly = true),
        Q("Is anyone pale, cold, clammy or confused?", "shock", "urgent", injuryOnly = true),
    )

    // "Not sure" counts as yes: show the card rather than miss it.
    private fun yes(a: String) = !a.equals("No", ignoreCase = true)

    fun next(answers: List<Answer>): TriageStep {
        val byQ = answers.associate { it.question to it.answer }
        val injured = byQ[INJURED_Q]
        val hits = QUESTIONS.filter { q -> byQ[q.text]?.let(::yes) == true }
        val urgency = hits.maxOfOrNull { URGENCIES.indexOf(it.urgency) }?.let { URGENCIES[it] }
            ?: if (injured != null && yes(injured)) "urgent" else "stable"
        val cards = hits.map { it.card }
        fun done() = TriageStep("", emptyList(), urgency, cards, done = true)

        if (injured == null) return TriageStep(INJURED_Q, OPTIONS, urgency, cards, done = false)
        if (hits.any { it.stopIfYes }) return done()
        val nextQ = QUESTIONS.firstOrNull { q -> q.text !in byQ && (!q.injuryOnly || yes(injured)) } ?: return done()
        return TriageStep(nextQ.text, OPTIONS, urgency, cards, done = false)
    }
}

object Triage {
    const val MAX_QUESTIONS = 8

    fun prompt(answers: List<Answer>, cards: List<Card>): String = """
You are an emergency triage assistant on a phone with no internet. Ask ONE short yes/no question at a time
to find out what first-aid help is needed. Ask about life threats first: breathing, heavy bleeding,
being trapped, gas, fire. Ask at most 6 questions in total, then finish.
You must NOT write medical instructions. Only choose card IDs from this list:
${cards.joinToString("\n") { "- ${it.id}: ${it.title}" }}

Answers so far:
${if (answers.isEmpty()) "(none)" else answers.joinToString("\n") { "Q: ${it.question} A: ${it.answer}" }}

Reply with JSON only, no other text:
{"next_question": "...", "options": ["Yes","No","Not sure"], "urgency": "critical|urgent|stable", "protocol_card_ids": ["..."], "done": false}
When finished, set "done": true and "next_question": "".
""".trimIndent()

    /** Validates model output in code. Returns null if it can't be trusted; caller then uses [DecisionTree]. */
    fun parse(text: String?, knownCardIds: Set<String>, answerCount: Int): TriageStep? = try {
        val raw = text.orEmpty()
        val o = JSONObject(raw.substring(raw.indexOf('{'), raw.lastIndexOf('}') + 1))
        val urgency = o.getString("urgency").lowercase()
        val cards = o.optJSONArray("protocol_card_ids")?.let { a -> (0 until a.length()).map { a.getString(it) } }
            .orEmpty().filter { it in knownCardIds }.distinct()
        val options = o.optJSONArray("options")?.let { a -> (0 until a.length()).map { a.getString(it) } }
            .orEmpty().filter { it.isNotBlank() }.take(4)
        val question = o.optString("next_question").trim()
        val done = o.optBoolean("done") || answerCount >= MAX_QUESTIONS
        when {
            urgency !in URGENCIES -> null
            !done && (question.isEmpty() || options.size < 2) -> null
            else -> TriageStep(if (done) "" else question, if (done) emptyList() else options, urgency, cards, done)
        }
    } catch (e: Exception) {
        null
    }
}
