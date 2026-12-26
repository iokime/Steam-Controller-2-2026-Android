package io.github.iokime.padorbit

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.iokime.padorbit.ui.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "pl-rPL-w360dp-h720dp-xxhdpi")
class ScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun capture(label: String) {
        compose.waitForIdle()
        val bitmap = compose.runOnIdle {
            val root = compose.activity.window.decorView
            Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
        }
        check(bitmap.width > 0 && bitmap.height > bitmap.width)
        val dir = File("build/rendered").apply { mkdirs() }
        File(dir,"${compose.activity.resources.configuration.locales[0].language}-$label.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun tab(id: Int) = compose.onNodeWithText(compose.activity.getString(id)).performClick()

    @Test fun permissionsStayLimited() {
        val app = compose.activity
        @Suppress("DEPRECATION")
        val info = app.packageManager.getPackageInfo(app.packageName, android.content.pm.PackageManager.GET_PERMISSIONS)
        val platform = info.requestedPermissions.orEmpty().filter { it.startsWith("android.permission.") }.toSet()
        org.junit.Assert.assertEquals(setOf(
            "android.permission.BLUETOOTH_CONNECT",
            "android.permission.FOREGROUND_SERVICE",
            "android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE",
            "android.permission.INTERNET",
            "android.permission.POST_NOTIFICATIONS",
        ), platform)
    }

    @Test fun polishScreens() = navigateAllSections()

    @Test @Config(sdk = [35], qualifiers = "en-rUS-w360dp-h720dp-xxhdpi")
    fun englishScreens() = navigateAllSections()

    private fun navigateAllSections() {
        compose.onNodeWithText(compose.activity.getString(R.string.model_front)).assertIsDisplayed()
        capture("01-pad")
        tab(R.string.model_rear)
        capture("02-back")
        tab(R.string.tab_zone)
        compose.onNodeWithText(compose.activity.getString(R.string.cal_title)).assertIsDisplayed()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.cal_dead))
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(12f) }
        capture("03-zones")
        compose.onNodeWithText("12%").assertExists()
        tab(R.string.tab_help)
        compose.onNodeWithText(compose.activity.getString(R.string.sc_pair_right)).performScrollTo().performClick()
        compose.waitForIdle()
        capture("04-guide")
        compose.onNodeWithText(compose.activity.getString(R.string.guide_note)).assertExists()
        tab(R.string.tab_coffee)
        compose.onNodeWithText(compose.activity.getString(R.string.support_title)).assertIsDisplayed()
        capture("05-support")
        if (BuildConfig.COFFEE_HANDLE.isEmpty()) compose.onNodeWithText("Buy Me a Coffee").assertDoesNotExist()
        else compose.onAllNodesWithText("Buy Me a Coffee").assertCountEquals(2)
        compose.onAllNodesWithText(compose.activity.getString(R.string.privacy)).onFirst().assertExists()
    }

}
