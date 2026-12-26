package com.vknxworks.homectrl.data.settings

import android.content.Context
import androidx.annotation.StringRes
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.data.JsonFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import java.io.File
import java.io.IOException

/** Only for [SettingsRepository.safe]: nothing else reads or writes it. */
private val Context.appDataStore: DataStore<Preferences> by preferencesDataStore(name = "homectrl")

/** How long HomeCtrl can be in the background before the app lock asks again (-1: only after a restart). */
enum class LockTimeout(@StringRes val label: Int, val millis: Long) {
    IMMEDIATELY(R.string.lock_again_immediately, 0L),
    MINUTE_1(R.string.lock_again_1m, 60_000L),
    MINUTES_5(R.string.lock_again_5m, 5 * 60_000L),
    MINUTES_15(R.string.lock_again_15m, 15 * 60_000L),
    HOUR_1(R.string.lock_again_1h, 60 * 60_000L),
    RESTART(R.string.lock_again_restart, -1L),
}

/** HomeCtrl's settings, the same as HomeCtrl for Linux's settings.json (nothing secret: tokens are in servers.json, sealed). */
data class AppSettings(
    /** App lock: when it asks again after HomeCtrl was in the background. */
    val lockTimeout: LockTimeout = LockTimeout.IMMEDIATELY,
    /** With the app lock on, notifications leave out names and messages. */
    val privateNotifications: Boolean = true,
    /** "Hide in screenshots": FLAG_SECURE on the app's windows. */
    val hideScreenshots: Boolean = false,
    /** "Hide in recent apps": the Recents view shows a blank card. */
    val hideRecents: Boolean = false,
    /** The server the screen shows. */
    val activeServer: String = "",
    /** HomeCtrl's own layout: area filter ("" all, "fav" favourites, or an area id). */
    val homeFilter: String = "",
    /** Assist: the conversation agent ("" = Home Assistant's default). */
    val assistAgent: String = "",
    /** Activity: how many hours back. */
    val logbookHours: Int = 24,
    /** History graphs: hours shown. */
    val historyHours: Int = 24,
    /** The entities on the History page. */
    val historyEntities: List<String> = emptyList(),
    /** Home shows the dashboards made in Home Assistant instead of HomeCtrl's own layout. */
    val useDashboards: Boolean = true,
    /** The dashboard Home starts with, per server id: url_path, "" for the default one, "#entities" for HomeCtrl's own layout. */
    val startDashboards: Map<String, String> = emptyMap(),
    /** Hidden, configuration and diagnostic entities are shown too. */
    val showHidden: Boolean = false,
    /** "Run in the background": notifications and sensors keep going after HomeCtrl leaves the screen. */
    val runInBackground: Boolean = true,
)

class SettingsRepository(private val context: Context, scope: CoroutineScope) {
    private object K {
        val lockTimeout = stringPreferencesKey("lock_timeout")
        val privateNotifications = booleanPreferencesKey("private_notifications")
        val hideScreenshots = booleanPreferencesKey("hide_screenshots")
        val hideRecents = booleanPreferencesKey("hide_recents")
        val activeServer = stringPreferencesKey("active_server")
        val homeFilter = stringPreferencesKey("home_filter")
        val assistAgent = stringPreferencesKey("assist_agent")
        val logbookHours = intPreferencesKey("logbook_hours")
        val historyHours = intPreferencesKey("history_hours")
        val historyEntities = stringPreferencesKey("history_entities")
        val useDashboards = booleanPreferencesKey("use_dashboards")
        val startDashboards = stringPreferencesKey("start_dashboards")
        val showHidden = booleanPreferencesKey("show_hidden")
        val runInBackground = booleanPreferencesKey("run_in_background")
    }

    private val mapSer = MapSerializer(String.serializer(), String.serializer())
    private val listSer = ListSerializer(String.serializer())

    /** The saved settings; while they can't be read, the defaults with everything that hides something on. */
    val safe = SafePrefs(context.appDataStore, File(context.filesDir, "datastore/homectrl.preferences_pb")) {
        it[K.hideScreenshots] = true
        it[K.hideRecents] = true
    }

    private val prefs: Flow<Preferences> = safe.dataOrCautious

    private val current = MutableStateFlow(safe.cautious.toSettings())
    private val read = MutableStateFlow(false)

    val settings: StateFlow<AppSettings> = current
    val loaded: StateFlow<Boolean> = read

    init {
        scope.launch {
            prefs.map { it.toSettings() }.collect { s ->
                current.value = s
                read.value = true
            }
        }
    }

    /** The saved settings, waiting for them to be read (background work started before the screen). */
    suspend fun current(): AppSettings = prefs.first().toSettings()

    /** The saved settings for a settings file; null while they can't be read. See [SafePrefs.own]. */
    suspend fun ownOrNull(): AppSettings? = safe.own()?.toSettings()

    private fun Preferences.toSettings() = AppSettings(
        lockTimeout = LockTimeout.entries.firstOrNull { it.name == this[K.lockTimeout] } ?: LockTimeout.IMMEDIATELY,
        privateNotifications = this[K.privateNotifications] ?: true,
        hideScreenshots = this[K.hideScreenshots] ?: false,
        hideRecents = this[K.hideRecents] ?: false,
        activeServer = this[K.activeServer] ?: "",
        homeFilter = this[K.homeFilter] ?: "",
        assistAgent = this[K.assistAgent] ?: "",
        logbookHours = (this[K.logbookHours] ?: 24).coerceIn(1, 24 * 7),
        historyHours = (this[K.historyHours] ?: 24).coerceIn(1, 24 * 7),
        historyEntities = this[K.historyEntities]?.let { runCatching { JsonFormat.decodeFromString(listSer, it) }.getOrNull() } ?: emptyList(),
        useDashboards = this[K.useDashboards] ?: true,
        startDashboards = this[K.startDashboards]?.let { runCatching { JsonFormat.decodeFromString(mapSer, it) }.getOrNull() } ?: emptyMap(),
        showHidden = this[K.showHidden] ?: false,
        runInBackground = this[K.runInBackground] ?: true,
    )

    private val _notSaved = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** A change that couldn't be saved although the settings can be read: the app says so ([com.vknxworks.homectrl.ui.components.NotSavedNotice]). */
    val notSaved: SharedFlow<Unit> = _notSaved

    /** Saves a change. If the phone's storage fails, the change is dropped instead of closing the app, and this is false. */
    suspend fun update(transform: (AppSettings) -> AppSettings): Boolean {
        return try {
            safe.edit { p ->
                val s = transform(p.toSettings())
                p[K.lockTimeout] = s.lockTimeout.name
                p[K.privateNotifications] = s.privateNotifications
                p[K.hideScreenshots] = s.hideScreenshots
                p[K.hideRecents] = s.hideRecents
                p[K.activeServer] = s.activeServer
                p[K.homeFilter] = s.homeFilter
                p[K.assistAgent] = s.assistAgent
                p[K.logbookHours] = s.logbookHours.coerceIn(1, 24 * 7)
                p[K.historyHours] = s.historyHours.coerceIn(1, 24 * 7)
                p[K.historyEntities] = JsonFormat.encodeToString(listSer, s.historyEntities)
                p[K.useDashboards] = s.useDashboards
                p[K.startDashboards] = JsonFormat.encodeToString(mapSer, s.startDashboards)
                p[K.showHidden] = s.showHidden
                p[K.runInBackground] = s.runInBackground
            }
            true
        } catch (e: IOException) {
            if (!safe.unreadable.value) _notSaved.tryEmit(Unit)
            // The settings stay as they were.
            false
        }
    }
}
