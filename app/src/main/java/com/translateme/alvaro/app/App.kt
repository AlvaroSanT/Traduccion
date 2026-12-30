package com.translateme.alvaro.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.Configuration
import com.translateme.alvaro.domain.sync.ReceiveRemoteChanges
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import javax.inject.Provider

@HiltAndroidApp
class App :
    Application(),
    Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    /** Se pide al pasar a primer plano: crearlo abre la base de datos y Firebase. */
    @Inject lateinit var receiveRemoteChanges: Provider<ReceiveRemoteChanges>

    override fun onCreate() {
        super.onCreate()
        // El de toda la app, y no el de la pantalla: al girar el dispositivo no se vuelve a escuchar.
        ProcessLifecycleOwner.get().launchInForeground { receiveRemoteChanges.get()() }
    }

    /** WorkManager la pide la primera vez que se usa. */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()
}
