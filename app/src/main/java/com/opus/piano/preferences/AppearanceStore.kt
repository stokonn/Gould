package com.opus.piano.preferences

import android.content.Context
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Presentation-only state: cannot clear Room, journal notes, identity or notification consent. */
data class Appearance(
    val accent: String = "Gold", val cards: String = "Soft",
    val homeSections: List<String> = listOf("recent","statistics"), val hiddenHome: Set<String> = emptySet(),
    val metrics: List<String> = listOf("today","streak"),
    val profileSections: List<String> = listOf("statistics","activity","badges","frequent","history"), val hiddenProfile: Set<String> = emptySet(),
    val density: String = "Comfortable", val sort: String = "Recently practiced",
    /** Permanent accent ownership. Gold is always present; earned themes are never removed. */
    val unlockedThemes: Set<String> = setOf("Gold")
)
object AppearanceRules {
    val home = listOf("recent","statistics")
    val profile = listOf("statistics","activity","badges","frequent","history")
    val metrics = listOf("today","week","month","streak","sessions","pieces")
    val defaultMetrics = listOf("today","streak")
    val accents = listOf("Gold","Olive","Rose","Slate")
    val sorts = listOf("Recently practiced","Alphabetical","Composer","Recently added")
    fun read(prefs: android.content.SharedPreferences): Appearance {
        fun list(key:String,default:List<String>)=prefs.getString(key,null)?.split(',') ?: default
        val d=Appearance()
        // Pre-unlock installs stored an accent with no ownership record. Grandfather the accent
        // the user already chose so a new gate never takes a working theme away.
        val storedAccent=prefs.getString("accent",d.accent)!!
        val storedUnlocked=prefs.getString("unlockedThemes",null)?.split(',')
            ?.filter { it.isNotBlank() }?.toSet() ?: (setOf("Gold") + storedAccent)
        return normalize(d.copy(accent=storedAccent,cards=prefs.getString("cards",d.cards)!!,
            homeSections=list("home",d.homeSections),hiddenHome=list("homeHidden",emptyList()).toSet(),metrics=list("metrics",d.metrics),
            profileSections=list("profile",d.profileSections),hiddenProfile=list("profileHidden",emptyList()).toSet(),
            density=prefs.getString("density",d.density)!!,sort=prefs.getString("sort",d.sort)!!,unlockedThemes=storedUnlocked))
    }
    fun write(prefs: android.content.SharedPreferences, a: Appearance) {
        check(prefs.edit().putString("accent",a.accent).putString("cards",a.cards).putString("home",a.homeSections.joinToString(","))
            .putString("homeHidden",a.hiddenHome.joinToString(",")).putString("metrics",a.metrics.joinToString(","))
            .putString("profile",a.profileSections.joinToString(",")).putString("profileHidden",a.hiddenProfile.joinToString(","))
            .putString("density",a.density).putString("sort",a.sort)
            .putString("unlockedThemes",a.unlockedThemes.sorted().joinToString(",")).commit())
    }
    fun order(raw: List<String>, allowed: List<String>) = (raw.filter { it in allowed }.distinct()+allowed).distinct()
    fun normalize(a: Appearance): Appearance {
        val unlocked=((a.unlockedThemes + "Gold").filter { it in accents }).toSet()
        return a.copy(accent=a.accent.takeIf { it in unlocked } ?: "Gold",cards=a.cards.takeIf { it in listOf("Soft","Outline","Open") } ?: "Soft",
            homeSections=order(a.homeSections,home),hiddenHome=a.hiddenHome.intersect(home.toSet()),metrics=order(a.metrics,metrics).take(2),
            profileSections=order(a.profileSections,profile),hiddenProfile=a.hiddenProfile.intersect(profile.toSet()),
            density=a.density.takeIf { it in listOf("Compact","Comfortable") } ?: "Comfortable",sort=a.sort.takeIf { it in sorts } ?: "Recently practiced",
            unlockedThemes=unlocked)
    }
    fun move(order: List<String>, id: String, delta: Int): List<String> {
        val index=order.indexOf(id);val target=index+delta
        return if (index<0 || target !in order.indices) order else order.toMutableList().apply { java.util.Collections.swap(this,index,target) }
    }
    /** Display order for a screen: stored order minus hidden ids, unknown ids already removed by normalize. */
    fun visible(order: List<String>, hidden: Set<String>): List<String> = order.filterNot { it in hidden }
    fun toggleHidden(hidden: Set<String>, id: String, hide: Boolean): Set<String> =
        if (hide) hidden + id else hidden - id
    /** Replaces one of the two metric slots without ever producing duplicates or an unknown id. */
    fun replaceMetric(current: List<String>, index: Int, value: String): List<String> {
        val base = order(current, metrics).take(2).toMutableList()
        if (value !in metrics || index !in 0..1) return base
        val other = if (index == 0) 1 else 0
        if (base[other] == value) { val previous = base[index]; base[index] = value; base[other] = previous }
        else base[index] = value
        return order(base, metrics).take(2)
    }
}
class AppearanceStore(context: Context) {
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private val gate=Mutex()
    private val generation=java.util.concurrent.atomic.AtomicLong()
    private val prefs=context.getSharedPreferences("goldberg-appearance",Context.MODE_PRIVATE)
    private val mutable=MutableStateFlow(Appearance())
    val state=mutable.asStateFlow()
    suspend fun current(): Appearance { loaded.await(); return state.value }
    private val loaded=scope.async { gate.withLock {
        mutable.value=AppearanceRules.read(prefs)
    } }
    fun edit(change: (Appearance)->Appearance) { val expected=generation.get();scope.launch { loaded.await();gate.withLock {
        if(expected!=generation.get()) return@withLock
        val a=AppearanceRules.normalize(change(mutable.value))
        AppearanceRules.write(prefs,a)
        mutable.value=a
    } } }
    /** Permanent ownership is never taken away by a restore: an imported set is unioned in, so
     *  restoring an older backup that predates theme unlocks keeps every earned accent. */
    suspend fun restore(a:Appearance) {
        generation.incrementAndGet();loaded.await();gate.withLock {
            val merged=AppearanceRules.normalize(a.copy(unlockedThemes=a.unlockedThemes+mutable.value.unlockedThemes))
            com.opus.piano.data.backup.PortablePreferences.writeAppearance(prefs,merged)
            mutable.value=merged
        }
    }
    /** Records the accents earned by the shared Day streak. Called from the single activity
     *  projection, so theme ownership always follows the same streak the UI shows. */
    fun recordStreakUnlocks(streakDays:Int) {
        if(streakDays<=0) return
        scope.launch {loaded.await();gate.withLock {
            val earned=com.opus.piano.activity.domain.newlyUnlockedThemes(mutable.value.unlockedThemes,streakDays)
            if(earned.isEmpty()) return@withLock
            val a=AppearanceRules.normalize(mutable.value.copy(unlockedThemes=mutable.value.unlockedThemes+earned))
            AppearanceRules.write(prefs,a)
            mutable.value=a
        }}
    }
    fun reset()=edit { Appearance() }
}
