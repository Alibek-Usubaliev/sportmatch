package com.sportmatch.domain.repository

import com.sportmatch.domain.model.AppSettings

interface AppSettingsRepository {
    suspend fun getAppSettings(): AppSettings
    suspend fun saveAppSettings(settings: AppSettings): Result<Unit>
}
