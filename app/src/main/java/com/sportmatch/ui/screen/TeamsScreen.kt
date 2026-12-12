package com.sportmatch.ui.screen

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.ArrowBack
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.sportmatch.domain.model.TeamAssignment
import com.sportmatch.ui.theme.SportMatchTheme
import com.sportmatch.ui.viewmodel.TeamViewModel

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun TeamsScreen(navController: NavHostController, gameId: String) {
    val viewModel: TeamViewModel = hiltViewModel()
    val assignments by viewModel.assignments.collectAsState()

    SportMatchTheme {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(text = "Команды") },
                    navigationIcon = {
                        androidx.compose.material3.IconButton(onClick = { navController.popBackStack() }) {
                            androidx.compose.material3.Icon(
                                imageVector = androidx.compose.material.icons.Icons.Default.ArrowBack,
                                contentDescription = "Назад"
                            )
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier.fillMaxSize().padding(padding)
            ) {
                Text(text = "Рандомизатор команд", style = MaterialTheme.typography.titleLarge)
                Text(text = "Распределите участников по командам с учётом рейтинга.",
                    style = MaterialTheme.typography.bodyMedium)

                if (assignments.isNotEmpty()) {
                    androidx.compose.foundation.layout.Column(
                        modifier = Modifier.padding(top = 24.dp)
                    ) {
                        val team1 = assignments.filter { it.teamNumber == 1 }
                        val team2 = assignments.filter { it.teamNumber == 2 }

                        Text(text = "Команда 1", style = MaterialTheme.typography.titleMedium)
                        team1.forEach { p ->
                            Text(text = "• ${p.userName} (рейтинг: ${p.rating})", style = MaterialTheme.typography.bodyMedium)
                        }

                        Text(text = "Команда 2", style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = 16.dp))
                        team2.forEach { p ->
                            Text(text = "• ${p.userName} (рейтинг: ${p.rating})", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                Button(
                    onClick = {
                        val participants = assignments.map { it }
                        viewModel.randomizeTeams(gameId, participants)
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                    enabled = assignments.isNotEmpty()
                ) {
                    Text(text = if (assignments.isEmpty()) "Загрузите участников" else "Сформировать команды")
                }
            }
        }
    }
}