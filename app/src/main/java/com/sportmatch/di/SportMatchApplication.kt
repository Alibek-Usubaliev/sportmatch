package com.sportmatch.di

import android.app.Application
import com.sportmatch.data.SupabaseClient
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class SportMatchApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        SupabaseClient.getInstance()
    }
}