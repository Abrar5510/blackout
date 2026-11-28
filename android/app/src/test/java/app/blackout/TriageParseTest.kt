package app.blackout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The on-device model's JSON is untrusted: anything off-spec must return null so the decision tree takes over. */
class TriageParseTest {
    private val known = setOf("bleeding_severe", "gas_leak")

    @Test fun acceptsJsonWrappedInProseAndDropsUnknownCards() {
        val s = Triage.parse(
            "Sure! ```json\n{\"next_question\":\"Is there heavy bleeding?\",\"options\":[\"Yes\",\"No\",\"\"]," +
                "\"urgency\":\"URGENT\",\"protocol_card_ids\":[\"gas_leak\",\"made_up\",\"gas_leak\"],\"done\":false}\n```",
            known, answerCount = 1,
        )!!
        assertEquals("Is there heavy bleeding?", s.question)
        assertEquals(listOf("Yes", "No"), s.options)
        assertEquals("urgent", s.urgency)
        assertEquals(listOf("gas_leak"), s.cardIds)
    }

    @Test fun rejectsUnknownUrgency() =
        assertNull(Triage.parse("""{"next_question":"Q?","options":["Yes","No"],"urgency":"meh","done":false}""", known, 0))

    @Test fun rejectsQuestionWithoutOptions() =
        assertNull(Triage.parse("""{"next_question":"Q?","options":["Yes"],"urgency":"stable","done":false}""", known, 0))

    @Test fun rejectsGarbage() {
        assertNull(Triage.parse("I can't help with that.", known, 0))
        assertNull(Triage.parse(null, known, 0))
    }

    @Test fun forcesDoneAfterMaxQuestions() {
        val s = Triage.parse(
            """{"next_question":"Another?","options":["Yes","No"],"urgency":"critical","protocol_card_ids":["bleeding_severe"],"done":false}""",
            known, Triage.MAX_QUESTIONS,
        )!!
        assertTrue(s.done)
        assertEquals("", s.question)
        assertEquals(listOf("bleeding_severe"), s.cardIds)
    }
}
