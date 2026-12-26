package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.data.bool
import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.data.jo
import com.vknxworks.homectrl.data.list
import com.vknxworks.homectrl.data.long
import com.vknxworks.homectrl.data.num
import com.vknxworks.homectrl.data.obj
import com.vknxworks.homectrl.data.parseJson
import com.vknxworks.homectrl.data.str
import com.vknxworks.homectrl.data.isNull
import com.vknxworks.homectrl.data.with
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** One entity's state. */
data class Entity(
    val id: String,
    val state: String,
    val attrs: JsonObject = JsonObject(emptyMap()),
    val lastChanged: Double = 0.0,
    val lastUpdated: Double = 0.0,
) {
    val domain: String get() = id.substringBefore('.')
    fun attr(k: String): JsonElement = attrs[k] ?: JsonNull
    fun attrNum(k: String): Double? = attrs[k].num
    fun attrStr(k: String): String? = attrs[k].str
    val supported: Long get() = attrs["supported_features"].long ?: 0
    val unavailable: Boolean get() = state == "unavailable" || state == "unknown"
    val deviceClass: String get() = attrStr("device_class").orEmpty()
}

data class Area(
    val id: String,
    val name: String,
    val icon: String? = null,
    val picture: String? = null,
    val floorId: String? = null,
    val order: Int = 0,
    val temperature: String? = null,
    val humidity: String? = null,
)

data class Floor(val id: String, val name: String, val icon: String?, val level: Long?)

data class RegEntry(
    val name: String? = null,
    val areaId: String? = null,
    val deviceId: String? = null,
    val hidden: Boolean = false,
    /** "config" or "diagnostic" entities stay off the dashboard. */
    val category: Boolean = false,
    val precision: Long? = null,
    val icon: String? = null,
    val platform: String? = null,
    val translationKey: String? = null,
)

data class Device(val name: String, val areaId: String?, val info: JsonElement)

/** Areas, floors, devices, the entity registry and the like: everything but the states. */
data class Meta(
    val areas: List<Area> = emptyList(),
    val floors: List<Floor> = emptyList(),
    val devices: Map<String, Device> = emptyMap(),
    val registry: Map<String, RegEntry> = emptyMap(),
    val config: JsonElement = JsonNull,
    val user: JsonElement = JsonNull,
    val icons: JsonElement = JsonNull,
    val haVersion: String = "",
)

sealed class Status {
    data object Connecting : Status()
    data object Connected : Status()
    data class Offline(val error: ApiError) : Status()
    data object SignedOut : Status()
    data object Locked : Status()
}

/** Why the background connections aren't all there, for the service's notification: what needs the person first. */
enum class BackgroundTrouble {
    SIGNED_OUT, LOCKED, NO_CONNECTION;

    companion object {
        fun of(all: List<Status>): BackgroundTrouble? = all.mapNotNull {
            when (it) {
                Status.Connected -> null
                Status.SignedOut -> SIGNED_OUT
                Status.Locked -> LOCKED
                Status.Connecting, is Status.Offline -> NO_CONNECTION
            }
        }.minOrNull()
    }
}

/** What changed, for whoever follows a connection. */
sealed class Change {
    /** A dashboard was changed in Home Assistant (its url_path; null = the default one). */
    data class Lovelace(val path: String?) : Change()
}

/** The users of a connection: the screen ("ui") and the background service ("notify"). */
enum class User { UI, NOTIFY }

/**
 * The live connection to one Home Assistant server (its WebSocket API): authentication, every entity's state
 * as it changes (subscribe_entities), areas, devices and the entity registry, persistent notifications,
 * service calls, and reconnecting with a growing pause when the connection drops.
 */
class Conn(val serverId: String, private val sessions: (String) -> Session?, private val onVersion: (String, String) -> Unit, private val onName: (String, String) -> Unit, private val scope: CoroutineScope) {
    val status = MutableStateFlow<Status>(Status.Connecting)
    val entities = MutableStateFlow<Map<String, Entity>>(emptyMap())
    /** The first full list of states has arrived. */
    val loaded = MutableStateFlow(false)
    val meta = MutableStateFlow(Meta())
    /** Persistent notifications by id. */
    val notifications = MutableStateFlow<Map<String, JsonElement>>(emptyMap())
    private val _changes = MutableSharedFlow<Change>(extraBufferCapacity = 16)
    val changes: SharedFlow<Change> = _changes

    @Volatile var session: Session? = sessions(serverId)
        private set
    private var job: Job? = null
    private var socket: WebSocket? = null
    private val generation = AtomicLong(0)
    private val nextId = AtomicLong(1)
    private val pending = ConcurrentHashMap<Long, CompletableDeferred<JsonElement>>()
    private val subs = ConcurrentHashMap<Long, (JsonElement) -> Unit>()
    @Volatile private var entitySub: Long? = null
    val users: MutableSet<User> = ConcurrentHashMap.newKeySet()
    @Volatile private var lastPong = 0L
    @Volatile private var reloadPlanned = false
    /** Run after every (re)connection (the background service subscribes there). */
    val onConnected = mutableListOf<(Conn) -> Unit>()

    val connected: Boolean get() = status.value == Status.Connected

    fun start() {
        stop()
        session = sessions(serverId) ?: session
        val gen = generation.incrementAndGet()
        status.value = Status.Connecting
        job = scope.launch { pipe(gen) }
    }

    fun stop() {
        // The keep-alive and any reconnecting of this connection end here too: without it, a closed connection found no
        // answer to its ping a minute later and opened itself again, unseen, for every time HomeCtrl left the screen.
        generation.incrementAndGet()
        if (connected) status.value = Status.Connecting
        job?.cancel()
        job = null
        socket?.close(1000, null)
        socket = null
        failPending()
        subs.clear()
        entitySub = null
    }

    /** Started and not stopped (connected, or trying to be). */
    val running: Boolean get() = job != null

    /** Starts over at once (after a network change, or a dead connection). */
    fun reconnect() {
        session?.resetBase()
        start()
    }

    private fun failPending() {
        pending.values.forEach { it.completeExceptionally(ApiError.Network) }
        pending.clear()
    }

    private suspend fun pipe(gen: Long) {
        var attempt = 0
        while (scope.isActive && generation.get() == gen) {
            val incoming = Channel<String>(Channel.UNLIMITED)
            val err: ApiError = try {
                val ws = open(incoming)
                attempt = 0
                onUp(gen)
                // Reads until the socket closes.
                for (t in incoming) {
                    if (generation.get() != gen) return
                    handle(t)
                }
                ws.cancel()
                ApiError.Network
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                ApiError.from(e)
            }
            if (generation.get() != gen) return
            failPending()
            subs.clear()
            entitySub = null
            // After an error on our side the socket may still be open.
            socket?.cancel()
            socket = null
            session?.resetBase()
            status.value = when (err) {
                is ApiError.SignedOut, is ApiError.SignInLost, is ApiError.Unauthorized -> Status.SignedOut
                is ApiError.Locked -> Status.Locked
                else -> Status.Offline(err)
            }
            if (err is ApiError.SignedOut || err is ApiError.SignInLost || err is ApiError.Unauthorized || err is ApiError.Locked) return
            attempt++
            // 1, 2, 4 … 60 seconds, with a little jitter.
            val secs = minOf(1L shl minOf(attempt, 6), 60L)
            delay(secs * 1000 + (0..999).random())
        }
    }

    /** Connects and authenticates. Messages after auth_ok go to [incoming]. */
    private suspend fun open(incoming: Channel<String>): WebSocket {
        val s = session ?: throw ApiError.NoAddress
        val base = s.connect()
        for (attempt in 0..1) {
            val token = s.token()
            val client = s.wsClient() ?: throw ApiError.Network
            val wsUrl = base.resolve("api/websocket")!!.toString()
            val opened = CompletableDeferred<Unit>()
            val first = Channel<String>(Channel.UNLIMITED)
            var authed = false
            val ws = client.newWebSocket(Request.Builder().url(wsUrl).build(), object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    opened.complete(Unit)
                }
                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (authed) incoming.trySend(text) else first.trySend(text)
                }
                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(1000, null)
                }
                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    incoming.close()
                    first.close()
                }
                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    val e = if (response?.code == 404) ApiError.NotHomeAssistant else ApiError.from(t)
                    opened.completeExceptionally(e)
                    incoming.close()
                    first.close(e)
                }
            })
            try {
                withTimeout(20_000) { opened.await() }
                val hello = withTimeout(15_000) { first.receive() }
                if (parseJson(hello)["type"].str != "auth_required") throw ApiError.NotHomeAssistant
                ws.send(jo("type" to "auth", "access_token" to token).toString())
                val reply = parseJson(withTimeout(15_000) { first.receive() })
                when (reply["type"].str) {
                    "auth_ok" -> {
                        authed = true
                        // Anything that arrived between auth_ok and now.
                        while (true) incoming.trySend(first.tryReceive().getOrNull() ?: break)
                        socket = ws
                        val v = reply["ha_version"].str.orEmpty()
                        meta.value = meta.value.copy(haVersion = v)
                        onVersion(serverId, v)
                        return ws
                    }
                    "auth_invalid" -> {
                        ws.close(1000, null)
                        if (attempt == 0 && s.renewable) {
                            s.tokenRefused()
                            continue
                        }
                        s.noteRefused()
                        throw ApiError.Unauthorized
                    }
                    else -> throw ApiError.Unauthorized
                }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                ws.cancel()
                throw ApiError.Timeout
            } catch (e: Exception) {
                ws.cancel()
                if (e is ApiError && e.unreachable) s.resetBase()
                throw e
            }
        }
        throw ApiError.Unauthorized
    }

    private fun handle(text: String) {
        when (val v = parseJson(text)) {
            is JsonArray -> v.forEach { dispatch(it) }
            null -> {}
            else -> dispatch(v)
        }
    }

    private fun dispatch(m: JsonElement) {
        val id = m["id"].long ?: 0
        when (m["type"].str) {
            "result" -> pending.remove(id)?.let { d ->
                if (m["success"].bool == true) d.complete(m["result"]) else d.completeExceptionally(ApiError.Ha(m["error"]["code"].str.orEmpty(), m["error"]["message"].str.orEmpty()))
            }
            "pong" -> {
                lastPong = System.currentTimeMillis()
                pending.remove(id)?.complete(JsonNull)
            }
            "event" -> subs[id]?.let { h -> runCatching { h(m["event"]) } }
        }
    }

    private fun send(msg: JsonElement, id: Long): Boolean {
        val ws = socket ?: return false
        return ws.send(msg.with("id", id).toString())
    }

    /** Sends a command and waits for its result (30 s at most). */
    suspend fun call(msg: JsonElement): JsonElement {
        if (!connected) throw when (status.value) {
            Status.Locked -> ApiError.Locked
            Status.SignedOut -> ApiError.SignedOut
            else -> ApiError.NotConnected
        }
        val id = nextId.getAndIncrement()
        val d = CompletableDeferred<JsonElement>()
        pending[id] = d
        if (!send(msg, id)) {
            pending.remove(id)
            throw ApiError.Network
        }
        return withTimeoutOrNull(30_000) { d.await() } ?: run {
            pending.remove(id)
            throw ApiError.Timeout
        }
    }

    /** Subscribes; [f] gets every event. Returns the subscription id. */
    fun subscribe(msg: JsonElement, f: (JsonElement) -> Unit): Long? {
        if (!connected) return null
        val id = nextId.getAndIncrement()
        subs[id] = f
        if (!send(msg, id)) {
            subs.remove(id)
            return null
        }
        return id
    }

    fun unsubscribe(id: Long) {
        if (subs.remove(id) != null && connected) send(jo("type" to "unsubscribe_events", "subscription" to id), nextId.getAndIncrement())
    }

    /** Calls a service on an entity (target) with [data]. */
    suspend fun service(domain: String, service: String, entityId: String?, data: JsonElement = JsonObject(emptyMap())): JsonElement {
        var msg: JsonElement = jo("type" to "call_service", "domain" to domain, "service" to service, "service_data" to data)
        if (entityId != null) msg = msg.with("target", mapOf("entity_id" to entityId))
        return call(msg)
    }

    /** Calls a service that returns data (weather forecasts). */
    suspend fun serviceResponse(domain: String, service: String, entityId: String, data: JsonElement = JsonObject(emptyMap())): JsonElement =
        call(jo("type" to "call_service", "domain" to domain, "service" to service, "service_data" to data, "target" to mapOf("entity_id" to entityId), "return_response" to true))["response"]

    private fun onUp(gen: Long) {
        nextId.set(1)
        failPending()
        subs.clear()
        entitySub = null
        loaded.value = false
        lastPong = System.currentTimeMillis()
        status.value = Status.Connected
        scope.launch {
            loadRegistries()
            runCatching { call(jo("type" to "auth/current_user")) }.onSuccess { u -> meta.value = meta.value.copy(user = u) }
            runCatching { call(jo("type" to "get_config")) }.onSuccess { c ->
                c["location_name"].str?.takeIf { it.isNotEmpty() }?.let { onName(serverId, it) }
                meta.value = meta.value.copy(config = c)
            }
        }
        for (ev in listOf("area_registry_updated", "floor_registry_updated", "device_registry_updated", "entity_registry_updated")) {
            subscribe(jo("type" to "subscribe_events", "event_type" to ev)) {
                // Several changes often come at once: one reload shortly after.
                if (!reloadPlanned) {
                    reloadPlanned = true
                    scope.launch {
                        delay(800)
                        reloadPlanned = false
                        loadRegistries()
                    }
                }
            }
        }
        subscribe(jo("type" to "subscribe_events", "event_type" to "lovelace_updated")) { ev ->
            _changes.tryEmit(Change.Lovelace(ev["data"]["url_path"].str))
        }
        notifications.value = emptyMap()
        subscribe(jo("type" to "persistent_notification/subscribe")) { ev ->
            val kind = ev["type"].str
            val n = if (kind == "current") mutableMapOf() else notifications.value.toMutableMap()
            ev["notifications"].obj?.forEach { (id, v) -> if (kind == "removed") n.remove(id) else n[id] = v }
            notifications.value = n
        }
        if (User.UI in users) subscribeEntities()
        keepAlive(gen)
        onConnected.toList().forEach { runCatching { it(this) } }
    }

    suspend fun loadRegistries() {
        var m = meta.value
        runCatching { call(jo("type" to "config/area_registry/list")) }.onSuccess { v ->
            val areas = v.list.mapIndexed { order, a ->
                Area(a["area_id"].str.orEmpty(), a["name"].str.orEmpty(), a["icon"].str, a["picture"].str, a["floor_id"].str, order, a["temperature_entity_id"].str, a["humidity_entity_id"].str)
            }.sortedBy { it.name.lowercase() }
            m = m.copy(areas = areas)
        }
        runCatching { call(jo("type" to "config/floor_registry/list")) }.onSuccess { v ->
            m = m.copy(floors = v.list.map { f -> Floor(f["floor_id"].str.orEmpty(), f["name"].str.orEmpty(), f["icon"].str, f["level"].long) })
        }
        runCatching { call(jo("type" to "config/device_registry/list")) }.onSuccess { v ->
            m = m.copy(devices = v.list.associate { d ->
                val name = d["name_by_user"].str ?: d["name"].str ?: ""
                d["id"].str.orEmpty() to Device(name, d["area_id"].str, jo("model" to d["model"], "manufacturer" to d["manufacturer"], "via_device_id" to d["via_device_id"], "name" to d["name"], "name_by_user" to d["name_by_user"], "disabled_by" to d["disabled_by"]))
            })
        }
        // The compact list made for dashboards; the full one on older servers.
        val reg = HashMap<String, RegEntry>()
        val display = runCatching { call(jo("type" to "config/entity_registry/list_for_display")) }.getOrNull()
        if (display != null) {
            for (e in display["entities"].list) {
                reg[e["ei"].str.orEmpty()] = RegEntry(e["en"].str, e["ai"].str, e["di"].str, e["hb"].bool ?: false, !e["ec"].isNull, e["dp"].long, e["ic"].str, e["pl"].str, e["tk"].str)
            }
        } else {
            runCatching { call(jo("type" to "config/entity_registry/list")) }.onSuccess { v ->
                for (e in v.list.filter { it["disabled_by"].isNull }) {
                    reg[e["entity_id"].str.orEmpty()] = RegEntry(
                        e["name"].str, e["area_id"].str, e["device_id"].str, !e["hidden_by"].isNull, !e["entity_category"].isNull,
                        e["options"]["sensor"]["display_precision"].long ?: e["options"]["sensor"]["suggested_display_precision"].long,
                        e["icon"].str ?: e["original_icon"].str, e["platform"].str, e["translation_key"].str,
                    )
                }
            }
        }
        m = m.copy(registry = reg)
        if (m.icons.isNull) runCatching { call(jo("type" to "frontend/get_icons", "category" to "entity_component")) }.onSuccess { m = m.copy(icons = it["resources"]) }
        if (m.user.isNull) runCatching { call(jo("type" to "auth/current_user")) }.onSuccess { m = m.copy(user = it) }
        meta.value = m.copy(config = meta.value.config.takeUnless { it.isNull } ?: m.config, user = meta.value.user.takeUnless { it.isNull } ?: m.user)
    }

    fun subscribeEntities() {
        if (entitySub != null || !connected) return
        entitySub = subscribe(jo("type" to "subscribe_entities")) { applyEntities(it) }
    }

    fun unsubscribeEntities() {
        entitySub?.let { unsubscribe(it) }
        entitySub = null
    }

    @Synchronized
    private fun applyEntities(ev: JsonElement) {
        val ents = if (!loaded.value && ev["a"] is JsonObject) HashMap() else HashMap(entities.value)
        val full = !loaded.value && ev["a"] is JsonObject
        ev["a"].obj?.forEach { (id, s) ->
            val lc = s["lc"].num ?: 0.0
            ents[id] = Entity(id, stateText(s["s"]), s["a"].obj ?: JsonObject(emptyMap()), lc, s["lu"].num ?: lc)
        }
        ev["c"].obj?.forEach { (id, d) ->
            var e = ents[id] ?: return@forEach
            val plus = d["+"]
            if (!plus.isNull) {
                plus["s"].takeUnless { it.isNull }?.let { e = e.copy(state = stateText(it)) }
                plus["a"].obj?.let { a -> e = e.copy(attrs = JsonObject(e.attrs + a)) }
                val lc = plus["lc"].num
                val lu = plus["lu"].num
                if (lc != null) e = e.copy(lastChanged = lc, lastUpdated = lc) else if (lu != null) e = e.copy(lastUpdated = lu)
            }
            d["-"]["a"].list.mapNotNull { it.str }.takeIf { it.isNotEmpty() }?.let { gone -> e = e.copy(attrs = JsonObject(e.attrs - gone.toSet())) }
            ents[id] = e
        }
        ev["r"].list.mapNotNull { it.str }.forEach { ents.remove(it) }
        entities.value = ents
        if (full) loaded.value = true
    }

    private fun stateText(v: JsonElement): String = (v as? JsonPrimitive)?.content ?: v.toString()

    /** A ping every 30 s; no pong for 75 s means the connection is dead: start over. */
    private fun keepAlive(gen: Long) {
        scope.launch {
            while (generation.get() == gen && connected) {
                delay(30_000)
                if (generation.get() != gen || !connected) break
                if (System.currentTimeMillis() - lastPong > 75_000) {
                    reconnect()
                    break
                }
                send(jo("type" to "ping"), nextId.getAndIncrement())
            }
        }
    }

    // ------------------------------------------------------------ lookups

    /** The entity, with its display precision as the attribute "display_precision" when set. */
    fun entity(id: String): Entity? {
        val e = entities.value[id] ?: return null
        val p = meta.value.registry[id]?.precision ?: return e
        return e.copy(attrs = JsonObject(e.attrs + ("display_precision" to JsonPrimitive(p))))
    }

    /** The name to show: friendly_name, else the registry's, else the object id. */
    fun name(id: String): String {
        entities.value[id]?.attrStr("friendly_name")?.takeIf { it.isNotEmpty() }?.let { return it }
        meta.value.registry[id]?.name?.takeIf { it.isNotEmpty() }?.let { return it }
        return id.substringAfter('.').replace('_', ' ')
    }

    /** The area an entity is in: its own, or its device's. */
    fun areaOf(id: String): String? {
        val r = meta.value.registry[id] ?: return null
        r.areaId?.let { return it }
        return r.deviceId?.let { meta.value.devices[it]?.areaId }
    }

    fun areaName(areaId: String): String? = meta.value.areas.firstOrNull { it.id == areaId }?.name

    /** Shown on HomeCtrl's own dashboard: not hidden, not a configuration or diagnostic entity (unless [showHidden]). */
    fun visible(id: String, showHidden: Boolean): Boolean {
        if (showHidden) return true
        val r = meta.value.registry[id] ?: return true
        return !r.hidden && !r.category
    }

    /** The device an entity belongs to: (device id, its name). */
    fun deviceOf(id: String): Pair<String, String>? {
        val d = meta.value.registry[id]?.deviceId ?: return null
        return d to (meta.value.devices[d]?.name.orEmpty())
    }

    val isAdmin: Boolean get() = meta.value.user["is_admin"].bool ?: false
    val userId: String get() = meta.value.user["id"].str.orEmpty()
    val locationName: String get() = meta.value.config["location_name"].str.orEmpty()
    val temperatureUnit: String get() = meta.value.config["unit_system"]["temperature"].str ?: "°C"
}
