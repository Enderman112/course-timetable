package com.enderman112.course.di

import android.content.Context
import androidx.room.Room
import com.enderman112.course.data.ApiKeyStore
import com.enderman112.course.data.AppDatabase
import com.enderman112.course.data.CourseDao
import com.enderman112.course.data.CourseRepository
import com.enderman112.course.data.KeystoreApiKeyStore
import com.enderman112.course.data.RoomCourseRepository
import com.enderman112.course.importing.OpenAiCompatibleByoRecognizer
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
}

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "course.db").build()

    @Provides
    fun provideCourseDao(database: AppDatabase): CourseDao = database.courseDao()

    @Provides
    @Singleton
    fun provideByoRecognizer(): OpenAiCompatibleByoRecognizer = OpenAiCompatibleByoRecognizer()
}
