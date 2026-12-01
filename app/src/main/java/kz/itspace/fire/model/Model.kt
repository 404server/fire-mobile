package kz.itspace.fire.model

import kz.itspace.fire.data.BrigadeDto
import kz.itspace.fire.data.CallDto
import kz.itspace.fire.data.CallStatusDto
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

@OptIn(ExperimentalTime::class)
val CallDto.createdMillis: Long get() = Instant.parse(createdAt).toEpochMilliseconds()

val CallDto.active get() = status == CallStatusDto.DISPATCHED || status == CallStatusDto.ON_SCENE

val BrigadeDto.title get() = "${station.name} · $name"

fun List<CallDto>.queue(query: String, showDone: Boolean): List<CallDto> = this
    .filter { showDone || it.status != CallStatusDto.CLOSED }
    .filter { it.address.contains(query, ignoreCase = true) || it.description.orEmpty().contains(query, ignoreCase = true) }
    .sortedWith(compareBy({ it.status.ordinal }, { it.createdMillis }))

fun List<CallDto>.brigadeCalls(): Map<Long, Long> = filter { it.active }.flatMap { c -> c.brigades.map { it.id to c.id } }.toMap()

fun List<CallDto>.busyBrigades(): Set<Long> = brigadeCalls().keys

fun List<BrigadeDto>.available(busy: Set<Long>) = filter { it.truck != null && it.id !in busy }

fun formatElapsed(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    return when {
        s < 3600 -> "%d:%02d".format(s / 60, s % 60)
        s < 86_400 -> "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
        else -> "${s / 86_400} д"
    }
}

fun addressError(address: String) = if (address.isBlank()) "Укажите адрес" else null

fun phoneError(phone: String) = if (phone.isBlank() || phone.count(Char::isDigit) in 10..12) null else "В номере должно быть 10–12 цифр"
