package ir.bazarban.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.bazarban.app.LoadStatus
import ir.bazarban.app.MarketViewModel
import ir.bazarban.app.data.PricingEngine
import ir.bazarban.app.data.ProductState
import ir.bazarban.app.ui.theme.Accent
import ir.bazarban.app.ui.theme.CardBg
import ir.bazarban.app.ui.theme.DownRed
import ir.bazarban.app.ui.theme.MutedColor

/** معادل صفحه‌ی داشبورد (#top) در نسخه‌ی وب: کارت‌های خلاصه‌ی قیمت هر دو محصول و نرخ ارز. */
@Composable
fun DashboardScreen(viewModel: MarketViewModel, onOpenProduct: (ProductState) -> Unit) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("بازاربان", style = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold))
            val statusText = when (val s = viewModel.status) {
                is LoadStatus.Loading -> "در حال دریافت اطلاعات…"
                is LoadStatus.Loaded -> "به‌روزرسانی: ${s.updatedLabel}"
                is LoadStatus.Failed -> s.message
            }
            Text(
                statusText,
                color = if (viewModel.status is LoadStatus.Failed) DownRed else MutedColor,
                style = TextStyle(fontSize = 13.sp),
            )
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = CardBg)) {
                Column(Modifier.padding(16.dp)) {
                    Text("نرخ دلار", color = MutedColor, style = TextStyle(fontSize = 13.sp))
                    Text(tm(viewModel.rateTomanPerUsd), style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold))
                }
            }
        }

        item { ProductSummaryCard(viewModel.turmeric, viewModel) { onOpenProduct(viewModel.turmeric) } }

        if (viewModel.hasPepperPrice) {
            item { ProductSummaryCard(viewModel.pepper, viewModel) { onOpenProduct(viewModel.pepper) } }
        }
    }
}

@Composable
private fun ProductSummaryCard(state: ProductState, viewModel: MarketViewModel, onClick: () -> Unit) {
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
    Card(
        colors = CardDefaults.cardColors(containerColor = CardBg),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(state.key.displayName, style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold))
            Text("${fa(state.price)} دلار/تن", color = MutedColor, style = TextStyle(fontSize = 13.sp))
            Text(
                "${fa(result.perKgToman)} تومان / کیلو",
                style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Accent),
            )
        }
    }
}
