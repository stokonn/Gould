package com.opus.piano

import android.content.res.Configuration
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.opus.piano.data.*
import com.opus.piano.preferences.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class RedesignPersistenceTest {
    @Test fun appearancePersistsAndResetNeverTouchesPersonalDatabase()=runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val isolated=context.createDeviceProtectedStorageContext()
        val store=AppearanceStore(isolated)
        val db=Room.inMemoryDatabaseBuilder(context,OpusDatabase::class.java).build()
        try {
            db.dao().save(Piece(7,"Untouched","Composer",notes="Personal notes"))
            db.personalDao().saveSettings(ProfileSettings(username="Existing user",showcase="curious_pianist",smartEnabled=true))
            db.experienceDao().unlock(listOf(BadgeUnlock("curious_pianist",123)))
            store.edit { it.copy(accent="Olive",unlockedThemes=it.unlockedThemes+"Olive",metrics=listOf("week","pieces"),density="Compact") }
            withTimeout(5000) { store.state.first { it.accent=="Olive" } }
            val reopened=AppearanceStore(isolated)
            withTimeout(5000) { reopened.state.first { it.accent=="Olive" } }
            assertEquals(listOf("week","pieces"),reopened.state.value.metrics)
            reopened.reset();withTimeout(5000) { reopened.state.first { it.accent=="Gold" } }
            assertEquals("Personal notes",db.dao().allPieces().single().notes)
            assertEquals("Existing user",db.personalDao().getSettings()!!.username)
            assertTrue(db.personalDao().getSettings()!!.smartEnabled)
            assertEquals(123L,db.experienceDao().allUnlocks().single().unlockedAt)
        } finally { db.close() }
    }
    @Test fun sectionOrderVisibilityAndMetricsPersistAcrossReopen()=runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val isolated=context.createDeviceProtectedStorageContext()
        val store=AppearanceStore(isolated)
        store.edit { it.copy(
            homeSections=listOf("statistics","recent"), hiddenHome=setOf("statistics"),
            profileSections=listOf("history","badges","frequent","activity","statistics"), hiddenProfile=setOf("activity"),
            metrics=listOf("sessions","pieces"),
        ) }
        withTimeout(5000) { store.state.first { it.hiddenHome.contains("statistics") } }
        val reopened=AppearanceStore(isolated)
        withTimeout(5000) { reopened.state.first { it.hiddenHome.contains("statistics") } }
        val restored=reopened.state.value
        assertEquals(listOf("statistics","recent"),restored.homeSections)
        assertEquals(setOf("statistics"),restored.hiddenHome)
        assertEquals(listOf("history","badges","frequent","activity","statistics"),restored.profileSections)
        assertEquals(setOf("activity"),restored.hiddenProfile)
        assertEquals(listOf("sessions","pieces"),restored.metrics)
    }
    @Test fun allFourThemeSelectionsPersistAcrossStoreRecreation()=runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val isolated=context.createDeviceProtectedStorageContext()
        val store=AppearanceStore(isolated)
        for(theme in listOf("Gold","Olive","Slate","Rose")){
            store.edit { it.copy(accent=theme, unlockedThemes=it.unlockedThemes+theme) }
            withTimeout(10000) { store.state.first { it.accent==theme && theme in it.unlockedThemes } }
            val reopened=AppearanceStore(isolated)
            val restored=withTimeout(10000) { reopened.current() }
            assertEquals(theme, restored.accent)
            assertTrue(theme in restored.unlockedThemes)
        }
        store.edit { it.copy(accent="Gold") }
        withTimeout(5000) { store.state.first { it.accent=="Gold" } }
        Unit
    }
    @Test fun czechPluralResourcesAndEnglishFallbackAreRealAndroidResources() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        fun resources(tag:String)=context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }).resources
        val cs=resources("cs");val en=resources("en")
        assertEquals("1 skladba",cs.getQuantityString(R.plurals.pieces_count,1,1))
        assertEquals("2 skladby",cs.getQuantityString(R.plurals.pieces_count,2,2))
        assertEquals("5 skladeb",cs.getQuantityString(R.plurals.pieces_count,5,5))
        assertEquals("1 minuta",cs.getQuantityString(R.plurals.minutes_count,1,1))
        assertEquals("5 minut",cs.getQuantityString(R.plurals.minutes_count,5,5))
        assertEquals("2 pieces",en.getQuantityString(R.plurals.pieces_count,2,2))
    }
}
