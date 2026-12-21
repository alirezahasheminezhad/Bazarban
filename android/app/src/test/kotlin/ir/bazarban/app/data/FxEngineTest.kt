package ir.bazarban.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class FxEngineTest {
    // سناریو از پایتون جداگانه بازسازی و بررسی شد (median/outlier/mean دستی) تا پیش از پورت تأیید شود.
    private val fx = FxDataDto(
        items = listOf(
            FxItemDto("usd", "دلار", sources = listOf(FxSourceDto("s1", 100000.0), FxSourceDto("s2", 101000.0), FxSourceDto("s3", 150000.0))),
            FxItemDto("usdt", "تتر", sources = listOf(FxSourceDto("a", 99000.0), FxSourceDto("b", 99500.0))),
            FxItemDto("aed", "درهم", sources = listOf(FxSourceDto("x", 27000.0), FxSourceDto("y", 27200.0))),
        ),
        btc = FxBtcDto(toman = listOf(FxSourceDto("btc1", 5_000_000_000.0)), usd = listOf(FxSourceDto("btc2", 17000.0))),
    )

    @Test
    fun matchesPythonReferenceCalculation() {
        val r = computeRate(fx, emptySet(), FxSettings())

        assertEquals(100500.0, r.usd.directAvg!!, 0.001) // منبع s3 (۱۵۰۰۰۰) به‌عنوان دورافتاده حذف شد
        assertEquals(99250.0, r.usdt.directAvg!!, 0.001)
        assertEquals(99524.75, r.aed.value!!, 0.001)
        assertEquals(294117.647, r.btc.value!!, 0.001)
        assertEquals(listOf("btc"), r.dropped) // برآورد بیت‌کوین بیش از ۵٪ با بقیه فاصله داشت
        assertEquals(99758.25, r.rate!!, 0.001)
    }

    @Test
    fun aggregateDropsOutlierSource() {
        val a = aggregate(listOf(FxSourceDto("s1", 100.0), FxSourceDto("s2", 101.0), FxSourceDto("s3", 200.0)))
        assertEquals(101.0, a.avg, 0.001) // میانگین ۱۰۰.۵ با دیجیت پیش‌فرض ۰ به ۱۰۱ گرد می‌شود
        assertEquals(2, a.k)
        assertEquals(3, a.n)
        assertEquals(false, a.sources.first { it.s == "s3" }.ok)
    }

    @Test
    fun aggregateKeepsAllWhenNoneAgree() {
        // اگر هیچ منبعی با بقیه هم‌خوان نبود، aggregate همه را نگه می‌دارد (به‌جای خالی‌ماندن)
        val a = aggregate(listOf(FxSourceDto("s1", 100.0), FxSourceDto("s2", 300.0)))
        assertEquals(2, a.k)
    }
}
