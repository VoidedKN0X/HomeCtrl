package com.vknxworks.homectrl

import android.content.Context
import com.vknxworks.homectrl.data.crypto.DataKeyStore
import com.vknxworks.homectrl.data.crypto.KeystoreWrapper
import com.vknxworks.homectrl.data.ha.Hub
import com.vknxworks.homectrl.data.ha.Lovelace
import com.vknxworks.homectrl.data.ha.Sealer
import com.vknxworks.homectrl.data.ha.Server
import com.vknxworks.homectrl.data.ha.ServerStore
import com.vknxworks.homectrl.data.lock.LockVault
import com.vknxworks.homectrl.data.settings.SettingsRepository
import com.vknxworks.homectrl.notify.Background
import com.vknxworks.homectrl.ui.lock.AppLock
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Manual dependency container; one per process. */
class AppContainer(val context: Context) {
    /** Work that outlives a screen. A failure there must never close the app, so it's dropped here instead. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, _ -> })

    val settings = SettingsRepository(context, appScope)

    /** The key personal data is sealed with at rest (Android Keystore). Slow the first time: off the main thread. */
    private val dataKeys = DataKeyStore(context.filesDir, KeystoreWrapper("homectrl_data_at_rest"))

    fun dataKey(): ByteArray? = dataKeys.get(create = true)

    /** The app lock's PIN and fingerprint key (the shared Ctrl series lock). */
    val vault = LockVault(context, "homectrl")

    private val sealer = object : Sealer {
        override val lockEnabled: Boolean get() = vault.enabled
        override fun lockSeal(plain: String): String? = vault.seal(plain)
        override fun lockOpen(sealed: String): String? = vault.open(sealed)
        override fun isLockSealed(v: String): Boolean = LockVault.isSealed(v)
        override fun dataKey(): ByteArray? = this@AppContainer.dataKey()
    }

    /** Your Home Assistant servers (servers.json, secrets sealed). */
    val servers = ServerStore(context.filesDir, sealer)

    /** The server the screen shows: the chosen one, or the first. */
    fun activeServer(): Server? {
        val want = settings.settings.value.activeServer
        val l = servers.list()
        return l.firstOrNull { it.id == want } ?: l.firstOrNull()
    }

    val hub = Hub(servers, appScope) { activeServer()?.id.orEmpty() }

    val lovelace = Lovelace(context.filesDir) { dataKey() }

    val background = Background(this)

    /** Pictures fetched for showing (camera snapshots, artwork); removed when the app locks. */
    val cacheDir: File get() = File(context.cacheDir, "pictures")

    fun setActive(id: String) {
        appScope.launch { settings.update { it.copy(activeServer = id) } }
    }

    /** Turns the app lock on with [pin]; sign-ins of servers without background work are sealed with it. */
    suspend fun enableLock(pin: String) {
        AppLock.markUnlocked()
        withContext(Dispatchers.Default) {
            vault.setUp(pin)
            runCatching { servers.resealAll() }
        }
    }

    /** Turns the app lock off (after the PIN was confirmed): everything goes back to the data key. */
    fun disableLock() {
        runCatching { servers.unsealAll() }
        vault.disable()
        hub.restartAll()
    }

    /** A server's background settings changed: reseal its secrets the way they should be now, and apply. */
    fun backgroundChanged() {
        appScope.launch {
            if (vault.isOpen || !vault.enabled) runCatching { servers.resealAll() }
            background.apply()
        }
    }

    /**
     * "Forgot PIN?": the PIN can't be recovered, and it encrypts your sign-in, so every server and its sign-in
     * are removed from this phone and the lock turned off. Nothing changes in Home Assistant itself.
     */
    suspend fun forgetEverything() {
        for (s in servers.list()) forgetServerData(s.id)
        servers.removeAll()
        lovelace.forgetAll()
        vault.disable()
        AppLock.markUnlocked()
        background.apply()
    }

    /** After a server is removed: its connection, dashboards, notifications and pictures go. */
    fun forgetServerData(id: String) {
        hub.forget(id)
        lovelace.forget(id)
        background.forgetServer(id)
        hub.forgetSessions()
        cacheDir.deleteRecursively()
    }

    fun onLocked() {
        vault.close()
        // With sealed tokens the connections stop (they can't read them).
        if (servers.list().any { LockVault.isSealed(it.secret) }) hub.restartAll()
        cacheDir.deleteRecursively()
    }

    fun onUnlocked() {
        AppLock.markUnlocked()
        hub.restartAll()
        appScope.launch { background.apply() }
    }

    init {
        AppLock.onLocked = { onLocked() }
    }
}

val Context.container: AppContainer
    get() = (applicationContext as HomeCtrlApp).container
