package com.opus.piano

import com.opus.piano.data.*
import org.junit.Assert.*
import org.junit.Test

class PracticeContinuityTest {
    private fun piece(id: Long, title: String) = Piece(id, title, "Composer")
    private fun session(id: Long, pieceId: Long?, completedAt: Long, duration: Long = 60_000L) =
        PracticeSession(id = id, pieceId = pieceId, pieceTitle = "Session $id",
            startedAt = completedAt - duration, completedAt = completedAt, durationMillis = duration)
    private fun link(sessionId: Long, workId: String, movementId: String, duration: Long = 60_000L) =
        MovementSessionLink(sessionId = sessionId, movementId = movementId, workId = workId,
            durationMillis = duration)

    @Test fun latestOrdinaryPieceSessionBecomesContinueTargetWithoutChangingPieceBehaviour() {
        val pieces = listOf(piece(7, "Prelude"), piece(8, "Fugue"))
        val sessions = listOf(session(1, 7, 100_000), session(2, 8, 200_000))
        val target = PracticeInsights.latestPractice(pieces, sessions, emptyList())
        assertTrue(target is ContinueTarget.PiecePractice)
        assertEquals(8L, (target as ContinueTarget.PiecePractice).piece.id)
        assertEquals(2L, target.sessionId)
        assertEquals(200_000L, target.completedAt)
        assertEquals(60_000L, target.totalMillis)
    }

    @Test fun latestCuratedMovementSessionBecomesContinueTargetWithExactWorkAndMovement() {
        val sessions = listOf(session(10, null, 300_000))
        val links = listOf(link(10, "bach-bwv-988", "bach-bwv-988-m1"))
        val target = PracticeInsights.latestPractice(emptyList(), sessions, emptyList(), links)
        assertTrue(target is ContinueTarget.MovementPractice)
        target as ContinueTarget.MovementPractice
        assertEquals("bach-bwv-988", target.workId)
        assertEquals("bach-bwv-988-m1", target.movementId)
        assertEquals(10L, target.sessionId)
        assertEquals(60_000L, target.totalMillis)
    }

    @Test fun mixedHistoryUsesTheNewerMovementSessionAndFallsBackToTheNewerPieceSession() {
        val pieces = listOf(piece(7, "Prelude"))
        val pieceSession = session(1, 7, 100_000)
        val movementSession = session(2, null, 200_000)
        val links = listOf(link(2, "chopin-op-28", "chopin-op-28-m15"))

        val newerMovement = PracticeInsights.latestPractice(pieces, listOf(pieceSession, movementSession), emptyList(), links)
        assertTrue(newerMovement is ContinueTarget.MovementPractice)
        assertEquals("chopin-op-28-m15", (newerMovement as ContinueTarget.MovementPractice).movementId)

        val newerPiece = PracticeInsights.latestPractice(pieces, listOf(session(3, 7, 300_000), movementSession), emptyList(), links)
        assertTrue(newerPiece is ContinueTarget.PiecePractice)
        assertEquals(7L, (newerPiece as ContinueTarget.PiecePractice).piece.id)
    }

    @Test fun missingOrDeletedCatalogueReferenceFallsBackToTheNextValidTarget() {
        val pieces = listOf(piece(7, "Prelude"))
        val sessions = listOf(session(1, 7, 100_000), session(2, null, 200_000))
        val links = listOf(link(2, "deleted-work", "deleted-movement"))
        val target = PracticeInsights.latestPractice(pieces, sessions, emptyList(), links) { workId, movementId ->
            workId == "chopin-op-28" && movementId == "chopin-op-28-m15"
        }
        assertTrue(target is ContinueTarget.PiecePractice)
        assertEquals(7L, (target as ContinueTarget.PiecePractice).piece.id)

        val none = PracticeInsights.latestPractice(emptyList(), listOf(session(2, null, 200_000)), emptyList(), links) { _, _ -> false }
        assertNull(none)
    }

    @Test fun emptyPracticeHistoryHasNoContinueTarget() {
        assertNull(PracticeInsights.latestPractice(emptyList(), emptyList(), emptyList(), emptyList()))
        assertTrue(PracticeInsights.recentPractice(emptyList(), emptyList(), emptyList(), emptyList()).isEmpty())
    }

    @Test fun sameSessionWithTwoMovementsPrefersTheMovementWithMoreCreditedTime() {
        val sessions = listOf(session(10, null, 300_000))
        val links = listOf(
            link(10, "bach-bwv-988", "bach-bwv-988-m1", 20_000),
            link(10, "bach-bwv-988", "bach-bwv-988-m2", 40_000),
        )
        val target = PracticeInsights.latestPractice(emptyList(), sessions, emptyList(), links)
        assertEquals("bach-bwv-988-m2", (target as ContinueTarget.MovementPractice).movementId)
    }

    @Test fun recentPracticeReturnsBothPieceAndMovementTargetsInOneOrderedHistory() {
        val pieces = listOf(piece(7, "Prelude"))
        val sessions = listOf(session(1, 7, 100_000), session(2, null, 200_000), session(3, null, 300_000))
        val links = listOf(link(2, "bach-bwv-988", "bach-bwv-988-m1"), link(3, "bach-bwv-988", "bach-bwv-988-m2"))
        val targets = PracticeInsights.recentPractice(pieces, sessions, emptyList(), links, limit = 2)
        assertEquals(2, targets.size)
        assertEquals("bach-bwv-988-m2", (targets[0] as ContinueTarget.MovementPractice).movementId)
        assertEquals("bach-bwv-988-m1", (targets[1] as ContinueTarget.MovementPractice).movementId)
    }

    @Test fun workHistoryIncludesMovementLinkedSessionsOnceWithCreditedTime() {
        val sessions = listOf(
            session(1, 7, 100_000, 90_000),
            session(2, null, 200_000, 120_000),
            session(3, null, 150_000, 50_000),
            session(4, null, 300_000, 60_000),
        )
        val parts = listOf(SessionPart(id = 1, sessionId = 1, pieceId = 7, durationMillis = 90_000))
        val pieceLinks = listOf(SessionPieceLink(sessionId = 1, pieceId = 7, title = "Session 1",
            composer = "Composer", catalogWorkId = "work-a", composerId = null, musicalEra = "", addedAt = 1L))
        val movementLinks = listOf(
            link(1, "work-a", "work-a-m1", 30_000),
            link(1, "work-a", "work-a-m2", 40_000),
            link(2, "work-a", "work-a-m1", 45_000),
            link(2, "work-other", "work-other-m1", 60_000),
            link(3, "work-a", "work-a-m1", 40_000),
            link(3, "work-a", "work-a-m2", 30_000),
            link(4, "work-other", "work-other-m1", 60_000),
        )
        val rows = PracticeInsights.forWork(
            sessions, parts, pieceId = 7, catalogId = "work-a", links = pieceLinks,
            movementLinks = movementLinks, workIds = setOf("work-a"),
        )
        assertEquals(listOf(2L, 3L, 1L), rows.map { it.id })
        // A movement-only session is credited only for its own work's links, not its whole length.
        assertEquals(45_000L, rows.first { it.id == 2L }.durationMillis)
        // Summed movement links never exceed the parent session duration.
        assertEquals(50_000L, rows.first { it.id == 3L }.durationMillis)
        // A session already attributed to the piece is returned once, never doubled by movement links.
        assertEquals(90_000L, rows.first { it.id == 1L }.durationMillis)
    }

    @Test fun pieceSessionWithPartsKeepsExistingAttributionAndSelection() {
        val pieces = listOf(piece(7, "Prelude"), piece(8, "Fugue"))
        val sessions = listOf(session(1, null, 100_000, 90_000))
        val parts = listOf(
            SessionPart(id = 1, sessionId = 1, pieceId = 7, durationMillis = 50_000),
            SessionPart(id = 2, sessionId = 1, pieceId = 8, durationMillis = 40_000),
        )
        val target = PracticeInsights.latestPractice(pieces, sessions, parts)
        assertTrue(target is ContinueTarget.PiecePractice)
        assertEquals(7L, (target as ContinueTarget.PiecePractice).piece.id)
    }
}
