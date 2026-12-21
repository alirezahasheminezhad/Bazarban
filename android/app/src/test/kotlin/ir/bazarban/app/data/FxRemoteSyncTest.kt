package ir.bazarban.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class FxRemoteSyncTest {
    // چون این‌جا کلیدهای snake_case دستی نگاشته می‌شوند (fxSettings کوتلین camelCase است)،
    // یک اشتباه تایپی ساکت می‌تواند تنظیمات ربات را خراب کند؛ رفت‌وبرگشت باید بدون تغییر بماند.
    @Test
    fun jsonRoundTripPreservesAllFields() {
        val settings = FxSettings(
            usd = false, usdt = true, aed = false, btc = true,
            aedInUsd = false, aedInUsdt = true, btcInUsd = false, btcInUsdt = true,
            showSite = false, useFinal = false, aedFactor = 3.7,
        )
        val json = fxSettingsToJson(settings, rev = "2026-01-01T00:00:00Z")
        assertEquals(settings, fxSettingsFromJson(json))
    }

    @Test
    fun missingFieldsFallBackToDefaults() {
        val settings = fxSettingsFromJson(kotlinx.serialization.json.buildJsonObject {})
        assertEquals(FxSettings(), settings)
    }
}
