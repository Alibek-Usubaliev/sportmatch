package com.sportmatch.data.repository

import com.sportmatch.data.SupabaseClient
import com.sportmatch.domain.model.AppSettings
import com.sportmatch.domain.repository.AppSettingsRepository
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class AppSettingsRepositoryImpl : AppSettingsRepository {
    override suspend fun getAppSettings(): AppSettings {
        val savedSettings = SupabaseClient.getInstance()
            .from("app_settings")
            .select {
                filter {
                    eq("id", "default")
                }
            }
            .decodeList<AppSettings>()
            .firstOrNull()
            ?: throw IllegalStateException(
                "Настройки оплаты не найдены в Supabase (app_settings, id=default)."
            )
        return savedSettings
    }

    override suspend fun saveAppSettings(settings: AppSettings): Result<Unit> {
        return try {
            val supabase = SupabaseClient.getInstance()
            val userId = supabase.auth.currentUserOrNull()?.id
                ?: return Result.failure(IllegalStateException("Войдите в аккаунт, чтобы изменить настройки."))
            val profile = supabase.from("profiles")
                .select {
                    filter {
                        eq("id", userId)
                    }
                }
                .decodeList<SettingsOwnerFlag>()
                .firstOrNull()
            if (profile?.isOwner != true) {
                return Result.failure(IllegalAccessException("Настройки доступны только владельцу приложения."))
            }

            supabase.from("app_settings").upsert(
                buildJsonObject {
                    put("id", "default")
                    put("owner_card_number", settings.cardNumber.trim())
                    put("owner_card_holder", settings.cardHolder.trim())
                    put("creation_fee", settings.gameCreationPrice)
                    put("creation_fee_currency", settings.feeCurrency.trim())
                    put("currency", settings.currency.trim())
                }
            )
            Result.success(Unit)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }
}

@Serializable
private data class SettingsOwnerFlag(
    @SerialName("is_owner") val isOwner: Boolean = false
)
