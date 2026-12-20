package ir.bazarban.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString

private val Context.dataStore by preferencesDataStore(name = "bazarban_prefs")
private val KEY_LOCAL_HIST = stringPreferencesKey("bazarban_hist")

/**
 * معادل localStorage['bazarban_hist'] در نسخه‌ی وب: ثبت‌های دستی «ثبت قیمت و نرخ فعلی»
 * که کاربر همین روی گوشی خودش انجام داده، جدا از تاریخچه‌ی خودکار data.json.
 */
class LocalHistoryStore(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun load(): List<HistoryEntryDto> {
        val raw = context.dataStore.data.first()[KEY_LOCAL_HIST] ?: return emptyList()
        return runCatching { json.decodeFromString<List<HistoryEntryDto>>(raw) }.getOrDefault(emptyList())
    }

    suspend fun append(entry: HistoryEntryDto) {
        val current = load().toMutableList()
        current.add(entry)
        context.dataStore.edit { it[KEY_LOCAL_HIST] = json.encodeToString(current) }
    }

    suspend fun remove(timestamp: String) {
        val current = load().filterNot { it.t == timestamp }
        context.dataStore.edit { it[KEY_LOCAL_HIST] = json.encodeToString(current) }
    }
}
