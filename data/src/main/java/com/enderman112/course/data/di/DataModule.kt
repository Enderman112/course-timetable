package com.enderman112.course.data.di

import android.content.Context
import androidx.room.Room
import com.enderman112.course.core.byo.ByoRecognizer
import com.enderman112.course.core.repository.CourseRepository
import com.enderman112.course.core.security.ApiKeyStore
import com.enderman112.course.core.settings.SettingsRepository
import com.enderman112.course.data.byo.OpenAiCompatibleByoRecognizer
import com.enderman112.course.data.db.AppDatabase
import com.enderman112.course.data.db.CourseDao
import com.enderman112.course.data.db.MIGRATION_1_2
import com.enderman112.course.data.repository.RoomCourseRepository
import com.enderman112.course.data.security.KeystoreApiKeyStore
import com.enderman112.course.data.settings.DataStoreSettingsRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {
    @Binds
    @Singleton
    abstract fun bindCourseRepository(impl: RoomCourseRepository): CourseRepository

    @Binds
    @Singleton
    abstract fun bindApiKeyStore(impl: KeystoreApiKeyStore): ApiKeyStore

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: DataStoreSettingsRepository): SettingsRepository
}

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "course.db")
            .addMigrations(MIGRATION_1_2)
            .build()

    @Provides
    fun provideCourseDao(database: AppDatabase): CourseDao = database.courseDao()

    @Provides
    @Singleton
    fun provideByoRecognizer(): ByoRecognizer = OpenAiCompatibleByoRecognizer()
}
