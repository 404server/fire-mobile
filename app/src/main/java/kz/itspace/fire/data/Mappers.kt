package kz.itspace.fire.data

import kz.itspace.fire.data.local.BrigadeEntity
import kz.itspace.fire.data.local.BrigadeWithDetails
import kz.itspace.fire.data.local.CallBrigadeRef
import kz.itspace.fire.data.local.CallEntity
import kz.itspace.fire.data.local.CallWithBrigades
import kz.itspace.fire.data.local.Rows
import kz.itspace.fire.data.local.StationEntity
import kz.itspace.fire.data.local.TruckEntity
import kz.itspace.fire.data.remote.BrigadeDto
import kz.itspace.fire.data.remote.CallDto
import kz.itspace.fire.data.remote.StationDto
import kz.itspace.fire.data.remote.TruckDto
import kz.itspace.fire.data.remote.UserDto
import kz.itspace.fire.model.Brigade
import kz.itspace.fire.model.Call
import kz.itspace.fire.model.Station
import kz.itspace.fire.model.Truck
import kz.itspace.fire.model.User
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

// DTO (сеть) → Entity (Room) → доменная модель (UI).

fun StationDto.toEntity() = StationEntity(id, name, address)
fun TruckDto.toEntity() = TruckEntity(id, plateNumber, model, waterCapacity)
fun BrigadeDto.toEntity() = BrigadeEntity(id, name, crewSize, station.id, truck?.id)

@OptIn(ExperimentalTime::class)
fun CallDto.toEntity() = CallEntity(id, address, callerPhone, description, status, Instant.parse(createdAt).toEpochMilliseconds())

/** Бригады приходят внутри вызова целиком — сохраняем и их, чтобы не нарушить внешние ключи. */
fun catalogRows(stations: List<StationDto>, trucks: List<TruckDto>, brigades: List<BrigadeDto>) = Rows(
    stations = (stations + brigades.map { it.station }).distinctBy { it.id }.map { it.toEntity() },
    trucks = (trucks + brigades.mapNotNull { it.truck }).distinctBy { it.id }.map { it.toEntity() },
    brigades = brigades.distinctBy { it.id }.map { it.toEntity() },
)

fun List<CallDto>.toRows(): Rows {
    val brigades = flatMap { it.brigades }
    return catalogRows(emptyList(), emptyList(), brigades).copy(
        calls = map { it.toEntity() },
        refs = flatMap { call -> call.brigades.map { CallBrigadeRef(call.id, it.id) } },
    )
}

fun StationEntity.toDomain() = Station(id, name, address)
fun TruckEntity.toDomain() = Truck(id, plateNumber, model, waterCapacity)
fun BrigadeWithDetails.toDomain() = Brigade(brigade.id, brigade.name, brigade.crewSize, station.toDomain(), truck?.toDomain())

fun CallWithBrigades.toDomain() = Call(
    id = call.id,
    address = call.address,
    callerPhone = call.callerPhone,
    description = call.description,
    status = call.status,
    brigades = brigades.map { it.toDomain() }.sortedBy { it.id },
    createdMillis = call.createdAt,
    pending = call.pending,
)

fun UserDto.toDomain() = User(id, username, role, privileges)
