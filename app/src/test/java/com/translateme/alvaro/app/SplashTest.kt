package com.translateme.alvaro.app

import android.os.Looper
import android.view.View
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** La splash del sistema se quita con el primer fotograma: hasta conocer la sesión no se dibuja ninguno. */
@RunWith(RobolectricTestRunner::class)
@Config(application = App::class)
class SplashTest {
    @get:Rule
    val firebase = FirebaseRule()

    @Test
    fun `la splash se mantiene hasta que se conoce la sesion`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).create()
        val content = controller.get().findViewById<View>(android.R.id.content)
        assertTrue(content.viewTreeObserver.dispatchOnPreDraw())

        controller
            .start()
            .postCreate(null)
            .resume()
            .visible()
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse(content.viewTreeObserver.dispatchOnPreDraw())
    }
}
