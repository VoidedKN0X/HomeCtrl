package com.vknxworks.homectrl.ui.server

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.container
import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.data.ha.ApiError
import com.vknxworks.homectrl.data.ha.OAuthFlow
import com.vknxworks.homectrl.data.ha.Rest
import com.vknxworks.homectrl.data.ha.Server
import com.vknxworks.homectrl.data.ha.Session
import com.vknxworks.homectrl.data.ha.Tls
import com.vknxworks.homectrl.data.ha.Tokens
import com.vknxworks.homectrl.data.ha.Tr
import com.vknxworks.homectrl.data.ha.normaliseAddress
import com.vknxworks.homectrl.data.ha.pinKey
import com.vknxworks.homectrl.data.str
import com.vknxworks.homectrl.ui.components.CtrlAlertDialog
import com.vknxworks.homectrl.ui.components.CtrlButton
import com.vknxworks.homectrl.ui.components.CtrlSecondaryButton
import com.vknxworks.homectrl.ui.components.CtrlTextField
import com.vknxworks.homectrl.ui.components.CtrlWordmark
import com.vknxworks.homectrl.ui.components.FieldNote
import com.vknxworks.homectrl.ui.components.Group
import com.vknxworks.homectrl.ui.components.ScreenTopBar
import com.vknxworks.homectrl.ui.components.SectionLabel
import com.vknxworks.homectrl.ui.errorText
import com.vknxworks.homectrl.ui.icons.MdiIcon
import com.vknxworks.homectrl.ui.lock.AppLock
import com.vknxworks.homectrl.ui.nav.LocalNavigator
import com.vknxworks.homectrl.ui.nav.SignInRoute
import com.vknxworks.homectrl.ui.theme.CtrlColors
import com.vknxworks.homectrl.ui.theme.CtrlType
import com.vknxworks.homectrl.ui.theme.Gutter
import com.vknxworks.homectrl.ui.toast
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.UUID

/** The first screen without a server: what HomeCtrl does, and the way to add one. */
@Composable
fun WelcomeScreen() {
    val nav = LocalNavigator.current
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = Gutter, vertical = 16.dp)) {
        CtrlWordmark("Home")
        Spacer(Modifier.size(48.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { MdiIcon("mdi:home-assistant", size = 96.dp, tint = CtrlColors.AccentText) }
        Spacer(Modifier.size(24.dp))
        Text(stringResource(R.string.welcome_title), style = MaterialTheme.typography.headlineMedium, color = CtrlColors.Text, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.size(12.dp))
        Text(stringResource(R.string.welcome_body), style = MaterialTheme.typography.bodyLarge, color = CtrlColors.Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.size(32.dp))
        CtrlButton(stringResource(R.string.add_server_ha), onClick = { nav.navigate(SignInRoute(null)) }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.size(16.dp))
        Text(stringResource(R.string.welcome_privacy), style = CtrlType.Data, color = CtrlColors.Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

/** Adding a server, or signing in to one again: addresses, then the browser or a long-lived access token. */
@Composable
fun SignInScreen(existing: String?) {
    val context = LocalContext.current
    val c = context.container
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val old = remember(existing) { existing?.let { c.servers.get(it) } }
    var local by remember { mutableStateOf(old?.internalUrl.orEmpty()) }
    var remote by remember { mutableStateOf(old?.externalUrl.orEmpty()) }
    var token by remember { mutableStateOf("") }
    var useToken by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var trust by remember { mutableStateOf<Pair<Tls.CertInfo, CompletableDeferred<Boolean>>?>(null) }
    var flow by remember { mutableStateOf<OAuthFlow?>(null) }
    DisposableEffect(Unit) { onDispose { flow?.cancel() } }

    fun draft(): Server? {
        val ln = normaliseAddress(local)
        val rn = normaliseAddress(remote)
        if (local.isBlank() && remote.isBlank()) {
            message = Tr.t(R.string.enter_address) to true
            return null
        }
        if ((local.isNotBlank() && ln == null) || (remote.isNotBlank() && rn == null)) {
            message = Tr.t(R.string.not_an_address) to true
            return null
        }
        return (old ?: Server(id = UUID.randomUUID().toString(), sensorIntervalMin = 15)).copy(internalUrl = ln.orEmpty(), externalUrl = rn.orEmpty())
    }

    /** Finds the server, asking to trust its certificate when needed. */
    suspend fun reach(d0: Server): Pair<Session, Server> {
        var d = d0
        repeat(3) {
            val s = Session(d, null, null)
            try {
                s.connect()
                return s to d
            } catch (e: ApiError) {
                if (e !is ApiError.UntrustedCertificate && e !is ApiError.PinMismatch) throw e
                var asked = false
                for (u in d.urls().filter { it.startsWith("https://") }) {
                    val info = runCatching { withContext(Dispatchers.IO) { Tls.fetchCert(u) } }.getOrNull() ?: continue
                    val key = pinKey(u.toHttpUrlOrNull()!!)
                    if (d.pins[key] == info.sha256) continue
                    val answer = CompletableDeferred<Boolean>()
                    trust = info to answer
                    if (!answer.await()) throw ApiError.UntrustedCertificate
                    d = d.copy(pins = d.pins + (key to info.sha256))
                    asked = true
                    break
                }
                if (!asked) throw e
            }
        }
        throw ApiError.UntrustedCertificate
    }

    suspend fun finish(d: Server, tokens: Tokens) {
        val cfg = Rest.config(Session(d, tokens, null))
        var s = d
        if (s.name.isEmpty()) s = s.copy(name = cfg["location_name"].str.orEmpty())
        s = s.copy(haVersion = cfg["version"].str.orEmpty(), secret = "")
        try {
            c.servers.add(s, tokens)
        } catch (e: Exception) {
            throw ApiError.from(e)
        }
        c.settings.update { it.copy(activeServer = s.id) }
        c.hub.restartAll()
        c.backgroundChanged()
        withContext(Dispatchers.Main) {
            toast(context, Tr.f(R.string.signed_in_to, s.title()))
            nav.home()
        }
    }

    fun browser() {
        val d = draft() ?: return
        busy = true
        message = Tr.t(R.string.looking_for_server) to false
        scope.launch {
            try {
                val (session, reached) = reach(d)
                val base = session.currentBase ?: throw ApiError.NoAddress
                val f = withContext(Dispatchers.IO) { OAuthFlow.start(base) }
                flow = f
                message = Tr.t(R.string.sign_in_in_browser) to false
                AppLock.expectReturn()
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(f.authorizeUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                val code = f.await(Tr.t(R.string.signed_in_done), Tr.t(R.string.go_back), Tr.t(R.string.go_back_button), Tr.t(R.string.signing_in_failed))
                flow = null
                message = Tr.t(R.string.signing_in) to false
                val dd = reached.copy(auth = "oauth", clientId = f.clientId)
                val s2 = Session(dd, null, null)
                val tokens = Rest.exchangeCode(s2, code, f.clientId)
                finish(dd, tokens)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                message = errorText(e) to true
            } finally {
                busy = false
            }
        }
    }

    fun withToken() {
        val d = draft() ?: return
        if (token.isBlank()) {
            message = Tr.t(R.string.paste_token) to true
            return
        }
        busy = true
        message = Tr.t(R.string.looking_for_server) to false
        scope.launch {
            try {
                val (_, reached) = reach(d)
                finish(reached.copy(auth = "token", clientId = ""), Tokens(token.trim(), "", 0))
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                message = errorText(e) to true
            } finally {
                busy = false
            }
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenTopBar(stringResource(if (old != null) R.string.sign_in_again else R.string.add_server))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
            Group(stringResource(R.string.addresses), footer = stringResource(R.string.addresses_footer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CtrlTextField(local, { local = it }, label = { Text(stringResource(R.string.local_address)) }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                    CtrlTextField(remote, { remote = it }, label = { Text(stringResource(R.string.remote_address)) }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                    FieldNote(stringResource(R.string.address_example))
                }
            }
            message?.let { (m, err) ->
                Text(m, style = MaterialTheme.typography.bodyMedium, color = if (err) CtrlColors.Error else CtrlColors.Muted, modifier = Modifier.padding(horizontal = Gutter + 4.dp, vertical = 8.dp))
            }
            Column(Modifier.padding(horizontal = Gutter, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!useToken) {
                    CtrlButton(stringResource(R.string.sign_in_browser), onClick = ::browser, enabled = !busy, modifier = Modifier.fillMaxWidth())
                    CtrlSecondaryButton(onClick = { useToken = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.use_token_instead)) }
                }
            }
            if (useToken) {
                Group(stringResource(R.string.long_lived_token), footer = stringResource(R.string.token_footer)) {
                    Column(Modifier.padding(16.dp)) {
                        CtrlTextField(token, { token = it }, label = { Text(stringResource(R.string.access_token)) }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false), modifier = Modifier.fillMaxWidth())
                    }
                }
                Column(Modifier.padding(horizontal = Gutter, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CtrlButton(stringResource(R.string.sign_in_token), onClick = ::withToken, enabled = !busy, modifier = Modifier.fillMaxWidth())
                    CtrlSecondaryButton(onClick = { useToken = false }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.sign_in_browser)) }
                }
            }
        }
    }

    trust?.let { (info, answer) ->
        CtrlAlertDialog(
            onDismissRequest = { trust = null; answer.complete(false) },
            title = { Text(stringResource(R.string.trust_cert_q), style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(Tr.f(R.string.trust_cert_body, info.host), style = MaterialTheme.typography.bodyMedium)
                    if (info.subject.isNotEmpty()) Text(info.subject, style = CtrlType.Data, color = CtrlColors.Muted)
                    SectionLabel(stringResource(R.string.sha256_fingerprint))
                    Text(Tls.pretty(info.sha256), style = CtrlType.Data, color = CtrlColors.Text, modifier = Modifier.clip(RoundedCornerShape(8.dp)))
                }
            },
            confirmButton = { TextButton(onClick = { trust = null; answer.complete(true) }) { Text(stringResource(R.string.trust)) } },
            dismissButton = { TextButton(onClick = { trust = null; answer.complete(false) }) { Text(stringResource(R.string.cancel), color = CtrlColors.Text) } },
            guard = true,
        )
    }
    @Suppress("UNUSED_EXPRESSION") Modifier.widthIn(max = 1.dp)
}
