package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.data.long
import com.vknxworks.homectrl.data.parseJson
import com.vknxworks.homectrl.data.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import com.vknxworks.homectrl.data.net.AddressKind
import com.vknxworks.homectrl.data.net.NetFailure
import com.vknxworks.homectrl.data.net.Reached
import com.vknxworks.homectrl.data.net.SilentLast
import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

const val USER_AGENT = "HomeCtrl/0.2.0 (Android)"
/** How long the local address may take before the remote one is used when both answer. */
const val LOCAL_HEAD_START_MS = 1200L
const val MAX_JSON_BYTES = 48L * 1024 * 1024
const val MAX_IMAGE_BYTES = 24L * 1024 * 1024

/** Why talking to Home Assistant failed. Shown to people through [com.vknxworks.homectrl.ui.errorText]. */
sealed class ApiError : Exception() {
    data class Status(val code: Int, val detail: String?) : ApiError()
    /** The access token was refused. */
    data object Unauthorized : ApiError()
    /** The refresh token was refused (revoked, or the user removed): sign in again. */
    data object SignedOut : ApiError()
    /** The saved sign-in can't be opened any more (its key is lost): sign in again. */
    data object SignInLost : ApiError()
    /** The saved sign-in can't be opened now (the phone's secure storage doesn't answer): try again. */
    data object StorageBusy : ApiError()
    /** The list of servers can't be saved on this phone (storage full), or not be read now. */
    data object NotSaved : ApiError()
    data object NotHomeAssistant : ApiError()
    data object UntrustedCertificate : ApiError()
    data object PinMismatch : ApiError()
    data object UnknownHost : ApiError()
    data object Refused : ApiError()
    data object Timeout : ApiError()
    data class Tls(val reason: String) : ApiError()
    data object Network : ApiError()
    /** Not the network at all: something in HomeCtrl or the phone went wrong ([what]: the kind of error). */
    data class Unexpected(val what: String) : ApiError()
    /** The server was reached, but its answer didn't arrive in time. */
    data object NoAnswer : ApiError()

    /** A change went out, but no answer came: it may have been carried out. Not sent again, or a lamp goes on and off. */
    data object MaybeDone : ApiError()
    /** The server sent a change on to [host], and only a reading arrived there: it wasn't carried out. */
    data class ChangeRedirected(val host: String) : ApiError()
    /** The connection was made and then closed or cut off without an answer (by the server, or something on the way). */
    data object Closed : ApiError()
    /** The phone's network (or a VPN) knows no way to the address. */
    data object NoRoute : ApiError()
    /** The network changed while the answer was on its way. */
    data object Interrupted : ApiError()
    data object TooLarge : ApiError()
    data class RedirectRefused(val host: String) : ApiError()
    data object Locked : ApiError()
    data object NoAddress : ApiError()
    data object NotConnected : ApiError()
    data class Text(val text: String) : ApiError()
    /** An error result over the WebSocket API: its code ("config_not_found") and message. */
    data class Ha(val code: String, val text: String) : ApiError()

    /** Worth trying the other address (the server can't be reached on this one). */
    val unreachable: Boolean get() = this is UnknownHost || this is Refused || this is Timeout || this is Network ||
        this is NoAnswer || this is Closed || this is NoRoute || this is Interrupted

    companion object {
        /** The nearest of Java's or Android's own kinds of error: HomeCtrl's own names are shortened in a release. */
        internal fun kindOf(e: Throwable): String =
            generateSequence<Class<*>>(e.javaClass) { it.superclass }.first { c -> c.name.startsWith("java") || c.name.startsWith("android.") }.simpleName

        fun from(e: Throwable): ApiError {
            if (e is ApiError) return e
            if (e is LockedException) return Locked
            if (e is ListNotSavedException) return NotSaved
            if (e is UnreadableException) return if (e.busy) StorageBusy else SignInLost
            if (e is kotlinx.coroutines.TimeoutCancellationException) return Timeout
            var c: Throwable? = e
            while (c != null) {
                when (c) {
                    is Tls.PinMismatchException -> return PinMismatch
                    is RedirectException -> return RedirectRefused(c.host)
                    is CertificateException -> return UntrustedCertificate
                    is javax.net.ssl.SSLPeerUnverifiedException -> return UntrustedCertificate
                    is TooLargeException -> return TooLarge
                }
                when (NetFailure.kind(c)) {
                    NetFailure.Kind.UNKNOWN_HOST -> return UnknownHost
                    NetFailure.Kind.REFUSED -> return Refused
                    NetFailure.Kind.TIMEOUT -> return Timeout
                    NetFailure.Kind.NO_ROUTE -> return NoRoute
                    NetFailure.Kind.CLOSED -> return Closed
                    NetFailure.Kind.INTERRUPTED -> return Interrupted
                    null -> Unit
                }
                if (c is SSLException && c.cause == null) {
                    val m = c.message.orEmpty()
                    return if (m.contains("Trust anchor") || m.contains("certificate", true)) UntrustedCertificate else Tls(m)
                }
                c = c.cause.takeIf { it !== c }
            }
            // Only a failure of the network is called that: anything else would send you looking in the wrong place.
            return if (generateSequence(e) { x -> x.cause.takeIf { it !== x } }.take(10).any { it is IOException }) Network else Unexpected(kindOf(e))
        }
    }
}

class RedirectException(val host: String) : IOException("redirect refused: $host")
class TooLargeException : IOException("too large")

/** Trust-on-first-use pinning for self-signed certificates, as HomeCtrl for Linux does it. */
object Tls {
    class PinMismatchException : CertificateException("certificate changed since you trusted it")

    fun sha256(der: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(der).joinToString("") { "%02x".format(it) }

    /** "ab12cd…" → "AB:12:CD:…" for showing to people. */
    fun pretty(hex: String): String = hex.uppercase().chunked(2).joinToString(":")

    val system: X509TrustManager by lazy {
        val f = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        f.init(null as KeyStore?)
        f.trustManagers.filterIsInstance<X509TrustManager>().first()
    }

    /** Accepts the leaf certificate whose SHA-256 is [pin]; anything else needs the phone's normal trust. */
    class Pinned(private val pin: String?) : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = system.checkClientTrusted(chain, authType)
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            val leaf = chain?.firstOrNull() ?: throw CertificateException("no certificate")
            if (pin != null && sha256(leaf.encoded).equals(pin, ignoreCase = true)) return
            try {
                system.checkServerTrusted(chain, authType)
            } catch (e: CertificateException) {
                if (pin != null) throw PinMismatchException()
                throw e
            }
        }
        override fun getAcceptedIssuers(): Array<X509Certificate> = system.acceptedIssuers
    }

    /** The pinned certificate skips the host name check (self-signed ones rarely name the address you type). */
    fun hostnames(pin: String?): HostnameVerifier {
        val default = HttpsURLConnection.getDefaultHostnameVerifier()
        return HostnameVerifier { h, session ->
            val leaf = runCatching { session.peerCertificates.firstOrNull() as? X509Certificate }.getOrNull()
            if (pin != null && leaf != null && sha256(leaf.encoded).equals(pin, ignoreCase = true)) true else default.verify(h, session)
        }
    }

    data class CertInfo(val host: String, val subject: String, val sha256: String)

    private class Captured : CertificateException("captured")

    /** The certificate a server presents, without trusting it: nothing is sent to the server. Blocking. */
    fun fetchCert(base: String): CertInfo {
        val u = base.toHttpUrlOrNull() ?: throw IOException("bad address")
        require(u.isHttps)
        var chain: Array<out X509Certificate>? = null
        val capture = object : X509TrustManager {
            override fun checkClientTrusted(c: Array<out X509Certificate>?, a: String?) = throw CertificateException()
            override fun checkServerTrusted(c: Array<out X509Certificate>?, a: String?) {
                chain = c
                throw Captured()
            }
            override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
        }
        val ctx = SSLContext.getInstance("TLS")
        ctx.init(null, arrayOf(capture), null)
        // Through OkHttp, which tries the server's addresses side by side; the certificate is refused before anything is asked.
        val client = OkHttpClient.Builder().dns(names).sslSocketFactory(ctx.socketFactory, capture)
            .connectTimeout(10, TimeUnit.SECONDS).callTimeout(15, TimeUnit.SECONDS).followRedirects(false).build()
        try {
            client.newCall(Request.Builder().url(u).head().build()).execute().close()
        } catch (e: IOException) {
            if (chain == null) throw e
        }
        val leaf = chain?.firstOrNull() ?: throw CertificateException("no certificate")
        return CertInfo(u.host, leaf.subjectX500Principal.name, sha256(leaf.encoded))
    }
}

/** "host:port" of an address: the key its trusted certificate is kept under. */
fun pinKey(u: HttpUrl): String = "${u.host}:${u.port}"

private fun origin(u: HttpUrl) = "${u.scheme}://${u.host}:${u.port}"

/** Looks server names up (another one in tests). */
internal var names: okhttp3.Dns = okhttp3.Dns.SYSTEM

private val order = SilentLast { names }

@Volatile private var baseClient: OkHttpClient? = null

/** What all clients share (connections, threads). OkHttp 5 tries a server's IPv6 and IPv4 addresses side by side. */
private fun base(): OkHttpClient = baseClient ?: synchronized(Tls) {
    baseClient ?: OkHttpClient.Builder().fastFallback(true).dns(order).build().also { baseClient = it }
}

/** The network changed: new requests don't go over connections made on the old one, which may never answer again. */
fun forgetConnections() {
    order.forget()
    val old = synchronized(Tls) { baseClient.also { baseClient = null } } ?: return
    // Off the caller's thread: closing an encrypted connection writes to the network.
    kotlin.concurrent.thread(isDaemon = true) { old.connectionPool.evictAll() }
}

/** A client trusting [pin] too, refusing redirects to another server, with [readTimeout] seconds (0: none). */
fun httpClient(pin: String?, readTimeout: Long = 30, plain: Boolean = false): OkHttpClient {
    val tm = Tls.Pinned(pin)
    val ctx = SSLContext.getInstance("TLS").apply { init(null, arrayOf(tm), null) }
    return base().newBuilder()
        .sslSocketFactory(ctx.socketFactory, tm)
        .hostnameVerifier(Tls.hostnames(pin))
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(readTimeout, TimeUnit.SECONDS)
        .pingInterval(0, TimeUnit.SECONDS)
        .apply { if (plain) protocols(listOf(okhttp3.Protocol.HTTP_1_1)) }
        .addNetworkInterceptor(Interceptor { chain ->
            // The token never follows a redirect to another server.
            val first = chain.call().request().url
            val now = chain.request().url
            if (origin(first) != origin(now)) throw RedirectException(now.host)
            chain.proceed(chain.request().newBuilder().header("User-Agent", USER_AGENT).build())
        })
        .build()
}

/** Runs [call] without blocking the caller. */
suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { runCatching { cancel() } }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) = cont.resumeWithException(e)
        override fun onResponse(call: Call, response: Response) = cont.resume(response) { _, _, _ -> response.close() }
    })
}

/** The body, at most [max] bytes. */
fun Response.bytesAtMost(max: Long): ByteArray {
    val b = body ?: return ByteArray(0)
    if (b.contentLength() > max) throw TooLargeException()
    val out = java.io.ByteArrayOutputStream()
    b.byteStream().use { input ->
        val buf = ByteArray(16384)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            if (out.size() > max) throw TooLargeException()
        }
    }
    return out.toByteArray()
}

private fun errorDetail(body: String): String? {
    val v = parseJson(body) ?: return null
    val d = v["message"].str ?: v["error_description"].str ?: v["error"].str ?: return null
    return d.take(300)
}

fun nowSecs(): Long = System.currentTimeMillis() / 1000

private val JSON = "application/json".toMediaType()

/**
 * Everything needed to talk to one server: the address that answers (the local one first, then the remote one),
 * its access token (refreshed when it runs out) and its pinned certificate.
 */
class Session(server: Server, tokens: Tokens?, private val store: ServerStore?, private val refused: Refused = Refused()) {
    @Volatile var server: Server = server
        private set
    @Volatile private var base: Triple<HttpUrl, OkHttpClient, OkHttpClient>? = null
    @Volatile private var tokens: Tokens? = tokens
    private val refreshing = Mutex()
    private val connecting = Mutex()

    /** The same server settings (addresses, pins, secret): the session can be kept. */
    fun same(s: Server) = s.urls() == server.urls() && s.pins == server.pins && s.secret == server.secret

    private val troubles = java.util.concurrent.ConcurrentHashMap<String, String>()

    private val kinds = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** For a small line below a failure: what kind of address each one led to and why it didn't answer, never which. Null when none failed. */
    fun trouble(): String? = server.urls().mapNotNull { u -> troubles[u]?.let { listOfNotNull(kinds[u], it).joinToString(" · ") } }.joinToString(" / ").ifEmpty { null }

    /** The same for a page that failed: HomeCtrl's own check may have been fine, and then only the kind of address is known. */
    fun led(): String? = trouble() ?: server.urls().mapNotNull { kinds[it] }.distinct().joinToString(" / ").ifEmpty { null }

    private fun remember(raw: String, found: List<java.net.InetAddress>) {
        if (found.isEmpty()) return
        kinds[raw] = AddressKind.kinds(found).joinToString(" + ") { (k, v6) ->
            Tr.t(when (k) {
                AddressKind.THIS_PHONE -> com.vknxworks.homectrl.R.string.kind_this_phone
                AddressKind.HOME -> com.vknxworks.homectrl.R.string.kind_home
                AddressKind.TAILSCALE -> com.vknxworks.homectrl.R.string.kind_tailscale
                AddressKind.PUBLIC -> com.vknxworks.homectrl.R.string.kind_public
            }) + if (v6) " (IPv6)" else ""
        }
    }

    val currentBase: HttpUrl? get() = base?.first

    /** Whether the address in use is the local one. */
    val onLocal: Boolean get() {
        val local = server.internalUrl.trim().trimEnd('/')
        return local.isNotEmpty() && base?.first?.toString()?.trimEnd('/') == local
    }

    /** Forgets the address in use, so the next request looks again (after a network change). */
    fun resetBase() {
        base = null
    }

    fun pinFor(u: HttpUrl): String? = server.pins[pinKey(u)]

    /** The client for streams (no read timeout). */
    fun streamClient(): OkHttpClient? = base?.third

    /** Asks [raw] whether it is Home Assistant (waiting at most [wait] seconds); the base to use, or why not. */
    private suspend fun probe(raw: String, wait: Long): Result<Triple<HttpUrl, OkHttpClient, OkHttpClient>> {
        val first = probeOnce(raw, wait, false)
        // Closed at once or halfway: once more and in the plainest way (HTTP/1.1), which some proxies need.
        return if (first.exceptionOrNull() is ApiError.Closed) probeOnce(raw, wait, true) else first
    }

    private suspend fun probeOnce(raw: String, wait: Long, plain: Boolean): Result<Triple<HttpUrl, OkHttpClient, OkHttpClient>> {
        val u = (raw.trimEnd('/') + "/").toHttpUrlOrNull() ?: return Result.failure(ApiError.NoAddress)
        val pin = pinFor(u)
        val reached = Reached()
        val probe = httpClient(pin, wait, plain).newBuilder().callTimeout(wait, TimeUnit.SECONDS).eventListener(reached).build()
        val start = System.nanoTime()
        troubles.remove(raw)
        kinds.remove(raw)
        return try {
            // /auth/providers needs no token and only Home Assistant answers it like this.
            // The answer is read there too: its text may still be on its way, and Android refuses to wait for the network on the main thread.
            val (code, text) = withContext(Dispatchers.IO) {
                probe.newCall(Request.Builder().url(u.resolve("auth/providers")!!).build()).await().use { it.code to String(it.bytesAtMost(64 * 1024)) }
            }
            when {
                code == 200 && text.contains("\"type\"") -> Result.success(Triple(u, httpClient(pin, 30, plain), httpClient(pin, 0, plain)))
                // A proxy in front of a Home Assistant that is down (or Home Assistant still starting): its status, plainly.
                code >= 500 -> Result.failure(ApiError.Status(code, null))
                else -> Result.failure(ApiError.NotHomeAssistant)
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            val why = ApiError.from(e).let { if (it is ApiError.Timeout && reached.yes) ApiError.NoAnswer else it }
            // The next try starts with another of its addresses, if there is one.
            if (why is ApiError.NoAnswer) reached.addresses.forEach(order::wasSilent)
            // (Also for what isn't a network failure at all: this line is how it is found.)
            if (why.unreachable) troubles[raw] = NetFailure.detail(e, (System.nanoTime() - start) / 1_000_000)
            Result.failure(why)
        } finally {
            remember(raw, reached.found.ifEmpty { reached.tried })
        }
    }

    /** Whether Home Assistant answers at [raw] right now; changes nothing about the address in use. */
    suspend fun answers(raw: String): Boolean = probe(raw, 15).isSuccess

    /** Finds the address that answers: the local one first (briefly), then the remote one. */
    suspend fun connect(): HttpUrl = connecting.withLock {
        base?.let { return it.first }
        val urls = server.urls()
        if (urls.isEmpty()) throw ApiError.NoAddress
        var last: Throwable = ApiError.NoAddress
        for ((i, raw) in urls.withIndex()) {
            val r = probe(raw, if (i + 1 < urls.size) 4L else 15L)
            r.getOrNull()?.let {
                base = it
                return it.first
            }
            last = r.exceptionOrNull() ?: last
        }
        throw last
    }

    /**
     * The same choice, for a screen someone is waiting for: both addresses are asked at once. The local one wins
     * when it answers within a moment; away from home the remote one is used without first waiting out the local one.
     */
    suspend fun connectQuickly(): HttpUrl = connecting.withLock {
        base?.let { return it.first }
        val urls = server.urls()
        if (urls.isEmpty()) throw ApiError.NoAddress
        if (urls.size == 1) {
            val r = probe(urls[0], 15)
            base = r.getOrThrow()
            return base!!.first
        }
        kotlinx.coroutines.coroutineScope {
            val local = async { probe(urls[0], 6) }
            val remote = async { probe(urls[1], 15) }
            val quick = kotlinx.coroutines.withTimeoutOrNull(LOCAL_HEAD_START_MS) { local.await() }
            val pick = quick?.getOrNull()
                ?: remote.await().getOrNull()?.also { if (quick == null) local.cancel() }
                ?: local.await().getOrNull()
            if (pick == null) {
                val why = remote.await().exceptionOrNull() ?: ApiError.Network
                throw why
            }
            remote.cancel()
            base = pick
            pick.first
        }
    }

    private fun cachedTokens(): Tokens {
        tokens?.let { return it }
        val st = store ?: throw ApiError.SignedOut
        val t = try { st.tokens(server.id) } catch (e: LockedException) { throw ApiError.Locked } catch (e: UnreadableException) { throw ApiError.from(e) } catch (e: Exception) { throw ApiError.SignedOut }
        tokens = t
        return t
    }

    /** A valid access token, refreshed first when it has run out (or is about to). */
    suspend fun token(): String {
        val t = cachedTokens()
        stopIfRefused(t)
        if (t.expiresAt == 0L || t.expiresAt - 60 > nowSecs()) {
            if (t.accessToken.isEmpty()) throw ApiError.SignedOut
            return t.accessToken
        }
        return refresh()
    }

    private suspend fun refresh(): String = refreshing.withLock {
        val t = cachedTokens()
        if (t.expiresAt != 0L && t.expiresAt - 60 > nowSecs()) return t.accessToken
        if (t.refreshToken.isEmpty()) throw ApiError.Unauthorized
        val u = connect()
        val (_, http, _) = base ?: throw ApiError.Network
        stopIfRefused(t)
        val form = FormBody.Builder().add("grant_type", "refresh_token").add("refresh_token", t.refreshToken).add("client_id", server.clientId).build()
        val (code, body) = io { http.newCall(Request.Builder().url(u.resolve("auth/token")!!).post(form).build()).await().use { it.code to String(it.bytesAtMost(64 * 1024)) } }
        if (code == 400 || code == 401 || code == 403) {
            // Something in between (a proxy, a hotel's or a VPN's page) knows nothing about this sign-in: the next try can be fine.
            val why = refusal(body) ?: throw ApiError.NotHomeAssistant
            // (403 is also a rule about where you are: at home it may be let in.)
            if (code != 403 && why.startsWith("invalid_")) noteRefused()
            throw ApiError.SignedOut
        }
        if (code != 200) throw ApiError.Status(code, errorDetail(body))
        val v = parseJson(body) ?: throw ApiError.NotHomeAssistant
        val access = v["access_token"].str.orEmpty()
        if (access.isEmpty()) throw ApiError.NotHomeAssistant
        val nt = Tokens(access, t.refreshToken, nowSecs() + (v["expires_in"].long ?: 1800))
        tokens = nt
        store?.let { runCatching { it.renewTokens(server.id, nt) } }
        access
    }

    /**
     * A valid access token and the seconds it stays valid, for Home Assistant's own pages in the web view
     * ([force]: a fresh one). A long-lived token is handed over as valid for a day at a time: the page asks again.
     */
    suspend fun tokenForPage(force: Boolean): Pair<String, Long> {
        if (force) {
            // The page asks this way once Home Assistant has refused the token. A long-lived one is all there is: it isn't sent there again.
            if (cachedTokens().expiresAt == 0L) noteRefused() else tokenRefused()
        }
        val access = token()
        val exp = cachedTokens().expiresAt
        return access to if (exp == 0L) 86_400L else (exp - nowSecs()).coerceAtLeast(60)
    }

    /** Home Assistant's own reason for not giving an access token, or null when the answer isn't from it. */
    private fun refusal(body: String): String? = runCatching { parseJson(body)["error"].str }.getOrNull()?.ifEmpty { null }

    /** Whether another access token can be had; a long-lived one is all there is. */
    val renewable: Boolean get() = tokens?.expiresAt != 0L

    /** Home Assistant itself refused this sign-in: nothing sends it there again by itself. */
    fun noteRefused() {
        val at = base?.first ?: return
        tokens?.let { refused.note(server.id, at.toString(), it) }
    }

    private fun stopIfRefused(t: Tokens) {
        val at = base?.first ?: return
        if (refused.stands(server.id, at.toString(), t)) throw ApiError.SignedOut
    }

    /** The access token was refused although it should be valid: force a refresh next time. */
    fun tokenRefused() {
        tokens?.let { if (it.expiresAt != 0L) tokens = it.copy(expiresAt = 1) }
    }

    private suspend fun <T> io(block: suspend () -> T): T = withContext(Dispatchers.IO) {
        try {
            block()
        } catch (e: ApiError) {
            throw e
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val err = ApiError.from(e)
            if (err.unreachable) resetBase()
            throw err
        }
    }

    /** Without an answer to a change that went out, [block] ends in [ApiError.MaybeDone]. */
    private suspend fun <T> sentOnce(body: Once?, block: suspend () -> T): T = try {
        block()
    } catch (e: ApiError) {
        throw if (body?.sent == true && e !is ApiError.ChangeRedirected) ApiError.MaybeDone else e
    }

    /** Whatever the answer [r] says: a change that turned into a GET on the way wasn't carried out. */
    private fun notRedirected(r: Response, method: String) {
        if (!turnedIntoARead(r, method)) return
        r.close()
        throw ApiError.ChangeRedirected(r.request.url.host)
    }

    private suspend fun send(method: String, path: String, body: String?, long: Boolean): Response {
        val u = connect()
        for (attempt in 0..1) {
            val token = token()
            val (_, http, lc) = base ?: throw ApiError.Network
            val once = body?.let { Once(it.toRequestBody(JSON)) }
            val req = Request.Builder().url(u.resolve(path.trimStart('/')) ?: u).header("Authorization", "Bearer $token")
                .method(method, once).build()
            val r = sentOnce(once) { io { (if (once != null) http.forChanges() else if (long) lc else http).newCall(req).await() } }
            if (once != null) notRedirected(r, method)
            if (r.code == 401) {
                r.close()
                if (attempt == 0 && cachedTokens().expiresAt != 0L) {
                    tokenRefused()
                    continue
                }
                throw ApiError.Unauthorized
            }
            return r
        }
        throw ApiError.Unauthorized
    }

    private suspend fun checked(r: Response, max: Long): ByteArray = io {
        r.use {
            val b = it.bytesAtMost(max)
            if (!it.isSuccessful) throw ApiError.Status(it.code, errorDetail(String(b)))
            b
        }
    }

    suspend fun getJson(path: String): JsonElement {
        val b = checked(send("GET", path, null, false), MAX_JSON_BYTES)
        return parseJson(String(b)) ?: throw ApiError.NotHomeAssistant
    }

    suspend fun postJson(path: String, body: JsonElement): JsonElement {
        val b = checked(send("POST", path, body.toString(), false), MAX_JSON_BYTES)
        if (b.isEmpty()) return JsonNull
        return parseJson(String(b)) ?: throw ApiError.NotHomeAssistant
    }

    suspend fun getBytes(path: String): ByteArray = checked(send("GET", path, null, false), MAX_IMAGE_BYTES)

    /** A response to read as a stream (camera streams). Close it when done. */
    suspend fun stream(path: String): Response {
        val r = send("GET", path, null, true)
        if (!r.isSuccessful) {
            r.close()
            throw ApiError.Status(r.code, null)
        }
        return r
    }

    /** POST without the token, to a full address (the mobile app webhook). */
    suspend fun postPlain(url: String, body: JsonElement): Pair<Int, ByteArray> {
        connect()
        val (_, http, _) = base ?: throw ApiError.Network
        val once = Once(body.toString().toRequestBody(JSON))
        val req = Request.Builder().url(url).post(once).build()
        return sentOnce(once) { io { http.forChanges().newCall(req).await().use { notRedirected(it, "POST"); it.code to it.bytesAtMost(MAX_JSON_BYTES) } } }
    }

    /** POST a form without a token (auth endpoints). */
    suspend fun postForm(path: String, form: List<Pair<String, String>>): Pair<Int, ByteArray> {
        val u = connect()
        val (_, http, _) = base ?: throw ApiError.Network
        val fb = FormBody.Builder().apply { form.forEach { (k, v) -> add(k, v) } }.build()
        return io { http.newCall(Request.Builder().url(u.resolve(path)!!).post(fb).build()).await().use { it.code to it.bytesAtMost(1024 * 1024) } }
    }

    /** The client and address for the WebSocket. */
    fun wsClient(): OkHttpClient? = base?.second
}
