package com.vknxworks.homectrl.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.container
import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.data.ha.Look
import com.vknxworks.homectrl.data.ha.Model
import com.vknxworks.homectrl.data.ha.Rest
import com.vknxworks.homectrl.data.ha.Tr
import com.vknxworks.homectrl.data.jo
import com.vknxworks.homectrl.data.list
import com.vknxworks.homectrl.data.str
import com.vknxworks.homectrl.ui.LocalConn
import com.vknxworks.homectrl.ui.LocalEntities
import com.vknxworks.homectrl.ui.Pictures
import com.vknxworks.homectrl.ui.UiState
import com.vknxworks.homectrl.ui.act
import com.vknxworks.homectrl.ui.components.ChoiceSheet
import com.vknxworks.homectrl.ui.components.CtrlSquareButton
import com.vknxworks.homectrl.ui.components.CtrlSwitch
import com.vknxworks.homectrl.ui.components.CtrlTextField
import com.vknxworks.homectrl.ui.components.Group
import com.vknxworks.homectrl.ui.components.GroupRow
import com.vknxworks.homectrl.ui.components.MessageView
import com.vknxworks.homectrl.ui.components.ScreenTopBar
import com.vknxworks.homectrl.ui.dash.Markdown
import com.vknxworks.homectrl.ui.entity.Pill
import com.vknxworks.homectrl.ui.entity.RoundButton
import com.vknxworks.homectrl.ui.entityColour
import com.vknxworks.homectrl.ui.errorText
import com.vknxworks.homectrl.ui.icons.MdiIcon
import com.vknxworks.homectrl.ui.icons.MdiVector
import com.vknxworks.homectrl.ui.panels.EntityPicker
import com.vknxworks.homectrl.ui.panels.LogbookPanel
import com.vknxworks.homectrl.ui.quick
import com.vknxworks.homectrl.ui.theme.CtrlColors
import com.vknxworks.homectrl.ui.theme.CtrlType
import com.vknxworks.homectrl.ui.theme.Gutter
import com.vknxworks.homectrl.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_ROWS = 300

/** Search Home Assistant: every entity, by name, id or area, filtered by kind; things that toggle have a switch. */
@Composable
fun SearchScreen() {
    val context = LocalContext.current
    val conn = LocalConn.current
    val ents = LocalEntities.current.value
    var q by remember { mutableStateOf("") }
    var domain by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(stringResource(R.string.search_ha))
        CtrlTextField(value = q, onValueChange = { q = it }, singleLine = true, placeholder = { Text(stringResource(R.string.search_entities)) }, modifier = Modifier.fillMaxWidth().padding(horizontal = Gutter))
        val domains = remember(ents.keys) { ents.keys.map { it.substringBefore('.') }.distinct().sortedBy { Model.DOMAINS.indexOf(it).let { i -> if (i < 0) 99 else i } } }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(stringResource(R.string.all), active = domain.isEmpty()) { domain = "" }
            for (d in domains) Pill(Model.domainName(d).takeIf { it != Tr.t(R.string.other) } ?: Model.capitalise(d), active = domain == d) { domain = d }
        }
        val list = remember(q, domain, ents.keys) {
            ents.keys.filter { id ->
                (domain.isEmpty() || id.substringBefore('.') == domain) && (q.isBlank() || (conn?.name(id) ?: id).contains(q, true) || id.contains(q, true) || conn?.areaOf(id)?.let { conn.areaName(it) }?.contains(q, true) == true)
            }.sortedBy { conn?.name(it)?.lowercase() }
        }
        if (list.isEmpty()) MessageView(MdiVector("mdi:magnify"), stringResource(R.string.nothing_found), stringResource(R.string.try_another))
        else LazyColumn(Modifier.navigationBarsPadding(), contentPadding = PaddingValues(horizontal = Gutter)) {
            if (list.size > MAX_ROWS) item { Text(Tr.f(R.string.showing_of, MAX_ROWS, list.size), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, modifier = Modifier.padding(vertical = 6.dp)) }
            items(list.take(MAX_ROWS), key = { it }) { id ->
                val e = ents[id] ?: return@items
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { UiState.detail.value = id }.heightIn(min = 56.dp).padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    MdiIcon(Look.entityIcon(conn, e), size = 24.dp, tint = entityColour(e))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(conn?.name(id) ?: id, style = MaterialTheme.typography.bodyLarge, color = CtrlColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOfNotNull(conn?.areaOf(id)?.let { conn.areaName(it) }, id).joinToString(" · "), style = CtrlType.Data, color = CtrlColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (e.domain in setOf("light", "switch", "fan", "input_boolean", "automation", "siren", "humidifier") && !e.unavailable) CtrlSwitch(e.state == "on", { on -> act(context, e, e.domain, if (on) "turn_on" else "turn_off") })
                    else Text(Model.stateText(e), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 140.dp))
                }
            }
        }
    }
}

/** Assist: talk to Home Assistant in sentences, with the agent of your choice. */
@Composable
fun AssistScreen(question: String?) {
    val context = LocalContext.current
    val c = context.container
    val conn = LocalConn.current
    val settings by c.settings.settings.collectAsState()
    val messages = remember { mutableStateListOf<Pair<String, Boolean>>() }
    var conversation by remember { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val agents by produceState<List<Pair<String, String>>>(emptyList(), conn) {
        value = runCatching { conn?.call(jo("type" to "conversation/agent/list"))?.get("agents")?.list?.mapNotNull { a -> a["id"].str?.let { it to (a["name"].str ?: it) } } }.getOrNull().orEmpty()
    }
    fun ask(t0: String) {
        val t = t0.trim()
        if (t.isEmpty()) return
        messages += t to true
        val thinking = messages.size
        messages += "…" to false
        text = ""
        c.appScope.launch {
            val s = conn?.session
            val r = runCatching { Rest.converse(s ?: throw IllegalStateException(), t, conversation, settings.assistAgent, Tr.language()) }
            withContext(Dispatchers.Main) {
                r.onSuccess { (speech, conv) ->
                    conversation = conv
                    messages[thinking] = speech.ifEmpty { Tr.t(R.string.done) } to false
                }.onFailure { e -> messages[thinking] = errorText(e) to false }
            }
        }
    }
    LaunchedEffect(question) { if (!question.isNullOrBlank()) ask(question) }
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex) }
    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenTopBar(stringResource(R.string.assist)) {
            CtrlSquareButton(Icons.Outlined.Add, stringResource(R.string.new_conversation), onClick = { messages.clear(); conversation = null })
            CtrlSquareButton(Icons.Outlined.MoreVert, stringResource(R.string.assistant), onClick = { picking = true })
        }
        Text(agents.firstOrNull { it.first == settings.assistAgent }?.second ?: stringResource(R.string.home_assistant), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, modifier = Modifier.padding(horizontal = Gutter))
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState, contentPadding = PaddingValues(Gutter), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (messages.isEmpty()) {
                item { Text(stringResource(R.string.assist_intro), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted) }
                items(listOf(R.string.assist_try_1, R.string.assist_try_2, R.string.assist_try_3, R.string.assist_try_4)) { s ->
                    val t = stringResource(s)
                    Pill(t, "mdi:comment-processing-outline") { ask(t) }
                }
            }
            items(messages) { (m, me) ->
                Box(Modifier.fillMaxWidth(), contentAlignment = if (me) Alignment.CenterEnd else Alignment.CenterStart) {
                    Text(
                        m, style = MaterialTheme.typography.bodyLarge, color = if (me) CtrlColors.OnAccent else CtrlColors.Text,
                        modifier = Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(20.dp)).background(if (me) CtrlColors.Accent else CtrlColors.Surface).padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            CtrlTextField(
                value = text, onValueChange = { text = it }, singleLine = true, placeholder = { Text(stringResource(R.string.ask_ha)) }, modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { ask(text) }),
            )
            Spacer(Modifier.width(8.dp))
            RoundButton("mdi:send", stringResource(R.string.send), active = true, enabled = text.isNotBlank()) { ask(text) }
        }
    }
    if (picking) ChoiceSheet(stringResource(R.string.assistant), listOf("" to stringResource(R.string.home_assistant)) + agents, settings.assistAgent, onDismiss = { picking = false }) { a ->
        picking = false
        conversation = null
        c.appScope.launch { c.settings.update { it.copy(assistAgent = a) } }
    }
}

/** Home Assistant's persistent notifications: read and dismiss. */
@Composable
fun NotificationsScreen(serverId: String?) {
    val context = LocalContext.current
    val c = context.container
    val conn = serverId?.let { c.hub.conn(it) } ?: LocalConn.current
    val list by (conn?.notifications ?: remember { kotlinx.coroutines.flow.MutableStateFlow(emptyMap()) }).collectAsState()
    fun dismiss(id: String) = c.appScope.launch {
        runCatching { conn?.service("persistent_notification", "dismiss", null, jo("notification_id" to id)) }.onFailure { e -> withContext(Dispatchers.Main) { toast(context, errorText(e)) } }
    }
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(stringResource(R.string.notifications)) {
            if (list.isNotEmpty()) TextButton(onClick = { list.keys.forEach { dismiss(it) } }) { Text(stringResource(R.string.dismiss_all), color = CtrlColors.AccentText) }
        }
        if (list.isEmpty()) MessageView(MdiVector("mdi:bell-outline"), stringResource(R.string.no_notifications), stringResource(R.string.notifications_show_here))
        else LazyColumn(Modifier.navigationBarsPadding(), contentPadding = PaddingValues(horizontal = Gutter, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list.entries.sortedByDescending { it.value["created_at"].str.orEmpty() }.toList(), key = { it.key }) { (id, v) ->
                com.vknxworks.homectrl.ui.dash.CardBox(padding = 16) {
                    Row(verticalAlignment = Alignment.Top) {
                        Text(v["title"].str?.takeIf { it.isNotEmpty() } ?: stringResource(R.string.notification), style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text, modifier = Modifier.weight(1f))
                        MdiIcon("mdi:close", size = 22.dp, tint = CtrlColors.Muted, modifier = Modifier.clickable { dismiss(id) }, contentDescription = stringResource(R.string.dismiss))
                    }
                    v["created_at"].str?.let { Rest.parseTime(it) }?.let { Text(com.vknxworks.homectrl.data.ha.Fmt.relative(it), style = CtrlType.Data, color = CtrlColors.Muted) }
                    Spacer(Modifier.size(6.dp))
                    Markdown(v["message"].str.orEmpty())
                }
            }
        }
    }
}

/** Favourites: add from a searchable list, reorder, remove; they come first on Home. */
@Composable
fun FavouritesScreen() {
    val c = LocalContext.current.container
    val conn = LocalConn.current
    val servers by c.servers.servers.collectAsState()
    val server = servers.firstOrNull { it.id == conn?.serverId } ?: return
    var picking by remember { mutableStateOf(false) }
    fun set(list: List<String>) = c.appScope.launch { c.servers.update(server.id) { it.copy(favourites = list) } }
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(stringResource(R.string.favourites))
        Column(Modifier.weight(1f).verticalScrollCompat()) {
            Group(stringResource(R.string.favourites), footer = stringResource(R.string.favourites_footer)) {
                if (server.favourites.isEmpty()) GroupRow(stringResource(R.string.no_favourites), stringResource(R.string.no_favourites_body), icon = MdiVector("mdi:star-outline"))
                server.favourites.forEachIndexed { i, id ->
                    GroupRow(conn?.name(id) ?: id, id, icon = MdiVector(conn?.entity(id)?.let { Look.entityIcon(conn, it) }), trailing = {
                        Row {
                            if (i > 0) MdiIcon("mdi:chevron-up", size = 26.dp, tint = CtrlColors.Muted, modifier = Modifier.clickable { set(server.favourites.toMutableList().apply { add(i - 1, removeAt(i)) }) }, contentDescription = stringResource(R.string.move_up))
                            if (i < server.favourites.lastIndex) MdiIcon("mdi:chevron-down", size = 26.dp, tint = CtrlColors.Muted, modifier = Modifier.clickable { set(server.favourites.toMutableList().apply { add(i + 1, removeAt(i)) }) }, contentDescription = stringResource(R.string.move_down))
                            Spacer(Modifier.width(8.dp))
                            MdiIcon("mdi:delete", size = 24.dp, tint = CtrlColors.Error, modifier = Modifier.clickable { set(server.favourites - id) }, contentDescription = stringResource(R.string.remove))
                        }
                    })
                }
                GroupRow(stringResource(R.string.add_favourites), icon = MdiVector("mdi:plus"), onClick = { picking = true })
            }
        }
    }
    if (picking) EntityPicker(stringResource(R.string.add_favourites), onDismiss = { picking = false }) { id ->
        if (id !in server.favourites) set(server.favourites + id)
        toast(c.context, Tr.t(R.string.added))
    }
}

@Composable
private fun Modifier.verticalScrollCompat(): Modifier = this.verticalScroll(rememberScrollState())

/** One entity's logbook. */
@Composable
fun EntityLogbookScreen(id: String) {
    val conn = LocalConn.current
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(conn?.name(id) ?: id)
        Box(Modifier.weight(1f).navigationBarsPadding()) { LogbookPanel(id) }
    }
}

/** A camera full screen, with its live MJPEG stream through Home Assistant. */
@Composable
fun CameraHost() {
    val id by UiState.camera.collectAsState()
    val current = id ?: return
    val conn = LocalConn.current
    Dialog(onDismissRequest = { UiState.camera.value = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        var ended by remember(current) { mutableStateOf(false) }
        val frame by produceState<Bitmap?>(null, current, conn) {
            val s = conn?.session ?: return@produceState
            // A still first, then the stream.
            runCatching { Rest.cameraImage(s, current) }.getOrNull()?.let { b -> withContext(Dispatchers.Default) { Pictures.decode(b) } }?.let { value = it }
            runCatching {
                Rest.cameraStream(s, current).collect { b -> withContext(Dispatchers.Default) { Pictures.decode(b) }?.let { value = it } }
            }
            ended = true
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            frame?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                CtrlSquareButton(Icons.Outlined.Close, stringResource(R.string.close), onClick = { UiState.camera.value = null })
                Spacer(Modifier.width(12.dp))
                Text(conn?.name(current) ?: current, style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.weight(1f))
                Text(stringResource(if (ended) R.string.stream_ended else R.string.live), style = CtrlType.Status, color = if (ended) Color.White.copy(alpha = 0.6f) else Color(0xFFF44336))
            }
        }
    }
}

@Suppress("unused")
private fun keep(e: com.vknxworks.homectrl.data.ha.Entity, c: android.content.Context) = quick(c, e)
