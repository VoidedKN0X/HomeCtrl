package com.vknxworks.homectrl.data.ha

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.URI

/**
 * The rules of the web view that shows Home Assistant's own pages. Pure logic, tested on the JVM:
 * which addresses belong to the server (only those may fill the screen, talk to HomeCtrl or get the sign-in),
 * what happens to every other address, and the messages HomeCtrl and Home Assistant's pages exchange.
 */
object WebRules {
    /** The sign-in's client id and return address, as in every HomeCtrl so far (a loopback address nothing listens on). */
    const val CLIENT_ID = "http://127.0.0.1:47803/"
    const val CALLBACK = "http://127.0.0.1:47803/auth-callback"

    /** "scheme://host:port" with the port always written, lower case; null for anything that isn't http(s). */
    fun origin(url: String): String? {
        val u = runCatching { URI(url.trim()) }.getOrNull() ?: return null
        val scheme = u.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        val host = u.host?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        // A user-info part ("https://server@evil.example") never names the server.
        if (u.rawUserInfo != null) return null
        val port = if (u.port > 0) u.port else if (scheme == "https") 443 else 80
        return "$scheme://$host:$port"
    }

    /** The origins that are this server: its local and its remote address. */
    fun origins(s: Server): Set<String> = s.urls().mapNotNull { origin(it) }.toSet()

    /** An origin the way the web view's message bridge wants it (the port left out when it's the usual one). */
    fun bridgeRule(origin: String): String = origin.removeSuffix(if (origin.startsWith("https://")) ":443" else ":80")

    enum class Main {
        /** The server itself: shown. */
        SERVER,
        /** The sign-in coming back with its code: taken, never loaded. */
        CALLBACK,
        /** Another website: handed to the browser. */
        BROWSER,
        /** Another app's kind of link (mailto:, tel:, geo:, a store link): handed to Android. */
        APP,
        /** Never followed: files, other apps' data, scripts, intents. */
        BLOCKED,
    }

    /** What a navigation of the whole page to [url] does. */
    fun main(url: String, server: Set<String>): Main {
        val t = url.trim()
        if (t.startsWith(CALLBACK + "?") || t == CALLBACK) return Main.CALLBACK
        val o = origin(t)
        if (o != null) return if (o in server) Main.SERVER else Main.BROWSER
        val scheme = t.substringBefore(':', "").lowercase()
        return when (scheme) {
            "mailto", "tel", "sms", "geo", "market" -> Main.APP
            "about" -> if (t == "about:blank") Main.SERVER else Main.BLOCKED
            else -> Main.BLOCKED
        }
    }

    /**
     * Whether anything on the page (a picture, a frame, a script a dashboard embeds) may be fetched from [url].
     * Files and other apps' data never; plain HTTP only from the server itself or an address on your own network.
     */
    fun resource(url: String, server: Set<String>): Boolean {
        val t = url.trim()
        val scheme = t.substringBefore(':', "").lowercase()
        return when (scheme) {
            "https", "wss" -> true
            "http", "ws" -> {
                val o = origin(if (scheme == "ws") "http" + t.substring(2) else t)
                o != null && (o in server || PrivateHosts.isPrivateHost(URI(o).host))
            }
            "data", "blob", "about" -> true
            else -> false
        }
    }

    /** The address the sign-in page opens at. */
    fun authorizeUrl(base: String, state: String): String =
        base.trimEnd('/') + "/auth/authorize?response_type=code&client_id=" + enc(CLIENT_ID) + "&redirect_uri=" + enc(CALLBACK) + "&state=" + enc(state)

    /** The code of a sign-in that came back to [url], when its state is ours; null otherwise. */
    fun callbackCode(url: String, state: String): String? {
        if (main(url, emptySet()) != Main.CALLBACK) return null
        val q = url.substringAfter('?', "").substringBefore('#').split('&').mapNotNull { p ->
            val i = p.indexOf('=')
            if (i < 0) null else dec(p.substring(0, i)) to dec(p.substring(i + 1))
        }.toMap()
        if (state.isEmpty() || q["state"] != state) return null
        return q["code"]?.takeIf { it.isNotEmpty() }
    }

    private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")
    private fun dec(s: String) = runCatching { java.net.URLDecoder.decode(s, "UTF-8") }.getOrDefault("")

    // ------------------------------------------------------------ error answers from the server

    /**
     * A request the web view makes ahead of time, for a page you might open next (a "speculation rule" or a
     * prefetch link the server or a service in front of it, such as Cloudflare's Speed Brain, put into the page).
     * It is never the page on screen, whatever answer it gets.
     */
    fun speculative(headers: Map<String, String>?): Boolean = headers.orEmpty().any { (k, v) ->
        val name = k.lowercase()
        val value = v.lowercase()
        (name == "sec-purpose" || name == "purpose" || name == "x-purpose" || name == "x-moz") && ("prefetch" in value || "prerender" in value || "preview" in value)
    }

    /** In place of a status: the request got no answer at all (no connection, a timeout). */
    const val NO_ANSWER = 0

    /** An error answer (HTTP [status], or [NO_ANSWER]) to a request for a whole page at [url], seen at [at] (milliseconds). */
    data class HttpFailure(val url: String, val status: Int, val at: Long)

    /** How long an error answer may wait for its page to show up before it is taken for a request made ahead of time. */
    const val FAILURE_WAIT_MS = 20_000L

    /** The same page: the part after "#" never reaches the server. */
    fun sameDocument(a: String?, b: String?): Boolean = a != null && b != null && a.substringBefore('#') == b.substringBefore('#')

    /**
     * Whether the page the web view shows or is loading ([shown]) is the one the server answered with an error
     * ([failure]), so HomeCtrl's own page takes its place. An error answer to anything else never does: a picture,
     * a script, a frame, or a page the web view asked for ahead of time and never showed.
     * No answer at all and a server error (5xx) always count; "not allowed" and "not found" (4xx) only while HomeCtrl is still starting
     * the page ([ready] false), so a missing file behind a link inside Home Assistant shows Home Assistant's answer.
     */
    fun pageFailed(failure: HttpFailure?, shown: String?, now: Long, ready: Boolean): Boolean {
        if (failure == null || now - failure.at > FAILURE_WAIT_MS || now < failure.at) return false
        if (!sameDocument(failure.url, shown)) return false
        return failure.status == NO_ANSWER || failure.status >= 500 || (!ready && failure.status >= 400)
    }

    /**
     * HomeCtrl's own check of the only address failed with [e]: whether the page may go on trying. The web view
     * connects in its own way and may get there all the same, so its result counts, not the check's. Not when the
     * check says this isn't Home Assistant or its certificate isn't the trusted one.
     */
    fun pageDecides(addresses: Int, e: ApiError): Boolean = addresses == 1 && (e.unreachable || (e is ApiError.Status && e.code >= 500))

    /**
     * Whether the page at [base] may get the sign-in now. An encrypted address was vouched for by its certificate (the
     * web view shows no page without one that is valid or that you confirmed). A plain http one has nothing like that:
     * only once Home Assistant answered HomeCtrl's own check at exactly this address ([passed]) since it was opened
     * and since the network last changed.
     */
    fun mayHaveToken(base: String?, passed: String?): Boolean {
        val o = origin(base ?: return false) ?: return false
        return o.startsWith("https://") || (passed != null && origin(passed) == o)
    }

    private val NET_ERROR = Regex("ERR_[A-Z0-9_]+")

    /** The web view's own name for a failure ("ERR_CONNECTION_RESET"), without anything that names the server. */
    fun netError(description: CharSequence?): String? = description?.let { NET_ERROR.find(it)?.value }

    /** What a failure of the whole page means ([name]: see [netError]); the web view's own codes lump most of them together. */
    fun pageError(name: String?): ApiError = when {
        name == null -> ApiError.Network
        name.startsWith("ERR_NAME_") || name.startsWith("ERR_DNS_") -> ApiError.UnknownHost
        name == "ERR_CONNECTION_REFUSED" -> ApiError.Refused
        name.endsWith("TIMED_OUT") -> ApiError.Timeout
        name in setOf("ERR_NETWORK_CHANGED", "ERR_NETWORK_IO_SUSPENDED", "ERR_CONNECTION_ABORTED") -> ApiError.Interrupted
        name in setOf("ERR_INTERNET_DISCONNECTED", "ERR_ADDRESS_UNREACHABLE", "ERR_ADDRESS_INVALID", "ERR_NETWORK_ACCESS_DENIED") -> ApiError.NoRoute
        name.startsWith("ERR_CERT_") -> ApiError.UntrustedCertificate
        name.startsWith("ERR_SSL_") || name.startsWith("ERR_BAD_SSL_") -> ApiError.Tls(name)
        name in setOf("ERR_CONNECTION_RESET", "ERR_CONNECTION_CLOSED", "ERR_CONNECTION_FAILED", "ERR_EMPTY_RESPONSE", "ERR_SOCKET_NOT_CONNECTED", "ERR_INCOMPLETE_CHUNKED_ENCODING", "ERR_CONTENT_LENGTH_MISMATCH") ||
            name.startsWith("ERR_HTTP2_") || name.startsWith("ERR_QUIC_") || name.startsWith("ERR_SPDY_") -> ApiError.Closed
        else -> ApiError.Network
    }

    /** A failure that may well be over a second later (a VPN going on or off does this): worth one quiet new try. */
    fun transient(e: ApiError): Boolean = e is ApiError.Interrupted || e is ApiError.NoRoute || e is ApiError.Closed

    // ------------------------------------------------------------ messages

    const val SET_TOKEN = "externalAuthSetToken"
    const val REVOKE_TOKEN = "externalAuthRevokeToken"

    sealed class Msg {
        /** The page wants an access token ([force]: a fresh one). */
        data class GetAuth(val force: Boolean) : Msg()
        /** The person signed out in Home Assistant's profile page. */
        data object Revoke : Msg()
        /** A message on Home Assistant's "external bus". */
        data class Bus(val id: Long?, val type: String, val payload: JsonElement) : Msg()
        /** A file the page made itself (a blob), read out for saving. */
        data class Blob(val name: String, val mime: String, val base64: String) : Msg()
    }

    /** Reads what the page posted. Anything unexpected (also a callback name that isn't the usual one) is dropped. */
    fun parse(text: String): Msg? {
        val v = com.vknxworks.homectrl.data.parseJson(text) as? JsonObject ?: return null
        val type = (v["type"] as? JsonPrimitive)?.content ?: return null
        val p = v["payload"] as? JsonObject
        fun s(o: JsonObject?, k: String) = (o?.get(k) as? JsonPrimitive)?.takeIf { it.isString }?.content
        return when (type) {
            "getExternalAuth" -> if (s(p, "callback") == SET_TOKEN) Msg.GetAuth((p?.get("force") as? JsonPrimitive)?.content == "true") else null
            "revokeExternalAuth" -> if (s(p, "callback") == REVOKE_TOKEN) Msg.Revoke else null
            "externalBus" -> {
                val t = s(p, "type") ?: return null
                Msg.Bus((p?.get("id") as? JsonPrimitive)?.content?.toLongOrNull(), t, p?.get("payload") ?: JsonNull)
            }
            "homectrlBlob" -> Msg.Blob(s(p, "name").orEmpty(), s(p, "mime").orEmpty(), s(p, "data") ?: return null)
            else -> null
        }
    }

    /** What HomeCtrl can do, as Home Assistant's pages ask at start. */
    fun config(version: String): JsonObject = buildJsonObject {
        put("hasSettingsScreen", true)
        put("hasSidebar", false)
        put("canWriteTag", false)
        put("hasExoPlayer", false)
        put("canCommissionMatter", false)
        put("canImportThreadCredentials", false)
        put("hasAssist", false)
        put("hasBarCodeScanner", 0)
        put("canSetupImprov", false)
        put("hasEntityAddTo", false)
        put("hasSplashscreen", true)
        put("appVersion", version)
    }

    /** `window.externalBus(…)` with the answer to message [id]. */
    fun resultJs(id: Long, result: JsonElement): String =
        "window.externalBus&&window.externalBus(" + buildJsonObject { put("id", id); put("type", "result"); put("success", true); put("result", result) } + ");"

    /** `window.externalBus(…)` with a command for the page. */
    fun commandJs(id: Long, command: String, payload: JsonElement? = null): String =
        "window.externalBus&&window.externalBus(" + buildJsonObject { put("id", id); put("type", "command"); put("command", command); if (payload != null) put("payload", payload) } + ");"

    /**
     * Hands the page its access token. The page itself checks once more, in the same moment, that it is one of the
     * server's own ([server]): not another site, and not the web view's own error page in its place.
     */
    fun tokenJs(token: String, expiresIn: Long, server: Set<String>): String =
        "if(" + kotlinx.serialization.json.JsonArray(server.map { JsonPrimitive(bridgeRule(it)) }) + ".indexOf(location.origin)>=0&&window.$SET_TOKEN)" +
            "window.$SET_TOKEN(true," + buildJsonObject { put("access_token", token); put("expires_in", expiresIn) } + ");"

    const val TOKEN_FAILED_JS = "window.$SET_TOKEN&&window.$SET_TOKEN(false);"

    fun revokedJs(ok: Boolean) = "window.$REVOKE_TOKEN&&window.$REVOKE_TOKEN($ok);"

    // ------------------------------------------------------------ where links open

    sealed class Target {
        /** A page of Home Assistant ("/config", "/lovelace/0"). */
        data class Path(val path: String) : Target()
        /** An entity's details dialog. */
        data class MoreInfo(val entityId: String) : Target()
        /** Home Assistant's notifications drawer. */
        data object Notifications : Target()
        /** A screen of HomeCtrl itself: "you", "settings", "add-server", "server/<id>". */
        data class Native(val screen: String) : Target()
    }

    private val ENTITY_ID = Regex("^[a-z0-9_]+\\.[a-z0-9_]+$")
    private val SAFE_PATH = Regex("^[A-Za-z0-9_./~%@:,;=+!*'()&?#-]*$")

    /**
     * Where a homectrl:// link, a launcher shortcut or a notification opens ("entity/light.kitchen", "assist",
     * "dashboard/lovelace/1", "notifications", "settings", …). The links of HomeCtrl 0.1 keep working: their pages
     * are Home Assistant's own now.
     */
    fun target(link: String): Target? {
        val t = link.trim('/')
        val head = t.substringBefore('/')
        val rest = t.substringAfter('/', "")
        fun path(p: String) = if (SAFE_PATH.matches(p) && !p.startsWith("//")) Target.Path(p) else null
        return when (head) {
            "entity", "quick", "camera" -> if (ENTITY_ID.matches(rest)) Target.MoreInfo(rest) else null
            "logbook" -> if (rest.isEmpty()) Target.Path("/logbook") else if (ENTITY_ID.matches(rest)) Target.Path("/logbook?entity_id=$rest") else null
            "notifications" -> Target.Notifications
            "dashboard" -> path("/" + rest.ifEmpty { "lovelace" })
            "navigate" -> path("/$rest")
            "history", "energy", "todo", "calendar", "map", "config" -> Target.Path("/$head")
            "media" -> Target.Path("/media-browser")
            "you", "settings" -> Target.Native(head)
            "server" -> Target.Native(if (rest.isNotEmpty()) "server/$rest" else "you")
            "add-server", "signin" -> Target.Native("add-server")
            "home", "" -> Target.Path("/")
            else -> null
        }
    }

    /** Opens an entity's details in Home Assistant's page (the event every card uses). */
    fun moreInfoJs(entityId: String): String {
        require(ENTITY_ID.matches(entityId))
        return "(function(){var h=document.querySelector('home-assistant');if(h)h.dispatchEvent(new CustomEvent('hass-more-info',{detail:{entityId:'$entityId'},bubbles:true,composed:true}));})();"
    }

    /** "rgb(3, 169, 244)" / "rgba(…)" as 0xAARRGGBB with full opacity; null for anything else. */
    fun cssColour(v: String?): Int? {
        val m = Regex("""rgba?\(\s*(\d{1,3})[,\s]+(\d{1,3})[,\s]+(\d{1,3})""").find(v ?: return null) ?: return null
        val (r, g, b) = m.destructured.toList().map { it.toInt().coerceIn(0, 255) }
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    /** Whether light icons and text go on a colour. */
    fun isDark(argb: Int): Boolean {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return (0.299 * r + 0.587 * g + 0.114 * b) < 150
    }
}
