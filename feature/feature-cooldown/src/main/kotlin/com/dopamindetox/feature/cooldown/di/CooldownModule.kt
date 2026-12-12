package com.dopamindetox.feature.cooldown.di

import com.dopamindetox.feature.cooldown.domain.Clock
import com.dopamindetox.feature.cooldown.domain.CooldownScheduler
import com.dopamindetox.feature.cooldown.scheduler.WorkManagerCooldownScheduler
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Bindings für feature-cooldown.
 *
 *  - [CooldownScheduler]-Interface → [WorkManagerCooldownScheduler] via @Binds.
 *  - [Clock] → [Clock.System] via @Provides im Companion-Object.
 *    Hilt/Dagger ignoriert Default-Werte in `@Inject constructor`-Parametern,
 *    deshalb braucht das `CooldownManager(... clock: Clock = Clock.System)`-
 *    Argument eine echte Binding. Provider statt Singleton, weil
 *    `Clock.System` ein stateless Object ist — der Overhead ist Null.
 *
 * Der [com.dopamindetox.feature.cooldown.domain.CooldownManager] selbst hat
 * `@Inject constructor` und braucht kein @Provides — Hilt findet ihn
 * automatisch.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class CooldownModule {

    @Binds
    @Singleton
    abstract fun bindCooldownScheduler(
        impl: WorkManagerCooldownScheduler,
    ): CooldownScheduler

    companion object {
        @Provides
        fun provideClock(): Clock = Clock.System
    }
}
