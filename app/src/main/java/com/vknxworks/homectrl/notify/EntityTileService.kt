package com.vknxworks.homectrl.notify

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.vknxworks.homectrl.data.ha.ApiError
import com.vknxworks.homectrl.MainActivity
import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.container
import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.data.ha.QuickTile
import com.vknxworks.homectrl.data.jo
import com.vknxworks.homectrl.data.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The Quick Settings tile: switches the one entity you chose for it (a server's settings in HomeCtrl). It only
 * talks to your server while the quick settings are open or right after a tap; nothing runs otherwise. With the
 * phone locked, Android asks to unlock first.
 */
class EntityTileService : TileService() {
    private var job: Job? = null

    override fun onStartListening() {
        show()
        refresh()
    }

    override fun onStopListening() {
        job?.cancel()
    }

    override fun onClick() {
        val c = Chosen.read(this)
        if (c == null) {
            openApp()
            return
        }
        if (isLocked) unlockAndRun { tap(c) } else tap(c)
    }

    private fun openApp() {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse("homectrl://you"), this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
    }

    private fun tap(c: Chosen) {
        job?.cancel()
        job = container.appScope.launch {
            val session = container.hub.session(c.server)
            val ok = runCatching {
                val (d, s) = QuickTile.service(c.entity)
                session!!.postJson("api/services/$d/$s", jo("entity_id" to c.entity))
            }.let { it.isSuccess || it.exceptionOrNull() is ApiError.MaybeDone } // Then the state says whether it was done.
            if (!ok) {
                // No sign-in at hand (signed out, or sealed by the app lock): HomeCtrl opens instead.
                withContext(Dispatchers.Main) { if (runCatching { container.servers.tokens(c.server) }.isFailure) openApp() else show(reachable = false) }
                return@launch
            }
            delay(700)
            fetch(c)
        }
    }

    private fun refresh() {
        val c = Chosen.read(this) ?: return
        job?.cancel()
        job = container.appScope.launch { fetch(c) }
    }

    private suspend fun fetch(c: Chosen) {
        val state = runCatching { container.hub.session(c.server)!!.getJson("api/states/${c.entity}")["state"].str.orEmpty() }.getOrNull()
        if (state != null) Chosen.saveState(this, state)
        withContext(Dispatchers.Main) { show(reachable = state != null) }
    }

    private fun show(reachable: Boolean = true) {
        val tile = qsTile ?: return
        val c = Chosen.read(this)
        if (c == null) {
            tile.label = getString(R.string.app_name)
            tile.subtitle = getString(R.string.tile_choose)
            tile.state = Tile.STATE_INACTIVE
        } else {
            tile.label = c.name
            val gone = !reachable || !QuickTile.stateless(c.entity) && QuickTile.unavailable(c.state)
            tile.state = when {
                gone -> Tile.STATE_UNAVAILABLE
                QuickTile.stateless(c.entity) -> Tile.STATE_INACTIVE
                QuickTile.isOn(c.state) -> Tile.STATE_ACTIVE
                else -> Tile.STATE_INACTIVE
            }
            tile.subtitle = when {
                gone -> getString(R.string.tile_unavailable)
                QuickTile.stateless(c.entity) -> getString(R.string.tile_run)
                QuickTile.isOn(c.state) -> getString(R.string.tile_on)
                else -> getString(R.string.tile_off)
            }
        }
        tile.updateTile()
    }

    /** What the tile switches, kept in a small file of its own (the tile runs without HomeCtrl's screens). */
    data class Chosen(val server: String, val entity: String, val name: String, val state: String) {
        companion object {
            private fun prefs(context: Context) = context.getSharedPreferences("tile", Context.MODE_PRIVATE)

            fun read(context: Context): Chosen? {
                val p = prefs(context)
                val server = p.getString("server", null) ?: return null
                val entity = p.getString("entity", null) ?: return null
                if (context.container.servers.get(server)?.signedIn != true) return null
                return Chosen(server, entity, p.getString("name", entity) ?: entity, p.getString("state", "").orEmpty())
            }

            fun entityFor(context: Context, server: String): String? = prefs(context).takeIf { it.getString("server", null) == server }?.getString("entity", null)

            fun set(context: Context, server: String, entity: String?, name: String) {
                val e = prefs(context).edit()
                if (entity == null) e.clear() else e.putString("server", server).putString("entity", entity).putString("name", name).putString("state", "")
                e.apply()
                requestListeningState(context, ComponentName(context, EntityTileService::class.java))
            }

            /** A server was signed out of or removed: its tile goes back to "choose". */
            fun forget(context: Context, server: String) {
                if (prefs(context).getString("server", null) == server) set(context, server, null, "")
            }

            fun saveState(context: Context, state: String) = prefs(context).edit().putString("state", state).apply()
        }
    }
}
