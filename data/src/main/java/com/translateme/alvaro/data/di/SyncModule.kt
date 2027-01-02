package com.translateme.alvaro.data.di

import com.translateme.alvaro.data.sync.Downloader
import com.translateme.alvaro.data.sync.FirestoreRemoteStore
import com.translateme.alvaro.data.sync.RemoteAccountDownloader
import com.translateme.alvaro.data.sync.RemoteStore
import com.translateme.alvaro.data.sync.SyncConfig
import com.translateme.alvaro.data.sync.WorkManagerUploadScheduler
import com.translateme.alvaro.domain.account.AccountDownloader
import com.translateme.alvaro.domain.sync.ChangesReceiver
import com.translateme.alvaro.domain.sync.UploadScheduler
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object SyncModule {
    @Provides
    internal fun provideSyncConfig() = SyncConfig()

    @Provides
    internal fun provideUploadScheduler(scheduler: WorkManagerUploadScheduler): UploadScheduler = scheduler

    @Provides
    internal fun provideChangesReceiver(downloader: Downloader): ChangesReceiver = downloader

    @Provides
    internal fun provideAccountDownloader(downloader: RemoteAccountDownloader): AccountDownloader = downloader

    @Provides
    internal fun provideRemoteStore(store: FirestoreRemoteStore): RemoteStore = store
}
