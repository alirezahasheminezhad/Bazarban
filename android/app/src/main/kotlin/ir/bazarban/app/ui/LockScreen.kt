package ir.bazarban.app.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import ir.bazarban.app.ui.theme.DownRed
import java.security.MessageDigest

// shortcut: همان رمز وب (index.html) — فقط هش محلی چک می‌شود، همان "قفل سمت مرورگر" که
// در وب هم هست: data.json همچنان عمومی است؛ این فقط جلوی دیدن رابط کاربری را می‌گیرد.
private const val PASS_HASH = "8d535a61860efcb4cc2db3fd8993e97f7d2d8e18170c7714caf6070079c68eb1"
private const val PREFS_NAME = "bazarban_auth"
private const val KEY_HASH = "hash"

private fun sha256Hex(input: String): String =
    MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

/** معادل بررسی localStorage.getItem('bazarban_auth')===PASS_HASH در وب. */
fun isUnlocked(context: Context): Boolean =
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_HASH, null) == PASS_HASH

private fun persistUnlocked(context: Context) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(KEY_HASH, PASS_HASH).apply()
}

@Composable
fun LockScreen(onUnlock: () -> Unit) {
    val context = LocalContext.current
    var pw by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(32.dp).widthIn(max = 320.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("بازاربان", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = pw,
                onValueChange = { pw = it; error = null },
                label = { Text("رمز ورود") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    if (sha256Hex(pw) == PASS_HASH) {
                        persistUnlocked(context)
                        onUnlock()
                    } else {
                        error = "رمز اشتباه است"
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("ورود") }
            error?.let { Text(it, color = DownRed) }
        }
    }
}
