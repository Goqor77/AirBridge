package io.github.jqssun.airplay.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.jqssun.airplay.Prefs
import io.github.jqssun.airplay.R
import io.github.jqssun.airplay.security.SessionHistory
import io.github.jqssun.airplay.service.AirPlayService.ServerState
import io.github.jqssun.airplay.viewmodel.MainViewModel
import java.text.DateFormat
import java.util.Date

@Composable
internal fun BridgeDevices(vm: MainViewModel) {
    val context = LocalContext.current
    val historyFlow = remember(context) { SessionHistory.events(context) }
    val enabledFlow = remember(context) { SessionHistory.enabled(context) }
    val events by historyFlow.collectAsState(initial = emptyList())
    val enabled by enabledFlow.collectAsState(initial = false)
    val count by vm.connectionCount.collectAsState()
    val running by vm.serverState.collectAsState()
    val pin by vm.pref(Prefs.REQUIRE_PIN).collectAsState()
    val takeover by vm.pref(Prefs.ALLOW_NEW_CONN).collectAsState()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocusUntilLanded() }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    if (confirmReset || confirmClear) {
        AlertDialog(onDismissRequest = { confirmReset = false; confirmClear = false },
            title = { Text(stringResource(if (confirmReset) R.string.bridge_reset_pairing else R.string.btn_clear)) },
            text = { Text(stringResource(if (confirmReset) R.string.bridge_reset_warning else R.string.bridge_clear_warning)) },
            confirmButton = { TextButton(onClick = { if (confirmReset) vm.resetPairing() else SessionHistory.clear(context); confirmReset = false; confirmClear = false }, modifier = Modifier.dpadFocus()) { Text(stringResource(R.string.btn_ok)) } },
            dismissButton = { TextButton(onClick = { confirmReset = false; confirmClear = false }, modifier = Modifier.dpadFocus()) { Text(stringResource(R.string.bridge_cancel)) } })
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 24.dp), contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text(stringResource(R.string.bridge_devices), style = MaterialTheme.typography.headlineMedium) }
        item {
            Text(stringResource(R.string.dlna_airplay), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.bridge_connections, count))
            Text(stringResource(if (pin) R.string.bridge_pin_on else R.string.bridge_pin_off), color = MaterialTheme.colorScheme.primary)
            FilterChip(selected = takeover, onClick = { vm.set(Prefs.ALLOW_NEW_CONN, !takeover) }, label = { Text(stringResource(R.string.bridge_takeover)) }, modifier = Modifier.focusRequester(focus).dpadFocus())
            Text(stringResource(R.string.bridge_takeover_hint), style = MaterialTheme.typography.bodySmall)
        }
        item {
            HorizontalDivider()
            Text(stringResource(R.string.pc_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.pc_hint), style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { context.startActivity(android.content.Intent(context, io.github.jqssun.airplay.pc.PcMirrorActivity::class.java)) }, enabled = running == ServerState.STOPPED, modifier = Modifier.dpadFocus()) { Text(stringResource(R.string.pc_open)) }
        }
        item {
            HorizontalDivider()
            Text(stringResource(R.string.dlna_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.dlna_hint), style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { context.startActivity(android.content.Intent(context, io.github.jqssun.airplay.dlna.DlnaActivity::class.java)) }, enabled = running == ServerState.STOPPED, modifier = Modifier.dpadFocus()) { Text(stringResource(R.string.dlna_open)) }
        }
        item {
            HorizontalDivider()
            Text(stringResource(R.string.cast_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.cast_hint), style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { context.startActivity(android.content.Intent(context, io.github.jqssun.airplay.castconnect.CastActivity::class.java)) }, enabled = running == ServerState.STOPPED, modifier = Modifier.dpadFocus()) { Text(stringResource(R.string.cast_open)) }
        }
        item {
            HorizontalDivider()
            Text(stringResource(R.string.mira_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.mira_limit), style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { context.startActivity(android.content.Intent(context, io.github.jqssun.airplay.miracast.MiracastActivity::class.java)) }, enabled = running == ServerState.STOPPED, modifier = Modifier.dpadFocus()) { Text(stringResource(R.string.mira_open)) }
        }
        item { HorizontalDivider(); Text(stringResource(R.string.bridge_pairing_hint), style = MaterialTheme.typography.bodySmall) }
        item { OutlinedButton(onClick = { confirmReset = true }, enabled = running == ServerState.RUNNING, modifier = Modifier.dpadFocus()) { Text(stringResource(R.string.bridge_reset_pairing)) } }
        item { HorizontalDivider(); Text(stringResource(R.string.bridge_history), style = MaterialTheme.typography.titleLarge) }
        item { FilterChip(selected = enabled, onClick = { SessionHistory.setEnabled(context, !enabled) }, label = { Text(stringResource(R.string.bridge_history_enable)) }, modifier = Modifier.dpadFocus()) }
        item { Text(stringResource(R.string.bridge_history_hint), style = MaterialTheme.typography.bodySmall) }
        if (events.isNotEmpty()) item { OutlinedButton(onClick = { confirmClear = true }, modifier = Modifier.dpadFocus()) { Text(stringResource(R.string.btn_clear)) } }
        items(events) { e ->
            val label = when(e.kind) { "open" -> R.string.bridge_event_open; "close" -> R.string.bridge_event_close; "reset" -> R.string.bridge_event_reset; else -> R.string.bridge_event_stop }
            ListItem(headlineContent = { Text(stringResource(label)) }, supportingContent = { Text(DateFormat.getDateTimeInstance().format(Date(e.time))) }, trailingContent = { Text(stringResource(R.string.bridge_connections, e.count)) })
        }
    }
}
