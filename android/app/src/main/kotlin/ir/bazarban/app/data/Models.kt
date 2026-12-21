package ir.bazarban.app.data

import kotlinx.serialization.Serializable

/** شکل داده‌ی data.json که از شاخه‌ی data مخزن گیت‌هاب خوانده می‌شود (همان قرارداد نسخه‌ی وب). */
@Serializable
data class MarketData(
    val usd_per_ton: Double? = null,
    val usd_toman: Double? = null,
    val pepper_usd_per_ton: Double? = null,
    val updated: String? = null,
    val history: List<HistoryEntryDto> = emptyList(),
    val fx: FxDataDto? = null,
    val world: WorldDto? = null,
)

@Serializable
data class FxSourceDto(val s: String, val v: Double)

/**
 * یک گروه ارزی/کالایی (دلار، تتر، درهم، طلا، سکه، …)؛ معادل آیتم‌های fx.items در نسخه‌ی وب.
 * avg/conf/n/k از قبل توسط اسکریپت سرور محاسبه شده‌اند؛ فقط وقتی کاربر منبعی را خاموش کند
 * دوباره محلی با aggregate() حساب می‌شوند (مثل fxOn در وب).
 */
@Serializable
data class FxItemDto(
    val id: String,
    val name: String,
    val unit: String? = null,
    val avg: Double? = null,
    val conf: Int? = null,
    val n: Int? = null,
    val k: Int? = null,
    val sources: List<FxSourceDto> = emptyList(),
)

@Serializable
data class FxBtcDto(
    val toman: List<FxSourceDto> = emptyList(),
    val usd: List<FxSourceDto> = emptyList(),
)

@Serializable
data class FxDataDto(
    val items: List<FxItemDto> = emptyList(),
    val btc: FxBtcDto? = null,
    val updated: String? = null,
)

/** قیمت مرجع جهانی (data.world در وب)؛ فقط فیلدهایی که در renderWorld() نمایش داده می‌شوند. */
@Serializable
data class WorldIpcItemDto(val name: String, val name_fa: String? = null, val usd_ton: Double = 0.0)

@Serializable
data class WorldIpcDto(val date: String? = null, val items: List<WorldIpcItemDto> = emptyList())

@Serializable
data class WorldSpicesBoardItemDto(
    val spice: String,
    val market: String,
    val market_fa: String? = null,
    val grade: String,
    val grade_fa: String? = null,
    val inr_kg: Double = 0.0,
    val usd_ton: Double = 0.0,
)

@Serializable
data class WorldSpicesBoardDto(val date: String? = null, val items: List<WorldSpicesBoardItemDto> = emptyList())

@Serializable
data class WorldSpicesWeeklyItemDto(
    val spice: String,
    val market: String,
    val market_fa: String? = null,
    val inr_kg: Double = 0.0,
    val prev_week: Double = 0.0,
    val prev_month: Double = 0.0,
    val last_year: Double = 0.0,
)

@Serializable
data class WorldSpicesWeeklyDto(val date: String? = null, val items: List<WorldSpicesWeeklyItemDto> = emptyList())

@Serializable
data class WorldGoviItemDto(val spice: String, val market: String, val market_fa: String? = null, val lkr_kg: Double = 0.0, val prev: Double = 0.0)

@Serializable
data class WorldGoviDto(val date: String? = null, val items: List<WorldGoviItemDto> = emptyList())

@Serializable
data class WorldManualItemDto(val name: String, val name_fa: String? = null, val source: String? = null, val price: Double = 0.0, val unit: String? = null, val date: String? = null)

@Serializable
data class WorldManualDto(val date: String? = null, val items: List<WorldManualItemDto> = emptyList())

@Serializable
data class WorldArmPkItemDto(
    val commodity: String,
    val market: String,
    val market_fa: String? = null,
    val kg_min: Double = 0.0,
    val kg_max: Double = 0.0,
    val date: String? = null,
    val outlier: Boolean = false,
)

@Serializable
data class WorldArmPkDto(val date: String? = null, val items: List<WorldArmPkItemDto> = emptyList())

@Serializable
data class WorldDto(
    val updated: String? = null,
    val ipc: WorldIpcDto? = null,
    val spices_board: WorldSpicesBoardDto? = null,
    val spices_weekly: WorldSpicesWeeklyDto? = null,
    val govi: WorldGoviDto? = null,
    val manual: WorldManualDto? = null,
    val arm_pk: WorldArmPkDto? = null,
)

@Serializable
data class HistoryEntryDto(
    val t: String,
    val p: Double = 0.0,
    val r: Double = 0.0,
    val b: Double? = null,
)

/** یک ثبت در نمودار تاریخچه؛ معادل شیء history در جاوااسکریپت نسخه‌ی وب. */
data class HistoryPoint(
    val timeMillis: Long,
    val priceUsdPerTon: Double,
    val rateTomanPerUsd: Double,
    val pepperUsdPerTon: Double?,
)

enum class CostType(val label: String) {
    PCT("درصد از مبدأ"),
    CONT("ثابت هر کانتینر"),
    TON("ثابت هر تن"),
    KG("ثابت هر کیلو"),
    ALL("ثابت کل محموله"),
}

/**
 * یک ردیف هزینه‌ی تبدیل/ورود به ایران؛ دقیقاً معادل newCosts() در نسخه‌ی وب.
 * عمداً immutable است: ویرایش با copy() و جایگزینی در SnapshotStateList انجام می‌شود
 * تا Compose تغییر را تشخیص دهد (جهش فیلدهای داخلی یک آیتم دیده نمی‌شود).
 */
data class CostRow(
    val id: Int,
    val enabled: Boolean = true,
    val name: String,
    val type: CostType,
    val value: Double = 0.0,
)

fun defaultCosts() = mutableListOf(
    CostRow(id = 0, name = "هزینه تبدیل ارز", type = CostType.PCT),
    CostRow(id = 1, name = "حمل بین‌المللی", type = CostType.CONT),
    CostRow(id = 2, name = "بیمه", type = CostType.PCT),
    CostRow(id = 3, name = "گمرک", type = CostType.PCT),
    CostRow(id = 4, name = "ترخیص", type = CostType.CONT),
    CostRow(id = 5, name = "انبارداری", type = CostType.TON),
    CostRow(id = 6, name = "هزینه بنگاه‌داری", type = CostType.PCT),
    CostRow(id = 7, name = "حمل داخلی", type = CostType.CONT),
)

enum class ProductKey(val field: String, val displayName: String, val source: String) {
    TURMERIC(field = "p", displayName = "زردچوبه قلم", source = "NCDEX"),
    PEPPER(field = "b", displayName = "فلفل سیاه نکوبیده (قلم)", source = "NCDEX هند · قرارداد آتی Pepper"),
}

/** نتیجه‌ی محاسبه‌ی قیمت تمام‌شده؛ معادل خروجی model() در نسخه‌ی وب. */
data class CostPart(val name: String, val amountToman: Double, val isDimmed: Boolean = false)

data class PricingResult(
    val totalTons: Double,
    val goodsUsd: Double,
    val originUsd: Double,
    val originToman: Double,
    val parts: List<CostPart>,
    val totalToman: Double,
    val perKgToman: Double,
)
