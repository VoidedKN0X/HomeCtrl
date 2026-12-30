package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.data.JsonFormat
import com.vknxworks.homectrl.data.crypto.SealedFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.io.IOException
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
    /** Whether what is written now is sealed with the lock: asked under the store's own lock, see [com.vknxworks.homectrl.data.lock.SealNow]. */
    val sealNow: Boolean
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

/** The list of servers couldn't be saved, or not be read, so a change to it isn't kept. Nothing was changed. */
class ListNotSavedException : IOException("the servers weren't saved")

/**
 * Your servers, in `servers.json`. Every change is written at once and announced through [servers].
 *
 * "Can't be read" is never "no servers": while a read fails, [trouble] says so and nothing is written, or one new server
 * would take the place of all the others. Only a file that was read and makes no sense is put aside.
 */
class ServerStore(
    dir: File,
    private val sealer: Sealer,
    private val readFile: (File) -> ByteArray = File::readBytes,
) {
    /** [UNREAD]: the file is there, but reading it fails. [DAMAGED]: it was read, made no sense and is kept aside. */
    enum class Trouble { NONE, UNREAD, DAMAGED }

    private val file = File(dir, FILE)
    private val tmp = File(dir, "$FILE.tmp")
    private val ser = ListSerializer(Server.serializer())
    private val _trouble = MutableStateFlow(Trouble.NONE)
    val trouble: StateFlow<Trouble> = _trouble
    private val _servers = MutableStateFlow(read(tries = 3) ?: emptyList())

    val servers: StateFlow<List<Server>> = _servers

    /** Null when it can't be read now; [trouble] is set. */
    private fun read(tries: Int): List<Server>? {
        var bytes: ByteArray? = null
        for (n in 1..tries) {
            if (!file.exists()) {
                // Put aside at an earlier start, and no server added since: said again, that start may have been in the background.
                if (asides().isNotEmpty()) _trouble.value = Trouble.DAMAGED
                return emptyList()
            }
            bytes = try { readFile(file) } catch (_: IOException) { null }
            if (bytes != null) break
            // A read can fail for a moment.
            if (n < tries) Thread.sleep(80)
        }
        if (bytes == null) {
            _trouble.value = Trouble.UNREAD
            return null
        }
        val list = runCatching { JsonFormat.decodeFromString(ser, bytes.decodeToString()) }.getOrNull()
        if (list != null) return list
        // Damaged: kept, or the next change would take its place. Not moved: then nothing may be written either.
        val moved = file.renameTo(aside())
        _trouble.value = if (moved) Trouble.DAMAGED else Trouble.UNREAD
        return if (moved) emptyList() else null
    }

    private fun asides(): List<File> = file.absoluteFile.parentFile?.listFiles { f -> f.name.startsWith(FILE + ASIDE) }.orEmpty().toList()

    private fun aside(): File {
        var time = System.currentTimeMillis()
        while (File(file.path + "$ASIDE$time").exists()) time++
        return File(file.path + "$ASIDE$time")
    }

    /** "Try again", and before each change: true when the list was read. */
    @Synchronized
    fun tryAgain(): Boolean {
        if (_trouble.value != Trouble.UNREAD) return true
        val list = read(tries = 1) ?: return false
        if (_trouble.value == Trouble.UNREAD) _trouble.value = Trouble.NONE
        _servers.value = list
        return true
    }

    /** You have read that the list was damaged. */
    fun dismissDamaged() {
        _trouble.compareAndSet(Trouble.DAMAGED, Trouble.NONE)
    }

    /** "Start over", the user's own choice: what can't be read is put aside. False: nothing changed. */
    @Synchronized
    fun startOver(): Boolean {
        if (tryAgain()) return true
        if (file.exists() && !file.renameTo(aside())) return false
        if (!writeOrKeep(emptyList())) return false
        _trouble.value = Trouble.NONE
        return true
    }

    @Synchronized
    private fun write(list: List<Server>): Boolean {
        val saved = runCatching { SealedFile.writeAtomic(file, tmp, JsonFormat.encodeToString(ser, list).toByteArray()) }.isSuccess
        _servers.value = list
        return saved
    }

    fun list(): List<Server> = _servers.value
    fun get(id: String): Server? = _servers.value.firstOrNull { it.id == id }

    /** Throws [ListNotSavedException], with everything as it was, when it can't be saved. */
    @Synchronized
    fun save(s: Server) {
        if (!tryAgain()) throw ListNotSavedException()
        val l = _servers.value.toMutableList()
        val i = l.indexOfFirst { it.id == s.id }
        if (i >= 0) l[i] = s else l += s
        if (!writeOrKeep(l)) throw ListNotSavedException()
    }

    /** Null when there is no such server. What can't be saved now counts until HomeCtrl stops: newer tokens still work then. */
    @Synchronized
    fun update(id: String, f: (Server) -> Server): Server? = change(id, f)?.first

    /** The same for what you changed yourself. False: it isn't saved, and nothing changed. */
    @Synchronized
    fun updateOrKeep(id: String, f: (Server) -> Server): Boolean {
        val old = _servers.value
        val saved = change(id, f)?.second ?: return false
        if (!saved) _servers.value = old
        return saved
    }

    private fun change(id: String, f: (Server) -> Server): Pair<Server, Boolean>? {
        if (!tryAgain()) return null
        val l = _servers.value.toMutableList()
        val i = l.indexOfFirst { it.id == id }
        if (i < 0) return null
        l[i] = f(l[i])
        return l[i] to write(l)
    }

    @Synchronized
    fun remove(id: String): Boolean = tryAgain() && signedOut(_servers.value.filter { it.id != id })

    /** For "Forgot PIN?": also when the list can't be read. */
    @Synchronized
    fun removeAll(): Boolean = writeOrKeep(emptyList()) && dropAsides().also { if (it) _trouble.value = Trouble.NONE }

    /** The sign-in of a server goes, and what was chosen with it. False: it is still there. */
    @Synchronized
    fun signOut(id: String): Boolean = tryAgain() && signedOut(
        _servers.value.map { if (it.id == id) it.copy(secret = "", registration = "", favourites = emptyList(), notifyTarget = false, reportSensors = false) else it },
    )

    /**
     * With the last sign-in, what was put aside goes too: it holds sign-ins. That goes first: when it can't be deleted, the
     * server is still there to try again with.
     */
    private fun signedOut(list: List<Server>): Boolean = (list.any { it.signedIn } || dropAsides()) && writeOrKeep(list)

    private fun dropAsides(): Boolean = asides().count { !it.delete() } == 0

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

    /** Only under this store's own lock, until it is written. */
    private fun sealFor(s: Server, plain: String): String {
        if (plain.isEmpty()) return ""
        if (sealer.sealNow && !s.background) return sealer.lockSeal(plain) ?: throw LockedException()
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

    /** Newer tokens for the same sign-in. Signed out meanwhile: they don't bring it back, nor replace a newer sign-in. */
    @Synchronized
    fun renewTokens(id: String, t: Tokens) {
        if (get(id)?.secret.isNullOrEmpty()) return
        val now = runCatching { tokens(id) }.getOrNull()
        if (now != null && now.refreshToken != t.refreshToken) return
        setTokens(id, t)
    }

    @Synchronized
    fun setTokens(id: String, t: Tokens) {
        val s = get(id) ?: return
        val sealed = sealFor(s, JsonFormat.encodeToString(Tokens.serializer(), t))
        update(id) { it.copy(secret = sealed) }
    }

    /** A new server with its first tokens. */
    @Synchronized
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

    /**
     * A new registration of this phone. False: you signed out meanwhile, and it doesn't come back. Throws
     * [ListNotSavedException] when it isn't saved; it counts until HomeCtrl stops, so that trying again doesn't add this
     * phone to Home Assistant a second time.
     */
    @Synchronized
    fun setRegistration(id: String, r: Registration, deviceName: String? = null): Boolean {
        val s = get(id)?.takeIf { it.signedIn } ?: return false
        val sealed = sealFor(s, JsonFormat.encodeToString(Registration.serializer(), r))
        val done = change(id) { it.copy(registration = sealed, deviceName = deviceName ?: it.deviceName) }
        if (done?.second != true) throw ListNotSavedException()
        return true
    }

    /** What changed in registration [r], or, with [gone], that Home Assistant no longer has it. Nothing when it isn't the saved one any more. */
    @Synchronized
    fun registrationChanged(id: String, r: Registration, gone: Boolean = false) {
        if (runCatching { registration(id) }.getOrNull()?.webhookId != r.webhookId) return
        if (gone) update(id) { it.copy(registration = "", notifyTarget = false, reportSensors = false) } else setRegistration(id, r)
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
        if (!tryAgain()) return false
        var all = true
        for (s in list()) runCatching {
            // Only what is sealed the other way: this runs at every unlock.
            fun right(v: String) = v.isEmpty() || sealer.isLockSealed(v) == (sealer.sealNow && !s.background)
            val tok = if (right(s.secret)) s.secret else resealed(s.secret) { sealFor(s, it) }
            val reg = if (right(s.registration)) s.registration else resealed(s.registration) { sealFor(s, it) }
            if (tok != s.secret || reg != s.registration) if (!updateOrKeep(s.id) { it.copy(secret = tok, registration = reg) }) all = false
        }.onFailure { all = false }
        return all
    }

    /**
     * Turning the app lock off: everything goes back to the data key. Call while still unlocked. Throws when that can't
     * be done now; the lock has to stay on then, or what it sealed would be lost with it.
     */
    @Synchronized
    fun unsealAll() {
        // Not read, or not saved: the lock that sealed them has to stay.
        if (!tryAgain()) throw ListNotSavedException()
        fun back(v: String) = if (sealer.isLockSealed(v)) resealed(v) { if (it.isEmpty()) "" else dataSeal(it) } else v
        for (s in list()) {
            val tok = back(s.secret)
            val reg = back(s.registration)
            if (tok != s.secret || reg != s.registration) if (!updateOrKeep(s.id) { it.copy(secret = tok, registration = reg) }) throw ListNotSavedException()
        }
    }

    private companion object {
        const val FILE = "servers.json"
        const val ASIDE = ".unreadable-"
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
