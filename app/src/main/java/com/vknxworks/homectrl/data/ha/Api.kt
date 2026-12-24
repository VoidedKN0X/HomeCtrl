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
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket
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
    data object NotHomeAssistant : ApiError()
    data object UntrustedCertificate : ApiError()
    data object PinMismatch : ApiError()
    data object UnknownHost : ApiError()
    data object Refused : ApiError()
    data object Timeout : ApiError()
    data class Tls(val reason: String) : ApiError()
    data object Network : ApiError()
    data object TooLarge : ApiError()
    data class RedirectRefused(val host: String) : ApiError()
    data object Locked : ApiError()
    data object NoAddress : ApiError()
    data object NotConnected : ApiError()
    data class Text(val text: String) : ApiError()
    /** An error result over the WebSocket API: its code ("config_not_found") and message. */
    data class Ha(val code: String, val text: String) : ApiError()

    /** Worth trying the other address (the server can't be reached on this one). */
    val unreachable: Boolean get() = this is UnknownHost || this is Refused || this is Timeout || this is Network

    companion object {
        fun from(e: Throwable): ApiError {
            if (e is ApiError) return e
            if (e is LockedException) return Locked
            if (e is UnreadableException) return if (e.busy) StorageBusy else SignInLost
            var c: Throwable? = e
            while (c != null) {
                when (c) {
                    is Tls.PinMismatchException -> return PinMismatch
                    is RedirectException -> return RedirectRefused(c.host)
                    is CertificateException -> return UntrustedCertificate
                    is javax.net.ssl.SSLPeerUnverifiedException -> return UntrustedCertificate
                    is UnknownHostException -> return UnknownHost
                    is ConnectException -> return Refused
                    is SocketTimeoutException -> return Timeout
                    is TooLargeException -> return TooLarge
                }
                if (c is SSLException && c.cause == null) {
                    val m = c.message.orEmpty()
                    return if (m.contains("Trust anchor") || m.contains("certificate", true)) UntrustedCertificate else Tls(m)
                }
                c = c.cause.takeIf { it !== c }
            }
            return Network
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
        val raw = java.net.Socket()
        try {
            raw.connect(InetSocketAddress(u.host, u.port), 10_000)
            raw.soTimeout = 10_000
            val s = ctx.socketFactory.createSocket(raw, u.host, u.port, true) as SSLSocket
            try { s.startHandshake() } catch (e: Exception) { if (chain == null) throw e } finally { runCatching { s.close() } }
        } finally {
            runCatching { raw.close() }
        }
        val leaf = chain?.firstOrNull() ?: throw CertificateException("no certificate")
        return CertInfo(u.host, leaf.subjectX500Principal.name, sha256(leaf.encoded))
    }
}

/** "host:port" of an address: the key its trusted certificate is kept under. */
fun pinKey(u: HttpUrl): String = "${u.host}:${u.port}"

private fun origin(u: HttpUrl) = "${u.scheme}://${u.host}:${u.port}"

private val baseClient: OkHttpClient by lazy { OkHttpClient.Builder().build() }

/** A client trusting [pin] too, refusing redirects to another server, with [readTimeout] seconds (0: none). */
fun httpClient(pin: String?, readTimeout: Long = 30): OkHttpClient {
    val tm = Tls.Pinned(pin)
    val ctx = SSLContext.getInstance("TLS").apply { init(null, arrayOf(tm), null) }
    return baseClient.newBuilder()
        .sslSocketFactory(ctx.socketFactory, tm)
        .hostnameVerifier(Tls.hostnames(pin))
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(readTimeout, TimeUnit.SECONDS)
        .pingInterval(0, TimeUnit.SECONDS)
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
class Session(server: Server, tokens: Tokens?, private val store: ServerStore?) {
    @Volatile var server: Server = server
        private set
    @Volatile private var base: Triple<HttpUrl, OkHttpClient, OkHttpClient>? = null
    @Volatile private var tokens: Tokens? = tokens
    private val refreshing = Mutex()
    private val connecting = Mutex()

    /** The same server settings (addresses, pins, secret): the session can be kept. */
    fun same(s: Server) = s.urls() == server.urls() && s.pins == server.pins && s.secret == server.secret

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
        val u = (raw.trimEnd('/') + "/").toHttpUrlOrNull() ?: return Result.failure(ApiError.NoAddress)
        val pin = pinFor(u)
        val probe = httpClient(pin, wait).newBuilder().callTimeout(wait, TimeUnit.SECONDS).build()
        return try {
            // /auth/providers needs no token and only Home Assistant answers it like this.
            // The answer is read there too: its text may still be on its way, and Android refuses to wait for the network on the main thread.
            val (code, text) = withContext(Dispatchers.IO) {
                probe.newCall(Request.Builder().url(u.resolve("auth/providers")!!).build()).await().use { it.code to String(it.bytesAtMost(64 * 1024)) }
            }
            when {
                code == 200 && text.contains("\"type\"") -> Result.success(Triple(u, httpClient(pin, 30), httpClient(pin, 0)))
                // A proxy in front of a Home Assistant that is down (or Home Assistant still starting): its status, plainly.
                code >= 500 -> Result.failure(ApiError.Status(code, null))
                else -> Result.failure(ApiError.NotHomeAssistant)
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Result.failure(ApiError.from(e))
        }
    }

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
        val form = FormBody.Builder().add("grant_type", "refresh_token").add("refresh_token", t.refreshToken).add("client_id", server.clientId).build()
        val (code, body) = io { http.newCall(Request.Builder().url(u.resolve("auth/token")!!).post(form).build()).await().use { it.code to String(it.bytesAtMost(64 * 1024)) } }
        if (code == 400 || code == 401 || code == 403) throw ApiError.SignedOut
        if (code != 200) throw ApiError.Status(code, errorDetail(body))
        val v = parseJson(body) ?: throw ApiError.NotHomeAssistant
        val access = v["access_token"].str.orEmpty()
        if (access.isEmpty()) throw ApiError.NotHomeAssistant
        val nt = Tokens(access, t.refreshToken, nowSecs() + (v["expires_in"].long ?: 1800))
        tokens = nt
        store?.let { runCatching { it.setTokens(server.id, nt) } }
        access
    }

    /**
     * A valid access token and the seconds it stays valid, for Home Assistant's own pages in the web view
     * ([force]: a fresh one). A long-lived token is handed over as valid for a day at a time: the page asks again.
     */
    suspend fun tokenForPage(force: Boolean): Pair<String, Long> {
        if (force) tokenRefused()
        val access = token()
        val exp = cachedTokens().expiresAt
        return access to if (exp == 0L) 86_400L else (exp - nowSecs()).coerceAtLeast(60)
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

    private suspend fun send(method: String, path: String, body: String?, long: Boolean): Response {
        val u = connect()
        for (attempt in 0..1) {
            val token = token()
            val (_, http, lc) = base ?: throw ApiError.Network
            val req = Request.Builder().url(u.resolve(path.trimStart('/')) ?: u).header("Authorization", "Bearer $token")
                .method(method, body?.toRequestBody(JSON)).build()
            val r = io { (if (long) lc else http).newCall(req).await() }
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
        val req = Request.Builder().url(url).post(body.toString().toRequestBody(JSON)).build()
        return io { http.newCall(req).await().use { it.code to it.bytesAtMost(MAX_JSON_BYTES) } }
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
