package io.github.iokime.padorbit.controller

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.iokime.padorbit.BuildConfig
import io.github.iokime.padorbit.R
import io.github.iokime.padorbit.ui.common.Permissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val REPO = "https://github.com/iokime/Steam-Controller-2-2026-Android"

@Composable
internal fun SupportScreen() {
    val context = LocalContext.current
    var document by rememberSaveable { mutableStateOf<String?>(null) }
    fun browse(url: String) {
        if (!Permissions.open(context, Intent(Intent.ACTION_VIEW, Uri.parse(url))))
            Toast.makeText(context, R.string.no_handler, Toast.LENGTH_SHORT).show()
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(stringResource(R.string.support_title), Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineSmall)
        val creator = BuildConfig.COFFEE_HANDLE
        if (creator.isNotEmpty()) Panel(R.string.coffee_label) {
            Icon(Icons.Rounded.Coffee, null, Modifier.size(56.dp), tint = Color(0xffffd35d))
            Text(stringResource(R.string.coffee_body))
            Button(onClick = { browse("https://buymeacoffee.com/$creator") },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xffffd35d), contentColor = Color.Black)) {
                Text(stringResource(R.string.coffee_label))
            }
        }
        Panel(R.string.issues) {
            Hint(R.string.issue_warning)
            Button(onClick = { browse("$REPO/issues/new/choose") }) { Text("GitHub Issues  ↗") }
            TextButton(onClick = { browse(REPO) }) { Text(stringResource(R.string.view_code) + "  ↗") }
        }
        Panel(R.string.privacy) {
            Hint(R.string.share_hint)
            OutlinedButton(onClick = { document = "privacy" }) { Text(stringResource(R.string.privacy)) }
            TextButton(onClick = { document = "licenses" }) { Text(stringResource(R.string.notices)) }
        }
        Hint(R.string.about)
        Text("PadOrbit  " + BuildConfig.VERSION_NAME, style = MaterialTheme.typography.labelSmall)
    }
    document?.let { type ->
        val privacy = type == "privacy"
        val polish = context.resources.configuration.locales[0].language == "pl"
        var body by remember(type) { mutableStateOf("…") }
        LaunchedEffect(type, polish) {
            body = withContext(Dispatchers.IO) {
                val files = if (privacy) listOf(if (polish) "privacy-pl.txt" else "privacy-en.txt") else
                    context.assets.list("controller-notices").orEmpty().sortedBy { it != "components.txt" }
                        .map { "controller-notices/$it" }
                files.joinToString("\n\n") { name -> context.assets.open(name).bufferedReader().use { it.readText() } }
            }
        }
        AlertDialog(onDismissRequest = { document = null },
            title = { Text(stringResource(if (privacy) R.string.privacy else R.string.notices)) },
            text = { Text(body, Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { document = null }) { Text(stringResource(R.string.back_label)) } })
    }
}
