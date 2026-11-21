package kz.itspace.fire.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kz.itspace.fire.model.Alarm
import kz.itspace.fire.model.Incident
import kz.itspace.fire.model.addressError
import kz.itspace.fire.model.countError
import kz.itspace.fire.model.phoneError

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallFormScreen(
    initial: Alarm?, // null — новый вызов, иначе редактирование
    onSave: (address: String, incident: Incident, phone: String, note: String) -> Unit,
    onBack: () -> Unit,
) {
    val was = initial?.incident
    var type by rememberSaveable { mutableIntStateOf(if (was is Incident.Accident) 1 else if (was is Incident.Medical) 2 else 0) }
    var address by rememberSaveable { mutableStateOf(initial?.address ?: "") }
    var phone by rememberSaveable { mutableStateOf(initial?.phone ?: "") }
    var count by rememberSaveable { mutableStateOf(((was as? Incident.Fire)?.floor ?: (was as? Incident.Accident)?.injured ?: 1).toString()) }
    var critical by rememberSaveable { mutableStateOf((was as? Incident.Medical)?.critical ?: false) }
    var note by rememberSaveable { mutableStateOf(initial?.note ?: "") }
    var submitted by rememberSaveable { mutableStateOf(false) } // ошибки показываем после первой попытки сохранить
    val found = listOf(addressError(address), phoneError(phone), if (type == 2) null else countError(count, isFloor = type == 0))
    val errors = found.map { it.takeIf { submitted } }
    val types = listOf("🔥 Пожар", "🚗 ДТП", "🚑 Медицина")

    Scaffold(topBar = { TopAppBar(title = { Text(if (initial == null) "Новый вызов" else "Вызов #${initial.id}") }, navigationIcon = { BackButton(onBack) }) }) { padding ->
        Column(
            modifier = Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                types.forEachIndexed { index, label ->
                    FilterChip(selected = type == index, onClick = { type = index }, enabled = initial?.unit == null, label = { Text(label) })
                }
            }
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
            if (type == 2) {
                Row(
                    modifier = Modifier.toggleable(critical, role = Role.Switch, onValueChange = { critical = it }),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Switch(checked = critical, onCheckedChange = null)
                    Text("Критическое состояние")
                }
            } else {
                OutlinedTextField(
                    value = count,
                    onValueChange = { count = it.filter(Char::isDigit).take(3) },
                    label = { Text(if (type == 0) "Этаж" else "Пострадавших") },
                    isError = errors[2] != null,
                    supportingText = errors[2]?.let { { Text(it) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Комментарий") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    submitted = true
                    if (found.any { it != null }) return@Button
                    val n = count.toIntOrNull() ?: 1
                    val incident = when (type) {
                        0 -> Incident.Fire(floor = n)
                        1 -> Incident.Accident(injured = n)
                        else -> Incident.Medical(critical)
                    }
                    onSave(address, incident, phone, note)
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (initial == null) "Создать вызов" else "Сохранить")
            }
        }
    }
}
