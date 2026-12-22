package com.vknxworks.homectrl.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.vknxworks.homectrl.data.ha.ApiError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Whether HomeCtrl is on screen, and whether Android lets it use the network. Android 15 and newer (and some
 * phone makers, with "background data" off) block the network for apps that aren't on screen and have no
 * foreground service: a request then fails as if the server's name couldn't be found. Work that the person
 * started (signing in) waits until HomeCtrl is in front again, and such a failure is explained as what it is.
 */
object Net {
    /** MainActivity is resumed (on screen, in front). */
    val resumed = MutableStateFlow(false)

    /** Android blocks HomeCtrl's network right now (background restriction, Data Saver, "background data" off). */
    val blocked = MutableStateFlow(false)

    /** A validated default network is there (Wi-Fi or mobile data that reaches the internet or the LAN). */
    val online = MutableStateFlow(true)

    /** The network in use (its handle): changes when the phone moves between Wi-Fi and mobile data, or to another Wi-Fi. */
    val network = MutableStateFlow(0L)

    private var cm: ConnectivityManager? = null

    fun start(context: Context) {
        val c = context.getSystemService(ConnectivityManager::class.java) ?: return
        cm = c
        runCatching {
            c.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    this@Net.network.value = network.networkHandle
                    online.value = true
                }

                override fun onLost(network: Network) {
                    online.value = false
                    blocked.value = false
                }

                override fun onBlockedStatusChanged(network: Network, isBlocked: Boolean) {
                    blocked.value = isBlocked
                }

                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    online.value = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                }
            })
        }
    }

    /** Data Saver is on and HomeCtrl isn't allowed to use data in the background. */
    fun dataSaverBlocks(): Boolean = cm?.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED

    /** A failure that looks like "server not found" but is Android blocking HomeCtrl's network. */
    fun isBlockedFailure(e: Throwable): Boolean {
        val a = ApiError.from(e)
        return a.unreachable && online.value && (blocked.value || (!resumed.value && dataSaverBlocks()))
    }

    /** Waits until HomeCtrl is in front again (returns at once when it is). */
    suspend fun awaitResumed() {
        resumed.first { it }
    }

    /** Waits (up to [ms]) for a network Android lets HomeCtrl use. */
    suspend fun awaitUsable(ms: Long = 15_000) {
        withTimeoutOrNull(ms) { kotlinx.coroutines.flow.combine(online, blocked) { o, b -> o && !b }.first { it } }
    }

    /** Android lets HomeCtrl use the network now (on screen, or not blocked, e.g. thanks to the background service). */
    val allowed = kotlinx.coroutines.flow.combine(resumed, blocked) { r, b -> r || !b }

    /**
     * Runs a request that can wait (a notification's button, a sensor report): now, and when it failed for a
     * network reason, once more as soon as Android lets HomeCtrl use the network again.
     */
    suspend fun <T> whenAllowed(block: suspend () -> T): T = try {
        block()
    } catch (e: ApiError) {
        if (!e.unreachable) throw e
        allowed.first { it }
        if (!resumed.value) awaitUsable()
        block()
    }

    /**
     * Runs a request the person is waiting for: only while HomeCtrl is in front, and once more when it failed
     * for a network reason (after the network is usable again).
     */
    suspend fun <T> inFront(block: suspend () -> T): T {
        awaitResumed()
        return try {
            block()
        } catch (e: ApiError) {
            if (!e.unreachable) throw e
            awaitResumed()
            awaitUsable()
            block()
        }
    }
}
