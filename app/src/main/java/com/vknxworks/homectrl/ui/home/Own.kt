package com.vknxworks.homectrl.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.vknxworks.homectrl.data.ha.Conn
import com.vknxworks.homectrl.data.ha.Look
import com.vknxworks.homectrl.data.ha.Lovelace
import com.vknxworks.homectrl.data.ha.Model
import com.vknxworks.homectrl.data.ha.Status
import com.vknxworks.homectrl.data.ha.Tr
import com.vknxworks.homectrl.data.jo
import com.vknxworks.homectrl.ui.components.CtrlHeroCard
import com.vknxworks.homectrl.ui.components.MessageView
import com.vknxworks.homectrl.ui.components.StatusTag
import com.vknxworks.homectrl.ui.components.bottomClearance
import com.vknxworks.homectrl.ui.dash.HaCard
import com.vknxworks.homectrl.ui.icons.MdiIcon
import com.vknxworks.homectrl.ui.icons.MdiVector
import com.vknxworks.homectrl.ui.nav.FavouritesRoute
import com.vknxworks.homectrl.ui.nav.LocalNavigator
import com.vknxworks.homectrl.ui.theme.CtrlColors
import kotlinx.coroutines.launch

/**
 * HomeCtrl's own layout ("All entities"): a hero with the lights that are on, open covers and locks, the weather
 * and the connection; chips for All, Favourites and every area; tiles by area (by device inside an area) and by kind.
 */
@Composable
fun OwnHome(conn: Conn) {
    val context = LocalContext.current
    val c = context.container
    val nav = LocalNavigator.current
    val settings by c.settings.settings.collectAsState()
    val ents by conn.entities.collectAsState()
    val meta by conn.meta.collectAsState()
    val status by conn.status.collectAsState()
    val loaded by conn.loaded.collectAsState()
    val servers by c.servers.servers.collectAsState()
    val server = servers.firstOrNull { it.id == conn.serverId }
    val filter = settings.homeFilter
    val ids = androidx.compose.runtime.remember(ents.keys, meta, settings.showHidden) {
        val rank = { id: String -> Model.DOMAINS.indexOf(id.substringBefore('.')).let { if (it < 0) 99 else it } }
        ents.keys.filter { conn.visible(it, settings.showHidden) && it.substringBefore('.') in Model.DOMAINS }.sortedWith(compareBy<String> { rank(it) }.thenBy { conn.name(it).lowercase() })
    }
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
        item {
            val lightsOn = ents.values.count { it.domain == "light" && it.state == "on" }
            val open = ents.values.count { (it.domain == "cover" || it.domain == "lock") && Model.isOn(it) }
            val name = conn.locationName.ifEmpty { server?.title().orEmpty() }
            val (txt, active) = when (status) {
                Status.Connected -> (if (conn.session?.onLocal == true) stringResource(R.string.local) else stringResource(R.string.online)) to true
                Status.Connecting -> stringResource(R.string.connecting) to false
                is Status.Offline -> stringResource(R.string.offline) to false
                else -> stringResource(R.string.signed_out) to false
            }
            CtrlHeroCard("${stringResource(R.string.st_home).uppercase()} / ${name.uppercase()}", Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(lightsOn.toString(), style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.SemiBold), color = CtrlColors.Text)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        listOfNotNull(stringResource(if (lightsOn == 1) R.string.light_on else R.string.lights_on), if (open > 0) Tr.f(R.string.n_open_unlocked, open) else null).joinToString(" · "),
                        style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text, modifier = Modifier.padding(bottom = 10.dp),
                    )
                }
                ents.values.filter { it.domain == "weather" }.minByOrNull { it.id }?.let { w ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MdiIcon(Look.entityIcon(conn, w), size = 18.dp, tint = CtrlColors.Muted)
                        Spacer(Modifier.width(8.dp))
                        Text("${conn.name(w.id)} · ${Model.stateText(w)}", style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                StatusTag(txt, active)
            }
        }
        item {
            val opts = listOf("" to stringResource(R.string.all), "fav" to stringResource(R.string.favourites)) + meta.areas.map { it.id to it.name }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((k, label) in opts) {
                    val sel = k == filter
                    Text(
                        label, style = MaterialTheme.typography.labelLarge, color = if (sel) CtrlColors.OnAccent else CtrlColors.Text,
                        modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(if (sel) CtrlColors.Accent else CtrlColors.Surface).clickable { c.appScope.launch { c.settings.update { it.copy(homeFilter = k) } } }.padding(horizontal = 16.dp, vertical = 9.dp),
                    )
                }
            }
        }
        if (filter == "fav" || (filter.isEmpty() && !server?.favourites.isNullOrEmpty())) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    SectionTitle(stringResource(R.string.favourites), Modifier.weight(1f))
                    TextButton(onClick = { nav.navigate(FavouritesRoute) }) { Text(stringResource(R.string.edit), color = CtrlColors.AccentText) }
                }
            }
            val favs = server?.favourites.orEmpty().filter { it in ents }
            if (favs.isEmpty()) item { Text(stringResource(R.string.no_favourites_hint), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, modifier = Modifier.padding(8.dp)) }
            items(favs.chunked(2)) { row -> TileRow(row) }
        }
        if (filter != "fav") {
            if (loaded && ids.isEmpty()) item { MessageView(MdiVector("mdi:home"), stringResource(R.string.nothing_here_yet), stringResource(R.string.no_devices_ha)) }
            val groups = Lovelace.grouped(conn, ids).filter { filter.isEmpty() || it.first == filter }
            for ((_, title, devices) in groups) {
                item { SectionTitle(title, Modifier.padding(top = 14.dp)) }
                for ((dev, list) in devices) {
                    if (dev.isNotEmpty()) item { Text(dev, style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted, modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp)) }
                    val wide = list.filter { it.substringBefore('.') in setOf("camera", "weather", "media_player") }
                    val narrow = list - wide.toSet()
                    items(narrow.chunked(2)) { row -> TileRow(row) }
                    items(wide) { id -> Box(Modifier.padding(4.dp)) { HaCard(wideCard(id)) } }
                }
            }
        }
        item { Spacer(Modifier.size(24.dp).bottomClearance()) }
    }
}

private fun wideCard(id: String) = when (id.substringBefore('.')) {
    "camera" -> jo("type" to "picture-entity", "entity" to id)
    "weather" -> jo("type" to "weather-forecast", "entity" to id, "show_forecast" to true)
    else -> jo("type" to "media-control", "entity" to id)
}

@Composable
private fun TileRow(ids: List<String>) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (id in ids) Box(Modifier.weight(1f).heightIn(min = 60.dp)) { HaCard(jo("type" to "tile", "entity" to id, "icon_tap_action" to mapOf("action" to "toggle"))) }
        if (ids.size == 1) Spacer(Modifier.weight(1f))
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = CtrlColors.Text, modifier = modifier.padding(horizontal = 4.dp, vertical = 6.dp))
}
