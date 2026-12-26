package io.github.iokime.padorbit.ui.common

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

internal object Permissions {
    fun appDetailsIntent(context: Context) =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

    fun open(context: Context, vararg intents: Intent): Boolean = intents.any {
        try {
            context.startActivity(it)
            true
        } catch (_: android.content.ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
