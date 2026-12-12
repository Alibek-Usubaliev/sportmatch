package com.sportmatch.ui.screen

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.sportmatch.domain.model.Game
import com.sportmatch.domain.model.SportType
import com.sportmatch.ui.component.CardTransferPayment
import com.sportmatch.ui.component.CurrencyField
import com.sportmatch.ui.component.DateTimeField
import com.sportmatch.ui.component.formatAmount
import com.sportmatch.ui.component.rememberReceiptState
import com.sportmatch.ui.theme.SportMatchColors
import com.sportmatch.ui.theme.SportMatchTheme
import com.sportmatch.ui.viewmodel.AppSettingsViewModel
import com.sportmatch.ui.viewmodel.GameViewModel
import com.sportmatch.ui.viewmodel.ProfileViewModel
import java.time.LocalDateTime
import kotlinx.coroutines.delay

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun CreateGameScreen(navController: NavHostController, editGameId: String? = null) {
    val context = LocalContext.current
    var selectedSport by remember { mutableStateOf(SportType.MINI_FOOTBALL) }
    var title by remember { mutableStateOf("") }
    var venueName by remember { mutableStateOf("") }
    var venueAddress by remember { mutableStateOf("") }
    var venueCity by remember { mutableStateOf("Москва") }
    var selectedVenueName by remember { mutableStateOf<String?>(null) }
    var maxPlayersText by remember { mutableStateOf("15") }
    var totalCost by remember { mutableStateOf("14000") }
    var currency by remember { mutableStateOf(Game.DEFAULT_CURRENCY) }
    var adminCard by remember { mutableStateOf("") }
    val initialMatchTime = remember {
        LocalDateTime.now().plusDays(1).withSecond(0).withNano(0)
    }
    var matchDateTime by remember { mutableStateOf(initialMatchTime) }
    var registrationDeadline by remember { mutableStateOf(initialMatchTime.minusMinutes(30)) }
    var isRandomTeams by remember { mutableStateOf(false) }
    var showDropdown by remember { mutableStateOf(false) }
    val receipt = rememberReceiptState()

    val viewModel: GameViewModel = hiltViewModel()
    val creationState by viewModel.creationState.collectAsState()
    val venueSearchState by viewModel.venueSearchState.collectAsState()
    val games by viewModel.games.collectAsState()
    val editGame = games.find { it.id == editGameId }
    var initializedEditGameId by remember { mutableStateOf<String?>(null) }
    val profileViewModel: ProfileViewModel = hiltViewModel()
    val profile by profileViewModel.user.collectAsState()
    val profileLoading by profileViewModel.isLoading.collectAsState()
    val profileError by profileViewModel.error.collectAsState()
    val settingsViewModel: AppSettingsViewModel = hiltViewModel()
    val settingsState by settingsViewModel.uiState.collectAsState()
    val isOwner = profile?.isOwner == true
    val settings = settingsState.settings
    val requiresPayment = !isOwner && settingsState.hasLoaded && settings.gameCreationPrice > 0
    val isEditing = !editGameId.isNullOrBlank()

    LaunchedEffect(Unit) {
        profileViewModel.loadUser()
        if (!isEditing) settingsViewModel.loadSettings()
    }

    LaunchedEffect(editGameId) {
        editGameId?.takeIf(String::isNotBlank)?.let(viewModel::loadGame)
    }

    LaunchedEffect(editGame?.id) {
        if (isEditing && editGame != null && initializedEditGameId != editGame.id) {
            initializedEditGameId = editGame.id
            selectedSport = editGame.sport
            title = editGame.title
            venueName = editGame.venueName?.takeIf(String::isNotBlank) ?: editGame.location
            venueAddress = editGame.venueAddress.orEmpty()
            venueCity = editGame.venueCity.orEmpty()
            maxPlayersText = editGame.maxPlayers.toString()
            totalCost = editGame.totalCost.toString()
            currency = editGame.currency
            adminCard = editGame.adminCardNumber
            matchDateTime = editGame.matchStartAt
            registrationDeadline = editGame.registrationDeadline
            isRandomTeams = editGame.isRandomTeams
        }
    }

    LaunchedEffect(venueName, selectedVenueName) {
        if (venueName == selectedVenueName) {
            viewModel.clearVenueSuggestions()
        } else if (venueName.trim().length >= 2) {
            delay(250)
            viewModel.searchVenues(venueName)
        } else {
            viewModel.clearVenueSuggestions()
        }
    }

    LaunchedEffect(creationState.completed) {
        if (creationState.completed) {
            val message = when {
                isEditing -> "Изменения игры сохранены."
                creationState.pendingReview ->
                    "Игра отправлена владельцу на проверку оплаты. После подтверждения она появится в списке."
                else -> "Игра создана!"
            }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            viewModel.consumeCreationCompleted()
            navController.popBackStack()
        }
    }

    val maxPlayers = maxPlayersText.toIntOrNull() ?: 0
    val totalCostValue = totalCost.replace(',', '.').toDoubleOrNull() ?: 0.0
    val pricePerSlot = if (maxPlayers >= 2) totalCostValue / maxPlayers else 0.0
    val deadlineValid = !registrationDeadline.isAfter(matchDateTime.minusMinutes(15))
    val formValid = title.isNotBlank() && venueName.isNotBlank() && adminCard.isNotBlank() &&
        currency.isNotBlank() && maxPlayers in 2..100 && totalCostValue >= 0 && deadlineValid

    SportMatchTheme {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(text = if (isEditing) "Изменить игру" else "Создать игру") },
                    navigationIcon = {
                        IconButton(onClick = { navController.popBackStack() }) {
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
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isEditing && initializedEditGameId != editGameId) {
                    Text("Загружаем данные игры…", color = SportMatchColors.Muted)
                }
                Text(text = "Вид спорта", style = MaterialTheme.typography.labelMedium, color = SportMatchColors.Muted)
                OutlinedButton(onClick = { showDropdown = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(text = selectedSport.displayName(context))
                }
                DropdownMenu(expanded = showDropdown, onDismissRequest = { showDropdown = false }) {
                    SportType.values().forEach { sport ->
                        DropdownMenuItem(
                            text = { Text(text = sport.displayName(context)) },
                            onClick = {
                                selectedSport = sport
                                showDropdown = false
                            }
                        )
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(text = "Название группы / матча") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = venueName,
                    onValueChange = {
                        venueName = it
                        venueAddress = ""
                        venueCity = "Москва"
                        selectedVenueName = null
                    },
                    label = { Text(text = "Площадка (место проведения)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                venueSearchState.error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
                if (venueSearchState.suggestions.isNotEmpty() && venueName != selectedVenueName) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = SportMatchColors.Card)
                    ) {
                        Column {
                            venueSearchState.suggestions.forEach { venue ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            venueName = venue.name
                                            venueAddress = venue.address
                                            venueCity = venue.city
                                            selectedVenueName = venue.name
                                            viewModel.clearVenueSuggestions()
                                        }
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                ) {
                                    Text(venue.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        venue.displayAddress,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SportMatchColors.Muted
                                    )
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = venueAddress,
                    onValueChange = { venueAddress = it },
                    label = { Text("Адрес площадки") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = venueCity,
                    onValueChange = { venueCity = it },
                    label = { Text("Город") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = maxPlayersText,
                        onValueChange = { input -> if (input.length <= 3 && input.all(Char::isDigit)) maxPlayersText = input },
                        label = { Text(text = "Всего мест") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        isError = maxPlayers !in 2..100,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = totalCost,
                        onValueChange = { input ->
                            if (input.matches(Regex("^\\d{0,9}([.,]\\d{0,2})?$"))) totalCost = input
                        },
                        label = { Text(text = "Общая аренда") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                CurrencyField(
                    value = currency,
                    onValueChange = { currency = it },
                    label = "Валюта игры"
                )

                Text(
                    text = "Стоимость с 1 игрока: ${formatAmount(pricePerSlot, currency.trim())}",
                    style = MaterialTheme.typography.titleSmall
                )

                DateTimeField(
                    label = "Дата и время начала",
                    value = matchDateTime,
                    onValueChange = { matchDateTime = it }
                )
                DateTimeField(
                    label = "Время закрытия регистрации",
                    value = registrationDeadline,
                    onValueChange = { registrationDeadline = it }
                )
                if (!deadlineValid) {
                    Text(
                        text = "Регистрация должна закрываться не позже чем за 15 минут до начала игры",
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Switch(checked = isRandomTeams, onCheckedChange = { isRandomTeams = it })
                    Text(
                        text = "Рандом команд по рейтингу",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                OutlinedTextField(
                    value = adminCard,
                    onValueChange = { adminCard = it },
                    label = { Text(text = "Номер карты организатора для игроков") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (!isEditing && !isOwner && !profileLoading) {
                    when {
                        requiresPayment -> {
                            Text(
                                "Комиссия владельцу за публикацию игры",
                                style = MaterialTheme.typography.titleMedium
                            )
                            CardTransferPayment(
                                amountLabel = "К оплате владельцу:",
                                amountText = formatAmount(settings.gameCreationPrice, settings.feeCurrency),
                                cardNumber = settings.cardNumber,
                                recipient = settings.cardHolder,
                                receipt = receipt,
                                enabled = !creationState.isSaving
                            )
                            Text(
                                "Игра появится в списке после того, как владелец проверит чек и подтвердит оплату.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SportMatchColors.Muted
                            )
                        }
                        !settingsState.hasLoaded -> {
                            settingsState.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                            OutlinedButton(onClick = settingsViewModel::loadSettings) {
                                Text("Повторить загрузку реквизитов оплаты")
                            }
                        }
                    }
                }

                profileError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                    OutlinedButton(onClick = profileViewModel::loadUser) { Text("Повторить загрузку профиля") }
                }
                creationState.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

                Button(
                    onClick = {
                        val location = listOf(venueName.trim(), venueAddress.trim(), venueCity.trim())
                            .filter(String::isNotBlank)
                            .joinToString(", ")
                        val newGame = editGame?.copy(
                            sport = selectedSport,
                            title = title.trim(),
                            location = location,
                            venueName = venueName.trim(),
                            venueAddress = venueAddress.trim(),
                            venueCity = venueCity.trim(),
                            matchStartAt = matchDateTime,
                            registrationDeadline = registrationDeadline,
                            maxPlayers = maxPlayers,
                            totalCost = totalCostValue,
                            pricePerSlot = pricePerSlot,
                            adminCardNumber = adminCard.trim(),
                            isRandomTeams = isRandomTeams,
                            currency = currency.trim()
                        ) ?: Game(
                            id = java.util.UUID.randomUUID().toString(),
                            adminId = profile?.id.orEmpty(),
                            adminName = profile?.name.orEmpty(),
                            sport = selectedSport,
                            title = title.trim(),
                            location = location,
                            venueName = venueName.trim(),
                            venueAddress = venueAddress.trim(),
                            venueCity = venueCity.trim(),
                            matchStartAt = matchDateTime,
                            registrationDeadline = registrationDeadline,
                            maxPlayers = maxPlayers,
                            totalCost = totalCostValue,
                            pricePerSlot = pricePerSlot,
                            adminCardNumber = adminCard.trim(),
                            isRandomTeams = isRandomTeams,
                            status = "open",
                            currency = currency.trim()
                        )
                        val file = receipt.toFile()
                        if (isEditing) {
                            viewModel.updateGame(newGame)
                        } else if (requiresPayment && file != null) {
                            viewModel.createGameWithPayment(
                                game = newGame,
                                receiptBytes = file.bytes,
                                receiptContentType = file.contentType,
                                paymentCardNumber = settings.cardNumber,
                                paymentAmount = settings.gameCreationPrice
                            )
                        } else if (!requiresPayment) {
                            viewModel.createGameWithoutPayment(newGame)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = formValid && !profileLoading && profile != null &&
                        (!isEditing && (isOwner || settingsState.hasLoaded) ||
                            isEditing && initializedEditGameId == editGameId) &&
                        (isEditing || !requiresPayment || receipt.isAttached) &&
                        !creationState.isSaving
                ) {
                    if (creationState.isSaving) {
                        CircularProgressIndicator()
                    } else {
                        Text(
                            text = when {
                                isEditing -> "Сохранить изменения"
                                requiresPayment -> "Отправить на проверку владельцу"
                                else -> "Опубликовать игру"
                            }
                        )
                    }
                }
            }
        }
    }
}
