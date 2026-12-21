package ir.bazarban.app.data

import android.content.Context
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * همگام‌سازی تنظیمات ارز با ربات: معادل loadRemoteCfg()/saveForBot() در وب.
 * config.json روی شاخه‌ی main مخزن است؛ نوشتنش فقط از طریق Worker (gate/) با رمز مدیر انجام می‌شود.
 * products را دست‌نخورده نگه می‌داریم چون اندروید ویرایشگر هزینه‌های آن را ندارد (gate/validConfig آن را لازم دارد).
 */
private const val CONFIG_URL = "https://raw.githubusercontent.com/alirezahasheminezhad/Bazarban/main/config.json"
private const val GATE_URL = "https://github-gate.ezaccess14ea188.workers.dev/"
private const val PREFS = "bazarban_gate"
private const val KEY_PASSWORD = "gate_password"

data class RemotePull(val off: Set<String>, val settings: FxSettings, val rev: String, val products: JsonElement, val changed: Boolean)

sealed interface GateSaveResult {
    data class Success(val rev: String) : GateSaveResult
    data object WrongPassword : GateSaveResult
    data object RateLimited : GateSaveResult
    data class RemoteChangedElsewhere(val pulled: RemotePull) : GateSaveResult
    data class Error(val message: String) : GateSaveResult
}

class FxRemoteSync(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val client = HttpClient(Android) {
        install(HttpTimeout) { requestTimeoutMillis = 15_000 }
    }

    fun loadPassword(): String? = prefs.getString(KEY_PASSWORD, null)
    fun savePassword(password: String) { prefs.edit().putString(KEY_PASSWORD, password).apply() }
    fun clearPassword() { prefs.edit().remove(KEY_PASSWORD).apply() }

    private suspend fun fetchConfig(): JsonObject? = runCatching {
        val text = client.get("$CONFIG_URL?_=${System.currentTimeMillis()}") {
            headers { append(HttpHeaders.CacheControl, "no-cache") }
        }.bodyAsText()
        json.parseToJsonElement(text) as? JsonObject
    }.getOrNull()

    /** معادل loadRemoteCfg(): اگر rev سرور از rev محلی جلوتر بود (یا هنوز هیچ rev محلی‌ای نداریم)، محلی را با آن جایگزین کن. */
    suspend fun pullIfNewer(localRev: String): RemotePull? {
        val config = fetchConfig() ?: return null
        val off = (config["off"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }?.toSet() ?: return null
        val fx = config["fx"] as? JsonObject ?: JsonObject(emptyMap())
        val rev = fx["rev"]?.jsonPrimitive?.contentOrNull ?: ""
        val products = config["products"] ?: JsonNull
        val changed = rev > localRev || localRev.isEmpty()
        if (!changed) return RemotePull(off, FxSettings(), rev, products, changed = false)
        return RemotePull(off, fxSettingsFromJson(fx), rev, products, changed = true)
    }

    /** معادل saveForBot(): ابتدا تازگی را بررسی می‌کند تا تنظیمات جای دیگری را بی‌خبر رونویسی نکند. */
    suspend fun saveForBot(password: String, localRev: String, off: Set<String>, settings: FxSettings): GateSaveResult {
        val pull = pullIfNewer(localRev) ?: return GateSaveResult.Error("دریافت تنظیمات فعلی ممکن نشد")
        if (pull.changed) return GateSaveResult.RemoteChangedElsewhere(pull)

        val rev = java.time.Instant.now().toString()
        val fxJson = fxSettingsToJson(settings, rev)
        val config = buildJsonObject {
            put("products", pull.products)
            put("off", JsonArray(off.map { JsonPrimitive(it) }))
            put("fx", fxJson)
        }
        val body = buildJsonObject { put("action", "bazarban-config"); put("config", config) }.toString()

        val response = runCatching {
            client.post(GATE_URL) {
                header(HttpHeaders.Authorization, "Bearer $password")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
        }.getOrElse { return GateSaveResult.Error(it.message ?: "خطای شبکه") }

        return when (response.status) {
            HttpStatusCode.OK -> { savePassword(password); GateSaveResult.Success(rev) }
            HttpStatusCode.Unauthorized -> { clearPassword(); GateSaveResult.WrongPassword }
            HttpStatusCode.TooManyRequests -> GateSaveResult.RateLimited
            else -> GateSaveResult.Error(response.errorMessage())
        }
    }

    private suspend fun HttpResponse.errorMessage(): String =
        runCatching { (json.parseToJsonElement(bodyAsText()) as? JsonObject)?.get("error")?.jsonPrimitive?.contentOrNull }
            .getOrNull() ?: "HTTP ${status.value}"
}

private fun JsonObject.bool(key: String, default: Boolean = true): Boolean =
    (this[key] as? JsonPrimitive)?.booleanOrNull ?: default

/** معادل fxSettings(raw) در وب: کلیدهای snake_case قابل‌فهم برای fx_rate.py/notify.py. */
internal fun fxSettingsFromJson(fx: JsonObject): FxSettings = FxSettings(
    usd = fx.bool("usd"), usdt = fx.bool("usdt"), aed = fx.bool("aed"), btc = fx.bool("btc"),
    aedInUsd = fx.bool("aed_in_usd"), aedInUsdt = fx.bool("aed_in_usdt"),
    btcInUsd = fx.bool("btc_in_usd"), btcInUsdt = fx.bool("btc_in_usdt"),
    showSite = fx.bool("show_site"), useFinal = fx.bool("use_final"),
    aedFactor = fx["aed_factor"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()?.takeIf { it in 3.0..4.5 } ?: 3.6725,
).sanitized()

internal fun fxSettingsToJson(settings: FxSettings, rev: String): JsonObject = buildJsonObject {
    put("usd", settings.usd); put("usdt", settings.usdt); put("aed", settings.aed); put("btc", settings.btc)
    put("aed_in_usd", settings.aedInUsd); put("aed_in_usdt", settings.aedInUsdt)
    put("btc_in_usd", settings.btcInUsd); put("btc_in_usdt", settings.btcInUsdt)
    put("show_site", settings.showSite); put("show_bot", true); put("use_final", settings.useFinal)
    put("aed_factor", settings.aedFactor); put("rev", rev)
}
