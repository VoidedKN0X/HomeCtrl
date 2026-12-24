package com.vknxworks.homectrl.ui.web

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.http.SslError
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.vknxworks.homectrl.BuildConfig
import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.data.ha.Rest
import com.vknxworks.homectrl.data.ha.Server
import com.vknxworks.homectrl.data.ha.Tls
import com.vknxworks.homectrl.data.ha.Tr
import com.vknxworks.homectrl.data.ha.WebRules
import com.vknxworks.homectrl.data.net.NetFailure
import com.vknxworks.homectrl.ui.components.ScreenTopBar
import com.vknxworks.homectrl.ui.errorText
import com.vknxworks.homectrl.ui.theme.CtrlColors
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.ByteArrayInputStream

private const val SIGN_IN_PROFILE = "sign-in"

/**
 * Home Assistant's own sign-in page for [server] at [base], inside HomeCtrl (password, two-factor codes, whatever
 * the server asks). Only the server's addresses load; when it comes back with the code, [onCode] gets it and the
 * page is never loaded. Nothing the page stored is kept afterwards.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AuthWebScreen(server: Server, base: String, onCode: (String) -> Unit, onFailed: (text: String, detail: String?) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val origins = remember(server) { WebRules.origins(server) }
    val state = remember { Rest.randomHex(16) }
    var loading by remember { mutableStateOf(true) }
    val multi = remember { WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) }

    fun refused() = WebResourceResponse("text/plain", "utf-8", 403, "Refused", emptyMap(), ByteArrayInputStream(ByteArray(0)))

    val web = remember {
        WebView(context).apply {
            if (multi) runCatching {
                ProfileStore.getInstance().getOrCreateProfile(SIGN_IN_PROFILE)
                WebViewCompat.setProfile(this, SIGN_IN_PROFILE)
            }
            WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                safeBrowsingEnabled = false
                setGeolocationEnabled(false)
                setSupportMultipleWindows(false)
                @Suppress("DEPRECATION")
                saveFormData = false
            }
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            var done = false
            var failed = false
            var retried = false
            var noPage = false
            val start = android.os.SystemClock.elapsedRealtime()
            fun take(url: String): Boolean {
                if (WebRules.main(url, origins) != WebRules.Main.CALLBACK) return false
                if (!done) {
                    done = true
                    val code = WebRules.callbackCode(url, state)
                    post { if (code != null) onCode(code) else onFailed(Tr.t(R.string.signing_in_failed), null) }
                }
                return true
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val url = request.url.toString()
                    if (take(url)) return true
                    if (!request.isForMainFrame) return !WebRules.resource(url, origins)
                    // The sign-in page stays on the server: its links to other websites aren't followed here.
                    return WebRules.main(url, origins) != WebRules.Main.SERVER
                }

                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                    val url = request.url.toString()
                    if (take(url)) return refused()
                    if (request.isForMainFrame) return if (WebRules.main(url, origins) == WebRules.Main.SERVER) null else refused()
                    return if (WebRules.resource(url, origins)) null else refused()
                }

                @SuppressLint("WebViewClientOnReceivedSslError")
                override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                    val u = error.url?.toHttpUrlOrNull()
                    val pin = u?.let { server.pins["${it.host}:${it.port}"] }
                    val cert = error.certificate?.x509Certificate
                    if (pin != null && cert != null && Tls.sha256(cert.encoded).equals(pin, ignoreCase = true)) handler.proceed() else {
                        handler.cancel()
                        post { onFailed(Tr.t(R.string.err_untrusted), null) }
                    }
                }

                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (!request.isForMainFrame || done || failed) return
                    val name = WebRules.netError(error.description)
                    val why = WebRules.pageError(name)
                    if (WebRules.transient(why) && !retried) {
                        // Once more after a moment (a VPN going on or off breaks what is under way), then it is said.
                        retried = true
                        noPage = true
                        loading = true
                        val url = request.url.toString()
                        view.postDelayed({ if (!done && !failed) { noPage = false; view.loadUrl(url) } }, 1_000)
                        return
                    }
                    failed = true
                    val took = NetFailure.seconds(android.os.SystemClock.elapsedRealtime() - start)
                    post { onFailed(errorText(why), "WebView ${name ?: error.errorCode} · $took") }
                }

                override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                    if (url != null) take(url)
                }

                override fun onPageFinished(view: WebView, url: String?) {
                    if (!noPage && !failed) loading = false
                }
            }
            loadUrl(WebRules.authorizeUrl(base, state))
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            (web.parent as? ViewGroup)?.removeView(web)
            web.stopLoading()
            web.destroy()
            // What the sign-in page stored (its session cookie) isn't kept.
            runCatching {
                if (multi) ProfileStore.getInstance().deleteProfile(SIGN_IN_PROFILE)
                else CookieManager.getInstance().removeSessionCookies(null)
            }
        }
    }
    // The page's timers run only while HomeCtrl is on screen (not while you look up a code in another app).
    LifecycleStartEffect(Unit) {
        WebHost.timerHolds++
        web.resumeTimers()
        web.onResume()
        onStopOrDispose {
            WebHost.timerHolds--
            web.onPause()
            if (WebHost.timerHolds == 0 && !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) web.pauseTimers()
        }
    }
    androidx.activity.compose.BackHandler { onBack() }
    Column(Modifier.fillMaxSize().background(CtrlColors.Background).imePadding()) {
        ScreenTopBar(stringResource(R.string.sign_in_to_ha), onBack = onBack)
        Box(Modifier.fillMaxWidth().weight(1f).navigationBarsPadding()) {
            AndroidView(factory = { web }, modifier = Modifier.fillMaxSize())
            if (loading) Box(Modifier.fillMaxSize().background(CtrlColors.Background), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(28.dp), color = CtrlColors.Accent, strokeWidth = 3.dp)
            }
        }
    }
}
