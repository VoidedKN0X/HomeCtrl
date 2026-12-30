package com.vknxworks.homectrl

import android.content.Context
import com.vknxworks.homectrl.data.crypto.DataKeyStore
import com.vknxworks.homectrl.data.crypto.KeystoreWrapper
import com.vknxworks.homectrl.data.crypto.openSealed
import com.vknxworks.homectrl.data.crypto.sealNew
import com.vknxworks.homectrl.data.ha.Hub
import com.vknxworks.homectrl.data.ha.Rest
import com.vknxworks.homectrl.data.ha.Sealer
import com.vknxworks.homectrl.data.ha.Server
import com.vknxworks.homectrl.data.ha.ServerStore
import com.vknxworks.homectrl.data.lock.LockVault
import com.vknxworks.homectrl.data.lock.SealNow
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
    val dataKeys = DataKeyStore(context.filesDir, KeystoreWrapper("homectrl_data_at_rest"))


    /** The app lock's PIN and fingerprint key (the shared Ctrl series lock). */
    val vault = LockVault(context, "homectrl")

    /** Whether a sign-in that is written now may be sealed with the lock: not while it is being turned off. */
    private val sealNow = SealNow { vault.enabled }

    private val sealer = object : Sealer {
        override val lockEnabled: Boolean get() = vault.enabled
        override val sealNow: Boolean get() = this@AppContainer.sealNow()
        override fun lockSeal(plain: String): String? = vault.seal(plain)
        override fun lockOpen(sealed: String): String? = vault.open(sealed)
        override fun isLockSealed(v: String): Boolean = LockVault.isSealed(v)
        override val lockOpened: Boolean get() = vault.isOpen
        override fun dataSeal(plain: ByteArray): ByteArray? = dataKeys.sealNew(plain)
        override fun dataOpen(sealed: ByteArray): ByteArray? = dataKeys.openSealed(sealed)
        override val dataBusy: Boolean get() = dataKeys.state == DataKeyStore.State.BUSY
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

    val background = Background(this)

    /** The web view that shows Home Assistant's own pages. */
    val web = com.vknxworks.homectrl.ui.web.WebHost(this)

    /** What HomeCtrl 0.1 kept of dashboards and pictures: Home Assistant's own pages replace them. Removed once. */
    private fun dropOldCaches() {
        runCatching { File(context.filesDir, "dashboards").deleteRecursively() }
        runCatching { File(context.cacheDir, "pictures").deleteRecursively() }
    }

    fun setActive(id: String) {
        appScope.launch { settings.update { it.copy(activeServer = id) } }
    }

    /** Turns the app lock on with [pin]; sign-ins of servers without background work are sealed with it. */
    suspend fun enableLock(pin: String) {
        AppLock.markUnlocked()
        withContext(Dispatchers.Default) {
            vault.setUp(pin)
            // The PIN counts from here on; a sign-in that couldn't be resealed now is at the next unlock.
            servers.resealAll()
        }
        com.vknxworks.homectrl.notify.FavouritesWidget.changed(context)
    }

    /** Turns the app lock off (after the PIN was confirmed): everything goes back to the data key. Throws, still on, when it can't or the app locked. */
    suspend fun disableLock() {
        withContext(Dispatchers.Default) {
            sealNow.turnOff(vault, sealAgain = { servers.resealAll() }) { servers.unsealAll() }
        }
        hub.restartAll()
        com.vknxworks.homectrl.notify.FavouritesWidget.changed(context)
    }

    /** A server's background settings changed: reseal its secrets the way they should be now, and apply. */
    fun backgroundChanged() {
        appScope.launch {
            if (vault.isOpen || !vault.enabled) servers.resealAll()
            background.apply()
        }
    }

    /**
     * The key behind the PIN can't be used any more and the fingerprint doesn't open the lock either. Your servers and
     * settings stay. The sign-in of a server that does nothing in the background was sealed with that lock: HomeCtrl
     * asks you to sign in again there. The old lock stays until [pin] is saved, so cut off before that, this can be
     * done again.
     */
    suspend fun replaceLostLock(pin: String): Unit = withContext(Dispatchers.Default) { vault.setUp(pin) }

    /**
     * "Forgot PIN?": the PIN can't be recovered, and it encrypts your sign-in, so every server and its sign-in
     * are removed from this phone and the lock turned off. Nothing changes in Home Assistant itself.
     */
    suspend fun forgetEverything() {
        val ids = servers.list().map { it.id }
        // The lock only goes once the sign-ins behind it are gone.
        if (!servers.removeAll()) {
            sayNotDeleted()
            return
        }
        ids.forEach { runCatching { forgetServerData(it) } }
        // The sign-ins are gone all the same; it can be done again for the lock alone.
        if (runCatching { vault.disable() }.isFailure) {
            say(R.string.lock_off_failed)
            return
        }
        AppLock.markUnlocked()
        background.apply()
        com.vknxworks.homectrl.notify.FavouritesWidget.changed(context)
    }

    /** After a server is removed: its connection, dashboards, notifications and pictures go. */
    fun forgetServerData(id: String) {
        hub.forget(id)
        background.forgetServer(id)
        hub.forgetSessions()
        web.forget(id)
        com.vknxworks.homectrl.notify.EntityTileService.Chosen.forget(context, id)
    }

    /**
     * Signs out of a server ([remove]: and forgets it): the sign-in is revoked at Home Assistant when it can be
     * reached, and everything its pages stored on this phone is deleted. False, after saying so: the sign-in is still there.
     */
    suspend fun signOut(id: String, remove: Boolean): Boolean {
        val tk = runCatching { servers.tokens(id) }.getOrNull()
        val session = hub.session(id)
        // On the phone first: when that doesn't work nothing has changed, and the sign-in isn't ended behind your back.
        if (!(if (remove) servers.remove(id) else servers.signOut(id))) {
            sayNotDeleted()
            return false
        }
        forgetServerData(id)
        backgroundChanged()
        com.vknxworks.homectrl.notify.FavouritesWidget.changed(context)
        // Without an answer you're still signed out here.
        if (tk != null && session != null && tk.refreshToken.isNotEmpty()) runCatching { session.connect(); Rest.revoke(session, tk.refreshToken) }
        return true
    }

    private suspend fun sayNotDeleted() = say(R.string.sign_in_not_deleted)

    private suspend fun say(text: Int) = withContext(Dispatchers.Main) {
        android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_LONG).show()
    }

    fun onLocked() {
        vault.close()
        // With sealed tokens the connections stop (they can't read them).
        if (servers.list().any { LockVault.isSealed(it.secret) }) hub.restartAll()
    }

    fun onUnlocked() {
        AppLock.markUnlocked()
        hub.restartAll()
        web.onUnlocked()
        appScope.launch {
            servers.resealAll()
            background.apply()
        }
    }

    init {
        appScope.launch(Dispatchers.IO) { dropOldCaches() }
        AppLock.onLocked = { onLocked() }
    }
}

val Context.container: AppContainer
    get() = (applicationContext as HomeCtrlApp).container
