package ir.bazarban.app.data

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.http.HttpHeaders
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/**
 * همان منبع داده‌ی نسخه‌ی وب: شاخه‌ی data مخزن گیت‌هاب (فایل داده جدا از کد، تا هر
 * به‌روزرسانی قیمت، GitHub Pages را دوباره نسازد). پارامتر _ برای شکستن کش هر دقیقه است.
 */
private const val DATA_URL =
    "https://raw.githubusercontent.com/alirezahasheminezhad/Bazarban/data/data.json"

class MarketRepository {
    private val client = HttpClient(Android) {
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true; isLenient = true })
        }
        install(HttpTimeout) { requestTimeoutMillis = 15_000 }
    }

    suspend fun fetchLatest(): MarketData {
        val bucket = System.currentTimeMillis() / 60_000
        return client.get("$DATA_URL?_=$bucket") {
            headers { append(HttpHeaders.CacheControl, "no-cache") }
        }.body()
    }
}
