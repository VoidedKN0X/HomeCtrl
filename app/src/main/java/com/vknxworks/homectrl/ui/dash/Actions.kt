package com.vknxworks.homectrl.ui.dash

import android.content.Context
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.container
import com.vknxworks.homectrl.data.bool
import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.data.ha.Model
import com.vknxworks.homectrl.data.ha.Tr
import com.vknxworks.homectrl.data.isNull
import com.vknxworks.homectrl.data.jo
import com.vknxworks.homectrl.data.list
import com.vknxworks.homectrl.data.obj
import com.vknxworks.homectrl.data.str
import com.vknxworks.homectrl.data.with
import com.vknxworks.homectrl.ui.UiState
import com.vknxworks.homectrl.ui.act
import com.vknxworks.homectrl.ui.errorText
import com.vknxworks.homectrl.ui.openLink
import com.vknxworks.homectrl.ui.quick
import com.vknxworks.homectrl.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Where a dashboard's "navigate" actions go, and Assist. */
class DashNav(val navigate: (String) -> Unit, val assist: () -> Unit)

val LocalDashNav = staticCompositionLocalOf { DashNav({}, {}) }

/** The default of a tap or hold when the card doesn't set one. */
enum class Default { NONE, MORE_INFO, TOGGLE, TOGGLE_OR_INFO }

/** Taps as configured: tap, hold and double tap with toggle, more info, perform action, navigate, url, assist, none. */
object Actions {
    fun canToggle(id: String) = id.substringBefore('.') in setOf(
        "light", "switch", "fan", "input_boolean", "automation", "siren", "humidifier", "cover", "lock", "scene", "script", "button", "input_button",
        "media_player", "valve", "group", "climate", "water_heater", "vacuum", "lawn_mower",
    )

    fun configured(cfg: JsonElement, key: String, default: Default, entity: String?): JsonElement = when (val v = cfg[key]) {
        is JsonObject -> v
        is JsonPrimitive if v.isString -> jo("action" to v.content)
        else -> when (default) {
            Default.NONE -> jo("action" to "none")
            Default.MORE_INFO -> jo("action" to "more-info")
            Default.TOGGLE -> jo("action" to "toggle")
            Default.TOGGLE_OR_INFO -> jo("action" to if (entity != null && canToggle(entity)) "toggle" else "more-info")
        }
    }

    fun kind(a: JsonElement) = a["action"].str ?: "none"
    fun isNone(a: JsonElement) = kind(a) == "none"

    fun toggle(context: Context, id: String) {
        val e = context.container.hub.active()?.entity(id) ?: return
        when (e.domain) {
            "climate", "water_heater", "vacuum", "lawn_mower", "group" -> act(context, e, if (e.domain == "group") "homeassistant" else e.domain, if (Model.isOn(e) || e.state == "on") "turn_off" else "turn_on")
            else -> if (Model.hasQuickAction(e)) quick(context, e) else act(context, e, "homeassistant", "toggle")
        }
    }

    private fun perform(context: Context, a: JsonElement, entity: String?) {
        val svc = a["perform_action"].str ?: a["service"].str ?: return
        if (!svc.contains('.')) return
        var data = a["data"].takeUnless { it.isNull } ?: a["service_data"].takeUnless { it.isNull } ?: JsonObject(emptyMap())
        var target = a["target"]
        if (entity != null) {
            if (target["entity_id"].str == "entity") target = target.with("entity_id", entity)
            if (data["entity_id"].str == "entity") data = data.with("entity_id", entity)
        }
        var msg: JsonElement = jo("type" to "call_service", "domain" to svc.substringBefore('.'), "service" to svc.substringAfter('.'), "service_data" to data)
        if (target is JsonObject) msg = msg.with("target", target)
        val c = context.container
        c.appScope.launch {
            val conn = c.hub.active() ?: return@launch
            runCatching { conn.call(msg) }.onFailure { e -> withContext(Dispatchers.Main) { toast(context, errorText(e)) } }
        }
    }

    /** Runs [a] (asking first when it has a confirmation). */
    fun run(context: Context, nav: DashNav, a: JsonElement, entity0: String?) {
        val entity = a["entity"].str ?: entity0
        val conf = a["confirmation"]
        val me = context.container.hub.active()?.userId.orEmpty()
        val exempt = conf["exemptions"].list.any { it["user"].str == me }
        val ask = !isNone(a) && !exempt && (conf.bool == true || conf.obj != null)
        val go = { doRun(context, nav, a, entity) }
        if (ask) {
            val text = conf["text"].str ?: if (kind(a) == "toggle") Tr.f(R.string.toggle_name_q, entity?.let { context.container.hub.active()?.name(it) }.orEmpty()) else Tr.t(R.string.are_you_sure)
            UiState.confirm.value = Triple(text, Tr.t(R.string.confirm), go)
        } else go()
    }

    private fun doRun(context: Context, nav: DashNav, a: JsonElement, entity: String?) {
        when (kind(a)) {
            "more-info" -> if (entity != null) {
                if (entity.startsWith("camera.")) UiState.camera.value = entity else UiState.detail.value = entity
            }
            "toggle" -> if (entity != null) toggle(context, entity)
            "call-service", "perform-action" -> perform(context, a, entity)
            "navigate" -> a["navigation_path"].str?.let { nav.navigate(it) }
            "url" -> a["url_path"].str?.let { openLink(context, it) }
            "assist" -> nav.assist()
            "none" -> {}
            else -> toast(context, Tr.t(R.string.cant_do_action))
        }
    }
}

/** Tap, hold and double tap as the card [cfg] configures them. */
@Composable
fun Modifier.haTap(cfg: JsonElement, entity: String?, tapDefault: Default, holdDefault: Default = Default.MORE_INFO): Modifier {
    val context = LocalContext.current
    val nav = LocalDashNav.current
    val haptics = LocalHapticFeedback.current
    val tap = Actions.configured(cfg, "tap_action", tapDefault, entity)
    val hold = Actions.configured(cfg, "hold_action", holdDefault, entity)
    val double = Actions.configured(cfg, "double_tap_action", Default.NONE, entity)
    if (Actions.isNone(tap) && Actions.isNone(hold) && Actions.isNone(double)) return this
    return this.combinedClickable(
        onClick = { Actions.run(context, nav, tap, entity) },
        onLongClick = if (Actions.isNone(hold)) null else ({
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            Actions.run(context, nav, hold, entity)
        }),
        onDoubleClick = if (Actions.isNone(double)) null else ({ Actions.run(context, nav, double, entity) }),
    )
}
