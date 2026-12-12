package com.sportmatch.data.repository

import com.sportmatch.data.SupabaseClient
import com.sportmatch.domain.model.AppNotification
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject

class NotificationRepository @Inject constructor() {
    suspend fun getNotifications(): List<AppNotification> {
        val supabase = SupabaseClient.getInstance()
        val userId = supabase.auth.currentUserOrNull()?.id ?: return emptyList()
        return supabase.from("notifications")
            .select {
                filter {
                    eq("recipient_id", userId)
                }
                order("created_at", Order.DESCENDING)
            }
            .decodeList()
    }

    suspend fun markAsRead(notificationId: String) {
        val supabase = SupabaseClient.getInstance()
        val userId = supabase.auth.currentUserOrNull()?.id
            ?: error("Войдите в аккаунт, чтобы открыть уведомления.")
        supabase.from("notifications").update(
            buildJsonObject { put("is_read", true) }
        ) {
            filter {
                eq("id", notificationId)
                eq("recipient_id", userId)
            }
        }
    }
}
