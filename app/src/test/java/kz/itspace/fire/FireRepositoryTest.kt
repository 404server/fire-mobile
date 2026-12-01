package kz.itspace.fire

import kotlinx.coroutines.runBlocking
import kz.itspace.fire.data.AuthRequest
import kz.itspace.fire.data.BrigadeDto
import kz.itspace.fire.data.CallDto
import kz.itspace.fire.data.CallRequest
import kz.itspace.fire.data.FireApi
import kz.itspace.fire.data.FireRepository
import kz.itspace.fire.data.StationDto
import kz.itspace.fire.data.StatusRequest
import kz.itspace.fire.data.TokenResponse
import kz.itspace.fire.data.TruckDto
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class FireRepositoryTest {

    private class FakeApi : FireApi {
        var logins = 0
        val seenAuth = mutableListOf<String>()

        override suspend fun login(request: AuthRequest): TokenResponse {
            logins++
            return TokenResponse("t$logins")
        }

        override suspend fun calls(auth: String): List<CallDto> {
            seenAuth += auth
            if (auth == "Bearer t1") throw HttpException(Response.error<Any>(401, "".toResponseBody()))
            return emptyList()
        }

        override suspend fun createCall(auth: String, request: CallRequest): CallDto = error("unused")
        override suspend fun updateCall(auth: String, id: Long, request: CallRequest): CallDto = error("unused")
        override suspend fun setStatus(auth: String, id: Long, request: StatusRequest): CallDto = error("unused")
        override suspend fun deleteCall(auth: String, id: Long) = error("unused")
        override suspend fun brigades(): List<BrigadeDto> = emptyList()
        override suspend fun stations(): List<StationDto> = emptyList()
        override suspend fun trucks(): List<TruckDto> = emptyList()
    }

    @Test
    fun logsInBeforeCallsAndRetriesOnceOn401() = runBlocking {
        val api = FakeApi()
        FireRepository(api).calls()
        assertEquals(2, api.logins)
        assertEquals(listOf("Bearer t1", "Bearer t2"), api.seenAuth)
    }
}
