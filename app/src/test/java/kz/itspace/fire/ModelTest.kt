package kz.itspace.fire

import kz.itspace.fire.data.BrigadeDto
import kz.itspace.fire.data.CallDto
import kz.itspace.fire.data.CallStatusDto
import kz.itspace.fire.data.StationDto
import kz.itspace.fire.data.TruckDto
import kz.itspace.fire.model.addressError
import kz.itspace.fire.model.available
import kz.itspace.fire.model.brigadeCalls
import kz.itspace.fire.model.busyBrigades
import kz.itspace.fire.model.formatElapsed
import kz.itspace.fire.model.phoneError
import kz.itspace.fire.model.queue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ModelTest {

    private val station = StationDto(1, "ПЧ-1", "ул. Толе би 101")
    private fun brigade(id: Long, truck: Boolean = true) =
        BrigadeDto(id, "Расчёт $id", 6, station, if (truck) TruckDto(id, "10$id AAA 02", "АЦ-40", 4000) else null)

    private fun call(id: Long, status: CallStatusDto, createdAt: String, vararg brigades: BrigadeDto) =
        CallDto(id, "пр. Абая, $id", null, "дым", status, brigades.toList(), createdAt)

    private val calls = listOf(
        call(1, CallStatusDto.DISPATCHED, "2026-12-01T10:00:00Z", brigade(1)),
        call(2, CallStatusDto.NEW, "2026-12-01T10:05:00.5Z"),
        call(3, CallStatusDto.NEW, "2026-12-01T10:05:00Z"),
        call(4, CallStatusDto.CLOSED, "2026-12-01T09:00:00Z", brigade(2)),
    )

    @Test
    fun queueShowsOldestWaitingFirstAndHidesClosed() {
        assertEquals(listOf(3L, 2L, 1L), calls.queue("", showDone = false).map { it.id })
        assertEquals(listOf(3L, 2L, 1L, 4L), calls.queue("", showDone = true).map { it.id })
        assertEquals(listOf(2L), calls.queue("абая, 2", showDone = true).map { it.id })
    }

    @Test
    fun onlyBrigadesOnActiveCallsAreBusyAndBrigadesWithoutTruckCannotGo() {
        assertEquals(setOf(1L), calls.busyBrigades())
        assertEquals(mapOf(1L to 1L), calls.brigadeCalls())
        assertEquals(listOf(2L), listOf(brigade(1), brigade(2), brigade(3, truck = false)).available(calls.busyBrigades()).map { it.id })
    }

    @Test
    fun elapsedFormat() {
        assertEquals("0:05", formatElapsed(5_000))
        assertEquals("12:34", formatElapsed(754_000))
        assertEquals("1:02:03", formatElapsed(3_723_000))
        assertEquals("2 д", formatElapsed(2 * 86_400_000L + 5_000))
    }

    @Test
    fun formValidation() {
        assertNotNull(addressError("  "))
        assertNull(addressError("пр. Абая, 1"))
        assertNull(phoneError(""))
        assertNull(phoneError("+7 701 123 45 67"))
        assertNotNull(phoneError("123"))
    }
}
