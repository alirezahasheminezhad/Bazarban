package ir.bazarban.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.bazarban.app.data.CostRow
import ir.bazarban.app.data.HistoryMetric
import ir.bazarban.app.data.HistoryPoint
import ir.bazarban.app.data.PricingEngine
import ir.bazarban.app.data.ProductKey
import ir.bazarban.app.ui.theme.Accent
import ir.bazarban.app.ui.theme.InkColor
import ir.bazarban.app.ui.theme.LineColor
import ir.bazarban.app.ui.theme.MutedColor
import ir.bazarban.app.ui.theme.SoftBlue

val HistoryMetric.label: String
    get() = when (this) {
        HistoryMetric.PER_KG -> "قیمت نهایی هر کیلو"
        HistoryMetric.USD_PER_TON -> "دلار هر تن"
        HistoryMetric.RATE -> "نرخ دلار"
    }

/** پارامترهای محاسبه‌ی قیمت که برای بازمحاسبه‌ی هر نقطه‌ی تاریخچه با تنظیمات فعلی لازم است. */
data class PricingParams(
    val tonsPerContainer: Double,
    val containerCount: Double,
    val originOn: Boolean,
    val originPct: Double,
    val originFixedUsd: Double,
    val costs: List<CostRow>,
)

private data class ChartPoint(
    val timeMillis: Long,
    val usdPerTon: Double,
    val rateTomanPerUsd: Double,
    val perKgToman: Double,
)

/** تاریخچه با هزینه‌های فعلی محاسبه می‌شود؛ نقاطی که این محصول قیمتی ندارد (مثل فلفل بدون داده) رد می‌شوند. */
private fun buildChartPoints(
    points: List<HistoryPoint>,
    key: ProductKey,
    params: PricingParams,
): List<ChartPoint> = points.mapNotNull { h ->
    val usd = if (key == ProductKey.TURMERIC) h.priceUsdPerTon else h.pepperUsdPerTon ?: return@mapNotNull null
    val perKg = PricingEngine.calculate(
        priceUsdPerTon = usd,
        rateTomanPerUsd = h.rateTomanPerUsd,
        tonsPerContainer = params.tonsPerContainer,
        containerCount = params.containerCount,
        originCostsEnabled = params.originOn,
        originPctOfGoods = params.originPct,
        originFixedUsdPerContainer = params.originFixedUsd,
        costs = params.costs,
    ).perKgToman
    ChartPoint(h.timeMillis, usd, h.rateTomanPerUsd, perKg)
}

private fun ChartPoint.valueFor(metric: HistoryMetric) = when (metric) {
    HistoryMetric.PER_KG -> perKgToman
    HistoryMetric.USD_PER_TON -> usdPerTon
    HistoryMetric.RATE -> rateTomanPerUsd
}

/**
 * نمودار تعاملی تاریخچه‌ی قیمت: با کشیدن انگشت روی نمودار، خط راهنما و باکس اطلاعات دقیق
 * (تاریخ و ساعت شمسی + شکست کامل قیمت در آن لحظه) نمایش داده می‌شود — معادل رفتار هاور موس در وب.
 */
@Composable
fun HistoryChart(
    points: List<HistoryPoint>,
    productKey: ProductKey,
    metric: HistoryMetric,
    pricingParams: PricingParams,
    modifier: Modifier = Modifier,
) {
    val chartPoints = remember(points, productKey, pricingParams) {
        buildChartPoints(points, productKey, pricingParams)
    }

    if (chartPoints.size < 2) {
        Text(
            "داده‌ی کافی برای رسم نمودار موجود نیست",
            color = MutedColor,
            style = TextStyle(fontSize = 13.sp),
            modifier = modifier.padding(16.dp),
        )
        return
    }

    var selectedIndex by remember(chartPoints) { mutableIntStateOf(chartPoints.lastIndex) }

    val values = chartPoints.map { it.valueFor(metric) }
    val minV = values.min()
    val maxV = values.max()
    val span = (maxV - minV).let { if (it == 0.0) 1.0 else it }

    Box(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .pointerInput(chartPoints) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        selectedIndex = indexForX(down.position.x, size.width, chartPoints.size)
                        drag(down.id) { change ->
                            selectedIndex = indexForX(change.position.x, size.width, chartPoints.size)
                            change.consume()
                        }
                    }
                },
        ) {
            val stepX = if (chartPoints.size > 1) size.width / (chartPoints.size - 1) else 0f
            val path = Path()
            chartPoints.forEachIndexed { i, cp ->
                val x = i * stepX
                val y = size.height - ((cp.valueFor(metric) - minV) / span * size.height).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = Accent, style = Stroke(width = 4f))

            val selX = selectedIndex * stepX
            val selY = size.height - ((chartPoints[selectedIndex].valueFor(metric) - minV) / span * size.height).toFloat()
            drawLine(LineColor, Offset(selX, 0f), Offset(selX, size.height), strokeWidth = 2f)
            drawCircle(Accent, radius = 7f, center = Offset(selX, selY))
        }

        val sel = chartPoints[selectedIndex]
        Column(
            modifier = Modifier
                .padding(top = 4.dp)
                .background(SoftBlue, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text(
                formatJalaliDateTime(sel.timeMillis),
                style = TextStyle(fontSize = 12.sp, color = MutedColor),
            )
            Text(
                "${fa(sel.usdPerTon)} دلار/تن · ${fa(sel.rateTomanPerUsd)} تومان/دلار · ${tm(sel.perKgToman)}/کیلو",
                style = TextStyle(fontSize = 13.sp, color = InkColor),
            )
        }
    }
}

private fun indexForX(x: Float, widthPx: Int, count: Int): Int {
    if (count <= 1) return 0
    val stepX = widthPx / (count - 1).toFloat()
    val idx = (x / stepX).toInt().coerceIn(0, count - 1)
    return idx
}
