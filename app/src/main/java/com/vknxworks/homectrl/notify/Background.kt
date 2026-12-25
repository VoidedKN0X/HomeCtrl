package com.vknxworks.homectrl.notify

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import com.vknxworks.homectrl.AppContainer
import com.vknxworks.homectrl.MainActivity
import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.container
import com.vknxworks.homectrl.data.JsonFormat
import com.vknxworks.homectrl.data.crypto.SealedFile
import com.vknxworks.homectrl.data.crypto.openSealed
import com.vknxworks.homectrl.data.crypto.sealNew
import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.data.ha.ApiError
import com.vknxworks.homectrl.data.ha.BackgroundTrouble
import com.vknxworks.homectrl.data.ha.Conn
import com.vknxworks.homectrl.data.ha.Rest
import com.vknxworks.homectrl.data.ha.User
import com.vknxworks.homectrl.data.jo
import com.vknxworks.homectrl.data.list
import com.vknxworks.homectrl.data.long
import com.vknxworks.homectrl.data.obj
import com.vknxworks.homectrl.data.str
import com.vknxworks.homectrl.data.text
import com.vknxworks.homectrl.data.with
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** The phone's battery, for the sensors HomeCtrl reports to Home Assistant. */
data class Battery(val present: Boolean = false, val percent: Double = 0.0, val state: String = "not_charging", val charging: Boolean = false, val temperature: Double = 0.0)

/** The battery sensors of this phone, in Home Assistant's mobile app format (sensors.rs in HomeCtrl for Linux). */
object Sensors {
    fun battery(context: Context): Battery {
        val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return Battery()
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        val temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10.0
        val present = i.getBooleanExtra(BatteryManager.EXTRA_PRESENT, level >= 0)
        val state = when (status) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "charging"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "discharging"
            BatteryManager.BATTERY_STATUS_FULL -> "full"
            else -> "not_charging"
        }
        return Battery(present && level >= 0, if (scale > 0) level * 100.0 / scale else 0.0, state, status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL, temp)
    }

    /** The sensors to register (unique key → registration data with its state). */
    fun definitions(b: Battery): List<Pair<String, JsonElement>> {
        if (!b.present) return emptyList()
        val v = mutableListOf<Pair<String, JsonElement>>(
            "battery_level" to jo("type" to "sensor", "name" to "Battery level", "device_class" to "battery", "unit_of_measurement" to "%", "state_class" to "measurement", "entity_category" to "diagnostic", "icon" to "mdi:battery", "state" to Math.round(b.percent)),
            "battery_state" to jo("type" to "sensor", "name" to "Battery state", "device_class" to "enum", "entity_category" to "diagnostic", "icon" to "mdi:battery-charging", "state" to b.state, "attributes" to mapOf("options" to listOf("charging", "discharging", "full", "not_charging", "empty"))),
            "is_charging" to jo("type" to "binary_sensor", "name" to "Is charging", "device_class" to "battery_charging", "entity_category" to "diagnostic", "icon" to "mdi:power-plug", "state" to b.charging),
        )
        if (b.temperature > 0) v += "battery_temperature" to jo("type" to "sensor", "name" to "Battery temperature", "device_class" to "temperature", "unit_of_measurement" to "°C", "state_class" to "measurement", "entity_category" to "diagnostic", "icon" to "mdi:thermometer", "state" to Math.round(b.temperature * 10) / 10.0)
        return v
    }

    /** The states to send (update_sensor_states). */
    fun states(b: Battery, unique: (String) -> String): JsonElement = JsonArray(
        definitions(b).map { (id, d) ->
            var s: JsonElement = jo("unique_id" to unique(id), "type" to d["type"], "state" to d["state"], "icon" to d["icon"])
            d.obj?.get("attributes")?.let { s = s.with("attributes", it) }
            s
        },
    )

    /** notify.mobile_app_<slug of the device name>. */
    fun notifyService(deviceName: String): String {
        val slug = StringBuilder()
        for (c in deviceName.lowercase()) {
            if (c in 'a'..'z' || c in '0'..'9') slug.append(c) else if (!slug.endsWith("_")) slug.append('_')
        }
        return "notify.mobile_app_${slug.toString().trim('_')}"
    }

    fun defaultDeviceName(context: Context): String =
        runCatching { android.provider.Settings.Global.getString(context.contentResolver, android.provider.Settings.Global.DEVICE_NAME) }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: listOf(Build.MANUFACTURER.replaceFirstChar { it.uppercase() }, Build.MODEL).distinct().joinToString(" ").trim()
}

/**
 * Home Assistant in the background, per server and opt-in (notify.rs in HomeCtrl for Linux): its persistent
 * notifications and events as phone notifications, this phone as a notify target (the mobile app's WebSocket push
 * channel) and its battery sensors. With "Run in the background" a foreground service keeps the connections
 * open after HomeCtrl leaves the screen and starts again after a restart; when off, they only run while HomeCtrl
 * is open.
 */
class Background(private val c: AppContainer) {
    private val ctx = c.context
    private val nm = ctx.getSystemService(NotificationManager::class.java)
    private val subs = ConcurrentHashMap<String, List<Long>>()
    private val sensorJobs = ConcurrentHashMap<String, Job>()
    private val watchJobs = ConcurrentHashMap<String, Job>()
    private var batteryReceiver: BroadcastReceiver? = null
    private var lastBattery: Pair<Battery, Long>? = null
    private val seenFile = File(ctx.filesDir, "notified.json")
    private val seenSer = MapSerializer(String.serializer(), SetSerializer(String.serializer()))
    private var seen: MutableMap<String, Set<String>>? = null

    companion object {
        const val CH_HA = "ha"
        const val CH_HIGH = "ha_high"
        const val CH_SERVICE = "service"
        const val SERVICE_ID = 1
        /** A short break (a change of network, a restart of the server) isn't worth a word. */
        private const val TROUBLE_AFTER_MS = 30_000L
    }

    fun channels() {
        nm.createNotificationChannel(NotificationChannel(CH_HA, ctx.getString(R.string.ch_ha), NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CH_HIGH, ctx.getString(R.string.ch_high), NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_SERVICE, ctx.getString(R.string.ch_service), NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(false) })
    }

    fun start() {
        channels()
        c.hub.onConnected += { conn -> onConnected(conn) }
        c.appScope.launch {
            c.servers.servers.map { l -> l.map { listOf(it.id, it.background, it.signedIn, it.notifyEvents, it.notifyTarget, it.reportSensors, it.sensorIntervalMin, it.registration.isNotEmpty()) } }
                .distinctUntilChanged().collectLatest { apply() }
        }
        c.appScope.launch { c.settings.settings.map { it.runInBackground }.distinctUntilChanged().collectLatest { apply() } }
    }

    private fun private(): Boolean = c.vault.enabled && c.settings.settings.value.privateNotifications

    private fun hasPermission() = ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun open(target: String, code: Int): PendingIntent = PendingIntent.getActivity(
        ctx, code, Intent(Intent.ACTION_VIEW, Uri.parse("homectrl://$target"), ctx, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun action(kind: String, target: String, code: Int): PendingIntent = PendingIntent.getBroadcast(
        ctx, code, Intent(ctx, ActionReceiver::class.java).setAction(kind).putExtra("target", target),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Posts one notification; with private notifications only that something came in. */
    private fun post(tag: String, title: String, body: String, high: Boolean, openTarget: String, buttons: List<Triple<String, String, String>>) {
        if (!hasPermission()) return
        val priv = private()
        val b = Notification.Builder(ctx, if (high) CH_HIGH else CH_HA)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (priv) "HomeCtrl" else title)
            .setContentText(if (priv) ctx.getString(R.string.new_notification) else body)
            .setAutoCancel(true)
            .setVisibility(if (priv) Notification.VISIBILITY_PRIVATE else Notification.VISIBILITY_PRIVATE)
            .setContentIntent(open(openTarget, tag.hashCode()))
        if (!priv) {
            b.setStyle(Notification.BigTextStyle().bigText(body))
            buttons.forEachIndexed { i, (label, kind, target) ->
                val pi = if (kind == "uri") PendingIntent.getActivity(ctx, tag.hashCode() + i + 1, Intent(Intent.ACTION_VIEW, Uri.parse(target)), PendingIntent.FLAG_IMMUTABLE)
                else action(kind, target, tag.hashCode() + i + 1)
                b.addAction(Notification.Action.Builder(null, label, pi).build())
            }
        }
        runCatching { nm.notify(tag, 0, b.build()) }
    }

    fun withdraw(tag: String) = runCatching { nm.cancel(tag, 0) }

    // ------------------------------------------------------------ persistent notifications

    @Synchronized
    private fun seenMap(): MutableMap<String, Set<String>> = seen ?: run {
        val m = runCatching {
            val bytes = seenFile.readBytes()
            val plain = if (SealedFile.isSealed(bytes)) c.dataKeys.openSealed(bytes) ?: error("no key") else bytes
            JsonFormat.decodeFromString(seenSer, String(plain)).toMutableMap()
        }.getOrDefault(mutableMapOf())
        seen = m
        m
    }

    @Synchronized
    private fun saveSeen() {
        val sealed = c.dataKeys.sealNew(JsonFormat.encodeToString(seenSer, seenMap()).toByteArray()) ?: return
        runCatching { SealedFile.writeAtomic(seenFile, File(seenFile.path + ".tmp"), sealed) }
    }

    private fun onPersistent(serverId: String, current: Map<String, JsonElement>) {
        val s = c.servers.get(serverId) ?: return
        val ids = current.keys
        val (new, gone) = synchronized(this) {
            val m = seenMap()
            val before = m[serverId]
            m[serverId] = ids.toSet()
            if (before == null) emptyList<Pair<String, JsonElement>>() to emptyList() else current.filterKeys { it !in before }.toList() to before.filter { it !in ids }
        }
        saveSeen()
        gone.forEach { withdraw("pn-$serverId-$it") }
        if (!s.notifyPersistent) return
        for ((id, v) in new) {
            post(
                "pn-$serverId-$id", v["title"].str?.takeIf { it.isNotEmpty() } ?: s.title(), v["message"].str.orEmpty(), false,
                "notifications/$serverId", listOf(Triple(ctx.getString(R.string.dismiss), ActionReceiver.DISMISS, "$serverId|$id")),
            )
        }
    }

    fun dismiss(target: String) {
        val sid = target.substringBefore('|')
        val nid = target.substringAfter('|')
        withdraw("pn-$sid-$nid")
        val conn = c.hub.conn(sid) ?: return
        c.appScope.launch { runCatching { com.vknxworks.homectrl.ui.Net.whenAllowed { conn.service("persistent_notification", "dismiss", null, jo("notification_id" to nid)) } } }
    }

    // ------------------------------------------------------------ events and push

    private fun onEvent(serverId: String, ev: JsonElement) {
        val kind = ev["event_type"].str ?: "event"
        val data = ev["data"]
        val title = data["title"].str ?: kind
        val body = data["message"].str ?: data.obj?.entries?.joinToString("\n") { (k, v) -> "$k: ${v.text ?: v.toString()}" }.orEmpty()
        post("ev-$serverId-${UUID.randomUUID()}", title, body, false, "home", emptyList())
    }

    private fun onPush(serverId: String, webhookId: String, conn: Conn, ev: JsonElement) {
        val msg = ev["message"].str.orEmpty()
        val data = ev["data"]
        val tag = data["tag"].str ?: UUID.randomUUID().toString()
        val id = "push-$serverId-$tag"
        ev["hass_confirm_id"].str?.let { confirm ->
            c.appScope.launch { runCatching { conn.call(jo("type" to "mobile_app/push_notification_confirm", "webhook_id" to webhookId, "confirm_id" to confirm)) } }
        }
        when {
            msg == "clear_notification" -> {
                withdraw(id)
                return
            }
            msg.startsWith("command_") || msg == "request_location_update" || msg == "remove_channel" -> return
        }
        val buttons = data["actions"].list.take(3).mapNotNull { a ->
            val title = a["title"].str.orEmpty()
            val act = a["action"].str.orEmpty()
            if (title.isEmpty() || act.isEmpty()) return@mapNotNull null
            val uri = a["uri"].str
            if (uri != null && uri.startsWith("http")) Triple(title, "uri", uri) else Triple(title, ActionReceiver.PUSH_ACTION, "$serverId|$tag|$act")
        }
        val title = ev["title"].str?.takeIf { it.isNotEmpty() } ?: c.servers.get(serverId)?.title() ?: "Home Assistant"
        val high = data["priority"].str == "high" || data["ttl"].long == 0L || data["push"]["interruption-level"].str == "critical"
        val url = data["url"].str ?: data["clickAction"].str
        val open = if (url != null && url.startsWith("entityId:")) "entity/${url.removePrefix("entityId:")}" else "home"
        post(id, title, msg, high, open, buttons)
    }

    fun pushAction(target: String) {
        val parts = target.split('|', limit = 3)
        if (parts.size < 3) return
        val (sid, tag, act) = parts
        withdraw("push-$sid-$tag")
        c.appScope.launch {
            val reg = runCatching { c.servers.registration(sid) }.getOrNull() ?: return@launch
            val session = c.hub.session(sid) ?: return@launch
            runCatching { com.vknxworks.homectrl.ui.Net.whenAllowed { Rest.webhook(session, reg, "fire_event", jo("event_type" to "mobile_app_notification_action", "event_data" to mapOf("action" to act, "tag" to tag))) } }
        }
    }

    private fun onConnected(conn: Conn) {
        val id = conn.serverId
        val s = c.servers.get(id) ?: return
        if (User.NOTIFY !in conn.users) return
        val list = mutableListOf<Long>()
        for (et in s.notifyEvents.map { it.trim() }.filter { it.isNotEmpty() }) {
            conn.subscribe(jo("type" to "subscribe_events", "event_type" to et)) { onEvent(id, it) }?.let { list += it }
        }
        if (s.notifyTarget) {
            runCatching { c.servers.registration(id) }.getOrNull()?.let { reg ->
                conn.subscribe(jo("type" to "mobile_app/push_notification_channel", "webhook_id" to reg.webhookId, "support_confirm" to true)) { onPush(id, reg.webhookId, conn, it) }?.let { list += it }
            }
        }
        subs[id] = list
        if (s.reportSensors) report(id)
    }

    private fun resubscribe(id: String) {
        val conn = c.hub.conn(id) ?: return
        subs.remove(id)?.forEach { conn.unsubscribe(it) }
        if (conn.connected) onConnected(conn)
    }

    // ------------------------------------------------------------ the mobile app registration and sensors

    suspend fun ensureRegistration(id: String): com.vknxworks.homectrl.data.ha.Registration {
        // One that only can't be opened now is not replaced: Home Assistant would get this phone a second time.
        try {
            c.servers.registration(id)?.let { return it }
        } catch (e: Exception) {
            val why = ApiError.from(e)
            if (why != ApiError.SignInLost) throw why
        }
        val s = c.servers.get(id) ?: throw ApiError.NoAddress
        val session = c.hub.session(id) ?: throw ApiError.NoAddress
        val name = s.deviceName.ifEmpty { Sensors.defaultDeviceName(ctx) }
        val reg = Rest.register(session, ctx.packageName, UUID.randomUUID().toString(), name, Build.MANUFACTURER.replaceFirstChar { it.uppercase() }, Build.MODEL, Build.VERSION.RELEASE)
        try {
            c.servers.setRegistration(id, reg)
        } catch (e: Exception) {
            throw ApiError.from(e)
        }
        c.servers.update(id) { it.copy(deviceName = name) }
        return reg
    }

    /** Sensor reports that waited because Android blocked HomeCtrl's network (no background service running). */
    private val heldReports = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /** Android lets HomeCtrl use the network again: sends the reports that waited. */
    fun networkAllowed() {
        val ids = heldReports.toList()
        heldReports.clear()
        ids.forEach { report(it) }
    }

    fun report(id: String) {
        c.appScope.launch {
            val s = c.servers.get(id) ?: return@launch
            // "Run in the background" can't be read, and it may be off: nothing is reported until it can.
            if (!s.reportSensors || c.settings.safe.unreadable.value) return@launch
            if (com.vknxworks.homectrl.ui.Net.blocked.value && !com.vknxworks.homectrl.ui.Net.resumed.value) {
                heldReports += id
                return@launch
            }
            var reg = runCatching { c.servers.registration(id) }.getOrNull() ?: return@launch
            val session = c.hub.session(id) ?: return@launch
            val b = Sensors.battery(ctx)
            val prefix = reg.deviceId
            val unique = { k: String -> "${prefix}_$k" }
            var added = false
            for ((k, d) in Sensors.definitions(b)) {
                val uid = unique(k)
                if (uid in reg.sensors) continue
                val ok = runCatching { Rest.webhook(session, reg, "register_sensor", d.with("unique_id", uid)) }.isSuccess
                if (ok) {
                    reg = reg.copy(sensors = reg.sensors + uid)
                    added = true
                }
            }
            if (added) runCatching { c.servers.setRegistration(id, reg) }
            try {
                Rest.webhook(session, reg, "update_sensor_states", Sensors.states(b, unique))
                FavouritesWidget.withReport(ctx, id)
            } catch (e: ApiError.Status) {
                if (e.code == 410) {
                    // The device was removed in Home Assistant.
                    runCatching { c.servers.setRegistration(id, null) }
                    c.servers.update(id) { it.copy(notifyTarget = false, reportSensors = false) }
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun planSensors() {
        val want = c.servers.list().filter { it.reportSensors && it.signedIn }.associate { it.id to it.sensorIntervalMin.coerceIn(1, 240) }
        sensorJobs.values.forEach { it.cancel() }
        sensorJobs.clear()
        for ((id, mins) in want) {
            sensorJobs[id] = c.appScope.launch {
                while (true) {
                    delay(mins * 60_000L)
                    report(id)
                }
            }
        }
        if (want.isEmpty()) {
            batteryReceiver?.let { runCatching { ctx.unregisterReceiver(it) } }
            batteryReceiver = null
        } else if (batteryReceiver == null) {
            val r = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    val now = Sensors.battery(ctx)
                    val t = System.currentTimeMillis()
                    val last = lastBattery
                    val send = last == null || (kotlin.math.abs(now.percent - last.first.percent) >= 1.0 && t - last.second >= 60_000) || now.state != last.first.state
                    if (last == null) lastBattery = now to t
                    if (send && last != null) {
                        lastBattery = now to t
                        c.servers.list().filter { it.reportSensors }.forEach { report(it.id) }
                    }
                }
            }
            batteryReceiver = r
            ctx.registerReceiver(r, IntentFilter(Intent.ACTION_BATTERY_CHANGED), Context.RECEIVER_NOT_EXPORTED)
        }
    }

    // ------------------------------------------------------------ applying

    /** Something runs in the background and "Run in the background" is on. */
    fun keepsRunning(): Boolean = c.settings.settings.value.runInBackground && c.servers.list().any { it.background && it.signedIn }

    /** Connects, subscribes and schedules what the servers' settings ask for; starts or stops the service. */
    @Synchronized
    fun apply() {
        for (s in c.servers.list()) {
            if (s.background && s.signedIn) {
                c.hub.acquire(s.id, User.NOTIFY)
                resubscribe(s.id)
                if (watchJobs[s.id] == null) {
                    val conn = c.hub.conn(s.id)
                    if (conn != null) watchJobs[s.id] = c.appScope.launch { conn.notifications.collect { onPersistent(s.id, it) } }
                }
            } else {
                c.hub.conn(s.id)?.let { conn -> subs.remove(s.id)?.forEach { conn.unsubscribe(it) } }
                watchJobs.remove(s.id)?.cancel()
                c.hub.release(s.id, User.NOTIFY)
            }
        }
        val intent = Intent(ctx, BackgroundService::class.java)
        if (keepsRunning()) runCatching { ctx.startForegroundService(intent) } else runCatching { ctx.stopService(intent) }
        planSensors()
        applied.value++
    }

    private val applied = MutableStateFlow(0)
    @Volatile private var trouble: BackgroundTrouble? = null

    /** The service's notification says when there is no connection (for longer than a moment), and why. */
    suspend fun followState() {
        combine(applied, c.hub.version) { a, v -> a to v }.collectLatest {
            val all = c.servers.list().filter { it.background && it.signedIn }.mapNotNull { c.hub.conn(it.id)?.status }
            if (all.isEmpty()) return@collectLatest
            combine(all) { BackgroundTrouble.of(it.toList()) }.distinctUntilChanged().collectLatest { now ->
                if (now != null) delay(TROUBLE_AFTER_MS)
                if (now != trouble) {
                    trouble = now
                    ctx.getSystemService(NotificationManager::class.java).notify(SERVICE_ID, serviceNotification())
                }
            }
        }
    }

    /** Sends a test notification to this phone through Home Assistant's notify service. */
    suspend fun sendTest(id: String) {
        val s = c.servers.get(id) ?: throw ApiError.NoAddress
        val conn = c.hub.conn(id) ?: throw ApiError.NotConnected
        val name = Sensors.notifyService(s.deviceName).removePrefix("notify.")
        conn.service("notify", name, null, jo("title" to "HomeCtrl", "message" to ctx.getString(R.string.test_message)))
    }

    /** A removed server: its notifications go too. */
    fun forgetServer(id: String) {
        val ids = synchronized(this) { seenMap().remove(id) }.orEmpty()
        saveSeen()
        ids.forEach { withdraw("pn-$id-$it") }
        subs.remove(id)
        watchJobs.remove(id)?.cancel()
    }

    /** The service's own notification. */
    fun serviceNotification(): Notification = Notification.Builder(ctx, CH_SERVICE)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(ctx.getString(if (trouble == null) R.string.service_title else R.string.service_title_off))
        .setContentText(ctx.getString(when (trouble) {
            null -> R.string.service_body
            BackgroundTrouble.NO_CONNECTION -> R.string.service_body_off
            BackgroundTrouble.LOCKED -> R.string.err_locked
            BackgroundTrouble.SIGNED_OUT -> R.string.err_signed_out
        }))
        .setOnlyAlertOnce(true)
        .setOngoing(true)
        .setShowWhen(false)
        .setCategory(Notification.CATEGORY_SERVICE)
        .setContentIntent(open("home", 0))
        .build()
}

/**
 * Keeps HomeCtrl's connections open while it's off screen, for the notifications and sensors you turned on for a
 * server ("Run in the background"). Reconnects at once when the phone gets a network back.
 */
class BackgroundService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    private var following: Job? = null

    override fun onCreate() {
        super.onCreate()
        goForeground()
        following = container.appScope.launch { container.background.followState() }
    }

    override fun onDestroy() {
        following?.cancel()
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        goForeground()
        if (!container.background.keepsRunning()) stopSelf()
        return START_STICKY
    }

    private fun goForeground() {
        runCatching { container.background.channels() }
        runCatching { startForeground(Background.SERVICE_ID, container.background.serviceNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) }
            .onFailure { stopSelf() }
    }

}

/** After the phone restarts: the background connections are set up again when they're turned on. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val app = context.applicationContext
        val pending = goAsync()
        val c = app.container
        c.appScope.launch {
            try {
                c.settings.current()
                c.background.apply()
            } finally {
                pending.finish()
            }
        }
    }
}

/** The buttons on HomeCtrl's notifications: dismiss a Home Assistant notification, or an action of a push notification. */
class ActionReceiver : BroadcastReceiver() {
    companion object {
        const val DISMISS = "com.vknxworks.homectrl.DISMISS"
        const val PUSH_ACTION = "com.vknxworks.homectrl.PUSH_ACTION"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val target = intent.getStringExtra("target") ?: return
        val c = context.applicationContext.container
        when (intent.action) {
            DISMISS -> c.background.dismiss(target)
            PUSH_ACTION -> c.background.pushAction(target)
        }
    }
}
