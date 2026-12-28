package com.translateme.alvaro.app

import android.os.Bundle
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import com.translateme.alvaro.ui.navigation.VocabularyKey
import com.translateme.alvaro.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.time.Duration

private const val PHONE = "en-w411dp-h891dp-mdpi"
private const val PHONE_LANDSCAPE = "en-w891dp-h411dp-land-mdpi"
private const val TABLET = "en-w1280dp-h800dp-land-mdpi"

/** Lo que pasa al girar: la `Activity` se recrea. Va aparte porque la regla de Compose no puede recrear la suya. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class WordFormRecreationTest {
    @Test
    fun `el texto se conserva cuando el sistema recrea la pantalla con otro tamano`() {
        val controller = Robolectric.buildActivity(FormActivity::class.java).setup()
        settle()
        controller.get().field.setTextAndPlaceCursorAtEnd("Umweg")
        settle()
        assertTrue("Sheet", isSheetShowing())

        listOf(TABLET to false, PHONE_LANDSCAPE to true, PHONE to true, TABLET to false).forEach { (qualifiers, isSheet) ->
            RuntimeEnvironment.setQualifiers(qualifiers)
            controller.recreate()
            settle()

            assertEquals(
                qualifiers,
                "Umweg",
                controller
                    .get()
                    .field.text
                    .toString(),
            )
            assertEquals(qualifiers, isSheet, isSheetShowing())
        }
    }

    private fun isSheetShowing() = ShadowDialog.getLatestDialog()?.isShowing == true

    private fun settle() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
}

class FormActivity : ComponentActivity() {
    lateinit var field: TextFieldState

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AppTheme {
                val backStacks = rememberMainBackStacks()
                LaunchedEffect(Unit) { if (backStacks.visibleKey == VocabularyKey) backStacks.open(WordFormKey()) }
                MainNavigation(UserMessages(), backStacks, entryProvider = { key, _ -> entry(key) })
            }
        }
    }

    private fun entry(key: NavKey): NavEntry<NavKey> =
        if (key is WordFormKey) {
            NavEntry(key, metadata = TwoPaneSceneStrategy.detail() + BottomSheetSceneStrategy.bottomSheet()) {
                field = rememberTextFieldState()
                BasicTextField(field, Modifier.fillMaxWidth().height(700.dp))
            }
        } else {
            NavEntry(key, metadata = TwoPaneSceneStrategy.list()) { Text("$key") }
        }
}
