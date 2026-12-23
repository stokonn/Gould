package com.opus.piano

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.opus.piano.data.AchievementStore
import com.opus.piano.data.LearningStatus
import com.opus.piano.data.MovementProgress
import com.opus.piano.data.MovementRepository
import com.opus.piano.data.OpusDatabase
import com.opus.piano.data.OpusRepository
import com.opus.piano.data.PracticeRepository
import com.opus.piano.data.QueuedMovement
import com.opus.piano.data.SessionPart
import com.opus.piano.data.catalogue.BachCatalogue
import com.opus.piano.data.catalogue.ComposerCatalogues
import com.opus.piano.practice.PracticeEngine
import com.opus.piano.practice.PracticeState
import com.opus.piano.data.catalogue.WorkProgressSummary
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Movement progress, movement practice links and their relationship to the journal. */
@RunWith(AndroidJUnit4::class)
class BachMovementTest {
    private lateinit var db: OpusDatabase
    private lateinit var repository: MovementRepository

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, OpusDatabase::class.java).build()
        repository = MovementRepository(db, OpusRepository(db, AchievementStore(db)))
    }

    @After fun tearDown() = db.close()

    @Test fun movementStateIsStoredPerMovementAndWork() = runBlocking {
        repository.setStatus("bach-bwv-988-m2", "bach-bwv-988", LearningStatus.POLISHING)
        repository.setStatus("bach-bwv-988-m3", "bach-bwv-988", LearningStatus.READY)
        val rows = repository.progress("bach-bwv-988").first()
        assertEquals(2, rows.size)
        assertEquals(LearningStatus.POLISHING, rows.first { it.movementId == "bach-bwv-988-m2" }.status)
        assertEquals(LearningStatus.READY, rows.first { it.movementId == "bach-bwv-988-m3" }.status)
        assertEquals(0, repository.progress("bach-bwv-846").first().size)
    }

    @Test fun practiceSessionIsJournaledAndLinkedToTheMovement() = runBlocking {
        val id = repository.addSession("bach-bwv-988", "bach-bwv-988-m1", "Goldberg Variations", "Aria", 25 * 60_000L)
        assertTrue(id > 0)
        val session = db.dao().allSessions().single { it.id == id }
        assertEquals(25 * 60_000L, session.durationMillis)
        assertEquals("Aria", session.sessionTitle)
        assertEquals("Legacy", session.timingQuality)
        val history = repository.sessions("bach-bwv-988-m1").first()
        assertEquals(1, history.size)
        assertEquals(id, history.single().sessionId)
        // The movement's own credited time must survive the link, not just the session row.
        assertEquals(25 * 60_000L, history.single().durationMillis)
        assertEquals(0, repository.sessions("bach-bwv-988-m2").first().size)
    }

    @Test fun deletingASessionRemovesItsMovementLinkButKeepsOtherSessions() = runBlocking {
        val first = repository.addSession("bach-bwv-988", "bach-bwv-988-m1", "Goldberg Variations", "Aria", 600_000L)
        repository.addSession("bach-bwv-988", "bach-bwv-988-m2", "Goldberg Variations", "Variatio 1", 600_000L)
        db.openHelper.writableDatabase.execSQL("DELETE FROM sessions WHERE id=?", arrayOf(first))
        val history = repository.sessions("bach-bwv-988-m1").first()
        assertEquals(0, history.size)
        assertEquals(1, repository.sessions("bach-bwv-988-m2").first().size)
    }

    @Test fun workProgressAggregatesOnlyMovementStates() {
        val summary = WorkProgressSummary.of(31, listOf(
            LearningStatus.READY, LearningStatus.READY, LearningStatus.LEARNING))
        assertEquals(31, summary.total)
        assertEquals(2, summary.ready)
        assertEquals(1, summary.learning)
        assertEquals(28, summary.planned)
        assertEquals(3, summary.started)
    }

    @Test fun curatedCatalogueShipsEveryMovementWithStableIds() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val catalogue = BachCatalogue.load(context)
        val catalogues = ComposerCatalogues.load(context)
        assertEquals(200, catalogue.works.size)
        // Personal rows still use verified legacy slugs; the production resolver maps them to CIDs.
        val goldberg = catalogues.work("bach-bwv-988")
        assertNotNull(goldberg)
        val movements = goldberg!!.movements
        assertEquals(31, movements.size)
        assertEquals(movements.size, movements.map { it.id }.toSet().size)
        assertEquals(listOf("amb-1722", "amb-1725").mapNotNull { catalogues.collection(it)?.id },
            catalogue.collections.map { it.id })
    }

    @Test fun addingTheWholeWorkToRepertoireIsIdempotent() = runBlocking {
        val first = repository.addWorkToRepertoire("bach-bwv-988", "Goldberg Variations", "Johann Sebastian Bach")
        val second = repository.addWorkToRepertoire("bach-bwv-988", "Goldberg Variations", "Johann Sebastian Bach")
        assertEquals(first, second)
        val pieces = db.dao().allPieces()
        assertEquals(1, pieces.size)
        assertEquals("bach-bwv-988", pieces.single().catalogWorkId)
        assertEquals(first, repository.repertoirePiece("bach-bwv-988"))
        // No movement is ever a repertoire entry of its own.
        assertTrue(db.dao().allPieces().none { it.catalogWorkId?.contains("-m") == true })
    }

    @Test fun movementStatesDriveTheRepertoireEntryState() = runBlocking {
        repository.addWorkToRepertoire("bach-bwv-988", "Goldberg Variations", "Johann Sebastian Bach")
        repository.setStatus("bach-bwv-988-m1", "bach-bwv-988", LearningStatus.LEARNING, totalUnits = 31)
        assertEquals(LearningStatus.LEARNING, db.dao().catalogPiece("bach-bwv-988")!!.status)
        repository.setStatus("bach-bwv-988-m2", "bach-bwv-988", LearningStatus.READY, totalUnits = 31)
        assertEquals(LearningStatus.LEARNING, db.dao().catalogPiece("bach-bwv-988")!!.status)
        val units = ComposerCatalogues.load(ApplicationProvider.getApplicationContext()).work("bach-bwv-988")!!.movements
        units.forEach { movement ->
            repository.setStatus(movement.id, "bach-bwv-988", LearningStatus.READY, totalUnits = units.size)
        }
        assertEquals(LearningStatus.READY, db.dao().catalogPiece("bach-bwv-988")!!.status)
    }

    @Test fun workPracticeTimeSumsTheMovementSessions() = runBlocking {
        repository.addWorkToRepertoire("bach-bwv-988", "Goldberg Variations", "Johann Sebastian Bach")
        repository.addSession("bach-bwv-988", "bach-bwv-988-m1", "Goldberg Variations", "Aria", 600_000L)
        repository.addSession("bach-bwv-988", "bach-bwv-988-m2", "Goldberg Variations", "Variatio 1", 900_000L)
        val total = repository.workPracticeTotals().first().single { it.workId == "bach-bwv-988" }
        assertEquals(1_500_000L, total.total)
        assertNotNull(total.lastCompletedAt)
    }

    @Test fun singleMovementWorkIsOneRepertoireUnit() = runBlocking {
        repository.addWorkToRepertoire("bach-bwv-772", "Invention no. 1 in C major", "Johann Sebastian Bach")
        repository.setStatus("bach-bwv-772-m1", "bach-bwv-772", LearningStatus.POLISHING, totalUnits = 1)
        val piece = db.dao().catalogPiece("bach-bwv-772")!!
        assertEquals(LearningStatus.POLISHING, piece.status)
        assertEquals(1, db.movementDao().statuses("bach-bwv-772").size)
    }

    @Test fun studioSessionLinksEachQueuedMovementToItsOwnWorkAndTime() = runBlocking {
        val practice = PracticeRepository(db, OpusRepository(db, AchievementStore(db)))
        val minutes = 60_000L
        val state = PracticeState(
            token = "movement-studio-session", startedAt = System.currentTimeMillis() - 45 * minutes,
            elapsed = 45 * minutes, ready = true, active = 1,
            parts = listOf(
                SessionPart(title = "Aria", catalogWorkId = "bach-bwv-988", durationMillis = 20 * minutes),
                SessionPart(title = "No. 1", catalogWorkId = "chopin-etudes-op-10", durationMillis = 10 * minutes),
                SessionPart(title = "No. 2", catalogWorkId = "chopin-etudes-op-10", durationMillis = 15 * minutes),
            ),
            movements = mapOf(
                0 to QueuedMovement("bach-bwv-988", "bach-bwv-988-m1"),
                1 to QueuedMovement("chopin-etudes-op-10", "chopin-etudes-op-10-m1"),
                2 to QueuedMovement("chopin-etudes-op-10", "chopin-etudes-op-10-m2"),
            ),
        )
        val sessionId = practice.complete(state)
        assertEquals(3, db.movementDao().links().size)
        val bach = repository.workPracticeTotals().first().single { it.workId == "bach-bwv-988" }
        val chopin = repository.workPracticeTotals().first().single { it.workId == "chopin-etudes-op-10" }
        assertEquals(20 * minutes, bach.total)
        assertEquals(25 * minutes, chopin.total)
        assertEquals(10 * minutes, repository.sessions("chopin-etudes-op-10-m1").first().single().durationMillis)
        assertEquals(15 * minutes, repository.sessions("chopin-etudes-op-10-m2").first().single().durationMillis)
        // The whole session is still one journal entry with the sum of all its parts.
        assertEquals(45 * minutes, db.dao().allSessions().single { it.id == sessionId }.durationMillis)
        // No synthetic Piece or duplicate Work is created by queueing catalogue movements.
        assertTrue(db.dao().allPieces().isEmpty())
        db.openHelper.writableDatabase.execSQL("DELETE FROM sessions WHERE id=?", arrayOf(sessionId))
        assertEquals(0, db.movementDao().links().size)
    }

    @Test fun movementQueueContextSurvivesDraftEncoding() {
        val engine = PracticeEngine(PracticeState(ready = true))
        engine.begin(0, 1_000, "draft-token", false)
        engine.queueMovement(1_000, "bach-bwv-988", "Goldberg Variations", "bach-bwv-988-m1", "Aria", "Johann Sebastian Bach")
        engine.advance(61_000)
        val restored = PracticeRepository.decode(PracticeRepository.encode(engine.state))
        assertEquals(engine.state.movements, restored.movements)
        assertEquals(listOf("bach-bwv-988"), restored.parts.drop(1).map { it.catalogWorkId })
        assertEquals(60_000L, restored.parts[1].durationMillis)
        // The first second (0..1_000) ran before the movement was queued, so total elapsed is 61 s.
        assertEquals(61_000L, restored.elapsed)
    }

    @Test fun statusUpdateIsIdempotentPerMovement() = runBlocking {
        repository.setStatus("m", "w", LearningStatus.LEARNING)
        repository.setStatus("m", "w", LearningStatus.READY)
        val rows: List<MovementProgress> = repository.progress("w").first()
        assertEquals(1, rows.size)
        assertEquals(LearningStatus.READY, rows.single().status)
        assertTrue(rows.single().updatedAt > 0)
    }
}
