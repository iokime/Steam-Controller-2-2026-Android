package io.github.iokime.padorbit.controller

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.iokime.padorbit.R
import kotlin.math.roundToInt

internal fun Context.savedCalibration(): Calibration {
    val preferences = padPrefs()
    var result = Calibration()
    for (group in AxisGroup.entries) {
        val key = "zone_" + group.name
        result = result.with(group, Zone(preferences.getInt(key + "_inner", 0).coerceIn(0,40),
            preferences.getInt(key + "_outer", 0).coerceIn(0,25), preferences.getInt(key + "_boost", 0).coerceIn(0,35)))
    }
    return result
}

private fun Context.save(calibration: Calibration) {
    ControllerService.calibration = calibration
    val editor = padPrefs().edit()
    for (group in AxisGroup.entries) {
        val key = "zone_" + group.name
        editor.putInt(key + "_inner", calibration[group].inner)
            .putInt(key + "_outer", calibration[group].outer)
            .putInt(key + "_boost", calibration[group].boost)
    }
    editor.apply()
}

@Composable
internal fun CalibrationScreen() {
    val context = LocalContext.current
    var config by remember { mutableStateOf(context.savedCalibration()) }
    var group by rememberSaveable { mutableStateOf(AxisGroup.LEFT) }
    val raw = ControllerService.state.collectAsStateWithLifecycle().value.input
    val zone = config[group]
    fun apply(next: Calibration) { config = next; context.save(next) }
    val label = when (group) {
        AxisGroup.LEFT -> R.string.cal_l
        AxisGroup.RIGHT -> R.string.cal_r
        AxisGroup.LT -> R.string.cal_lt
        AxisGroup.RT -> R.string.cal_rt
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.cal_title), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = { apply(Calibration()) }) { Text(stringResource(R.string.cal_all)) }
        }
        Hint(R.string.cal_hint)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AxisGroup.entries.forEachIndexed { index, item ->
                FilterChip(group == item, { group = item }, modifier = Modifier.weight(1f),
                    label = { Text(listOf("LS", "RS", "L2", "R2")[index]) })
            }
        }
        Panel(label) {
            ZoneGraph(raw, group, zone)
            ZoneSlider(R.string.cal_dead, R.string.cal_dead_hint, zone.inner, 40) {
                apply(config.with(group, zone.copy(inner = it)))
            }
            ZoneSlider(R.string.cal_boost, R.string.cal_boost_hint, zone.boost, 35) {
                apply(config.with(group, zone.copy(boost = it)))
            }
            ZoneSlider(R.string.cal_outer, R.string.cal_outer_hint, zone.outer, 25) {
                apply(config.with(group, zone.copy(outer = it)))
            }
            OutlinedButton(onClick = { apply(config.with(group, Zone())) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.cal_reset))
            }
        }
        if (raw == null) Hint(R.string.cal_test_hint)
        Hint(R.string.cal_note)
    }
}

@Composable
private fun ZoneSlider(title: Int, hint: Int, value: Int, max: Int, change: (Int) -> Unit) {
    val name = stringResource(title)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Text("$value%", color = lime, style = MaterialTheme.typography.titleMedium)
    }
    Hint(hint)
    Slider(value.toFloat(), { val n = it.roundToInt(); if (n != value) change(n) },
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = name },
        valueRange = 0f..max.toFloat())
}

@Composable
private fun ZoneGraph(raw: Ibex?, group: AxisGroup, zone: Zone) {
    val trigger = group == AxisGroup.LT || group == AxisGroup.RT
    var demo by remember(group) { mutableStateOf(if (trigger) Offset(.38f,0f) else Offset(.27f,-.21f)) }
    val sample = if (raw == null) demo else when (group) {
        AxisGroup.LEFT -> Offset(raw.lx/32767f, raw.ly/32767f)
        AxisGroup.RIGHT -> Offset(raw.rx/32767f, raw.ry/32767f)
        AxisGroup.LT -> Offset(raw.lt/255f,0f)
        AxisGroup.RT -> Offset(raw.rt/255f,0f)
    }
    val length = sample.getDistance()
    val amplitude = length.coerceAtMost(1f)
    val result = zone.output(amplitude.toDouble()).toFloat()
    val direction = if (length == 0f) Offset.Zero else sample / length
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val gesture = if (raw != null) Modifier else Modifier.pointerInput(group) {
            fun update(pos: Offset) {
                val v = (pos - Offset(size.width / 2f, size.height / 2f)) / (minOf(size.width, size.height) * .45f)
                demo = if (trigger) Offset(v.x.coerceIn(0f,1f),0f) else v / v.getDistance().coerceAtLeast(1f)
            }
            detectDragGestures(onDragStart = ::update) { change, _ -> change.consume(); update(change.position) }
        }
        Canvas(Modifier.weight(1.05f).heightIn(max = 220.dp).aspectRatio(1f).then(gesture)) {
            val r = size.minDimension * .45f
            val guide = Color(0xff455261)
            drawCircle(Color(0xff0a121b), r)
            drawCircle(guide, r, style = Stroke(1.4.dp.toPx()))
            drawCircle(guide, r * .5f, style = Stroke(1.dp.toPx()))
            drawLine(guide, center - Offset(r,0f),center + Offset(r,0f),1.dp.toPx())
            drawLine(guide, center - Offset(0f,r),center + Offset(0f,r),1.dp.toPx())
            if (zone.inner > 0) drawCircle(Color(0x99e97550),r*zone.inner/100)
            if (zone.outer > 0) drawCircle(lime.copy(alpha = .7f), r * (1f-zone.outer/100f), style = Stroke(2.dp.toPx()))
            drawLine(lime,center,center+direction*r*result,2.dp.toPx())
            drawCircle(lime,5.dp.toPx(),center+direction*r*result)
            drawCircle(sky,8.dp.toPx(),center+direction*r*amplitude,style = Stroke(2.dp.toPx()))
        }
        Column(Modifier.weight(1f)) {
            Text(stringResource(if (raw == null) R.string.cal_demo else R.string.cal_real),
                style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.cal_in) + "  ${(amplitude*100).roundToInt()}%", color = sky)
            Text(stringResource(R.string.cal_out) + "  ${(result*100).roundToInt()}%", color = lime)
        }
    }
}
