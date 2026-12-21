package ir.bazarban.app.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val PREFS = "bazarban_fx"
private const val KEY_OFF = "off" // معادل OFF_KEY در وب
private const val KEY_SETTINGS = "settings" // معادل FX_KEY در وب

@Serializable
private data class StoredSettings(
    val usd: Boolean = true, val usdt: Boolean = true, val aed: Boolean = true, val btc: Boolean = true,
    val aedInUsd: Boolean = true, val aedInUsdt: Boolean = true, val btcInUsd: Boolean = true, val btcInUsdt: Boolean = true,
    val showSite: Boolean = true, val useFinal: Boolean = true, val aedFactor: Double = 3.6725,
    // rev/dirty: معادل FX_KEY={set,rev,dirty} در وب؛ برای تشخیص جدیدتر بودن config.json روی گیت‌هاب لازم است.
    val rev: String = "",
    val dirty: Boolean = false,
)

private fun StoredSettings.toSettings() = FxSettings(usd, usdt, aed, btc, aedInUsd, aedInUsdt, btcInUsd, btcInUsdt, showSite, useFinal, aedFactor).sanitized()
private fun FxSettings.toStored(rev: String, dirty: Boolean) =
    StoredSettings(usd, usdt, aed, btc, aedInUsd, aedInUsdt, btcInUsd, btcInUsdt, showSite, useFinal, aedFactor, rev, dirty)

data class LoadedFxSettings(val settings: FxSettings, val rev: String, val dirty: Boolean)

/** روشن/خاموش‌کردن تک‌تک منابع و تنظیمات نرخ نهایی، به‌همراه rev/dirty برای همگام‌سازی با config.json (نک. FxRemoteSync). */
class FxSettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun loadOff(): Set<String> = prefs.getString(KEY_OFF, null)
        ?.let { runCatching { json.decodeFromString<Set<String>>(it) }.getOrNull() }
        ?: emptySet()

    fun saveOff(off: Set<String>) {
        prefs.edit().putString(KEY_OFF, json.encodeToString<Set<String>>(off)).apply()
    }

    fun loadSettings(): LoadedFxSettings {
        val stored = prefs.getString(KEY_SETTINGS, null)
            ?.let { runCatching { json.decodeFromString<StoredSettings>(it) }.getOrNull() }
        return LoadedFxSettings(stored?.toSettings() ?: FxSettings(), stored?.rev ?: "", stored?.dirty ?: false)
    }

    fun saveSettings(settings: FxSettings, rev: String, dirty: Boolean) {
        prefs.edit().putString(KEY_SETTINGS, json.encodeToString<StoredSettings>(settings.toStored(rev, dirty))).apply()
    }
}
