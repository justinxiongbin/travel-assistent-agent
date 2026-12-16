package com.yq.travel.android

import android.graphics.Bitmap
import com.yq.travel.android.api.*
import com.yq.travel.android.data.*
import kotlinx.serialization.json.*
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer

/** 界面回归中的隔离 HTTP 服务。仅测试代码按需构造快照，不接触线上服务。 */
class OfflineTestApp : ApiTestApp() {
    private lateinit var server: MockWebServer
    @Volatile var data = Workspace()
    @Volatile lateinit var answer: Reply
    private var account: ApiUser? = null
    private var version = 0L
    private var question = ""
    @Volatile var mapRequests = 0
    @Volatile var lastMapZoom: Int? = null
    @Volatile var lastMapLongitude: Double? = null
    @Volatile var rejectMap = false
    @Volatile var personalRequests = 0
    @Volatile var navigationRequests = 0
    @Volatile var lastVisitIndex: Int? = null
    @Volatile var rejectLogin = false
    @Volatile var rejectRegistration = false

    // Robolectric 可复用 AndroidViewModelFactory，必须从 model.getApplication() 注入每个用例的独立服务。
    fun startServer() {
        server = MockWebServer()
        data = Workspace()
        answer = Reply("还可以顺路尝一尝当地的小吃。", source = "饮食指南")
        account = null
        version = 0L
        mapRequests = 0
        lastMapZoom = null
        lastMapLongitude = null
        rejectMap = false
        personalRequests = 0
        navigationRequests = 0
        lastVisitIndex = null
        rejectLogin = false
        rejectRegistration = false
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val response = MockResponse()
                val path = request.requestUrl?.encodedPath?.removePrefix("/api/v1/")
                val content = request.body.readUtf8()
                val body = content.takeIf { it.isNotEmpty() }?.let { Json.parseToJsonElement(it).jsonObject }
                if (path == "auth/register") {
                    if (rejectRegistration) return response.setResponseCode(409)
                        .setBody("""{"code":"A0100","msg":"该账号已注册，请直接登录"}""")
                    val user = ApiUser("22", body!!.getValue("username").jsonPrimitive.content,
                        body.getValue("nickname").jsonPrimitive.content)
                    account = user
                    return response.setBody(success(Grant("opaque", user)))
                }
                if (path == "auth/login") {
                    if (rejectLogin) return response.setResponseCode(401)
                        .setBody("""{"code":"A0210","msg":"账号或密码不正确"}""")
                    val name = body!!.getValue("username").jsonPrimitive.content
                    val user = ApiUser("22", name, name)
                    account = user
                    return response.setBody(success(Grant("opaque", user)))
                }
                val active = account
                if (active == null || request.getHeader("Authorization") != "Bearer opaque") {
                    return response.setResponseCode(401).setBody("""{"code":"A0230","msg":"请重新登录"}""")
                }
                when (path) {
                    "map/personal" -> {
                        personalRequests++
                        return response.setBody(success(MapLink(TEST_PERSONAL_LINK)))
                    }
                    "map/navigation" -> {
                        navigationRequests++
                        lastVisitIndex = body!!.getValue("visitIndex").jsonPrimitive.int
                        return response.setBody(success(MapLink(TEST_NAVIGATION_LINK)))
                    }
                    "map/static" -> {
                        lastMapZoom = request.requestUrl?.queryParameter("zoom")?.toIntOrNull()
                        lastMapLongitude = request.requestUrl?.queryParameter("longitude")?.toDoubleOrNull()
                        mapRequests++
                        if (rejectMap) return response.setResponseCode(503)
                            .setBody("""{"code":"C0001","msg":"地图暂不可用"}""")
                        // 用可解码的小图覆盖底图渲染和地点标注，不访问外部地图服务。
                        val png = Buffer()
                        Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
                            .compress(Bitmap.CompressFormat.PNG, 100, png.outputStream())
                        return response.setHeader("Content-Type", "image/png").setBody(png)
                    }
                    "auth/logout" -> {
                        account = null
                        return response.setBody("""{"code":"00000","msg":"成功","data":null}""")
                    }
                    "chat/stream" -> {
                        question = body!!.getValue("question").jsonPrimitive.content
                        return response.addHeader("Content-Type", "text/event-stream").setBody(stream(Preview("p", answer)))
                    }
                    "workspace" -> Unit
                    "workspace/command" -> {
                        data = when (body!!.getValue("action").jsonPrimitive.content) {
                            "preferences" -> data.copy(preferences = body.getValue("preferences").jsonArray.map { it.jsonPrimitive.content })
                            "memory" -> data.copy(memoryEnabled = body.getValue("enabled").jsonPrimitive.boolean)
                            "start" -> data.copy(currentId = null)
                            "selectChat" -> data.copy(currentId = body.getValue("id").jsonPrimitive.content)
                            "commit" -> {
                                val chat = Chat(turns = listOf(Turn(question, answer)), draft = answer.trip)
                                data.copy(chats = data.chats + chat, currentId = chat.id)
                            }
                            else -> return response.setResponseCode(400).setBody("""{"code":"A0400","msg":"未知操作"}""")
                        }
                        version++
                    }
                    else -> return response.setResponseCode(404).setBody("""{"code":"C0113","msg":"接口不存在"}""")
                }
                return response.setBody(success(Snapshot(active, version, data)))
            }
        }
        server.start()
        api = travelApi(server.url("/api/v1/").toString())
    }

    fun shutdown() {
        tokens.clear()
        server.shutdown()
    }
}
