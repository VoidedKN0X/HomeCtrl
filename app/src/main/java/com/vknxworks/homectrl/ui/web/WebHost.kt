package com.vknxworks.homectrl.ui.web

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Message
import android.provider.MediaStore
import android.util.Base64
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.MimeTypeMap
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.ProfileStore
import androidx.webkit.ServiceWorkerClientCompat
import androidx.webkit.ServiceWorkerControllerCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.vknxworks.homectrl.AppContainer
import com.vknxworks.homectrl.BuildConfig
import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.data.ha.ApiError
import com.vknxworks.homectrl.data.ha.Rest
import com.vknxworks.homectrl.data.ha.Server
import com.vknxworks.homectrl.data.ha.Tls
import com.vknxworks.homectrl.data.ha.Tr
import com.vknxworks.homectrl.data.ha.WebRules
import com.vknxworks.homectrl.data.ha.await
import com.vknxworks.homectrl.data.ha.httpClient
import com.vknxworks.homectrl.data.net.NetFailure
import com.vknxworks.homectrl.data.str
import com.vknxworks.homectrl.ui.errorText
import com.vknxworks.homectrl.ui.lock.AppLock
import com.vknxworks.homectrl.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.io.ByteArrayInputStream

/** What the shell shows over the web view. */
sealed class ShellState {
    /** Home Assistant's page is loading: the splash. */
    data object Loading : ShellState()
    /** The page is drawn and connected. */
    data object Ready : ShellState()
    /** Nothing to show: why, whether signing in again is what helps, and the address that was asked. */
    data class Failed(val text: String, val signedOut: Boolean = false, val address: String? = null, val detail: String? = null) : ShellState()
}

/** The colours Home Assistant's page uses right now: the bar at the top, the page behind the cards, and its accent. */
data class PageLook(val header: Int, val background: Int, val accent: Int) {
    val darkHeader: Boolean get() = WebRules.isDark(header)
    val darkBackground: Boolean get() = WebRules.isDark(background)

    fun save(): String = "$header,$background,$accent"

    companion object {
        fun parse(s: String?): PageLook? = s?.split(',')?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 3 }?.let { PageLook(it[0], it[1], it[2]) }
    }
}

/** Side trips the web page asks for; the screen that is in front carries them out. */
interface ShellHost {
    val activity: Activity
    fun pickFiles(intent: Intent, done: (Array<Uri>?) -> Unit)
    fun askPermissions(names: Array<String>, done: (Boolean) -> Unit)
    fun openNative(screen: String)
}

/**
 * The one web view that shows Home Assistant's own pages, and everything that keeps it safe and quick.
 *
 * It belongs to the app, not to a screen: locking, rotating or Android recreating the screen never reloads the
 * page. Only the active server's two addresses may fill it, talk to HomeCtrl or receive the sign-in; other
 * websites open in the browser; what a dashboard embeds loads without any of that.
 */
@SuppressLint("StaticFieldLeak")
class WebHost(private val c: AppContainer) {
    val state = MutableStateFlow<ShellState>(ShellState.Loading)
    val look = MutableStateFlow<PageLook?>(null)
    /** Whether Back has somewhere to go inside Home Assistant's pages. */
    val canGoBack = MutableStateFlow(false)
    /** Home Assistant's page reports it is connected to the server. */
    val connected = MutableStateFlow(false)
    /** The address in use is the local one. */
    val onLocal = MutableStateFlow(false)
    /** A video the page shows full screen. */
    val fullscreen = MutableStateFlow<View?>(null)

    /** The web view, once there is one (the screen puts it in its window). */
    val view = MutableStateFlow<WebView?>(null)
    private var web: WebView?
        get() = view.value
        set(v) { view.value = v }
    private var wrapper: MutableContextWrapper? = null
    private var serverId: String? = null
    private var origins: Set<String> = emptySet()
    private var pinsUsed: Map<String, String> = emptyMap()
    private var base: String? = null
    private var profile: String? = null
    private var host: ShellHost? = null
    private var loadJob: Job? = null
    private var readyJob: Job? = null
    private var freezeJob: Job? = null
    private var frozen = false
    private var pendingTarget: WebRules.Target? = null

    /** The page is on screen. Behind another screen of HomeCtrl it doesn't open an entity's details. */
    private var shown = false
    private var lockedAuth = false
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null
    private var commandId = 1000L
    private var timed = false
    /** A load of the whole page is under way (between its start and its end). */
    private var pageLoading = false
    /** The last error answer to a request for a whole page; it only counts when that page is the one shown. */
    private var failure: WebRules.HttpFailure? = null
    private var failureText = ""
    private var failureDetail: String? = null
    private var transient = false
    /** HomeCtrl's own check of the only address failed (why, and in technical terms); the page still tries. */
    private var checkFailed: Pair<String, String?>? = null
    private var deadlineJob: Job? = null
    /** The page's first bytes arrived. */
    private var committed = false
    /** This load got no answer: what the web view shows and finishes now is its own error page. */
    private var noPage = false
    private var retried = false
    /** The address where Home Assistant answered HomeCtrl's own check, for this load and this network. */
    private var passed: String? = null
    private var authJob: Job? = null
    private var quietJob: Job? = null
    private var authWaits = false
    private var loadedAt = 0L
    private val prefs by lazy { c.context.getSharedPreferences("shell", Context.MODE_PRIVATE) }

    /** A details dialog HomeCtrl opened by script (a notification's entity): Back closes it. */
    val scriptDialog = MutableStateFlow(false)

    private fun main(block: () -> Unit) {
        c.appScope.launch(Dispatchers.Main.immediate) { block() }
    }

    /** The saved colours of [id]'s pages, for a splash that already looks like them. */
    fun savedLook(id: String?): PageLook? = id?.let { PageLook.parse(prefs.getString("look_$it", null)) }

    // ------------------------------------------------------------ showing a server

    /** Shows [s]: keeps the page that is there when it's the same server, loads it otherwise. Main thread. */
    fun show(s: Server) {
        val same = serverId == s.id && origins == WebRules.origins(s) && pinsUsed == s.pins && web != null
        if (same && state.value !is ShellState.Failed) return
        load(s, fresh = !same)
    }

    /** Loads the server's page again (Retry, Reload). */
    fun reload() {
        val s = serverId?.let { c.servers.get(it) } ?: c.activeServer() ?: return
        // Your own tap: a sign-in the server refused may go out once more.
        c.hub.refused.forget(s.id)
        load(s, fresh = false)
    }

    private fun load(s: Server, fresh: Boolean) {
        loadJob?.cancel()
        readyJob?.cancel()
        deadlineJob?.cancel()
        authJob?.cancel()
        quietJob?.cancel()
        passed = null
        checkFailed = null
        committed = false
        noPage = false
        retried = false
        loadedAt = android.os.SystemClock.elapsedRealtime()
        if (fresh || serverId != s.id) {
            destroyWeb()
            look.value = savedLook(s.id)
        }
        serverId = s.id
        origins = WebRules.origins(s)
        pinsUsed = s.pins
        connected.value = false
        failure = null
        state.value = ShellState.Loading
        if (!s.signedIn) {
            state.value = ShellState.Failed(Tr.t(R.string.err_signed_out), signedOut = true)
            return
        }
        val w = web ?: createWeb(s) ?: return
        resumeNow()
        // The address that worked last time loads at once; both addresses are asked meanwhile, and the page
        // moves when that one no longer answers. (The sign-in is checked when the page asks for its token.)
        val urls = s.urls()
        val last = prefs.getString("base_${s.id}", null)?.takeIf { it in urls } ?: urls.singleOrNull()
        if (last != null) {
            base = last
            onLocal.value = last == s.internalUrl.trim().trimEnd('/')
            w.loadUrl("$last/?external_auth=1")
        }
        loadJob = c.appScope.launch(Dispatchers.Main.immediate) {
            val session = c.hub.session(s.id)
            if (session == null) {
                state.value = ShellState.Failed(Tr.t(R.string.err_no_address))
                return@launch
            }
            val now = try {
                session.resetBase()
                session.connectQuickly().toString().trimEnd('/')
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                val detail = session.trouble()
                if (WebRules.pageDecides(urls.size, ApiError.from(e))) {
                    if (web === w && state.value is ShellState.Loading) {
                        checkFailed = errorText(e) to detail
                        pageDeadline(w)
                    }
                    return@launch
                }
                // Neither address answers.
                if (web === w) {
                    w.stopLoading()
                    w.loadUrl("about:blank")
                }
                state.value = ShellState.Failed(errorText(e), address = s.urls().joinToString("\n"), detail = detail)
                return@launch
            }
            if (web !== w) return@launch
            passed = now
            prefs.edit().putString("base_${s.id}", now).apply()
            val localStopped = last != null && now != last && last == s.internalUrl.trim().trimEnd('/')
            if (last == null || localStopped) {
                base = now
                onLocal.value = session.onLocal
                w.loadUrl("$now/?external_auth=1")
            }
        }
    }

    /**
     * Starts loading the active server's page before the first screen is drawn (called when the app's window is
     * being made), so the page and the screen get ready side by side.
     */
    fun preload() {
        if (web != null || serverId != null) return
        c.appScope.launch(Dispatchers.Main) {
            purge()
            c.settings.current()
            if (web != null || serverId != null) return@launch
            val s = c.activeServer() ?: return@launch
            if (c.vault.enabled && !AppLock.unlocked) return@launch
            show(s)
        }
    }

    /** The app unlocked: a page that waited for its token gets it, a load that stopped at the lock starts again. */
    fun onUnlocked() = main {
        if (lockedAuth) {
            lockedAuth = false
            answerAuth(false)
        } else if (state.value is ShellState.Loading && web?.url == null) {
            serverId?.let { c.servers.get(it) }?.let { load(it, fresh = false) }
        }
    }

    /** The server was signed out or removed: its page and everything the page stored go. */
    fun forget(id: String) = main {
        if (serverId == id) {
            runCatching { web?.clearCache(true) }
            destroyWeb()
            serverId = null
            state.value = ShellState.Loading
        }
        prefs.edit().remove("look_$id").remove("base_$id").apply()
        wipe(id)
    }

    /**
     * The storage profile of server [id]. Its name changes every time the server's data is wiped, so a new sign-in
     * never meets the old one's data, also when Android only lets the old profile go a moment later.
     */
    private fun profileName(id: String) = "server-" + id.filter { it.isLetterOrDigit() || it == '-' }.take(48) + "-" + prefs.getInt("gen_$id", 0)

    private fun multiProfile() = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)

    /** Deletes what the pages of server [id] stored (cookies, local storage, caches, service workers). */
    private fun wipe(id: String) {
        runCatching {
            if (multiProfile()) {
                val name = profileName(id)
                // Emptied at once; the profile itself is deleted as soon as the web view has let go of it.
                ProfileStore.getInstance().getProfile(name)?.let { p ->
                    runCatching { p.webStorage.deleteAllData() }
                    runCatching { p.cookieManager.removeAllCookies(null) }
                }
                // (Android only lets go of a profile that was used when HomeCtrl starts the next time.)
                prefs.edit().putInt("gen_$id", prefs.getInt("gen_$id", 0) + 1).putStringSet("old_profiles", prefs.getStringSet("old_profiles", emptySet()).orEmpty() + name).apply()
            } else {
                // One shared store on old web views: everything goes; the other servers' pages only lose their cache.
                CookieManager.getInstance().removeAllCookies(null)
                WebStorage.getInstance().deleteAllData()
                WebView(c.context).apply { clearCache(true); destroy() }
            }
        }
    }

    /** Deletes the emptied profiles of signed-out servers, before any web view of this start uses one; true when none is left. */
    private fun purge(): Boolean {
        val old = prefs.getStringSet("old_profiles", emptySet()).orEmpty()
        if (old.isEmpty() || !multiProfile()) return true
        val left = old.filter { name -> name == profile || runCatching { ProfileStore.getInstance().deleteProfile(name) }.isFailure && runCatching { name in ProfileStore.getInstance().allProfileNames }.getOrDefault(true) }.toSet()
        prefs.edit().putStringSet("old_profiles", left).apply()
        return left.isEmpty()
    }

    private fun destroyWeb() {
        readyJob?.cancel()
        authJob?.cancel()
        quietJob?.cancel()
        deadlineJob?.cancel()
        hideFullscreen()
        web?.let { w ->
            (w.parent as? ViewGroup)?.removeView(w)
            w.stopLoading()
            w.destroy()
        }
        web = null
        wrapper = null
        profile = null
        pageLoading = false
        failure = null
        canGoBack.value = false
        scriptDialog.value = false
        frozen = false
    }

    // ------------------------------------------------------------ the web view

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWeb(s: Server): WebView? {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            state.value = ShellState.Failed(Tr.t(R.string.web_view_too_old))
            return null
        }
        val ctx = MutableContextWrapper(host?.activity ?: c.context)
        val w = try {
            WebView(ctx)
        } catch (e: Exception) {
            state.value = ShellState.Failed(Tr.t(R.string.web_view_missing))
            return null
        }
        // Each server keeps its own cookies, storage and cache, so signing out of one wipes only that one.
        profile = null
        purge()
        if (multiProfile()) runCatching {
            val name = profileName(s.id)
            ProfileStore.getInstance().getOrCreateProfile(name)
            WebViewCompat.setProfile(w, name)
            profile = name
        }
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
        w.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            allowFileAccess = false
            allowContentAccess = false
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            safeBrowsingEnabled = false
            setGeolocationEnabled(false)
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = false
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
            @Suppress("DEPRECATION")
            saveFormData = false
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString = "$userAgentString HomeCtrl/${BuildConfig.VERSION_NAME.substringBefore('-')}"
        }
        runCatching {
            val cookies = if (profile != null) ProfileStore.getInstance().getProfile(profile!!)?.cookieManager else CookieManager.getInstance()
            cookies?.setAcceptThirdPartyCookies(w, false)
        }
        // Off screen the page's process counts for nothing: Android may freeze it (no CPU at all) and, when memory
        // is short, take it; the page then loads again when you come back.
        w.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, true)
        w.overScrollMode = View.OVER_SCROLL_NEVER
        w.isVerticalScrollBarEnabled = false
        w.isHorizontalScrollBarEnabled = false
        w.isHapticFeedbackEnabled = true
        w.setBackgroundColor(look.value?.background ?: defaultBackground())
        w.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        // Home Assistant's pages talk to HomeCtrl through this object, which only exists in pages of the server's
        // own addresses; a frame inside them is never listened to.
        val allowed = origins
        WebViewCompat.addWebMessageListener(w, "externalAppV2", allowed.map { WebRules.bridgeRule(it) }.toSet()) { _, message, sourceOrigin, isMainFrame, _ ->
            if (!isMainFrame || WebRules.origin(sourceOrigin.toString()) !in allowed) return@addWebMessageListener
            val text = message.data ?: return@addWebMessageListener
            onMessage(WebRules.parse(text) ?: return@addWebMessageListener)
        }
        w.webViewClient = Client()
        w.webChromeClient = Chrome()
        w.setDownloadListener { url, _, disposition, mime, _ -> download(url, disposition, mime) }
        // What the page's service worker fetches follows the same rules as the page.
        runCatching {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.SERVICE_WORKER_BASIC_USAGE)) {
                val sw = if (profile != null) ProfileStore.getInstance().getProfile(profile!!)?.serviceWorkerController else null
                val client = object : ServiceWorkerClientCompat() {
                    override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse? = if (WebRules.resource(request.url.toString(), allowed)) null else refused()
                }
                if (sw != null) {
                    sw.setServiceWorkerClient(object : android.webkit.ServiceWorkerClient() {
                        override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse? = client.shouldInterceptRequest(request)
                    })
                    sw.serviceWorkerWebSettings.allowContentAccess = false
                    sw.serviceWorkerWebSettings.allowFileAccess = false
                } else {
                    val d = ServiceWorkerControllerCompat.getInstance()
                    d.setServiceWorkerClient(client)
                    d.serviceWorkerWebSettings.allowContentAccess = false
                    d.serviceWorkerWebSettings.allowFileAccess = false
                }
            }
        }
        web = w
        wrapper = ctx
        applyTextSize()
        return w
    }

    private fun defaultBackground(): Int {
        val night = (c.context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        return if (night) 0xFF111111.toInt() else 0xFFFAFAFA.toInt()
    }

    private fun refused() = WebResourceResponse("text/plain", "utf-8", 403, "Refused", emptyMap(), ByteArrayInputStream(ByteArray(0)))

    /** The screen in front (null when HomeCtrl's page isn't on screen). The web view borrows its window for dialogs. */
    fun attach(h: ShellHost?) {
        host = h
        wrapper?.baseContext = h?.activity ?: c.context
        applyTextSize()
    }

    /** The page's text follows the phone's font size setting, as HomeCtrl's own screens do. */
    private fun applyTextSize() {
        val scale = (host?.activity ?: c.context).resources.configuration.fontScale
        // (Up to 130 %: beyond that Home Assistant's tiles, which have a fixed height, cut their second line.)
        val zoom = (100 * scale).toInt().coerceIn(85, 130)
        web?.settings?.let { if (it.textZoom != zoom) it.textZoom = zoom }
    }

    /** Runs a script in the page, only while the page is the server's own. */
    private fun run(js: String) {
        val w = web ?: return
        if (WebRules.origin(w.url.orEmpty()) !in origins) return
        w.evaluateJavascript(js, null)
    }

    // ------------------------------------------------------------ messages from the page

    private fun onMessage(m: WebRules.Msg) {
        when (m) {
            is WebRules.Msg.GetAuth -> answerAuth(m.force)
            WebRules.Msg.Revoke -> signOutFromPage()
            is WebRules.Msg.Blob -> saveBytes(m.name, m.mime, runCatching { Base64.decode(m.base64, Base64.DEFAULT) }.getOrNull() ?: return)
            is WebRules.Msg.Bus -> when (m.type) {
                "config/get" -> m.id?.let { run(WebRules.resultJs(it, WebRules.config(BuildConfig.VERSION_NAME))) }
                "config_screen/show" -> host?.openNative("you")
                "theme-update" -> readLook()
                "frontend/loaded" -> {
                    readLook()
                    becomeReady()
                }
                "connection-status" -> when ((m.payload as? JsonObject)?.get("event").str) {
                    "connected" -> {
                        connected.value = true
                        // A page that was already drawn (a reload inside Home Assistant) has no splash to wait for.
                        if (state.value is ShellState.Loading) scheduleReady(1500)
                    }
                    "disconnected" -> connected.value = false
                    "auth-invalid" -> state.value = ShellState.Failed(Tr.t(R.string.err_signed_out), signedOut = true)
                }
                "haptic" -> haptic((m.payload as? JsonObject)?.get("hapticType").str)
            }
        }
    }

    private fun becomeReady() {
        readyJob?.cancel()
        if (state.value is ShellState.Loading) {
            state.value = ShellState.Ready
            retried = false
            checkFailed = null
            // Tells Android the app is usable now (its "fully drawn" time is what start-up is measured by).
            if (!timed) {
                timed = true
                runCatching { host?.activity?.reportFullyDrawn() }
            }
        }
        openPending()
    }

    /** What waited for the page: the page's own start-up navigation, or its return to the screen, settles first. */
    private fun openPending() {
        if (pendingTarget == null) return
        c.appScope.launch(Dispatchers.Main) {
            delay(400)
            if (!shown || state.value !is ShellState.Ready) return@launch
            val t = pendingTarget ?: return@launch
            pendingTarget = null
            go(t)
        }
    }

    private fun scheduleReady(ms: Long) {
        readyJob?.cancel()
        readyJob = c.appScope.launch(Dispatchers.Main) {
            delay(ms)
            readLook()
            becomeReady()
        }
    }

    private fun answerAuth(force: Boolean) {
        val id = serverId ?: return
        // (Asked again while the first one still waits for the check: one answer is enough.)
        if (authWaits) authJob?.cancel()
        authWaits = false
        authJob = c.appScope.launch(Dispatchers.Main.immediate) {
            val session = c.hub.session(id)
            try {
                // A page on an encrypted address doesn't wait for a check that may hang; one on plain http does.
                authWaits = !WebRules.mayHaveToken(base, passed)
                if (authWaits) loadJob?.join()
                var tries = 0
                while (!WebRules.mayHaveToken(base, passed)) {
                    val at = base ?: throw ApiError.NoAddress
                    if (session?.answers(at) == true) passed = at
                    else if (++tries >= 3 && state.value !is ShellState.Loading) throw ApiError.Timeout
                    else delay(3_000)
                }
                authWaits = false
                // (Unsealing the sign-in stays off the main thread.)
                val (token, secs) = withContext(Dispatchers.Default) { session?.tokenForPage(force) } ?: throw ApiError.SignedOut
                run(WebRules.tokenJs(token, secs, origins))
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                when (ApiError.from(e)) {
                    // Locked: the page waits; it gets its token after the unlock.
                    is ApiError.Locked -> lockedAuth = true
                    is ApiError.SignedOut, is ApiError.Unauthorized -> {
                        run(WebRules.TOKEN_FAILED_JS)
                        state.value = ShellState.Failed(Tr.t(R.string.err_signed_out), signedOut = true)
                    }
                    is ApiError.SignInLost -> state.value = ShellState.Failed(errorText(e), signedOut = true)
                    // The page isn't told that signing in failed: it would take that for signed out.
                    is ApiError.StorageBusy -> state.value = ShellState.Failed(errorText(e))
                    else -> {
                        run(WebRules.TOKEN_FAILED_JS)
                        if (state.value is ShellState.Loading) state.value = ShellState.Failed(errorText(e), address = base, detail = session?.trouble())
                    }
                }
            }
        }
    }

    /** "Log out" in Home Assistant's profile page signs HomeCtrl out of this server. */
    private fun signOutFromPage() {
        val id = serverId ?: return
        c.appScope.launch {
            if (c.signOut(id, remove = false)) withContext(Dispatchers.Main) { toast(c.context, Tr.t(R.string.signed_out)) }
        }
    }

    private fun haptic(type: String?) {
        val w = web ?: return
        val k = when (type) {
            "success" -> HapticFeedbackConstants.CONFIRM
            "warning", "failure" -> HapticFeedbackConstants.REJECT
            "light", "selection" -> HapticFeedbackConstants.CLOCK_TICK
            "medium" -> HapticFeedbackConstants.KEYBOARD_TAP
            "heavy" -> HapticFeedbackConstants.LONG_PRESS
            else -> return
        }
        w.performHapticFeedback(k)
    }

    /** Reads the colours of Home Assistant's theme from the page, for the bars, the splash and HomeCtrl's own pages over it. */
    private fun readLook() {
        val w = web ?: return
        if (WebRules.origin(w.url.orEmpty()) !in origins) return
        w.evaluateJavascript(LOOK_JS) { raw ->
            val v = com.vknxworks.homectrl.data.parseJson(raw ?: return@evaluateJavascript)
            val o = (if (v is JsonPrimitive && v.isString) com.vknxworks.homectrl.data.parseJson(v.content) else v) as? JsonObject ?: return@evaluateJavascript
            val bg = WebRules.cssColour(o["bg"].str) ?: return@evaluateJavascript
            val l = PageLook(WebRules.cssColour(o["header"].str) ?: bg, bg, WebRules.cssColour(o["accent"].str) ?: bg)
            // Who is signed in, for HomeCtrl's own pages.
            val user = o["user"].str?.take(80)
            val sid = serverId
            if (!user.isNullOrEmpty() && sid != null && c.servers.get(sid)?.userName != user) c.appScope.launch { c.servers.update(sid) { it.copy(userName = user) } }
            if (l != look.value) {
                look.value = l
                w.setBackgroundColor(l.background)
                serverId?.let { prefs.edit().putString("look_$it", l.save()).apply() }
            }
        }
    }

    // ------------------------------------------------------------ links, notifications, shortcuts

    /** Opens what a link, a shortcut or a notification points at, now or as soon as the page is ready and on screen. */
    fun open(t: WebRules.Target) = main {
        if (shown && state.value is ShellState.Ready) go(t) else pendingTarget = t
    }

    private fun go(t: WebRules.Target) {
        when (t) {
            is WebRules.Target.Path -> run(WebRules.commandJs(commandId++, "navigate", JsonObject(mapOf("path" to JsonPrimitive(t.path)))))
            is WebRules.Target.MoreInfo -> {
                run(WebRules.moreInfoJs(t.entityId))
                scriptDialog.value = true
            }
            WebRules.Target.Notifications -> run(WebRules.commandJs(commandId++, "notifications/show"))
            is WebRules.Target.Native -> host?.openNative(t.screen)
        }
    }

    fun goBack() {
        val w = web ?: return
        if (scriptDialog.value && WebRules.origin(w.url.orEmpty()) in origins) {
            // The browser's own Back skips what a script opened; the page's history doesn't. When the dialog was
            // closed another way meanwhile, Back does what it would have done.
            scriptDialog.value = false
            w.evaluateJavascript("(function(){if(history.state&&history.state.dialog){history.back();return 1}return 0})()") { r ->
                if (r?.trim() != "1") {
                    if (w.canGoBack()) w.goBack() else host?.activity?.moveTaskToBack(true)
                }
            }
            return
        }
        if (w.canGoBack()) w.goBack()
    }

    // ------------------------------------------------------------ on screen, hidden

    /**
     * HomeCtrl's page is on screen ([visible]) or not. Hidden behind another screen of HomeCtrl the page only stops
     * drawing; with the whole app in the background or locked ([away]) it is told to close its connection a
     * moment later and its timers stop, so nothing runs until you come back.
     */
    fun setVisible(visible: Boolean, away: Boolean) {
        val w = web
        shown = visible
        if (visible) {
            resumeNow()
            openPending()
            return
        }
        freezeJob?.cancel()
        w?.onPause()
        if (away && w != null && !frozen) {
            freezeJob = c.appScope.launch(Dispatchers.Main) {
                delay(FREEZE_AFTER_MS)
                run("document.dispatchEvent(new Event('freeze'));")
                delay(400)
                if (timerHolds == 0) web?.pauseTimers()
                frozen = true
            }
        }
    }

    private fun resumeNow() {
        freezeJob?.cancel()
        val w = web ?: return
        w.resumeTimers()
        w.onResume()
        if (frozen) {
            frozen = false
            // Back after a while: when the other address turned out to be the one to use (you came home), the
            // page moves to it now; otherwise it reconnects where it was.
            val id = serverId
            val want = id?.let { prefs.getString("base_$it", null) }
            val srv = id?.let { c.servers.get(it) }
            if (want != null && want != base && srv != null && want in srv.urls() && state.value is ShellState.Ready) load(srv, fresh = false)
            else run("document.dispatchEvent(new Event('resume'));")
        }
    }

    /** The network changed: a page that failed loads again, and a page on the remote address looks for the local one. */
    fun networkChanged() = main {
        val s = serverId?.let { c.servers.get(it) } ?: return@main
        c.hub.session(s.id)?.resetBase()
        passed = null
        val now = state.value
        // (Also a page that is still trying after the check failed on the old network.)
        if ((now is ShellState.Failed && !now.signedOut) || (now is ShellState.Loading && checkFailed != null)) {
            if (host != null) load(s, fresh = false)
            return@main
        }
        if (s.urls().size < 2 || host == null) return@main
        c.appScope.launch(Dispatchers.Main) {
            val session = c.hub.session(s.id) ?: return@launch
            session.resetBase()
            val now = runCatching { session.connectQuickly().toString().trimEnd('/') }.getOrNull() ?: return@launch
            passed = now
            if (now != base && serverId == s.id) {
                prefs.edit().putString("base_${s.id}", now).apply()
                load(s, fresh = false)
            }
        }
    }

    // ------------------------------------------------------------ downloads

    private fun download(url: String, disposition: String?, mime: String?) {
        when {
            url.startsWith("blob:") -> run(BLOB_JS.replace("__URL__", url.replace("\\", "").replace("'", "")).replace("__NAME__", ""))
            url.startsWith("data:") -> {
                val head = url.substringBefore(',')
                val body = url.substringAfter(',', "")
                val bytes = runCatching { if (head.endsWith(";base64")) Base64.decode(body, Base64.DEFAULT) else Uri.decode(body).toByteArray() }.getOrNull() ?: return
                val m = head.removePrefix("data:").substringBefore(';').ifEmpty { "application/octet-stream" }
                saveBytes("", m, bytes)
            }
            WebRules.origin(url) in origins -> {
                val id = serverId ?: return
                val name = URLUtil.guessFileName(url, disposition, mime)
                toast(c.context, Tr.f(R.string.downloading_name, name))
                c.appScope.launch(Dispatchers.IO) {
                    val ok = runCatching {
                        val u = url.toHttpUrlOrNull() ?: error("address")
                        val pin = c.servers.get(id)?.pins?.get("${u.host}:${u.port}")
                        // Home Assistant's download links carry their own short-lived signature; a path without one gets the sign-in.
                        val rb = Request.Builder().url(u)
                        if (u.queryParameter("authSig") == null) c.hub.session(id)?.let { s -> rb.header("Authorization", "Bearer " + s.token()) }
                        httpClient(pin, 0).newCall(rb.build()).await().use { r ->
                            if (!r.isSuccessful) error("status")
                            saveStream(name, r.header("Content-Type")?.substringBefore(';') ?: mime ?: "application/octet-stream") { out -> r.body!!.byteStream().copyTo(out) }
                        }
                    }.isSuccess
                    withContext(Dispatchers.Main) { toast(c.context, if (ok) Tr.f(R.string.saved_to_downloads, name) else Tr.t(R.string.download_failed)) }
                }
            }
            else -> openOutside(url)
        }
    }

    private fun saveBytes(name: String, mime: String, bytes: ByteArray) {
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
        val n = name.ifBlank { "home-assistant" + (ext?.let { ".$it" } ?: "") }.replace('/', '_').take(120)
        c.appScope.launch(Dispatchers.IO) {
            val ok = runCatching { saveStream(n, mime.ifEmpty { "application/octet-stream" }) { it.write(bytes) } }.isSuccess
            withContext(Dispatchers.Main) { toast(c.context, if (ok) Tr.f(R.string.saved_to_downloads, n) else Tr.t(R.string.download_failed)) }
        }
    }

    /** Into the phone's Downloads folder (Android's shared storage needs no permission for an app's own new files). */
    private fun saveStream(name: String, mime: String, write: (java.io.OutputStream) -> Unit) {
        val r = c.context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("no file")
        try {
            r.openOutputStream(uri)!!.use(write)
            r.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            r.delete(uri, null, null)
            throw e
        }
    }

    /** Another website or another app's link: out of HomeCtrl, without anything of the sign-in. */
    private fun openOutside(url: String) {
        val ctx = host?.activity ?: return
        try {
            AppLock.expectReturn()
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE))
        } catch (_: ActivityNotFoundException) {
            toast(ctx, Tr.t(R.string.couldnt_open_link))
        } catch (_: SecurityException) {
            toast(ctx, Tr.t(R.string.couldnt_open_link))
        }
    }

    fun hideFullscreen() {
        if (fullscreen.value == null) return
        fullscreen.value = null
        runCatching { fullscreenCallback?.onCustomViewHidden() }
        fullscreenCallback = null
    }

    // ------------------------------------------------------------ the page's requests

    private inner class Client : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val url = request.url.toString()
            if (!request.isForMainFrame) return !WebRules.resource(url, origins)
            return when (WebRules.main(url, origins)) {
                WebRules.Main.SERVER -> false
                WebRules.Main.BROWSER, WebRules.Main.APP -> {
                    // Only what you tapped leaves HomeCtrl; a page can't send you to a website by itself.
                    if (request.hasGesture() || !request.isRedirect) openOutside(url)
                    // The server's own page answers with a redirect to somewhere else (a sign-in page in front of it):
                    // nothing would ever be drawn, so that is said.
                    else if (state.value is ShellState.Loading && !committed) view.post {
                        if (web === view && state.value is ShellState.Loading) giveUp(errorText(ApiError.RedirectRefused(request.url.host.orEmpty())), null)
                    }
                    true
                }
                WebRules.Main.CALLBACK, WebRules.Main.BLOCKED -> true
            }
        }

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            val url = request.url.toString()
            // Pages asked for ahead of time are never sent: Home Assistant moves between its pages by itself.
            if (WebRules.speculative(request.requestHeaders)) return refused()
            if (request.isForMainFrame) return if (WebRules.main(url, origins) == WebRules.Main.SERVER) null else refused()
            return if (WebRules.resource(url, origins)) null else refused()
        }

        @SuppressLint("WebViewClientOnReceivedSslError")
        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
            // A self-signed certificate is accepted only when it is exactly the one you confirmed for this address.
            val u = error.url?.toHttpUrlOrNull()
            val pin = u?.let { pinsUsed["${it.host}:${it.port}"] }
            val cert = error.certificate?.x509Certificate
            if (pin != null && cert != null && Tls.sha256(cert.encoded).equals(pin, ignoreCase = true)) {
                handler.proceed()
                return
            }
            handler.cancel()
            if (u != null && WebRules.origin(u.toString()) in origins && WebRules.origin(view.url ?: base.orEmpty()) == WebRules.origin(u.toString())) {
                state.value = ShellState.Failed(Tr.t(if (pin != null) R.string.err_pin_mismatch else R.string.err_untrusted), address = base)
            }
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (!request.isForMainFrame) return
            if (error.errorCode == ERROR_UNKNOWN && state.value is ShellState.Ready) return
            // (As for an error answer below: only when it is the page itself that got no answer.)
            if (WebRules.speculative(request.requestHeaders)) return
            noPage = true
            val name = WebRules.netError(error.description)
            val why = WebRules.pageError(name)
            failureDetail = "WebView ${name ?: error.errorCode} · ${sinceLoad()}"
            failureText = errorText(why)
            transient = WebRules.transient(why)
            failure = WebRules.HttpFailure(request.url.toString(), WebRules.NO_ANSWER, android.os.SystemClock.elapsedRealtime())
            if (pageLoading) checkFailure(view.url)
        }

        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
            // Only an error answer for the page itself matters here: a proxy in front of a Home Assistant that is
            // down answers 502/503/504 with its own page. A picture, a script or a frame that fails is the page's
            // own business, and so is a page the web view asks for ahead of time (Cloudflare tells it to, and then
            // answers 503 to exactly those requests): that one is never shown, so it must never take the page away.
            if (!request.isForMainFrame) return
            if (WebRules.speculative(request.requestHeaders)) return
            failureDetail = null
            failure = WebRules.HttpFailure(request.url.toString(), errorResponse.statusCode, android.os.SystemClock.elapsedRealtime())
            if (pageLoading) checkFailure(view.url)
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            pageLoading = true
            canGoBack.value = view.canGoBack()
            scriptDialog.value = false
            checkFailure(url)
        }

        override fun onPageCommitVisible(view: WebView, url: String?) {
            if (!noPage && WebRules.origin(url.orEmpty()) in origins) committed = true
            checkFailure(url)
        }

        override fun onPageFinished(view: WebView, url: String?) {
            canGoBack.value = view.canGoBack()
            // (Home Assistant's own router moving to another page can end up here too: nothing was loaded then.)
            val failed = pageLoading && checkFailure(url)
            pageLoading = false
            // Home Assistant says when its first screen is drawn; a page that never does is shown after a while,
            // so its own message can be read.
            if (!failed && !noPage && state.value is ShellState.Loading && WebRules.origin(url.orEmpty()) in origins) scheduleReady(12_000)
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
            canGoBack.value = view.canGoBack()
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            // Android took the page's process (memory): the page is made again when HomeCtrl is in front.
            val s = serverId?.let { c.servers.get(it) }
            destroyWeb()
            if (s != null) {
                state.value = ShellState.Loading
                if (host != null) load(s, fresh = false)
            }
            return true
        }
    }

    /**
     * The page on screen (or on its way) is the one the server answered with an error: HomeCtrl's own page takes its
     * place, after the server's other address was tried. True when it was.
     */
    private fun checkFailure(shown: String?): Boolean {
        val f = failure ?: return false
        if (!WebRules.pageFailed(f, shown, android.os.SystemClock.elapsedRealtime(), state.value is ShellState.Ready)) return false
        failure = null
        val at = base
        if (f.status == WebRules.NO_ANSWER && transient && !retried && at != null) {
            // One quiet new try after a moment, behind the start screen; the next failure is said.
            retried = true
            readyJob?.cancel()
            state.value = ShellState.Loading
            quietJob?.cancel()
            quietJob = c.appScope.launch(Dispatchers.Main) {
                delay(QUIET_RETRY_MS)
                if (base == at && state.value is ShellState.Loading) openPage(at)
            }
            return true
        }
        retryOtherAddress(if (f.status == WebRules.NO_ANSWER) failureText else Tr.f(R.string.err_status, f.status, "").trim())
        return true
    }

    /** Opens the address that failed in the phone's browser, to see what the server says there. */
    fun openInBrowser(address: String) {
        val first = address.lineSequence().firstOrNull { it.isNotBlank() } ?: return
        if (WebRules.origin(first) != null) openOutside(first)
    }

    /** The check of the only address failed: the page gets a while longer, then the check's reason is shown. */
    private fun pageDeadline(w: WebView) {
        deadlineJob?.cancel()
        deadlineJob = c.appScope.launch(Dispatchers.Main) {
            delay(PAGE_START_MS)
            // (On plain http a page can't be drawn as long as the check fails: it gets no sign-in.)
            if (committed && WebRules.mayHaveToken(base, passed)) delay(PAGE_DRAW_MS)
            val (text, detail) = checkFailed ?: return@launch
            if (web === w && state.value is ShellState.Loading) giveUp(text, listOfNotNull(detail, "WebView · ${sinceLoad()}").joinToString(" / "))
        }
    }

    private fun sinceLoad() = NetFailure.seconds(android.os.SystemClock.elapsedRealtime() - loadedAt)

    private fun openPage(at: String) {
        committed = false
        noPage = false
        failure = null
        loadedAt = android.os.SystemClock.elapsedRealtime()
        web?.loadUrl("$at/?external_auth=1")
    }

    private fun giveUp(text: String, detail: String?) {
        web?.stopLoading()
        web?.loadUrl("about:blank")
        state.value = ShellState.Failed(text, address = base, detail = detail)
    }

    /** The address in use stopped answering: the other one is tried before saying so. */
    private fun retryOtherAddress(text: String) {
        val id = serverId ?: return
        val page = failureDetail
        web?.stopLoading()
        readyJob?.cancel()
        loadJob?.cancel()
        deadlineJob?.cancel()
        checkFailed?.let { (why, detail) ->
            // There is no other one, and HomeCtrl couldn't reach this one either a moment ago.
            checkFailed = null
            giveUp(why, listOfNotNull(detail, page).joinToString(" / "))
            return
        }
        loadJob = c.appScope.launch(Dispatchers.Main) {
            val session = c.hub.session(id)
            session?.resetBase()
            val check = runCatching { session?.connectQuickly()?.toString()?.trimEnd('/') }
            val now = check.getOrNull()
            // The only address answers after all (the network changed while the page was loading): once more.
            val again = now != null && now == base && !retried && page != null && state.value is ShellState.Loading
            if (again) retried = true
            if (now != null) passed = now
            if (now != null && (now != base || again)) {
                base = now
                prefs.edit().putString("base_$id", now).apply()
                onLocal.value = session?.onLocal == true
                state.value = ShellState.Loading
                openPage(now)
            } else {
                web?.loadUrl("about:blank")
                // The page only says that it got no answer; the check knows why.
                val why = check.exceptionOrNull()?.takeIf { page != null && ApiError.from(it).unreachable }?.let(::errorText)
                state.value = ShellState.Failed(why ?: text, address = base ?: now, detail = listOfNotNull(session?.led(), page).joinToString(" / ").ifEmpty { null })
            }
        }
    }

    private inner class Chrome : WebChromeClient() {
        override fun onShowFileChooser(webView: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
            val h = host ?: return false
            val intent = runCatching { params.createIntent() }.getOrNull() ?: return false
            if (params.mode == FileChooserParams.MODE_OPEN_MULTIPLE) intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            h.pickFiles(intent) { callback.onReceiveValue(it) }
            return true
        }

        override fun onPermissionRequest(request: PermissionRequest) {
            val h = host
            // Only the server's own pages may ask for the camera or the microphone, and Android asks you first.
            if (h == null || WebRules.origin(request.origin.toString()) !in origins) {
                request.deny()
                return
            }
            val wanted = request.resources.filter { it == PermissionRequest.RESOURCE_VIDEO_CAPTURE || it == PermissionRequest.RESOURCE_AUDIO_CAPTURE }
            if (wanted.isEmpty()) {
                request.deny()
                return
            }
            val names = wanted.map { if (it == PermissionRequest.RESOURCE_VIDEO_CAPTURE) android.Manifest.permission.CAMERA else android.Manifest.permission.RECORD_AUDIO }.toTypedArray()
            h.askPermissions(names) { ok -> if (ok) request.grant(wanted.toTypedArray()) else request.deny() }
        }

        override fun onGeolocationPermissionsShowPrompt(origin: String?, callback: GeolocationPermissions.Callback?) {
            callback?.invoke(origin, false, false)
        }

        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
            if (!isUserGesture) return false
            // A link that wants a new window: its address is caught in a throwaway web view and opened in the browser.
            val catcher = WebView(view.context)
            catcher.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, request: WebResourceRequest): Boolean {
                    val url = request.url.toString()
                    when (WebRules.main(url, origins)) {
                        WebRules.Main.SERVER -> web?.loadUrl(url)
                        WebRules.Main.BROWSER, WebRules.Main.APP -> openOutside(url)
                        else -> {}
                    }
                    v.post { v.destroy() }
                    return true
                }
            }
            (resultMsg.obj as? WebView.WebViewTransport)?.webView = catcher
            resultMsg.sendToTarget()
            return true
        }

        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            hideFullscreen()
            fullscreenCallback = callback
            fullscreen.value = view
        }

        override fun onHideCustomView() {
            fullscreen.value = null
            fullscreenCallback = null
        }

        override fun getDefaultVideoPoster(): Bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    }

    companion object {
        /** After HomeCtrl's own check gave up: how long the page may take to start, and then to be drawn. */
        private const val PAGE_START_MS = 15_000L
        private const val PAGE_DRAW_MS = 45_000L
        private const val QUIET_RETRY_MS = 1_000L

        private const val FREEZE_AFTER_MS = 15_000L

        /** Other web views of HomeCtrl (the sign-in page) that need the timers running. */
        @Volatile
        var timerHolds = 0

        /** The theme's colours, resolved by the page itself. */
        private const val LOOK_JS = "(function(){try{var d=document.createElement('div');d.style.display='none';document.documentElement.appendChild(d);" +
            "function c(v){d.style.color='';d.style.color=v;return getComputedStyle(d).color}" +
            "var r={header:c('var(--app-header-background-color, var(--primary-color))'),bg:c('var(--primary-background-color)'),accent:c('var(--primary-color)')};d.remove();" +
            "try{r.user=document.querySelector('home-assistant').hass.user.name||''}catch(e){}" +
            "return JSON.stringify(r)}catch(e){return '{}'}})()"

        /** Reads a file the page made (a blob) and posts it to HomeCtrl for saving. */
        private const val BLOB_JS = "(function(){fetch('__URL__').then(function(r){return r.blob()}).then(function(b){if(b.size>67108864)return;var f=new FileReader();" +
            "f.onloadend=function(){var s=String(f.result);window.externalAppV2.postMessage(JSON.stringify({type:'homectrlBlob',payload:{name:'__NAME__',mime:b.type||'',data:s.substring(s.indexOf(',')+1)}}))};f.readAsDataURL(b)})})();"
    }
}
