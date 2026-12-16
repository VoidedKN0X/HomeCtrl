package com.vknxworks.homectrl.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.container
import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.data.ha.ApiError
import com.vknxworks.homectrl.data.ha.Change
import com.vknxworks.homectrl.data.ha.Conn
import com.vknxworks.homectrl.data.ha.Dash
import com.vknxworks.homectrl.data.ha.Look
import com.vknxworks.homectrl.data.ha.Lovelace
import com.vknxworks.homectrl.data.ha.Panel
import com.vknxworks.homectrl.data.ha.Status
import com.vknxworks.homectrl.data.ha.Tr
import com.vknxworks.homectrl.data.jo
import com.vknxworks.homectrl.data.list
import com.vknxworks.homectrl.data.str
import com.vknxworks.homectrl.data.bool
import com.vknxworks.homectrl.ui.LocalConn
import com.vknxworks.homectrl.ui.UiState
import com.vknxworks.homectrl.ui.components.CtrlBottomSheet
import com.vknxworks.homectrl.ui.components.CtrlSquareButton
import com.vknxworks.homectrl.ui.components.GroupRow
import com.vknxworks.homectrl.ui.components.MessageView
import com.vknxworks.homectrl.ui.dash.DashNav
import com.vknxworks.homectrl.ui.dash.LocalDashNav
import com.vknxworks.homectrl.ui.dash.RepairsCount
import com.vknxworks.homectrl.ui.dash.ViewContent
import com.vknxworks.homectrl.ui.dash.findView
import com.vknxworks.homectrl.ui.dash.resolveConfig
import com.vknxworks.homectrl.ui.dash.viewTitle
import com.vknxworks.homectrl.ui.dash.viewVisible
import com.vknxworks.homectrl.ui.errorText
import com.vknxworks.homectrl.ui.icons.MdiIcon
import com.vknxworks.homectrl.ui.icons.MdiVector
import com.vknxworks.homectrl.ui.nav.AssistRoute
import com.vknxworks.homectrl.ui.nav.LocalNavigator
import com.vknxworks.homectrl.ui.nav.NotificationsRoute
import com.vknxworks.homectrl.ui.nav.SearchRoute
import com.vknxworks.homectrl.ui.nav.SettingsRoute
import com.vknxworks.homectrl.ui.nav.YouRoute
import com.vknxworks.homectrl.ui.openLink
import com.vknxworks.homectrl.ui.panels.CalendarPanel
import com.vknxworks.homectrl.ui.panels.EnergyPanel
import com.vknxworks.homectrl.ui.panels.HistoryPanel
import com.vknxworks.homectrl.ui.panels.LogbookPanel
import com.vknxworks.homectrl.ui.panels.MapPanel
import com.vknxworks.homectrl.ui.panels.MediaPanel
import com.vknxworks.homectrl.ui.panels.TodoPanel
import com.vknxworks.homectrl.ui.theme.CtrlColors
import com.vknxworks.homectrl.ui.theme.CtrlType
import com.vknxworks.homectrl.ui.toast
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement

/** What the main screen shows: a dashboard ("dash:<key>"), or one of HomeCtrl's pages (logbook, history, …). */
object HomeNav {
    val page = MutableStateFlow<String?>(null)
}

/** The page of an entry in Home Assistant's sidebar: a dashboard, one of HomeCtrl's pages, or the browser. */
fun targetOf(p: Panel): String = when (p.component) {
    "lovelace" -> "dash:" + if (p.url_path == "lovelace") "" else p.url_path
    "home" -> "dash:home"
    "energy" -> "energy"
    "logbook" -> "logbook"
    "history" -> "history"
    "media-browser" -> "media"
    "todo" -> "todo"
    "calendar" -> "calendar"
    "map" -> "map"
    else -> "web:" + p.url_path
}

/**
 * Home Assistant's layout in the Ctrl look: the navigation drawer with your sidebar, the top bar with the
 * dashboard's view tabs and the ⋮ menu, and the page itself.
 */
@Composable
fun HomeScreen(conn: Conn) {
    val context = LocalContext.current
    val c = context.container
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val settings by c.settings.settings.collectAsState()
    val status by conn.status.collectAsState()
    val meta by conn.meta.collectAsState()
    val loaded by conn.loaded.collectAsState()
    val notifications by conn.notifications.collectAsState()
    val drawer = rememberDrawerState(DrawerValue.Closed)
    var rev by remember(conn.serverId) { mutableIntStateOf(0) }
    var error by remember(conn.serverId) { mutableStateOf<String?>(null) }
    val pageReq by HomeNav.page.collectAsState()
    var picked by remember(conn.serverId) { mutableStateOf<String?>(null) }
    var pendingView by remember(conn.serverId) { mutableStateOf<String?>(null) }
    var viewIndex by remember(conn.serverId) { mutableIntStateOf(0) }
    val subviews = remember(conn.serverId) { mutableStateListOf<JsonElement>() }
    var menu by remember { mutableStateOf(false) }
    val sid = conn.serverId

    fun startKey(): String {
        if (!settings.useDashboards) return Lovelace.OWN
        val list = c.lovelace.dashboards(sid)
        val start = settings.startDashboards[sid]
        if (start != null && (start == Lovelace.OWN || list.any { it.key == start })) return start
        val d = c.lovelace.defaultKey(sid)
        return if (list.any { it.key == d }) d else list.firstOrNull()?.key.orEmpty()
    }

    @Suppress("UNUSED_EXPRESSION") rev
    val page = pageReq ?: picked?.let { "dash:$it" } ?: "dash:${startKey()}"
    val key = if (page.startsWith("dash:")) page.removePrefix("dash:") else null

    suspend fun refresh(which: String?) {
        if (!conn.connected) return
        try {
            c.lovelace.refreshList(conn)
            if (which != null && which != Lovelace.OWN) c.lovelace.fetchConfig(conn, which)
            error = null
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            if (c.lovelace.config(sid, which.orEmpty()) == null) error = errorText(e)
        }
        rev++
        if (conn.isAdmin) runCatching { RepairsCount.count = conn.call(jo("type" to "repairs/list_issues"))["issues"].list.count { it["ignored"].bool != true } }
    }

    LaunchedEffect(sid, status, key) { if (status == Status.Connected) refresh(key) }
    LaunchedEffect(sid) {
        conn.changes.collect { ch -> if (ch is Change.Lovelace && (ch.path ?: "") == (key ?: "")) refresh(key) }
    }

    fun select(target: String) {
        subviews.clear()
        if (target.startsWith("dash:")) {
            HomeNav.page.value = null
            picked = target.removePrefix("dash:")
            viewIndex = 0
        } else if (target.startsWith("web:")) {
            openLink(context, "/" + target.removePrefix("web:"))
        } else HomeNav.page.value = target
    }

    /** Follows a navigation_path: "/lovelace/1", "/my-dashboard/kitchen", "/logbook", a view of this dashboard. */
    fun navigate(path: String) {
        val raw = path.split('?', '#').first()
        if (!raw.startsWith("/") && raw.isNotEmpty()) {
            pendingView = raw.trimEnd('/')
            rev++
            return
        }
        val p = raw.trimStart('/')
        if (p.isEmpty()) return
        val dash = p.substringBefore('/')
        val view = p.substringAfter('/', "").trimEnd('/').takeIf { it.isNotEmpty() }
        val list = c.lovelace.dashboards(sid)
        val k = when {
            dash == "lovelace" && list.any { it.key.isEmpty() } -> ""
            dash == "lovelace" -> c.lovelace.defaultKey(sid)
            else -> list.firstOrNull { it.key == dash }?.key
        }
        if (k == null) {
            when (dash) {
                "logbook", "history", "energy", "todo", "calendar", "map" -> select(dash)
                "media-browser" -> select("media")
                "entities", "search" -> nav.navigate(SearchRoute)
                "light", "climate", "security", "maintenance" -> if (list.any { it.key == "home" }) {
                    pendingView = dash
                    select("dash:home")
                }
                "config", "profile", "developer-tools", "hassio" -> openLink(context, "/$p")
                else -> toast(context, Tr.t(R.string.page_not_in_app))
            }
            return
        }
        pendingView = view
        select("dash:$k")
    }

    val dashNav = remember(sid) { DashNav({ navigate(it) }, { nav.navigate(AssistRoute()) }) }
    val navReq by UiState.navigate.collectAsState()
    LaunchedEffect(navReq) { navReq?.let { UiState.navigate.value = null; navigate(it) } }

    val cfg = key?.takeIf { it != Lovelace.OWN }?.let { c.lovelace.config(sid, it) }
    // Strategies (generated dashboards) follow the registries, not every state change.
    val resolved = remember(cfg, meta, loaded, settings.showHidden) { cfg?.let { resolveConfig(conn, it, settings.showHidden) } }
    val views = resolved?.get("views")?.list.orEmpty()
    val tabViews = views.withIndex().filter { (_, v) -> v["subview"].bool != true && viewVisible(conn, v) }
    LaunchedEffect(pendingView, views.size) {
        val want = pendingView ?: return@LaunchedEffect
        if (views.isEmpty()) return@LaunchedEffect
        // Not there yet (the dashboard may still be loading): tried again when its views change.
        val i = findView(views, want) ?: return@LaunchedEffect
        if (views[i]["subview"].bool == true) subviews += views[i] else { subviews.clear(); viewIndex = tabViews.indexOfFirst { it.index == i }.coerceAtLeast(0) }
        pendingView = null
    }

    BackHandler(enabled = subviews.isNotEmpty() || drawer.isOpen) {
        if (drawer.isOpen) scope.launch { drawer.close() } else subviews.removeAt(subviews.lastIndex)
    }

    CompositionLocalProviderDash(dashNav) {
        ModalNavigationDrawer(
            drawerState = drawer,
            drawerContent = {
                ModalDrawerSheet(drawerContainerColor = CtrlColors.Surface, drawerContentColor = CtrlColors.Text, modifier = Modifier.width(290.dp)) {
                    Drawer(conn, page, notifications.size, settings.useDashboards) { target ->
                        scope.launch { drawer.close() }
                        when (target) {
                            "#settings" -> nav.navigate(SettingsRoute)
                            "#notifications" -> nav.navigate(NotificationsRoute())
                            "#you" -> nav.navigate(YouRoute)
                            else -> select(target)
                        }
                    }
                }
            },
        ) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal))) {
                // Home Assistant's top bar: ☰ (or ← in a subview), the view tabs or the title, and ⋮.
                Row(Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 64.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (subviews.isNotEmpty()) CtrlSquareButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back), onClick = { subviews.removeAt(subviews.lastIndex) })
                    else Box {
                        CtrlSquareButton(Icons.Outlined.Menu, stringResource(R.string.menu), onClick = { scope.launch { drawer.open() } })
                        if (notifications.isNotEmpty()) Box(Modifier.align(Alignment.TopEnd).offset(2.dp, (-2).dp).size(10.dp).clip(CircleShape).background(CtrlColors.Accent))
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        when {
                            subviews.isNotEmpty() -> Title(viewTitle(subviews.last(), 0))
                            key == Lovelace.OWN -> Title(stringResource(R.string.all_entities))
                            key != null && tabViews.size > 1 -> Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                tabViews.forEachIndexed { i, (_, v) ->
                                    val sel = i == viewIndex.coerceIn(0, tabViews.lastIndex)
                                    Row(
                                        Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp)).background(if (sel) CtrlColors.Accent else CtrlColors.Surface).clickable { viewIndex = i }.padding(horizontal = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        val icon = v["icon"].str
                                        if (icon != null) MdiIcon(Look.mdi(icon), size = 20.dp, tint = if (sel) CtrlColors.OnAccent else CtrlColors.Text, contentDescription = viewTitle(v, i))
                                        else Text(viewTitle(v, i), style = MaterialTheme.typography.labelLarge, color = if (sel) CtrlColors.OnAccent else CtrlColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                            key != null -> Title(c.lovelace.dashboards(sid).firstOrNull { it.key == key }?.title ?: stringResource(R.string.overview))
                            else -> Title(pageTitle(page))
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    CtrlSquareButton(Icons.Outlined.MoreVert, stringResource(R.string.more), onClick = { menu = true })
                }
                ConnectionBanner(conn, status)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        subviews.isNotEmpty() -> ViewContent(subviews.last(), settings.showHidden)
                        key == Lovelace.OWN -> OwnHome(conn)
                        key != null -> {
                            when {
                                resolved == null && error != null -> MessageView(MdiVector("mdi:alert-circle-outline"), stringResource(R.string.couldnt_load_dashboard), error)
                                resolved == null -> MessageView(MdiVector("mdi:view-dashboard"), stringResource(R.string.loading), stringResource(R.string.dashboards_show_here))
                                tabViews.isEmpty() -> MessageView(MdiVector("mdi:eye-off"), stringResource(R.string.dashboard_empty), stringResource(R.string.no_visible_views))
                                else -> {
                                    val v = tabViews[viewIndex.coerceIn(0, tabViews.lastIndex)].value
                                    androidx.compose.runtime.key(key, viewIndex) { ViewContent(v, settings.showHidden) }
                                }
                            }
                        }
                        page == "logbook" -> LogbookPanel(null)
                        page == "history" -> HistoryPanel()
                        page == "energy" -> EnergyPanel()
                        page == "media" -> MediaPanel()
                        page == "todo" -> TodoPanel()
                        page == "calendar" -> CalendarPanel()
                        page == "map" -> MapPanel()
                    }
                }
            }
        }
    }

    if (menu) {
        CtrlBottomSheet(onDismissRequest = { menu = false }) {
            Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
                GroupRow(stringResource(R.string.search_ha), icon = MdiVector("mdi:magnify"), onClick = { menu = false; nav.navigate(SearchRoute) })
                GroupRow(stringResource(R.string.assist), icon = MdiVector("mdi:comment-processing-outline"), onClick = { menu = false; nav.navigate(AssistRoute()) })
                if (key != null && key != Lovelace.OWN) GroupRow(stringResource(R.string.refresh), icon = MdiVector("mdi:refresh"), onClick = { menu = false; scope.launch { refresh(key) } })
                GroupRow(stringResource(R.string.all_entities), icon = MdiVector("mdi:format-list-bulleted"), onClick = { menu = false; select("dash:" + Lovelace.OWN) })
            }
        }
    }
}

@Composable
private fun CompositionLocalProviderDash(nav: DashNav, content: @Composable () -> Unit) =
    androidx.compose.runtime.CompositionLocalProvider(LocalDashNav provides nav, content = content)

@Composable
private fun Title(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, color = CtrlColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun pageTitle(page: String): String = stringResource(
    when (page) {
        "logbook" -> R.string.activity
        "history" -> R.string.history
        "energy" -> R.string.energy
        "media" -> R.string.media
        "todo" -> R.string.d_todo
        "calendar" -> R.string.calendar
        "map" -> R.string.map
        else -> R.string.overview
    },
)

/** The banner under the top bar while HomeCtrl isn't connected. */
@Composable
fun ConnectionBanner(conn: Conn, status: Status) {
    val nav = LocalNavigator.current
    val (text, action) = when (status) {
        Status.Connected -> return
        Status.Connecting -> stringResource(R.string.connecting_ha) to null
        is Status.Offline -> (stringResource(R.string.cant_reach_ha) + " " + errorText(status.error)) to "retry"
        Status.SignedOut -> stringResource(R.string.err_signed_out) to "signin"
        Status.Locked -> stringResource(R.string.err_locked) to null
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(16.dp))
            .background(if (status is Status.Offline || status == Status.SignedOut) CtrlColors.Error.copy(alpha = 0.14f) else CtrlColors.Surface).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Text, modifier = Modifier.weight(1f), maxLines = 3, overflow = TextOverflow.Ellipsis)
        when (action) {
            "retry" -> TextButton(onClick = { conn.reconnect() }) { Text(stringResource(R.string.try_again), color = CtrlColors.AccentText) }
            "signin" -> TextButton(onClick = { nav.navigate(com.vknxworks.homectrl.ui.nav.SignInRoute(conn.serverId)) }) { Text(stringResource(R.string.sign_in), color = CtrlColors.AccentText) }
        }
    }
    @Suppress("UNUSED_EXPRESSION") ApiError.Network
}

@Composable
private fun Drawer(conn: Conn, selected: String, notificationCount: Int, useDashboards: Boolean, onPick: (String) -> Unit) {
    val c = LocalContext.current.container
    val sid = conn.serverId
    val meta by conn.meta.collectAsState()
    val servers by c.servers.servers.collectAsState()
    var panels = c.lovelace.sidebar(sid)
    if (panels.isEmpty()) {
        // Not fetched yet: the dashboards known, and Activity and History.
        panels = c.lovelace.dashboards(sid).filter { it.show_in_sidebar }.map { d: Dash ->
            Panel(if (d.key.isEmpty()) "lovelace" else d.key, if (d.key == "home") "home" else "lovelace", d.title, d.icon, true, true, d.mode)
        } + listOf(Panel("logbook", "logbook", "logbook", "mdi:format-list-bulleted-type"), Panel("history", "history", "history", "mdi:chart-box"))
    }
    val dashes = c.lovelace.dashboards(sid)
    Column(Modifier.fillMaxHeight().padding(vertical = 12.dp)) {
        Text(servers.firstOrNull { it.id == sid }?.title() ?: "Home Assistant", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold), color = CtrlColors.Text, modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (!useDashboards) DrawerRow("mdi:home", stringResource(R.string.st_home), 0, selected == "dash:" + Lovelace.OWN) { onPick("dash:" + Lovelace.OWN) }
            for (p in panels) {
                val target = targetOf(p)
                if (!useDashboards && target.startsWith("dash:")) continue
                val title = if (p.component == "lovelace" && p.url_path != "lovelace") dashes.firstOrNull { it.key == p.url_path }?.title ?: Lovelace.panelTitle(p) else Lovelace.panelTitle(p)
                DrawerRow(Look.mdi(p.icon.ifEmpty { "mdi:view-dashboard" }) ?: "mdi:view-dashboard", title, 0, selected == target) { onPick(target) }
            }
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).heightIn(min = 1.dp).background(CtrlColors.Divider))
        val updates = conn.entities.value.count { (id, e) -> id.startsWith("update.") && e.state == "on" }
        DrawerRow("mdi:cog", stringResource(R.string.settings), if (conn.isAdmin) updates + RepairsCount.count else 0, false) { onPick("#settings") }
        DrawerRow("mdi:bell", stringResource(R.string.notifications), notificationCount, false) { onPick("#notifications") }
        DrawerRow("mdi:account-circle", meta.user["name"].str?.takeIf { it.isNotEmpty() } ?: stringResource(R.string.you_title), 0, false) { onPick("#you") }
    }
}

@Composable
private fun DrawerRow(icon: String, title: String, badge: Int, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp).heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp))
            .background(if (selected) CtrlColors.Accent.copy(alpha = 0.18f) else androidx.compose.ui.graphics.Color.Transparent).clickable(onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MdiIcon(icon, size = 24.dp, tint = if (selected) CtrlColors.AccentText else CtrlColors.Muted)
        Spacer(Modifier.width(16.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge, color = CtrlColors.Text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (badge > 0) Text(if (badge > 99) "99+" else badge.toString(), style = CtrlType.LabelStrong, color = CtrlColors.OnAccent, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(CtrlColors.Accent).padding(horizontal = 8.dp, vertical = 2.dp))
    }
}
