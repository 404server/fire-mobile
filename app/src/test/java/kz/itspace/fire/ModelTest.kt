package kz.itspace.fire

import kz.itspace.fire.model.Brigade
import kz.itspace.fire.model.Call
import kz.itspace.fire.model.CallStatus
import kz.itspace.fire.model.Station
import kz.itspace.fire.model.Truck
import kz.itspace.fire.model.addressError
import kz.itspace.fire.model.available
import kz.itspace.fire.model.brigadeCalls
import kz.itspace.fire.model.busyBrigades
import kz.itspace.fire.model.formatElapsed
import kz.itspace.fire.model.phoneError
import kz.itspace.fire.model.passwordError
import kz.itspace.fire.model.queue
import kz.itspace.fire.model.usernameError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ModelTest {

    private val station = Station(1, "ПЧ-1", "ул. Толе би 101")
    private fun brigade(id: Long, truck: Boolean = true) =
        Brigade(id, "Расчёт $id", 6, station, if (truck) Truck(id, "10$id AAA 02", "АЦ-40", 4000) else null)

    private fun call(id: Long, status: CallStatus, createdAt: Long, vararg brigades: Brigade) =
        Call(id, "пр. Абая, $id", null, "дым", status, brigades.toList(), createdAt)

    private val calls = listOf(
        call(1, CallStatus.DISPATCHED, 1_000L, brigade(1)),
        call(2, CallStatus.NEW, 3_000L),
        call(3, CallStatus.NEW, 2_000L),
        call(4, CallStatus.CLOSED, 500L, brigade(2)),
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
        assertNotNull(usernameError("ab"))
        assertNull(usernameError("  aigul "))
        assertNotNull(passwordError("12345"))
        assertNull(passwordError("123456"))
    }
}
