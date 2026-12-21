package ir.bazarban.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.bazarban.app.MarketViewModel
import ir.bazarban.app.ui.theme.CardBg
import ir.bazarban.app.ui.theme.MutedColor

/** معادل صفحه‌ی #world در وب: قیمت مرجع جهانی ادویه، فقط نمایش (بدون نمودار و بدون روشن/خاموش منبع). */
@Composable
fun WorldScreen(viewModel: MarketViewModel) {
    val w = viewModel.worldData

    val ipc = w?.ipc?.items.orEmpty()
    val board = w?.spices_board?.items.orEmpty()
    val weekly = w?.spices_weekly?.items.orEmpty()
    val govi = w?.govi?.items.orEmpty()
    val manual = w?.manual?.items.orEmpty()
    val arm = w?.arm_pk?.items.orEmpty()

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (ipc.isEmpty() && board.isEmpty() && weekly.isEmpty() && govi.isEmpty() && manual.isEmpty() && arm.isEmpty()) {
            item { Text("هنوز قیمت جهانی‌ای دریافت نشده است.", color = MutedColor) }
        }

        if (ipc.isNotEmpty()) {
            item {
                WorldCard("IPC · فلفل (دلار/تن)", formatWorldDateLabel(w?.ipc?.date)) {
                    ipc.forEach { i ->
                        WorldRow(fa(i.usd_ton), i.name + (i.name_fa?.takeIf { it != i.name }?.let { " · $it" } ?: ""))
                    }
                }
            }
        }
        if (board.isNotEmpty()) {
            item {
                WorldCard("Spices Board هند · بازار مبدأ", formatWorldDateLabel(w?.spices_board?.date)) {
                    board.forEach { i ->
                        val grade = i.grade_fa?.takeIf { it != i.grade }?.let { " · $it" } ?: ""
                        WorldRow("${fa(i.inr_kg, 2)} ₹/kg · ${fa(i.usd_ton)} $/t", "${i.spice} · ${i.market_fa ?: i.market} (${i.market} · ${i.grade})$grade")
                    }
                }
            }
        }
        if (weekly.isNotEmpty()) {
            item {
                WorldCard("Spices Board · میانگین هفتگی هند (₹/kg)", formatWorldDateLabel(w?.spices_weekly?.date)) {
                    weekly.forEach { i ->
                        WorldRow(
                            "${fa(i.inr_kg, 2)} (هفته قبل ${fa(i.prev_week, 2)} · ماه قبل ${fa(i.prev_month, 2)} · پارسال ${fa(i.last_year, 2)})",
                            "${i.spice} · ${i.market_fa ?: i.market}",
                        )
                    }
                }
            }
        }
        if (govi.isNotEmpty()) {
            item {
                WorldCard("Govi Saviya سری‌لانکا (LKR/kg)", formatWorldDateLabel(w?.govi?.date)) {
                    govi.forEach { i ->
                        WorldRow("${fa(i.lkr_kg)} (روز قبل ${fa(i.prev)} · ${i.market_fa ?: i.market})", i.spice)
                    }
                }
            }
        }
        if (manual.isNotEmpty()) {
            item {
                WorldCard("واردشده دستی (VPSA و …)", formatWorldDateLabel(w?.manual?.date)) {
                    manual.forEach { i ->
                        WorldRow("${fa(i.price, 2)} ${i.unit ?: ""} ${formatWorldDateLabel(i.date)}", "${i.source ?: ""} · ${i.name_fa ?: i.name}")
                    }
                }
            }
        }
        if (arm.isNotEmpty()) {
            item {
                WorldCard("ARM پاکستان · مندی (روپیه/kg)", formatWorldDateLabel(w?.arm_pk?.date)) {
                    arm.forEach { i ->
                        WorldRow(
                            "${fa(i.kg_min)} – ${fa(i.kg_max)}" + if (i.outlier) " · دورافتاده" else "",
                            "${i.commodity} · ${i.market_fa ?: i.market} (${i.market}) ${formatWorldDateLabel(i.date)}",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WorldCard(title: String, tag: String, content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = CardBg)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(title, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold))
                if (tag.isNotEmpty()) Text(tag, color = MutedColor, style = TextStyle(fontSize = 12.sp))
            }
            HorizontalDivider()
            content()
        }
    }
}

@Composable
private fun WorldRow(value: String, label: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = TextStyle(fontSize = 13.sp), modifier = Modifier.padding(end = 8.dp))
        Text(value, color = MutedColor, style = TextStyle(fontSize = 13.sp))
    }
}
