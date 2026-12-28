package com.translateme.alvaro.data.local

import androidx.room3.Database
import androidx.room3.RoomDatabase

/** Una base de datos para todos los usuarios del dispositivo. */
@Database(
    entities = [
        UserEntity::class,
        StudyLanguageEntity::class,
        WordEntity::class,
        ReviewLogEntity::class,
        SyncStateEntity::class,
    ],
    version = 1,
)
internal abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao

    abstract fun studyLanguageDao(): StudyLanguageDao

    abstract fun wordDao(): WordDao

    abstract fun reviewLogDao(): ReviewLogDao

    abstract fun syncStateDao(): SyncStateDao
}
