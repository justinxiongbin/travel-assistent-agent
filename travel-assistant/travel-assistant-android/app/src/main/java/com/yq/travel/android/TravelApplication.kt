package com.yq.travel.android

import android.app.Application
import com.yq.travel.android.api.EncryptedTokenStore
import com.yq.travel.android.api.TokenStore
import com.yq.travel.android.api.TravelApi
import com.yq.travel.android.api.travelApi
import java.util.UUID

open class TravelApplication : Application() {
    internal open val api: TravelApi by lazy {
        check(BuildConfig.API_URL.isNotBlank()) { "暂未配置旅行服务，请联系管理员" }
        travelApi(BuildConfig.API_URL)
    }

    internal open val tokens: TokenStore by lazy {
        // 调试时切换本机端口不应触发默认环境凭据的解密与清除；密文仍然绑定签发地址。
        val name = "travel-session-v1"
        val endpoint = BuildConfig.API_URL
        val file = if (BuildConfig.DEBUG && endpoint != "http://10.0.2.2:8001/api/v1") {
            "$name-${UUID.nameUUIDFromBytes(endpoint.toByteArray())}"
        } else name
        EncryptedTokenStore(noBackupFilesDir, endpoint, fileName = file)
    }
}
