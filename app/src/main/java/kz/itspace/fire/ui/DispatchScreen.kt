package kz.itspace.fire.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kz.itspace.fire.DispatchViewModel
import kz.itspace.fire.R
import kz.itspace.fire.model.CallStatus
import kz.itspace.fire.model.busyUnits
import kz.itspace.fire.model.queue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DispatchScreen(vm: DispatchViewModel, onOpenCall: (Int) -> Unit, onNewCall: () -> Unit) {
    val alarms by vm.alarms.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var showDone by rememberSaveable { mutableStateOf(false) }

    val visible = remember(alarms, query, showDone) { alarms.queue(query, showDone) }
    val busy = remember(alarms) { alarms.busyUnits() }
    val waiting = alarms.count { it.status == CallStatus.NEW }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Диспетчерская 112") },
                navigationIcon = { Image(painterResource(R.drawable.ic_fire), null, Modifier.padding(horizontal = 8.dp)) },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onNewCall) { Text("+ Новый вызов") }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Stat("$waiting", "ждут", if (waiting > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                        Stat("${busy.size}", "в работе", MaterialTheme.colorScheme.onSurface)
                        Stat("${vm.units.size - busy.size}/${vm.units.size}", "свободно", MaterialTheme.colorScheme.tertiary)
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        vm.units.forEach { unit ->
                            val call = alarms.firstOrNull { it.inProgress && it.unit == unit.callSign }
                            Pill(
                                "${unit.emoji} ${unit.callSign}" + (call?.let { " · #${it.id}" } ?: ""),
                                if (call == null) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline,
                            )
                        }
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Поиск по адресу или типу") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                FilterChip(selected = showDone, onClick = { showDone = !showDone }, label = { Text("Показать завершённые") })
            }
            if (visible.isEmpty()) {
                item {
                    Text(
                        when {
                            alarms.isEmpty() -> "Вызовов пока нет. Нажмите «+ Новый вызов», чтобы принять первый."
                            query.isNotBlank() -> "По запросу «$query» ничего не найдено"
                            else -> "Активных вызовов нет. Включите «Показать завершённые», чтобы увидеть архив."
                        },
                        Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            listOf(
                "Ожидают бригаду" to visible.filter { it.status == CallStatus.NEW },
                "В работе" to visible.filter { it.inProgress },
                "Завершённые" to visible.filter { it.status == CallStatus.DONE },
            ).forEach { (title, group) ->
                if (group.isEmpty()) return@forEach
                item(key = title) {
                    Text(
                        "${title.uppercase()} · ${group.size}",
                        Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(group, key = { it.id }) { alarm ->
                    AlarmCard(alarm, now, onClick = { onOpenCall(alarm.id) }) {
                        when (alarm.status) {
                            CallStatus.NEW -> {
                                val free = vm.units.filter { it.canHandle(alarm.incident) && it.callSign !in busy }
                                if (free.isEmpty()) Text("Нет свободных бригад для этого вызова", color = MaterialTheme.colorScheme.error)
                                free.forEach { unit ->
                                    FilledTonalButton(onClick = { vm.assign(alarm.id, unit) }, contentPadding = PaddingValues(horizontal = 14.dp)) { Text("${unit.emoji} ${unit.callSign}") }
                                }
                            }
                            CallStatus.EN_ROUTE -> {
                                Button(onClick = { vm.arrive(alarm.id) }) { Text("Прибыли") }
                                OutlinedButton(onClick = { vm.recall(alarm.id) }) { Text("Отозвать") }
                            }
                            CallStatus.ON_SITE -> Button(onClick = { vm.finish(alarm.id) }) { Text("Завершить") }
                            CallStatus.DONE -> {}
                        }
                    }
                }
            }
        }
    }
}
