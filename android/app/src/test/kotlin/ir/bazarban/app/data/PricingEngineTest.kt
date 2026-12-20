package ir.bazarban.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PricingEngineTest {
    // اعداد مرجع با معادل پایتونی همین فرمول (پورت‌شده از model() در نسخه‌ی وب) تأیید شده‌اند.
    @Test
    fun matchesWebModelFormula() {
        val costs = listOf(
            CostRow(id = 0, name = "fx", type = CostType.PCT, value = 2.0),
            CostRow(id = 1, name = "intl", type = CostType.CONT, value = 500.0),
            CostRow(id = 2, name = "ins", type = CostType.PCT, value = 1.0),
            CostRow(id = 3, name = "customs", type = CostType.PCT, value = 4.0),
            CostRow(id = 4, name = "clear", type = CostType.CONT, value = 200.0),
            CostRow(id = 5, name = "wh", type = CostType.TON, value = 50.0),
            CostRow(id = 6, name = "biz", type = CostType.PCT, value = 2.0),
            CostRow(id = 7, name = "local", type = CostType.CONT, value = 300.0),
        )
        val r = PricingEngine.calculate(
            priceUsdPerTon = 1800.0,
            rateTomanPerUsd = 1_150_000.0,
            tonsPerContainer = 25.0,
            containerCount = 1.0,
            originCostsEnabled = true,
            originPctOfGoods = 10.0,
            originFixedUsdPerContainer = 0.0,
            costs = costs,
        )
        assertEquals(62_048_252_250.0, r.totalToman, 0.01)
        assertEquals(2_481_930.09, r.perKgToman, 0.01)
    }

    @Test
    fun zeroWeightGivesZeroPerKgInsteadOfCrashing() {
        val r = PricingEngine.calculate(
            priceUsdPerTon = 1800.0,
            rateTomanPerUsd = 1_150_000.0,
            tonsPerContainer = 0.0,
            containerCount = 0.0,
            originCostsEnabled = false,
            originPctOfGoods = 0.0,
            originFixedUsdPerContainer = 0.0,
            costs = defaultCosts(),
        )
        assertEquals(0.0, r.perKgToman, 0.0)
    }
}
