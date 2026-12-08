package kz.itspace.fire.model

// Доменные модели: с ними работают ViewModel и UI. DTO сети — в data/remote, сущности Room — в data/local.

data class Station(val id: Long, val name: String, val address: String)

data class Truck(val id: Long, val plateNumber: String, val model: String, val waterCapacity: Int)

data class Brigade(val id: Long, val name: String, val crewSize: Int, val station: Station, val truck: Truck?)

/** Бригада на вызове [callId] на этапе [status] (из сокета /ws/brigades). */
data class Busy(val callId: Long, val status: CallStatus)

enum class CallStatus(val label: String) { NEW("Новый"), DISPATCHED("Выехали"), ON_SCENE("На месте"), CLOSED("Закрыт") }

data class Call(
    val id: Long,
    val address: String,
    val callerPhone: String?,
    val description: String?,
    val status: CallStatus,
    val brigades: List<Brigade>,
    val createdMillis: Long,
    /** Создан без сети и ждёт отправки на сервер (SyncWorker). */
    val pending: Boolean = false,
)

data class User(val id: Long, val username: String, val role: String, val privileges: List<String>) {
    val roleTitle get() = when (role) {
        "ADMIN" -> "Администратор"
        "DISPATCHER" -> "Диспетчер"
        else -> role
    }
    val canDelete get() = "CALL_DELETE" in privileges
}

/** Номер для UI: у офлайн-вызова настоящего номера ещё нет. */
val Call.number get() = if (pending) "(не отправлен)" else "#$id"

val Call.active get() = status == CallStatus.DISPATCHED || status == CallStatus.ON_SCENE

val Brigade.title get() = "${station.name} · $name"

fun List<Call>.queue(query: String, showDone: Boolean): List<Call> = this
    .filter { showDone || it.status != CallStatus.CLOSED }
    .filter { it.address.contains(query, ignoreCase = true) || it.description.orEmpty().contains(query, ignoreCase = true) }
    .sortedWith(compareBy({ it.status.ordinal }, { it.createdMillis }))

fun List<Call>.brigadeCalls(): Map<Long, Long> = filter { it.active }.flatMap { c -> c.brigades.map { it.id to c.id } }.toMap()

fun List<Call>.busyBrigades(): Set<Long> = brigadeCalls().keys

fun List<Brigade>.available(busy: Set<Long>) = filter { it.truck != null && it.id !in busy }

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

// Те же ограничения, что в AuthRequest на бэкенде (@Size(min = 3, max = 50), @Size(min = 6, max = 100)).
fun usernameError(username: String) = if (username.trim().length in 3..50) null else "Логин: от 3 до 50 символов"

fun passwordError(password: String) = if (password.length in 6..100) null else "Пароль: от 6 до 100 символов"
