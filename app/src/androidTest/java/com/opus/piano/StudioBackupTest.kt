package com.opus.piano

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.opus.piano.activity.domain.ActivityCosmetics
import com.opus.piano.data.*
import com.opus.piano.data.backup.BackupJson
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class StudioBackupTest {
    private val context=InstrumentationRegistry.getInstrumentation().targetContext
    private suspend fun fixture(test:suspend (OpusDatabase,File)->Unit) {
        val db=Room.inMemoryDatabaseBuilder(context,OpusDatabase::class.java).build()
        val root=File(context.cacheDir,"studio-backup-test-${UUID.randomUUID()}");root.mkdirs()
        try {test(db,root)} finally {db.close();root.deleteRecursively()}
    }
    private fun backup(db:OpusDatabase,root:File,phase:(String)->Unit={})=BackupRepository(context,db,
        storageDirectory=File(root,"backups"),phase=phase,audioDirectory=File(root,"audio"))
    /** Re-signs a synthetic historical fixture after its sections were reshaped.
     *  Editing a section without updating its sha256 would (correctly) be rejected
     *  as corruption, so every rewritten section gets a fresh integrity hash and
     *  the root hash is recomputed last. */
    private fun resign(old:JSONObject,vararg changedSections:String) {
        val sections=old.getJSONObject("sections")
        changedSections.forEach {name->
            val section=sections.getJSONObject(name)
            section.put("sha256",BackupJson.hash(section.getJSONObject("data")))
        }
        old.remove("sha256");old.put("sha256",BackupJson.hash(old))
    }
    private suspend fun take(db:OpusDatabase,root:File,sample:Short):LocalAudio {
        val repo=LocalRecordingRepository(db,File(root,"audio"))
        val (row,writer)=repo.prepare(16000,"Real saved take","",null)
        writer.append(ShortArray(16000){sample},16000);return repo.finalize(row.id,writer)
    }
    @Test fun journalOnlyDisclosesExcludedBytesAndRestoresMissingRatherThanFakePlayableAudio()=runBlocking { fixture { source,root ->
        val saved=take(source,root,17);val text=backup(source,root).export();val document=JSONObject(text)
        assertEquals(10,document.getInt("version"));assertEquals(15,document.getInt("journalSchema"))
        val studio=document.getJSONObject("sections").getJSONObject("studio").getJSONObject("data")
        assertFalse(studio.getBoolean("audioFilesIncluded"));assertFalse(text.contains("rawAudio"))
        fixture { target,targetRoot ->
            backup(target,targetRoot).restore(text)
            val restored=target.studioDao().audio(saved.id)!!
            assertEquals("Missing",restored.state);assertEquals(saved.sha256,restored.sha256)
            assertFalse(File(targetRoot,"audio/${saved.id}.wav").exists())
            assertEquals(1L,StudioAchievementRules.distinctRecordings(target.studioDao().events()))
        }
        assertEquals(saved.sha256,com.opus.piano.audio.DurableWav.hash(File(root,"audio/${saved.id}.wav")))
    } }
    @Test fun activityAndTourStateRoundTripInBackupV8()=runBlocking { fixture { source,root ->
        val week="2026-11-09"
        val cosmetic=ActivityCosmetics.all.first()
        source.activityDao().initialize(ActivitySettings(firstUseDay=week,firstUseZoneId="Europe/Prague"))
        source.activityDao().saveGoal(ActivityWeeklyGoal(week,3,60))
        source.activityDao().observeWeek(ActivityWeekRecord(week,"Europe/Prague",false,1))
        source.activityDao().addManualEntry(ManualActivityEntry(UUID.randomUUID().toString(),"2026-11-10","Europe/Prague",45*60_000L,2))
        source.activityDao().own(CosmeticOwnership(cosmetic.id,3,week))
        source.activityDao().grant(ActivityRewardGrant(week,cosmetic.id,"COSMETIC",3))
        source.activityDao().equip(CosmeticLoadout(cosmetic.category.name,cosmetic.id))
        source.practiceDao().local(LocalAppState(tourVersion=1,tourCompleted=true,tourSkipped=false,tourSeenSteps=TourRules.stepIds.joinToString(",")))
        val text=backup(source,root).export()
        assertTrue(backup(source,root).validate(text).isNotBlank())
        fixture { target,targetRoot ->
            backup(target,targetRoot).restore(text)
            assertEquals("2026-11-09",target.activityDao().settings()!!.firstUseDay)
            assertEquals(60,target.activityDao().allGoals().single().minutesGoal)
            assertEquals(45*60_000L,target.activityDao().allManualEntries().single().durationMillis)
            assertEquals(cosmetic.id,target.activityDao().allOwnedCosmetics().single().cosmeticId)
            assertEquals(cosmetic.id,target.activityDao().grants().single().cosmeticId)
            assertEquals(cosmetic.id,target.activityDao().allLoadout().single().cosmeticId)
            assertEquals(TourRules.stepIds.joinToString(","),target.practiceDao().localNow()!!.tourSeenSteps)
            assertTrue(target.practiceDao().localNow()!!.tourCompleted)
        }
    } }
    @Test fun journalRestorePreservesDestinationAudioAndRepeatedImportsDoNotFarmEvents()=runBlocking { fixture { source,root ->
        take(source,root,17);val text=backup(source,root).export()
        fixture { target,targetRoot ->
            val original=take(target,targetRoot,19)
            repeat(2){backup(target,targetRoot).restore(text)}
            assertEquals(2,target.studioDao().allAudio().size)
            assertEquals(2L,StudioAchievementRules.distinctRecordings(target.studioDao().events()))
            assertEquals(original.sha256,com.opus.piano.audio.DurableWav.hash(File(targetRoot,"audio/${original.id}.wav")))
        }
    } }
    @Test fun historicalV5StillImportsWithoutErasingNewAudio()=runBlocking { fixture { source,root ->
        source.personalDao().saveSettings(ProfileSettings(username="Historical Goldberg",favoriteEra="Baroque"))
        val old=JSONObject(backup(source,root).export());old.put("version",5);old.put("journalSchema",10)
        old.getJSONObject("sections").getJSONObject("preferences").getJSONObject("data").getJSONObject("local").apply { remove("tourVersion");remove("tourCompleted");remove("tourSkipped");remove("tourSeenSteps") }
        old.getJSONObject("sections").remove("studio");old.getJSONObject("sections").remove("activity");old.getJSONObject("sections").remove("movements");resign(old,"preferences")
        fixture { target,targetRoot ->
            val original=take(target,targetRoot,21);backup(target,targetRoot).restore(old.toString())
            assertEquals("Historical Goldberg",target.personalDao().getSettings()!!.username)
            assertEquals("Baroque",target.personalDao().getSettings()!!.favoriteEra)
            assertEquals(original,target.studioDao().audio(original.id))
        }
    } }
    @Test fun historicalV6WithoutActivitySectionStillImports()=runBlocking { fixture { source,root ->
        source.personalDao().saveSettings(ProfileSettings(username="Historical v6"))
        val old=JSONObject(backup(source,root).export());old.put("version",6);old.put("journalSchema",11)
        old.getJSONObject("sections").getJSONObject("preferences").getJSONObject("data").getJSONObject("local").apply { remove("tourVersion");remove("tourCompleted");remove("tourSkipped");remove("tourSeenSteps") }
        old.getJSONObject("sections").remove("activity");old.getJSONObject("sections").remove("movements");resign(old,"preferences")
        fixture { target,targetRoot ->
            backup(target,targetRoot).restore(old.toString())
            assertEquals("Historical v6",target.personalDao().getSettings()!!.username)
            assertNull(target.activityDao().settings())
        }
    } }
    /** Repertoire, practice history, untimed piece links and composer favourites are the
     *  journal data no other backup test exercised. They must survive export, validation
     *  and restore unchanged, including session attribution fields. */
    @Test fun journalRestoresRepertoireHistoryPieceLinksAndFavourites()=runBlocking { fixture { source,root ->
        val nocturne=Piece(title="Nocturne in E-flat major, op. 9 no. 2",composer="Fryderyk Chopin",
            difficulty=Difficulty.ADVANCED,status=LearningStatus.POLISHING,notes="Pedal and rubato",musicalEra="Romantic")
        val ballade=Piece(title="Ballade no. 1 in G minor, op. 23",composer="Fryderyk Chopin",difficulty=Difficulty.EXPERT)
        source.dao().save(nocturne);source.dao().save(ballade)
        val savedNocturne=source.dao().allPieces().first {it.title==nocturne.title}
        val savedBallade=source.dao().allPieces().first {it.title==ballade.title}
        val sessionId=source.dao().insert(PracticeSession(pieceId=savedNocturne.id,pieceTitle=savedNocturne.title,
            startedAt=1762800000000L,completedAt=1762800600000L,durationMillis=600000L,practiceDay="2026-11-10",
            practiceZone="Europe/Prague",notes="Slow practice",sessionTitle="Evening session"))
        source.journalEditsDao().insertLink(SessionPieceLink(sessionId,savedBallade.id,savedBallade.title,
            savedBallade.composer,null,null,"Romantic",1762800600000L))
        source.journalEditsDao().insertFavorite(FavoriteComposer("c0e2ba44-2f6f-4a1f-8f33-5e57c1a4b6c1",1762800600000L))
        val text=backup(source,root).export()
        assertTrue(backup(source,root).validate(text).isNotBlank())
        fixture { target,targetRoot ->
            backup(target,targetRoot).restore(text)
            val pieces=target.dao().allPieces()
            assertEquals(2,pieces.size)
            assertEquals("Pedal and rubato",pieces.first {it.title==nocturne.title}.notes)
            assertEquals(savedNocturne.createdAt,pieces.first {it.title==nocturne.title}.createdAt)
            val session=target.dao().allSessions().single()
            assertEquals(savedNocturne.id,session.pieceId);assertEquals("Evening session",session.sessionTitle)
            assertEquals(600000L,session.durationMillis);assertEquals("2026-11-10",session.practiceDay)
            assertEquals("Europe/Prague",session.practiceZone);assertEquals("Slow practice",session.notes)
            val link=target.journalEditsDao().allLinks().single()
            assertEquals(session.id,link.sessionId);assertEquals(savedBallade.id,link.pieceId)
            assertEquals(savedBallade.title,link.title);assertEquals("Romantic",link.musicalEra)
            assertEquals("c0e2ba44-2f6f-4a1f-8f33-5e57c1a4b6c1",target.journalEditsDao().allFavorites().single().composerId)
        }
    } }
    @Test fun interruptedJournalTransactionRetainsDestinationAndAudio()=runBlocking { fixture { source,root ->
        source.personalDao().saveSettings(ProfileSettings(username="Incoming"));val text=backup(source,root).export()
        fixture { target,targetRoot ->
            target.personalDao().saveSettings(ProfileSettings(username="Original"))
            val original=take(target,targetRoot,23)
            var failed=false
            try {backup(target,targetRoot){if(it=="before_commit")throw java.io.IOException("injected interruption")}.restore(text)} catch(_:java.io.IOException){failed=true}
            assertTrue(failed);assertEquals("Original",target.personalDao().getSettings()!!.username)
            assertEquals(original,target.studioDao().audio(original.id))
            assertEquals(original.sha256,com.opus.piano.audio.DurableWav.hash(File(targetRoot,"audio/${original.id}.wav")))
        }
    } }
    @Test fun mediaArchivePublicationIsAndroidCompatibleAndInterruptedRestoreCanRetry()=runBlocking { fixture { source,root ->
        val original=take(source,root,31)
        val archive=java.io.ByteArrayOutputStream()
        MediaBackupRepository(context,source,File(root,"audio"),File(root,"operations"),backup(source,root)).export(archive)
        fixture { target,targetRoot ->
            target.personalDao().saveSettings(ProfileSettings(username="Before media restore"))
            var interrupt=true
            val media=MediaBackupRepository(context,target,File(targetRoot,"audio"),File(targetRoot,"operations"),backup(target,targetRoot)) {
                if(it=="media_published" && interrupt) throw java.io.IOException("injected after publication")
            }
            val operation=media.receive(archive.toByteArray().inputStream())
            try {media.restore(operation);fail("Expected injected interruption")} catch(_:java.io.IOException) { }
            assertEquals("Before media restore",target.personalDao().getSettings()!!.username)
            val published=File(targetRoot,"audio/${original.id}.wav")
            assertEquals(original.sha256,com.opus.piano.audio.DurableWav.hash(published))
            assertTrue(operation in media.pendingOperations())
            interrupt=false;media.restore(operation)
            assertEquals("Saved",target.studioDao().audio(original.id)!!.state)
            assertEquals(original.sha256,com.opus.piano.audio.DurableWav.hash(LocalRecordingRepository(target,File(targetRoot,"audio")).playable(original.id)))
            assertFalse(operation in media.pendingOperations())
            assertEquals(original.sha256,com.opus.piano.audio.DurableWav.hash(File(root,"audio/${original.id}.wav")))
        }
    } }
    @Test fun conflictingArchivePublicationNeverReplacesDestinationBytes()=runBlocking { fixture { source,root ->
        val original=take(source,root,37)
        val archive=java.io.ByteArrayOutputStream()
        MediaBackupRepository(context,source,File(root,"audio"),File(root,"operations"),backup(source,root)).export(archive)
        fixture { target,targetRoot ->
            val media=MediaBackupRepository(context,target,File(targetRoot,"audio"),File(targetRoot,"operations"),backup(target,targetRoot))
            val operation=media.receive(archive.toByteArray().inputStream())
            val destination=File(targetRoot,"audio/${original.id}.wav").apply {parentFile!!.mkdirs();writeText("Owner recovery bytes")}
            try {media.restore(operation);fail("Expected collision rejection")} catch(_:IllegalArgumentException) { }
            assertEquals("Owner recovery bytes",destination.readText())
            assertTrue(operation in media.pendingOperations())
            assertTrue(target.studioDao().allAudio().isEmpty())
        }
    } }
    @Test fun liveRecordingBlocksJournalAndMediaRestoreBeforePublication()=runBlocking { fixture { source,root ->
        val original=take(source,root,41)
        val text=backup(source,root).export()
        val archive=java.io.ByteArrayOutputStream()
        MediaBackupRepository(context,source,File(root,"audio"),File(root,"operations"),backup(source,root)).export(archive)
        fixture { target,targetRoot ->
            val repo=LocalRecordingRepository(target,File(targetRoot,"audio"))
            val (live,writer)=repo.prepare(16000,"Live destination","",null)
            writer.append(ShortArray(1600){7},1600)
            val bytes=File(targetRoot,"audio/${live.id}.wav.part").readBytes()
            try {
                try {backup(target,targetRoot).restore(text);fail("Must reject live capture")} catch(_:IllegalArgumentException) { }
                val media=MediaBackupRepository(context,target,File(targetRoot,"audio"),File(targetRoot,"operations"),backup(target,targetRoot))
                val operation=media.receive(archive.toByteArray().inputStream())
                try {media.restore(operation);fail("Must reject before publication")} catch(_:IllegalArgumentException) { }
                assertArrayEquals(bytes,File(targetRoot,"audio/${live.id}.wav.part").readBytes())
                assertFalse(File(targetRoot,"audio/${original.id}.wav").exists())
                assertEquals("Recording",target.studioDao().audio(live.id)!!.state)
                assertTrue(operation in media.pendingOperations())
            } finally {writer.close()}
        }
    } }

    @Test fun mediaArchivePreservesEveryPieceOffsetSnapshotAndSample()=runBlocking { fixture { source,root ->
        val repo=LocalRecordingRepository(source,File(root,"audio"))
        val (row,writer)=repo.prepare(16000,"First","Bach",null,pieceKey="piece:7")
        writer.append(ShortArray(8000){11},8000)
        repo.associate(row.id,8000,"piece:8","Second","Mozart")
        writer.append(ShortArray(8000){13},8000)
        val saved=repo.finalize(row.id,writer)
        val associations=source.studioDao().audioParts(row.id)
        val archive=java.io.ByteArrayOutputStream()
        MediaBackupRepository(context,source,File(root,"audio"),File(root,"operations"),backup(source,root)).export(archive)
        fixture { target,targetRoot ->
            val media=MediaBackupRepository(context,target,File(targetRoot,"audio"),File(targetRoot,"operations"),backup(target,targetRoot))
            media.restore(media.receive(archive.toByteArray().inputStream()))
            assertEquals(associations,target.studioDao().audioParts(row.id))
            assertEquals(listOf(0L,8000L),target.studioDao().audioParts(row.id).map {it.offsetSamples})
            assertEquals(saved.sha256,com.opus.piano.audio.DurableWav.hash(LocalRecordingRepository(target,File(targetRoot,"audio")).playable(row.id)))
        }
    } }

}
