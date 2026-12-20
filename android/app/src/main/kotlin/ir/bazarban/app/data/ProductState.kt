package ir.bazarban.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class HistoryMetric { PER_KG, USD_PER_TON, RATE }

/** نگه‌دارنده‌ی وضعیت قابل‌ویرایش هر محصول روی صفحه؛ معادل شیء P[k] در نسخه‌ی وب. */
class ProductState(val key: ProductKey, defaultPrice: Double) {
    var price by mutableDoubleStateOf(defaultPrice)
    var isAuto by mutableStateOf(true)

    var tonsPerContainer by mutableDoubleStateOf(25.0)
    var containerCount by mutableDoubleStateOf(1.0)

    var originOn by mutableStateOf(true)
    var originPct by mutableDoubleStateOf(10.0)
    var originFixedUsd by mutableDoubleStateOf(0.0)

    val costs = mutableStateListOf<CostRow>().apply { addAll(defaultCosts()) }
    var nextCostId = costs.size

    var metric by mutableStateOf(HistoryMetric.PER_KG)

    fun setAutoPrice(p: Double) {
        if (isAuto) price = p
    }
}
