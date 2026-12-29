package com.translateme.alvaro.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.translateme.alvaro.data.local.AppDatabase
import com.translateme.alvaro.data.local.ReviewLogDao
import com.translateme.alvaro.data.local.StudyLanguageDao
import com.translateme.alvaro.data.local.UserDao
import com.translateme.alvaro.data.local.WordDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    internal fun provideDatabase(
        @ApplicationContext context: Context,
    ): AppDatabase =
        Room
            .databaseBuilder<AppDatabase>(context, "translateme.db")
            .setDriver(BundledSQLiteDriver())
            .build()

    @Provides
    @Singleton
    internal fun provideUserDao(database: AppDatabase): UserDao = database.userDao()

    @Provides
    @Singleton
    internal fun provideStudyLanguageDao(database: AppDatabase): StudyLanguageDao = database.studyLanguageDao()

    @Provides
    @Singleton
    internal fun provideWordDao(database: AppDatabase): WordDao = database.wordDao()

    @Provides
    @Singleton
    internal fun provideReviewLogDao(database: AppDatabase): ReviewLogDao = database.reviewLogDao()

    @Provides
    @Singleton
    fun providePreferences(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            // Si el fichero se estropea, se vuelve a elegir idioma en vez de no poder abrir la app.
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        ) { context.preferencesDataStoreFile("preferences") }
}
