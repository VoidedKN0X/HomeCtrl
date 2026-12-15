package com.vknxworks.homectrl.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.container
import com.vknxworks.homectrl.data.ha.Lovelace
import com.vknxworks.homectrl.data.lock.LockVault
import com.vknxworks.homectrl.data.settings.AppSettings
import com.vknxworks.homectrl.data.settings.LockTimeout
import com.vknxworks.homectrl.ui.LocalConn
import com.vknxworks.homectrl.ui.components.Group
import com.vknxworks.homectrl.ui.components.GroupChoice
import com.vknxworks.homectrl.ui.components.GroupRow
import com.vknxworks.homectrl.ui.components.GroupSwitch
import com.vknxworks.homectrl.ui.components.ScreenTopBar
import com.vknxworks.homectrl.ui.lock.AppLock
import com.vknxworks.homectrl.ui.lock.PinRequest
import com.vknxworks.homectrl.ui.lock.findActivity
import com.vknxworks.homectrl.ui.nav.LocalNavigator
import com.vknxworks.homectrl.ui.nav.ServerRoute
import com.vknxworks.homectrl.ui.openLink
import com.vknxworks.homectrl.ui.theme.PulseAccent
import kotlinx.coroutines.launch

/** HomeCtrl's settings, opened from the drawer or the You page; with the server's own settings and Home Assistant's. */
@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val c = context.container
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    fun set(transform: (AppSettings) -> AppSettings) {
        c.appScope.launch { c.settings.update(transform) }
    }
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(stringResource(R.string.settings))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(top = 4.dp, bottom = 24.dp)) {
            HomeGroup(settings, ::set)
            ServerGroup()
            Group(stringResource(R.string.pulse_appearance)) {
                GroupSwitch(stringResource(R.string.pulse_wallpaper), stringResource(R.string.pulse_wallpaper_subtitle), checked = PulseAccent.enabled, onChange = { PulseAccent.set(it) })
                GroupSwitch(stringResource(R.string.island_reduce_transparency), stringResource(R.string.island_reduce_transparency_subtitle), checked = PulseAccent.reduceTransparency, onChange = { PulseAccent.changeReduceTransparency(it) })
            }
            Group(stringResource(R.string.background), footer = stringResource(R.string.run_in_background_footer)) {
                GroupSwitch(stringResource(R.string.run_in_background), stringResource(R.string.run_in_background_sub), settings.runInBackground, Icons.Outlined.Sync) { on ->
                    set { it.copy(runInBackground = on) }
                }
            }
            BackupGroup()
            PrivacyAndSecurityGroup(settings, ::set)
            Group(stringResource(R.string.language), footer = stringResource(R.string.language_footer)) {
                GroupRow(stringResource(R.string.language), java.util.Locale.getDefault().displayLanguage.replaceFirstChar { it.uppercase() }, icon = Icons.Outlined.Language, showChevron = true, onClick = {
                    runCatching {
                        AppLock.expectReturn()
                        context.startActivity(Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", context.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                })
            }
        }
    }
}

/** What Home shows: your Home Assistant dashboards (and which first), and hidden entities. */
@Composable
private fun HomeGroup(settings: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    val c = LocalContext.current.container
    val conn = LocalConn.current
    Group(stringResource(R.string.st_home)) {
        GroupSwitch(stringResource(R.string.use_dashboards), stringResource(R.string.use_dashboards_sub), settings.useDashboards, Icons.Outlined.Dashboard) { on -> set { it.copy(useDashboards = on) } }
        if (settings.useDashboards && conn != null) {
            val sid = conn.serverId
            val opts = c.lovelace.dashboards(sid).map { it.key to it.title } + (Lovelace.OWN to stringResource(R.string.all_entities))
            val cur = settings.startDashboards[sid] ?: c.lovelace.defaultKey(sid)
            GroupChoice(stringResource(R.string.start_dashboard), opts, cur, Icons.Outlined.Home) { k -> set { it.copy(startDashboards = it.startDashboards + (sid to k)) } }
        }
        GroupSwitch(stringResource(R.string.show_hidden), stringResource(R.string.show_hidden_sub), settings.showHidden, Icons.Outlined.Visibility) { on -> set { it.copy(showHidden = on) } }
    }
}

/** The server on screen: its own settings, and Home Assistant's settings pages (in the browser). */
@Composable
private fun ServerGroup() {
    val context = LocalContext.current
    val nav = LocalNavigator.current
    val conn = LocalConn.current ?: return
    val s = context.container.servers.get(conn.serverId) ?: return
    Group(stringResource(R.string.server)) {
        GroupRow(stringResource(R.string.server_settings), s.title(), icon = Icons.Outlined.Dns, showChevron = true, onClick = { nav.navigate(ServerRoute(s.id)) })
        GroupRow(stringResource(R.string.ha_settings), stringResource(R.string.ha_settings_sub), icon = Icons.Outlined.OpenInNew, onClick = { openLink(context, "/config") })
    }
}

/** Privacy and security: the shared Ctrl series app lock, private notifications, hiding HomeCtrl in screenshots. */
@Composable
private fun PrivacyAndSecurityGroup(settings: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    val context = LocalContext.current
    val c = context.container
    val bioAvailable = remember { AppLock.biometricAvailable(context) }
    val lockOn = c.vault.enabled
    Group(stringResource(R.string.group_privacy), footer = stringResource(R.string.privacy_footer)) {
        GroupSwitch(stringResource(R.string.app_lock), stringResource(R.string.app_lock_subtitle), checked = lockOn, icon = Icons.Outlined.Lock) { on ->
            AppLock.request = if (on) PinRequest.ENABLE else PinRequest.DISABLE
        }
        if (lockOn) {
            GroupRow(stringResource(R.string.lock_change_pin), stringResource(R.string.lock_change_pin_subtitle, LockVault.PIN_MIN), icon = Icons.Outlined.Password, showChevron = true, onClick = { AppLock.request = PinRequest.CHANGE })
            GroupSwitch(
                stringResource(R.string.lock_fingerprint),
                stringResource(if (bioAvailable || c.vault.biometricEnabled) R.string.lock_fingerprint_subtitle else R.string.lock_fingerprint_unavailable),
                checked = c.vault.biometricEnabled,
                icon = Icons.Outlined.Fingerprint,
            ) { on ->
                if (!on) {
                    c.vault.disableBiometric()
                } else if (bioAvailable) {
                    val activity = context.findActivity()
                    val cipher = c.vault.biometricEnrolCipher()
                    if (activity == null || cipher == null) {
                        Toast.makeText(context, context.getString(R.string.lock_fingerprint_setup_failed), Toast.LENGTH_SHORT).show()
                    } else {
                        AppLock.biometricPrompt(activity, context.getString(R.string.lock_fingerprint_enable_title), context.getString(R.string.lock_fingerprint_enable_subtitle), cipher) { unlocked ->
                            if (!c.vault.finishBiometricEnrol(unlocked)) Toast.makeText(context, context.getString(R.string.lock_fingerprint_setup_failed), Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            GroupChoice(stringResource(R.string.lock_again), LockTimeout.entries.map { it to stringResource(it.label) }, settings.lockTimeout, icon = Icons.Outlined.Timer) { t -> set { it.copy(lockTimeout = t) } }
            GroupSwitch(stringResource(R.string.private_notifications), stringResource(R.string.private_notifications_sub), settings.privateNotifications, Icons.Outlined.Notifications) { on -> set { it.copy(privateNotifications = on) } }
        }
        GroupSwitch(stringResource(R.string.hide_screenshots), stringResource(R.string.hide_screenshots_subtitle), checked = settings.hideScreenshots, icon = Icons.Outlined.VisibilityOff) { on -> set { it.copy(hideScreenshots = on) } }
        GroupSwitch(stringResource(R.string.hide_recents), stringResource(R.string.hide_recents_subtitle), checked = settings.hideRecents, icon = Icons.Outlined.Layers) { on -> set { it.copy(hideRecents = on) } }
    }
}
