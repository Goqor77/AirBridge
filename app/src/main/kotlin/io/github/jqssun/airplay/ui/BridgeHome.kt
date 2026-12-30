package io.github.jqssun.airplay.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.jqssun.airplay.Prefs
import io.github.jqssun.airplay.performance.DevicePerformance
import io.github.jqssun.airplay.performance.PerformancePolicy
import io.github.jqssun.airplay.R
import io.github.jqssun.airplay.service.AirPlayService.ServerState
import io.github.jqssun.airplay.viewmodel.MainViewModel
import io.github.jqssun.airplay.viewmodel.LocalNetworkAccess
import kotlinx.coroutines.delay

@Composable
internal fun BridgeHome(vm: MainViewModel, onLocalNetwork: () -> Unit, onSettings: () -> Unit, onDiagnostics: () -> Unit, onDevices: () -> Unit) {
    val state by vm.serverState.collectAsState()
    val discovery by vm.discoveryStatus.collectAsState()
    val name by vm.pref(Prefs.SERVER_NAME).collectAsState()
    val resolution by vm.videoResolution.collectAsState()
    val pin by vm.pref(Prefs.REQUIRE_PIN).collectAsState()
    val network by vm.localNetwork.collectAsState()
    val fps by vm.pref(Prefs.MAX_FPS).collectAsState()
    val usbOnly by vm.pref(Prefs.USB_ONLY).collectAsState()
    val connections by vm.connectionCount.collectAsState()
    val motion by vm.pref(Prefs.UI_MOTION).collectAsState()
    val dimMin by vm.pref(Prefs.IDLE_DIM_MIN).collectAsState()
    val pinCode by vm.pinCode.collectAsState()
    val ready = state == ServerState.RUNNING && discovery in setOf("ready", "usb_ready")
    val running = state == ServerState.RUNNING
    val context = LocalContext.current
    val appVersion = remember(context) { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }.getOrDefault("") }
    var networkDetails by remember { mutableStateOf(networkInfo(context)) }
    val liteMode by vm.pref(Prefs.LITE_MODE).collectAsState()
    val device = remember(context) { DevicePerformance.read(context) }
    val lite = device.lite(liteMode)
    LaunchedEffect(lite) { while (true) { networkDetails = networkInfo(context); delay(PerformancePolicy.networkDisplayIntervalMs(lite)) } }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocusUntilLanded() }
    IdleDim(dimMin, ready && connections == 0 && pinCode == null)
    val status = when {
        network != LocalNetworkAccess.GRANTED -> R.string.local_network_label
        state == ServerState.ERROR -> R.string.error_starting_server
        !running -> R.string.server_stopped
        connections > 0 -> R.string.bridge_connected
        ready -> R.string.bridge_ready
        discovery == "offline" -> R.string.bridge_offline
        discovery == "retrying" -> R.string.bridge_retrying
        discovery == "usb_wait" -> R.string.bridge_usb_wait
        else -> R.string.bridge_registering
    }
    val accent = if (ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Cast, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
            Spacer(Modifier.width(12.dp))
            Column { Text("AirBridge", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold); Text("Hamato Yoshi · $appVersion", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Spacer(Modifier.weight(1f))
            Text(stringResource(status), color = accent, style = MaterialTheme.typography.labelLarge)
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Card(Modifier.weight(1.35f).fillMaxHeight(), shape = RoundedCornerShape(24.dp)) {
                Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    val ring = if (ready && motion && !lite && connections == 0) {
                        val transition = rememberInfiniteTransition(label = "airbridge")
                        val pulse by transition.animateFloat(0.3f, 1f, infiniteRepeatable(tween(1800), RepeatMode.Reverse), label = "pulse")
                        pulse
                    } else 0.3f
                    Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) {
                            for (i in 1..3) drawCircle(accent.copy(alpha = ring * (0.42f - i * 0.09f)), radius = size.minDimension * (0.22f + i * 0.085f), style = Stroke(2.dp.toPx()))
                        }
                        Icon(Icons.Default.Cast, null, tint = accent, modifier = Modifier.size(42.dp))
                    }
                    Text(name.ifBlank { "AirBridge" }, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(status), color = accent, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.bridge_instruction), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Card(Modifier.weight(1f).fillMaxHeight(), shape = RoundedCornerShape(24.dp)) {
                Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.bridge_connection), style = MaterialTheme.typography.titleLarge)
                    Text(networkDetails.first, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Text(networkDetails.second, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    HorizontalDivider()
                    Text(stringResource(R.string.bridge_quality), style = MaterialTheme.typography.labelMedium)
                    Text("${resolution.ifBlank { "Auto" }} · $fps FPS", style = MaterialTheme.typography.titleMedium)
                    if (lite) Text(stringResource(R.string.bridge_lite_active), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                    Text(stringResource(if (pin) R.string.bridge_pin_on else R.string.bridge_pin_off), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(R.string.bridge_same_network), style = MaterialTheme.typography.bodySmall)
                    if (running && !usbOnly) {
                        OutlinedButton(onClick = vm::refreshDiscovery, modifier = Modifier.dpadFocus()) {
                            Icon(Icons.Default.Refresh, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.bridge_refresh))
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { if (network != LocalNetworkAccess.GRANTED) onLocalNetwork() else if (running) vm.stopServer() else vm.startServer() }, modifier = Modifier.weight(1f).dpadFocus().focusRequester(focus)) {
                Icon(if (running) Icons.Default.Stop else Icons.Default.PlayArrow, null); Spacer(Modifier.width(8.dp)); Text(stringResource(if (network != LocalNetworkAccess.GRANTED) R.string.btn_allow else if (running) R.string.btn_stop else R.string.btn_start))
            }
            FilledTonalButton(onClick = onDevices, modifier = Modifier.weight(1f).dpadFocus()) { Icon(Icons.Default.Devices, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.bridge_devices), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            FilledTonalButton(onClick = onSettings, modifier = Modifier.weight(1f).dpadFocus()) { Icon(Icons.Default.Settings, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.tab_settings)) }
            FilledTonalButton(onClick = onDiagnostics, modifier = Modifier.weight(1f).dpadFocus()) { Icon(Icons.Default.Info, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.tab_logs)) }
        }
    }
}

internal fun networkInfo(context: Context): Pair<String, String> = runCatching {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val active = cm.activeNetwork
    val candidates = (listOfNotNull(active) + cm.allNetworks.toList()).distinct()
    val network = candidates.firstOrNull { candidate ->
        val capabilities = cm.getNetworkCapabilities(candidate)
        capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true ||
            capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
    } ?: active
    val cap = cm.getNetworkCapabilities(network)
    val type = when {
        cap?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> "Ethernet"
        cap?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi"
        cap?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true -> "VPN"
        else -> context.getString(R.string.bridge_network_unknown)
    }
    val ip = cm.getLinkProperties(network)?.linkAddresses?.map { it.address }?.firstOrNull { it is java.net.Inet4Address && !it.isLoopbackAddress }?.hostAddress ?: "—"
    type to ip
}.getOrDefault("—" to "—")

@Composable
internal fun BridgeSettings(vm: MainViewModel) {
    var advanced by remember { mutableStateOf(false) }
    if (advanced) {
        androidx.activity.compose.BackHandler { advanced = false }
        Column(Modifier.fillMaxSize()) {
            TextButton(onClick = { advanced = false }, modifier = Modifier.dpadFocus()) { Text(stringResource(R.string.cd_back)) }
            Box(Modifier.weight(1f)) { SettingsScreen(vm) }
        }
        return
    }
    val pin by vm.pref(Prefs.REQUIRE_PIN).collectAsState()
    val auto by vm.pref(Prefs.BOOT_AUTO_START).collectAsState()
    val background by vm.pref(Prefs.RUN_IN_BACKGROUND).collectAsState()
    val theme by vm.pref(Prefs.UI_THEME).collectAsState()
    val res by vm.pref(Prefs.RESOLUTION).collectAsState()
    val fps by vm.pref(Prefs.MAX_FPS).collectAsState()
    val lowLatency by vm.pref(Prefs.LOW_LATENCY).collectAsState()
    val h265 by vm.pref(Prefs.H265).collectAsState()
    val serverName by vm.pref(Prefs.SERVER_NAME).collectAsState()
    val liteMode by vm.pref(Prefs.LITE_MODE).collectAsState()
    val latencyMode by vm.pref(Prefs.LATENCY_MODE).collectAsState()
    val motion by vm.pref(Prefs.UI_MOTION).collectAsState()
    val dim by vm.pref(Prefs.IDLE_DIM_MIN).collectAsState()
    val seek by vm.pref(Prefs.REMOTE_SEEK_SECONDS).collectAsState()
    var confirmNoPin by remember { mutableStateOf(false) }
    if (confirmNoPin) AlertDialog(onDismissRequest = { confirmNoPin = false }, title = { Text(stringResource(R.string.bridge_disable_pin)) }, text = { Text(stringResource(R.string.bridge_disable_pin_warning)) }, confirmButton = { TextButton(onClick = { vm.set(Prefs.REQUIRE_PIN, false); confirmNoPin = false }, modifier = Modifier.dpadFocus()) { Text(stringResource(R.string.btn_ok)) } }, dismissButton = { TextButton(onClick = { confirmNoPin = false }, modifier = Modifier.dpadFocus()) { Text(stringResource(R.string.bridge_cancel)) } })
    val context = LocalContext.current
    val device = remember(context) { DevicePerformance.read(context) }
    var editingName by remember { mutableStateOf(false) }
    var draftName by remember { mutableStateOf("") }
    if (editingName) {
        AlertDialog(
            onDismissRequest = { editingName = false },
            title = { Text(stringResource(R.string.bridge_name)) },
            text = { OutlinedTextField(value = draftName, onValueChange = { draftName = it.take(48) }, singleLine = true, isError = draftName.trim().toByteArray(Charsets.UTF_8).size > 50, supportingText = { Text("${draftName.trim().toByteArray(Charsets.UTF_8).size}/50 UTF-8") }, label = { Text(stringResource(R.string.bridge_name)) }) },
            confirmButton = { TextButton(onClick = { vm.set(Prefs.SERVER_NAME, draftName.trim()); editingName = false }, enabled = draftName.isNotBlank() && draftName.trim().toByteArray(Charsets.UTF_8).size <= 50, modifier = Modifier.dpadFocus()) { Text(stringResource(R.string.btn_ok)) } },
            dismissButton = { TextButton(onClick = { editingName = false }, modifier = Modifier.dpadFocus()) { Text(stringResource(R.string.bridge_cancel)) } }
        )
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocusUntilLanded() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text(stringResource(R.string.tab_settings), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        OutlinedButton(onClick = { draftName = serverName; editingName = true }, modifier = Modifier.dpadFocus()) {
            Icon(Icons.Default.Edit, null); Spacer(Modifier.width(8.dp)); Text("${stringResource(R.string.bridge_name)}: $serverName", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(stringResource(R.string.bridge_quality), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val modes = listOf(Triple("1280x720", 30, R.string.bridge_performance), Triple("1920x1080", 60, R.string.bridge_balanced), Triple("3840x2160", 60, R.string.bridge_cinema), Triple(Prefs.AUTO, 60, R.string.chip_auto))
            modes.forEachIndexed { i, (size, rate, label) ->
                FilterChip(selected = res == size && fps == rate && lowLatency == (i == 0) && h265 == (if (i == 0) Prefs.OFF else Prefs.AUTO), onClick = {
                    vm.setQualityProfile(size, rate, i == 0)
                }, label = { Text(stringResource(label)) }, modifier = Modifier.dpadFocus().then(if (i == 0) Modifier.focusRequester(focus) else Modifier))
            }
        }
        Text(stringResource(R.string.bridge_profile_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.bridge_lite), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Prefs.AUTO to R.string.chip_auto, Prefs.ON to R.string.bridge_lite_on, Prefs.OFF to R.string.bridge_lite_off).forEach { (key, label) ->
                FilterChip(selected = liteMode == key, onClick = { vm.set(Prefs.LITE_MODE, key) }, label = { Text(stringResource(label)) }, modifier = Modifier.dpadFocus())
            }
        }
        Text(stringResource(if (device.lite(liteMode)) R.string.bridge_lite_active else R.string.bridge_lite_inactive), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.bridge_lite_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (device.lite(Prefs.AUTO) && (res != "1280x720" || fps != 30)) {
            OutlinedButton(onClick = { vm.setQualityProfile("1280x720", 30, true) }, modifier = Modifier.dpadFocus()) { Text(stringResource(R.string.bridge_lite_recommend)) }
        }
        Text(stringResource(R.string.bridge_latency), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("custom" to R.string.bridge_latency_custom, "fast" to R.string.bridge_latency_fast, "balanced" to R.string.bridge_latency_balanced, "stable" to R.string.bridge_latency_stable).forEach { (key, label) ->
                FilterChip(selected = latencyMode == key, onClick = { vm.set(Prefs.LATENCY_MODE, key) }, label = { Text(stringResource(label)) }, modifier = Modifier.dpadFocus())
            }
        }
        Text(stringResource(R.string.bridge_latency_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.bridge_theme), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("studio" to "Studio Dark", "light" to "Studio Light", "oled" to "OLED Black", "apple" to "Apple Style").forEach { (key, label) ->
                FilterChip(selected = theme == key, onClick = { vm.set(Prefs.UI_THEME, key) }, label = { Text(label) }, modifier = Modifier.dpadFocus())
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = pin, onClick = { if (pin) confirmNoPin = true else vm.set(Prefs.REQUIRE_PIN, true) }, label = { Text(stringResource(R.string.bridge_pin)) }, modifier = Modifier.dpadFocus())
            FilterChip(selected = auto, onClick = { vm.set(Prefs.BOOT_AUTO_START, !auto) }, label = { Text(stringResource(R.string.bridge_boot)) }, modifier = Modifier.dpadFocus())
            FilterChip(selected = background, onClick = { vm.set(Prefs.RUN_IN_BACKGROUND, !background) }, label = { Text(stringResource(R.string.bridge_background)) }, modifier = Modifier.dpadFocus())
        }
        Text(stringResource(R.string.bridge_motion), style = MaterialTheme.typography.titleMedium)
        FilterChip(selected = motion, onClick = { vm.set(Prefs.UI_MOTION, !motion) }, label = { Text(stringResource(R.string.bridge_motion)) }, modifier = Modifier.dpadFocus())
        Text(stringResource(R.string.bridge_dim), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0, 2, 5, 10).forEach { value -> FilterChip(selected = dim == value, onClick = { vm.set(Prefs.IDLE_DIM_MIN, value) }, label = { Text(if (value == 0) stringResource(R.string.bridge_off) else "$value min") }, modifier = Modifier.dpadFocus()) }
        }
        Text(stringResource(R.string.bridge_seek), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(5, 10, 15, 30).forEach { value -> FilterChip(selected = seek == value, onClick = { vm.set(Prefs.REMOTE_SEEK_SECONDS, value) }, label = { Text("$value s") }, modifier = Modifier.dpadFocus()) }
        }
        BridgeUpdatePanel()
        FilledTonalButton(onClick = { advanced = true }, modifier = Modifier.dpadFocus()) { Text(stringResource(R.string.bridge_advanced)) }
        Text("AirBridge 1.8.0 · Hamato Yoshi · GPLv3 · Based on jqssun/android-airplay-server & UxPlay", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
