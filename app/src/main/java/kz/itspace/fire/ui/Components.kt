package kz.itspace.fire.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kz.itspace.fire.R
import kz.itspace.fire.model.Alarm
import kz.itspace.fire.model.CallStatus
import kz.itspace.fire.model.Incident
import kz.itspace.fire.model.formatElapsed

@Composable
fun IncidentIcon(incident: Incident) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .background(MaterialTheme.colorScheme.surface, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(incident.emoji, fontSize = 24.sp)
    }
}

@Composable
fun CallStatus.color(): Color = when (this) {
    CallStatus.NEW -> MaterialTheme.colorScheme.error
    CallStatus.EN_ROUTE -> MaterialTheme.colorScheme.secondary
    CallStatus.ON_SITE -> MaterialTheme.colorScheme.primary
    CallStatus.DONE -> MaterialTheme.colorScheme.tertiary
}

@Composable
fun Pill(text: String, color: Color) {
    Surface(color = color.copy(alpha = 0.15f), contentColor = color, shape = CircleShape) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelLarge)
    }
}

/** Карточка вызова в очереди: цветная полоса статуса, адрес, таймер ожидания и быстрые действия. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlarmCard(alarm: Alarm, now: Long, onClick: () -> Unit, actions: @Composable () -> Unit = {}) {
    val color = alarm.status.color()
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .drawBehind { drawRect(color, size = Size(5.dp.toPx(), size.height)) }
                .padding(start = 17.dp, top = 12.dp, end = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${alarm.incident.emoji} ${alarm.incident.title} · ${alarm.incident.details()}",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (alarm.status != CallStatus.DONE) {
                    Text(
                        formatElapsed(now - alarm.createdAt),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (alarm.status == CallStatus.NEW) color else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            Text(alarm.address, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                listOfNotNull("#${alarm.id}", alarm.status.label, alarm.unit).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = color,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
        }
    }
}

/** Этапы вызова полоской: пройденные закрашены цветом текущего статуса. */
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

/** Плитка сводки: крупное число и подпись. */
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
