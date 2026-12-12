package com.sportmatch.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.sportmatch.ui.theme.SportMatchColors
import com.sportmatch.ui.viewmodel.NotificationsViewModel

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun NotificationsScreen(
    navController: NavHostController,
    viewModel: NotificationsViewModel
) {
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.load()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Уведомления") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::load, enabled = !state.isLoading) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Обновить")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            state.error?.let { error ->
                item(key = "notification-error") {
                    Column {
                        Text(error, color = MaterialTheme.colorScheme.error)
                        androidx.compose.material3.TextButton(onClick = viewModel::load) {
                            Text("Повторить")
                        }
                    }
                }
            }
            if (state.isLoading && state.notifications.isEmpty()) {
                item(key = "notification-loading") {
                    CircularProgressIndicator()
                }
            } else if (state.notifications.isEmpty()) {
                item(key = "notification-empty") {
                    Text("Пока нет уведомлений.", color = SportMatchColors.Muted)
                }
            }
            items(state.notifications, key = { it.id }) { notification ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable(
                        enabled = !notification.isRead,
                        onClick = { viewModel.markAsRead(notification.id) }
                    ),
                    colors = CardDefaults.cardColors(
                        containerColor = if (notification.isRead) {
                            SportMatchColors.Card
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        }
                    ),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(notification.title, fontWeight = FontWeight.Bold)
                        Text(notification.body, color = SportMatchColors.Muted)
                        Text(
                            notification.createdAt.replace('T', ' ').take(16),
                            style = MaterialTheme.typography.labelSmall,
                            color = SportMatchColors.Muted
                        )
                    }
                }
            }
        }
    }
}
