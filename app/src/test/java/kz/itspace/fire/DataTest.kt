package kz.itspace.fire

import kz.itspace.fire.data.remote.BrigadeDto
import kz.itspace.fire.data.remote.CallDto
import kz.itspace.fire.data.remote.StationDto
import kz.itspace.fire.data.remote.TruckDto
import kz.itspace.fire.data.remote.problemDetail
import kz.itspace.fire.data.remote.userMessage
import kz.itspace.fire.data.toRows
import kz.itspace.fire.model.CallStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

class DataTest {

    private val station = StationDto(1, "ПЧ-1", "ул. Толе би 101")
    private val b1 = BrigadeDto(1, "Караул 1", 6, station, TruckDto(7, "101 AAA 02", "АЦ-40", 4000))
    private val b2 = BrigadeDto(2, "Караул 2", 5, station, null)

    @Test
    fun callsBecomeRowsWithSharedBrigadesStoredOnce() {
        val rows = listOf(
            CallDto(10, "пр. Абая 1", null, null, CallStatus.DISPATCHED, listOf(b1, b2), "2026-12-01T10:00:00Z"),
            CallDto(11, "пр. Абая 2", null, null, CallStatus.ON_SCENE, listOf(b1), "2026-12-01T10:00:00.5Z"),
        ).toRows()
        assertEquals(listOf(1L), rows.stations.map { it.id })
        assertEquals(listOf(7L), rows.trucks.map { it.id })
        assertEquals(listOf(1L, 2L), rows.brigades.map { it.id })
        assertEquals(listOf(10L to 1L, 10L to 2L, 11L to 1L), rows.refs.map { it.callId to it.brigadeId })
        assertEquals(1_796_119_200_500L, rows.calls[1].createdAt)
    }

    @Test
    fun errorsAreReadable() {
        assertEquals("username aigul is already taken", problemDetail("""{"status":409,"detail":"username aigul is already taken"}"""))
        assertNull(problemDetail("<html>"))
        assertEquals("Нет связи с сервером", IOException("timeout").userMessage())
    }
}
