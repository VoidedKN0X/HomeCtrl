package com.vknxworks.homectrl.data.ha

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * The connections HomeCtrl keeps: one per server that something needs (the screen, or notifications in the
 * background), and one [Session] per saved server, kept while its addresses, pins and sign-in stay the same.
 */
class Hub(private val store: ServerStore, private val scope: CoroutineScope, private val activeId: () -> String) {
    private val sessions = ConcurrentHashMap<String, Session>()
    private val conns = ConcurrentHashMap<String, Conn>()

    /** What a server has refused; it stays when a session is made anew. */
    val refused = Refused()
    private val _version = MutableStateFlow(0)

    /** Bumped whenever a connection is made or dropped. */
    val version: StateFlow<Int> = _version

    /** Run after every (re)connection of any server. */
    val onConnected = mutableListOf<(Conn) -> Unit>()

    fun session(id: String): Session? {
        val server = store.get(id) ?: return null
        sessions[id]?.let { if (it.same(server)) return it }
        val s = Session(server, null, store, refused)
        sessions[id] = s
        return s
    }

    /** Forgets every session (locked, unlocked, signed out). */
    fun forgetSessions() = sessions.clear()

    fun conn(id: String): Conn? = conns[id]

    /** The connection of the server the screen shows. */
    fun active(): Conn? = conns[activeId()]

    /** [user] needs server [id]: connects when it's the first. */
    @Synchronized
    fun acquire(id: String, user: User) {
        val server = store.get(id) ?: return
        if (!server.signedIn) return
        val c = conns[id] ?: Conn(
            id,
            ::session,
            onVersion = { sid, v -> if (store.get(sid)?.haVersion != v) store.update(sid) { it.copy(haVersion = v) } },
            onName = { sid, n -> if (store.get(sid)?.name.isNullOrEmpty()) store.update(sid) { it.copy(name = n) } },
            scope = scope,
        ).also { c ->
            c.onConnected += { x -> onConnected.toList().forEach { runCatching { it(x) } } }
            conns[id] = c
            c.start()
            _version.value++
        }
        val firstUi = user == User.UI && User.UI !in c.users
        c.users += user
        if (firstUi) c.subscribeEntities()
    }

    /** [user] no longer needs server [id]: disconnects when nobody does. */
    @Synchronized
    fun release(id: String, user: User) {
        val c = conns[id] ?: return
        c.users -= user
        if (user == User.UI) {
            // States aren't followed in the background; they're fetched afresh when the screen opens.
            c.unsubscribeEntities()
            c.loaded.value = false
            c.entities.value = emptyMap()
        }
        if (c.users.isEmpty()) {
            c.stop()
            conns.remove(id)
            _version.value++
        }
    }

    /** Every connection starts over (unlocked, signed in again, certificate trusted). */
    fun restartAll() {
        forgetSessions()
        for (c in conns.values) {
            c.loaded.value = false
            c.entities.value = emptyMap()
            c.start()
        }
    }

    /** Drops the connection to a removed server. */
    @Synchronized
    fun forget(id: String) {
        conns.remove(id)?.stop()
        sessions.remove(id)
        refused.forget(id)
        _version.value++
    }

    /** The network changed: every connection looks for its address again. */
    fun networkChanged() {
        for (s in sessions.values) s.resetBase()
        // Also the ones that look connected: what was opened on the other network may never answer again.
        for (c in conns.values) if (c.running) c.reconnect()
    }

    /** Android lets HomeCtrl use the network again: connections that dropped meanwhile try again now. */
    fun networkAllowed() {
        for (c in conns.values) if (!c.connected) c.reconnect()
    }

    fun all(): Collection<Conn> = conns.values
}
