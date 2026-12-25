package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.data.JsonFormat
import com.vknxworks.homectrl.data.crypto.SealedFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.net.URI
import java.util.Base64

/**
 * One Home Assistant server, in the same JSON as HomeCtrl for Linux's servers.json: addresses, trusted
 * certificates, favourites and notification choices in the clear; access and refresh tokens and the mobile
 * app registration sealed.
 */
@Serializable
data class Server(
    val id: String = "",
    /** Home Assistant's location name, or what you called it. */
    val name: String = "",
    /** Address at home (e.g. http://homeassistant.local:8123); tried first. */
    @SerialName("internal_url") val internalUrl: String = "",
    /** Address from anywhere (e.g. https://ha.example.com or a Nabu Casa address). */
    @SerialName("external_url") val externalUrl: String = "",
    /** "host:port" → SHA-256 (hex) of a self-signed certificate you trusted. */
    val pins: Map<String, String> = emptyMap(),
    /** "oauth" (signed in through the browser) or "token" (long-lived access token). */
    val auth: String = "",
    @SerialName("client_id") val clientId: String = "",
    @SerialName("user_name") val userName: String = "",
    @SerialName("ha_version") val haVersion: String = "",
    /** Sealed [Tokens]. */
    val secret: String = "",
    val favourites: List<String> = emptyList(),
    @SerialName("notify_persistent") val notifyPersistent: Boolean = false,
    @SerialName("notify_events") val notifyEvents: List<String> = emptyList(),
    @SerialName("notify_target") val notifyTarget: Boolean = false,
    @SerialName("report_sensors") val reportSensors: Boolean = false,
    @SerialName("sensor_interval_min") val sensorIntervalMin: Int = 15,
    @SerialName("device_name") val deviceName: String = "",
    /** Sealed [Registration] ("" when not registered). */
    val registration: String = "",
) {
    /** Something for this server runs in the background. */
    val background: Boolean get() = notifyPersistent || notifyEvents.isNotEmpty() || notifyTarget || reportSensors
    val signedIn: Boolean get() = secret.isNotEmpty()

    /** The addresses to try, local first. */
    fun urls(): List<String> {
        val v = mutableListOf<String>()
        for (u in listOf(internalUrl, externalUrl)) {
            val t = u.trim().trimEnd('/')
            if (t.isNotEmpty() && t !in v) v += t
        }
        return v
    }

    fun title(): String {
        if (name.isNotEmpty()) return name
        return urls().firstOrNull()?.let { runCatching { URI(it).host }.getOrNull() } ?: "Home Assistant"
    }
}

@Serializable
data class Tokens(
    @SerialName("access_token") val accessToken: String = "",
    @SerialName("refresh_token") val refreshToken: String = "",
    /** Unix seconds; 0 = doesn't expire (long-lived token). */
    @SerialName("expires_at") val expiresAt: Long = 0,
)

@Serializable
data class Registration(
    @SerialName("webhook_id") val webhookId: String = "",
    val secret: String = "",
    @SerialName("cloudhook_url") val cloudhookUrl: String = "",
    @SerialName("remote_ui_url") val remoteUiUrl: String = "",
    @SerialName("device_id") val deviceId: String = "",
    /** Sensors already registered (unique ids). */
    val sensors: List<String> = emptyList(),
)

/** HomeCtrl is locked and the tokens are sealed with the app lock. */
class LockedException : Exception("locked")

/**
 * A saved sign-in that can't be opened. [busy]: the phone's secure storage doesn't answer, so try again; otherwise its
 * key is lost and only signing in again helps. What is saved stays as it is until a new sign-in takes its place.
 */
class UnreadableException(val busy: Boolean) : Exception(if (busy) "the secure storage doesn't answer" else "the key is lost")

/**
 * How secrets are sealed: with the data key (Android Keystore), or with the app lock's vault key when the lock
 * is on and nothing for that server runs in the background, so a locked HomeCtrl can't read its own tokens.
 */
interface Sealer {
    val lockEnabled: Boolean
    /** Sealed with the app lock, or null while locked. */
    fun lockSeal(plain: String): String?
    fun lockOpen(sealed: String): String?
    fun isLockSealed(v: String): Boolean
    /** The app lock is open: what it can't open now was sealed with a lock that is gone. */
    val lockOpened: Boolean
    /** Sealed with the data key, or null while there is none to be had. */
    fun dataSeal(plain: ByteArray): ByteArray?
    /** Opened with the data key (or one from before), or null when none of them does. */
    fun dataOpen(sealed: ByteArray): ByteArray?
    /** The phone's secure storage doesn't answer: the data key may work again in a moment. */
    val dataBusy: Boolean
}

/** Your servers, in `servers.json`. Every change is written at once and announced through [servers]. */
class ServerStore(dir: File, private val sealer: Sealer) {
    private val file = File(dir, "servers.json")
    private val tmp = File(dir, "servers.json.tmp")
    private val ser = ListSerializer(Server.serializer())
    private val _servers = MutableStateFlow(read())

    val servers: StateFlow<List<Server>> = _servers

    private fun read(): List<Server> {
        if (!file.exists()) return emptyList()
        return runCatching { JsonFormat.decodeFromString(ser, file.readText()) }.getOrElse {
            // Damaged: kept, or the next change would take its place.
            var time = System.currentTimeMillis()
            while (File(file.path + ".unreadable-$time").exists()) time++
            file.renameTo(File(file.path + ".unreadable-$time"))
            emptyList()
        }
    }

    @Synchronized
    private fun write(list: List<Server>): Boolean {
        val saved = runCatching { SealedFile.writeAtomic(file, tmp, JsonFormat.encodeToString(ser, list).toByteArray()) }.isSuccess
        _servers.value = list
        return saved
    }

    fun list(): List<Server> = _servers.value
    fun get(id: String): Server? = _servers.value.firstOrNull { it.id == id }

    @Synchronized
    fun save(s: Server) {
        val l = _servers.value.toMutableList()
        val i = l.indexOfFirst { it.id == s.id }
        if (i >= 0) l[i] = s else l += s
        write(l)
    }

    @Synchronized
    fun update(id: String, f: (Server) -> Server): Server? {
        val l = _servers.value.toMutableList()
        val i = l.indexOfFirst { it.id == id }
        if (i < 0) return null
        l[i] = f(l[i])
        write(l)
        return l[i]
    }

    @Synchronized
    fun remove(id: String): Boolean = writeOrKeep(_servers.value.filter { it.id != id })

    @Synchronized
    fun removeAll(): Boolean = writeOrKeep(emptyList())

    /** The sign-in of a server goes, and what was chosen with it. False: it is still there. */
    @Synchronized
    fun signOut(id: String): Boolean = writeOrKeep(
        _servers.value.map { if (it.id == id) it.copy(secret = "", registration = "", favourites = emptyList(), notifyTarget = false, reportSensors = false) else it },
    )

    /** For what has to be gone from the phone: when it can't be saved, everything stays as it was. */
    private fun writeOrKeep(list: List<Server>): Boolean {
        val old = _servers.value
        if (write(list)) return true
        _servers.value = old
        return false
    }

    // ------------------------------------------------------------ sealing

    private fun dataSeal(plain: String): String =
        Base64.getEncoder().encodeToString(sealer.dataSeal(plain.toByteArray()) ?: throw UnreadableException(busy = true))

    private fun dataOpen(v: String): String {
        val sealed = runCatching { Base64.getDecoder().decode(v) }.getOrElse { throw UnreadableException(busy = false) }
        return String(sealer.dataOpen(sealed) ?: throw UnreadableException(sealer.dataBusy))
    }

    private fun sealFor(s: Server, plain: String): String {
        if (plain.isEmpty()) return ""
        if (sealer.lockEnabled && !s.background) return sealer.lockSeal(plain) ?: throw LockedException()
        return dataSeal(plain)
    }

    private fun unseal(v: String): String {
        if (v.isEmpty()) return ""
        if (!sealer.isLockSealed(v)) return dataOpen(v)
        return sealer.lockOpen(v) ?: throw if (sealer.lockEnabled && !sealer.lockOpened) LockedException() else UnreadableException(busy = false)
    }

    /** Throws [LockedException] or [UnreadableException] when it can't be opened. */
    fun tokens(id: String): Tokens {
        val s = get(id) ?: throw IllegalStateException("no server")
        val plain = unseal(s.secret)
        return runCatching { JsonFormat.decodeFromString(Tokens.serializer(), plain) }.getOrDefault(Tokens())
    }

    /** Newer tokens for the same sign-in. Signed out meanwhile: they don't bring it back. */
    @Synchronized
    fun renewTokens(id: String, t: Tokens) {
        if (get(id)?.secret.isNullOrEmpty()) return
        setTokens(id, t)
    }

    fun setTokens(id: String, t: Tokens) {
        val s = get(id) ?: return
        val sealed = sealFor(s, JsonFormat.encodeToString(Tokens.serializer(), t))
        update(id) { it.copy(secret = sealed) }
    }

    /** A new server with its first tokens. */
    fun add(s: Server, t: Tokens) {
        val sealed = sealFor(s, JsonFormat.encodeToString(Tokens.serializer(), t))
        save(s.copy(secret = sealed))
    }

    /** Null when there is none. Throws [LockedException] or [UnreadableException] when it can't be opened. */
    fun registration(id: String): Registration? {
        val s = get(id) ?: return null
        if (s.registration.isEmpty()) return null
        val plain = unseal(s.registration)
        return runCatching { JsonFormat.decodeFromString(Registration.serializer(), plain) }.getOrNull()
    }

    fun setRegistration(id: String, r: Registration?) {
        val s = get(id) ?: return
        val sealed = if (r == null) "" else sealFor(s, JsonFormat.encodeToString(Registration.serializer(), r))
        update(id) { it.copy(registration = sealed) }
    }

    /** [v] sealed the way [seal] does, or as it was when its key is lost: it stays, and may open again. */
    private fun resealed(v: String, seal: (String) -> String): String =
        try { seal(unseal(v)) } catch (e: UnreadableException) { if (e.busy) throw e else v }

    /**
     * Seals every server's secrets the way they should be now (after the app lock or a background setting changed). One
     * that can't be opened or sealed now stays as it is and doesn't keep the others from it. False: not all of them.
     */
    @Synchronized
    fun resealAll(): Boolean {
        var all = true
        for (s in list()) runCatching {
            // Only what is sealed the other way: this runs at every unlock.
            fun right(v: String) = v.isEmpty() || sealer.isLockSealed(v) == (sealer.lockEnabled && !s.background)
            val tok = if (right(s.secret)) s.secret else resealed(s.secret) { sealFor(s, it) }
            val reg = if (right(s.registration)) s.registration else resealed(s.registration) { sealFor(s, it) }
            if (tok != s.secret || reg != s.registration) update(s.id) { it.copy(secret = tok, registration = reg) }
        }.onFailure { all = false }
        return all
    }

    /**
     * Turning the app lock off: everything goes back to the data key. Call while still unlocked. Throws when that can't
     * be done now; the lock has to stay on then, or what it sealed would be lost with it.
     */
    @Synchronized
    fun unsealAll() {
        fun back(v: String) = if (sealer.isLockSealed(v)) resealed(v) { if (it.isEmpty()) "" else dataSeal(it) } else v
        for (s in list()) {
            val tok = back(s.secret)
            val reg = back(s.registration)
            if (tok != s.secret || reg != s.registration) update(s.id) { it.copy(secret = tok, registration = reg) }
        }
    }
}

/** Normalises a typed address: adds http:// or https:// and drops a trailing slash (as HomeCtrl for Linux). */
fun normaliseAddress(raw: String): String? {
    val s = raw.trim()
    if (s.isEmpty()) return null
    val isIp = s.split('.').let { p -> p.size == 4 && p.all { it.toIntOrNull()?.let { n -> n in 0..255 } == true } } || s.contains("::")
    val withScheme = when {
        s.contains("://") -> s
        s.endsWith(".ui.nabu.casa") || (!s.contains(':') && s.contains('.') && !s.endsWith(".local") && !isIp) -> "https://$s"
        // With a port and no scheme: plain HTTP on your own network (the usual 192.168…:8123), HTTPS anywhere else.
        s.contains(':') -> if (PrivateHosts.isPrivateHost(s.substringBefore('/').let { h -> if (h.startsWith("[")) h.substringBefore(']').trim('[') else h.substringBeforeLast(':') })) "http://$s" else "https://$s"
        else -> "http://$s:8123"
    }
    val u = runCatching { URI(withScheme) }.getOrNull() ?: return null
    if (u.scheme != "http" && u.scheme != "https") return null
    if (u.host.isNullOrEmpty()) return null
    return withScheme.trimEnd('/')
}
