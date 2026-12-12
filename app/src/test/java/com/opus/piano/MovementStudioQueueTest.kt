package com.opus.piano

import com.opus.piano.data.QueuedMovement
import com.opus.piano.data.movementQueueId
import com.opus.piano.practice.PracticeEngine
import com.opus.piano.practice.PracticeState
import com.opus.piano.practice.visibleQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Curated Movements queued from a Work detail behave like any other Studio part. */
class MovementStudioQueueTest {
    private fun engine() = PracticeEngine(PracticeState(ready = true)).apply { begin(0, 1_000, "token", false) }

    @Test fun queuedMovementCarriesCanonicalWorkAndMovementAndIsIdempotent() {
        val engine = engine()
        engine.queueMovement(1_000, "bach-bwv-988", "Goldberg Variations", "bach-bwv-988-m1", "Aria", "Johann Sebastian Bach")
        val part = engine.state.parts.single { it.catalogWorkId == "bach-bwv-988" }
        assertEquals("Aria", part.title)
        assertEquals("Goldberg Variations · Johann Sebastian Bach", part.composer)
        assertNull(part.pieceId)
        assertEquals(mapOf(1 to QueuedMovement("bach-bwv-988", "bach-bwv-988-m1")), engine.state.movements)
        assertEquals(1, engine.state.active)

        engine.queueMovement(2_000, "bach-bwv-988", "Goldberg Variations", "bach-bwv-988-m1", "Aria", "Johann Sebastian Bach")
        assertEquals(2, engine.state.parts.size)
        assertEquals(1, engine.state.active)
        assertEquals(1, engine.state.movements.size)
    }

    @Test fun removingAQueuedMovementKeepsLedgerIndexesAndUndoRestoresIt() {
        val engine = engine()
        engine.queueMovement(1_000, "chopin-etudes-op-10", "Études, Op. 10", "chopin-etudes-op-10-m1", "No. 1", "Frédéric Chopin")
        engine.queueMovement(2_000, "chopin-etudes-op-10", "Études, Op. 10", "chopin-etudes-op-10-m2", "No. 2", "Frédéric Chopin")
        val second = engine.state.parts.lastIndex
        engine.queueRemove(2_000, second)
        assertTrue(second !in engine.state.visibleQueue())
        assertEquals(0, engine.state.active)
        // Removing an unpractised Movement keeps its part at zero and does not renumber ledgers.
        assertEquals(0L, engine.state.parts[second].durationMillis)

        engine.undoQueue(2_000)
        assertTrue(second in engine.state.visibleQueue())
        assertEquals(second, engine.state.active)
        engine.advance(3_000)
        assertEquals(1_000L, engine.state.parts[second].durationMillis)
    }

    @Test fun removingThenReaddingTheSameMovementReusesItsPartAndLedgerId() {
        val engine = engine()
        engine.queueMovement(1_000, "bach-bwv-988", "Goldberg Variations", "bach-bwv-988-m1", "Aria", "Johann Sebastian Bach")
        val index = engine.state.active
        val key = movementQueueId("bach-bwv-988", "bach-bwv-988-m1")
        assertTrue(key < 0)
        engine.queueRemove(1_000, index)
        assertTrue(index !in engine.state.visibleQueue())
        assertTrue(key in engine.state.removed)

        engine.queueMovement(2_000, "bach-bwv-988", "Goldberg Variations", "bach-bwv-988-m1", "Aria", "Johann Sebastian Bach")
        assertEquals(2, engine.state.parts.size)
        assertEquals(index, engine.state.active)
        assertTrue(index in engine.state.visibleQueue())
        assertTrue(key !in engine.state.removed)
    }

    @Test fun movementQueueIdsAreStableAndDistinctAcrossWorksAndMovements() {
        val aria = movementQueueId("bach-bwv-988", "bach-bwv-988-m1")
        assertEquals(aria, movementQueueId("bach-bwv-988", "bach-bwv-988-m1"))
        assertTrue(aria < 0)
        assertTrue(aria != movementQueueId("bach-bwv-988", "bach-bwv-988-m2"))
        assertTrue(aria != movementQueueId("chopin-preludes-op-28", "bach-bwv-988-m1"))
    }

    @Test fun selectingAQueuedMovementUsesItsPartWithoutAPieceRow() {
        val engine = engine()
        engine.queueMovement(1_000, "bach-bwv-988", "Goldberg Variations", "bach-bwv-988-m1", "Aria", "Johann Sebastian Bach")
        engine.queueSelectIndex(2_000, 0)
        assertEquals(0, engine.state.active)
        engine.queueSelectIndex(3_000, 1)
        assertEquals(1, engine.state.active)
        engine.advance(4_000)
        assertEquals(2_000L, engine.state.parts[1].durationMillis)
    }
}
