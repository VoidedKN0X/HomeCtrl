package com.vknxworks.homectrl.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.vknxworks.homectrl.BuildConfig
import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.container
import com.vknxworks.homectrl.data.ha.Status
import com.vknxworks.homectrl.data.ha.Tr
import com.vknxworks.homectrl.data.str
import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.ui.LocalConn
import com.vknxworks.homectrl.ui.components.CtrlButton
import com.vknxworks.homectrl.ui.components.CtrlSquareButton
import com.vknxworks.homectrl.ui.components.Group
import com.vknxworks.homectrl.ui.components.GroupRow
import com.vknxworks.homectrl.ui.components.SectionLabel
import com.vknxworks.homectrl.ui.components.StatusTag
import com.vknxworks.homectrl.ui.icons.MdiIcon
import com.vknxworks.homectrl.ui.lock.AppLock
import com.vknxworks.homectrl.ui.nav.FavouritesRoute
import com.vknxworks.homectrl.ui.nav.LocalNavigator
import com.vknxworks.homectrl.ui.nav.NotificationsRoute
import com.vknxworks.homectrl.ui.nav.ServerRoute
import com.vknxworks.homectrl.ui.nav.SettingsRoute
import com.vknxworks.homectrl.ui.nav.SignInRoute
import com.vknxworks.homectrl.ui.theme.CtrlColors
import com.vknxworks.homectrl.ui.theme.CtrlType
import com.vknxworks.homectrl.ui.theme.Gutter
import com.vknxworks.homectrl.ui.toast

private const val SPONSOR_URL = "https://github.com/sponsors/VoidedKN0X"
private const val REPO_URL = "https://github.com/VoidedKN0X/HomeCtrl"
private const val ISSUES_URL = "https://github.com/VoidedKN0X/HomeCtrl/issues"
private const val LICENCE_URL = "https://www.gnu.org/licenses/gpl-3.0.html"

/**
 * You: who is signed in and how HomeCtrl is connected, your servers (tap one to switch to it), the way to
 * Notifications, Favourites and Settings, and the About section every Ctrl app ends with.
 */
@Composable
fun YouScreen() {
    val context = LocalContext.current
    val c = context.container
    val nav = LocalNavigator.current
    val conn = LocalConn.current
    val servers by c.servers.servers.collectAsState()
    val settings by c.settings.settings.collectAsState()
    val active = servers.firstOrNull { it.id == settings.activeServer } ?: servers.firstOrNull()
    val status = conn?.status?.collectAsState()?.value
    val user = conn?.meta?.collectAsState()?.value?.user

    fun open(url: String) {
        try {
            AppLock.expectReturn()
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Gutter, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            CtrlSquareButton(Icons.Outlined.Close, stringResource(R.string.back), onClick = nav::back)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { SectionLabel(stringResource(R.string.label_profile)) }
            Spacer(Modifier.size(44.dp))
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = Gutter, end = Gutter, top = 10.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(68.dp).clip(RoundedCornerShape(22.dp)).background(CtrlColors.Accent),
                    contentAlignment = Alignment.Center,
                ) { MdiIcon("mdi:home-assistant", size = 34.dp, tint = CtrlColors.OnAccent) }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(user["name"].str?.takeIf { it.isNotEmpty() } ?: stringResource(R.string.you_title), style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(active?.title() ?: stringResource(R.string.home_assistant), style = CtrlType.Data, color = CtrlColors.Muted)
                    if (active != null) {
                        val (txt, on) = when (status) {
                            Status.Connected -> stringResource(if (conn.session?.onLocal == true) R.string.connected_home else R.string.connected_remotely) to true
                            is Status.Offline -> stringResource(R.string.offline) to false
                            Status.SignedOut -> stringResource(R.string.signed_out) to false
                            Status.Locked -> stringResource(R.string.locked) to false
                            else -> stringResource(R.string.connecting) to false
                        }
                        StatusTag(txt, on)
                    }
                }
            }

            Group(stringResource(R.string.servers), footer = stringResource(R.string.servers_footer)) {
                for (s in servers) {
                    GroupRow(
                        s.title(), s.urls().firstOrNull(),
                        icon = com.vknxworks.homectrl.ui.icons.MdiVector("mdi:home-assistant"),
                        onClick = {
                            if (s.id != active?.id) {
                                c.setActive(s.id)
                                toast(context, Tr.f(R.string.switched_to, s.title()))
                            }
                        },
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (s.id == active?.id) Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(CtrlColors.Accent))
                                Spacer(Modifier.width(8.dp))
                                CtrlSquareButton(Icons.Outlined.Settings, stringResource(R.string.server_settings), onClick = { nav.navigate(ServerRoute(s.id)) }, size = 40.dp)
                            }
                        },
                    )
                }
                GroupRow(stringResource(R.string.add_server), icon = Icons.Outlined.Add, showChevron = true, onClick = { nav.navigate(SignInRoute(null)) })
            }

            Group(stringResource(R.string.label_app)) {
                if (active != null) {
                    GroupRow(stringResource(R.string.notifications), stringResource(R.string.has_notifications), icon = Icons.Outlined.Notifications, showChevron = true, onClick = { nav.navigate(NotificationsRoute()) })
                    GroupRow(stringResource(R.string.favourites), stringResource(R.string.favourites_sub), icon = Icons.Outlined.Star, showChevron = true, onClick = { nav.navigate(FavouritesRoute) })
                }
                GroupRow(stringResource(R.string.settings), stringResource(R.string.settings_subtitle), icon = Icons.Outlined.Tune, showChevron = true, onClick = { nav.navigate(SettingsRoute) })
            }

            Group(stringResource(R.string.group_about)) {
                GroupRow(stringResource(R.string.bugs_title), stringResource(R.string.bugs_subtitle), icon = Icons.Outlined.BugReport, showChevron = true, onClick = { open(ISSUES_URL) })
                GroupRow(stringResource(R.string.source_title), stringResource(R.string.source_subtitle), icon = Icons.Outlined.Code, showChevron = true, onClick = { open(REPO_URL) })
                GroupRow(stringResource(R.string.licence_title), stringResource(R.string.licence_subtitle), icon = Icons.Outlined.Gavel, value = "GPL-3.0", onClick = { open(LICENCE_URL) })
            }

            Column(
                Modifier.fillMaxWidth().padding(start = Gutter, end = Gutter, top = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CtrlButton(stringResource(R.string.support_title), onClick = { open(SPONSOR_URL) }, icon = Icons.Outlined.FavoriteBorder, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.label_footer_badges).uppercase(), style = CtrlType.Label.copy(letterSpacing = 0.12.em), color = CtrlColors.Muted, textAlign = TextAlign.Center)
                Text(stringResource(R.string.about_footer, BuildConfig.VERSION_NAME), style = CtrlType.Data, color = CtrlColors.Muted, textAlign = TextAlign.Center)
            }
        }
    }
}
