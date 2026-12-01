package kz.itspace.fire.data

import retrofit2.HttpException

class FireRepository(private val api: FireApi = FireApi.instance) {

    private var token: String? = null

    suspend fun brigades(): List<BrigadeDto> = api.brigades()
    suspend fun stations(): List<StationDto> = api.stations()
    suspend fun trucks(): List<TruckDto> = api.trucks()

    suspend fun login() {
        token = api.login(AuthRequest(USERNAME, PASSWORD)).token
    }

    suspend fun calls(): List<CallDto> = authorized { api.calls(it) }
    suspend fun create(request: CallRequest): CallDto = authorized { api.createCall(it, request) }
    suspend fun update(id: Long, request: CallRequest): CallDto = authorized { api.updateCall(it, id, request) }
    suspend fun setStatus(id: Long, status: CallStatusDto): CallDto = authorized { api.setStatus(it, id, StatusRequest(status)) }
    suspend fun delete(id: Long) = authorized { api.deleteCall(it, id) }

    private suspend fun <T> authorized(request: suspend (String) -> T): T {
        if (token == null) login()
        return try {
            request("Bearer $token")
        } catch (e: HttpException) {
            if (e.code() != 401) throw e
            login()
            request("Bearer $token")
        }
    }

    private companion object {
        const val USERNAME = "admin"
        const val PASSWORD = "password"
    }
}
