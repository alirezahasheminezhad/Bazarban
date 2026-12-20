package ir.bazarban.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ir.bazarban.app.data.HistoryEntryDto
import ir.bazarban.app.data.HistoryPoint
import ir.bazarban.app.data.LocalHistoryStore
import ir.bazarban.app.data.MarketRepository
import ir.bazarban.app.data.ProductKey
import ir.bazarban.app.data.ProductState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.format.DateTimeParseException

/** هر ۵ دقیقه، دقیقاً مثل setInterval(loadMarketData, 300000) در نسخه‌ی وب. */
private const val REFRESH_INTERVAL_MS = 5 * 60 * 1000L

sealed interface LoadStatus {
    data object Loading : LoadStatus
    data class Loaded(val updatedLabel: String) : LoadStatus
    data class Failed(val message: String) : LoadStatus
}

class MarketViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = MarketRepository()
    private val localStore = LocalHistoryStore(app)

    var status by mutableStateOf<LoadStatus>(LoadStatus.Loading)
        private set

    var rateTomanPerUsd by mutableStateOf(1.0)
        private set

    var hasPepperPrice by mutableStateOf(false)
        private set

    val turmeric = ProductState(ProductKey.TURMERIC, defaultPrice = 1800.0)
    val pepper = ProductState(ProductKey.PEPPER, defaultPrice = 7000.0)

    private var fileHistory: List<HistoryEntryDto> = emptyList()
    private var localHistory: List<HistoryEntryDto> = emptyList()

    init {
        viewModelScope.launch {
            localHistory = localStore.load()
        }
        viewModelScope.launch {
            while (true) {
                refreshOnce()
                delay(REFRESH_INTERVAL_MS)
            }
        }
    }

    private suspend fun refreshOnce() {
        runCatching { repository.fetchLatest() }
            .onSuccess { data ->
                val price = data.usd_per_ton
                val rate = data.usd_toman
                if (price == null || price <= 0 || rate == null || rate <= 0) {
                    status = LoadStatus.Failed("قیمت یا نرخ ارز معتبر نیست")
                    return
                }
                rateTomanPerUsd = rate
                turmeric.setAutoPrice(price)
                data.pepper_usd_per_ton?.takeIf { it > 0 }?.let { p ->
                    hasPepperPrice = true
                    pepper.setAutoPrice(p)
                }
                fileHistory = data.history
                status = LoadStatus.Loaded(formatUpdatedLabel(data.updated))
            }
            .onFailure { e ->
                status = LoadStatus.Failed(e.message ?: "خطا در دریافت اطلاعات")
            }
    }

    /** معادل allHist() در نسخه‌ی وب: ادغام تاریخچه‌ی فایل سرور و ثبت‌های محلی، مرتب بر اساس زمان. */
    fun combinedHistory(): List<HistoryPoint> =
        (fileHistory + localHistory)
            .mapNotNull { h ->
                val millis = parseIsoMillis(h.t) ?: return@mapNotNull null
                if (h.p <= 0 || h.r <= 0) return@mapNotNull null
                HistoryPoint(millis, h.p, h.r, h.b?.takeIf { it > 0 })
            }
            .sortedBy { it.timeMillis }

    fun saveCurrentAsHistoryEntry() {
        viewModelScope.launch {
            val entry = HistoryEntryDto(
                t = Instant.now().toString(),
                p = turmeric.price,
                r = rateTomanPerUsd,
                b = pepper.price.takeIf { hasPepperPrice },
            )
            localStore.append(entry)
            localHistory = localStore.load()
        }
    }

    fun deleteLocalHistoryEntry(timestamp: String) {
        viewModelScope.launch {
            localStore.remove(timestamp)
            localHistory = localStore.load()
        }
    }

    private fun parseIsoMillis(t: String): Long? = try {
        Instant.parse(t).toEpochMilli()
    } catch (_: DateTimeParseException) {
        null
    }

    /** به‌جای نمایش رشته‌ی خام ISO (مثل «۲۰۲۶-۱۲-۲۰T۲۰:۰۱...»)، تاریخ و ساعت شمسی خوانا نشان می‌دهد. */
    private fun formatUpdatedLabel(updated: String?): String {
        val millis = updated?.let(::parseIsoMillis) ?: return "به‌روزرسانی نامشخص"
        return ir.bazarban.app.ui.formatJalaliDateTime(millis)
    }
}
