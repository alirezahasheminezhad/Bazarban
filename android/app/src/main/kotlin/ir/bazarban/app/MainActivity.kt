package ir.bazarban.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import ir.bazarban.app.data.ProductKey
import ir.bazarban.app.ui.DashboardScreen
import ir.bazarban.app.ui.ProductScreen
import ir.bazarban.app.ui.theme.BazarbanTheme

private enum class Tab { DASHBOARD, TURMERIC, PEPPER }

class MainActivity : ComponentActivity() {
    private val viewModel: MarketViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            // اپ کاملاً فارسی/راست‌به‌چپ است، معادل dir="rtl" در نسخه‌ی وب.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                BazarbanTheme {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        var tab by remember { mutableStateOf(Tab.DASHBOARD) }

                        Scaffold(
                            bottomBar = {
                                NavigationBar {
                                    NavigationBarItem(
                                        selected = tab == Tab.DASHBOARD,
                                        onClick = { tab = Tab.DASHBOARD },
                                        icon = { Icon(Icons.Default.Home, contentDescription = null) },
                                        label = { Text("داشبورد") },
                                    )
                                    NavigationBarItem(
                                        selected = tab == Tab.TURMERIC,
                                        onClick = { tab = Tab.TURMERIC },
                                        icon = { Icon(Icons.Default.ShoppingCart, contentDescription = null) },
                                        label = { Text("زردچوبه") },
                                    )
                                    if (viewModel.hasPepperPrice) {
                                        NavigationBarItem(
                                            selected = tab == Tab.PEPPER,
                                            onClick = { tab = Tab.PEPPER },
                                            icon = { Icon(Icons.Default.ShoppingCart, contentDescription = null) },
                                            label = { Text("فلفل") },
                                        )
                                    }
                                }
                            },
                        ) { padding ->
                            Surface(modifier = Modifier.padding(padding)) {
                                when (tab) {
                                    Tab.DASHBOARD -> DashboardScreen(viewModel) { product ->
                                        tab = if (product.key == ProductKey.TURMERIC) Tab.TURMERIC else Tab.PEPPER
                                    }
                                    Tab.TURMERIC -> ProductScreen(viewModel.turmeric, viewModel)
                                    Tab.PEPPER -> ProductScreen(viewModel.pepper, viewModel)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
