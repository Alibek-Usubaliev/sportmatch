package com.sportmatch.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sportmatch.domain.model.User
import com.sportmatch.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _user = MutableStateFlow<User?>(null)
    val user: StateFlow<User?> = _user.asStateFlow()
    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()
    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()
    private val _saved = MutableStateFlow(false)
    val saved: StateFlow<Boolean> = _saved.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun loadUser() {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            try {
                _user.value = networkRequest { authRepository.loadCurrentUserProfile() }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _error.value = userError(exception, "Не удалось загрузить профиль.")
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun updateProfile(name: String, age: Int, phone: String?, playerPosition: String?) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            _saved.value = false
            _error.value = null
            try {
                networkRequest {
                    authRepository.updateProfile(name, age, phone, playerPosition).collect { updated ->
                        _user.value = updated
                    }
                }
                _saved.value = true
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _error.value = userError(exception, "Не удалось сохранить профиль.")
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun consumeSaved() {
        _saved.value = false
    }

    fun updateFcmToken(token: String) {
        viewModelScope.launch {
            try {
                networkRequest { authRepository.updateFcmToken(token).collect {} }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _error.value = userError(exception, "Не удалось сохранить токен уведомлений.")
            }
        }
    }
}