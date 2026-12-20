package com.muyun.miao.core.net

import com.muyun.miao.BuildConfig
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit

/** webcat 云控网络层：仅 OkHttp + org.json（项目现有依赖），所有异常静默转为失败结果。 */
object WebcatClient {
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(WebcatConfig.TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(WebcatConfig.TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(WebcatConfig.TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(WebcatConfig.TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    /** 拉取远端配置并解析；任何网络 / HTTP / 协议失败都返回 [WebcatFetchResult.Fail]。 */
    fun fetchConfig(): WebcatFetchResult {
        return try {
            val url = "${WebcatConfig.CONFIG_URL}?appId=${WebcatConfig.APP_ID}"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", WebcatConfig.USER_AGENT)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return WebcatFetchResult.Fail("HTTP ${resp.code}")
                val body = readLimited(resp.body?.byteStream(), WebcatConfig.MAX_BODY_BYTES)
                val json = runCatching { JSONObject(body) }.getOrNull()
                    ?: return WebcatFetchResult.Fail("返回不是 JSON")
                val success = json.optBoolean("success", false)
                val code = json.optInt("code", -1)
                val message = json.optString("message", "")
                if (!success || code !in 200..299) {
                    return WebcatFetchResult.Fail(message.ifBlank { "code=$code" })
                }
                val data = json.optJSONObject("data")
                    ?: return WebcatFetchResult.Fail("data 为空")
                WebcatFetchResult.Ok(parseRemote(data, body))
            }
        } catch (e: Exception) {
            WebcatFetchResult.Fail(e.message.orEmpty().ifBlank { "网络不可用" })
        }
    }

    /** 上报版本：仅 appId + versionCode + versionName，form-urlencoded；失败静默。 */
    fun reportStat(): Boolean {
        return try {
            val form = FormBody.Builder()
                .add("appId", WebcatConfig.APP_ID)
                .add("versionCode", BuildConfig.VERSION_CODE.toString())
                .add("versionName", BuildConfig.VERSION_NAME)
                .build()
            val req = Request.Builder()
                .url(WebcatConfig.STAT_URL)
                .header("Accept", "application/json")
                .header("User-Agent", WebcatConfig.USER_AGENT)
                .post(form)
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return false
                val body = readLimited(resp.body?.byteStream(), WebcatConfig.MAX_BODY_BYTES)
                val json = runCatching { JSONObject(body) }.getOrNull() ?: return false
                json.optBoolean("success", false) && json.optInt("code", -1) in 200..299
            }
        } catch (_: Exception) {
            false
        }
    }

    /** 下载 APK 到指定文件（覆盖写入）；返回是否成功。 */
    fun downloadApk(url: String, dest: File): Boolean {
        return try {
            dest.parentFile?.mkdirs()
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", WebcatConfig.USER_AGENT)
                .get()
                .build()
            val tmp = File(dest.parentFile, dest.name + ".part")
            val ok = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return false
                val input = resp.body?.byteStream() ?: return false
                val total = resp.body?.contentLength() ?: -1L
                var count = 0L
                FileOutputStream(tmp).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        count += n
                        // 防止异常超大响应写爆存储（最大 512 MB）
                        if (count > 512L * 1024 * 1024) return false
                    }
                    out.flush()
                }
                if (total > 0 && count != total) return false
                true
            }
            if (ok && tmp.exists()) {
                if (dest.exists()) dest.delete()
                tmp.renameTo(dest)
            } else {
                runCatching { tmp.delete() }
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun readLimited(input: InputStream?, limit: Int): String {
        if (input == null) return ""
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8 * 1024)
        var total = 0
        while (total < limit) {
            val n = input.read(buf, 0, minOf(buf.size, limit - total))
            if (n < 0) break
            out.write(buf, 0, n)
            total += n
        }
        return out.toString("UTF-8")
    }

    private fun parseRemote(data: JSONObject, raw: String): WebcatRemote {
        val stat = data.optJSONObject("stat")
        val updateObj = data.optJSONObject("update")
        val annObj = data.optJSONObject("announce")
        val notifyObj = data.optJSONObject("notify")

        val update = WebcatUpdate(
            enabled = updateObj?.optBoolean("enabled", false) == true,
            versionCode = updateObj?.optInt("versionCode", 0) ?: 0,
            versionName = updateObj?.optString("versionName", "").orEmpty(),
            type = updateObj?.optString("type", "jumpUrl").orEmpty().ifBlank { "jumpUrl" },
            url = updateObj?.optString("url", "").orEmpty(),
            content = updateObj?.optString("content", "").orEmpty(),
            force = updateObj?.optBoolean("force", false) == true,
            sha256 = updateObj?.optString("sha256", "").orEmpty().trim(),
        )
        val announce = WebcatAnnounce(
            enabled = annObj?.optBoolean("enabled", false) == true,
            title = annObj?.optString("title", "").orEmpty(),
            content = annObj?.optString("content", "").orEmpty(),
            url = annObj?.optString("url", "").orEmpty(),
            version = annObj?.optInt("version", 0) ?: 0,
            oneShot = annObj?.optBoolean("oneShot", false) == true,
        )
        val notify = if (notifyObj == null) WebcatNotify() else WebcatNotify(
            enabled = notifyObj.optBoolean("enabled", false),
            title = pickString(notifyObj, "title", "name"),
            content = pickString(notifyObj, "content", "body", "message"),
            url = pickString(notifyObj, "url", "link"),
            startAt = parseTime(anyValue(notifyObj, "startAt", "startTime", "begin", "start")),
            endAt = parseTime(anyValue(notifyObj, "endAt", "endTime", "end", "finish", "expire")),
        )
        return WebcatRemote(
            schema = data.optInt("schema", 1),
            statEnabled = stat?.optBoolean("enabled", false) == true,
            update = update,
            announce = announce,
            notify = notify,
            raw = raw,
        )
    }

    private fun pickString(obj: JSONObject, vararg keys: String): String {
        for (k in keys) {
            if (!obj.has(k) || obj.isNull(k)) continue
            val s = obj.optString(k, "")
            if (s.isNotBlank()) return s
        }
        return ""
    }

    private fun anyValue(obj: JSONObject, vararg keys: String): Any? {
        for (k in keys) {
            if (obj.has(k) && !obj.isNull(k)) return obj.opt(k)
        }
        return null
    }

    /** 秒 / 毫秒都认：数值小于 1e11 按秒处理；字符串数字也支持。 */
    private fun parseTime(v: Any?): Long? {
        val d = when (v) {
            is Number -> v.toDouble()
            is String -> v.trim().toDoubleOrNull()
            else -> null
        } ?: return null
        if (d <= 0.0 || d.isNaN() || d.isInfinite()) return null
        return if (d < 1e11) (d * 1000.0).toLong() else d.toLong()
    }
}
