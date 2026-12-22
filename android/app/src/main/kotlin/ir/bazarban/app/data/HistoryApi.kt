package ir.bazarban.app.data

import android.content.Context
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.URLEncoder
import kotlin.coroutines.cancellation.CancellationException

/**
 * کلاینت ابزار «تاریخچه‌ی کامل ادمین»: معادل api()/pageAll() در app/history-full.js.
 * یک Worker جدا (bazarban-history)، ورود با توکن ثابت (نه رمز مدیر گیت)، روی 403 توکن پاک می‌شود.
 */
private const val HIST_API = "https://bazarban-history.ezaccess14ea188.workers.dev"
private const val HIST_PREFS = "bazarban_hist"
private const val HIST_TOKEN_KEY = "token"

private val client by lazy { HttpClient(Android) { install(HttpTimeout) { requestTimeoutMillis = 25_000 } } }

sealed interface HistResult {
    data class Success(val json: JsonObject) : HistResult
    data object Unauthorized : HistResult
    data class Error(val message: String) : HistResult
}

class HistoryApi(context: Context) {
    private val prefs = context.getSharedPreferences(HIST_PREFS, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val client = HttpClient(Android) {
        install(HttpTimeout) { requestTimeoutMillis = 25_000 }
    }

    fun loadToken(): String? = prefs.getString(HIST_TOKEN_KEY, null)
    fun saveToken(token: String) { prefs.edit().putString(HIST_TOKEN_KEY, token).apply() }
    fun clearToken() { prefs.edit().remove(HIST_TOKEN_KEY).apply() }

    suspend fun get(path: String, params: Map<String, String> = emptyMap()): HistResult {
        val token = loadToken() ?: return HistResult.Unauthorized
        val qs = params.entries.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }
        val url = "$HIST_API$path" + if (qs.isNotEmpty()) "?$qs" else ""
        return try {
            val response = client.get(url) { header(HttpHeaders.Authorization, "Bearer $token") }
            val text = response.bodyAsText()
            if (response.status == HttpStatusCode.Forbidden) {
                clearToken()
                return HistResult.Unauthorized
            }
            if (!response.status.isSuccess()) {
                val err = runCatching { (json.parseToJsonElement(text) as? JsonObject)?.get("error")?.jsonPrimitive?.contentOrNull }.getOrNull()
                return HistResult.Error(err ?: "HTTP ${response.status.value}")
            }
            val obj = json.parseToJsonElement(text) as? JsonObject ?: return HistResult.Error("پاسخ نامعتبر")
            HistResult.Success(obj)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            HistResult.Error(e.message ?: "خطای شبکه")
        }
    }

    /** معادل pageAll(): صفحه‌به‌صفحه می‌گیرد تا رکوردی نماند؛ برای خروجی اکسل کامل که همه‌ی ردیف‌ها لازم است. */
    suspend fun getAllPages(
        path: String,
        params: Map<String, String>,
        rowsKey: String = "rows",
        pageSize: Int = 1000,
        onProgress: ((got: Int, total: Int?) -> Unit)? = null,
    ): HistResult {
        var offset = 0
        var total: Int? = null
        val allRows = mutableListOf<kotlinx.serialization.json.JsonElement>()
        while (true) {
            val result = get(path, params + mapOf("limit" to pageSize.toString(), "offset" to offset.toString()))
            if (result !is HistResult.Success) return result
            val rows = (result.json[rowsKey] as? JsonArray) ?: JsonArray(emptyList())
            allRows.addAll(rows) // JsonArray خودش JsonElement است؛ += مبهم می‌شود
            total = result.json["total"]?.jsonPrimitive?.intOrNull ?: total
            onProgress?.invoke(allRows.size, total)
            if (rows.size < pageSize || (total != null && allRows.size >= total)) break
            offset += pageSize
        }
        return HistResult.Success(buildJsonObject {
            put(rowsKey, JsonArray(allRows))
            total?.let { put("total", it) }
        })
    }
}
