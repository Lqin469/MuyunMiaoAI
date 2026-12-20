package com.muyun.miao.core.net

import com.muyun.miao.BuildConfig

/**
 * webcat 云控接入配置（v0.1.69）：
 * - appId 全项目只在本类出现一处，其余代码一律引用 [APP_ID]；
 * - 协议：GET /pack/remote/config?appId= 拉配置（8 秒超时、响应最多 256 KB）；
 *   POST /pack/remote/stat（form-urlencoded）仅上报 appId + 版本号，不含任何设备标识；
 * - 业务成功判定：success == true 且 code 在 200..299（HTTP 状态码恒为 200）。
 */
object WebcatConfig {
    /** 应用 ID（唯一定义处）。 */
    const val APP_ID = "e7b5a745bd1642dd84ead6b322bdad40"
    const val BASE_URL = "http://source.webcat.top"
    const val CONFIG_URL = "$BASE_URL/pack/remote/config"
    const val STAT_URL = "$BASE_URL/pack/remote/stat"
    const val TIMEOUT_SECONDS = 8L
    const val MAX_BODY_BYTES = 256 * 1024
    const val USER_AGENT = "MuyunMiaoAI/${BuildConfig.VERSION_NAME}"
}

/** 拉取配置的结果（外层包装 + 协议判定）。 */
sealed interface WebcatFetchResult {
    data class Ok(val remote: WebcatRemote) : WebcatFetchResult
    data class Fail(val reason: String) : WebcatFetchResult
}

/** 云控下发的完整配置（data 字段）。 */
data class WebcatRemote(
    val schema: Int = 1,
    val statEnabled: Boolean = false,
    val update: WebcatUpdate = WebcatUpdate(),
    val announce: WebcatAnnounce = WebcatAnnounce(),
    val notify: WebcatNotify = WebcatNotify(),
    val raw: String = "",
) {
    companion object {
        fun empty(raw: String = "") = WebcatRemote(raw = raw)
    }
}

data class WebcatUpdate(
    val enabled: Boolean = false,
    val versionCode: Int = 0,
    val versionName: String = "",
    /** jumpUrl（打开外链）或 apkDirect（直装包地址）。 */
    val type: String = "jumpUrl",
    val url: String = "",
    val content: String = "",
    val force: Boolean = false,
    /** v0.1.78：可选 SHA-256（服务端下发时校验安装包完整性，留空则仅校验包名与版本号）。 */
    val sha256: String = "",
)

data class WebcatAnnounce(
    val enabled: Boolean = false,
    val title: String = "",
    val content: String = "",
    val url: String = "",
    val version: Int = 0,
    val oneShot: Boolean = false,
) {
    val blank: Boolean get() = title.isBlank() && content.isBlank() && url.isBlank()
}

data class WebcatNotify(
    val enabled: Boolean = false,
    val title: String = "",
    val content: String = "",
    val url: String = "",
    val startAt: Long? = null,
    val endAt: Long? = null,
) {
    val blank: Boolean get() = title.isBlank() && content.isBlank()
}
