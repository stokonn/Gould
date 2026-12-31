package com.opus.piano

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.opus.piano.activity.domain.ActivityCosmetics
import com.opus.piano.data.*
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/** Regression coverage for the complete Avatar cosmetic removal and legacy-data sanitization. */
@RunWith(AndroidJUnit4::class)
class AvatarRemovalRegressionTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val removedIds = listOf("avatar_ivory_note", "avatar_nocturne_bloom", "avatar_golden_treble")

    private suspend fun fixture(block: suspend (OpusDatabase, File) -> Unit) {
        val db = Room.inMemoryDatabaseBuilder(context, OpusDatabase::class.java).build()
        val root = File(context.cacheDir, "avatar-removal-${UUID.randomUUID()}").also { it.mkdirs() }
        try { block(db, root) } finally { db.close(); root.deleteRecursively() }
    }

    @Test fun legacyBackupContainingAvatarSymbolRestoresSanitizedAndKeepsOtherCosmetics() = runBlocking {
        fixture { source, root ->
            val valid = ActivityCosmetics.all.first()
            val week = "2026-11-09"
            source.activityDao().initialize(ActivitySettings(firstUseDay = week, firstUseZoneId = "Europe/Prague"))
            source.activityDao().own(CosmeticOwnership(valid.id, 20L, "2026-11-16"))
            source.activityDao().grant(ActivityRewardGrant("2026-11-16", valid.id, "COSMETIC", 20L, 21L))
            source.activityDao().equip(CosmeticLoadout(valid.category.name, valid.id))
            val sql = source.openHelper.writableDatabase
            removedIds.forEachIndexed { index, id ->
                sql.execSQL("INSERT INTO cosmetic_ownership(cosmeticId,earnedAt,sourceWeekMonday) VALUES(?,?,?)",
                    arrayOf<Any?>(id, 10L + index, "2026-11-${9 + index}"))
                sql.execSQL("INSERT INTO activity_reward_grants(weekMonday,cosmeticId,result,grantedAt,acknowledgedAt) VALUES(?,?,?,?,?)",
                    arrayOf<Any?>("2026-11-${9 + index}", id, "COSMETIC", 10L + index, 11L + index))
                sql.execSQL("INSERT OR REPLACE INTO cosmetic_loadout(category,cosmeticId) VALUES('AVATAR',?)", arrayOf<Any?>(id))
            }
            // Keep one legacy Avatar loadout row (the primary key allows only one, so this replaces the last).
            sql.execSQL("INSERT OR REPLACE INTO cosmetic_loadout(category,cosmeticId) VALUES('AVATAR',?)", arrayOf<Any?>(removedIds.first()))
            val exported = BackupRepository(context, source, storageDirectory = File(root, "export"), audioDirectory = File(root, "audio")).export()
            val document = JSONObject(exported)
            assertTrue(document.toString().contains(removedIds.first()))

            fixture { target, targetRoot ->
                val repo = BackupRepository(context, target, storageDirectory = File(targetRoot, "import"), audioDirectory = File(targetRoot, "audio"))
                repo.restore(exported)
                assertEquals(setOf(valid.id), target.activityDao().allOwnedCosmetics().map { it.cosmeticId }.toSet())
                assertEquals(valid.id, target.activityDao().allLoadout().single().cosmeticId)
                assertEquals(valid.category.name, target.activityDao().allLoadout().single().category)
                val grants = target.activityDao().grants().associateBy { it.weekMonday }
                assertEquals(valid.id, grants.getValue("2026-11-16").cosmeticId)
                for (index in removedIds.indices) {
                    val retired = grants.getValue("2026-11-${9 + index}")
                    assertEquals("COLLECTION_COMPLETE", retired.result)
                    assertNull(retired.cosmeticId)
                }
                val afterExport = repo.export()
                removedIds.forEach { id -> assertFalse(afterExport.contains(id)) }
            }
        }
    }

    @Test fun localLegacyAvatarRowsAreSanitizedAndCannotBeClaimedOrEquipped() = runBlocking {
        fixture { db, _ ->
            val week = "2026-11-09"
            db.activityDao().initialize(ActivitySettings(firstUseDay = week, firstUseZoneId = "Europe/Prague"))
            val removed = removedIds.first()
            db.activityDao().own(CosmeticOwnership(removed, 1L, week))
            db.activityDao().grant(ActivityRewardGrant(week, removed, "COSMETIC", 1L, 0L))
            db.activityDao().equip(CosmeticLoadout("AVATAR", removed))

            val repo = ActivityRepository(db)
            // A removed reward cannot be claimed.
            assertFalse(repo.claimReward(week, now = 2L))
            assertEquals("COLLECTION_COMPLETE", db.activityDao().grant(week)!!.result)
            assertNull(db.activityDao().grant(week)!!.cosmeticId)

            // Removed category and identifier cannot be equipped or unlocked.
            try {
                repo.changeLoadout("AVATAR", removed)
                fail("Removed Avatar category must not be equippable")
            } catch (_: IllegalArgumentException) { }
            val valid = ActivityCosmetics.all.first()
            try {
                repo.changeLoadout(valid.category.name, removed)
                fail("Removed Avatar identifier must not be equippable")
            } catch (_: IllegalArgumentException) { }

            ActivityRepository.sanitizeRemovedCosmetics(db.openHelper.writableDatabase)
            assertTrue(db.activityDao().allOwnedCosmetics().isEmpty())
            assertTrue(db.activityDao().allLoadout().isEmpty())
            assertTrue(ActivityCosmetics.all.none { it.id in removedIds })
        }
    }
}
