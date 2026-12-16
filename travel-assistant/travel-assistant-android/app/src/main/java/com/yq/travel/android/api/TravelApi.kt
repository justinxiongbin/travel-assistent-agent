package com.yq.travel.android.api

import com.yq.travel.android.data.Profile
import com.yq.travel.android.data.Reply
import com.yq.travel.android.data.Trip
import com.yq.travel.android.data.Workspace
import com.yq.travel.android.data.canImportMap
import com.yq.travel.android.data.hasMapLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Query
import retrofit2.http.Streaming
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit

@Serializable
internal data class ApiUser(val id: String, val username: String, val nickname: String, val avatar: String? = null) {
    /** 升级防护：旧服务可能仍会对已停用的匿名身份返回成功，按过期会话处理。 */
    fun requireRegisteredAccount() {
        if (username.startsWith("guest_", ignoreCase = true)) throw ApiFailure(401, "登录已失效，请重新登录")
    }

    fun profile() = Profile("api:$id", username, nickname.ifBlank { username }, avatar)
}

@Serializable internal class Credentials(val username: String, val password: String)
@Serializable internal class RegistrationRequest(val username: String, val password: String, val nickname: String)
@Serializable internal class Grant(val token: String, val user: ApiUser)
@Serializable internal data class Snapshot(val user: ApiUser, val version: Long, val workspace: Workspace)
@Serializable internal data class PreviewRequest(val version: Long, val question: String, val regenerate: Boolean, val aiConsent: Boolean)
@Serializable internal data class Preview(val previewId: String, val reply: Reply)
@Serializable internal class MapLink(val url: String)
@Serializable private class StreamStatus(val message: String)
@Serializable private class StreamDelta(val text: String)

private const val SUCCESS_CODE = "00000"
private const val INVALID_TOKEN_CODE = "A0230"
private const val TIMEOUT_CODE = "B0100"
private const val ASSISTANT_TIMEOUT = "旅行助手响应超时，请稍后重试。"
private const val REQUEST_FAILED = "请求失败，请稍后再试"
private const val INVALID_RESPONSE = "服务返回的数据无法识别，请稍后再试"
private val sensitiveMessage = Regex("""https?://|amapuri:|polymericId=|Bearer\s|Authorization:|Exception:|\.java:\d+""", RegexOption.IGNORE_CASE)

/** HTTP 成功不代表业务成功。只有退出登录允许成功时不返回 data。 */
@Serializable
internal class ApiResult<T : Any>(val code: String, val msg: String? = null, val data: T? = null) {
    fun failure(status: Int, fallback: String = REQUEST_FAILED): ApiFailure {
        // 认证在生成期间过期时，SSE 只能通过错误事件告知客户端，仍须清理已失效的会话。
        if (code == INVALID_TOKEN_CODE && status == 0) return ApiFailure(401, "登录已失效，请重新登录")
        // 已建流的 HTTP 状态仍为 200；服务端用统一业务码报告本轮超时。
        if (code == TIMEOUT_CODE || status == 504) return ApiFailure(status, ASSISTANT_TIMEOUT)
        val message = msg?.takeIf {
            code != SUCCESS_CODE && it.isNotBlank() && it.length <= 90 &&
                it.none(Char::isISOControl) && !sensitiveMessage.containsMatchIn(it)
        }
        return ApiFailure(status, message ?: fallback)
    }

    fun requireSuccess() {
        if (code != SUCCESS_CODE) throw failure(0)
    }

    fun requireData(): T {
        requireSuccess()
        return data ?: throw ApiFailure(0, INVALID_RESPONSE)
    }
}

internal interface TravelApi {
    @Streaming
    @POST("chat/stream")
    fun stream(@Header("Authorization") auth: String, @Body body: PreviewRequest): Call<ResponseBody>

    @Streaming
    @GET("map/static")
    suspend fun staticMap(@Header("Authorization") auth: String, @Query("longitude") longitude: Double,
                          @Query("latitude") latitude: Double, @Query("zoom") zoom: Int,
                          @Query("width") width: Int, @Query("height") height: Int): ResponseBody

    @POST("map/personal")
    suspend fun personalMap(@Header("Authorization") auth: String, @Body body: JsonObject): ApiResult<MapLink>

    @POST("map/navigation")
    suspend fun navigation(@Header("Authorization") auth: String, @Body body: JsonObject): ApiResult<MapLink>

    @POST("auth/register")
    suspend fun register(@Body body: RegistrationRequest): ApiResult<Grant>

    @POST("auth/login")
    suspend fun login(@Body body: Credentials): ApiResult<Grant>

    @POST("auth/logout")
    suspend fun logout(@Header("Authorization") auth: String, @Body body: JsonObject): ApiResult<JsonElement>

    @GET("workspace")
    suspend fun get(@Header("Authorization") auth: String): ApiResult<Snapshot>

    @POST("workspace/command")
    suspend fun command(@Header("Authorization") auth: String, @Body body: JsonObject): ApiResult<Snapshot>

    @POST("chat/preview")
    suspend fun preview(@Header("Authorization") auth: String, @Body body: PreviewRequest): ApiResult<Preview>
}

internal suspend fun TravelApi.registerAccount(credentials: Credentials, nickname: String): Grant {
    val displayName = nickname.trim()
    require(credentials.username.isNotBlank() && credentials.password.isNotBlank()) { "请填写用户名和密码" }
    require(credentials.password.length in 8..128) { "密码应为 8–128 位" }
    require(displayName.length in 1..64) { "请填写 1–64 个字符的昵称" }
    return callApi { register(RegistrationRequest(credentials.username, credentials.password, displayName)) }
}

private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = true; classDiscriminator = "action" }

internal fun travelApi(url: String): TravelApi {
    val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        // 给服务端 120 秒的生成预算留出写回时间，整次调用仍有明确上限。
        .readTimeout(135, TimeUnit.SECONDS)
        .callTimeout(150, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .build()
    return Retrofit.Builder().baseUrl(url.trimEnd('/') + "/").client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build().create(TravelApi::class.java)
}

internal class ApiFailure(val status: Int, override val message: String) : IOException(message)

internal suspend fun <T : Any> callApi(block: suspend () -> ApiResult<T>): T =
    apiRequest { block().requireData() }

// 只向界面报告受控错误。不展示响应原文、令牌、网络地址或堆栈。
private suspend fun <T> apiRequest(block: suspend () -> T): T = try {
    block()
} catch (e: ApiFailure) {
    throw e
} catch (e: HttpException) {
    val result = e.response()?.errorBody()?.use { body ->
        runCatching { json.decodeFromString<ApiResult<JsonElement>>(body.string()) }.getOrNull()
    }
    // 网关超时可能返回 HTML，不能把原始响应体交给界面。
    val fallback = if (e.code() == 504) ASSISTANT_TIMEOUT else REQUEST_FAILED
    throw result?.failure(e.code()) ?: ApiFailure(e.code(), fallback)
} catch (_: SerializationException) {
    throw ApiFailure(0, INVALID_RESPONSE)
} catch (_: InterruptedIOException) {
    // 包括连接、读超时和 OkHttp 整次调用超时，均不能回显目标地址。
    throw ApiFailure(0, "请求超时，请检查网络后重试")
} catch (_: IOException) {
    throw ApiFailure(0, "连接失败，请检查网络后重试")
}

/** 服务端是登录账号的唯一数据来源。传操作和版本，不把客户端快照整份写回。 */
internal class Session(private val api: TravelApi, token: String) {
    private val authorization = "Bearer $token"

    suspend fun refresh() = callApi { api.get(authorization) }.also { it.user.requireRegisteredAccount() }

    suspend fun open(expectedId: String? = null): Snapshot {
        val snapshot = refresh()
        check(expectedId == null || snapshot.user.id == expectedId) { "账号信息不一致，请重新登录" }
        return if (snapshot.workspace.currentId == null) snapshot
            else execute(snapshot, Edit.Start(null))
    }

    suspend fun preview(snapshot: Snapshot, question: String, regenerate: Boolean, aiConsent: Boolean,
                        onUpdate: (String?, String?) -> Unit = { _, _ -> }): Preview = apiRequest {
        val request = PreviewRequest(snapshot.version, question, regenerate, aiConsent)
        var preview: Preview? = null
        try {
            // 在 IO 线程逐行读取；停止生成时即使正等待网络数据，也要关闭底层请求。
            channelFlow {
                val call = api.stream(authorization, request)
                launch(Dispatchers.IO) {
                    val response = call.execute()
                    if (!response.isSuccessful) throw HttpException(response)
                    response.body()?.use { body ->
                        val input = body.source()
                        var event = ""
                        val data = StringBuilder()
                        while (!input.exhausted()) {
                            val line = input.readUtf8LineStrict(2_097_152)
                            when {
                                line.startsWith("event:") -> event = line.substringAfter(':').trim()
                                line.startsWith("data:") -> {
                                    if (data.isNotEmpty()) data.append('\n')
                                    data.append(line.substringAfter(':').removePrefix(" "))
                                    if (data.length > 2_097_152) throw ApiFailure(0, "回答过长，请缩短行程后重试")
                                }
                                line.isEmpty() -> {
                                    if (data.isNotEmpty()) send(event to data.toString())
                                    if (event == "reply" || event == "error") break
                                    data.clear()
                                    event = ""
                                }
                            }
                        }
                    }
                    close()
                }
                awaitClose { call.cancel() }
            }.collect { (event, data) ->
                when (event) {
                    "status" -> onUpdate(json.decodeFromString<ApiResult<StreamStatus>>(data).requireData().message, null)
                    "delta" -> onUpdate(null, json.decodeFromString<ApiResult<StreamDelta>>(data).requireData().text)
                    "reply" -> preview = json.decodeFromString<ApiResult<Preview>>(data).requireData()
                    "error" -> throw json.decodeFromString<ApiResult<JsonElement>>(data).failure(0, "生成失败，请重试")
                }
            }
        } catch (e: HttpException) {
            if (e.code() !in setOf(404, 405)) throw e
            e.response()?.errorBody()?.close()
            preview = api.preview(authorization, request).requireData()
        }
        preview?.takeIf { it.previewId.isNotBlank() } ?: throw ApiFailure(0, "回答中断，请重试")
    }

    suspend fun staticMap(lng: Double, lat: Double, zoom: Int, width: Int, height: Int) =
        apiRequest { api.staticMap(authorization, lng, lat, zoom, width, height) }

    /** 用户逐次确认后才请求一次性跳转链接；只传行程引用，地点和坐标由服务端复核。 */
    suspend fun confirmedMapLink(trip: Trip, visitIndex: Int?): String {
        val destination = visitIndex?.let { trip.visits.getOrNull(it) }
        val valid = if (visitIndex == null) trip.canImportMap else trip.id.isNotBlank() && destination?.hasMapLocation == true
        if (!valid) throw ApiFailure(0, "请先保存包含完整地点信息的行程")
        val body = buildJsonObject {
            put("tripId", trip.id)
            put("revision", trip.revision)
            put("aiConsent", true)
            if (visitIndex != null) put("visitIndex", visitIndex)
        }
        val result = callApi {
            if (visitIndex == null) api.personalMap(authorization, body) else api.navigation(authorization, body)
        }
        if (!validAmapLink(result.url, destination)) throw ApiFailure(0, "高德地图链接无效，请稍后重试")
        return result.url
    }

    suspend fun execute(snapshot: Snapshot, edit: Edit): Snapshot {
        val payload = json.encodeToJsonElement(Edit.serializer(), edit).jsonObject
        val body = buildJsonObject {
            put("version", snapshot.version)
            payload.forEach { (key, value) -> put(key, value) }
        }
        val response = callApi { api.command(authorization, body) }
        response.user.requireRegisteredAccount()
        check(response.user.id == snapshot.user.id) { "账号信息不一致，请重新登录" }
        return response
    }

    suspend fun logout() = apiRequest { api.logout(authorization, JsonObject(emptyMap())).requireSuccess() }
}
