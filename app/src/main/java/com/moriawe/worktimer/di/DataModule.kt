package com.moriawe.worktimer.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import androidx.work.WorkManager
import com.moriawe.worktimer.data.RoomAssignmentRepository
import com.moriawe.worktimer.data.RoomTransactionRunner
import com.moriawe.worktimer.data.RoomWorkBlockRepository
import com.moriawe.worktimer.data.SelectedAssignmentPrefs
import com.moriawe.worktimer.data.local.AssignmentDao
import com.moriawe.worktimer.data.local.WorkBlockDao
import com.moriawe.worktimer.data.local.WorkTimerDatabase
import com.moriawe.worktimer.data.work.MidnightAutoStopScheduler
import com.moriawe.worktimer.domain.TimerObserver
import com.moriawe.worktimer.widget.WidgetUpdater
import com.moriawe.worktimer.domain.repository.AssignmentRepository
import com.moriawe.worktimer.domain.repository.SelectedAssignmentStore
import com.moriawe.worktimer.domain.repository.TransactionRunner
import com.moriawe.worktimer.domain.repository.WorkBlockRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import java.time.Clock
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): WorkTimerDatabase =
        Room.databaseBuilder(context, WorkTimerDatabase::class.java, WorkTimerDatabase.NAME).build()

    @Provides
    fun provideAssignmentDao(db: WorkTimerDatabase): AssignmentDao = db.assignmentDao()

    @Provides
    fun provideWorkBlockDao(db: WorkTimerDatabase): WorkBlockDao = db.workBlockDao()

    @Provides
    @Singleton
    fun providePreferences(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }

    @Provides
    fun provideWorkManager(@ApplicationContext context: Context): WorkManager = WorkManager.getInstance(context)

    /** Injected so tests can control "now". */
    @Provides
    fun provideClock(): Clock = Clock.systemDefaultZone()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    abstract fun bindAssignmentRepository(impl: RoomAssignmentRepository): AssignmentRepository

    @Binds
    abstract fun bindWorkBlockRepository(impl: RoomWorkBlockRepository): WorkBlockRepository

    @Binds
    abstract fun bindSelectedAssignmentStore(impl: SelectedAssignmentPrefs): SelectedAssignmentStore

    @Binds
    abstract fun bindTransactionRunner(impl: RoomTransactionRunner): TransactionRunner

    /** Everything that must follow the timer outside the database. */
    @Binds
    @IntoSet
    abstract fun bindMidnightScheduler(impl: MidnightAutoStopScheduler): TimerObserver

    @Binds
    @IntoSet
    abstract fun bindWidgetUpdater(impl: WidgetUpdater): TimerObserver
}
