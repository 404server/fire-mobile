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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kz.itspace.fire.DispatchViewModel
import kz.itspace.fire.R
import kz.itspace.fire.model.CallStatus
import kz.itspace.fire.model.active
import kz.itspace.fire.model.available
import kz.itspace.fire.model.brigadeCalls
import kz.itspace.fire.model.busyBrigades
import kz.itspace.fire.model.queue
import kz.itspace.fire.model.title

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DispatchScreen(
    vm: DispatchViewModel,
    onOpenCall: (Long) -> Unit,
    onNewCall: () -> Unit,
    onCatalog: () -> Unit,
    onProfile: () -> Unit,
) {
    val state by vm.calls.collectAsStateWithLifecycle()
    val brigades by vm.brigades.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val connected by vm.connected.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var showDone by rememberSaveable { mutableStateOf(false) }
    var pickFor by rememberSaveable { mutableStateOf<Long?>(null) }
    WhileVisible { vm.listen() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Вызовы")
                        LiveDot(connected)
                    }
                },
                navigationIcon = { Image(painterResource(R.drawable.ic_fire), null, Modifier.padding(horizontal = 8.dp)) },
                actions = {
                    TextButton(onClick = onCatalog) { Text("Справочник") }
                    TextButton(onClick = onProfile) { Text("Профиль") }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onNewCall) { Text("+ Новый вызов") }
        },
    ) { padding ->
        PullToRefreshBox(refreshing, { vm.refresh(force = true) }, Modifier.fillMaxSize().padding(padding)) {
            StateContent(state, { vm.refresh(force = true) }, emptyText = null) { calls ->
                val visible = remember(calls, query, showDone) { calls.queue(query, showDone) }
                val busy = remember(calls) { calls.busyBrigades() }
                val free = remember(brigades, busy) { brigades.available(busy) }
                val waiting = calls.count { it.status == CallStatus.NEW }
                val onCall = remember(calls) { calls.brigadeCalls() }

                calls.firstOrNull { it.id == pickFor }?.let { call ->
                    BrigadePicker(call, calls, brigades, onDismiss = { pickFor = null }) {
                        vm.assign(call, it)
                        pickFor = null
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Stat("$waiting", "ждут", if (waiting > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                                Stat("${busy.size}", "в работе", MaterialTheme.colorScheme.onSurface)
                                Stat("${free.size}/${brigades.size}", "свободно", MaterialTheme.colorScheme.tertiary)
                            }
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                brigades.forEach { brigade ->
                                    val suffix = onCall[brigade.id]?.let { " · #$it" } ?: if (brigade.truck == null) " · без машины" else ""
                                    Pill(
                                        "🚒 ${brigade.title}$suffix",
                                        if (brigade in free) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline,
                                    )
                                }
                            }
                        }
                    }
                    item {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            label = { Text("Поиск по адресу или описанию") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        FilterChip(selected = showDone, onClick = { showDone = !showDone }, label = { Text("Показать завершённые") })
                    }
                    if (visible.isEmpty()) {
                        item {
                            Text(
                                when {
                                    calls.isEmpty() -> "Вызовов пока нет. Нажмите «+ Новый вызов», чтобы принять первый."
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
                        "В работе" to visible.filter { it.active },
                        "Завершённые" to visible.filter { it.status == CallStatus.CLOSED },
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
                        items(group, key = { it.id }) { call ->
                            CallCard(call, now, onClick = { onOpenCall(call.id) }) {
                                if (call.pending) return@CallCard
                                when (call.status) {
                                    CallStatus.NEW -> {
                                        if (free.isEmpty()) Text("Нет свободных бригад", color = MaterialTheme.colorScheme.error)
                                        else FilledTonalButton(onClick = { pickFor = call.id }) { Text("🚒 Назначить бригаду") }
                                    }
                                    CallStatus.DISPATCHED -> {
                                        Button(onClick = { vm.arrive(call.id) }) { Text("Прибыли") }
                                        OutlinedButton(onClick = { vm.recall(call) }) { Text("Отозвать") }
                                    }
                                    CallStatus.ON_SCENE -> Button(onClick = { vm.finish(call.id) }) { Text("Завершить") }
                                    CallStatus.CLOSED -> {}
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
