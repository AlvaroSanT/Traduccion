package com.translateme.alvaro.data.local

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import org.robolectric.RuntimeEnvironment

/** Base de datos en memoria con el mismo driver que la app. */
internal fun inMemoryDatabase(): AppDatabase =
    Room
        .inMemoryDatabaseBuilder<AppDatabase>(RuntimeEnvironment.getApplication() as Context)
        .setDriver(BundledSQLiteDriver())
        .build()
