package com.vknxworks.homectrl.ui.web

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Login
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.container
import com.vknxworks.homectrl.data.ha.Server
import com.vknxworks.homectrl.ui.components.CtrlButton
import com.vknxworks.homectrl.ui.components.CtrlSecondaryButton
import com.vknxworks.homectrl.ui.lock.AppLock
import com.vknxworks.homectrl.ui.nav.LocalNavigator
import com.vknxworks.homectrl.ui.nav.ServerRoute
import com.vknxworks.homectrl.ui.nav.SignInRoute
import com.vknxworks.homectrl.ui.nav.SettingsRoute
import com.vknxworks.homectrl.ui.nav.YouRoute
import com.vknxworks.homectrl.ui.theme.CtrlColors
import com.vknxworks.homectrl.ui.theme.Gutter

/** The colours of the system bars while Home Assistant's page is on screen (null: HomeCtrl's own). */
object ShellBars {
    val look = mutableStateOf<PageLook?>(null)
}

/**
 * The main screen: Home Assistant's own pages for [server], edge to edge, with the status bar in the page's
 * header colour and the navigation bar in its background colour, a splash in those colours while it loads and
 * HomeCtrl's own page when it can't.
 */
@Composable
fun ShellScreen(server: Server) {
    val context = LocalContext.current
    val c = context.container
    val host = c.web
    val nav = LocalNavigator.current
    val state by host.state.collectAsState()
    val look by host.look.collectAsState()
    val canGoBack by host.canGoBack.collectAsState()
    val fullscreen by host.fullscreen.collectAsState()
    val webNow by host.view.collectAsState()
    val web = webNow
    val activity = context as Activity

    // Side trips for the page: a file to upload, Android's camera or microphone question.
    var fileDone by remember { mutableStateOf<((Array<Uri>?) -> Unit)?>(null) }
    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        fileDone?.invoke(WebChromeClient.FileChooserParams.parseResult(r.resultCode, r.data) ?: r.data?.clipData?.let { cd -> Array(cd.itemCount) { cd.getItemAt(it).uri } })
        fileDone = null
    }
    var permDone by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
    val askPerms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        permDone?.invoke(r.isNotEmpty() && r.values.all { it })
        permDone = null
    }
    val shellHost = remember(activity) {
        object : ShellHost {
            override val activity: Activity = activity
            override fun pickFiles(intent: Intent, done: (Array<Uri>?) -> Unit) {
                fileDone?.invoke(null)
                fileDone = done
                AppLock.expectReturn()
                runCatching { pickFiles.launch(intent) }.onFailure { fileDone = null; done(null) }
            }

            override fun askPermissions(names: Array<String>, done: (Boolean) -> Unit) {
                if (names.all { activity.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) {
                    done(true)
                    return
                }
                permDone?.invoke(false)
                permDone = done
                AppLock.expectReturn()
                askPerms.launch(names)
            }

            override fun openNative(screen: String) {
                when {
                    screen == "settings" -> nav.navigate(SettingsRoute)
                    screen == "add-server" -> nav.navigate(SignInRoute(null))
                    screen.startsWith("server/") -> nav.navigate(ServerRoute(screen.removePrefix("server/")))
                    else -> nav.navigate(YouRoute)
                }
            }
        }
    }

    // On screen: the page runs. Behind another screen of HomeCtrl it stops drawing; with HomeCtrl in the
    // background it goes quiet altogether a moment later.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, shellHost) {
        host.attach(shellHost)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) host.setVisible(true, away = false)
        val o = LifecycleEventObserver { _, ev ->
            if (ev == Lifecycle.Event.ON_START) host.setVisible(true, away = false)
            if (ev == Lifecycle.Event.ON_STOP) host.setVisible(false, away = true)
        }
        lifecycle.addObserver(o)
        onDispose {
            lifecycle.removeObserver(o)
            host.hideFullscreen()
            host.setVisible(false, away = !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) || !AppLock.unlocked && c.vault.enabled)
            host.attach(null)
        }
    }
    LaunchedEffect(server.id, server.internalUrl, server.externalUrl, server.pins, server.signedIn) { host.show(server) }

    // The system bars take the page's colours.
    DisposableEffect(look, state) {
        ShellBars.look.value = if (state is ShellState.Failed) null else look
        onDispose { ShellBars.look.value = null }
    }

    BackHandler(enabled = fullscreen != null) { host.hideFullscreen() }
    val scriptDialog by host.scriptDialog.collectAsState()
    BackHandler(enabled = fullscreen == null && (canGoBack || scriptDialog) && state is ShellState.Ready) { host.goBack() }

    val l = look
    val bg = l?.let { Color(it.background) } ?: CtrlColors.Background
    val header = l?.let { Color(it.header) } ?: bg
    // The page keeps clear of the status bar, the navigation bar and the cutout: those strips take the page's own
    // header and background colours, so they read as one surface. (Home Assistant's pages can lay themselves out
    // under the bars, but not every page and custom card does it right; nothing may end up under a bar.)
    Box(Modifier.fillMaxSize().background(bg)) {
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars.union(WindowInsets.displayCutout)).background(header))
            Box(Modifier.fillMaxWidth().weight(1f).windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)).union(WindowInsets.ime).only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))) {
                if (web != null && state !is ShellState.Failed) androidx.compose.runtime.key(web) {
                    AndroidView(
                        factory = { ctx ->
                            FrameLayout(ctx).apply { layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT) }
                        },
                        update = { frame ->
                            val w = web
                            if (w.parent !== frame) {
                                (w.parent as? ViewGroup)?.removeView(w)
                                frame.removeAllViews()
                                frame.addView(w)
                            }
                        },
                        onRelease = { it.removeAllViews() },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        AnimatedVisibility(visible = state is ShellState.Loading, enter = androidx.compose.animation.EnterTransition.None, exit = fadeOut(androidx.compose.animation.core.tween(180))) {
            Splash(bg, header, l)
        }
        (state as? ShellState.Failed)?.let { f -> FailedPage(f, server) }
    }

    // A video the page shows full screen covers everything, bars included.
    fullscreen?.let { v ->
        DisposableEffect(v) {
            val ctl = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
            ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            ctl.hide(WindowInsetsCompat.Type.systemBars())
            onDispose { ctl.show(WindowInsetsCompat.Type.systemBars()) }
        }
        AndroidView(
            factory = { ctx -> FrameLayout(ctx).apply { setBackgroundColor(android.graphics.Color.BLACK) } },
            update = { frame ->
                if (v.parent !== frame) {
                    (v.parent as? ViewGroup)?.removeView(v)
                    frame.removeAllViews()
                    frame.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                }
            },
            onRelease = { it.removeAllViews() },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** While the page loads: its own colours (as last seen), HomeCtrl's name and a quiet spinner. No white flash. */
@Composable
private fun Splash(bg: Color, header: Color, look: PageLook?) {
    val onBg = when {
        look == null -> CtrlColors.Text
        look.darkBackground -> Color(0xFFE6E6E6)
        else -> Color(0xFF1C1C1C)
    }
    Column(Modifier.fillMaxSize().background(bg)) {
        Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars.union(WindowInsets.displayCutout)).background(header))
        Spacer(Modifier.fillMaxWidth().size(56.dp).background(header))
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Text("HomeCtrl", style = MaterialTheme.typography.titleMedium, color = onBg)
                CircularProgressIndicator(Modifier.size(28.dp), color = look?.let { Color(it.accent) } ?: CtrlColors.Accent, strokeWidth = 3.dp)
            }
        }
    }
}

/** HomeCtrl's own page when Home Assistant's can't be shown: what is wrong and what helps. */
@Composable
private fun FailedPage(f: ShellState.Failed, server: Server) {
    val c = LocalContext.current.container
    val nav = LocalNavigator.current
    Box(Modifier.fillMaxSize().background(CtrlColors.Background).windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.navigationBars).union(WindowInsets.displayCutout)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(horizontal = Gutter + 8.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(if (f.signedOut) Icons.Outlined.Login else Icons.Outlined.CloudOff, null, Modifier.size(56.dp), tint = CtrlColors.Muted)
            Text(stringResource(if (f.signedOut) R.string.signed_out else R.string.cant_reach_title), style = MaterialTheme.typography.headlineSmall, color = CtrlColors.Text, textAlign = TextAlign.Center)
            Text(f.text, style = MaterialTheme.typography.bodyLarge, color = CtrlColors.Muted, textAlign = TextAlign.Center)
            // Which address was asked: the server's name alone doesn't say whether it was the local or the remote one.
            Text(f.address?.takeIf { !f.signedOut } ?: server.title(), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted, textAlign = TextAlign.Center)
            // For a screenshot: the kind of failure and the time it took.
            f.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, textAlign = TextAlign.Center) }
            Spacer(Modifier.size(6.dp))
            if (f.signedOut) CtrlButton(stringResource(R.string.sign_in_again), onClick = { nav.navigate(SignInRoute(server.id)) }, modifier = Modifier.fillMaxWidth())
            else CtrlButton(stringResource(R.string.try_again), onClick = { c.web.reload() }, modifier = Modifier.fillMaxWidth())
            if (!f.signedOut && f.address != null) CtrlSecondaryButton(onClick = { c.web.openInBrowser(f.address) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.open_in_browser)) }
            CtrlSecondaryButton(onClick = { nav.navigate(YouRoute) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.servers_and_settings)) }
        }
    }
}
