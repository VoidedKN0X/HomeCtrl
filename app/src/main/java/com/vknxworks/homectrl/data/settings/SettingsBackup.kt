package com.vknxworks.homectrl.data.settings

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * A HomeCtrl settings file ("homectrl-settings", v1): Home, look and privacy switches. Never servers, sign-ins,
 * tokens, the PIN or keys: a server is added by signing in on each phone. Every field is optional, so files from
 * older or newer versions restore what they can, and privacy settings only get stricter.
 */
@Serializable
data class SettingsBackup(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val appVersion: String? = null,
    val createdAt: String? = null,
    val useDashboards: Boolean? = null,
    val showHidden: Boolean? = null,
    val runInBackground: Boolean? = null,
    val logbookHours: Int? = null,
    val historyHours: Int? = null,
    /** Restoring can only make it sooner. */
    val lockTimeout: String? = null,
    /** Restoring can only turn these on, never off. */
    val privateNotifications: Boolean? = null,
    val hideScreenshots: Boolean? = null,
    val hideRecents: Boolean? = null,
    val wallpaperColour: Boolean? = null,
    val reduceTransparency: Boolean? = null,
) {
    companion object {
        const val FORMAT = "homectrl-settings"
        const val VERSION = 1
    }
}

class BackupFormatException(val newer: Boolean) : Exception()

object SettingsBackups {
    const val MAX_BYTES = 256 * 1024

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun from(s: AppSettings, wallpaperColour: Boolean, reduceTransparency: Boolean, appVersion: String, now: String) = SettingsBackup(
        appVersion = appVersion,
        createdAt = now,
        useDashboards = s.useDashboards,
        showHidden = s.showHidden,
        runInBackground = s.runInBackground,
        logbookHours = s.logbookHours,
        historyHours = s.historyHours,
        lockTimeout = s.lockTimeout.name,
        privateNotifications = s.privateNotifications,
        hideScreenshots = s.hideScreenshots,
        hideRecents = s.hideRecents,
        wallpaperColour = wallpaperColour,
        reduceTransparency = reduceTransparency,
    )

    fun export(b: SettingsBackup): String = json.encodeToString(SettingsBackup.serializer(), b)

    fun parse(text: String): SettingsBackup {
        // The format has to be in the file itself, not just the default of a missing field.
        val format = runCatching { (json.parseToJsonElement(text) as? JsonObject)?.get("format")?.jsonPrimitive?.contentOrNull }.getOrNull()
        if (format != SettingsBackup.FORMAT) throw BackupFormatException(newer = false)
        val b = runCatching { json.decodeFromString(SettingsBackup.serializer(), text) }.getOrNull()
            ?: throw BackupFormatException(newer = false)
        return check(b)
    }

    fun check(b: SettingsBackup): SettingsBackup {
        if (b.format != SettingsBackup.FORMAT) throw BackupFormatException(newer = false)
        if (b.version > SettingsBackup.VERSION) throw BackupFormatException(newer = true)
        return b
    }

    /**
     * [b] applied to [cur]: Home settings are replaced (anything unknown stays as it is); privacy only gets
     * stricter: "Lock again" sooner, never later; private notifications and the hide switches on, never off.
     */
    fun apply(b: SettingsBackup, cur: AppSettings): AppSettings {
        val lock = LockTimeout.entries.firstOrNull { it.name == b.lockTimeout }
        return cur.copy(
            useDashboards = b.useDashboards ?: cur.useDashboards,
            showHidden = b.showHidden ?: cur.showHidden,
            runInBackground = b.runInBackground ?: cur.runInBackground,
            logbookHours = b.logbookHours?.takeIf { it in 1..168 } ?: cur.logbookHours,
            historyHours = b.historyHours?.takeIf { it in 1..168 } ?: cur.historyHours,
            lockTimeout = if (lock != null && lock.ordinal <= cur.lockTimeout.ordinal) lock else cur.lockTimeout,
            privateNotifications = cur.privateNotifications || b.privateNotifications == true,
            hideScreenshots = cur.hideScreenshots || b.hideScreenshots == true,
            hideRecents = cur.hideRecents || b.hideRecents == true,
        )
    }
}
