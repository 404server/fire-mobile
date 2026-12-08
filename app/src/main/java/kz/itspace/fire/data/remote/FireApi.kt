package kz.itspace.fire.data.remote

import com.google.gson.JsonParser
import kz.itspace.fire.BuildConfig
import kz.itspace.fire.data.Session
import kz.itspace.fire.model.CallStatus
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import java.io.IOException
import java.util.concurrent.TimeUnit

// DTO — ровно то, что отдаёт Fire Dispatch API (Spring Boot, репозиторий fire-system).

data class StationDto(val id: Long, val name: String, val address: String)

data class TruckDto(val id: Long, val plateNumber: String, val model: String, val waterCapacity: Int)

data class BrigadeDto(val id: Long, val name: String, val crewSize: Int, val station: StationDto, val truck: TruckDto?)

data class CallDto(
    val id: Long,
    val address: String,
    val callerPhone: String?,
    val description: String?,
    val status: CallStatus,
    val brigades: List<BrigadeDto>,
    val createdAt: String,
)

/** Spring PagedModel: `{ "content": [...], "page": {...} }`. */
data class PageDto<T>(val content: List<T>)

data class CallRequest(
    val address: String,
    val callerPhone: String?,
    val description: String?,
    val status: CallStatus? = null,
    val brigadeIds: Set<Long>? = null,
)

data class StatusRequest(val status: CallStatus)

data class AuthRequest(val username: String, val password: String)

data class TokenResponse(val token: String)

data class UserDto(val id: Long, val username: String, val role: String, val privileges: List<String>)

interface FireApi {
    @POST("api/auth/signup")
    suspend fun signup(@Body request: AuthRequest): TokenResponse

    @POST("api/auth/login")
    suspend fun login(@Body request: AuthRequest): TokenResponse

    @GET("api/users/me")
    suspend fun me(): UserDto

    @GET("api/calls")
    suspend fun calls(@Query("size") size: Int = PAGE_SIZE): PageDto<CallDto>

    @POST("api/calls")
    suspend fun createCall(@Body request: CallRequest): CallDto

    @PUT("api/calls/{id}")
    suspend fun updateCall(@Path("id") id: Long, @Body request: CallRequest): CallDto

    @PATCH("api/calls/{id}")
    suspend fun setStatus(@Path("id") id: Long, @Body request: StatusRequest): CallDto

    @DELETE("api/calls/{id}")
    suspend fun deleteCall(@Path("id") id: Long)

    @GET("api/brigades")
    suspend fun brigades(@Query("size") size: Int = PAGE_SIZE): PageDto<BrigadeDto>

    @GET("api/stations")
    suspend fun stations(@Query("size") size: Int = PAGE_SIZE): PageDto<StationDto>

    @GET("api/trucks")
    suspend fun trucks(@Query("size") size: Int = PAGE_SIZE): PageDto<TruckDto>

    companion object {
        // ponytail: одна большая страница вместо пагинации — у диспетчерской сотни записей, не тысячи.
        const val PAGE_SIZE = 500

        /** Один OkHttpClient на приложение: им пользуются и Retrofit, и WebSocket. */
        fun client(session: Session): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .addInterceptor { chain ->
                    val token = session.token.value
                    val request = chain.request().newBuilder()
                        .apply { if (token != null) header("Authorization", "Bearer $token") }
                        .build()
                    val response = chain.proceed(request)
                    // Токен истёк или отозван — сбрасываем сессию, UI сам уведёт на экран входа.
                    if (response.code == 401 && token != null) session.expire(token)
                    response
                }
                .build()

        fun create(client: OkHttpClient): FireApi =
            Retrofit.Builder()
                .baseUrl(BuildConfig.API_URL)
                .client(client)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(FireApi::class.java)
    }
}

/** Понятное пользователю сообщение для любой ошибки сети/API. */
fun Throwable.userMessage(): String = when (this) {
    is IOException -> "Нет связи с сервером"
    is HttpException -> when (code()) {
        401 -> "Сессия истекла, войдите снова"
        403 -> "Недостаточно прав для этого действия"
        404 -> "Запись не найдена на сервере"
        else -> problemDetail(response()?.errorBody()?.string()) ?: "Ошибка сервера (${code()})"
    }
    else -> message ?: javaClass.simpleName
}

/** Бэкенд отвечает в формате RFC 7807 (ProblemDetail): берём поле `detail`. */
internal fun problemDetail(body: String?): String? = runCatching {
    JsonParser.parseString(body).asJsonObject.get("detail").asString
}.getOrNull()?.takeIf { it.isNotBlank() }
