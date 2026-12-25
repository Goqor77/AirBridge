package io.github.jqssun.airplay.ui

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.github.jqssun.airplay.Prefs
import io.github.jqssun.airplay.performance.DevicePerformance
import io.github.jqssun.airplay.service.AirPlayService.ServerState
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.jqssun.airplay.R
import io.github.jqssun.airplay.viewmodel.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogsScreen(viewModel: MainViewModel) {
    val logs by viewModel.logs.collectAsState()
    val listState = rememberLazyListState()
    val server by viewModel.serverState.collectAsState()
    val discovery by viewModel.discoveryStatus.collectAsState()
    val connections by viewModel.connectionCount.collectAsState()
    val usbOnly by viewModel.pref(Prefs.USB_ONLY).collectAsState()
    val ctx = LocalContext.current
    val liteMode by viewModel.pref(Prefs.LITE_MODE).collectAsState()
    val device = remember(ctx) { DevicePerformance.read(ctx) }
    val lite = device.lite(liteMode)
    var network by remember { mutableStateOf(networkInfo(ctx)) }
    LaunchedEffect(lite) { while (true) { network = networkInfo(ctx); delay(if (lite) 10000L else 4000L) } }
    val statusLabel = when {
        server == ServerState.ERROR -> R.string.error_starting_server
        server == ServerState.STOPPED -> R.string.server_stopped
        discovery == "ready" || discovery == "usb_ready" -> R.string.bridge_ready
        discovery == "offline" -> R.string.bridge_offline
        discovery == "retrying" -> R.string.bridge_retrying
        discovery == "usb_wait" -> R.string.bridge_usb_wait
        else -> R.string.bridge_registering
    }

    LaunchedEffect(logs.size, lite) {
        if (logs.isNotEmpty()) { if (lite) listState.scrollToItem(logs.size - 1) else listState.animateScrollToItem(logs.size - 1) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tab_logs)) },
                actions = {
                    IconButton(onClick = viewModel::exportLogs, modifier = Modifier.dpadFocus()) {
                        Icon(Icons.Outlined.Share, stringResource(R.string.btn_export))
                    }
                    IconButton(onClick = viewModel::clearLogs, modifier = Modifier.dpadFocus()) {
                        Icon(Icons.Outlined.Delete, stringResource(R.string.btn_clear))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(statusLabel), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                Text("${network.first} · ${network.second} · ${stringResource(R.string.bridge_connections, connections)}", style = MaterialTheme.typography.bodyMedium)
                Text("Android ${Build.VERSION.RELEASE} · SDK ${Build.VERSION.SDK_INT} · ${Build.SUPPORTED_ABIS.joinToString()}", style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.bridge_process_bits, if (device.process64Bit) 64 else 32) + " · " + stringResource(if (lite) R.string.bridge_lite_active else R.string.bridge_lite_inactive), style = MaterialTheme.typography.bodySmall)
                if (server == ServerState.RUNNING && !usbOnly) {
                    OutlinedButton(onClick = viewModel::refreshDiscovery, modifier = Modifier.dpadFocus()) { Text(stringResource(R.string.bridge_refresh)) }
                }
            }
            HorizontalDivider()
            SelectionContainer(Modifier.weight(1f)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(logs) {
                    Text(it, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                }
            }
            }
        }
    }
}
