package com.vknxworks.homectrl.ui.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.vknxworks.homectrl.container
import com.vknxworks.homectrl.data.ha.Entity
import com.vknxworks.homectrl.data.ha.User
import com.vknxworks.homectrl.ui.ConfirmHost
import com.vknxworks.homectrl.ui.LocalConn
import com.vknxworks.homectrl.ui.LocalEntities
import com.vknxworks.homectrl.ui.UiState
import com.vknxworks.homectrl.ui.entity.DetailHost
import com.vknxworks.homectrl.ui.home.HomeNav
import com.vknxworks.homectrl.ui.home.HomeScreen
import com.vknxworks.homectrl.ui.screens.AssistScreen
import com.vknxworks.homectrl.ui.screens.CameraHost
import com.vknxworks.homectrl.ui.screens.EntityLogbookScreen
import com.vknxworks.homectrl.ui.screens.FavouritesScreen
import com.vknxworks.homectrl.ui.screens.NotificationsScreen
import com.vknxworks.homectrl.ui.screens.SearchScreen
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
    val hubVersion by c.hub.version.collectAsState()
    val active = servers.firstOrNull { it.id == settings.activeServer } ?: servers.firstOrNull()
    val activeId = active?.id

    // The screen follows the server it shows while HomeCtrl is on screen.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val started = remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    DisposableEffect(lifecycle) {
        val o = LifecycleEventObserver { _, ev ->
            if (ev == Lifecycle.Event.ON_START) started.value = true
            if (ev == Lifecycle.Event.ON_STOP) started.value = false
        }
        lifecycle.addObserver(o)
        onDispose { lifecycle.removeObserver(o) }
    }
    DisposableEffect(activeId, active?.signedIn, started.value) {
        if (activeId != null && started.value) c.hub.acquire(activeId, User.UI)
        onDispose { if (activeId != null) c.hub.release(activeId, User.UI) }
    }
    @Suppress("UNUSED_EXPRESSION") hubVersion
    val conn = activeId?.let { c.hub.conn(it) }
    // The connection went away while the screen still wants it (the background side let go of a connection the
    // screen hadn't joined yet, as right after an update, when the restart receiver runs): join it again, or
    // the screen stays on "Add Home Assistant server" with a server that is there.
    LaunchedEffect(activeId, active?.signedIn, started.value, conn == null) {
        if (conn == null && activeId != null && active?.signedIn == true && started.value) c.hub.acquire(activeId, User.UI)
    }
    val ents = (conn?.entities ?: remember { kotlinx.coroutines.flow.MutableStateFlow<Map<String, Entity>>(emptyMap()) }).collectAsState()

    // Links and notifications: homectrl://entity/light.kitchen, notifications, assist/<question>, …
    val opening by UiState.open.collectAsState()
    LaunchedEffect(opening) {
        val t = opening ?: return@LaunchedEffect
        UiState.open.value = null
        openTarget(navigator, t)
    }

    CompositionLocalProvider(LocalNavigator provides navigator, LocalConn provides conn, LocalEntities provides ents) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).pulseGlow(LocalCtrlColors.current.isDark)) {
            NavHost(navController, startDestination = HomeRoute, modifier = Modifier.islandSource()) {
                // Home keeps clear of the sides itself (its drawer must stay at the edge); the others here.
                composable<HomeRoute> { if (conn != null) HomeScreen(conn) else Sides { WelcomeScreen() } }
                composable<YouRoute> { Sides { YouScreen() } }
                composable<SettingsRoute> { Sides { SettingsScreen() } }
                composable<SearchRoute> { Sides { SearchScreen() } }
                composable<FavouritesRoute> { Sides { FavouritesScreen() } }
                composable<AssistRoute> { Sides { AssistScreen(it.toRoute<AssistRoute>().question) } }
                composable<NotificationsRoute> { Sides { NotificationsScreen(it.toRoute<NotificationsRoute>().server) } }
                composable<EntityLogbookRoute> { Sides { EntityLogbookScreen(it.toRoute<EntityLogbookRoute>().id) } }
                composable<ServerRoute> { Sides { ServerScreen(it.toRoute<ServerRoute>().id) } }
                composable<SignInRoute> { Sides { SignInScreen(it.toRoute<SignInRoute>().id) } }
            }
            DetailHost()
            CameraHost()
            ConfirmHost()
            PulseStatusBar(LocalCtrlColors.current.isDark)
        }
    }
}

/**
 * Opens a target: "entity/<id>", "camera/<id>", "logbook/<id>", "notifications[/<server>]", "assist[/<question>]",
 * "search", "favourites", "settings", "you", "server[/<id>]", "add-server", "dashboard/<path>[/<view>]", a page of the
 * drawer, "home".
 */
fun openTarget(nav: Navigator, target: String) {
    val t = target.trim('/')
    val head = t.substringBefore('/')
    val rest = t.substringAfter('/', "")
    when (head) {
        "entity", "quick" -> if (rest.isNotEmpty()) UiState.detail.value = rest
        "camera" -> if (rest.isNotEmpty()) UiState.camera.value = rest
        "logbook" -> if (rest.isNotEmpty()) nav.navigate(EntityLogbookRoute(rest)) else { nav.home(); HomeNav.page.value = "logbook" }
        "notifications" -> nav.navigate(NotificationsRoute(rest.ifEmpty { null }))
        "assist" -> nav.navigate(AssistRoute(rest.ifEmpty { null }?.let { java.net.URLDecoder.decode(it, "UTF-8") }))
        "search", "entities" -> nav.navigate(SearchRoute)
        "favourites" -> nav.navigate(FavouritesRoute)
        "settings" -> nav.navigate(SettingsRoute)
        "you" -> nav.navigate(YouRoute)
        "server" -> if (rest.isNotEmpty()) nav.navigate(ServerRoute(rest)) else nav.navigate(YouRoute)
        "add-server", "signin" -> nav.navigate(SignInRoute(null))
        "dashboard" -> { nav.home(); HomeNav.page.value = null; UiState.navigate.value = "/" + rest.ifEmpty { "lovelace" } }
        "history", "energy", "media", "todo", "calendar", "map" -> { nav.home(); HomeNav.page.value = head }
        else -> nav.home()
    }
}

/** Sideways, the navigation buttons and the camera cutout sit at the left or right edge: screens keep clear of them. */
@Composable
fun Sides(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal))) { content() }
}
