package com.sportmatch.ui.screen

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.font.FontWeight
import android.app.Activity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.sportmatch.ui.viewmodel.AuthViewModel
import com.sportmatch.R
import com.sportmatch.ui.theme.SportMatchColors
import com.sportmatch.BuildConfig
import com.sportmatch.ui.screen.Screen
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException

@Composable
fun AuthScreen(navController: NavHostController) {
    val viewModel: AuthViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var name by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var pinConfirmation by remember { mutableStateOf("") }
    val googleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK || result.data == null) {
            viewModel.showGoogleSignInError()
            return@rememberLauncherForActivityResult
        }
        try {
            val token = GoogleSignIn.getSignedInAccountFromIntent(result.data)
                .getResult(ApiException::class.java).idToken
            if (token.isNullOrBlank()) viewModel.showGoogleSignInError()
            else viewModel.signInWithGoogle(token, name, username)
        } catch (_: ApiException) {
            viewModel.showGoogleSignInError()
        }
    }

    // Навигация после успешного входа
    if (uiState.user != null && uiState.user!!.id.isNotEmpty()) {
        androidx.compose.runtime.LaunchedEffect(uiState.user) {
            navController.navigate(Screen.PROFILE) {
                popUpTo(0) { inclusive = true }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = SportMatchColors.Card),
            shape = MaterialTheme.shapes.large
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_sportmatch_logo),
                    contentDescription = "Логотип SportMatch",
                    modifier = Modifier.size(88.dp)
                )
                Text("SportMatch", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                Text("Вход в аккаунт", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Вход: никнейм и PIN. Для восстановления на другом устройстве привяжите Google в профиле.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SportMatchColors.Muted
                )

                uiState.error?.let { error ->
                    Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.fillMaxWidth())
                }
                uiState.message?.let { message ->
                    Text(message, color = SportMatchColors.EmeraldDark, modifier = Modifier.fillMaxWidth())
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text("Имя") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it.trimStart().take(40) },
                    label = { Text("Никнейм") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { value ->
                        if (value.length <= 8 && value.all(Char::isDigit)) pin = value
                    },
                    label = { Text("PIN — 8 цифр") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = pinConfirmation,
                    onValueChange = { value ->
                        if (value.length <= 8 && value.all(Char::isDigit)) pinConfirmation = value
                    },
                    label = { Text("Повторите PIN для регистрации") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )

                if (uiState.isLoading) CircularProgressIndicator()

                Button(
                    onClick = { viewModel.register(name, username, pin, pinConfirmation) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !uiState.isLoading && name.isNotBlank() && username.isNotBlank() &&
                        pin.length == 8 && pinConfirmation.length == 8
                ) {
                    Text("Регистрация")
                }
                Button(
                    onClick = { viewModel.signInByNickname(username, pin) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !uiState.isLoading && username.isNotBlank() && pin.length == 8
                ) {
                    Text("Войти")
                }
                androidx.compose.material3.OutlinedButton(
                    onClick = {
                        val clientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
                        if (clientId.isBlank() || clientId.contains("YOUR_", ignoreCase = true)) {
                            viewModel.showGoogleSignInUnavailable()
                        } else {
                            val options = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                                .requestIdToken(clientId)
                                .requestEmail()
                                .build()
                            googleLauncher.launch(GoogleSignIn.getClient(context, options).signInIntent)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !uiState.isLoading
                ) {
                    Text("Вход / регистрация через Google")
                }
            }
        }
    }
}