package com.opus.piano.data.backup

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.opus.piano.OpusApplication
import com.opus.piano.preferences.*
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

/** Explicit projection only. No identity/auth/quotes files, OS grants or network credentials. */
class PortablePreferences(private val context:Context,private val namespace:String="",private val live:Boolean=false) {
    private val appearance=context.getSharedPreferences(namespace+"goldberg-appearance",Context.MODE_PRIVATE)
    private val media=context.getSharedPreferences(namespace+"goldberg-media",Context.MODE_PRIVATE)
    private val local=context.getSharedPreferences(namespace+"goldberg-backup-settings",Context.MODE_PRIVATE)
    private val navigation=context.getSharedPreferences(namespace+"goldberg-navigation",Context.MODE_PRIVATE)
    private val app get()=context.applicationContext as? OpusApplication
    suspend fun snapshot():JSONObject {
        val a=AppearanceRules.read(appearance)
        val tag=local.getString("locale",null) ?: if(namespace.isEmpty()) withContext(Dispatchers.Main){AppCompatDelegate.getApplicationLocales().toLanguageTags()} else ""
        return JSONObject().put("appearance",encode(a)).put("locale",tag).put("previousMeteredConsent",media.getBoolean("metered-consent",false))
            .put("navigation",encodeNavigation(com.opus.piano.preferences.NavigationStore.read(navigation)))
    }
    suspend fun apply(o:JSONObject) {
        val a=validate(o)
        val nav=validateNavigation(o)
        if(live) requireNotNull(app).appearance.restore(a) else writeAppearance(appearance,a)
        if(live) requireNotNull(app).navigation.restore(nav) else writeNavigation(navigation,nav)
        check(media.edit().putBoolean("metered-consent",false).commit())
        if(live) requireNotNull(app).media.cellular.value=false
        check(local.edit().putString("locale",o.getString("locale")).commit())
        if(live) {
            app!!.identity.manualName();app!!.identity.manualAvatar()
            restoreDesiredLocale()
            com.opus.piano.reminders.ReminderScheduler(context).schedule()
        }
    }
    suspend fun restoreDesiredLocale() {
        local.getString("locale",null)?.let {tag->withContext(Dispatchers.Main){AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag));com.opus.piano.i18n.L.refresh()}}
    }
    suspend fun selectLocale(tag:String) {
        require(validLocale(tag));withContext(Dispatchers.IO){check(local.edit().putString("locale",tag).commit())};restoreDesiredLocale()
    }
    companion object {
        fun validLocale(tag:String)=tag.isEmpty() || tag.matches(Regex("(?:cs|en)(?:-[A-Z]{2})?"))
        fun encodeNavigation(nav:com.opus.piano.preferences.NavigationPreferences):JSONObject = JSONObject()
            .put("floatingEnabled",nav.floatingEnabled).put("labelsVisible",nav.labelsVisible)
        fun validateNavigation(o:JSONObject):com.opus.piano.preferences.NavigationPreferences {
            if(!o.has("navigation")) return com.opus.piano.preferences.NavigationPreferences()
            val n=o.getJSONObject("navigation")
            BackupJson.keys(n,setOf("floatingEnabled","labelsVisible"))
            require(n.get("floatingEnabled") is Boolean && n.get("labelsVisible") is Boolean)
            return com.opus.piano.preferences.NavigationPreferences(n.getBoolean("floatingEnabled"),n.getBoolean("labelsVisible"))
        }
        fun writeNavigation(p:android.content.SharedPreferences,value:com.opus.piano.preferences.NavigationPreferences) =
            com.opus.piano.preferences.NavigationStore.write(p,value)
        private fun encodeLayout(layout: List<CardLayout>): JSONArray = JSONArray().also { array ->
            layout.forEach { card ->
                array.put(JSONObject().put("id", card.id).put("width", card.width.storage).put("minHeight", card.minHeight.storage))
            }
        }
        fun encode(a:Appearance):JSONObject {
            val accent=AppearanceRules.canonicalAccent(a.accent) ?: "Gold"
            val cards=AppearanceRules.canonicalCardStyle(a.cards) ?: AppearanceRules.DEFAULT_CARD_STYLE
            val unlocked=a.unlockedThemes.mapNotNull(AppearanceRules::canonicalAccent).filter { it in AppearanceRules.accents }.toSet()
            return JSONObject().put("accent",accent).put("cards",cards).put("homeSections",JSONArray(a.homeSections))
            .put("hiddenHome",JSONArray(a.hiddenHome.toList().sorted())).put("metrics",JSONArray(AppearanceRules.homeStatistics(a)))
            .put("profileMetrics",JSONArray(AppearanceRules.profileStatistics(a))).put("profileSections",JSONArray(a.profileSections))
            .put("hiddenProfile",JSONArray(a.hiddenProfile.toList().sorted())).put("density",a.density).put("sort",a.sort)
            .put("unlockedThemes",JSONArray(unlocked.sorted()))
            .put("homeLayout", encodeLayout(AppearanceRules.homeLayout(a)))
            .put("profileLayout", encodeLayout(AppearanceRules.profileLayout(a)))
        }
        fun validate(o:JSONObject):Appearance {
            val keys=mutableSetOf("appearance","locale","previousMeteredConsent");if(o.has("navigation"))keys+="navigation"
            BackupJson.keys(o,keys);require(o.get("previousMeteredConsent") is Boolean && validLocale(o.getString("locale")))
            if(o.has("navigation")) validateNavigation(o)
            val a=o.getJSONObject("appearance")
            // `unlockedThemes` arrived with Gould 1.0; format v9 backups written before it remain
            // importable. A missing set means "no ownership recorded", not "revoke ownership".
            val withUnlocks=a.has("unlockedThemes")
            val withProfileMetrics=a.has("profileMetrics")
            val withHomeLayout=a.has("homeLayout")
            val withProfileLayout=a.has("profileLayout")
            BackupJson.keys(a,setOf("accent","cards","homeSections","hiddenHome","metrics","profileSections","hiddenProfile","density","sort") +
                (if(withUnlocks)setOf("unlockedThemes") else emptySet()) + (if(withProfileMetrics)setOf("profileMetrics") else emptySet()) +
                (if(withHomeLayout)setOf("homeLayout") else emptySet()) + (if(withProfileLayout)setOf("profileLayout") else emptySet()))
            fun list(key:String,allowed:List<String>,complete:Boolean=false):List<String> {
                val array=a.getJSONArray(key);require(array.length()<=allowed.size)
                val values=(0 until array.length()).map {array.getString(it)}
                require(values.distinct()==values && values.all {it in allowed} && (!complete || values.toSet()==allowed.toSet()));return values
            }
            fun statistics(key:String, profile:Boolean, required:Boolean): List<String> {
                if (!a.has(key)) { require(!required); return if (profile) AppearanceRules.defaultProfileStatistics else AppearanceRules.defaultHomeStatistics }
                val array=a.getJSONArray(key); require(array.length()==2)
                val raw=(0 until array.length()).map { array.getString(it) }
                require(raw.distinct()==raw)
                val mapper: (String)->String? = if (profile) AppearanceRules::canonicalProfileStatistic else AppearanceRules::canonicalHomeStatistic
                val canonical=raw.map { requireNotNull(mapper(it)) { "Invalid statistic id" } }
                require(canonical.distinct()==canonical && canonical.all { it in AppearanceRules.statistics })
                return canonical
            }
            fun layout(key:String, allowed:List<String>, legacy:List<CardLayout>, required:Boolean): List<CardLayout> {
                if (!a.has(key)) { require(!required); return legacy }
                val array=a.getJSONArray(key); require(array.length()<=allowed.size)
                val seen=mutableSetOf<String>()
                return (0 until array.length()).map { index ->
                    val row=a.getJSONArray(key).getJSONObject(index)
                    BackupJson.keys(row,setOf("id","width","minHeight"))
                    val id=row.getString("id"); require(id in allowed && seen.add(id))
                    CardLayout(id,
                        requireNotNull(CardWidth.from(row.getString("width"))) { "Invalid card width" },
                        requireNotNull(CardHeight.from(row.getString("minHeight"))) { "Invalid card height" })
                }
            }
            val accent=AppearanceRules.canonicalAccent(a.getString("accent"))
            val cards=AppearanceRules.canonicalCardStyle(a.getString("cards"))
            require(accent != null && accent in AppearanceRules.accents && cards != null)
            require(a.getString("density") in listOf("Compact","Comfortable") && a.getString("sort") in AppearanceRules.sorts)
            val homeSections=list("homeSections",AppearanceRules.home,true)
            val hiddenHome=list("hiddenHome",AppearanceRules.home).toSet()
            val profileSections=list("profileSections",AppearanceRules.profile,true)
            val hiddenProfile=list("hiddenProfile",AppearanceRules.profile).toSet()
            val metrics=statistics("metrics", profile=false, required=true)
            val profileMetrics=statistics("profileMetrics", profile=true, required=withProfileMetrics)
            val homeLayout=layout("homeLayout", AppearanceRules.homeCardIds,
                AppearanceRules.legacyHomeLayout(homeSections, hiddenHome), required=withHomeLayout)
            val profileLayout=layout("profileLayout", AppearanceRules.profileCardIds,
                AppearanceRules.legacyProfileLayout(profileSections, hiddenProfile), required=withProfileLayout)
            val unlocked=if(withUnlocks) {
                val array=a.getJSONArray("unlockedThemes");require(array.length()<=AppearanceRules.accents.size)
                val values=(0 until array.length()).map {array.getString(it)}
                require(values.distinct()==values)
                val canonical=values.map { AppearanceRules.canonicalAccent(it) }
                require(canonical.all { it != null && it in AppearanceRules.accents })
                (canonical.filterNotNull()+"Gold").toSet()
            } else (setOf("Gold")+requireNotNull(accent))
            return Appearance(
                accent=requireNotNull(accent), cards=requireNotNull(cards), homeSections=homeSections,
                hiddenHome=hiddenHome, metrics=metrics, profileMetrics=profileMetrics,
                profileSections=profileSections, hiddenProfile=hiddenProfile,
                density=a.getString("density"), sort=a.getString("sort"), unlockedThemes=unlocked,
                homeLayout=homeLayout, profileLayout=profileLayout,
            )
        }
        fun writeAppearance(p:android.content.SharedPreferences,a:Appearance) = AppearanceRules.write(p,a)
    }
}
