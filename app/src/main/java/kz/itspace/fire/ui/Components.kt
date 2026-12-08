package kz.itspace.fire.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import kz.itspace.fire.model.Brigade
import kz.itspace.fire.model.brigadeCalls
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kz.itspace.fire.R
import kz.itspace.fire.UiState
import kz.itspace.fire.model.Call
import kz.itspace.fire.model.number
import kz.itspace.fire.model.CallStatus
import kz.itspace.fire.model.formatElapsed
import kz.itspace.fire.model.title

@Composable
fun CallStatus.color(): Color = when (this) {
    CallStatus.NEW -> MaterialTheme.colorScheme.error
    CallStatus.DISPATCHED -> MaterialTheme.colorScheme.secondary
    CallStatus.ON_SCENE -> MaterialTheme.colorScheme.primary
    CallStatus.CLOSED -> MaterialTheme.colorScheme.tertiary
}

@Composable
fun Pill(text: String, color: Color) {
    Surface(color = color.copy(alpha = 0.15f), contentColor = color, shape = CircleShape) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelLarge)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CallCard(call: Call, now: Long, onClick: () -> Unit, actions: @Composable () -> Unit = {}) {
    val color = call.status.color()
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .drawBehind { drawRect(color, size = Size(5.dp.toPx(), size.height)) }
                .padding(start = 17.dp, top = 12.dp, end = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${call.number} · ${call.status.label}",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge,
                    color = color,
                )
                if (call.status != CallStatus.CLOSED) {
                    Text(
                        formatElapsed(now - call.createdMillis),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (call.status == CallStatus.NEW) color else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            Text(call.address, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (call.pending) Pill("⏳ Ожидает отправки на сервер", MaterialTheme.colorScheme.secondary)
            call.description?.takeIf { it.isNotBlank() }?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (call.brigades.isNotEmpty()) {
                Text("🚒 " + call.brigades.joinToString { it.title }, style = MaterialTheme.typography.bodyMedium, color = color)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
        }
    }
}

@Composable
fun StatusSteps(status: CallStatus) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        CallStatus.entries.forEach { step ->
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    Modifier.fillMaxWidth().height(4.dp)
                        .background(if (step <= status) status.color() else MaterialTheme.colorScheme.outlineVariant, CircleShape),
                )
                Text(
                    step.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (step == status) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrigadePicker(
    call: Call,
    calls: List<Call>,
    brigades: List<Brigade>,
    onDismiss: () -> Unit,
    onConfirm: (List<Brigade>) -> Unit,
) {
    val onCall = remember(calls) { calls.brigadeCalls() }
    val options = remember(call, brigades, onCall) {
        brigades
            .filter { b -> call.brigades.none { it.id == b.id } }
            .sortedBy { if (it.truck == null) 2 else if (it.id in onCall) 1 else 0 }
    }
    var picked by remember { mutableStateOf(setOf<Long>()) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text(if (call.brigades.isEmpty()) "Назначить бригады" else "Добавить бригаду", style = MaterialTheme.typography.titleLarge)
            Text("#${call.id} · ${call.address}", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(options, key = { it.id }) { brigade ->
                val truck = brigade.truck
                val busyOn = onCall[brigade.id]
                val enabled = truck != null && busyOn == null
                val checked = brigade.id in picked
                ListItem(
                    headlineContent = { Text(brigade.title, fontWeight = FontWeight.SemiBold) },
                    supportingContent = {
                        Text(
                            when {
                                busyOn != null -> "на вызове #$busyOn"
                                truck == null -> "без машины"
                                else -> listOf(
                                    truck.model,
                                    if (truck.waterCapacity > 0) "💧 ${truck.waterCapacity} л" else "без цистерны",
                                    "${brigade.crewSize} чел.",
                                ).joinToString(" · ")
                            },
                        )
                    },
                    leadingContent = { Checkbox(checked = checked, onCheckedChange = null, enabled = enabled) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier
                        .toggleable(checked, enabled = enabled, role = Role.Checkbox) {
                            picked = if (it) picked + brigade.id else picked - brigade.id
                        }
                        .alpha(if (enabled) 1f else 0.45f),
                )
            }
        }
        Button(
            onClick = { onConfirm(options.filter { it.id in picked }) },
            enabled = picked.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) {
            Text(if (picked.isEmpty()) "Выберите бригаду" else "🚒 Отправить (${picked.size})")
        }
    }
}

@Composable
fun <T> StateContent(state: UiState<List<T>>, onRetry: () -> Unit, emptyText: String?, content: @Composable (List<T>) -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when (state) {
            UiState.Loading -> CircularProgressIndicator()
            is UiState.Error -> Column(
                Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Не удалось загрузить данные", style = MaterialTheme.typography.titleMedium)
                Text(state.message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                Button(onClick = onRetry) { Text("Повторить") }
            }
            is UiState.Success -> if (emptyText != null && state.data.isEmpty()) {
                Text(emptyText, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                content(state.data)
            }
        }
    }
}

@Composable
fun RowScope.Stat(value: String, label: String, color: Color) {
    Card(Modifier.weight(1f)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = color)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun InfoLine(label: String, value: String) {
    Row {
        Text(label, Modifier.width(110.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value)
    }
}

@Composable
fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) {
        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Назад")
    }
}

/** Пока экран виден (STARTED), выполняет [block]; в фоне отменяет — сокет не держится зря. */
@Composable
fun WhileVisible(block: suspend () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { block() }
    }
}

/** Индикатор живого соединения: зелёная точка «онлайн» или серая «нет связи». */
@Composable
fun LiveDot(connected: Boolean) {
    val color = if (connected) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Text(if (connected) "онлайн" else "нет связи", style = MaterialTheme.typography.labelMedium, color = color)
    }
}

/** Статус бригады для справочника: свободна, без машины или этап вызова. */
@Composable
fun BrigadeStatus(hasTruck: Boolean, busy: kz.itspace.fire.model.Busy?) = when {
    busy != null -> Pill("${busy.status.label} · вызов #${busy.callId}", busy.status.color())
    !hasTruck -> Pill("Без машины", MaterialTheme.colorScheme.error)
    else -> Pill("Свободна", MaterialTheme.colorScheme.tertiary)
}
