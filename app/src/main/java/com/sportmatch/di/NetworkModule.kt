package com.sportmatch.di

import com.sportmatch.data.SupabaseClient
import com.sportmatch.data.repository.AuthRepositoryImpl
import com.sportmatch.data.repository.AppSettingsRepositoryImpl
import com.sportmatch.data.repository.GameRepositoryImpl
import com.sportmatch.data.repository.PaymentRepositoryImpl
import com.sportmatch.data.repository.RatingRepositoryImpl
import com.sportmatch.data.repository.TeamRepositoryImpl
import com.sportmatch.data.repository.TournamentRepositoryImpl
import com.sportmatch.domain.repository.AuthRepository
import com.sportmatch.domain.repository.AppSettingsRepository
import com.sportmatch.domain.repository.GameRepository
import com.sportmatch.domain.repository.PaymentRepository
import com.sportmatch.domain.repository.RatingRepository
import com.sportmatch.domain.repository.TeamRepository
import com.sportmatch.domain.repository.TournamentRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides
    fun provideAuthRepository(): AuthRepository = AuthRepositoryImpl()

    @Provides
    fun provideAppSettingsRepository(): AppSettingsRepository = AppSettingsRepositoryImpl()

    @Provides
    fun provideGameRepository(): GameRepository = GameRepositoryImpl()

    @Provides
    fun provideTeamRepository(): TeamRepository = TeamRepositoryImpl()

    @Provides
    fun provideRatingRepository(): RatingRepository = RatingRepositoryImpl()

    @Provides
    fun providePaymentRepository(): PaymentRepository = PaymentRepositoryImpl()

    @Provides
    fun provideTournamentRepository(): TournamentRepository = TournamentRepositoryImpl()
}