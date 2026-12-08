package kz.itspace.fire.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.painterResource
import kz.itspace.fire.R
import kz.itspace.fire.UiState
import kz.itspace.fire.model.Busy
import kz.itspace.fire.model.CallStatus
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kz.itspace.fire.CatalogViewModel
import kz.itspace.fire.model.Brigade
import kz.itspace.fire.model.Station
import kz.itspace.fire.model.Truck

private val tabs = listOf("Бригады", "Части", "Машины")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogScreen(vm: CatalogViewModel, guest: Boolean, onLogin: () -> Unit, onBack: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val brigades by vm.brigades.collectAsStateWithLifecycle()
    val stations by vm.stations.collectAsStateWithLifecycle()
    val trucks by vm.trucks.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val connected by vm.connected.collectAsStateWithLifecycle()
    WhileVisible { vm.listen() }

    val all = (brigades as? UiState.Success)?.data.orEmpty()
    val free = all.count { it.truck != null && it.id !in busy }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (guest) "Пожарные части" else "Справочник") },
                navigationIcon = {
                    if (guest) Image(painterResource(R.drawable.ic_fire), null, Modifier.padding(horizontal = 8.dp))
                    else BackButton(onBack)
                },
                actions = { if (guest) TextButton(onClick = onLogin) { Text("Войти") } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat("$free/${all.size}", "свободно", MaterialTheme.colorScheme.tertiary)
                    Stat("${busy.size}", "на вызовах", if (busy.isEmpty()) MaterialTheme.colorScheme.onSurface else CallStatus.DISPATCHED.color())
                    Stat("${(stations as? UiState.Success)?.data?.size ?: 0}", "частей", MaterialTheme.colorScheme.onSurface)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LiveDot(connected)
                    if (guest) {
                        Text(
                            "Статусы бригад обновляются сами. Очередь вызовов — после входа.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Поиск по части, бригаде, машине") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            PrimaryTabRow(selectedTabIndex = tab, modifier = Modifier.padding(top = 4.dp)) {
                tabs.forEachIndexed { i, title ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(title) })
                }
            }
            val retry = { vm.refresh(force = true) }
            PullToRefreshBox(refreshing, retry, Modifier.fillMaxSize()) {
                when (tab) {
                    0 -> StateContent(brigades, retry, "Бригад нет") { list ->
                        BrigadeList(list.filter { query.matches(it.name, it.station.name, it.station.address, it.truck?.plateNumber, it.truck?.model) }, busy)
                    }
                    1 -> StateContent(stations, retry, "Частей нет") { list ->
                        StationList(list.filter { query.matches(it.name, it.address) })
                    }
                    else -> StateContent(trucks, retry, "Машин нет") { list ->
                        TruckGrid(list.filter { query.matches(it.plateNumber, it.model) })
                    }
                }
            }
        }
    }
}

@Composable
private fun BrigadeList(brigades: List<Brigade>, busy: Map<Long, Busy>) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        brigades.groupBy { it.station }.forEach { (station, group) ->
            item(key = "station-${station.id}") {
                Text(
                    "${station.name.uppercase()} · ${station.address}",
                    Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(group, key = { it.id }) { BrigadeCard(it, busy[it.id]) }
        }
    }
}

/** Карточка в стиле очереди: цветная полоса слева — статус бригады (свободна / выехала / на месте / без машины). */
@Composable
private fun BrigadeCard(brigade: Brigade, busy: Busy?) {
    val truck = brigade.truck
    val stripe = when {
        busy != null -> busy.status.color()
        truck == null -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.tertiary
    }
    Card(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .drawBehind { drawRect(stripe, size = Size(5.dp.toPx(), size.height)) }
                .padding(start = 17.dp, top = 12.dp, end = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(brigade.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                BrigadeStatus(truck != null, busy)
            }
            InfoLine("Состав", "${brigade.crewSize} чел.")
            if (truck != null) {
                InfoLine("Машина", truck.model)
                InfoLine("Номер", truck.plateNumber)
            }
        }
    }
}

@Composable
private fun StationList(stations: List<Station>) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(stations, key = { it.id }) { station ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(station.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(station.address, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun TruckGrid(trucks: List<Truck>) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(160.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(trucks, key = { it.id }) { truck ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(truck.plateNumber, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(truck.model, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        if (truck.waterCapacity > 0) "💧 ${truck.waterCapacity} л" else "Без цистерны",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
        }
    }
}

private fun String.matches(vararg fields: String?) = isBlank() || fields.any { it?.contains(trim(), ignoreCase = true) == true }
