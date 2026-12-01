package kz.itspace.fire.data

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

data class StationDto(val id: Long, val name: String, val address: String)

data class TruckDto(val id: Long, val plateNumber: String, val model: String, val waterCapacity: Int)

data class BrigadeDto(val id: Long, val name: String, val crewSize: Int, val station: StationDto, val truck: TruckDto?)

enum class CallStatusDto(val label: String) { NEW("Новый"), DISPATCHED("Выехали"), ON_SCENE("На месте"), CLOSED("Закрыт") }

data class CallDto(
    val id: Long,
    val address: String,
    val callerPhone: String?,
    val description: String?,
    val status: CallStatusDto,
    val brigades: List<BrigadeDto>,
    val createdAt: String,
)

data class CallRequest(
    val address: String,
    val callerPhone: String?,
    val description: String?,
    val status: CallStatusDto? = null,
    val brigadeIds: Set<Long>? = null,
)

data class StatusRequest(val status: CallStatusDto)

data class AuthRequest(val username: String, val password: String)

data class TokenResponse(val token: String)

interface FireApi {
    @POST("api/auth/login")
    suspend fun login(@Body request: AuthRequest): TokenResponse

    @GET("api/calls")
    suspend fun calls(@Header("Authorization") auth: String): List<CallDto>

    @POST("api/calls")
    suspend fun createCall(@Header("Authorization") auth: String, @Body request: CallRequest): CallDto

    @PUT("api/calls/{id}")
    suspend fun updateCall(@Header("Authorization") auth: String, @Path("id") id: Long, @Body request: CallRequest): CallDto

    @PATCH("api/calls/{id}")
    suspend fun setStatus(@Header("Authorization") auth: String, @Path("id") id: Long, @Body request: StatusRequest): CallDto

    @DELETE("api/calls/{id}")
    suspend fun deleteCall(@Header("Authorization") auth: String, @Path("id") id: Long)

    @GET("api/brigades")
    suspend fun brigades(): List<BrigadeDto>

    @GET("api/stations")
    suspend fun stations(): List<StationDto>

    @GET("api/trucks")
    suspend fun trucks(): List<TruckDto>

    companion object {
        private const val BASE_URL = "http://10.0.2.2:8080/"

        val instance: FireApi by lazy {
            Retrofit.Builder()
                .baseUrl(BASE_URL)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(FireApi::class.java)
        }
    }
}
