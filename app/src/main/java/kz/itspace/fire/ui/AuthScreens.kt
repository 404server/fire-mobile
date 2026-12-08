package kz.itspace.fire.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kz.itspace.fire.AuthViewModel
import kz.itspace.fire.UiState
import kz.itspace.fire.model.passwordError
import kz.itspace.fire.model.usernameError

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(vm: AuthViewModel, onGuest: () -> Unit) {
    val form by vm.form.collectAsStateWithLifecycle()
    var signUp by rememberSaveable { mutableStateOf(false) }
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var repeat by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable { mutableStateOf(false) }
    val found = listOf(
        usernameError(username),
        passwordError(password),
        if (signUp && repeat != password) "Пароли не совпадают" else null,
    )
    val errors = found.map { it.takeIf { submitted } }

    Scaffold(topBar = { TopAppBar(title = { Text(if (signUp) "Регистрация" else "Вход для диспетчера") }) }) { padding ->
        Column(
            modifier = Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "После входа доступны очередь вызовов, назначение бригад, уведомления о новых вызовах и работа без сети.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Логин") },
                isError = errors[0] != null,
                supportingText = errors[0]?.let { { Text(it) } },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Пароль") },
                isError = errors[1] != null,
                supportingText = errors[1]?.let { { Text(it) } },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            if (signUp) {
                OutlinedTextField(
                    value = repeat,
                    onValueChange = { repeat = it },
                    label = { Text("Повторите пароль") },
                    isError = errors[2] != null,
                    supportingText = errors[2]?.let { { Text(it) } },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            form.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                onClick = {
                    submitted = true
                    if (found.all { it == null }) vm.submit(username, password, signUp)
                },
                enabled = !form.loading,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (form.loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Text(if (signUp) "Зарегистрироваться" else "Войти")
            }
            TextButton(onClick = { signUp = !signUp; submitted = false }, modifier = Modifier.fillMaxWidth()) {
                Text(if (signUp) "Уже есть аккаунт? Войти" else "Нет аккаунта? Зарегистрироваться")
            }
            OutlinedButton(onClick = onGuest, modifier = Modifier.fillMaxWidth()) { Text("Продолжить как гость") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(vm: AuthViewModel, onBack: () -> Unit) {
    val state by vm.profile.collectAsStateWithLifecycle()
    var confirmLogout by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.loadProfile() }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Выйти из аккаунта?") },
            text = { Text("Кэш вызовов на устройстве будет очищен, фоновая синхронизация остановлена.") },
            confirmButton = { TextButton(onClick = { confirmLogout = false; vm.logout() }) { Text("Выйти", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Отмена") } },
        )
    }

    Scaffold(topBar = { TopAppBar(title = { Text("Профиль") }, navigationIcon = { BackButton(onBack) }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.fillMaxWidth().weight(1f, fill = false), contentAlignment = Alignment.Center) {
                when (val s = state) {
                    UiState.Loading -> CircularProgressIndicator(Modifier.padding(24.dp))
                    is UiState.Error -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Не удалось загрузить профиль", style = MaterialTheme.typography.titleMedium)
                        Text(s.message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                        Button(onClick = vm::loadProfile) { Text("Повторить") }
                    }
                    is UiState.Success -> Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(s.data.username, style = MaterialTheme.typography.headlineSmall)
                            InfoLine("ID", "${s.data.id}")
                            InfoLine("Роль", s.data.roleTitle)
                            InfoLine("Права", s.data.privileges.joinToString("\n").ifEmpty { "—" })
                            if (!s.data.canDelete) {
                                Text(
                                    "Удаление вызовов доступно только администратору.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            OutlinedButton(onClick = { confirmLogout = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Выйти", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
