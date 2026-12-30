package com.translateme.alvaro.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.CoroutineWorker
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = App::class)
class WorkManagerSetupTest {
    @get:Rule
    val firebase = FirebaseRule()

    private val app = ApplicationProvider.getApplicationContext<App>()

    @Test
    fun `WorkManager arranca con la configuracion de la app`() {
        assertNotNull(WorkManager.getInstance(app))
    }

    /** Si Hilt no conociera el trabajo, WorkManager no sabría crearlo y nunca se subiría nada. */
    @Test
    fun `Hilt crea el trabajo de subida`() {
        val factory = app.workManagerConfiguration.workerFactory

        val worker =
            TestListenableWorkerBuilder
                .from(app as Context, uploadWorkerClass())
                .setWorkerFactory(factory)
                .build()

        assertNotNull(worker)
    }

    /** Por su nombre: el código de `:app` no conoce el de `:data`. */
    private fun uploadWorkerClass() =
        Class.forName("com.translateme.alvaro.data.sync.UploadWorker").asSubclass(CoroutineWorker::class.java)
}
