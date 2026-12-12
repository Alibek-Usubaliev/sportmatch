package com.sportmatch.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sportmatch.domain.model.TeamAssignment
import com.sportmatch.domain.repository.TeamRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class TeamViewModel @Inject constructor(
    private val teamRepository: TeamRepository
) : ViewModel() {

    private val _assignments = MutableStateFlow<List<TeamAssignment>>(emptyList())
    val assignments: StateFlow<List<TeamAssignment>> = _assignments.asStateFlow()

    fun randomizeTeams(gameId: String, participants: List<TeamAssignment>) {
        viewModelScope.launch {
            teamRepository.randomizeTeams(gameId, participants).collect { result ->
                _assignments.value = result
            }
        }
    }
}