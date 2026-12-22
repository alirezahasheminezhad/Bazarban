package ir.bazarban.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.bazarban.app.data.HistResult
import ir.bazarban.app.data.HistoryApi
import ir.bazarban.app.data.XlsxCol
import ir.bazarban.app.data.XlsxFormat
import ir.bazarban.app.data.XlsxSheet
import ir.bazarban.app.data.buildCsv
import ir.bazarban.app.data.buildXlsx
import ir.bazarban.app.ui.theme.Accent
import ir.bazarban.app.ui.theme.CardBg
import ir.bazarban.app.ui.theme.DownRed
import ir.bazarban.app.ui.theme.MutedColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/*
 * ابزار «تاریخچه‌ی کامل ادمین»؛ معادل اندرویدی app/history-full.js (API: bazarban-history-worker.mjs).
 * shortcut: بدون نمودار، بازه‌ی دلخواه شمسی و فیلتر تک‌منبع؛ اگر لازم شد همین‌جا اضافه شود.
 * جدول‌ها مثل حالت موبایل خود سایت کارت «برچسب: مقدار» هستند.
 */

private enum class HTab(val label: String) {
    RATES("نرخ‌ها"), FINAL("نرخ نهایی"), SPICE("زردچوبه و فلفل"), SNAP("لحظه‌ای"),
    SRC("منابع و سلامت"), WORLD("قیمت‌های جهانی"), EXPORT("خروجی کامل"),
}

private enum class RangePreset(val label: String) {
    TODAY("امروز"), YDAY("دیروز"), H24("۲۴ ساعت"), D7("۷ روز"), D30("۳۰ روز"), ALL("همه"),
}

private val HIST_ORDER = listOf("usd", "usdt", "aed", "gold", "coin", "afn", "pkr", "brent", "btc_toman", "btc_usd")
private val HIST_NAMES = mapOf(
    "usd" to "دلار", "usdt" to "تتر", "aed" to "درهم", "gold" to "طلای ۱۸ عیار", "coin" to "سکه تمام",
    "afn" to "افغانی", "pkr" to "روپیه پاکستان", "brent" to "نفت برنت",
    "btc_toman" to "بیت‌کوین (تومان)", "btc_usd" to "بیت‌کوین (دلار)",
)
private fun histName(id: String) = HIST_NAMES[id] ?: id

private val TEHRAN: ZoneId = ZoneId.of("Asia/Tehran")

/** null در from یعنی «همه». زمان‌ها بدون کسر ثانیه‌اند چون سرور رشته‌ای مقایسه می‌کند. */
private fun rangeOf(preset: RangePreset): Pair<String?, String> {
    val now = ZonedDateTime.now(TEHRAN).truncatedTo(ChronoUnit.SECONDS)
    val todayStart = now.toLocalDate().atStartOfDay(TEHRAN)
    val from = when (preset) {
        RangePreset.TODAY -> todayStart
        RangePreset.YDAY -> todayStart.minusDays(1)
        RangePreset.H24 -> now.minusHours(24)
        RangePreset.D7 -> now.minusDays(7)
        RangePreset.D30 -> now.minusDays(30)
        RangePreset.ALL -> null
    }
    val to = if (preset == RangePreset.YDAY) todayStart else now
    return from?.toInstant()?.toString() to to.toInstant().toString()
}

private fun rangeParams(preset: RangePreset): Map<String, String> {
    val (from, to) = rangeOf(preset)
    return buildMap { from?.let { put("from", it) }; put("to", to) }
}

private fun tsMillis(ts: String?): Long? = ts?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
private fun JsonObject.num(key: String): Double? = (this[key] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()
private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
/** همان قاعده‌ی ارقام اعشار سایت (fmt). */
private fun fmtNum(v: Double?): String {
    if (v == null) return "—"
    val a = abs(v)
    val digits = if (v == Math.rint(v) || a >= 1000) 0 else if (a >= 100) 1 else if (a >= 1) 2 else 4
    return fa(v, digits)
}
private fun tsLabel(ts: String?): String {
    val ms = tsMillis(ts) ?: return "—"
    return "${formatJalaliNumeric(ms)}  ${formatTehranTime(ms)}"
}
/** سرور برای وضعیت منابع گاهی true/false و گاهی ۱/۰ می‌دهد. */
private fun JsonObject.truthy(key: String): Boolean = str(key).let { it == "true" || it == "1" }
private fun JsonObject.rows(key: String = "rows"): List<JsonObject> = (this[key] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()

/** همه‌ی صفحه‌ها؛ با خطا پرتاب می‌کند تا هیچ‌وقت فایل ناقص ساخته نشود. */
private suspend fun HistoryApi.allRows(path: String, params: Map<String, String>, pageSize: Int = 5000, onProgress: ((Int, Int?) -> Unit)? = null): JsonObject =
    when (val r = getAllPages(path, params + ("order" to "asc"), pageSize = pageSize, onProgress = onProgress)) {
        is HistResult.Success -> r.json
        HistResult.Unauthorized -> error("توکن نامعتبر است؛ دوباره وارد شوید.")
        is HistResult.Error -> error(r.message)
    }

private const val XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

@Composable
fun HistoryScreen() {
    val context = LocalContext.current
    val api = remember { HistoryApi(context) }
    var hasToken by remember { mutableStateOf(api.loadToken() != null) }

    var rejected by remember { mutableStateOf(false) }
    if (!hasToken) {
        TokenGate(rejected) { token -> api.saveToken(token); hasToken = true }
        return
    }
    val onUnauthorized = { rejected = true; hasToken = false }

    var tab by rememberSaveable { mutableStateOf(HTab.RATES) }
    var preset by rememberSaveable { mutableStateOf(RangePreset.D7) }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.padding(8.dp)) { Chips(HTab.entries.map { it to it.label }, tab) { tab = it } }
        when (tab) {
            HTab.RATES -> RatesTab(api, preset, { preset = it }, onUnauthorized)
            HTab.FINAL -> FinalTab(api, preset, { preset = it }, onUnauthorized)
            HTab.SPICE -> SpiceTab(api, preset, { preset = it }, onUnauthorized)
            HTab.SNAP -> SnapshotTab(api, onUnauthorized)
            HTab.SRC -> SourcesTab(api, preset, { preset = it }, onUnauthorized)
            HTab.WORLD -> WorldHistoryTab(api, preset, { preset = it }, onUnauthorized)
            HTab.EXPORT -> ExportTab(api, preset) { preset = it }
        }
    }
}

@Composable
private fun TokenGate(rejected: Boolean, onToken: (String) -> Unit) {
    var token by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("توکن ورود به تاریخچه‌ی کامل", style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold))
        Text("این توکن همان توکن تاریخچه‌ی کامل است (جدا از رمز مدیر صفحه‌ی ارز).", color = MutedColor, style = TextStyle(fontSize = 12.sp))
        if (rejected) Text("توکن قبلی پذیرفته نشد.", color = DownRed)
        OutlinedTextField(value = token, onValueChange = { token = it }, label = { Text("توکن") }, singleLine = true)
        Button(onClick = { if (token.isNotBlank()) onToken(token.trim()) }, enabled = token.isNotBlank()) { Text("ورود") }
    }
}

@Composable
private fun <T> Chips(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { (value, label) ->
            OutlinedButton(onClick = { onSelect(value) }) { Text(label, color = if (value == selected) Accent else MutedColor, style = TextStyle(fontSize = 12.sp)) }
        }
    }
}

@Composable
private fun RangeRow(preset: RangePreset, onChange: (RangePreset) -> Unit) = Chips(RangePreset.entries.map { it to it.label }, preset, onChange)

private val BUCKETS = listOf("raw" to "هر ثبت", "hour" to "ساعتی", "day" to "روزانه")

@Composable
private fun MoreRows(shown: Int, limit: Int, onMore: () -> Unit) {
    if (shown >= limit && limit < 1000) OutlinedButton(onClick = onMore) { Text("ردیف‌های بیشتر") }
    else if (shown >= limit) Text("برای ردیف‌های قدیمی‌تر، خروجی اکسل بگیرید.", color = MutedColor, style = TextStyle(fontSize = 12.sp))
}

@Composable
private fun StatsCard(values: List<Double>, newestFirst: Boolean = true) {
    if (values.isEmpty()) return
    val ordered = if (newestFirst) values.asReversed() else values
    val change = ordered.last() - ordered.first()
    DataCard(
        "خلاصه‌ی ردیف‌های نمایش‌داده‌شده",
        listOf(
            "آخرین" to fmtNum(ordered.last()),
            "کمترین" to fmtNum(values.min()),
            "بیشترین" to fmtNum(values.max()),
            "میانگین" to fmtNum(values.average()),
            "تغییر" to (if (change >= 0) "▲ " else "▼ ") + fmtNum(abs(change)),
        ),
    )
}

@Composable
private fun LoadingOrError(status: TabStatus) {
    when (status) {
        is TabStatus.Loading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is TabStatus.Error -> Text(status.message, color = DownRed, modifier = Modifier.padding(16.dp))
        TabStatus.Idle, TabStatus.Loaded -> {}
    }
}

private sealed interface TabStatus {
    data object Idle : TabStatus
    data object Loading : TabStatus
    data object Loaded : TabStatus
    data class Error(val message: String) : TabStatus
}

private fun HistResult.toStatus(onUnauthorized: () -> Unit): Pair<TabStatus, JsonObject?> = when (this) {
    is HistResult.Success -> TabStatus.Loaded to json
    HistResult.Unauthorized -> { onUnauthorized(); TabStatus.Error("توکن نامعتبر شد؛ دوباره وارد کنید.") to null }
    is HistResult.Error -> TabStatus.Error(message) to null
}

@Composable
private fun DataCard(title: String, fields: List<Pair<String, String>>) {
    Card(colors = CardDefaults.cardColors(containerColor = CardBg)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold))
            fields.forEach { (label, value) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(label, color = MutedColor, style = TextStyle(fontSize = 12.sp))
                    Text(value, style = TextStyle(fontSize = 12.sp))
                }
            }
        }
    }
}

/** دکمه‌ی اکسل (و در صورت نیاز CSV از شیت اول). */
@Composable
private fun ExportRow(label: String, fileName: String, csv: Boolean = true, build: suspend (progress: (String) -> Unit) -> List<XlsxSheet>) {
    var running by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    fun export(asCsv: Boolean) {
        running = true
        message = "در حال دریافت…"
        scope.launch {
            try {
                val sheets = build { message = it }
                val bytes = withContext(Dispatchers.Default) { if (asCsv) buildCsv(sheets.first()).toByteArray() else buildXlsx(sheets) }
                shareExportedFile(context, bytes, fileName + if (asCsv) ".csv" else ".xlsx", if (asCsv) "text/csv" else XLSX_MIME)
                message = ""
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "خطا: ${e.message}"
            } finally {
                running = false
            }
        }
    }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { export(false) }, enabled = !running) { Text(label) }
            if (csv) OutlinedButton(onClick = { export(true) }, enabled = !running) { Text("CSV") }
            if (running) CircularProgressIndicator()
        }
        if (message.isNotEmpty()) Text(message, color = MutedColor, style = TextStyle(fontSize = 12.sp))
    }
}

/* ---------------- نرخ‌ها ---------------- */

@Composable
private fun RatesTab(api: HistoryApi, preset: RangePreset, onPreset: (RangePreset) -> Unit, onUnauthorized: () -> Unit) {
    var sel by rememberSaveable { mutableStateOf("usd") }
    var bucketChoice by rememberSaveable { mutableStateOf("raw") }
    var limit by remember(sel, preset, bucketChoice) { mutableStateOf(100) }
    var status by remember { mutableStateOf<TabStatus>(TabStatus.Idle) }
    var rows by remember(sel, preset, bucketChoice) { mutableStateOf<List<JsonObject>>(emptyList()) }
    var sources by remember { mutableStateOf<List<String>>(emptyList()) }
    val isBtc = sel.startsWith("btc_")
    // سرور برای بیت‌کوین میانگین ساعتی/روزانه ندارد
    val bucket = if (isBtc) "raw" else bucketChoice

    LaunchedEffect(sel, preset, bucket, limit) {
        status = TabStatus.Loading
        val params = rangeParams(preset) + ("item" to sel) + ("order" to "desc") + ("limit" to limit.toString())
        val result = if (bucket == "raw") api.get("/matrix", params) else api.get("/series", params + ("bucket" to bucket) + ("src" to "avg"))
        val (st, json) = result.toStatus(onUnauthorized)
        status = st
        if (json != null) {
            rows = json.rows()
            sources = (json["sources"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
        }
    }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Chips(HIST_ORDER.map { it to histName(it) }, sel) { sel = it } }
        item { RangeRow(preset, onPreset) }
        if (!isBtc) item { Chips(BUCKETS, bucket) { bucketChoice = it } }
        item {
            ExportRow("اکسل همین مورد", "bazarban-$sel") { progress ->
                val range = rangeParams(preset)
                val sheet = itemSheetFromJson(sel, api.allRows("/matrix", range + ("item" to sel), pageSize = 1000) { n, _ -> progress("${fa(n.toDouble())} ردیف…") })
                val summary = api.get("/sources", range + ("item" to sel)) as? HistResult.Success ?: error("خلاصه‌ی منابع دریافت نشد")
                listOf(sheet, sourcesSheetFromJson(summary.json))
            }
        }
        item { LoadingOrError(status) }
        // برای بیت‌کوین میانگین آماده‌ای وجود ندارد
        if (!isBtc) item { StatsCard(rows.mapNotNull { it.num(if (bucket == "raw") "avg" else "v") }) }
        items(rows) { row ->
            val fields = mutableListOf<Pair<String, String>>()
            if (bucket == "raw") {
                if (!isBtc) {
                    fields += "میانگین" to fmtNum(row.num("avg"))
                    row.num("conf")?.let { fields += "اطمینان" to "${fa(it)}٪" }
                    row.num("n")?.let { fields += "تعداد منبع" to fa(it) }
                }
                val vals = row["vals"] as? JsonObject
                sources.forEach { s -> fields += s to fmtNum(vals?.num(s)) }
            } else {
                fields += "میانگین" to fmtNum(row.num("v"))
                fields += "کمترین" to fmtNum(row.num("lo"))
                fields += "بیشترین" to fmtNum(row.num("hi"))
                row.num("c")?.let { fields += "تعداد ثبت" to fa(it) }
            }
            DataCard(title = tsLabel(row.str("ts")), fields = fields)
        }
        item { MoreRows(rows.size, limit) { limit = (limit + 300).coerceAtMost(1000) } }
    }
}

private fun sourcesSheetFromJson(json: JsonObject): XlsxSheet {
    val cols = listOf(
        XlsxCol("منبع", 18), XlsxCol("تعداد ثبت", 11), XlsxCol("موفق", 9), XlsxCol("موفقیت ٪", 11, XlsxFormat.PERCENT),
        XlsxCol("کمترین", 14, XlsxFormat.DECIMAL), XlsxCol("بیشترین", 14, XlsxFormat.DECIMAL), XlsxCol("میانگین", 14, XlsxFormat.DECIMAL),
    )
    val outRows = json.rows().map { x ->
        val n = x.num("n") ?: 0.0
        listOf(x.str("src"), n, x.num("okn"), if (n > 0) (x.num("okn") ?: 0.0) / n else null, x.num("lo"), x.num("hi"), x.num("av"))
    }
    return XlsxSheet("خلاصه منابع", cols, outRows)
}

internal fun itemSheetFromJson(id: String, json: JsonObject): XlsxSheet {
    val rows = json.rows()
    val srcs = rows.flatMap { (it["vals"] as? JsonObject)?.keys ?: emptySet() }.distinct().sorted()
    val isBtc = id.startsWith("btc_")
    val fmt = if (id == "brent" || (isBtc && id == "btc_usd")) XlsxFormat.DECIMAL else XlsxFormat.INT
    val cols = buildList {
        add(XlsxCol("تاریخ شمسی", 13)); add(XlsxCol("ساعت (تهران)", 12)); add(XlsxCol("زمان UTC", 21))
        if (!isBtc) { add(XlsxCol("میانگین", 14, fmt)); add(XlsxCol("اطمینان ٪", 11)); add(XlsxCol("تعداد منبع", 11)) }
        srcs.forEach { add(XlsxCol(it, 16, fmt)) }
    }
    val outRows = rows.map { x ->
        val ts = x.str("ts"); val ms = tsMillis(ts)
        buildList<Any?> {
            add(if (ms != null) formatJalaliNumeric(ms) else ""); add(if (ms != null) formatTehranTime(ms) else ""); add(ts ?: "")
            if (!isBtc) { add(x.num("avg")); add(x.num("conf")); add(x.num("n")) }
            val vals = x["vals"] as? JsonObject
            srcs.forEach { s -> add(vals?.num(s)) }
        }
    }
    return XlsxSheet(histName(id), cols, outRows)
}

/* ---------------- نرخ نهایی ---------------- */

@Composable
private fun FinalTab(api: HistoryApi, preset: RangePreset, onPreset: (RangePreset) -> Unit, onUnauthorized: () -> Unit) {
    var bucket by rememberSaveable { mutableStateOf("raw") }
    var limit by remember(preset, bucket) { mutableStateOf(100) }
    var status by remember { mutableStateOf<TabStatus>(TabStatus.Idle) }
    var rows by remember(preset, bucket) { mutableStateOf<List<JsonObject>>(emptyList()) }

    LaunchedEffect(preset, bucket, limit) {
        status = TabStatus.Loading
        val params = rangeParams(preset) + ("order" to "desc") + ("limit" to limit.toString())
        val (st, json) = api.get("/final", if (bucket == "raw") params else params + ("bucket" to bucket)).toStatus(onUnauthorized)
        status = st
        if (json != null) rows = json.rows()
    }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { RangeRow(preset, onPreset) }
        item { Chips(BUCKETS, bucket) { bucket = it } }
        item { ExportRow("اکسل نرخ نهایی", "bazarban-final") { listOf(finalSheetFromJson(api.allRows("/final", rangeParams(preset)))) } }
        item { Text("نرخ نهایی = میانگین ۴ برآورد پس از حذف برآوردی که بیش از ۵٪ از میانه فاصله دارد.", color = MutedColor, style = TextStyle(fontSize = 11.5.sp)) }
        item { LoadingOrError(status) }
        item { StatsCard(rows.mapNotNull { it.num("rate") }) }
        items(rows) { row ->
            val fields = mutableListOf(
                "نرخ نهایی" to fmtNum(row.num("rate")),
                "دلار مستقیم" to fmtNum(row.num("usd_direct")),
                "تتر مستقیم" to fmtNum(row.num("usdt_direct")),
                "دلار از درهم" to fmtNum(row.num("aed_val")),
                "دلار از بیت‌کوین" to fmtNum(row.num("btc_val")),
            )
            if (bucket == "raw") {
                fields += "حذف‌شده" to (row.str("dropped")?.takeIf { it.isNotBlank() } ?: "—")
                fields += "اختلاف برآوردها" to (row.num("spread")?.let { "${fa(it * 100, 2)}٪" } ?: "—")
                fields += "دلار ارزدیجیتال" to fmtNum(row.num("ra"))
            } else {
                fields += "کمترین" to fmtNum(row.num("rate_lo"))
                fields += "بیشترین" to fmtNum(row.num("rate_hi"))
                fields += "تعداد ثبت" to fmtNum(row.num("c"))
            }
            DataCard(title = tsLabel(row.str("ts")), fields = fields)
        }
        item { MoreRows(rows.size, limit) { limit = (limit + 300).coerceAtMost(1000) } }
    }
}

private fun finalSheetFromJson(json: JsonObject): XlsxSheet {
    val rows = json.rows()
    val cols = listOf(
        XlsxCol("تاریخ شمسی", 13), XlsxCol("ساعت (تهران)", 12), XlsxCol("زمان UTC", 21),
        XlsxCol("نرخ نهایی", 15, XlsxFormat.DECIMAL), XlsxCol("دلار مستقیم", 15, XlsxFormat.DECIMAL), XlsxCol("تتر مستقیم", 15, XlsxFormat.DECIMAL),
        XlsxCol("دلار از درهم", 15, XlsxFormat.DECIMAL), XlsxCol("دلار از بیت‌کوین", 16, XlsxFormat.DECIMAL), XlsxCol("برآورد حذف‌شده", 14),
        XlsxCol("اختلاف برآوردها", 14, XlsxFormat.PERCENT), XlsxCol("دلار ارزدیجیتال", 15, XlsxFormat.INT),
    )
    val outRows = rows.map { x ->
        val ts = x.str("ts"); val ms = tsMillis(ts)
        listOf(if (ms != null) formatJalaliNumeric(ms) else "", if (ms != null) formatTehranTime(ms) else "", ts ?: "", x.num("rate"), x.num("usd_direct"), x.num("usdt_direct"), x.num("aed_val"), x.num("btc_val"), x.str("dropped") ?: "", x.num("spread"), x.num("ra"))
    }
    return XlsxSheet("نرخ نهایی بازاربان", cols, outRows)
}

/* ---------------- زردچوبه و فلفل ---------------- */

@Composable
private fun SpiceTab(api: HistoryApi, preset: RangePreset, onPreset: (RangePreset) -> Unit, onUnauthorized: () -> Unit) {
    var limit by remember(preset) { mutableStateOf(100) }
    var status by remember { mutableStateOf<TabStatus>(TabStatus.Idle) }
    var rows by remember(preset) { mutableStateOf<List<JsonObject>>(emptyList()) }

    LaunchedEffect(preset, limit) {
        status = TabStatus.Loading
        val (st, json) = api.get("/spice", rangeParams(preset) + ("order" to "desc") + ("limit" to limit.toString())).toStatus(onUnauthorized)
        status = st
        if (json != null) rows = json.rows()
    }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { RangeRow(preset, onPreset) }
        item { ExportRow("اکسل زردچوبه و فلفل", "bazarban-spice") { listOf(spiceSheetFromJson(api.allRows("/spice", rangeParams(preset)))) } }
        item { Text("قیمت NCDEX هند به روپیه است و با نرخ INR→USD به دلار/تن تبدیل می‌شود.", color = MutedColor, style = TextStyle(fontSize = 11.5.sp)) }
        item { LoadingOrError(status) }
        items(rows) { row ->
            DataCard(
                title = tsLabel(row.str("ts")),
                fields = listOf(
                    "زردچوبه ($/تن)" to fmtNum(row.num("t_usd")),
                    "فلفل ($/تن)" to fmtNum(row.num("p_usd")),
                    "دلار مبنا (تومان)" to fmtNum(row.num("usd_toman")),
                    "نرخ نهایی" to fmtNum(row.num("rate")),
                    "INR→USD" to (row.str("inr_usd") ?: "—"),
                    "زردچوبه (روپیه/۱۰۰kg)" to fmtNum(row.num("t_inr")),
                    "فلفل (روپیه/kg)" to fmtNum(row.num("p_inr")),
                ),
            )
        }
        item { MoreRows(rows.size, limit) { limit = (limit + 300).coerceAtMost(1000) } }
    }
}

private fun spiceSheetFromJson(json: JsonObject): XlsxSheet {
    val rows = json.rows()
    val cols = listOf(
        XlsxCol("تاریخ شمسی", 13), XlsxCol("ساعت (تهران)", 12), XlsxCol("زمان UTC", 21),
        XlsxCol("زردچوبه (دلار/تن)", 18, XlsxFormat.DECIMAL), XlsxCol("فلفل (دلار/تن)", 16, XlsxFormat.DECIMAL),
        XlsxCol("دلار تومان مبنا", 15, XlsxFormat.INT), XlsxCol("نرخ نهایی", 14, XlsxFormat.DECIMAL),
        XlsxCol("INR→USD", 12), XlsxCol("زردچوبه (روپیه/۱۰۰کیلو)", 20, XlsxFormat.DECIMAL), XlsxCol("فلفل (روپیه/کیلو)", 17, XlsxFormat.DECIMAL),
        XlsxCol("قرارداد زردچوبه", 60), XlsxCol("قرارداد فلفل", 60),
    )
    val outRows = rows.map { x ->
        val ts = x.str("ts"); val ms = tsMillis(ts)
        listOf(if (ms != null) formatJalaliNumeric(ms) else "", if (ms != null) formatTehranTime(ms) else "", ts ?: "", x.num("t_usd"), x.num("p_usd"), x.num("usd_toman"), x.num("rate"), x.num("inr_usd"), x.num("t_inr"), x.num("p_inr"), x.str("t_contract"), x.str("p_contract"))
    }
    return XlsxSheet("زردچوبه و فلفل", cols, outRows)
}

/* ---------------- لحظه‌ای ---------------- */

@Composable
private fun SnapshotTab(api: HistoryApi, onUnauthorized: () -> Unit) {
    var status by remember { mutableStateOf<TabStatus>(TabStatus.Idle) }
    var snapshot by remember { mutableStateOf<JsonObject?>(null) }
    var offsetHours by rememberSaveable { mutableStateOf(0) }

    LaunchedEffect(offsetHours) {
        status = TabStatus.Loading
        snapshot = null
        val at = Instant.now().truncatedTo(ChronoUnit.SECONDS).minusSeconds(offsetHours * 3600L)
        val (st, json) = api.get("/snapshot", mapOf("ts" to at.toString())).toStatus(onUnauthorized)
        status = st
        snapshot = json
    }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Chips(listOf(0 to "همین الان", 1 to "۱ ساعت پیش", 6 to "۶ ساعت پیش", 24 to "دیروز همین ساعت"), offsetHours) { offsetHours = it } }
        item {
            // رسیدن به هر لحظه‌ی دلخواه با گام ساعت/روز
            Chips(listOf(24 to "−۱ روز", 1 to "−۱ ساعت", -1 to "+۱ ساعت", -24 to "+۱ روز"), 0) { offsetHours = (offsetHours + it).coerceAtLeast(0) }
        }
        item { LoadingOrError(status) }
        val run = snapshot?.str("run")
        if (snapshot != null && run == null) {
            item { Text("قبل از این زمان داده‌ای ثبت نشده است.", color = MutedColor) }
        }
        run?.let { r ->
            item { DataCard("ثبت انتخاب‌شده", listOf("زمان" to tsLabel(r))) }
            val f = snapshot?.get("final") as? JsonObject
            if (f != null) {
                item {
                    DataCard(
                        "نرخ نهایی بازاربان",
                        listOf(
                            "نرخ نهایی" to fmtNum(f.num("rate")),
                            "دلار مستقیم" to fmtNum(f.num("usd_direct")),
                            "تتر مستقیم" to fmtNum(f.num("usdt_direct")),
                            "دلار از درهم" to fmtNum(f.num("aed_val")),
                            "دلار از بیت‌کوین" to fmtNum(f.num("btc_val")),
                            "حذف‌شده" to (f.str("dropped")?.takeIf { it.isNotBlank() } ?: "—"),
                        ),
                    )
                }
            }
            val sp = snapshot?.get("spice") as? JsonObject
            if (sp != null) item { DataCard("زردچوبه / فلفل ($/تن)", listOf("زردچوبه" to fmtNum(sp.num("t_usd")), "فلفل" to fmtNum(sp.num("p_usd")))) }
            val marketItems = snapshot?.rows("items").orEmpty()
            val btc = snapshot?.rows("btc").orEmpty()
            if (btc.isNotEmpty()) item { DataCard("بیت‌کوین", btc.map { b -> "${b.str("src")} (${if (b.str("kind") == "toman") "تومان" else "دلار"})" to fmtNum(b.num("v")) }) }
            items(marketItems.sortedBy { HIST_ORDER.indexOf(it.str("id")).let { i -> if (i < 0) 99 else i } }) { i ->
                val sources = (i["sources"] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()
                DataCard(
                    title = i.str("name") ?: i.str("id") ?: "",
                    fields = listOf("میانگین" to fmtNum(i.num("avg"))) +
                        sources.map { s -> (s.str("s") ?: "") to (if (!s.truthy("ok")) "جواب نداد" else fmtNum(s.num("v"))) },
                )
            }
        }
    }
}

/* ---------------- منابع و سلامت ---------------- */

@Composable
private fun SourcesTab(api: HistoryApi, preset: RangePreset, onPreset: (RangePreset) -> Unit, onUnauthorized: () -> Unit) {
    var sel by rememberSaveable { mutableStateOf("usd") }
    var status by remember { mutableStateOf<TabStatus>(TabStatus.Idle) }
    var perf by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    var live by remember { mutableStateOf<List<Pair<String, JsonObject>>>(emptyList()) }
    var flips by remember { mutableStateOf<List<JsonObject>>(emptyList()) }

    LaunchedEffect(sel, preset) {
        status = TabStatus.Loading
        perf = emptyList()
        val (st, json) = api.get("/sources", rangeParams(preset) + ("item" to sel)).toStatus(onUnauthorized)
        status = st
        perf = json?.rows().orEmpty()
    }
    LaunchedEffect(Unit) {
        val (_, json) = api.get("/health").toStatus(onUnauthorized)
        val liveObj = json?.get("live") as? JsonObject
        live = liveObj?.entries?.mapNotNull { e -> (e.value as? JsonObject)?.let { e.key to it } }?.sortedBy { it.first }.orEmpty()
        flips = json?.rows("flips").orEmpty()
    }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Chips(HIST_ORDER.filter { !it.startsWith("btc_") }.map { it to histName(it) }, sel) { sel = it } }
        item { RangeRow(preset, onPreset) }
        item { LoadingOrError(status) }
        item { Text("عملکرد هر منبع", style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold)) }
        items(perf) { x ->
            val n = x.num("n") ?: 0.0; val okn = x.num("okn") ?: 0.0
            val pct = if (n > 0) okn * 100 / n else 0.0
            DataCard(
                title = x.str("src") ?: "",
                fields = listOf(
                    "تعداد ثبت" to fa(n),
                    "موفقیت" to "${fa(pct, 0)}٪",
                    "کمترین" to fmtNum(x.num("lo")),
                    "بیشترین" to fmtNum(x.num("hi")),
                    "میانگین" to fmtNum(x.num("av")),
                ),
            )
        }
        item { HorizontalDivider() }
        item { Text("وضعیت زنده‌ی منابع", style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold)) }
        items(live) { (key, v) ->
            val worked = v.truthy("worked")
            DataCard(title = key, fields = listOf("وضعیت" to (if (worked) "سالم" else "قطع"), "شکست‌های پیاپی" to fa(v.num("fails") ?: 0.0)))
        }
        if (flips.isNotEmpty()) {
            item { Text("آخرین تغییرات (قطع/وصل شدن منابع)", style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold)) }
            items(flips) { f ->
                val worked = f.truthy("worked")
                DataCard(title = tsLabel(f.str("ts")), fields = listOf((f.str("key") ?: "") to (if (worked) "دوباره وصل شد" else "قطع شد")))
            }
        }
    }
}

/* ---------------- قیمت‌های جهانی ---------------- */

@Composable
private fun WorldHistoryTab(api: HistoryApi, preset: RangePreset, onPreset: (RangePreset) -> Unit, onUnauthorized: () -> Unit) {
    var status by remember { mutableStateOf<TabStatus>(TabStatus.Idle) }
    var rows by remember(preset) { mutableStateOf<List<JsonObject>>(emptyList()) }
    var query by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(preset) {
        status = TabStatus.Loading
        val (st, json) = api.get("/world", rangeParams(preset) + ("src" to "avg") + ("order" to "desc") + ("limit" to "500")).toStatus(onUnauthorized)
        status = st
        if (json != null) rows = json.rows()
    }
    val filtered = rows.filter { x -> query.isBlank() || listOf(x.str("name"), x.str("market"), x.str("src")).joinToString(" ").contains(query, ignoreCase = true) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { RangeRow(preset, onPreset) }
        item { OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("جستجو در کالا و بازار") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
        item { ExportRow("اکسل قیمت‌های جهانی", "bazarban-world") { listOf(worldSheetFromJson(api.allRows("/world", rangeParams(preset) + ("src" to "avg")))) } }
        item { LoadingOrError(status) }
        items(filtered) { x ->
            DataCard(
                title = "${x.str("name") ?: ""} · ${x.str("market") ?: ""}",
                fields = listOf(
                    "تاریخ قیمت" to (x.str("date") ?: "—"),
                    "کمترین" to fmtNum(x.num("vmin")),
                    "بیشترین" to fmtNum(x.num("vmax")),
                    "واحد" to (x.str("unit") ?: ""),
                ),
            )
        }
    }
}

private fun worldSheetFromJson(json: JsonObject): XlsxSheet {
    val rows = json.rows()
    val cols = listOf(
        XlsxCol("منبع", 12), XlsxCol("کالا", 30), XlsxCol("بازار", 16), XlsxCol("تاریخ قیمت", 13),
        XlsxCol("کمترین", 12, XlsxFormat.DECIMAL), XlsxCol("بیشترین", 12, XlsxFormat.DECIMAL), XlsxCol("واحد", 10),
        XlsxCol("اولین ثبت (شمسی)", 14), XlsxCol("ساعت", 10),
    )
    val outRows = rows.map { x ->
        val ms = tsMillis(x.str("seen"))
        listOf(x.str("src"), x.str("name"), x.str("market"), x.str("date"), x.num("vmin"), x.num("vmax"), x.str("unit"), ms?.let { formatJalaliNumeric(it) }, ms?.let { formatTehranTime(it) })
    }
    return XlsxSheet("قیمت‌های جهانی", cols, outRows)
}

/* ---------------- خروجی اکسل کامل ---------------- */

@Composable
private fun ExportTab(api: HistoryApi, preset: RangePreset, onPreset: (RangePreset) -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("خروجی اکسل کامل", style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold))
        Text("همه‌ی نرخ‌ها با مقدار هر منبع، نرخ نهایی، زردچوبه و فلفل و قیمت‌های جهانی؛ هر کدام یک شیت جدا.", color = MutedColor, style = TextStyle(fontSize = 12.5.sp))
        RangeRow(preset, onPreset)
        ExportRow("ساخت فایل اکسل کامل", "bazarban-full", csv = false) { progress ->
            val range = rangeParams(preset)
            val sheets = mutableListOf<XlsxSheet>()
            for (id in HIST_ORDER) {
                progress("در حال دریافت: ${histName(id)}…")
                val json = api.allRows("/matrix", range + ("item" to id), pageSize = 1000) { n, t -> progress("${histName(id)}: ${fa(n.toDouble())} از ${fa((t ?: n).toDouble())}") }
                itemSheetFromJson(id, json).takeIf { it.rows.isNotEmpty() }?.let { sheets += it }
            }
            progress("نرخ نهایی…")
            sheets += finalSheetFromJson(api.allRows("/final", range))
            progress("زردچوبه و فلفل…")
            sheets += spiceSheetFromJson(api.allRows("/spice", range))
            progress("قیمت‌های جهانی…")
            sheets += worldSheetFromJson(api.allRows("/world", range + ("src" to "avg")))
            progress("ساخت فایل…")
            sheets
        }
    }
}
