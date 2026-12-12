package com.sportmatch.data.repository

import com.sportmatch.data.SupabaseClient
import com.sportmatch.domain.model.User
import com.sportmatch.domain.repository.AuthConfigurationException
import com.sportmatch.domain.repository.AuthRepository
import io.github.jan.supabase.annotations.SupabaseExperimental
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.gotrue.SessionStatus
import io.github.jan.supabase.gotrue.providers.Google
import io.github.jan.supabase.gotrue.providers.builtin.IDToken
import io.github.jan.supabase.gotrue.providers.builtin.Email
import io.github.jan.supabase.gotrue.user.UserInfo
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.absoluteValue

class AuthRepositoryImpl : AuthRepository {

    override fun signInWithGoogle(idToken: String, name: String, username: String): Flow<User> = flow {
        val supabase = SupabaseClient.getInstance()
        supabase.auth.signInWith(IDToken) {
            provider = Google
            this.idToken = idToken
        }
        val authUser = supabase.auth.currentUserOrNull()
            ?: error("Google sign-in completed without an authenticated user")
        emit(saveProfileIdentity(authUser, name, username))
    }

    override fun register(name: String, username: String, pin: String): Flow<User> = flow {
        val supabase = SupabaseClient.getInstance()
        supabase.auth.signUpWith(Email) {
            email = loginEmail(username)
            password = pin
            data = buildJsonObject {
                put("name", name)
                put("nickname", username)
            }
        }
        val authUser = supabase.auth.currentUserOrNull()
            ?: throw AuthConfigurationException(
                "Регистрация не завершена: в настройках Supabase отключите подтверждение email " +
                    "для внутреннего входа по PIN."
            )
        emit(saveProfileIdentity(authUser, name, username))
    }

    override fun signInByNickname(username: String, pin: String): Flow<User> = flow {
        val supabase = SupabaseClient.getInstance()
        supabase.auth.signInWith(Email) {
            email = loginEmail(username)
            password = pin
        }
        val authUser = supabase.auth.currentUserOrNull()
            ?: error("Не удалось открыть сессию профиля.")
        val profile = supabase.from("profiles")
            .select {
                filter {
                    eq("id", authUser.id)
                }
            }
            .decodeList<User>()
            .firstOrNull()
            ?: run {
                supabase.auth.signOut()
                error("Профиль не найден. Обратитесь в поддержку.")
            }

        if (normalizeNickname(profile.nickname.orEmpty()) != normalizeNickname(username)) {
            supabase.auth.signOut()
            error("Не удалось подтвердить профиль. Проверьте никнейм и PIN.")
        }
        emit(profile)
    }

    override fun setNicknamePin(username: String, pin: String): Flow<User> = flow {
        val supabase = SupabaseClient.getInstance()
        val authUser = supabase.auth.currentUserOrNull()
            ?: error("Войдите в профиль перед настройкой PIN.")
        val profile = supabase.from("profiles")
            .select {
                filter {
                    eq("id", authUser.id)
                }
            }
            .decodeList<User>()
            .firstOrNull()
            ?: error("Профиль не найден.")
        val profileNickname = profile.nickname?.takeIf { it.isNotBlank() }
            ?: error("В профиле не задан никнейм.")
        if (normalizeNickname(profileNickname) != normalizeNickname(username)) {
            error("Никнейм в профиле изменился. Обновите экран и попробуйте снова.")
        }

        val updatedAuthUser = supabase.auth.modifyUser {
            email = loginEmail(profileNickname)
            password = pin
        }
        if (updatedAuthUser.emailConfirmedAt == null ||
            !updatedAuthUser.email.orEmpty().endsWith(LOGIN_EMAIL_DOMAIN, ignoreCase = true)
        ) {
            throw AuthConfigurationException(
                "PIN пока не активирован. В настройках Supabase Auth отключите подтверждение email " +
                    "для внутреннего входа по PIN, затем повторите настройку."
            )
        }
        emit(profile)
    }

    @OptIn(SupabaseExperimental::class)
    override suspend fun linkGoogleIdentity() {
        val auth = SupabaseClient.getInstance().auth
        if (auth.currentUserOrNull() == null) error("Войдите в профиль перед привязкой Google.")
        auth.linkIdentity(Google, GOOGLE_REDIRECT_URL)
    }

    override fun hasGoogleIdentity(): Boolean =
        SupabaseClient.getInstance().auth.currentUserOrNull()
            ?.identities
            ?.any { it.provider.equals("google", ignoreCase = true) } == true

    override fun hasNicknamePin(): Boolean =
        SupabaseClient.getInstance().auth.currentUserOrNull()
            ?.email
            ?.endsWith(LOGIN_EMAIL_DOMAIN, ignoreCase = true) == true

    override fun signOut(): Flow<Unit> = flow {
        SupabaseClient.getInstance().auth.signOut()
        emit(Unit)
    }

    override fun getCurrentUser(): User? =
        SupabaseClient.getInstance().auth.currentUserOrNull()?.toDomainUser()

    override suspend fun restoreSession(): User? {
        val auth = SupabaseClient.getInstance().auth
        auth.awaitInitialization()
        if (auth.sessionStatus.value is SessionStatus.NetworkError) {
            throw java.io.IOException("Session restoration failed")
        }
        return auth.currentUserOrNull()?.toDomainUser()
    }

    override suspend fun loadCurrentUserProfile(): User? {
        val supabase = SupabaseClient.getInstance()
        supabase.auth.awaitInitialization()
        val authUser = supabase.auth.currentUserOrNull() ?: return null
        val profiles = supabase.from("profiles")
            .select {
                filter {
                    eq("id", authUser.id)
                }
            }
            .decodeList<User>()

        return profiles.firstOrNull() ?: createProfileRow(authUser, null, null, null, null)
    }

    private suspend fun saveProfileIdentity(
        authUser: UserInfo,
        name: String,
        username: String
    ): User {
        val supabase = SupabaseClient.getInstance()
        val existing = supabase.from("profiles")
            .select {
                filter {
                    eq("id", authUser.id)
                }
            }
            .decodeList<User>()
            .firstOrNull()

        val profile = if (existing == null) {
            supabase.from("profiles").insert(
                buildJsonObject {
                    put("id", authUser.id)
                    put("email", authUser.email?.let { JsonPrimitive(it) } ?: JsonNull)
                    put(
                        "name",
                        name.takeIf { it.isNotBlank() }?.let { JsonPrimitive(it) }
                            ?: authUser.userMetadata?.get("name")?.jsonPrimitive
                            ?: JsonNull
                    )
                    put("nickname", username.takeIf { it.isNotBlank() } ?: generatedNickname(authUser.id))
                }
            ) {
                select()
            }.decodeSingle<User>()
        } else if (existing.nickname.isNullOrBlank()) {
            supabase.from("profiles").update(
                buildJsonObject {
                    if (existing.name.isNullOrBlank() && name.isNotBlank()) {
                        put("name", name)
                    }
                    put("nickname", username.takeIf { it.isNotBlank() } ?: generatedNickname(authUser.id))
                }
            ) {
                filter {
                    eq("id", authUser.id)
                }
                select()
            }.decodeList<User>().firstOrNull()
                ?: error("Profile identity update returned no profile")
        } else {
            existing
        }
        return profile
    }

    override fun updateProfile(
        name: String,
        age: Int,
        phone: String?,
        playerPosition: String?
    ): Flow<User> = flow {
        val supabase = SupabaseClient.getInstance()
        val authUser = supabase.auth.currentUserOrNull()
            ?: error("User not authenticated")

        val updated = supabase.from("profiles").update(
            buildJsonObject {
                put("name", name)
                put("age", age)
                put("phone", phone?.let { JsonPrimitive(it) } ?: JsonNull)
                put("player_position", playerPosition?.let { JsonPrimitive(it) } ?: JsonNull)
            }
        ) {
            filter {
                eq("id", authUser.id)
            }
            select()
        }.decodeList<User>()

        emit(
            updated.firstOrNull()
                ?: createProfileRow(authUser, name, age, phone, playerPosition)
        )
    }

    private suspend fun createProfileRow(
        authUser: UserInfo,
        name: String?,
        age: Int?,
        phone: String?,
        playerPosition: String?
    ): User {
        val fallbackName = name
            ?: authUser.userMetadata?.get("name")?.jsonPrimitive?.contentOrNull
            ?: authUser.userMetadata?.get("full_name")?.jsonPrimitive?.contentOrNull
            ?: authUser.email?.substringBefore('@')
        return try {
            SupabaseClient.getInstance().from("profiles").insert(
                buildJsonObject {
                    put("id", authUser.id)
                    put("email", authUser.email?.let { JsonPrimitive(it) } ?: JsonNull)
                    put("name", fallbackName?.let { JsonPrimitive(it) } ?: JsonNull)
                    put("age", age?.let { JsonPrimitive(it) } ?: JsonNull)
                    put("phone", phone?.let { JsonPrimitive(it) } ?: JsonNull)
                    put("player_position", playerPosition?.let { JsonPrimitive(it) } ?: JsonNull)
                }
            ) {
                select()
            }.decodeSingle<User>()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: Exception) {
            if (name != null) throw exception
            authUser.toDomainUser().copy(name = fallbackName)
        }
    }

    override fun updateFcmToken(token: String): Flow<Unit> = flow {
        val supabase = SupabaseClient.getInstance()
        val userId = supabase.auth.currentUserOrNull()?.id
            ?: error("User not authenticated")

        supabase.from("profiles").update({
            set("fcm_token", token)
        }) {
            filter {
                eq("id", userId)
            }
        }
        emit(Unit)
    }

    override fun isAuthenticated(): Boolean =
        SupabaseClient.getInstance().auth.currentSessionOrNull() != null
}

private fun UserInfo.toDomainUser(): User = User(
    id = id,
    publicId = toReadableId(),
    email = email,
    name = userMetadata?.get("name")?.jsonPrimitive?.contentOrNull,
    age = null,
    rating = 5.0,
    fcmToken = null,
    createdAt = createdAt?.toString(),
    isOwner = false
)

private fun UserInfo.toReadableId(): String =
    "SM${(id.hashCode().toLong().absoluteValue % 10_000L).toString().padStart(4, '0')}"

private fun loginEmail(nickname: String): String {
    val normalized = normalizeNickname(nickname)
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(normalized.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
    return "$digest$LOGIN_EMAIL_DOMAIN"
}

private fun normalizeNickname(nickname: String): String =
    nickname.trim().lowercase(Locale.ROOT)

private fun generatedNickname(userId: String): String =
    "Игрок-${userId.replace("-", "").takeLast(8).uppercase()}"

private const val LOGIN_EMAIL_DOMAIN = "@login.sportmatch.invalid"
private const val GOOGLE_REDIRECT_URL = "sportmatch://auth-callback"
