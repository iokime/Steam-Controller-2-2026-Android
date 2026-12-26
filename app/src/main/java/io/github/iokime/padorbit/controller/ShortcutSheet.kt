package io.github.iokime.padorbit.controller

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.iokime.padorbit.R
import kotlinx.coroutines.launch

// These are illustrative states only. Selecting a chord never sends an input event.
private data class Shortcut(
    @StringRes val action: Int,
    val keys: String,
    val picture: Ibex,
)

private fun keys(vararg bits: Int) = Ibex(bits = bits.fold(0) { mask, bit -> mask or (1 shl bit) })
private val steam = Xbox.GUIDE.bit
private val bluetoothRight = keys(steam, Xbox.B.bit, Xbox.RB.bit)
private val bluetoothLeft = keys(steam, Xbox.B.bit, Xbox.LB.bit)
private val backpack = keys(steam, Paddle.L4.bit, Paddle.L5.bit, Paddle.R4.bit, Paddle.R5.bit)

// Valve Steam Controller Boot Chords / Modes, 345E-F55E-E96C-E0CF.
private val hardware = listOf(
    Shortcut(R.string.sc_pair_right, "B + R1 + Steam", bluetoothRight),
    Shortcut(R.string.sc_pair_left, "B + L1 + Steam", bluetoothLeft),
    Shortcut(R.string.sc_switch_right, "B + R1 + Steam", bluetoothRight),
    Shortcut(R.string.sc_switch_left, "B + L1 + Steam", bluetoothLeft),
    Shortcut(R.string.sc_puck_right, "A + R1 + Steam", keys(steam, Xbox.A.bit, Xbox.RB.bit)),
    Shortcut(R.string.sc_puck_left, "A + L1 + Steam", keys(steam, Xbox.A.bit, Xbox.LB.bit)),
    Shortcut(R.string.sc_power, "Steam", keys(steam)),
    Shortcut(R.string.sc_off, "Steam", keys(steam)),
    Shortcut(R.string.sc_force, "Steam + •••", keys(steam, Ibex.QUICK_ACCESS)),
    Shortcut(R.string.sc_pack, "L4 + L5 + R4 + R5 + Steam", backpack),
    Shortcut(R.string.sc_unpack, "L4 + L5 + R4 + R5 + Steam", backpack),
    Shortcut(R.string.sc_usb, "Steam + USB-C", keys(steam)),
)

// Default controller_base/chord_triton.vdf on desktop Steam. User profiles can override these.
private val steamInput = listOf(
    Shortcut(R.string.sc_help, "•••", keys(Ibex.QUICK_ACCESS)),
    Shortcut(R.string.sc_keyboard, "Steam + X", keys(steam, Xbox.X.bit)),
    Shortcut(R.string.sc_switch, "Steam + Menu", keys(steam, Xbox.MENU.bit)),
    Shortcut(R.string.sc_quit, "Steam + B", keys(steam, Xbox.B.bit)),
    Shortcut(R.string.sc_power_fast, "Steam + Y", keys(steam, Xbox.Y.bit)),
    Shortcut(R.string.sc_screenshot, "Steam + R1", keys(steam, Xbox.RB.bit)),
    Shortcut(R.string.sc_magnify, "Steam + L1", keys(steam, Xbox.LB.bit)),
    Shortcut(R.string.sc_up, "Steam + L ↑", keys(steam, Ibex.STICK_TOUCH_L).copy(ly = -32767)),
    Shortcut(R.string.sc_down, "Steam + L ↓", keys(steam, Ibex.STICK_TOUCH_L).copy(ly = 32767)),
    Shortcut(R.string.sc_stick, "Steam + R ↔ ↕", keys(steam, Ibex.STICK_TOUCH_R).copy(rx = 25200, ry = -14100)),
    Shortcut(R.string.sc_pad, "Steam + Touchpad R", keys(steam, Ibex.TOUCH_R).copy(cursorX = 16200)),
    Shortcut(R.string.sc_pad_click, "Steam + Touchpad R ↓", keys(steam, Ibex.CLICK_R)),
    Shortcut(R.string.sc_left_mouse, "Steam + R2", keys(steam, Xbox.RT.bit)),
    Shortcut(R.string.sc_right_mouse, "Steam + L2", keys(steam, Xbox.LT.bit)),
    Shortcut(R.string.sc_enter, "Steam + D-pad →", keys(steam, Xbox.RIGHT.bit)),
    Shortcut(R.string.sc_esc, "Steam + D-pad ←", keys(steam, Xbox.LEFT.bit)),
    Shortcut(R.string.sc_tab, "Steam + D-pad ↓", keys(steam, Xbox.DOWN.bit)),
    Shortcut(R.string.sc_clip, "Steam + D-pad ↑", keys(steam, Xbox.UP.bit)),
    Shortcut(R.string.sc_record, "Steam + L4", keys(steam, Paddle.L4.bit)),
    Shortcut(R.string.sc_marker, "Steam + L5", keys(steam, Paddle.L5.bit)),
    Shortcut(R.string.sc_reader, "Steam + View", keys(steam, Xbox.VIEW.bit)),
)

private val ledGuide = listOf(
    Color(0xff529cff) to R.string.sc_led_blue,
    Color.White to R.string.sc_led_white,
    Color(0xff70de95) to R.string.sc_led_green,
    Color(0xffffb462) to R.string.sc_led_orange,
    Color(0xffff5555) to R.string.sc_led_red,
    Color(0xffac293c) to R.string.sc_led_low,
)

private val duration = mapOf(
    R.string.sc_pair_right to "5", R.string.sc_pair_left to "5", R.string.sc_switch_left to "2",
    R.string.sc_switch_right to "2", R.string.sc_puck_right to "2", R.string.sc_puck_left to "2",
    R.string.sc_off to "5", R.string.sc_force to "10", R.string.sc_pack to "5", R.string.sc_unpack to "5",
    R.string.sc_quit to "2.4",
)

@Composable
internal fun ShortcutScreen() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        Text(stringResource(R.string.guide_title), style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
        TabRow(tab, containerColor = Color.Transparent) {
            listOf(R.string.sc_pad_title, R.string.sc_input_title, R.string.sc_led_title).forEachIndexed { index, title ->
                Tab(tab == index, onClick = { tab = index; query = "" }, text = { Text(stringResource(title)) })
            }
        }
        if (tab == 2) {
            LedGuide()
            return@Column
        }
        key(tab) {
            val items = if (tab == 0) hardware else steamInput
            val list = rememberLazyListState()
            val scope = rememberCoroutineScope()
            var expanded by rememberSaveable { mutableIntStateOf(-1) }
            val visible = items.filter {
                it.keys.contains(query.trim(), true) || stringResource(it.action).contains(query.trim(), true)
            }
            LaunchedEffect(query) { list.scrollToItem(0) }
            LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    OutlinedTextField(query, { query = it; expanded = -1 }, modifier = Modifier.fillMaxWidth(),
                        singleLine = true, shape = RoundedCornerShape(18.dp),
                        placeholder = { Text(stringResource(R.string.guide_search)) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, stringResource(R.string.back_label))
                        } })
                }
                item { Hint(if (tab == 0) R.string.sc_pad_intro else R.string.sc_input_intro) }
                if (visible.isEmpty()) item { Hint(R.string.guide_empty) }
                itemsIndexed(visible, key = { _, chord -> chord.action }) { index, chord ->
                    val selected = expanded == chord.action
                    val text = stringResource(chord.action)
                    Surface(shape = RoundedCornerShape(20.dp), color = if (selected) Color(0xff22313a) else Color(0xff161f2a)) {
                        Column(Modifier.fillMaxWidth().clickable {
                            expanded = if (selected) -1 else chord.action
                            if (!selected) scope.launch { list.animateScrollToItem(index + 2) }
                        }.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val time = duration[chord.action]
                                if (time != null) {
                                    Icon(Icons.Rounded.Timer, null, tint = lime, modifier = Modifier.size(18.dp))
                                    Text(stringResource(R.string.guide_s, time), Modifier.padding(horizontal = 6.dp),
                                        color = lime, style = MaterialTheme.typography.titleSmall)
                                }
                                if (tab == 0) {
                                    val on = chord.action in listOf(R.string.sc_off,R.string.sc_pack,R.string.sc_force,R.string.sc_usb)
                                    Text(stringResource(if (on) R.string.guide_on else R.string.guide_off),
                                        Modifier.weight(1f), color = sky, style = MaterialTheme.typography.labelMedium)
                                } else Text("Steam Input", Modifier.weight(1f), color = sky, style = MaterialTheme.typography.labelMedium)
                                Icon(if (selected) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    stringResource(if (selected) R.string.sc_collapse else R.string.sc_expand))
                            }
                            ChordCaps(chord.keys)
                            Text(text, style = MaterialTheme.typography.bodyLarge)
                            if (selected) {
                                val rear = Paddle.entries.any { chord.picture.pressed(it.bit) } ||
                                    chord.picture.pressed(Xbox.RT) || chord.picture.pressed(Xbox.LT)
                                Column(Modifier.fillMaxWidth().background(Color(0xff0f1720), RoundedCornerShape(15.dp))
                                    .padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Hint(R.string.model_front)
                                    PadFigure(chord.picture, chord.keys, Modifier.widthIn(max = 410.dp))
                                    if (rear) {
                                        HorizontalDivider(Modifier.padding(vertical = 10.dp))
                                        Hint(R.string.rear_note)
                                        PadFigure(chord.picture, chord.keys, Modifier.widthIn(max = 410.dp), rear = true)
                                    }
                                    Text(stringResource(R.string.guide_note), color = sky,
                                        style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChordCaps(chord: String) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        chord.split(" + ").forEachIndexed { i, key ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (i > 0) Text("+", color = Color(0xff9caab6))
                KeyCap(key, key == "Steam" || chord == "•••", bright = true)
            }
        }
    }
}

@Composable
private fun LedGuide() {
    LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        itemsIndexed(ledGuide) { _, (color, message) ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(24.dp).background(Color(0xff172332), CircleShape), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(14.dp).background(color, CircleShape))
                }
                Text(stringResource(message), style = MaterialTheme.typography.bodyLarge)
            }
        }
        item { Text(stringResource(R.string.sc_led_charge), style = MaterialTheme.typography.bodyMedium) }
    }
}
