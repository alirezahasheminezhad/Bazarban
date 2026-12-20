package ir.bazarban.app.data

import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import kotlinx.serialization.json.Json

/**
 * همان منبع داده‌ی نسخه‌ی وب: شاخه‌ی data مخزن گیت‌هاب (فایل داده جدا از کد، تا هر
 * به‌روزرسانی قیمت، GitHub Pages را دوباره نسازد). پارامتر _ برای شکستن کش هر دقیقه است.
 */
private const val DATA_URL =
    "https://raw.githubusercontent.com/alirezahasheminezhad/Bazarban/data/data.json"

private val json = Json { ignoreUnknownKeys = true; isLenient = true }

class MarketRepository {
    private val client = HttpClient(Android) {
        install(HttpTimeout) { requestTimeoutMillis = 15_000 }
    }

    suspend fun fetchLatest(): MarketData {
        val bucket = System.currentTimeMillis() / 60_000
        // shortcut: raw.githubusercontent.com serves data.json as text/plain, not
        // application/json, so ktor's ContentNegotiation refuses to auto-transform it
        // (NoTransformationFoundException). Fetch as text and decode manually instead.
        val text = client.get("$DATA_URL?_=$bucket") {
            headers { append(HttpHeaders.CacheControl, "no-cache") }
        }.bodyAsText()
        return json.decodeFromString(text)
    }
}
