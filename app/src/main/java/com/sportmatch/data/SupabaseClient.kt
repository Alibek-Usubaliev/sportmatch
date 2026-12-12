package com.sportmatch.data

import com.sportmatch.BuildConfig
import io.github.jan.supabase.SupabaseClient as SupabaseSdkClient
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.gotrue.Auth
import io.github.jan.supabase.gotrue.SettingsSessionManager
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.serializer.KotlinXSerializer
import io.github.jan.supabase.storage.Storage
import kotlinx.serialization.json.Json

object SupabaseClient {
    // Значения подтягиваются из local.properties через build.gradle.kts → BuildConfig
    const val URL = BuildConfig.SUPABASE_URL
    const val ANON_KEY = BuildConfig.SUPABASE_ANON_KEY

    internal val responseJson = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    internal val responseSerializer = KotlinXSerializer(responseJson)

    private val supabaseInstance: SupabaseSdkClient by lazy {
        createSupabaseClient(URL, ANON_KEY) {
            defaultSerializer = responseSerializer
            install(Auth) {
                sessionManager = SettingsSessionManager()
                autoLoadFromStorage = true
                autoSaveToStorage = true
                alwaysAutoRefresh = true
            }
            install(Postgrest)
            install(Realtime)
            install(Storage)
        }
    }

    fun getInstance(): SupabaseSdkClient = supabaseInstance
}