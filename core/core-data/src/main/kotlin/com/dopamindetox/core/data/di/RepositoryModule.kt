package com.dopamindetox.core.data.di

import com.dopamindetox.core.data.repository.AttemptRepository
import com.dopamindetox.core.data.repository.AttemptRepositoryImpl
import com.dopamindetox.core.data.repository.BlockingRepository
import com.dopamindetox.core.data.repository.BlockingRepositoryImpl
import com.dopamindetox.core.data.repository.PendingChangeRepository
import com.dopamindetox.core.data.repository.PendingChangeRepositoryImpl
import com.dopamindetox.core.data.repository.ReflectionRepository
import com.dopamindetox.core.data.repository.ReflectionRepositoryImpl
import com.dopamindetox.core.data.repository.SettingsRepository
import com.dopamindetox.core.data.repository.SettingsRepositoryImpl
import com.dopamindetox.core.data.repository.SleepModeRepository
import com.dopamindetox.core.data.repository.SleepModeRepositoryImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindBlockingRepository(impl: BlockingRepositoryImpl): BlockingRepository

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindAttemptRepository(impl: AttemptRepositoryImpl): AttemptRepository

    @Binds
    @Singleton
    abstract fun bindSleepModeRepository(impl: SleepModeRepositoryImpl): SleepModeRepository

    @Binds
    @Singleton
    abstract fun bindReflectionRepository(impl: ReflectionRepositoryImpl): ReflectionRepository

    @Binds
    @Singleton
    abstract fun bindPendingChangeRepository(
        impl: PendingChangeRepositoryImpl,
    ): PendingChangeRepository
}
