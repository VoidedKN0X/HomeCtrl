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
 * How secrets are sealed: with the data key (Android Keystore), or with the app lock's vault key when the lock
 * is on and nothing for that server runs in the background, so a locked HomeCtrl can't read its own tokens.
 */
interface Sealer {
    val lockEnabled: Boolean
    /** Sealed with the app lock, or null while locked. */
    fun lockSeal(plain: String): String?
    fun lockOpen(sealed: String): String?
    fun isLockSealed(v: String): Boolean
    /** The data key (32 bytes), or null when the secure hardware can't give one. */
    fun dataKey(): ByteArray?
}

/** Your servers, in `servers.json`. Every change is written at once and announced through [servers]. */
class ServerStore(dir: File, private val sealer: Sealer) {
    private val file = File(dir, "servers.json")
    private val tmp = File(dir, "servers.json.tmp")
    private val ser = ListSerializer(Server.serializer())
    private val _servers = MutableStateFlow(read())

    val servers: StateFlow<List<Server>> = _servers

    private fun read(): List<Server> = runCatching { JsonFormat.decodeFromString(ser, file.readText()) }.getOrDefault(emptyList())

    @Synchronized
    private fun write(list: List<Server>) {
        runCatching { SealedFile.writeAtomic(file, tmp, JsonFormat.encodeToString(ser, list).toByteArray()) }
        _servers.value = list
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
    fun remove(id: String) = write(_servers.value.filter { it.id != id })

    @Synchronized
    fun removeAll() = write(emptyList())

    // ------------------------------------------------------------ sealing

    private fun dataSeal(plain: String): String {
        val key = sealer.dataKey() ?: throw IllegalStateException("no data key")
        return Base64.getEncoder().encodeToString(SealedFile.seal(key, plain.toByteArray()))
    }

    private fun dataOpen(v: String): String {
        val key = sealer.dataKey() ?: throw IllegalStateException("no data key")
        return String(SealedFile.open(key, Base64.getDecoder().decode(v)))
    }

    private fun sealFor(s: Server, plain: String): String {
        if (plain.isEmpty()) return ""
        if (sealer.lockEnabled && !s.background) return sealer.lockSeal(plain) ?: throw LockedException()
        return dataSeal(plain)
    }

    private fun unseal(v: String): String {
        if (v.isEmpty()) return ""
        if (sealer.isLockSealed(v)) return sealer.lockOpen(v) ?: throw LockedException()
        return dataOpen(v)
    }

    fun tokens(id: String): Tokens {
        val s = get(id) ?: throw IllegalStateException("no server")
        val plain = unseal(s.secret)
        return runCatching { JsonFormat.decodeFromString(Tokens.serializer(), plain) }.getOrDefault(Tokens())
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

    fun registration(id: String): Registration? {
        val s = get(id) ?: return null
        if (s.registration.isEmpty()) return null
        return runCatching { JsonFormat.decodeFromString(Registration.serializer(), unseal(s.registration)) }.getOrNull()
    }

    fun setRegistration(id: String, r: Registration?) {
        val s = get(id) ?: return
        val sealed = if (r == null) "" else sealFor(s, JsonFormat.encodeToString(Registration.serializer(), r))
        update(id) { it.copy(registration = sealed) }
    }

    /** Seals every server's secrets the way they should be now (after the app lock or a background setting changed). */
    @Synchronized
    fun resealAll() {
        for (s in list()) {
            val tok = unseal(s.secret)
            val reg = unseal(s.registration)
            update(s.id) { it.copy(secret = sealFor(it, tok), registration = sealFor(it, reg)) }
        }
    }

    /** Turning the app lock off: everything goes back to the data key. Call while still unlocked. */
    @Synchronized
    fun unsealAll() {
        for (s in list()) {
            val tok = unseal(s.secret)
            val reg = unseal(s.registration)
            update(s.id) { it.copy(secret = if (tok.isEmpty()) "" else dataSeal(tok), registration = if (reg.isEmpty()) "" else dataSeal(reg)) }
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
