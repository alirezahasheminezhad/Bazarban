package ir.bazarban.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.bazarban.app.MarketViewModel
import ir.bazarban.app.data.CostRow
import ir.bazarban.app.data.CostType
import ir.bazarban.app.data.HistoryMetric
import ir.bazarban.app.data.PricingEngine
import ir.bazarban.app.data.ProductState
import ir.bazarban.app.ui.theme.Accent
import ir.bazarban.app.ui.theme.CardBg
import ir.bazarban.app.ui.theme.MutedColor

/** معادل panelHTML(k) در نسخه‌ی وب: پنل کامل یک محصول (زردچوبه یا فلفل). */
@Composable
fun ProductScreen(state: ProductState, viewModel: MarketViewModel) {
    val result = PricingEngine.calculate(
        priceUsdPerTon = state.price,
        rateTomanPerUsd = viewModel.rateTomanPerUsd,
        tonsPerContainer = state.tonsPerContainer,
        containerCount = state.containerCount,
        originCostsEnabled = state.originOn,
        originPctOfGoods = state.originPct,
        originFixedUsdPerContainer = state.originFixedUsd,
        costs = state.costs,
    )

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column {
                Text(state.key.displayName, style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold))
                Text(state.key.source, color = MutedColor, style = TextStyle(fontSize = 13.sp))
            }
        }

        item { WorldPriceCard(state) }
        item { CargoCard(state) }
        item { OriginCostCard(state) }
        item { CostRowsCard(state) }

        item {
            SectionCard(title = "قیمت تمام‌شده") {
                Text(
                    "${fa(result.perKgToman)} تومان / کیلو",
                    style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Accent),
                )
                Text("جمع کل: ${tm(result.totalToman)}", color = MutedColor, style = TextStyle(fontSize = 13.sp))
            }
        }

        item {
            SectionCard(title = "شکست قیمت") {
                result.parts.forEach { part ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(part.name, color = if (part.isDimmed) MutedColor else Color.Unspecified)
                        Text(tm(part.amountToman), color = if (part.isDimmed) MutedColor else Color.Unspecified)
                    }
                }
            }
        }

        item {
            SectionCard(title = "تاریخچه‌ی قیمت") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HistoryMetric.values().forEach { m ->
                        FilterChip(
                            selected = state.metric == m,
                            onClick = { state.metric = m },
                            label = { Text(m.label) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                HistoryChart(
                    points = viewModel.combinedHistory(),
                    productKey = state.key,
                    metric = state.metric,
                    pricingParams = PricingParams(
                        tonsPerContainer = state.tonsPerContainer,
                        containerCount = state.containerCount,
                        originOn = state.originOn,
                        originPct = state.originPct,
                        originFixedUsd = state.originFixedUsd,
                        costs = state.costs,
                    ),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { viewModel.saveCurrentAsHistoryEntry() }) {
                    Text("ثبت قیمت و نرخ فعلی")
                }
            }
        }
    }
}

@Composable
private fun WorldPriceCard(state: ProductState) = SectionCard(title = "قیمت جهانی") {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("خودکار", modifier = Modifier.padding(end = 8.dp))
        Switch(checked = state.isAuto, onCheckedChange = { state.isAuto = it })
    }
    NumberField(
        label = "دلار هر تن",
        value = state.price,
        onValueChange = { state.price = it },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun CargoCard(state: ProductState) = SectionCard(title = "محموله") {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumberField("تن در هر کانتینر", state.tonsPerContainer, { state.tonsPerContainer = it }, Modifier.weight(1f))
        NumberField("تعداد کانتینر", state.containerCount, { state.containerCount = it }, Modifier.weight(1f))
    }
}

@Composable
private fun OriginCostCard(state: ProductState) = SectionCard(title = "هزینه‌های مبدأ") {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Switch(checked = state.originOn, onCheckedChange = { state.originOn = it })
        Text("فعال", modifier = Modifier.padding(start = 8.dp))
    }
    if (state.originOn) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField("درصد از کالا", state.originPct, { state.originPct = it }, Modifier.weight(1f))
            NumberField("ثابت هر کانتینر (دلار)", state.originFixedUsd, { state.originFixedUsd = it }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun CostRowsCard(state: ProductState) = SectionCard(title = "ردیف‌های هزینه") {
    state.costs.forEachIndexed { index, row ->
        CostRowEditor(
            row = row,
            onChange = { updated -> state.costs[index] = updated },
            onDelete = { state.costs.removeAt(index) },
        )
        if (index != state.costs.lastIndex) HorizontalDivider()
    }
    OutlinedButton(
        onClick = {
            state.costs.add(CostRow(id = state.nextCostId++, name = "هزینه جدید", type = CostType.CONT))
        },
    ) {
        Icon(Icons.Default.Add, contentDescription = null)
        Text("افزودن ردیف")
    }
}

@Composable
private fun CostRowEditor(row: CostRow, onChange: (CostRow) -> Unit, onDelete: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = row.enabled, onCheckedChange = { onChange(row.copy(enabled = it)) })
            OutlinedTextField(
                value = row.name,
                onValueChange = { onChange(row.copy(name = it)) },
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "حذف")
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(
                onClick = {
                    val next = CostType.values()[(row.type.ordinal + 1) % CostType.values().size]
                    onChange(row.copy(type = next))
                },
                label = { Text(row.type.label) },
            )
            NumberField("مقدار", row.value, { onChange(row.copy(value = it)) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = CardBg)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold))
            content()
        }
    }
}
