package kz.itspace.fire.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kz.itspace.fire.CatalogViewModel
import kz.itspace.fire.data.BrigadeDto
import kz.itspace.fire.data.StationDto
import kz.itspace.fire.data.TruckDto

private val tabs = listOf("Бригады", "Части", "Машины")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogScreen(vm: CatalogViewModel, onBack: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val brigades by vm.brigades.collectAsStateWithLifecycle()
    val stations by vm.stations.collectAsStateWithLifecycle()
    val trucks by vm.trucks.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Справочник") },
                navigationIcon = { BackButton(onBack) },
                actions = { TextButton(onClick = vm::refresh) { Text("Обновить") } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            PrimaryTabRow(selectedTabIndex = tab) {
                tabs.forEachIndexed { i, title ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(title) })
                }
            }
            when (tab) {
                0 -> StateContent(brigades, vm::refresh, "Бригад нет") { BrigadeList(it) }
                1 -> StateContent(stations, vm::refresh, "Частей нет") { StationList(it) }
                else -> StateContent(trucks, vm::refresh, "Машин нет") { TruckGrid(it) }
            }
        }
    }
}

@Composable
private fun BrigadeList(brigades: List<BrigadeDto>) {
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
            items(group, key = { it.id }) { BrigadeCard(it) }
        }
    }
}

@Composable
private fun BrigadeCard(brigade: BrigadeDto) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(brigade.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            InfoLine("Состав", "${brigade.crewSize} чел.")
            val truck = brigade.truck
            if (truck == null) {
                Pill("Без машины", MaterialTheme.colorScheme.error)
            } else {
                InfoLine("Машина", truck.model)
                InfoLine("Номер", truck.plateNumber)
            }
        }
    }
}

@Composable
private fun StationList(stations: List<StationDto>) {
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
private fun TruckGrid(trucks: List<TruckDto>) {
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
