package io.github.iokime.padorbit.controller

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.iokime.padorbit.R

internal val lime = Color(0xffc2fa65)
internal val sky = Color(0xff72ceff)
private val ink = Color(0xff101719)
private val field = Brush.radialGradient(listOf(Color(0xff334354),Color(0xff121b25)))

@Composable
internal fun PadMonitor(input: Ibex?) {
    val pad = input ?: Ibex()
    var rear by rememberSaveable { mutableStateOf(false) }
    val keys = buildList {
        for (button in Xbox.entries) if (pad.pressed(button)) add(when (button) {
            Xbox.LB -> "L1"
            Xbox.RB -> "R1"
            Xbox.LS -> "L3"
            Xbox.RS -> "R3"
            Xbox.GUIDE -> "Steam"
            Xbox.LT -> "L2"
            Xbox.RT -> "R2"
            else -> button.label
        })
        for (p in Paddle.entries) if (pad.pressed(p.bit)) add(p.name)
        if (pad.pressed(Ibex.QUICK_ACCESS)) add("•••")
        if (pad.pressed(Ibex.CLICK_L)) add(stringResource(R.string.pad_left_click))
        if (pad.pressed(Ibex.CLICK_R)) add(stringResource(R.string.pad_right_click))
    }
    val status = when {
        input == null -> stringResource(R.string.pad_monitor_idle)
        keys.isEmpty() -> stringResource(R.string.pad_none_down)
        else -> keys.joinToString("  +  ")
    }
    Surface(Modifier.widthIn(max = 710.dp).fillMaxWidth(), shape = RoundedCornerShape(26.dp)) {
        Column(Modifier.background(field).padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(R.string.model_front, R.string.model_rear).forEachIndexed { index, label ->
                    FilterChip(rear == (index == 1), { rear = index == 1 },
                        label = { Text(stringResource(label)) }, shape = CircleShape)
                }
                Spacer(Modifier.weight(1f))
                if (input != null) {
                    Legend(lime, stringResource(R.string.model_pressed))
                    Legend(sky, stringResource(R.string.model_contact))
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Trigger(if (rear) "R2" else "L2", if (rear) pad.rt else pad.lt, Modifier.weight(1f))
                Trigger(if (rear) "L2" else "R2", if (rear) pad.lt else pad.rt, Modifier.weight(1f))
            }
            PadFigure(pad, status, Modifier.widthIn(max = 490.dp).padding(vertical = 6.dp), rear)
            if (rear) Text(stringResource(R.string.rear_note), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!rear) Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val buttons = listOf(Paddle.L4, Paddle.L5, Paddle.R5, Paddle.R4)
                buttons.forEach { p -> KeyCap(p.name, pad.pressed(p.bit)) }
            }
            Text(status, style = MaterialTheme.typography.labelLarge,
                color = if (keys.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else lime)
        }
    }
}

@Composable
private fun Trigger(name: String, raw: Int, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        LinearProgressIndicator(progress = { raw / 255f }, modifier = Modifier.weight(1f).height(5.dp),
            color = lime, trackColor = Color(0xff495768), drawStopIndicator = {})
        Text("${raw * 100 / 255}%", style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun Legend(color: Color, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(Modifier.size(7.dp).background(color, CircleShape))
        Text(title, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
internal fun KeyCap(text: String, active: Boolean, bright: Boolean = false) {
    val fill = when {
        active -> lime
        bright -> Color(0xffe6edf2)
        else -> Color(0xff2b3949)
    }
    Box(Modifier.background(if (active) Color(0xff729637) else Color(0xff080d12), RoundedCornerShape(9.dp))
        .padding(bottom = 3.dp).background(fill, RoundedCornerShape(9.dp))
        .defaultMinSize(minWidth = 38.dp, minHeight = 32.dp).padding(horizontal = 9.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center) {
        Text(text, color = if (active || bright) ink else Color(0xffd7e2ee), fontSize = 14.sp,
            fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** Front and rear use separate 1536 × 1024 coordinate maps. The back is seen from behind. */
@Composable
internal fun PadFigure(input: Ibex, description: String, modifier: Modifier = Modifier, rear: Boolean = false) {
    Box(modifier.fillMaxWidth().aspectRatio(1.5f)) {
        Image(painterResource(if (rear) R.drawable.pad_back else R.drawable.pad_front), description,
            Modifier.matchParentSize())
        Canvas(Modifier.matchParentSize()) {
            scale(size.width / 1536f, size.height / 1024f, pivot = Offset.Zero) {
                if (rear) drawBack(input) else drawFront(input)
            }
        }
        if (rear) BoxWithConstraints(Modifier.matchParentSize()) {
            for (p in Paddle.entries) {
                val left = p == Paddle.L4 || p == Paddle.L5
                val upper = p == Paddle.L4 || p == Paddle.R4
                val x = maxWidth * (if (upper) .106f else .14f) * (if (left) 1 else -1)
                val y = maxHeight * (if (upper) -.015f else .153f)
                Text(p.name, modifier = Modifier.align(Alignment.Center).offset(x, y)
                    .background(if (input.pressed(p.bit)) lime else ink, CircleShape)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                    color = if (input.pressed(p.bit)) ink else Color.White,
                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun DrawScope.ring(x: Float, y: Float, radius: Float, color: Color = lime) {
    val center = Offset(x,y)
    drawCircle(color.copy(alpha = 0.19f),radius + 18f,center)
    drawCircle(ink,radius,center, style = Stroke(24f))
    drawCircle(color,radius,center,style = Stroke(14f))
}

private fun DrawScope.dot(x: Float, y: Float, r: Float, color: Color) {
    drawCircle(ink,r+6f,Offset(x,y))
    drawCircle(color,r,Offset(x,y))
}

private fun DrawScope.drawFront(p: Ibex) {
    fun mark(key: Xbox, x: Int, y: Int, r: Int) {
        if (p.pressed(key)) ring(x.toFloat(), y.toFloat(), r.toFloat())
    }
    mark(Xbox.Y,1187,146,50)
    mark(Xbox.X,1115,220,50)
    mark(Xbox.A,1187,294,50)
    mark(Xbox.B,1260,220,50)
    mark(Xbox.UP,355,152,34)
    mark(Xbox.DOWN,355,285,34)
    mark(Xbox.LEFT,289,218,34)
    mark(Xbox.RIGHT,420,218,34)
    mark(Xbox.VIEW,535,123,51)
    mark(Xbox.MENU,1000,123,51)
    mark(Xbox.GUIDE,768,217,60)
    if (p.pressed(Ibex.QUICK_ACCESS)) ring(768f,550f,66f)
    drawCircle(Color.White,22f,Offset(768f,217f),style = Stroke(6f))
    drawCircle(Color.White,6f,Offset(768f,217f))
    for (dy in listOf(-9f,0f,9f)) drawLine(Color.White,Offset(983f,123f+dy),Offset(1017f,123f+dy),4f)
    for (d in listOf(0f,10f)) drawRect(Color.White,Offset(518f+d,109f+d),Size(23f,16f),style = Stroke(4f))
    for (side in 0..1) {
        val left = side == 0
        val bumper = if (left) Xbox.LB else Xbox.RB
        val x = if (left) 406f else 1130f
        if (p.pressed(bumper)) {
            drawRoundRect(ink, Offset(x-100,10f),Size(200f,64f),CornerRadius(31f))
            drawRoundRect(lime, Offset(x-92,18f),Size(184f,48f),CornerRadius(25f))
        }
        val cx = if (left) 574f else 960f
        val dx = if (left) p.lx else p.rx
        val dy = if (left) p.ly else p.ry
        val down = p.pressed(if (left) Xbox.LS else Xbox.RS)
        if (down || p.pressed(if (left) Ibex.STICK_TOUCH_L else Ibex.STICK_TOUCH_R))
            ring(cx,294f,87f, if (down) lime else sky)
        if (dx != 0 || dy != 0) dot(cx+dx*64f/32767,294f+dy*64f/32767,20f,sky)
        val track = Offset(if (left) 505f else 1030f,568f)
        val pressed = p.pressed(if (left) Ibex.CLICK_L else Ibex.CLICK_R)
        if (pressed || p.pressed(if (left) Ibex.TOUCH_L else Ibex.TOUCH_R)) {
            rotate(if (left) 9f else -9f, track) {
                drawRoundRect(if (pressed) lime else sky, track - Offset(148f,137f),Size(296f,274f),
                    CornerRadius(45f), style = Stroke(15f))
                val tx = if (left) p.scrollX else p.cursorX
                val ty = if (left) p.scrollY else p.cursorY
                dot(track.x+tx*115f/32768,track.y-ty*105f/32768,27f,if (pressed) lime else sky)
            }
        }
        if (p.pressed(if (left) Ibex.GRIP_L else Ibex.GRIP_R))
            drawLine(sky,Offset(if (left) 110f else 1426f,580f),Offset(if (left) 100f else 1436f,800f),22f,StrokeCap.Round)
    }
}

private fun DrawScope.drawBack(p: Ibex) {
    fun paddle(key: Paddle, x: Float, y: Float) {
        if (p.pressed(key.bit)) ring(x, y, 74f)
    }
    paddle(Paddle.R4,425f,497f)
    paddle(Paddle.R5,370f,669f)
    paddle(Paddle.L4,1110f,497f)
    paddle(Paddle.L5,1166f,669f)
    if (p.rt > 0 || p.pressed(Xbox.RT)) ring(370f,144f,87f)
    if (p.lt > 0 || p.pressed(Xbox.LT)) ring(1166f,144f,87f)
    if (p.pressed(Ibex.GRIP_R)) ring(209f,592f,72f,sky)
    if (p.pressed(Ibex.GRIP_L)) ring(1327f,592f,72f,sky)
}
