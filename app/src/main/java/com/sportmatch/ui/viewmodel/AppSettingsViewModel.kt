package com.sportmatch.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sportmatch.domain.model.AppSettings
import com.sportmatch.domain.repository.AppSettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppSettingsViewModel @Inject constructor(
    private val appSettingsRepository: AppSettingsRepository
) : ViewModel() {
    data class UiState(
        val settings: AppSettings = AppSettings(),
        val isLoading: Boolean = false,
        val hasLoaded: Boolean = false,
        val isSaving: Boolean = false,
        val error: String? = null,
        val saved: Boolean = false
    )

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    fun loadSettings() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            try {
                _uiState.value = _uiState.value.copy(
                    settings = networkRequest { appSettingsRepository.getAppSettings() },
                    isLoading = false,
                    hasLoaded = true
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = userError(exception, "Не удалось загрузить настройки оплаты.")
                )
            }
        }
    }

    fun saveSettings(settings: AppSettings) {
        if (_uiState.value.isSaving) return
        val normalized = settings.copy(
            cardNumber = settings.cardNumber.trim(),
            cardHolder = settings.cardHolder.trim(),
            feeCurrency = settings.feeCurrency.trim(),
            currency = settings.currency.trim()
        )
        if (normalized.cardNumber.isBlank() || normalized.gameCreationPrice < 0 ||
            !normalized.gameCreationPrice.isFinite()
        ) {
            _uiState.value = _uiState.value.copy(error = "Укажите номер карты и корректную комиссию.")
            return
        }
        if (normalized.feeCurrency.length !in 1..16 || normalized.currency.length !in 1..16) {
            _uiState.value = _uiState.value.copy(error = "Укажите валюту (до 16 символов).")
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSaving = true, error = null, saved = false)
            try {
                networkRequest { appSettingsRepository.saveAppSettings(normalized) }.getOrThrow()
                _uiState.value = _uiState.value.copy(settings = normalized, saved = true)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                _uiState.value = _uiState.value.copy(
                    error = userError(exception, "Не удалось сохранить настройки оплаты.")
                )
            } finally {
                _uiState.value = _uiState.value.copy(isSaving = false)
            }
        }
    }

    fun consumeSaved() {
        _uiState.value = _uiState.value.copy(saved = false)
    }
}
