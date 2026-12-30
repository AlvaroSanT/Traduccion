package com.translateme.alvaro.data.di

import android.content.Context
import androidx.work.WorkManager
import com.translateme.alvaro.data.sync.FirestoreRemoteStore
import com.translateme.alvaro.data.sync.RemoteStore
import com.translateme.alvaro.data.sync.SyncConfig
import com.translateme.alvaro.data.sync.WorkManagerUploadScheduler
import com.translateme.alvaro.domain.sync.UploadScheduler
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object SyncModule {
    @Provides
    internal fun provideSyncConfig() = SyncConfig()

    @Provides
    fun provideWorkManager(
        @ApplicationContext context: Context,
    ): WorkManager = WorkManager.getInstance(context)

    @Provides
    internal fun provideUploadScheduler(scheduler: WorkManagerUploadScheduler): UploadScheduler = scheduler

    @Provides
    internal fun provideRemoteStore(store: FirestoreRemoteStore): RemoteStore = store
}
