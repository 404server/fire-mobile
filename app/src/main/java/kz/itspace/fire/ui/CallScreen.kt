package kz.itspace.fire.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kz.itspace.fire.DispatchViewModel
import kz.itspace.fire.UiState
import kz.itspace.fire.data.CallStatusDto
import kz.itspace.fire.model.available
import kz.itspace.fire.model.busyBrigades
import kz.itspace.fire.model.createdMillis
import kz.itspace.fire.model.formatElapsed
import kz.itspace.fire.model.title

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallScreen(vm: DispatchViewModel, id: Long, onEdit: () -> Unit, onBack: () -> Unit) {
    val state by vm.calls.collectAsStateWithLifecycle()
    val brigades by vm.brigades.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val calls = (state as? UiState.Success)?.data.orEmpty()
    val call = calls.firstOrNull { it.id == id }
    val free = remember(calls, brigades) { brigades.available(calls.busyBrigades()) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current

    if (picking && call != null) {
        BrigadePicker(call, calls, brigades, onDismiss = { picking = false }) {
            vm.assign(call, it)
            picking = false
        }
    }
    val addBrigade = @Composable {
        OutlinedButton(onClick = { picking = true }, enabled = free.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
            Text(if (free.isEmpty()) "Нет свободных бригад" else "+ Добавить бригаду")
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Удалить вызов #$id?") },
            text = { Text("Вызов будет удалён с сервера без возможности восстановления.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; vm.delete(id); onBack() }) {
                    Text("Удалить", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена") } },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Вызов #$id") },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    if (call != null) {
                        TextButton(onClick = onEdit) { Text("Изменить") }
                        TextButton(onClick = { confirmDelete = true }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                    }
                },
            )
        },
    ) { padding ->
        if (call == null) {
            Text("Вызов не найден", Modifier.padding(padding).padding(16.dp))
            return@Scaffold
        }
        val phone = call.callerPhone.orEmpty()
        Column(
            modifier = Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(call.address, style = MaterialTheme.typography.titleLarge)
                    call.description?.takeIf { it.isNotBlank() }?.let { Text(it) }
                    StatusSteps(call.status)
                    InfoLine("Телефон", phone.ifBlank { "—" })
                    InfoLine(
                        "Принят",
                        "${DateFormat.format("dd.MM HH:mm", call.createdMillis)} (${formatElapsed(now - call.createdMillis)} назад)",
                    )
                    InfoLine("Бригады", call.brigades.joinToString("\n") { it.title }.ifEmpty { "не назначены" })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { context.open(Intent.ACTION_DIAL, "tel:" + phone.filter { it.isDigit() || it == '+' }) },
                    enabled = phone.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) { Text("📞 Позвонить") }
                OutlinedButton(
                    onClick = { context.open(Intent.ACTION_VIEW, "geo:0,0?q=" + Uri.encode(call.address)) },
                    modifier = Modifier.weight(1f),
                ) { Text("🗺 Маршрут") }
            }
            when (call.status) {
                CallStatusDto.NEW -> Button(onClick = { picking = true }, enabled = free.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                    Text(if (free.isEmpty()) "Нет свободных бригад" else "🚒 Назначить бригады · свободно ${free.size}")
                }
                CallStatusDto.DISPATCHED -> {
                    Button(onClick = { vm.arrive(call.id) }, Modifier.fillMaxWidth()) { Text("Прибыли на место") }
                    addBrigade()
                    OutlinedButton(onClick = { vm.recall(call) }, Modifier.fillMaxWidth()) { Text("Отозвать бригады") }
                }
                CallStatusDto.ON_SCENE -> {
                    Button(onClick = { vm.finish(call.id) }, Modifier.fillMaxWidth()) { Text("Завершить вызов") }
                    addBrigade()
                }
                CallStatusDto.CLOSED -> {}
            }
        }
    }
}

private fun Context.open(action: String, uri: String) {
    runCatching { startActivity(Intent(action, uri.toUri())) }
        .onFailure { Toast.makeText(this, "Нет приложения для этого действия", Toast.LENGTH_SHORT).show() }
}
