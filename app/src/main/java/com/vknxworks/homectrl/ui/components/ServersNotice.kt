package com.vknxworks.homectrl.ui.components

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.homectrl.AppContainer
import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.data.ha.ServerStore.Trouble
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Says that the list of servers can't be read, or was damaged, instead of looking like a first start. */
@Composable
fun ServersNotice(c: AppContainer) {
    val trouble by c.servers.trouble.collectAsStateWithLifecycle()
    var later by rememberSaveable { mutableStateOf(false) }
    when (trouble) {
        Trouble.NONE -> Unit
        Trouble.DAMAGED -> AlertDialog(
            onDismissRequest = c.servers::dismissDamaged,
            title = { Text(stringResource(R.string.servers_damaged)) },
            text = { Text(stringResource(R.string.servers_damaged_body), Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(c.servers::dismissDamaged) { Text(stringResource(R.string.servers_ok)) } },
        )
        Trouble.UNREAD -> if (!later) Unread(c) { later = true }
    }
}

@Composable
private fun Unread(c: AppContainer, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var sure by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    fun run(action: () -> Boolean) {
        busy = true
        failed = false
        scope.launch {
            val good = withContext(Dispatchers.IO) { action() }
            failed = !good
            busy = false
            if (good) {
                c.hub.restartAll()
                c.backgroundChanged()
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(if (sure) R.string.servers_unread_sure else R.string.servers_unread)) },
        text = {
            val body = stringResource(if (sure) R.string.servers_unread_sure_body else R.string.servers_unread_body)
            val still = stringResource(if (sure) R.string.settings_unreadable_failed else R.string.servers_unread_still)
            Text(if (failed) "$body\n\n$still" else body, Modifier.verticalScroll(rememberScrollState()))
        },
        confirmButton = {
            if (sure) TextButton({ run(c.servers::startOver) }, enabled = !busy) { Text(stringResource(R.string.settings_unreadable_start_over)) }
            else TextButton({ run(c.servers::tryAgain) }, enabled = !busy) { Text(stringResource(R.string.settings_unreadable_try_again)) }
        },
        dismissButton = {
            if (sure) TextButton({ sure = false; failed = false }, enabled = !busy) { Text(stringResource(R.string.settings_unreadable_back)) }
            else TextButton({ sure = true; failed = false }, enabled = !busy) { Text(stringResource(R.string.settings_unreadable_start_over)) }
        },
    )
}
