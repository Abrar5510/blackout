package app.blackout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DecisionTreeTest {
    /** Answers every question with [pick] until done; returns the final step. */
    private fun run(pick: (String) -> String): Pair<TriageStep, Int> {
        val answers = mutableListOf<Answer>()
        while (true) {
            val s = DecisionTree.next(answers)
            if (s.done) return s to answers.size
            assertTrue(s.options.isNotEmpty())
            answers += Answer(s.question, pick(s.question))
            assertTrue("never dead-ends", answers.size < 20)
        }
    }

    @Test fun startsByAskingAboutInjuries() {
        val s = DecisionTree.next(emptyList())
        assertEquals(DecisionTree.INJURED_Q, s.question)
        assertFalse(s.done)
    }

    @Test fun notBreathingStopsImmediatelyWithCpr() {
        val (s, _) = run { q -> if (q == DecisionTree.INJURED_Q || "breathing" in q) "Yes" else "No" }
        assertEquals("critical", s.urgency)
        assertEquals(listOf("not_breathing"), s.cardIds)
    }

    @Test fun uninjuredSkipsInjuryQuestions() {
        val (s, asked) = run { q -> if ("gas" in q) "Yes" else "No" }
        assertEquals(listOf("gas_leak"), s.cardIds)
        assertEquals("urgent", s.urgency)
        assertEquals(4, asked) // injured?, trapped?, gas?, fire?
    }

    @Test fun notSureCountsAsYes() {
        val (s, _) = run { q -> if ("bleeding" in q) "Not sure" else if (q == DecisionTree.INJURED_Q) "Yes" else "No" }
        assertEquals(listOf("bleeding_severe"), s.cardIds)
        assertEquals("critical", s.urgency)
    }

    @Test fun allNoIsStable() {
        val (s, _) = run { "No" }
        assertEquals("stable", s.urgency)
        assertTrue(s.cardIds.isEmpty())
    }
}
