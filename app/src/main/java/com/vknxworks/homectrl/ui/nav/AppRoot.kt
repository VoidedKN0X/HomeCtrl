package com.vknxworks.homectrl.ui.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.vknxworks.homectrl.container
import com.vknxworks.homectrl.data.ha.WebRules
import com.vknxworks.homectrl.ui.UiState
import com.vknxworks.homectrl.ui.server.ServerScreen
import com.vknxworks.homectrl.ui.server.SignInScreen
import com.vknxworks.homectrl.ui.server.WelcomeScreen
import com.vknxworks.homectrl.ui.settings.SettingsScreen
import com.vknxworks.homectrl.ui.settings.YouScreen
import com.vknxworks.homectrl.ui.theme.LocalCtrlColors
import com.vknxworks.homectrl.ui.theme.PulseStatusBar
import com.vknxworks.homectrl.ui.theme.islandSource
import com.vknxworks.homectrl.ui.theme.pulseBackground
import com.vknxworks.homectrl.ui.theme.pulseGlow
import com.vknxworks.homectrl.ui.web.ShellScreen

@Composable
fun AppRoot() {
    Surface(Modifier.fillMaxSize().pulseBackground(), color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground) {
        MainScaffold()
    }
}

@Composable
private fun MainScaffold() {
    val context = LocalContext.current
    val c = context.container
    val navController = rememberNavController()
    val navigator = remember(navController) { Navigator(navController) }
    val servers by c.servers.servers.collectAsState()
    val settings by c.settings.settings.collectAsState()
    val active = servers.firstOrNull { it.id == settings.activeServer } ?: servers.firstOrNull()

    // Links, shortcuts and notifications: homectrl://entity/light.kitchen, notifications, settings, …
    val opening by UiState.open.collectAsState()
    LaunchedEffect(opening) {
        val t = opening ?: return@LaunchedEffect
        UiState.open.value = null
        openTarget(c, navigator, t)
    }

    CompositionLocalProvider(LocalNavigator provides navigator) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).pulseGlow(LocalCtrlColors.current.isDark)) {
            NavHost(navController, startDestination = HomeRoute, modifier = Modifier.islandSource()) {
                // Home Assistant's pages keep clear of the bars and the cutout themselves; HomeCtrl's own screens here.
                composable<HomeRoute> { if (active != null) ShellScreen(active) else Sides { WelcomeScreen() } }
                composable<YouRoute> { Sides { YouScreen() } }
                composable<SettingsRoute> { Sides { SettingsScreen() } }
                composable<ServerRoute> { Sides { ServerScreen(it.toRoute<ServerRoute>().id) } }
                composable<SignInRoute> { Sides { SignInScreen(it.toRoute<SignInRoute>().id) } }
            }
            if (com.vknxworks.homectrl.ui.web.ShellBars.look.value == null) PulseStatusBar(LocalCtrlColors.current.isDark)
        }
    }
}

/**
 * Opens what a link points at: a screen of HomeCtrl ("settings", "you", "server/<id>", "add-server") or, inside
 * Home Assistant's pages, an entity's details, a dashboard, the notifications ([WebRules.target]).
 */
fun openTarget(c: com.vknxworks.homectrl.AppContainer, nav: Navigator, target: String) {
    when (val t = WebRules.target(target) ?: return) {
        is WebRules.Target.Native -> when {
            t.screen == "settings" -> nav.navigate(SettingsRoute)
            t.screen == "add-server" -> nav.navigate(SignInRoute(null))
            t.screen.startsWith("server/") -> nav.navigate(ServerRoute(t.screen.removePrefix("server/")))
            else -> nav.navigate(YouRoute)
        }
        else -> {
            // A notification names its server ("notifications/<id>"): that server's pages open.
            val sid = target.trim('/').substringAfter('/', "")
            if (t is WebRules.Target.Notifications && sid.isNotEmpty() && c.servers.get(sid) != null && c.activeServer()?.id != sid) c.setActive(sid)
            nav.home()
            c.web.open(t)
        }
    }
}

/** Sideways, the navigation buttons and the camera cutout sit at the left or right edge: screens keep clear of them. */
@Composable
fun Sides(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal))) { content() }
}
