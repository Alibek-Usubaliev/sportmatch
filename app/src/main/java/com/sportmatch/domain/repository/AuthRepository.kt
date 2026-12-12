package com.sportmatch.domain.repository

import com.sportmatch.domain.model.User
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    fun signInWithGoogle(idToken: String, name: String, username: String): Flow<User>
    fun register(name: String, username: String, pin: String): Flow<User>
    fun signInByNickname(username: String, pin: String): Flow<User>
    fun setNicknamePin(username: String, pin: String): Flow<User>
    suspend fun linkGoogleIdentity()
    fun hasGoogleIdentity(): Boolean
    fun hasNicknamePin(): Boolean
    fun signOut(): Flow<Unit>
    fun getCurrentUser(): User?
    suspend fun restoreSession(): User?
    suspend fun loadCurrentUserProfile(): User?
    fun updateProfile(name: String, age: Int, phone: String?, playerPosition: String?): Flow<User>
    fun updateFcmToken(token: String): Flow<Unit>
    fun isAuthenticated(): Boolean
}