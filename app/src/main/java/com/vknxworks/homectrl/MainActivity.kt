package com.vknxworks.homectrl

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.homectrl.ui.lock.AppLockGate
import com.vknxworks.homectrl.ui.lock.GuardWindow
import com.vknxworks.homectrl.ui.lock.AppLock
import com.vknxworks.homectrl.ui.lock.lockCovering
import com.vknxworks.homectrl.ui.nav.AppRoot
import com.vknxworks.homectrl.ui.UiState
import com.vknxworks.homectrl.ui.theme.HomeCtrlTheme

private const val KEY_HANDLED = "handled_intents"

class MainActivity : ComponentActivity() {

    override fun onPause() {
        com.vknxworks.homectrl.ui.Net.resumed.value = false
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        com.vknxworks.homectrl.ui.Net.resumed.value = true
        // The lock's time-away check (side trips such as a file picker end here).
        val c = container
        AppLock.onMainScreenShown(c.vault.enabled, c.settings.settings.value.lockTimeout.millis)
    }

    /**
     * The intents already taken, kept across process death: Android brings back a task whose process was killed
     * with the intent that reopened it (a notification, a shortcut) as the activity's own, so it must open, while an
     * intent already taken, handed back again after a restart, must not open twice.
     */
    private var handled: List<String> = emptyList()

    private fun intentKey(i: Intent): String = listOf(i.action, i.dataString).joinToString("|")

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList(KEY_HANDLED, ArrayList(handled))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeLink(intent)
    }

    /** A homectrl:// link (a notification, a launcher shortcut, another app): homectrl://entity/light.kitchen. */
    private fun takeLink(intent: Intent?) {
        intent?.let { handled = (handled - intentKey(it) + intentKey(it)).takeLast(10) }
        if (intent?.action != Intent.ACTION_VIEW) return
        val uri = intent.data ?: return
        if (uri.scheme != "homectrl") return
        // Once only, also after the activity is recreated.
        intent.action = null
        // A link from HomeCtrl 0.1's browser sign-in page: only brings HomeCtrl to the front.
        if (uri.host == "signed-in") return
        UiState.open.value = listOfNotNull(uri.host, uri.path?.trim('/')?.takeIf { it.isNotEmpty() }).joinToString("/")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handled = savedInstanceState?.getStringArrayList(KEY_HANDLED).orEmpty()
        if (savedInstanceState == null || intent.action != null && intentKey(intent) !in handled) takeLink(intent)
        enableEdgeToEdge()
        val c = container
        c.web.preload()
        // Hidden from screenshots until the saved settings say otherwise, and no frame drawn before they're in.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val firstFrame = FirstFrameGate(this)
        setContent {
            // Follows the phone's dark theme setting. Status and navigation bars take the background colour,
            // with light icons in dark and dark icons in light.
            val dark = isSystemInDarkTheme()
            // While Home Assistant's page is on screen the bars follow its theme: light icons on a dark header.
            val page = com.vknxworks.homectrl.ui.web.ShellBars.look.value
            val covered = lockCovering(c.vault)
            val darkTop = if (page != null && !covered) page.darkHeader else dark
            val darkBottom = if (page != null && !covered) page.darkBackground else dark
            DisposableEffect(darkTop, darkBottom, dark) {
                fun style(d: Boolean) = if (d) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT) else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style(darkTop), navigationBarStyle = style(darkBottom))
                onDispose { }
            }
            // Read before the settings: once this is true, the settings read below are the saved ones.
            val loaded by c.settings.loaded.collectAsStateWithLifecycle()
            val settings by c.settings.settings.collectAsStateWithLifecycle()
            SideEffect { if (loaded) firstFrame.ready = true }
            // "Hide in screenshots": FLAG_SECURE (also blanks the Recents preview). Always on, whatever the
            // switch says, while the lock screen or a PIN screen shows.
            val secure = !loaded || settings.hideScreenshots || lockCovering(c.vault) || com.vknxworks.homectrl.ui.lock.SecretScreens.showing > 0
            // "Hide in recent apps": a blank Recents card; screenshots still work. Always with the app lock on,
            // so Recents never shows what's behind the lock.
            val blankRecents = settings.hideRecents || c.vault.enabled
            // No overlays over the lock and PIN screens, and their content hidden from accessibility misuse.
            GuardWindow(lockCovering(c.vault), sensitive = true)
            LaunchedEffect(secure, blankRecents) {
                if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                setRecentsScreenshotEnabled(!blankRecents)
            }
            HomeCtrlTheme(dark) {
                // Nothing of the app is shown while the app lock is locked.
                AppLockGate {
                    AppRoot()
                    com.vknxworks.homectrl.ui.components.ServersNotice(c)
                    com.vknxworks.homectrl.ui.components.SettingsNotice(c.settings.safe)
                    com.vknxworks.homectrl.ui.components.NotSavedNotice(c.settings.notSaved)
                }
            }
        }
    }
}

/** The Ctrl / Signal backgrounds behind the status and navigation bars: dark #08080A, light #F5F5F1. */
private val DARK_BAR = android.graphics.Color.rgb(8, 8, 10)
private val LIGHT_BAR = android.graphics.Color.rgb(245, 245, 241)

/**
 * Holds back the window's first frame until the saved settings have been applied to what is drawn, so the
 * app doesn't flash its default settings first. The system's start screen stays up for those few
 * milliseconds; after [MAX_WAIT_MS] the frame is drawn regardless.
 */
internal class FirstFrameGate(activity: ComponentActivity) {
    /** Set once a composition has run with the saved settings. */
    @Volatile
    var ready = false

    init {
        val content: View = activity.findViewById(android.R.id.content)
        val started = SystemClock.uptimeMillis()
        content.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (!ready && SystemClock.uptimeMillis() - started < MAX_WAIT_MS) return false
                content.viewTreeObserver.removeOnPreDrawListener(this)
                return true
            }
        })
    }

    private companion object {
        const val MAX_WAIT_MS = 500L
    }
}
