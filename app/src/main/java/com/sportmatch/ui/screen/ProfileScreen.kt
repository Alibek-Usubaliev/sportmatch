package com.sportmatch.ui.screen

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.filled.ArrowBack
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.sportmatch.R
import com.sportmatch.ui.component.CurrencyField
import com.sportmatch.ui.theme.SportMatchColors
import com.sportmatch.ui.theme.SportMatchTheme
import com.sportmatch.ui.viewmodel.AppSettingsViewModel
import com.sportmatch.ui.viewmodel.AuthViewModel
import com.sportmatch.ui.viewmodel.ProfileViewModel
import com.sportmatch.ui.screen.Screen

@Composable
fun ProfileScreen(navController: NavHostController) {
    val viewModel: ProfileViewModel = hiltViewModel()
    val authViewModel: AuthViewModel = hiltViewModel()
    val authState by authViewModel.uiState.collectAsState()
    val user by viewModel.user.collectAsState()
    val profileLoading by viewModel.isLoading.collectAsState()
    val profileError by viewModel.error.collectAsState()
    val isSaving by viewModel.isSaving.collectAsState()
    val profileSaved by viewModel.saved.collectAsState()
    val settingsViewModel: AppSettingsViewModel = hiltViewModel()
    val settingsState by settingsViewModel.uiState.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var signOutRequested by remember { mutableStateOf(false) }
    var loginPin by remember { mutableStateOf("") }
    var loginPinConfirmation by remember { mutableStateOf("") }

    var name by remember { mutableStateOf(user?.name.orEmpty()) }
    var age by remember { mutableStateOf(user?.age?.toString().orEmpty()) }
    var phone by remember { mutableStateOf(user?.phone.orEmpty()) }
    var playerPosition by remember { mutableStateOf(user?.playerPosition.orEmpty()) }
    var ownerCardNumber by remember { mutableStateOf("") }
    var ownerCardHolder by remember { mutableStateOf("") }
    var ownerCreationPrice by remember { mutableStateOf("") }
    var ownerFeeCurrency by remember { mutableStateOf("") }
    var ownerCurrency by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        viewModel.loadUser()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                authViewModel.refreshAuthMethods()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(user) {
        user?.let {
            name = it.name.orEmpty()
            age = it.age?.toString().orEmpty()
            phone = it.phone.orEmpty()
            playerPosition = it.playerPosition.orEmpty()
        }
    }

    LaunchedEffect(profileSaved) {
        if (profileSaved) {
            Toast.makeText(context, "Профиль сохранён", Toast.LENGTH_SHORT).show()
            viewModel.consumeSaved()
        }
    }

    LaunchedEffect(user?.isOwner) {
        if (user?.isOwner == true) settingsViewModel.loadSettings()
    }

    LaunchedEffect(authState.user, authState.isLoading, signOutRequested) {
        if (signOutRequested && !authState.isLoading && authState.user == null && authState.error == null) {
            navController.navigate(Screen.GAMES) {
                popUpTo(0) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(settingsState.hasLoaded) {
        if (settingsState.hasLoaded) {
            ownerCardNumber = settingsState.settings.cardNumber
            ownerCardHolder = settingsState.settings.cardHolder
            ownerCreationPrice = settingsState.settings.gameCreationPrice.toString()
            ownerFeeCurrency = settingsState.settings.feeCurrency
            ownerCurrency = settingsState.settings.currency
        }
    }

    LaunchedEffect(settingsState.saved) {
        if (settingsState.saved) {
            Toast.makeText(context, "Настройки оплаты сохранены", Toast.LENGTH_SHORT).show()
            settingsViewModel.consumeSaved()
        }
    }

    if (user == null) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when {
                    profileLoading || authState.isLoading -> {
                        androidx.compose.material3.CircularProgressIndicator()
                        Text("Загружаем профиль…")
                    }
                    profileError != null -> {
                        Text(profileError.orEmpty(), color = MaterialTheme.colorScheme.error)
                        Button(onClick = viewModel::loadUser) { Text("Повторить") }
                    }
                    authState.user != null -> {
                        Text(
                            "Сессия восстановлена, но профиль пока не загрузился.",
                            color = MaterialTheme.colorScheme.error
                        )
                        Button(onClick = viewModel::loadUser) { Text("Загрузить профиль") }
                    }
                    else -> {
                        Text("Войдите, чтобы открыть профиль.")
                        Button(onClick = { navController.navigate(Screen.AUTH) }) {
                            Text("Войти / зарегистрироваться")
                        }
                    }
                }
            }
        }
        return
    }

    val ageValue = age.trim().toIntOrNull()
    val isFormValid = name.isNotBlank() && ageValue != null && ageValue in 1..120
    val formHint = when {
        name.isBlank() -> "Укажите имя"
        ageValue == null || ageValue !in 1..120 -> "Укажите возраст от 1 до 120"
        else -> null
    }

    SportMatchTheme {
        Scaffold { padding ->
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                (profileError ?: authState.error)?.let { error ->
                    Text(error, color = MaterialTheme.colorScheme.error)
                }
                authState.message?.let { message ->
                    Text(message, color = SportMatchColors.EmeraldDark)
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = SportMatchColors.Card)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Режим аккаунта", fontWeight = FontWeight.Bold)
                            }
                            Surface(
                                color = if (user?.isOwner == true) Color(0xFFECFDF5) else Color(0xFFFFFBEB),
                                shape = CircleShape
                            ) {
                                Text(
                                    if (user?.isOwner == true) "👑 Владелец" else "⚽ Игрок (обычный)",
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    color = if (user?.isOwner == true) SportMatchColors.EmeraldDark else Color(0xFF92400E),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Text(
                            if (user?.isOwner == true) "Управляйте играми и турнирами в роли владельца."
                            else "Обычный игрок оплачивает комиссию владельцу при создании игры и может заявить команду в турнир.",
                            color = SportMatchColors.Muted
                        )
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = SportMatchColors.Card)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Surface(color = SportMatchColors.Emerald, shape = RoundedCornerShape(18.dp)) {
                                Text(
                                    name.trim().firstOrNull()?.uppercase() ?: "S",
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                                    color = Color.White,
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            Column {
                                Text(
                                    name.ifBlank { "Игрок SportMatch" },
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    (user?.email ?: authState.user?.email)
                                        ?.takeUnless { it.endsWith("@login.sportmatch.invalid", ignoreCase = true) }
                                        ?: "Email не указан",
                                    color = SportMatchColors.Muted
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        stringResource(R.string.profile_user_id, user?.readableId.orEmpty()),
                                        modifier = Modifier.weight(1f),
                                        color = SportMatchColors.Muted,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            val clipboard = context.getSystemService(ClipboardManager::class.java)
                                            if (clipboard == null) {
                                                Toast.makeText(
                                                    context,
                                                    "Буфер обмена недоступен.",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                                return@OutlinedButton
                                            }
                                            val readableId = user?.readableId
                                                ?.takeIf { it.isNotBlank() && it != "ID не назначен" }
                                            if (readableId == null) {
                                                Toast.makeText(
                                                    context,
                                                    "ID профиля пока не назначен.",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                                return@OutlinedButton
                                            }
                                            clipboard.setPrimaryClip(
                                                ClipData.newPlainText(
                                                    "ID пользователя",
                                                    readableId
                                                )
                                            )
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.user_id_copied),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    ) {
                                        Text(stringResource(R.string.copy_user_id))
                                    }
                                }
                                Surface(color = Color(0xFFECFDF5), shape = CircleShape) {
                                    Text(
                                        "🔒 Сессия сохранена на устройстве",
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                        color = SportMatchColors.EmeraldDark,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ProfileField("Имя", name, Modifier.weight(1f)) { name = it.take(60) }
                            ProfileField(
                                "Возраст",
                                age,
                                Modifier.weight(1f),
                                KeyboardType.Number
                            ) { value -> if (value.length <= 3 && value.all(Char::isDigit)) age = value }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ProfileField("Телефон", phone, Modifier.weight(1f), KeyboardType.Phone) {
                                phone = it.take(32)
                            }
                            ProfileField("Позиция / уровень", playerPosition, Modifier.weight(1f)) {
                                playerPosition = it.take(64)
                            }
                        }
                        user?.let { profile ->
                            Surface(color = Color(0xFFF1F5F9), shape = RoundedCornerShape(24.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Рейтинг:", color = SportMatchColors.Muted, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "★ ${"%.1f".format(profile.rating ?: 5.0)} / 10.0",
                                        color = SportMatchColors.EmeraldDark,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                        formHint?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        Button(
                            onClick = {
                                viewModel.updateProfile(
                                    name.trim(),
                                    ageValue ?: return@Button,
                                    phone.trim().ifEmpty { null },
                                    playerPosition.trim().ifEmpty { null }
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = isFormValid && !isSaving
                        ) {
                            Text(text = if (isSaving) "Сохранение…" else "Сохранить профиль")
                        }
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = SportMatchColors.Card)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Способы входа и восстановления", fontWeight = FontWeight.Bold)
                        Text(
                            if (authState.hasNicknamePin) {
                                "Вход по никнейму и PIN настроен."
                            } else {
                                "Настройте PIN, чтобы входить по никнейму на другом устройстве. PIN не сохраняется в профиле."
                            },
                            color = SportMatchColors.Muted
                        )
                        if (!authState.hasNicknamePin) {
                            OutlinedTextField(
                                value = loginPin,
                                onValueChange = { value ->
                                    if (value.length <= 8 && value.all(Char::isDigit)) loginPin = value
                                },
                                label = { Text("Новый PIN — 8 цифр") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = loginPinConfirmation,
                                onValueChange = { value ->
                                    if (value.length <= 8 && value.all(Char::isDigit)) {
                                        loginPinConfirmation = value
                                    }
                                },
                                label = { Text("Повторите PIN") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    authViewModel.setNicknamePin(
                                        user?.nickname.orEmpty(),
                                        loginPin,
                                        loginPinConfirmation
                                    )
                                },
                                enabled = !authState.isLoading && loginPin.length == 8 &&
                                    loginPinConfirmation.length == 8 && !user?.nickname.isNullOrBlank(),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (authState.isLoading) "Сохранение…" else "Включить вход по PIN")
                            }
                        }
                        if (authState.hasGoogleIdentity) {
                            Text("Google привязан к этому профилю.", color = SportMatchColors.EmeraldDark)
                        } else {
                            OutlinedButton(
                                onClick = authViewModel::linkGoogleIdentity,
                                enabled = !authState.isLoading,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (authState.isLoading) "Открываем Google…" else "Привязать Google")
                            }
                            Text(
                                "После привязки используйте тот же Google-аккаунт для входа с другого устройства.",
                                color = SportMatchColors.Muted,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                if (user?.isOwner == true) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(28.dp),
                        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = SportMatchColors.Card)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                            Surface(color = Color(0xFFECFDF5), shape = CircleShape) {
                                Text(
                                    "НАСТРОЙКИ ВЛАДЕЛЬЦА",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    color = SportMatchColors.EmeraldDark,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                "Реквизиты и стоимость создания игры",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                            OutlinedTextField(
                                value = ownerCardNumber,
                                onValueChange = { ownerCardNumber = it },
                                label = { Text("Номер карты владельца") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = ownerCardHolder,
                                onValueChange = { ownerCardHolder = it },
                                label = { Text("Получатель (имя на карте)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                            )
                            OutlinedTextField(
                                value = ownerCreationPrice,
                                onValueChange = { input ->
                                    if (input.matches(Regex("^\\d*(\\.\\d{0,2})?$"))) {
                                        ownerCreationPrice = input
                                    }
                                },
                                label = { Text("Комиссия за создание игры") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                            )
                            CurrencyField(
                                value = ownerFeeCurrency,
                                onValueChange = { ownerFeeCurrency = it },
                                label = "Валюта комиссии",
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                            )
                            CurrencyField(
                                value = ownerCurrency,
                                onValueChange = { ownerCurrency = it },
                                label = "Валюта турниров (взнос и призовой фонд)",
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                            )
                            settingsState.error?.let { error ->
                                Text(error, color = MaterialTheme.colorScheme.error)
                            }
                            Button(
                                onClick = {
                                    val price = ownerCreationPrice.toDoubleOrNull()
                                    if (price == null) {
                                        Toast.makeText(context, "Укажите корректную комиссию", Toast.LENGTH_SHORT).show()
                                    } else {
                                        settingsViewModel.saveSettings(
                                            settingsState.settings.copy(
                                                cardNumber = ownerCardNumber,
                                                cardHolder = ownerCardHolder,
                                                gameCreationPrice = price,
                                                feeCurrency = ownerFeeCurrency,
                                                currency = ownerCurrency
                                            )
                                        )
                                    }
                                },
                                enabled = !settingsState.isSaving && ownerCardNumber.isNotBlank() &&
                                    ownerFeeCurrency.isNotBlank() && ownerCurrency.isNotBlank(),
                                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = SportMatchColors.Ink)
                            ) {
                                Text(if (settingsState.isSaving) "Сохранение…" else "Сохранить настройки")
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        signOutRequested = true
                        authViewModel.signOut()
                    },
                    enabled = !authState.isLoading,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                ) {
                    Text(
                        text = if (authState.isLoading && signOutRequested) "Выход…" else "Выйти из аккаунта",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    onValueChange: (String) -> Unit
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, color = SportMatchColors.Muted, fontWeight = FontWeight.SemiBold)
        TextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = SportMatchColors.Input,
                unfocusedContainerColor = SportMatchColors.Input,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}