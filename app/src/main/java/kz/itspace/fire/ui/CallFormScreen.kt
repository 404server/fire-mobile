package kz.itspace.fire.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kz.itspace.fire.model.Call
import kz.itspace.fire.model.number
import kz.itspace.fire.model.addressError
import kz.itspace.fire.model.phoneError

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallFormScreen(
    initial: Call?,
    onSave: (address: String, phone: String, description: String) -> Unit,
    onBack: () -> Unit,
) {
    var address by rememberSaveable { mutableStateOf(initial?.address ?: "") }
    var phone by rememberSaveable { mutableStateOf(initial?.callerPhone ?: "") }
    var description by rememberSaveable { mutableStateOf(initial?.description ?: "") }
    var submitted by rememberSaveable { mutableStateOf(false) }
    val found = listOf(addressError(address), phoneError(phone))
    val errors = found.map { it.takeIf { submitted } }

    Scaffold(topBar = { TopAppBar(title = { Text(if (initial == null) "Новый вызов" else "Вызов ${initial.number}") }, navigationIcon = { BackButton(onBack) }) }) { padding ->
        Column(
            modifier = Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text("Адрес *") },
                isError = errors[0] != null,
                supportingText = errors[0]?.let { { Text(it) } },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text("Телефон заявителя") },
                isError = errors[1] != null,
                supportingText = errors[1]?.let { { Text(it) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Описание") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    submitted = true
                    if (found.all { it == null }) onSave(address, phone, description)
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (initial == null) "Создать вызов" else "Сохранить")
            }
        }
    }
}
