package com.lockout.app.domain

import com.lockout.app.data.db.AppGroupEntity
import com.lockout.app.data.db.AppGroupMemberCrossRef
import com.lockout.app.data.db.AppRuleEntity
import com.lockout.app.data.db.LockOutDatabase
import com.lockout.app.data.prefs.AppPrefs
import com.lockout.app.data.prefs.CardBorderStyle
import com.lockout.app.data.prefs.CardCornerStyle
import com.lockout.app.data.prefs.ThemeMode
import com.lockout.app.data.prefs.ThemePreset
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
            put("themePreset", prefs.themePreset.name)
            put("cardBorderStyle", prefs.cardBorderStyle.name)
            put("cardCornerStyle", prefs.cardCornerStyle.name)
            put("use24HourClock", prefs.use24HourClock)
            put("showAutoReduceOption", prefs.showAutoReduceOption)
            put("dailyGoalMinutes", prefs.dailyGoalMinutes)
            put("pauseBeforeOpenEnabled", prefs.pauseBeforeOpenEnabled)
            put("pauseDurationSeconds", prefs.pauseDurationSeconds)
            put("askWhyEnabled", prefs.askWhyEnabled)
            put("protectionCheckEnabled", prefs.protectionCheckEnabled)
            put("morningLockEnabled", prefs.morningLockEnabled)
            put("morningLockMinutes", prefs.morningLockMinutes)
            put("totalDailyBudgetMinutes", prefs.totalDailyBudgetMinutes)
            put("growingPauseEnabled", prefs.growingPauseEnabled)
            put("pickYourTimeEnabled", prefs.pickYourTimeEnabled)
            put("newAppQuarantineEnabled", prefs.newAppQuarantineEnabled)
            put("grayscaleNearLimitEnabled", prefs.grayscaleNearLimitEnabled)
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
                put("autoReduceEnabled", r.autoReduceEnabled)
                put("autoReduceStepMinutes", r.autoReduceStepMinutes)
                put("autoReduceFrequency", r.autoReduceFrequency)
                put("autoReduceMinMinutes", r.autoReduceMinMinutes)
                put("autoReduceNextEpochDay", r.autoReduceNextEpochDay ?: JSONObject.NULL)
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
                put("autoReduceEnabled", g.autoReduceEnabled)
                put("autoReduceStepMinutes", g.autoReduceStepMinutes)
                put("autoReduceFrequency", g.autoReduceFrequency)
                put("autoReduceMinMinutes", g.autoReduceMinMinutes)
                put("autoReduceNextEpochDay", g.autoReduceNextEpochDay ?: JSONObject.NULL)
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
                            isEnabled = o.optBoolean("isEnabled", true),
                            autoReduceEnabled = o.optBoolean("autoReduceEnabled", false),
                            autoReduceStepMinutes = o.optInt("autoReduceStepMinutes", 5),
                            autoReduceFrequency = o.optString("autoReduceFrequency", "WEEKLY"),
                            autoReduceMinMinutes = o.optInt("autoReduceMinMinutes", 15),
                            autoReduceNextEpochDay = if (o.has("autoReduceNextEpochDay") && !o.isNull("autoReduceNextEpochDay")) o.getLong("autoReduceNextEpochDay") else null
                        )
                    )
                }

                // Parse & validate ALL groups before modifying the database
                val groupsArr = root.getJSONArray("groups")
                val parsedGroups = mutableListOf<Pair<AppGroupEntity, List<String>>>()
                for (i in 0 until groupsArr.length()) {
                    val gObj = groupsArr.getJSONObject(i)
                    val group = AppGroupEntity(
                        name = gObj.getString("name"),
                        sharedDailyLimitMinutes = gObj.getInt("sharedDailyLimitMinutes"),
                        isEnabled = gObj.optBoolean("isEnabled", true),
                        autoReduceEnabled = gObj.optBoolean("autoReduceEnabled", false),
                        autoReduceStepMinutes = gObj.optInt("autoReduceStepMinutes", 5),
                        autoReduceFrequency = gObj.optString("autoReduceFrequency", "WEEKLY"),
                        autoReduceMinMinutes = gObj.optInt("autoReduceMinMinutes", 15),
                        autoReduceNextEpochDay = if (gObj.has("autoReduceNextEpochDay") && !gObj.isNull("autoReduceNextEpochDay")) gObj.getLong("autoReduceNextEpochDay") else null
                    )
                    val membersArr = gObj.getJSONArray("members")
                    val members = (0 until membersArr.length()).map { membersArr.getString(it) }
                    parsedGroups.add(group to members)
                }

                // Only apply settings & DB writes after full JSON validation succeeds
                prefs.settingsDayOfWeek = DayOfWeek.valueOf(settings.getString("settingsDayOfWeek"))
                prefs.bedtimeEnabled = settings.getBoolean("bedtimeEnabled")
                prefs.bedtimeStartMinute = settings.getInt("bedtimeStartMinute")
                prefs.bedtimeEndMinute = settings.getInt("bedtimeEndMinute")
                prefs.autoLimitsEnabled = settings.getBoolean("autoLimitsEnabled")
                prefs.autoLimitCutPercent = settings.getInt("autoLimitCutPercent")
                prefs.themeMode = ThemeMode.valueOf(settings.optString("themeMode", ThemeMode.SYSTEM.name))
                prefs.useMaterialYou = settings.optBoolean("useMaterialYou", false)
                prefs.accentColorArgb = settings.optLong("accentColorArgb", 0xFFC8FF4DL)
                prefs.themePreset = runCatching {
                    ThemePreset.valueOf(settings.optString("themePreset", ThemePreset.ELECTRIC_LIME.name))
                }.getOrDefault(ThemePreset.ELECTRIC_LIME)
                prefs.cardBorderStyle = runCatching {
                    CardBorderStyle.valueOf(settings.optString("cardBorderStyle", CardBorderStyle.HAIRLINE.name))
                }.getOrDefault(CardBorderStyle.HAIRLINE)
                prefs.cardCornerStyle = runCatching {
                    CardCornerStyle.valueOf(settings.optString("cardCornerStyle", CardCornerStyle.STANDARD.name))
                }.getOrDefault(CardCornerStyle.STANDARD)
                prefs.use24HourClock = settings.optBoolean("use24HourClock", false)
                if (settings.has("showAutoReduceOption")) {
                    prefs.showAutoReduceOption = settings.optBoolean("showAutoReduceOption", false)
                }
                if (settings.has("dailyGoalMinutes")) {
                    prefs.dailyGoalMinutes = settings.optInt("dailyGoalMinutes", 0)
                }
                prefs.pauseBeforeOpenEnabled = settings.optBoolean("pauseBeforeOpenEnabled", false)
                prefs.pauseDurationSeconds = settings.optInt("pauseDurationSeconds", 6)
                prefs.askWhyEnabled = settings.optBoolean("askWhyEnabled", false)
                prefs.protectionCheckEnabled = settings.optBoolean("protectionCheckEnabled", true)
                if (settings.has("morningLockEnabled")) {
                    prefs.morningLockEnabled = settings.optBoolean("morningLockEnabled", false)
                }
                if (settings.has("morningLockMinutes")) {
                    prefs.morningLockMinutes = settings.optInt("morningLockMinutes", 45)
                }
                if (settings.has("totalDailyBudgetMinutes")) {
                    prefs.totalDailyBudgetMinutes = settings.optInt("totalDailyBudgetMinutes", 0)
                }
                if (settings.has("growingPauseEnabled")) {
                    prefs.growingPauseEnabled = settings.optBoolean("growingPauseEnabled", false)
                }
                if (settings.has("pickYourTimeEnabled")) {
                    prefs.pickYourTimeEnabled = settings.optBoolean("pickYourTimeEnabled", false)
                }
                if (settings.has("newAppQuarantineEnabled")) {
                    prefs.newAppQuarantineEnabled = settings.optBoolean("newAppQuarantineEnabled", false)
                }
                if (settings.has("grayscaleNearLimitEnabled")) {
                    prefs.grayscaleNearLimitEnabled = settings.optBoolean("grayscaleNearLimitEnabled", false)
                }

                db.pendingChangeDao().clearAllRuleChanges()
                db.pendingChangeDao().clearAllGroupChanges()
                db.appRuleDao().deleteAll()
                db.appRuleDao().upsertAll(importedRules)

                db.appGroupDao().deleteAllMembers()
                db.appGroupDao().deleteAllGroups()
                for ((group, members) in parsedGroups) {
                    val newId = db.appGroupDao().upsertGroup(group)
                    for (pkg in members) {
                        db.appGroupDao().upsertMember(AppGroupMemberCrossRef(groupId = newId, packageName = pkg))
                    }
                }
            }
        }
}
