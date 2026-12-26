@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.iokime.padorbit.controller

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.iokime.padorbit.R
import io.github.iokime.padorbit.ui.MainActivity
import io.github.iokime.padorbit.ui.common.Permissions
import kotlinx.coroutines.*
import kotlin.coroutines.resume
import kotlin.math.roundToInt

private data class Device(val name: String, val address: String) {
    val valve get() = listOf("Steam", "Valve", "Ibex").any { name.contains(it, ignoreCase = true) }
}

@SuppressLint("MissingPermission")
private fun devices(context: Context) = runCatching {
    context.getSystemService(BluetoothManager::class.java)?.adapter?.bondedDevices.orEmpty()
        .map { Device(it.name.orEmpty(), it.address) }.sortedByDescending { it.valve }
}.getOrDefault(emptyList())

@Composable
internal fun ControllerScreen() {
    val context = LocalContext.current
    val prefs = remember { context.padPrefs() }
    val state by ControllerService.state.collectAsStateWithLifecycle()
    var allowed by remember { mutableStateOf(false) }
    var list by remember { mutableStateOf(emptyList<Device>()) }
    var all by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf(prefs.getString("address", null)) }
    var port by rememberSaveable { mutableStateOf("") }
    var manualPort by rememberSaveable { mutableStateOf(false) }
    var paired by remember { mutableStateOf(prefs.getBoolean("paired", false)) }
    var autoAddress by remember { mutableStateOf(AutoXbox.target(context).address) }
    var error by remember { mutableStateOf(false) }
    var pairing by remember { mutableStateOf(false) }
    var restricted by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()

    fun refresh() {
        allowed = context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        restricted = context.debuggingRestricted()
        list = if (allowed) devices(context) else emptyList()
        if (list.none { it.address == selected }) selected = list.firstOrNull { it.valve }?.address
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        refresh()
        if (!pairing && !manualPort) AutoXbox.resumeConnected(context)
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh() }
    val canStart = !state.running && !pairing && allowed && list.any { it.address == selected }
    fun start(connection: Int) {
        error = false
        prefs.edit().putString("address", selected).apply()
        try {
            context.startForegroundService(Intent(context, ControllerService::class.java).apply {
                putExtra(ControllerService.ADDRESS, selected)
                putExtra(ControllerService.PORT, connection)
            })
        } catch (_: Exception) {
            error = true
        }
    }

    LaunchedEffect(state.running) {
        if (state.running) {
            error = false
            scroll.scrollTo(0)
        }
    }
    val automatic: @Composable () -> Unit = {
        if (autoAddress != null || (paired && !restricted && allowed && selected != null)) {
            val address = autoAddress ?: selected
            val name = list.firstOrNull { it.address == address }?.name.orEmpty()
            AutoPanel(name + "  ·  " + address.orEmpty().takeLast(5), autoAddress != null, !pairing) { on ->
                error = runCatching {
                    val target = if (on) checkNotNull(selected) else null
                    AutoXbox.configure(context, target)
                    autoAddress = target
                    if (!on && ControllerService.autoAddress != null) {
                        context.stopService(Intent(context, ControllerService::class.java))
                    }
                }.isFailure
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        if (state.running || error || state.message != R.string.pad_idle || autoAddress != null) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically) {
                val status = when {
                    error -> R.string.pad_start_error
                    autoAddress != null && !restricted && allowed && state.message == R.string.pad_idle ->
                        R.string.pad_auto_wait
                    else -> state.message
                }
                Text(stringResource(status), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                    color = when {
                        state.running -> MaterialTheme.colorScheme.primary
                        status == R.string.pad_idle || status == R.string.pad_auto_wait -> MaterialTheme.colorScheme.onSurfaceVariant
                        else -> MaterialTheme.colorScheme.error
                    })
                if (state.running) {
                    FilledTonalButton(onClick = {
                        AutoXbox.pause(context)
                        context.stopService(Intent(context, ControllerService::class.java))
                    }) {
                        Text(stringResource(R.string.pad_stop))
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll)
            .padding(start = 16.dp, end = 16.dp, bottom = 22.dp, top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            PadMonitor(state.input)
            if (!state.running) automatic()
            if (state.running) {
                if (state.input != null) {
                    Panel(if (state.deviceId != null) R.string.pad_system else R.string.pad_test_title) {
                        Preview(state, restricted)
                    }
                }
                automatic()
            } else {
                Panel(R.string.pad_ble) {
                    Hint(if (allowed) R.string.pad_ble_hint else R.string.ble_consent)
                    if (!allowed) {
                        Button(modifier = Modifier.fillMaxWidth(), onClick = {
                            request.launch(buildList {
                                add(Manifest.permission.BLUETOOTH_CONNECT)
                                if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                            }.toTypedArray())
                        }) { Text(stringResource(R.string.pad_permission)) }
                        TextButton(onClick = { Permissions.open(context, Permissions.appDetailsIntent(context)) }) {
                            Text(stringResource(R.string.settings_title))
                        }
                    } else {
                        val shown = list.filter { all || it.valve || it.address == selected }
                        if (shown.isEmpty()) Hint(R.string.pad_empty)
                        shown.forEach { device ->
                            FilterChip(selected == device.address, { selected = device.address },
                                label = { Text(device.name + "  ·  " + device.address.takeLast(5)) })
                        }
                        if (!all && list.size > shown.size) {
                            TextButton(onClick = { all = true }) { Text(stringResource(R.string.pad_show_all)) }
                        }
                    }
                    Row {
                        TextButton(onClick = { Permissions.open(context, Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }) {
                            Text(stringResource(R.string.pad_settings))
                        }
                        if (allowed) TextButton(onClick = { refresh() }) { Text(stringResource(R.string.pad_refresh)) }
                    }
                    OutlinedButton(onClick = { start(0) }, enabled = canStart) { Text(stringResource(R.string.pad_test)) }
                }
            }
            if (restricted && !state.running) {
                Panel(R.string.pad_xbox) { Hint(R.string.pad_restricted) }
            } else if (!state.running) {
                PairingPanel(pairing, { pairing = it }) {
                    paired = true
                }
                Panel(R.string.pad_xbox) {
                    TextButton(onClick = { manualPort = !manualPort }, enabled = !pairing) {
                        Text(stringResource(if (manualPort) R.string.pad_use_auto else R.string.pad_use_manual))
                    }
                    if (manualPort) {
                        Hint(R.string.pad_port_hint)
                        NumberField(port, R.string.pad_port, !pairing) { port = it }
                    } else {
                        Hint(R.string.pad_discover_hint)
                    }
                    Button(onClick = {
                        if (manualPort) port.asPort()?.let { start(it) } else start(ControllerService.DISCOVER)
                    }, modifier = Modifier.fillMaxWidth(), enabled = canStart && (!manualPort || port.asPort() != null)) {
                        Text(stringResource(R.string.pad_start))
                    }
                    Hint(R.string.pad_game_hint)
                }
            }
            if (!restricted) TrackpadPanel(state.deviceId != null, state.mouse)
            BindingsPanel()
        }
    }
}

@Composable
private fun TrackpadPanel(xbox: Boolean, status: MouseStatus) {
    val context = LocalContext.current
    var options by remember { mutableStateOf(context.trackpadOptions()) }
    fun change(updated: TrackpadOptions) {
        if (options == updated) return
        options = updated
        ControllerService.trackpads.value = updated
        context.padPrefs().edit().putBoolean("mouse", updated.enabled).putInt("mouse_speed", updated.speed).apply()
    }
    Panel(R.string.pad_touch) {
        Row(Modifier.fillMaxWidth().toggleable(options.enabled, role = Role.Switch,
            onValueChange = { change(options.copy(enabled = it)) }), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.pad_mouse_switch), Modifier.weight(1f))
            Switch(checked = options.enabled, onCheckedChange = null)
        }
        if (!options.enabled) {
            Hint(R.string.pad_mouse_native)
        } else {
            val label = when {
                !xbox -> R.string.pad_mouse_xbox
                status == MouseStatus.READY -> R.string.pad_mouse_ready
                status == MouseStatus.FAILED -> R.string.pad_mouse_failed
                else -> R.string.pad_mouse_starting
            }
            Text(stringResource(label), style = MaterialTheme.typography.labelLarge,
                color = if (label == R.string.pad_mouse_failed) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary)
            Hint(R.string.pad_touch_hint)
            val speed = stringResource(R.string.pad_mouse_speed)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(speed, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Text("${options.speed}%", style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary)
            }
            Slider(value = options.speed.toFloat(),
                onValueChange = { change(options.copy(speed = it.roundToInt())) },
                valueRange = TrackpadOptions.MIN_SPEED.toFloat()..TrackpadOptions.MAX_SPEED.toFloat(),
                steps = 8, modifier = Modifier.fillMaxWidth().semantics { contentDescription = speed })
            Hint(R.string.pad_mouse_double)
        }
    }
}

@Composable
private fun AutoPanel(device: String, on: Boolean, enabled: Boolean, change: (Boolean) -> Unit) {
    ElevatedCard(Modifier.widthIn(max = 710.dp).fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(stringResource(R.string.pad_auto), style = MaterialTheme.typography.titleMedium)
                    Text(device, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                }
                Switch(checked = on, onCheckedChange = change, enabled = enabled)
            }
            Hint(if (on) R.string.pad_auto_on else R.string.pad_auto_off)
        }
    }
}

@Composable
internal fun Panel(title: Int, body: @Composable ColumnScope.() -> Unit) {
    ElevatedCard(Modifier.widthIn(max = 710.dp).fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            body()
        }
    }
}

@Composable
internal fun Hint(id: Int) {
    Text(stringResource(id), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun NumberField(value: String, label: Int, enabled: Boolean, secret: Boolean = false, change: (String) -> Unit) {
    OutlinedTextField(value, { change(it.filter { c -> c in '0'..'9' }.take(if (secret) 6 else 5)) },
        modifier = Modifier.fillMaxWidth(), enabled = enabled, label = { Text(stringResource(label)) },
        singleLine = true, visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.NumberPassword else KeyboardType.Number))
}

@Composable
private fun PairingPanel(busy: Boolean, onBusy: (Boolean) -> Unit, onPaired: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.padPrefs() }
    var expanded by remember { mutableStateOf(!prefs.getBoolean("paired", false)) }
    var port by rememberSaveable { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    Panel(R.string.pad_adb) {
        Hint(R.string.pad_warning)
        TextButton(onClick = {
            Permissions.open(context, Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS), Intent(Settings.ACTION_SETTINGS))
        }) { Text(stringResource(R.string.pad_developer)) }
        if (!expanded) {
            Hint(R.string.pad_paired)
            OutlinedButton(onClick = { expanded = true }) { Text(stringResource(R.string.pad_again)) }
        } else {
            Hint(R.string.pad_pair_hint)
            NumberField(code, R.string.pad_code, !busy, true) { code = it }
            NumberField(port, R.string.pad_pair_port, !busy) { port = it }
            if (failed) Text(stringResource(R.string.pad_pair_error), color = MaterialTheme.colorScheme.error)
            Button(enabled = !busy && (port.isBlank() || port.asPort() != null) && code.length == 6, onClick = {
                val number = port.asPort()
                val digits = code
                code = ""
                port = ""
                onBusy(true)
                failed = false
                scope.launch {
                    try {
                        val paired = pair(context.applicationContext, number, digits)
                        failed = !paired
                        if (paired) {
                            expanded = false
                            prefs.edit().putBoolean("paired", true).apply()
                            onPaired()
                        }
                    } finally {
                        onBusy(false)
                    }
                }
            }) { Text(stringResource(if (busy) R.string.pad_busy else R.string.pad_pair)) }
        }
    }
}

// A mistyped pairing port may accept a socket without ever replying to TLS.
private suspend fun pair(context: Context, manual: Int?, code: String): Boolean = withTimeoutOrNull(15000L) {
    val port = AdbEndpoint.PAIR.port(manual, null, AdbDiscovery(context)::find) ?: return@withTimeoutOrNull false
    suspendCancellableCoroutine { continuation ->
        val worker = kotlin.concurrent.thread(isDaemon = true, name = "PadOrbit pairing") {
            val result = runCatching { LocalAdb(context).use { it.pairHere(port, code) } }.getOrDefault(false)
            continuation.resume(result)
        }
        continuation.invokeOnCancellation { worker.interrupt() }
    }
} ?: false

@Composable
private fun BindingsPanel() {
    val context = LocalContext.current
    var map by remember { mutableStateOf(context.bindings()) }
    val none = stringResource(R.string.pad_none)
    Panel(R.string.pad_bindings) {
        Hint(R.string.pad_bindings_hint)
        Paddle.entries.forEach { p ->
            var show by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(p.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Box {
                    OutlinedButton(onClick = { show = true }, modifier = Modifier.widthIn(min = 128.dp)) {
                        Text(map[p]?.label ?: none)
                    }
                    DropdownMenu(show, { show = false }) {
                        (listOf(null) + Xbox.entries).forEach { target ->
                            DropdownMenuItem(text = { Text(target?.label ?: none) }, onClick = {
                                context.padPrefs().edit().putString(p.name, target?.name).apply()
                                map = context.bindings()
                                ControllerService.mapping = map
                                show = false
                            })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Preview(state: PadState, restricted: Boolean) {
    val input = state.input ?: return
    val mapped = input.mapped(ControllerService.mapping)
    val context = LocalContext.current
    if (state.deviceId == null) {
        Hint(R.string.pad_test_local)
        if (restricted) Hint(R.string.pad_restricted)
    }
    state.deviceId?.let { id ->
        val activity = context as? MainActivity ?: return@let
        val preview = remember(id) { AndroidPadPreview(id) }
        DisposableEffect(activity, preview) {
            val stopListening = preview.listen(activity.window)
            onDispose { stopListening() }
        }
        Text(stringResource(R.string.pad_received, preview.lastKey, preview.motions))
        Hint(R.string.pad_received_hint)
        var browserFailed by remember { mutableStateOf(false) }
        OutlinedButton(onClick = {
            browserFailed = !Permissions.open(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://hardwaretester.com/gamepad")))
        }) {
            Text(stringResource(R.string.pad_browser))
        }
        if (browserFailed) Hint(R.string.pad_no_browser)
    }
    HorizontalDivider()
    val output = Xbox.entries.filter { mapped and (1 shl it.bit) != 0 }.map { it.label }
    Text(stringResource(R.string.pad_output, output.joinToString("  ").ifEmpty { "—" }))
    Text("LS  ${input.lx}, ${input.ly}      RS  ${input.rx}, ${input.ry}")
    Text("LT  ${input.lt} / 255      RT  ${input.rt} / 255")
    Text(stringResource(R.string.pad_reports, state.reports), style = MaterialTheme.typography.labelSmall)
}
