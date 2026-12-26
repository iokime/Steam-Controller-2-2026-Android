package io.github.iokime.padorbit.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.iokime.padorbit.R
import io.github.iokime.padorbit.controller.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { PadOrbit() }
    }
}

private val palette = darkColorScheme(
    background = Color(0xff0c1118), surface = Color(0xff101720), surfaceContainer = Color(0xff161f2a),
    surfaceContainerLow = Color(0xff151e28), surfaceContainerHigh = Color(0xff202c38),
    surfaceVariant = Color(0xff24303c), onSurface = Color(0xfff0f4f9), onBackground = Color(0xfff0f4f9),
    onSurfaceVariant = Color(0xffb5c3d1), outlineVariant = Color(0xff2e3b48),
    primary = Color(0xffc2fa65), onPrimary = Color(0xff192407), primaryContainer = Color(0xff324920),
    secondary = Color(0xff85cbff), secondaryContainer = Color(0xff314420), onSecondaryContainer = Color(0xffd5ffa0),
    surfaceTint = Color.Transparent,
)

@Composable
internal fun PadOrbit() {
    MaterialTheme(colorScheme = palette) {
        var index by rememberSaveable { mutableIntStateOf(0) }
        val screens = rememberSaveableStateHolder()
        val tabs = listOf(
            R.string.tab_pad to Icons.Rounded.SportsEsports,
            R.string.tab_zone to Icons.Rounded.Adjust,
            R.string.tab_help to Icons.Rounded.GridView,
            R.string.tab_coffee to Icons.Rounded.Coffee,
        )
        BackHandler(enabled = index != 0) { index = 0 }
        Scaffold(
            topBar = {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp).heightIn(min = 54.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.orbit), null, Modifier.size(44.dp))
                    Text("PadOrbit", fontSize = 21.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp)
                    Spacer(Modifier.weight(1f))
                    Text(stringResource(R.string.controller_type), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            bottomBar = {
                NavigationBar(containerColor = palette.surface) {
                    tabs.forEachIndexed { i, (title, icon) ->
                        NavigationBarItem(index == i, onClick = { index = i },
                            icon = { Icon(icon, null) }, label = { Text(stringResource(title), maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(selectedTextColor = palette.primary,
                                selectedIconColor = palette.onPrimary, indicatorColor = palette.primary))
                    }
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding).imePadding(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.widthIn(max = 740.dp).fillMaxSize()) {
                    screens.SaveableStateProvider(index) {
                        when (index) {
                            0 -> ControllerScreen()
                            1 -> CalibrationScreen()
                            2 -> ShortcutScreen()
                            else -> SupportScreen()
                        }
                    }
                }
            }
        }
    }
}
