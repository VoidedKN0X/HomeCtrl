package com.vknxworks.homectrl.ui.server

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.PersonOff
import androidx.compose.material.icons.outlined.Login
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.container
import com.vknxworks.homectrl.data.ha.Rest
import com.vknxworks.homectrl.data.ha.Status
import com.vknxworks.homectrl.data.ha.Tls
import com.vknxworks.homectrl.data.ha.Tr
import com.vknxworks.homectrl.data.ha.normaliseAddress
import com.vknxworks.homectrl.notify.Sensors
import com.vknxworks.homectrl.ui.components.ConfirmDialog
import com.vknxworks.homectrl.ui.components.CtrlAlertDialog
import com.vknxworks.homectrl.ui.components.CtrlButton
import com.vknxworks.homectrl.ui.components.CtrlTextField
import com.vknxworks.homectrl.ui.components.FieldNote
import com.vknxworks.homectrl.ui.components.Group
import com.vknxworks.homectrl.ui.components.GroupChoice
import com.vknxworks.homectrl.ui.components.GroupRow
import com.vknxworks.homectrl.ui.components.GroupSwitch
import com.vknxworks.homectrl.ui.components.NameDialog
import com.vknxworks.homectrl.ui.components.ScreenTopBar
import com.vknxworks.homectrl.ui.errorText
import com.vknxworks.homectrl.ui.nav.LocalNavigator
import com.vknxworks.homectrl.ui.nav.SignInRoute
import com.vknxworks.homectrl.ui.theme.CtrlColors
import com.vknxworks.homectrl.ui.theme.Gutter
import com.vknxworks.homectrl.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One server's settings: connection, addresses, trusted certificates, notifications and sensors, sign-in. */
@Composable
fun ServerScreen(id: String) {
    val context = LocalContext.current
    val c = context.container
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val servers by c.servers.servers.collectAsState()
    val s = servers.firstOrNull { it.id == id } ?: return
    val shell by c.web.state.collectAsState()
    val pageConnected by c.web.connected.collectAsState()
    val pageLocal by c.web.onLocal.collectAsState()
    val settings by c.settings.settings.collectAsState()
    val isActive = (servers.firstOrNull { it.id == settings.activeServer } ?: servers.firstOrNull())?.id == id
    var name by remember(id) { mutableStateOf(s.name) }
    var local by remember(id) { mutableStateOf(s.internalUrl) }
    var remote by remember(id) { mutableStateOf(s.externalUrl) }
    var refused by remember { mutableStateOf(false) }
    var editEvents by remember { mutableStateOf(false) }
    var editDevice by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<String?>(null) }
    var pendingOn by remember { mutableStateOf<(() -> Unit)?>(null) }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { pendingOn?.invoke(); pendingOn = null }

    /** Turning on something that notifies: asks for Android's notification permission first. */
    fun withNotifications(f: () -> Unit) {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) f() else {
            pendingOn = f
            com.vknxworks.homectrl.ui.lock.AppLock.expectReturn()
            askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    suspend fun notSaved() = withContext(Dispatchers.Main) { toast(context, Tr.t(R.string.err_not_saved)) }

    fun update(f: (com.vknxworks.homectrl.data.ha.Server) -> com.vknxworks.homectrl.data.ha.Server) {
        c.appScope.launch {
            if (!c.servers.updateOrKeep(id, f)) notSaved()
            c.backgroundChanged()
        }
    }

    /** The notify target and the sensors need this phone registered as a mobile app device first. */
    fun setRegistered(on: Boolean, set: (com.vknxworks.homectrl.data.ha.Server, Boolean) -> com.vknxworks.homectrl.data.ha.Server) {
        if (!on) {
            update { set(it, false) }
            return
        }
        c.appScope.launch {
            try {
                c.background.ensureRegistration(id)
                if (!c.servers.updateOrKeep(id) { set(it, true) }) notSaved()
                c.backgroundChanged()
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { toast(context, Tr.f(R.string.couldnt_register, errorText(e))) }
            }
        }
    }

    fun signOut(remove: Boolean) {
        c.appScope.launch {
            if (c.signOut(id, remove)) withContext(Dispatchers.Main) {
                toast(context, Tr.t(if (remove) R.string.server_removed else R.string.signed_out))
                nav.home()
            }
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenTopBar(s.title())
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
            Group(stringResource(R.string.connection)) {
                val failed = shell as? com.vknxworks.homectrl.ui.web.ShellState.Failed
                val text = when {
                    !s.signedIn || (isActive && failed?.signedOut == true) -> stringResource(R.string.signed_out)
                    !isActive -> stringResource(R.string.not_connected)
                    failed != null -> stringResource(R.string.cant_reach_now)
                    pageConnected -> stringResource(if (pageLocal) R.string.via_local else R.string.via_remote)
                    else -> stringResource(R.string.connecting)
                }
                GroupRow(text, listOfNotNull(s.haVersion.takeIf { it.isNotEmpty() }?.let { "Home Assistant $it" }, stringResource(if (s.auth == "token") R.string.signed_in_token else R.string.signed_in_browser)).joinToString(" · "), icon = Icons.Outlined.Wifi)
            }
            Group(stringResource(R.string.server), footer = stringResource(R.string.server_footer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CtrlTextField(name, { name = it.take(60) }, label = { Text(stringResource(R.string.name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    CtrlTextField(local, { local = it }, label = { Text(stringResource(R.string.local_address)) }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                    CtrlTextField(remote, { remote = it }, label = { Text(stringResource(R.string.remote_address)) }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                    if (refused) Text(stringResource(R.string.plain_http_public), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Error)
                    // Saved before plain HTTP was limited to your own network: it keeps working, but says what it costs.
                    else if (listOf(s.internalUrl, s.externalUrl).any { com.vknxworks.homectrl.data.ha.PrivateHosts.isPublicPlainHttp(it) }) {
                        Text(stringResource(R.string.plain_http_warning), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Error)
                    }
                    CtrlButton(stringResource(R.string.save), onClick = {
                        refused = false
                        val ln = normaliseAddress(local)
                        val rn = normaliseAddress(remote)
                        if ((local.isNotBlank() && ln == null) || (remote.isNotBlank() && rn == null) || (ln == null && rn == null)) {
                            toast(context, Tr.t(R.string.not_an_address))
                        } else if (listOf(ln to s.internalUrl, rn to s.externalUrl).any { (now, before) -> now != null && now != before && com.vknxworks.homectrl.data.ha.PrivateHosts.isPublicPlainHttp(now) }) {
                            // A new plain-HTTP address must be on your own network.
                            refused = true
                        } else {
                            c.appScope.launch {
                                if (!c.servers.updateOrKeep(id) { it.copy(name = name.trim(), internalUrl = ln.orEmpty(), externalUrl = rn.orEmpty()) }) {
                                    notSaved()
                                    return@launch
                                }
                                withContext(Dispatchers.Main) { toast(context, Tr.t(R.string.saved)) }
                                c.hub.restartAll()
                                c.backgroundChanged()
                            }
                        }
                    }, modifier = Modifier.fillMaxWidth())
                }
            }
            if (s.pins.isNotEmpty()) Group(stringResource(R.string.trusted_certs), footer = stringResource(R.string.trusted_certs_footer)) {
                for ((k, sha) in s.pins) GroupRow(k, Tls.pretty(sha).take(47) + "…", icon = Icons.Outlined.VerifiedUser, wordButton = true, trailing = {
                    TextButton(onClick = { update { it.copy(pins = it.pins - k) } }) { Text(stringResource(R.string.forget), color = CtrlColors.Error) }
                })
            }
            if (s.signedIn) Group(stringResource(R.string.notifications_and_sensors), footer = stringResource(R.string.background_footer)) {
                GroupSwitch(stringResource(R.string.ha_notifications), stringResource(R.string.ha_notifications_sub), s.notifyPersistent, Icons.Outlined.Notifications) { on ->
                    if (on) withNotifications { update { it.copy(notifyPersistent = true) } } else update { it.copy(notifyPersistent = false) }
                }
                GroupRow(stringResource(R.string.events), Tr.f(R.string.events_sub, s.notifyEvents.joinToString(", ").ifEmpty { Tr.t(R.string.none) }), icon = Icons.Outlined.Bolt, showChevron = true, onClick = { editEvents = true })
                val service = Sensors.notifyService(s.deviceName.ifEmpty { Sensors.defaultDeviceName(context) })
                GroupSwitch(stringResource(R.string.notify_target), Tr.f(R.string.notify_target_sub, service), s.notifyTarget, Icons.Outlined.PhoneAndroid) { on ->
                    if (on) withNotifications { setRegistered(true) { x, v -> x.copy(notifyTarget = v) } } else setRegistered(false) { x, v -> x.copy(notifyTarget = v) }
                }
                if (s.notifyTarget) GroupRow(stringResource(R.string.send_test), icon = Icons.Outlined.Send, onClick = {
                    c.appScope.launch { runCatching { c.background.sendTest(id) }.onFailure { e -> withContext(Dispatchers.Main) { toast(context, errorText(e)) } } }
                })
                GroupSwitch(stringResource(R.string.report_battery), stringResource(R.string.report_battery_sub), s.reportSensors, Icons.Outlined.BatteryStd) { on -> setRegistered(on) { x, v -> x.copy(reportSensors = v) } }
                if (s.reportSensors) GroupChoice(stringResource(R.string.report_every), listOf(1, 5, 15, 30, 60).map { it to if (it == 1) Tr.t(R.string.every_minute) else Tr.f(R.string.every_n_minutes, it) }, s.sensorIntervalMin.coerceIn(1, 60), Icons.Outlined.Timer) { v -> update { it.copy(sensorIntervalMin = v) } }
                GroupRow(stringResource(R.string.device_name), s.deviceName.ifEmpty { Sensors.defaultDeviceName(context) }, icon = Icons.Outlined.Edit, showChevron = true, onClick = { editDevice = true })
                if (s.registration.isNotEmpty()) GroupRow(stringResource(R.string.forget_registration), stringResource(R.string.forget_registration_sub), icon = Icons.Outlined.Delete, titleColor = CtrlColors.Error, onClick = { confirm = "registration" })
            }
            if (s.signedIn) FavouritesGroup(s)
            if (s.signedIn) TileGroup(id)
            Group(stringResource(R.string.sign_in_group)) {
                GroupRow(stringResource(R.string.sign_in_again), icon = Icons.Outlined.Login, showChevron = true, onClick = { nav.navigate(SignInRoute(id)) })
                if (s.signedIn) GroupRow(stringResource(R.string.sign_out), stringResource(R.string.sign_out_sub), icon = Icons.Outlined.Logout, titleColor = CtrlColors.Error, onClick = { confirm = "signout" })
                GroupRow(stringResource(R.string.remove_server), stringResource(R.string.remove_server_sub), icon = Icons.Outlined.PersonOff, titleColor = CtrlColors.Error, onClick = { confirm = "remove" })
            }
        }
    }
    if (editEvents) {
        var text by remember { mutableStateOf(s.notifyEvents.joinToString(", ")) }
        CtrlAlertDialog(
            onDismissRequest = { editEvents = false },
            title = { Text(stringResource(R.string.events), style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FieldNote(stringResource(R.string.events_help))
                    CtrlTextField(text, { text = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    editEvents = false
                    val list = text.split(',').map { it.trim() }.filter { it.isNotEmpty() && it.all { ch -> ch.isLetterOrDigit() || ch == '_' || ch == '.' } }
                    if (list.isNotEmpty()) withNotifications { update { it.copy(notifyEvents = list) } } else update { it.copy(notifyEvents = list) }
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { editEvents = false }) { Text(stringResource(R.string.cancel), color = CtrlColors.Text) } },
        )
    }
    if (editDevice) NameDialog(stringResource(R.string.device_name), s.deviceName.ifEmpty { Sensors.defaultDeviceName(context) }, onDismiss = { editDevice = false }) { n ->
        editDevice = false
        update { it.copy(deviceName = n) }
    }
    when (confirm) {
        "registration" -> ConfirmDialog(stringResource(R.string.forget_registration_q), stringResource(R.string.forget_registration_sub), stringResource(R.string.forget), onDismiss = { confirm = null }) {
            confirm = null
            c.appScope.launch {
                // All of it or nothing.
                if (!c.servers.updateOrKeep(id) { it.copy(registration = "", notifyTarget = false, reportSensors = false) }) notSaved()
                c.backgroundChanged()
            }
        }
        "signout" -> ConfirmDialog(stringResource(R.string.sign_out_q), stringResource(R.string.sign_out_sub), stringResource(R.string.sign_out), onDismiss = { confirm = null }) { confirm = null; signOut(false) }
        "remove" -> ConfirmDialog(stringResource(R.string.remove_server_q), stringResource(R.string.remove_server_sub), stringResource(R.string.remove), onDismiss = { confirm = null }) { confirm = null; signOut(true) }
    }
    @Suppress("UNUSED_EXPRESSION") scope
    @Suppress("UNUSED_EXPRESSION") Gutter
}

/** What the favourites widget shows, picked from what this server has. */
@Composable
private fun FavouritesGroup(s: com.vknxworks.homectrl.data.ha.Server) {
    val context = LocalContext.current
    val c = context.container
    var states by remember(s.id) { mutableStateOf<List<com.vknxworks.homectrl.data.ha.Favourites.Item>?>(null) }
    var loading by remember { mutableStateOf(false) }
    val max = com.vknxworks.homectrl.data.ha.Favourites.MAX
    Group(stringResource(R.string.fav_group), footer = Tr.f(R.string.fav_footer, max)) {
        GroupRow(stringResource(R.string.fav_pick), if (s.favourites.isEmpty()) stringResource(R.string.none) else Tr.f(R.string.fav_count, s.favourites.size, max), icon = Icons.Outlined.StarOutline, showChevron = true, onClick = {
            if (!loading) {
                loading = true
                c.appScope.launch {
                    val list = runCatching { com.vknxworks.homectrl.data.ha.Favourites.items(c.hub.session(s.id)!!.getJson("api/states")) }
                    withContext(Dispatchers.Main) {
                        loading = false
                        list.onSuccess { states = it }.onFailure { e -> toast(context, errorText(e)) }
                    }
                }
            }
        })
    }
    val all = states ?: return
    var picked by remember(all) { mutableStateOf(s.favourites) }
    // Kept when the sheet closes, and also when you go straight to the home screen to look at the widget.
    val saved by androidx.compose.runtime.rememberUpdatedState(s.favourites)
    androidx.lifecycle.compose.LifecycleStartEffect(all) {
        onStopOrDispose {
            val now = picked
            if (now != saved) c.appScope.launch { com.vknxworks.homectrl.notify.FavouritesWidget.choose(context.applicationContext, s.id, now, all) }
        }
    }
    com.vknxworks.homectrl.ui.components.PickSeveralSheet(
        title = stringResource(R.string.fav_pick),
        note = Tr.f(R.string.fav_count, picked.size, max),
        options = all.map { Triple(it.id, it.name, it.id) },
        picked = picked,
        max = max,
        onDismiss = { states = null },
    ) { picked = it }
}

/** The Quick Settings tile: the one entity it switches, picked from what this server has. */
@Composable
private fun TileGroup(id: String) {
    val context = LocalContext.current
    val c = context.container
    var current by remember(id) { mutableStateOf(com.vknxworks.homectrl.notify.EntityTileService.Chosen.entityFor(context, id)) }
    var choices by remember(id) { mutableStateOf<List<com.vknxworks.homectrl.data.ha.QuickTile.Choice>?>(null) }
    var open by remember { mutableStateOf(false) }
    Group(stringResource(R.string.tile_group), footer = stringResource(R.string.tile_footer)) {
        GroupRow(stringResource(R.string.tile_entity), choices?.firstOrNull { it.id == current }?.name ?: current ?: stringResource(R.string.none), icon = Icons.Outlined.Bolt, showChevron = true, onClick = {
            open = true
            c.appScope.launch {
                val list = runCatching { com.vknxworks.homectrl.data.ha.QuickTile.choices(c.hub.session(id)!!.getJson("api/states")) }
                withContext(Dispatchers.Main) {
                    list.onSuccess { choices = it }.onFailure { e -> open = false; toast(context, errorText(e)) }
                }
            }
        })
    }
    val list = choices
    if (open && list != null) {
        com.vknxworks.homectrl.ui.components.ChoiceSheet(stringResource(R.string.tile_entity), listOf<Pair<String?, String>>(null to stringResource(R.string.none)) + list.map { it.id to it.name }, current, onDismiss = { open = false }) { picked ->
            open = false
            current = picked
            com.vknxworks.homectrl.notify.EntityTileService.Chosen.set(context, id, picked, list.firstOrNull { it.id == picked }?.name.orEmpty())
        }
    }
}
