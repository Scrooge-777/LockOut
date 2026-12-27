package com.lockout.app.domain

import com.lockout.app.data.db.AppGroupEntity
import com.lockout.app.data.db.AppGroupMemberCrossRef
import com.lockout.app.data.db.AppRuleEntity
import com.lockout.app.data.db.LockOutDatabase
import com.lockout.app.data.prefs.AppPrefs
import com.lockout.app.data.prefs.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek

object BackupManager {
    private const val SCHEMA_VERSION = 1

    suspend fun exportJson(db: LockOutDatabase, prefs: AppPrefs): String = withContext(Dispatchers.IO) {
        val root = JSONObject()
        root.put("schemaVersion", SCHEMA_VERSION)
        root.put("exportedAtMs", System.currentTimeMillis())

        val settingsObj = JSONObject().apply {
            put("settingsDayOfWeek", prefs.settingsDayOfWeek.name)
            put("bedtimeEnabled", prefs.bedtimeEnabled)
            put("bedtimeStartMinute", prefs.bedtimeStartMinute)
            put("bedtimeEndMinute", prefs.bedtimeEndMinute)
            put("autoLimitsEnabled", prefs.autoLimitsEnabled)
            put("autoLimitCutPercent", prefs.autoLimitCutPercent)
            put("themeMode", prefs.themeMode.name)
            put("useMaterialYou", prefs.useMaterialYou)
            put("accentColorArgb", prefs.accentColorArgb)
            put("pauseBeforeOpenEnabled", prefs.pauseBeforeOpenEnabled)
            put("pauseDurationSeconds", prefs.pauseDurationSeconds)
            put("askWhyEnabled", prefs.askWhyEnabled)
            put("protectionCheckEnabled", prefs.protectionCheckEnabled)
        }
        root.put("settings", settingsObj)

        val rulesArr = JSONArray()
        for (r in db.appRuleDao().getAll()) {
            rulesArr.put(JSONObject().apply {
                put("packageName", r.packageName)
                put("appLabel", r.appLabel)
                put("dailyLimitMinutes", r.dailyLimitMinutes ?: JSONObject.NULL)
                put("dailyOpenLimit", r.dailyOpenLimit ?: JSONObject.NULL)
                put("sessionLimitMinutes", r.sessionLimitMinutes ?: JSONObject.NULL)
                put("sessionCooldownMinutes", r.sessionCooldownMinutes ?: JSONObject.NULL)
                put("bedtimeEnabled", r.bedtimeEnabled)
                put("blockedDomainsCsv", r.blockedDomainsCsv)
                put("isEnabled", r.isEnabled)
            })
        }
        root.put("rules", rulesArr)

        val groupsArr = JSONArray()
        val members = db.appGroupDao().getAllMembers().groupBy { it.groupId }
        for (g in db.appGroupDao().getGroups()) {
            val memberPkgs = JSONArray()
            members[g.groupId].orEmpty().forEach { memberPkgs.put(it.packageName) }
            groupsArr.put(JSONObject().apply {
                put("name", g.name)
                put("sharedDailyLimitMinutes", g.sharedDailyLimitMinutes)
                put("isEnabled", g.isEnabled)
                put("members", memberPkgs)
            })
        }
        root.put("groups", groupsArr)

        root.toString(2)
    }

    suspend fun importJson(jsonText: String, db: LockOutDatabase, prefs: AppPrefs): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val root = JSONObject(jsonText)
                val version = root.optInt("schemaVersion", -1)
                require(version == SCHEMA_VERSION) { "Unsupported backup version: $version" }

                val settings = root.getJSONObject("settings")
                prefs.settingsDayOfWeek = DayOfWeek.valueOf(settings.getString("settingsDayOfWeek"))
                prefs.bedtimeEnabled = settings.getBoolean("bedtimeEnabled")
                prefs.bedtimeStartMinute = settings.getInt("bedtimeStartMinute")
                prefs.bedtimeEndMinute = settings.getInt("bedtimeEndMinute")
                prefs.autoLimitsEnabled = settings.getBoolean("autoLimitsEnabled")
                prefs.autoLimitCutPercent = settings.getInt("autoLimitCutPercent")
                prefs.themeMode = ThemeMode.valueOf(settings.optString("themeMode", ThemeMode.SYSTEM.name))
                prefs.useMaterialYou = settings.optBoolean("useMaterialYou", false)
                prefs.accentColorArgb = settings.optLong("accentColorArgb", 0xFFC8FF4DL)
                prefs.pauseBeforeOpenEnabled = settings.optBoolean("pauseBeforeOpenEnabled", false)
                prefs.pauseDurationSeconds = settings.optInt("pauseDurationSeconds", 6)
                prefs.askWhyEnabled = settings.optBoolean("askWhyEnabled", false)
                prefs.protectionCheckEnabled = settings.optBoolean("protectionCheckEnabled", true)

                val rulesArr = root.getJSONArray("rules")
                val importedRules = mutableListOf<AppRuleEntity>()
                for (i in 0 until rulesArr.length()) {
                    val o = rulesArr.getJSONObject(i)
                    importedRules.add(
                        AppRuleEntity(
                            packageName = o.getString("packageName"),
                            appLabel = o.getString("appLabel"),
                            dailyLimitMinutes = if (o.isNull("dailyLimitMinutes")) null else o.getInt("dailyLimitMinutes"),
                            dailyOpenLimit = if (o.isNull("dailyOpenLimit")) null else o.getInt("dailyOpenLimit"),
                            sessionLimitMinutes = if (o.isNull("sessionLimitMinutes")) null else o.getInt("sessionLimitMinutes"),
                            sessionCooldownMinutes = if (o.isNull("sessionCooldownMinutes")) null else o.getInt("sessionCooldownMinutes"),
                            bedtimeEnabled = o.optBoolean("bedtimeEnabled", false),
                            blockedDomainsCsv = o.optString("blockedDomainsCsv", ""),
                            isEnabled = o.optBoolean("isEnabled", true)
                        )
                    )
                }

                db.appRuleDao().deleteAll()
                db.appRuleDao().upsertAll(importedRules)

                db.appGroupDao().deleteAllMembers()
                db.appGroupDao().deleteAllGroups()
                val groupsArr = root.getJSONArray("groups")
                for (i in 0 until groupsArr.length()) {
                    val gObj = groupsArr.getJSONObject(i)
                    val newId = db.appGroupDao().upsertGroup(
                        AppGroupEntity(
                            name = gObj.getString("name"),
                            sharedDailyLimitMinutes = gObj.getInt("sharedDailyLimitMinutes"),
                            isEnabled = gObj.optBoolean("isEnabled", true)
                        )
                    )
                    val membersArr = gObj.getJSONArray("members")
                    for (j in 0 until membersArr.length()) {
                        db.appGroupDao().upsertMember(
                            AppGroupMemberCrossRef(
                                groupId = newId,
                                packageName = membersArr.getString(j)
                            )
                        )
                    }
                }
            }
        }
}
