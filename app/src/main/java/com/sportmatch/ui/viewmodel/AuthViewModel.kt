package com.sportmatch.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sportmatch.domain.model.User
import com.sportmatch.domain.repository.AuthConfigurationException
import com.sportmatch.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import javax.inject.Inject

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState(isLoading = true))
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    data class AuthUiState(
        val user: User? = null,
        val error: String? = null,
        val message: String? = null,
        val isLoading: Boolean = false,
        val hasGoogleIdentity: Boolean = false,
        val hasNicknamePin: Boolean = false
    )

    init {
        viewModelScope.launch {
            try {
                val user = networkRequest { authRepository.restoreSession() }
                _uiState.value = AuthUiState(
                    user = user,
                    hasGoogleIdentity = authRepository.hasGoogleIdentity(),
                    hasNicknamePin = authRepository.hasNicknamePin()
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                _uiState.value = AuthUiState(
                    error = userError(error, "Не удалось восстановить сессию. Попробуйте войти снова.")
                )
            }
        }
    }

    fun signInWithGoogle(idToken: String, name: String, username: String) {
        authenticate("Ошибка входа через Google") {
            authRepository.signInWithGoogle(idToken, name.trim(), username.trim()).first()
        }
    }

    fun register(name: String, username: String, pin: String, pinConfirmation: String) {
        if (name.isBlank() || username.isBlank()) {
            _uiState.value = _uiState.value.copy(error = "Введите имя и никнейм.")
            return
        }
        if (!validatePin(pin, pinConfirmation)) return
        authenticate("Не удалось зарегистрировать профиль") {
            authRepository.register(name.trim(), username.trim(), pin).first()
        }
    }

    fun signInByNickname(username: String, pin: String) {
        if (username.isBlank()) {
            _uiState.value = _uiState.value.copy(error = "Введите никнейм.")
            return
        }
        if (pin.length != PIN_LENGTH || pin.any { !it.isDigit() }) {
            _uiState.value = _uiState.value.copy(error = "Введите PIN из 8 цифр.")
            return
        }
        authenticate(
            "Профиль с таким никнеймом не найден или PIN неверен. Если профиля ещё нет, нажмите «Регистрация»."
        ) {
            authRepository.signInByNickname(username.trim(), pin).first()
        }
    }

    fun setNicknamePin(username: String, pin: String, pinConfirmation: String) {
        if (!validatePin(pin, pinConfirmation)) return
        authenticate(
            "Не удалось настроить вход по PIN. Проверьте подключение и настройки Supabase."
        ) {
            authRepository.setNicknamePin(username, pin).first()
        }
    }

    private fun validatePin(pin: String, confirmation: String): Boolean {
        if (pin.length != PIN_LENGTH || pin.any { !it.isDigit() }) {
            _uiState.value = _uiState.value.copy(error = "PIN должен содержать 8 цифр.")
            return false
        }
        if (pin != confirmation) {
            _uiState.value = _uiState.value.copy(error = "PIN-коды не совпадают.")
            return false
        }
        return true
    }

    fun linkGoogleIdentity() {
        if (_uiState.value.isLoading) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null, message = null)
            try {
                networkRequest { authRepository.linkGoogleIdentity() }
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    message = "Завершите вход в Google. Привязка подтвердится после возврата в приложение."
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = userError(exception, "Не удалось начать привязку Google.")
                )
            }
        }
    }

    fun refreshAuthMethods() {
        viewModelScope.launch {
            try {
                val user = networkRequest { authRepository.restoreSession() }
                _uiState.value = _uiState.value.copy(
                    user = user,
                    hasGoogleIdentity = authRepository.hasGoogleIdentity(),
                    hasNicknamePin = authRepository.hasNicknamePin(),
                    error = null
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _uiState.value = _uiState.value.copy(
                    error = userError(exception, "Не удалось обновить способы входа.")
                )
            }
        }
    }

    fun showGoogleSignInUnavailable() {
        _uiState.value = _uiState.value.copy(
            error = "Вход через Google не настроен: укажите GOOGLE_WEB_CLIENT_ID в local.properties."
        )
    }

    fun showGoogleSignInError() {
        _uiState.value = _uiState.value.copy(error = "Не удалось войти через Google. Попробуйте ещё раз.")
    }

    private fun authenticate(
        fallbackError: String,
        action: suspend () -> User
    ) {
        if (_uiState.value.isLoading) return

        viewModelScope.launch {
            _uiState.value = AuthUiState(isLoading = true)
            try {
                val user = withTimeout(AUTH_TIMEOUT_MILLIS) { action() }
                _uiState.value = if (user.id.isNotBlank()) {
                    AuthUiState(
                        user = user,
                        hasGoogleIdentity = authRepository.hasGoogleIdentity(),
                        hasNicknamePin = authRepository.hasNicknamePin()
                    )
                } else {
                    AuthUiState(error = fallbackError)
                }
            } catch (error: TimeoutCancellationException) {
                _uiState.value = AuthUiState(
                    error = "Сервер не ответил вовремя. Проверьте соединение и попробуйте снова."
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: AuthConfigurationException) {
                _uiState.value = AuthUiState(error = error.message ?: fallbackError)
            } catch (error: java.io.IOException) {
                _uiState.value = AuthUiState(
                    error = "Не удалось подключиться к серверу. Проверьте интернет и попробуйте снова."
                )
            } catch (error: Exception) {
                _uiState.value = AuthUiState(
                    error = userError(error, fallbackError)
                )
            }
        }
    }

    fun signOut() {
        if (_uiState.value.isLoading) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null, message = null)
            try {
                networkRequest { authRepository.signOut().collect {} }
                _uiState.value = AuthUiState()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = userError(exception, "Не удалось выйти.")
                )
            }
        }
    }

    fun updateFcmToken(token: String) {
        viewModelScope.launch {
            try {
                networkRequest { authRepository.updateFcmToken(token).collect {} }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _uiState.value = _uiState.value.copy(error = userError(exception, "Не удалось сохранить токен уведомлений."))
            }
        }
    }

    private companion object {
        const val AUTH_TIMEOUT_MILLIS = 30_000L
        const val PIN_LENGTH = 8
    }
}