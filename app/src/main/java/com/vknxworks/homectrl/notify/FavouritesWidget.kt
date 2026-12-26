package com.vknxworks.homectrl.notify

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import android.widget.Toast
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.app.job.JobWorkItem
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Bundle
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.vknxworks.homectrl.MainActivity
import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.container
import com.vknxworks.homectrl.data.JsonFormat
import com.vknxworks.homectrl.data.ha.Favourites
import com.vknxworks.homectrl.data.ha.QuickTile
import com.vknxworks.homectrl.data.ha.Server
import com.vknxworks.homectrl.data.jo
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.ListSerializer
import java.util.Date

/**
 * The favourites widget: the state of up to [Favourites.MAX] entities, switched with a tap. It asks your server only
 * when it's placed, tapped or refreshed, when you leave HomeCtrl, and together with a sensor report you turned on
 * yourself; there is no timer, and without a widget on the home screen nothing here runs. It says how old it is.
 * With the app lock on it shows nothing of your home and keeps nothing on the phone.
 */
object FavouritesWidget {
    private const val PREFS = "favourites_widget"
    private const val JOB = 4_100
    /** A tap that couldn't be carried out by then (no network, a busy phone) is dropped: a lamp mustn't go on an hour later. */
    internal const val TAP_MAX_AGE_MS = 20_000L

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun ids(context: Context): IntArray = runCatching {
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, FavouritesWidgetProvider::class.java))
    }.getOrDefault(IntArray(0))

    /** The server whose favourites are shown: the one HomeCtrl shows, else the first with favourites. */
    fun server(context: Context): Server? {
        val c = context.container
        return c.activeServer()?.takeIf { it.signedIn && it.favourites.isNotEmpty() } ?: c.servers.list().firstOrNull { it.signedIn && it.favourites.isNotEmpty() }
    }

    private fun known(context: Context): List<Favourites.Item> = runCatching {
        JsonFormat.decodeFromString(ListSerializer(Favourites.Item.serializer()), prefs(context).getString("items", null)!!)
    }.getOrDefault(emptyList())

    fun items(context: Context): List<Favourites.Item> = server(context)?.let { Favourites.merge(it.favourites, known(context)) }.orEmpty()

    private fun save(context: Context, items: List<Favourites.Item>) = prefs(context).edit()
        .putString("items", JsonFormat.encodeToString(ListSerializer(Favourites.Item.serializer()), items))
        .putLong("time", System.currentTimeMillis()).apply()

    /** The favourites of [server] were picked from [states], all its entities: they're shown as they are there. */
    suspend fun choose(context: Context, server: String, picked: List<String>, states: List<Favourites.Item>) {
        val c = context.container
        if (!c.servers.updateOrKeep(server) { it.copy(favourites = picked) }) {
            withContext(Dispatchers.Main) { Toast.makeText(context, R.string.err_not_saved, Toast.LENGTH_LONG).show() }
            return
        }
        if (!c.vault.enabled && server(context)?.id == server) save(context, Favourites.merge(picked, states))
        draw(context)
    }

    fun forget(context: Context) = prefs(context).edit().clear().apply()

    /** The choice, the servers or the app lock changed. */
    fun changed(context: Context) {
        if (context.container.vault.enabled || server(context) == null) forget(context)
        if (ids(context).isEmpty()) return
        draw(context)
        refresh(context)
    }

    /** Asks the server for fresh states, when a widget shows them. */
    fun refresh(context: Context) = enqueue(context, Intent())

    fun tap(context: Context, entity: String) {
        if (context.container.vault.enabled) return draw(context)
        draw(context, busy = entity)
        enqueue(context, Intent().putExtra("entity", entity).putExtra("at", System.currentTimeMillis()))
    }

    private fun enqueue(context: Context, work: Intent) {
        if (ids(context).isEmpty() || context.container.vault.enabled || server(context) == null) return
        // Without a network, or on a Wi-Fi that wants you to sign in on its own page first, nothing waits: it says so and stops.
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val now = cm?.activeNetwork ?: return draw(context, failed = true)
        if (cm.getNetworkCapabilities(now)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) == true) return draw(context, failed = true)
        // Any network, also one without internet: Home Assistant is often at home. NETWORK_TYPE_ANY waits until Android has reached the internet.
        val network = NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build()
        val job = JobInfo.Builder(JOB, ComponentName(context, FavouritesWidgetJob::class.java)).setExpedited(true).setRequiredNetwork(network).build()
        runCatching { context.getSystemService(JobScheduler::class.java).enqueue(job, JobWorkItem(work)) }
    }

    /** One tap or refresh, from the job. */
    internal suspend fun run(context: Context, work: Intent) {
        val c = context.container
        // Which server is shown is one of the saved settings.
        c.settings.current()
        val server = server(context)
        if (c.vault.enabled || server == null) return draw(context)
        // Then nobody knows which of several servers this widget shows: a tap could switch something at the wrong one.
        if (c.settings.safe.unreadable.value && c.servers.list().size > 1) return draw(context, failed = true)
        val entity = work.getStringExtra("entity")
        val item = items(context).firstOrNull { it.id == entity }
        val call = item?.let(Favourites::service)
        val ok = withTimeoutOrNull(25_000) {
            runCatching {
                val session = c.hub.session(server.id)!!
                if (call != null && System.currentTimeMillis() - work.getLongExtra("at", 0) <= TAP_MAX_AGE_MS) {
                    try {
                        session.postJson("api/services/${call.first}/${call.second}", jo("entity_id" to item.id))
                    } catch (e: com.vknxworks.homectrl.data.ha.ApiError.MaybeDone) {
                        // The states below say whether it was done.
                    }
                    // Home Assistant answers before a lamp has reported back.
                    delay(700)
                }
                fetch(context, server)
            }.isSuccess
        } == true
        draw(context, failed = !ok)
    }

    /** The states of the favourites of [server], one small request each. */
    suspend fun fetch(context: Context, server: Server) {
        val c = context.container
        val session = c.hub.session(server.id)!!
        session.connect()
        val before = known(context).associateBy { it.id }
        val few = Semaphore(4)
        val fresh = coroutineScope {
            Favourites.merge(server.favourites, emptyList()).map { f ->
                async {
                    few.withPermit {
                        try {
                            Favourites.item(session.getJson("api/states/${f.id}"))
                        } catch (e: com.vknxworks.homectrl.data.ha.ApiError.Status) {
                            // Removed or renamed in Home Assistant.
                            if (e.code != 404) throw e
                            Favourites.Item(f.id, before[f.id]?.name ?: f.id, "unavailable")
                        }
                    }
                }
            }.awaitAll().filterNotNull()
        }
        // The lock can have been turned on meanwhile: then nothing is kept.
        if (!c.vault.enabled) save(context, fresh)
    }

    /** Goes along with a sensor report of [serverId] while the screen is on: the connection is there anyway. */
    suspend fun withReport(context: Context, serverId: String) {
        // With the screen off nobody sees it.
        if (context.getSystemService(android.os.PowerManager::class.java)?.isInteractive != true) return
        if (ids(context).isEmpty() || context.container.vault.enabled) return
        val s = server(context)?.takeIf { it.id == serverId } ?: return
        val ok = runCatching { fetch(context, s) }.isSuccess
        draw(context, failed = !ok)
    }

    // ------------------------------------------------------------ drawing

    fun draw(context: Context, busy: String? = null, failed: Boolean = false, only: IntArray = ids(context)) {
        val m = AppWidgetManager.getInstance(context)
        for (id in only) runCatching {
            @Suppress("DEPRECATION")
            val sizes = m.getAppWidgetOptions(id).getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES).orEmpty().distinct().take(4)
            val v = if (sizes.isEmpty()) views(context, 250f, 120f, busy, failed) else RemoteViews(sizes.associateWith { views(context, it.width, it.height, busy, failed) })
            m.updateAppWidget(id, v)
        }
    }

    private fun open(context: Context, page: String?): PendingIntent {
        val i = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (page == null) i.setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER) else i.setAction(Intent.ACTION_VIEW).setData(Uri.parse("homectrl://$page"))
        return PendingIntent.getActivity(context, 0, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun send(context: Context, action: String, entity: String?): PendingIntent {
        val i = Intent(action, entity?.let { Uri.fromParts("entity", it, null) }, context, FavouritesWidgetProvider::class.java).addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        return PendingIntent.getBroadcast(context, 0, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun message(context: Context, text: Int, page: String?) = RemoteViews(context.packageName, R.layout.widget_favourites_message).apply {
        setTextViewText(R.id.widget_line, context.getString(text))
        setOnClickPendingIntent(R.id.widget_root, open(context, page))
    }

    private fun views(context: Context, w: Float, h: Float, busy: String?, failed: Boolean): RemoteViews {
        if (context.container.vault.enabled) return message(context, R.string.fav_locked, null)
        val items = items(context)
        val server = server(context)
        if (items.isEmpty() || server == null) return message(context, R.string.fav_choose, "you")
        val root = RemoteViews(context.packageName, R.layout.widget_favourites)
        val header = Favourites.header(h)
        root.setViewVisibility(R.id.widget_header, if (header) View.VISIBLE else View.GONE)
        root.setOnClickPendingIntent(R.id.widget_title, open(context, null))
        root.setTextViewText(R.id.widget_title, server.title())
        root.setTextViewText(R.id.widget_time, if (failed) context.getString(R.string.fav_no_answer, time(context)) else time(context))
        root.setOnClickPendingIntent(R.id.widget_refresh, send(context, ACTION_REFRESH, null))
        root.removeAllViews(R.id.widget_rows)
        val (cols, rows) = Favourites.grid(w, h, items.size, context.resources.configuration.fontScale, header)
        for (r in 0 until rows) {
            val row = RemoteViews(context.packageName, R.layout.widget_favourites_row)
            for (k in 0 until cols) row.addView(R.id.widget_row, items.getOrNull(r * cols + k)?.let { cell(context, it, busy == it.id) } ?: RemoteViews(context.packageName, R.layout.widget_favourites_gap))
            root.addView(R.id.widget_rows, row)
        }
        return root
    }

    private fun cell(context: Context, i: Favourites.Item, busy: Boolean): RemoteViews {
        val v = RemoteViews(context.packageName, R.layout.widget_favourites_cell)
        val on = Favourites.isOn(i)
        val state = if (busy) "…" else Favourites.label(i) { word(context, it) }
        v.setInt(R.id.widget_cell, "setBackgroundResource", if (on) R.drawable.widget_cell_on else R.drawable.widget_cell)
        v.setTextViewText(R.id.widget_name, i.name)
        v.setTextViewText(R.id.widget_state, state)
        // By name, so the launcher picks the light or the dark one when the phone switches.
        v.setColor(R.id.widget_name, "setTextColor", if (on) R.color.widget_on_text else R.color.widget_text)
        v.setColor(R.id.widget_state, "setTextColor", if (on) R.color.widget_on_text else R.color.widget_muted)
        v.setContentDescription(R.id.widget_cell, "${i.name}, $state")
        v.setOnClickPendingIntent(R.id.widget_cell, if (Favourites.service(i) != null || QuickTile.pickable(i.id)) send(context, ACTION_TAP, i.id) else open(context, "entity/${i.id}"))
        return v
    }

    private fun word(context: Context, state: String): String? = when (state) {
        "on" -> R.string.tile_on
        "off" -> R.string.tile_off
        "run" -> R.string.tile_run
        "unavailable" -> R.string.tile_unavailable
        "open" -> R.string.fav_open
        "closed" -> R.string.fav_closed
        "locked" -> R.string.fav_is_locked
        "unlocked" -> R.string.fav_unlocked
        "home" -> R.string.fav_home
        "not_home" -> R.string.fav_away
        else -> null
    }?.let(context::getString)

    /** "14:32", or with the day when it isn't today's. */
    private fun time(context: Context): String {
        val t = prefs(context).getLong("time", 0L)
        return when {
            t == 0L -> ""
            DateUtils.isToday(t) -> DateFormat.getTimeFormat(context).format(Date(t))
            else -> DateUtils.formatDateTime(context, t, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_NO_YEAR)
        }
    }

    const val ACTION_TAP = "com.vknxworks.homectrl.widget.TAP"
    const val ACTION_REFRESH = "com.vknxworks.homectrl.widget.REFRESH"
}

/** The widget's receiver: Android and the widget's own buttons only (not exported). */
class FavouritesWidgetProvider : AppWidgetProvider() {
    /** Placed, or drawn again after the phone or HomeCtrl was restarted or updated. */
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        FavouritesWidget.draw(context, only = ids)
        FavouritesWidget.refresh(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = FavouritesWidget.draw(context, only = intArrayOf(id))

    /** The last widget was removed: nothing is kept for it. */
    override fun onDisabled(context: Context) = FavouritesWidget.forget(context)

    override fun onReceive(context: Context, intent: Intent) = when (intent.action) {
        FavouritesWidget.ACTION_TAP -> intent.data?.schemeSpecificPart?.let { FavouritesWidget.tap(context, it) } ?: Unit
        FavouritesWidget.ACTION_REFRESH -> FavouritesWidget.refresh(context)
        else -> super.onReceive(context, intent)
    }
}

/** Carries out the widget's taps and refreshes: Android gives a job the network, which a receiver in the background may not get. */
class FavouritesWidgetJob : JobService() {
    private var running: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        running = container.appScope.launch {
            while (true) {
                val item = runCatching { params.dequeueWork() }.getOrNull() ?: break
                runCatching { FavouritesWidget.run(this@FavouritesWidgetJob, item.intent) }
                runCatching { params.completeWork(item) }
            }
        }
        return true
    }

    /** Android wants it to stop (the network went): not tried again by itself. */
    override fun onStopJob(params: JobParameters): Boolean {
        running?.cancel()
        FavouritesWidget.draw(this, failed = true)
        return false
    }
}
