package ir.bazarban.app.data

/**
 * پورت مستقیم تابع model(k, price, rate) از index.html نسخه‌ی وب.
 * هیچ عددی گرد یا تقریب اضافه نمی‌شود؛ فقط همان فرمول‌ها.
 */
object PricingEngine {
    fun calculate(
        priceUsdPerTon: Double,
        rateTomanPerUsd: Double,
        tonsPerContainer: Double,
        containerCount: Double,
        originCostsEnabled: Boolean,
        originPctOfGoods: Double,
        originFixedUsdPerContainer: Double,
        costs: List<CostRow>,
    ): PricingResult {
        val totalTons = tonsPerContainer * containerCount
        val goods = priceUsdPerTon * totalTons

        val originExtra = if (originCostsEnabled) {
            goods * originPctOfGoods / 100 + originFixedUsdPerContainer * containerCount
        } else 0.0

        val origin = goods + originExtra
        val base = origin * rateTomanPerUsd

        val parts = mutableListOf(
            CostPart("قیمت جهانی کالا", goods * rateTomanPerUsd),
            CostPart("هزینه‌های مبدأ", originExtra * rateTomanPerUsd, isDimmed = !originCostsEnabled),
        )

        costs.forEach { c ->
            val v = when {
                !c.enabled -> 0.0
                c.type == CostType.PCT -> base * c.value / 100
                c.type == CostType.CONT -> c.value * containerCount
                c.type == CostType.TON -> c.value * totalTons
                c.type == CostType.KG -> c.value * totalTons * 1000
                else -> c.value // ALL: ثابت کل محموله
            }
            parts.add(CostPart(c.name.ifBlank { "—" }, v, isDimmed = !c.enabled))
        }

        val total = parts.sumOf { it.amountToman }
        val perKg = if (totalTons > 0) total / totalTons / 1000 else 0.0

        return PricingResult(
            totalTons = totalTons,
            goodsUsd = goods,
            originUsd = origin,
            originToman = base,
            parts = parts,
            totalToman = total,
            perKgToman = perKg,
        )
    }
}
