package io.github.jqssun.airplay.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.jqssun.airplay.R
import io.github.jqssun.airplay.update.ReleaseLookup
import io.github.jqssun.airplay.update.VersionPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun BridgeUpdatePanel() {
    val context = LocalContext.current
    val version = remember(context) { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "" }.getOrDefault("") }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    Text(stringResource(R.string.bridge_updates), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.bridge_current_version, version))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = {
            busy = true
            scope.launch {
                try {
                    val tag = ReleaseLookup.latest()
                    message = when {
                        tag == null -> context.getString(R.string.bridge_no_release)
                        VersionPolicy.newer(version, tag) == true -> context.getString(R.string.bridge_new_release, tag)
                        VersionPolicy.newer(version, tag) == false -> context.getString(R.string.bridge_latest)
                        else -> context.getString(R.string.bridge_update_error)
                    }
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { message = context.getString(R.string.bridge_update_error) }
                finally { busy = false }
            }
        }, enabled = !busy, modifier = Modifier.dpadFocus()) { Text(stringResource(if (busy) R.string.bridge_checking else R.string.bridge_check_updates)) }
        OutlinedButton(onClick = {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ReleaseLookup.PAGE))) }
                .onFailure { message = ReleaseLookup.PAGE }
        }, modifier = Modifier.dpadFocus()) { Text(stringResource(R.string.bridge_releases)) }
    }
    if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall)
    Text(stringResource(R.string.bridge_update_hint), style = MaterialTheme.typography.bodySmall)
}
