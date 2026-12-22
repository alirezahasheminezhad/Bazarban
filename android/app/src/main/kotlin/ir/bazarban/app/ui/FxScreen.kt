package ir.bazarban.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.bazarban.app.MarketViewModel
import ir.bazarban.app.data.RateResult
import ir.bazarban.app.data.fxLabel
import ir.bazarban.app.data.fxOn
import ir.bazarban.app.ui.theme.Accent
import ir.bazarban.app.ui.theme.CardBg
import ir.bazarban.app.ui.theme.DownRed
import ir.bazarban.app.ui.theme.MutedColor

/** معادل صفحه‌ی #fx در وب: نرخ نهایی ارز، میانگین دلار/تتر، و ردیف منابع طلا/سکه/بیت‌کوین/... با امکان خاموش/روشن هر منبع. */
@Composable
fun FxScreen(viewModel: MarketViewModel) {
    val fx = viewModel.fxData
    val result = viewModel.fxRateResult()

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { FinalRateCard(result) }

        if (fx == null || fx.items.isEmpty()) {
            item { Text("هنوز داده‌ی ارز/طلایی دریافت نشده است.", color = MutedColor) }
        } else {
            item {
                SectionCard("دلار و تتر") {
                    SummaryRow("دلار", result.usd.directAvg, result.usd.directN)
                    SummaryRow("تتر", result.usdt.directAvg, result.usdt.directN)
                }
            }

            val otherItems = fx.items.filter { it.id != "usd" && it.id != "usdt" }
            items(otherItems) { item ->
                val view = fxOn(item, viewModel.fxOff)
                SectionCard(item.name) {
                    if (view == null) {
                        Text("همه‌ی منابع این مورد خاموش است", color = MutedColor)
                    } else {
                        Text(
                            "${fa(view.avg ?: 0.0)} ${view.unit ?: "تومان"}",
                            style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Accent),
                        )
                        Text(
                            if (view.conf == null) "تک‌منبع" else "اطمینان ${fa(view.conf.toDouble())}٪ · ${fa(view.k.toDouble())} از ${fa(view.n.toDouble())}",
                            color = MutedColor,
                            style = TextStyle(fontSize = 12.sp),
                        )
                        item.sources.forEach { src ->
                            val key = "fx|${item.id}|${src.s}"
                            SourceToggleRow(src.s, src.v, key in viewModel.fxOff) { viewModel.toggleFxSource(key) }
                        }
                    }
                }
            }
        }

        item { FxSettingsCard(viewModel) }
    }
}

@Composable
private fun FinalRateCard(result: RateResult) {
    Card(colors = CardDefaults.cardColors(containerColor = CardBg)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("نرخ نهایی بازاربان", color = MutedColor, style = TextStyle(fontSize = 13.sp))
            Text(
                result.rate?.let { "${fa(it)} تومان" } ?: "—",
                style = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Accent),
            )
            if (result.dropped.isNotEmpty()) {
                Text(
                    "🔴 ${result.dropped.joinToString("، ") { fxLabel(it) }} بیش از ۵٪ با بقیه اختلاف داشت و از میانگین حذف شد",
                    color = DownRed,
                    style = TextStyle(fontSize = 12.sp),
                )
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, avg: Double?, n: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label)
        Text(if (avg != null) "${fa(avg)} تومان (${fa(n.toDouble())} منبع)" else "—", color = MutedColor)
    }
}

@Composable
private fun SourceToggleRow(name: String, value: Double, isOff: Boolean, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Column {
            Text(name, style = TextStyle(fontSize = 13.sp))
            Text(fa(value), color = MutedColor, style = TextStyle(fontSize = 12.sp))
        }
        Switch(checked = !isOff, onCheckedChange = { onToggle() })
    }
}

@Composable
private fun FxSettingsCard(viewModel: MarketViewModel) {
    val s = viewModel.fxSettings
    var showPasswordDialog by rememberSaveable { mutableStateOf(false) }
    var showConfirmDialog by rememberSaveable { mutableStateOf(false) }
    var pendingPassword by rememberSaveable { mutableStateOf("") }

    SectionCard("تنظیمات نرخ ارز") {
        SettingSwitch("محاسبه و انتشار نرخ دلار", s.usd) { viewModel.updateFxSettings(s.copy(usd = it)) }
        SettingSwitch("محاسبه و انتشار نرخ تتر", s.usdt) { viewModel.updateFxSettings(s.copy(usdt = it)) }
        SettingSwitch("روش دلار از درهم", s.aed) { viewModel.updateFxSettings(s.copy(aed = it)) }
        SettingSwitch("روش دلار از بیت‌کوین", s.btc) { viewModel.updateFxSettings(s.copy(btc = it)) }
        SettingSwitch("درهم در میانگین دلار", s.aedInUsd) { viewModel.updateFxSettings(s.copy(aedInUsd = it)) }
        SettingSwitch("درهم در میانگین تتر", s.aedInUsdt) { viewModel.updateFxSettings(s.copy(aedInUsdt = it)) }
        SettingSwitch("بیت‌کوین در میانگین دلار", s.btcInUsd) { viewModel.updateFxSettings(s.copy(btcInUsd = it)) }
        SettingSwitch("بیت‌کوین در میانگین تتر", s.btcInUsdt) { viewModel.updateFxSettings(s.copy(btcInUsdt = it)) }
        SettingSwitch("نرخ نهایی در قیمت تمام‌شده", s.useFinal) { viewModel.updateFxSettings(s.copy(useFinal = it)) }
        NumberField("ضریب درهم به دلار", s.aedFactor, { viewModel.updateFxSettings(s.copy(aedFactor = it)) }, Modifier.fillMaxWidth())
        OutlinedButton(onClick = { viewModel.clearFxOff() }) { Text("روشن‌کردن همه‌ی منابع") }

        HorizontalDivider()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Button(
                enabled = !viewModel.fxSyncing,
                onClick = {
                    if (viewModel.loadGatePassword() != null) showConfirmDialog = true else showPasswordDialog = true
                },
            ) { Text("ذخیره برای ربات") }
            if (viewModel.fxSyncing) CircularProgressIndicator(modifier = Modifier.padding(start = 8.dp))
        }
        viewModel.fxSyncMessage?.let { msg ->
            Text(msg, color = MutedColor, style = TextStyle(fontSize = 12.sp))
            LaunchedEffect(msg) {
                kotlinx.coroutines.delay(6000)
                viewModel.clearFxSyncMessage()
            }
        }
    }

    if (showPasswordDialog) {
        var password by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPasswordDialog = false },
            title = { Text("رمز مدیر") },
            text = {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    label = { Text("رمز مدیر را وارد کنید") },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingPassword = password
                    showPasswordDialog = false
                    showConfirmDialog = true
                }, enabled = password.isNotBlank()) { Text("ادامه") }
            },
            dismissButton = { TextButton(onClick = { showPasswordDialog = false }) { Text("انصراف") } },
        )
    }

    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = { Text("ذخیره برای ربات") },
            text = { Text("هزینه‌ها و منابع روشن/خاموشِ همین دستگاه جایگزین تنظیمات ربات شود؟") },
            confirmButton = {
                TextButton(onClick = {
                    showConfirmDialog = false
                    val pw = pendingPassword.ifBlank { viewModel.loadGatePassword().orEmpty() }
                    viewModel.saveFxForBot(pw)
                }) { Text("ذخیره") }
            },
            dismissButton = { TextButton(onClick = { showConfirmDialog = false }) { Text("انصراف") } },
        )
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = TextStyle(fontSize = 13.sp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = CardBg)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold))
            HorizontalDivider()
            content()
        }
    }
}
