package com.vknxworks.homectrl.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.container
import com.vknxworks.homectrl.data.ha.ApiError
import com.vknxworks.homectrl.data.ha.Conn
import com.vknxworks.homectrl.data.ha.Entity
import com.vknxworks.homectrl.data.ha.Look
import com.vknxworks.homectrl.data.ha.Model
import com.vknxworks.homectrl.data.ha.Rest
import com.vknxworks.homectrl.data.ha.Tr
import com.vknxworks.homectrl.data.jo
import com.vknxworks.homectrl.ui.components.CtrlAlertDialog
import com.vknxworks.homectrl.ui.lock.AppLock
import com.vknxworks.homectrl.ui.theme.CtrlColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.util.concurrent.ConcurrentHashMap

/** The connection of the server on screen (null while there is none). */
val LocalConn = staticCompositionLocalOf<Conn?> { null }

/** Every entity's state, as one state object (cards read only their own entity from it). */
val LocalEntities = compositionLocalOf<State<Map<String, Entity>>> { mutableStateOf(emptyMap()) }

/** Screen-wide requests: the entity whose details show, a confirmation to ask, a page to open. */
object UiState {
    /** The entity whose details sheet is open. */
    val detail = MutableStateFlow<String?>(null)
    /** The camera shown full screen. */
    val camera = MutableStateFlow<String?>(null)
    /** A confirmation waiting: (title, confirm label, action). */
    val confirm = MutableStateFlow<Triple<String, String, () -> Unit>?>(null)
    /** A target to open ("entity/light.kitchen", "notifications", "dashboard/x", …), from a link or notification. */
    val open = MutableStateFlow<String?>(null)
    /** A Home Assistant path to go to inside the dashboard ("/lovelace/1", "light"). */
    val navigate = MutableStateFlow<String?>(null)
}

/** One entity, following its changes only. */
@Composable
fun rememberEntity(id: String?): Entity? {
    val ents = LocalEntities.current
    val conn = LocalConn.current
    val e by remember(id, ents) { derivedStateOf { id?.let { ents.value[it] } } }
    // With its display precision (the registry's), as Conn.entity gives it.
    return remember(e, conn) { if (e == null || id == null) null else conn?.entity(id) ?: e }
}

fun toast(context: Context, text: String) {
    Toast.makeText(context.applicationContext, text, Toast.LENGTH_SHORT).show()
}

/** An error in words. */
fun errorText(e: Throwable): String {
    if (Net.isBlockedFailure(e)) return Tr.t(R.string.err_net_blocked)
    val a = ApiError.from(e)
    return when (a) {
        is ApiError.Status -> when (a.code) {
            404 -> Tr.t(R.string.err_404)
            403 -> Tr.t(R.string.err_403)
            else -> Tr.f(R.string.err_status, a.code, a.detail.orEmpty()).trim()
        }
        ApiError.Unauthorized -> Tr.t(R.string.err_unauthorized)
        ApiError.SignedOut -> Tr.t(R.string.err_signed_out)
        ApiError.NotHomeAssistant -> Tr.t(R.string.err_not_ha)
        ApiError.UntrustedCertificate -> Tr.t(R.string.err_untrusted)
        ApiError.PinMismatch -> Tr.t(R.string.err_pin_mismatch)
        ApiError.UnknownHost -> Tr.t(R.string.err_unknown_host)
        ApiError.Refused -> Tr.t(R.string.err_refused)
        ApiError.Timeout -> Tr.t(R.string.err_timeout)
        is ApiError.Tls -> Tr.f(R.string.err_tls, a.reason)
        ApiError.Network -> Tr.t(R.string.err_network)
        ApiError.TooLarge -> Tr.t(R.string.err_too_large)
        is ApiError.RedirectRefused -> Tr.f(R.string.err_redirect, a.host)
        ApiError.Locked -> Tr.t(R.string.err_locked)
        ApiError.NoAddress -> Tr.t(R.string.err_no_address)
        ApiError.NotConnected -> Tr.t(R.string.err_not_connected)
        is ApiError.Text -> a.text
        is ApiError.Ha -> a.text.ifEmpty { Tr.t(R.string.err_ha) }
    }
}

/** Calls a service on [e], asking first when it unlocks, opens a lock or disarms. */
fun act(context: Context, e: Entity, domain: String, service: String, data: JsonElement = JsonObject(emptyMap())) {
    val c = context.container
    val go = {
        c.appScope.launch {
            val conn = c.hub.active() ?: return@launch
            runCatching { conn.service(domain, service, e.id, data) }.onFailure { err -> withContext(Dispatchers.Main) { toast(context, errorText(err)) } }
        }
        Unit
    }
    if (Model.needsConfirm(e, service)) {
        val name = c.hub.active()?.name(e.id).orEmpty()
        val (title, label) = when {
            service == "open" -> Tr.f(R.string.open_name_q, name) to Tr.t(R.string.open)
            service.startsWith("alarm_disarm") -> Tr.f(R.string.disarm_name_q, name) to Tr.t(R.string.disarm)
            else -> Tr.f(R.string.unlock_name_q, name) to Tr.t(R.string.unlock)
        }
        UiState.confirm.value = Triple(title, label, go)
    } else {
        go()
    }
}

/** A tap on a tile's icon: the quick thing, or the details when there's none. */
fun quick(context: Context, e: Entity) {
    if (!Model.hasQuickAction(e)) {
        UiState.detail.value = e.id
        return
    }
    val (d, s) = Model.quickAction(e)
    act(context, e, d, s)
}

/** Runs a WebSocket command on the active connection, showing a failure. */
fun call(context: Context, msg: JsonElement, done: (JsonElement) -> Unit = {}) {
    val c = context.container
    c.appScope.launch {
        val conn = c.hub.active() ?: return@launch
        runCatching { conn.call(msg) }
            .onSuccess { r -> withContext(Dispatchers.Main) { done(r) } }
            .onFailure { err -> withContext(Dispatchers.Main) { toast(context, errorText(err)) } }
    }
}

fun service(context: Context, domain: String, service: String, entityId: String?, data: Map<String, Any?> = emptyMap()) {
    val c = context.container
    c.appScope.launch {
        val conn = c.hub.active() ?: return@launch
        runCatching { conn.service(domain, service, entityId, jo(*data.toList().toTypedArray())) }
            .onFailure { err -> withContext(Dispatchers.Main) { toast(context, errorText(err)) } }
    }
}

/** Opens a link in the browser; a path ("/config") on the server's address in use. */
fun openLink(context: Context, url: String) {
    val full = if (url.startsWith("/")) context.container.hub.active()?.session?.currentBase?.resolve(url.trimStart('/'))?.toString() ?: return else url
    try {
        AppLock.expectReturn()
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(full)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        toast(context, Tr.t(R.string.couldnt_open_link))
    }
}

/** A named Home Assistant colour as a Compose colour, outside of composition (null for "accent" and none). */
fun haColourOf(name: String?): Color? = name?.let { Look.RGB[it] }?.let { Color(0xFF000000.toInt() or it) }

/** A named Home Assistant colour as a Compose colour ("accent" for the app's own). */
@Composable
fun haColour(name: String?): Color? = when (name) {
    null -> null
    "accent" -> CtrlColors.AccentText
    else -> Look.RGB[name]?.let { Color(0xFF000000.toInt() or it) }
}

/** The colour of an entity's icon: its state colour, the accent when on, else muted. */
@Composable
fun entityColour(e: Entity?, configured: String? = null): Color {
    if (e == null || e.unavailable) return CtrlColors.Inactive
    val named = Look.named(configured)
    if (configured != null && configured != "state" && named != null) return if (Model.isOn(e) || e.domain in setOf("sensor", "binary_sensor")) haColour(named)!! else CtrlColors.Muted
    return haColour(Look.stateColour(e)) ?: if (Model.isOn(e)) CtrlColors.AccentText else CtrlColors.Muted
}

/** Pictures from the server (and other sites), kept in memory while HomeCtrl runs. */
object Pictures {
    private val cache = object : android.util.LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val failed = ConcurrentHashMap.newKeySet<String>()

    fun clear() {
        cache.evictAll()
        failed.clear()
    }

    fun cached(key: String): Bitmap? = cache.get(key)

    fun decode(bytes: ByteArray, max: Int = 1600): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        var sample = 1
        while (o.outWidth / sample > max || o.outHeight / sample > max) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    /** A picture by its path on the server (or a full address elsewhere, fetched without the sign-in). */
    suspend fun load(conn: Conn, path: String, refresh: Boolean = false): Bitmap? {
        val key = conn.serverId + "|" + path
        if (!refresh) cache.get(key)?.let { return it }
        val s = conn.session ?: return null
        val bytes = runCatching { Rest.picture(s, path) }.getOrNull() ?: return cache.get(key)
        val bmp = withContext(Dispatchers.Default) { decode(bytes) } ?: return null
        cache.put(key, bmp)
        return bmp
    }
}

/** A picture from the server, reloaded every [everyMs] (0: once). */
@Composable
fun rememberPicture(path: String?, everyMs: Long = 0): Bitmap? {
    val conn = LocalConn.current
    val pic by produceState(path?.let { p -> conn?.let { Pictures.cached(it.serverId + "|" + p) } }, path, conn) {
        if (path == null || conn == null) return@produceState
        var first = true
        while (true) {
            Pictures.load(conn, path, refresh = !first)?.let { value = it }
            first = false
            if (everyMs <= 0) break
            kotlinx.coroutines.delay(everyMs)
        }
    }
    return pic
}

/** The app-wide confirmation dialog ([UiState.confirm]). */
@Composable
fun ConfirmHost() {
    val pending by UiState.confirm.collectAsState()
    val p = pending ?: return
    CtrlAlertDialog(
        onDismissRequest = { UiState.confirm.value = null },
        title = { Text(p.first, style = MaterialTheme.typography.titleLarge) },
        confirmButton = { TextButton(onClick = { UiState.confirm.value = null; p.third() }) { Text(p.second) } },
        dismissButton = { TextButton(onClick = { UiState.confirm.value = null }) { Text(stringResource(R.string.cancel), color = CtrlColors.Text) } },
        guard = true,
    )
}
