package ir.bazarban.app.data

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.roundToInt

/** تحمل انحراف از میانه برای حذف منبع دورافتاده (۵٪)؛ عیناً OUTLIER در نسخه‌ی وب. */
const val FX_OUTLIER = 0.05

private fun roundTo(v: Double, digits: Int): Double =
    BigDecimal.valueOf(v).setScale(digits, RoundingMode.HALF_UP).toDouble()

private fun median(values: List<Double>): Double {
    val q = values.sorted()
    val n = q.size
    return (q[(n - 1) / 2] + q[n / 2]) / 2.0
}

data class FxSourceView(val s: String, val v: Double, val ok: Boolean)

data class AggregateResult(
    val avg: Double,
    val conf: Int?,
    val n: Int,
    val k: Int,
    val sources: List<FxSourceView>,
)

/** معادل aggregate() در وب: منابع دورتر از ۵٪ از میانه در میانگین حساب نمی‌شوند. */
fun aggregate(src: List<FxSourceDto>, tol: Double = FX_OUTLIER, digits: Int = 0): AggregateResult {
    val n = src.size
    val med = median(src.map { it.v })
    var sources = src.map { FxSourceView(it.s, it.v, ok = n == 1 || abs(it.v / med - 1) <= tol) }
    if (sources.none { it.ok }) sources = sources.map { it.copy(ok = true) }
    val kept = sources.filter { it.ok }
    return AggregateResult(
        avg = roundTo(kept.sumOf { it.v } / kept.size, digits),
        conf = if (n == 1) null else (100.0 * kept.size / n).roundToInt(),
        n = n,
        k = kept.size,
        sources = sources,
    )
}

/** نمایی از یک آیتم بعد از اعمال خاموش/روشن‌های کاربر؛ null یعنی همه‌ی منابعش خاموش است. */
data class FxItemView(
    val id: String,
    val name: String,
    val unit: String?,
    val avg: Double?,
    val conf: Int?,
    val n: Int,
    val k: Int,
    val sources: List<FxSourceView>,
)

/** معادل fxOn() در وب: اگر چیزی خاموش نشده همان مقدار محاسبه‌شده‌ی سرور را نگه می‌دارد. */
fun fxOn(item: FxItemDto, off: Set<String>): FxItemView? {
    val src = item.sources.filter { "fx|${item.id}|${it.s}" !in off }
    if (src.size == item.sources.size) {
        return FxItemView(
            item.id, item.name, item.unit,
            avg = item.avg, conf = item.conf,
            n = item.n ?: item.sources.size, k = item.k ?: item.sources.size,
            sources = item.sources.map { FxSourceView(it.s, it.v, ok = true) },
        )
    }
    if (src.isEmpty()) return null
    val agg = aggregate(src, FX_OUTLIER, if (item.unit != null) 2 else 0)
    return FxItemView(item.id, item.name, item.unit, agg.avg, agg.conf, agg.n, agg.k, agg.sources)
}

/** معادل FX_DEF در وب: تنظیمات روش‌های محاسبه‌ی نرخ نهایی ارز، قابل‌ذخیره روی دستگاه. */
data class FxSettings(
    val usd: Boolean = true,
    val usdt: Boolean = true,
    val aed: Boolean = true,
    val btc: Boolean = true,
    val aedInUsd: Boolean = true,
    val aedInUsdt: Boolean = true,
    val btcInUsd: Boolean = true,
    val btcInUsdt: Boolean = true,
    val showSite: Boolean = true,
    val useFinal: Boolean = true,
    val aedFactor: Double = 3.6725,
) {
    /** معادل fxSettings(raw) در وب: فقط مقادیر معتبر را می‌پذیرد، بقیه پیش‌فرض می‌مانند. */
    fun sanitized(): FxSettings = copy(aedFactor = if (aedFactor in 3.0..4.5) aedFactor else 3.6725)
}

data class RateEstimate(
    val on: Boolean,
    val directAvg: Double?,
    val directN: Int,
    val extra: Map<String, Double>,
    val avg: Double?,
    val n: Int,
)

data class AedEstimate(val avg: Double?, val n: Int, val factor: Double, val value: Double?)
data class BtcEstimate(val irtAvg: Double?, val usdAvg: Double?, val nIrt: Int, val nUsd: Int, val value: Double?)

data class RateResult(
    val usd: RateEstimate,
    val usdt: RateEstimate,
    val aed: AedEstimate,
    val btc: BtcEstimate,
    val spread: Double?,
    val dropped: List<String>,
    val rate: Double?,
)

private fun mean(values: List<Double>): Double? = if (values.isEmpty()) null else values.sum() / values.size

/** حذف دورافتاده قبل از میانگین؛ معادل trimOut() در وب. */
private fun trimOut(values: List<Double>): List<Double> {
    if (values.size < 2) return values
    val m = median(values)
    val kept = values.filter { abs(it / m - 1) <= FX_OUTLIER }
    return kept.ifEmpty { values }
}

private fun liveValues(off: Set<String>, group: String, rows: List<FxSourceDto>): List<Double> {
    val seen = LinkedHashMap<String, Double>()
    rows.forEach { if ("fx|$group|${it.s}" !in off && it.v > 0) seen.putIfAbsent(it.s, it.v) }
    return trimOut(seen.values.toList())
}

private const val FX_NAME_USD = "دلار"
private const val FX_NAME_USDT = "تتر"
private const val FX_NAME_AED = "درهم"
private const val FX_NAME_BTC = "بیت‌کوین"

/** معادل computeRate() در وب (آینه‌ی fx_rate.py): نرخ نهایی از میانگین تا ۴ برآورد (دلار/تتر/درهم/بیت‌کوین). */
fun computeRate(fx: FxDataDto?, off: Set<String>, settings: FxSettings): RateResult {
    val itemsById = (fx?.items ?: emptyList()).associateBy({ it.id }, { it.sources })

    val aedValues = if (settings.aed) liveValues(off, "aed", itemsById["aed"].orEmpty()) else emptyList()
    val aedAvg = mean(aedValues)
    val aed = AedEstimate(aedAvg, aedValues.size, settings.aedFactor, aedAvg?.let { it * settings.aedFactor })

    val irtValues = if (settings.btc) liveValues(off, "btc_irt", fx?.btc?.toman.orEmpty()) else emptyList()
    val usdValues = if (settings.btc) liveValues(off, "btc_usd", fx?.btc?.usd.orEmpty()) else emptyList()
    val irtAvg = mean(irtValues)
    val usdAvg = mean(usdValues)
    val btc = BtcEstimate(irtAvg, usdAvg, irtValues.size, usdValues.size, if (irtAvg != null && usdAvg != null) irtAvg / usdAvg else null)

    fun estimateFor(currency: String, on: Boolean, inUsd: Boolean, inUsdt: Boolean): RateEstimate {
        val direct = if (on) liveValues(off, currency, itemsById[currency].orEmpty()) else emptyList()
        val extra = LinkedHashMap<String, Double>()
        if (on && inUsd && settings.aed && aed.value != null) extra["aed"] = aed.value
        if (on && inUsdt && settings.btc && btc.value != null) extra["btc"] = btc.value
        val values = direct + extra.values
        return RateEstimate(on, mean(direct), direct.size, extra, mean(values), values.size)
    }

    val usd = estimateFor("usd", settings.usd, settings.aedInUsd, settings.btcInUsd)
    val usdt = estimateFor("usdt", settings.usdt, settings.aedInUsdt, settings.btcInUsdt)

    val est = linkedMapOf(
        "usd" to usd.directAvg, "usdt" to usdt.directAvg, "aed" to aed.value, "btc" to btc.value,
    ).filterValues { it != null && it > 0 }.mapValues { it.value!! }

    val estList = est.entries.toList()
    val spread = if (estList.size > 1) {
        val vs = estList.map { it.value }
        vs.max() / vs.min() - 1
    } else null

    val med = if (estList.isEmpty()) null else median(estList.map { it.value })
    val dropped = if (med == null) emptyList() else estList.filter { abs(it.value / med - 1) > FX_OUTLIER }.map { it.key }
    var kept = estList.filter { it.key !in dropped }.map { it.value }
    var finalDropped = dropped
    if (kept.isEmpty()) {
        kept = estList.map { it.value }
        finalDropped = emptyList()
    }
    val rate = mean(kept)

    return RateResult(usd, usdt, aed, btc, spread, finalDropped, rate)
}

fun fxLabel(key: String): String = when (key) {
    "usd" -> FX_NAME_USD
    "usdt" -> FX_NAME_USDT
    "aed" -> FX_NAME_AED
    "btc" -> FX_NAME_BTC
    else -> key
}
