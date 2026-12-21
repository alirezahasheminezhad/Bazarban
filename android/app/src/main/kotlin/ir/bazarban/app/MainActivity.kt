package ir.bazarban.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.bazarban.app.data.ProductKey
import ir.bazarban.app.ui.DashboardScreen
import ir.bazarban.app.ui.FxScreen
import ir.bazarban.app.ui.LockScreen
import ir.bazarban.app.ui.ProductScreen
import ir.bazarban.app.ui.WorldScreen
import ir.bazarban.app.ui.isUnlocked
import ir.bazarban.app.ui.theme.BazarbanTheme
import kotlinx.coroutines.launch

private enum class Tab(val title: String) {
    DASHBOARD("داشبورد"),
    TURMERIC("زردچوبه"),
    PEPPER("فلفل سیاه"),
    FX("ارز و طلا"),
    WORLD("قیمت جهانی"),
    HISTORY_FULL("تاریخچه کامل"),
}

class MainActivity : ComponentActivity() {
    private val viewModel: MarketViewModel by viewModels()

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                BazarbanTheme {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        val context = LocalContext.current
                        var unlocked by remember { mutableStateOf(isUnlocked(context)) }

                        if (!unlocked) {
                            LockScreen(onUnlock = { unlocked = true })
                            return@Surface
                        }

                        var tab by remember { mutableStateOf(Tab.DASHBOARD) }
                        val drawerState = rememberDrawerState(DrawerValue.Closed)
                        val scope = rememberCoroutineScope()

                        ModalNavigationDrawer(
                            drawerState = drawerState,
                            drawerContent = {
                                ModalDrawerSheet {
                                    Text("بازاربان", style = TextStyle(fontSize = 20.sp), modifier = Modifier.padding(16.dp))
                                    Tab.entries.forEach { t ->
                                        if (t != Tab.PEPPER || viewModel.hasPepperPrice) {
                                            NavigationDrawerItem(
                                                label = { Text(t.title) },
                                                selected = tab == t,
                                                icon = { Icon(iconFor(t), contentDescription = null) },
                                                onClick = {
                                                    tab = t
                                                    scope.launch { drawerState.close() }
                                                },
                                                modifier = Modifier.padding(horizontal = 12.dp),
                                            )
                                        }
                                    }
                                }
                            },
                        ) {
                            Scaffold(
                                topBar = {
                                    CenterAlignedTopAppBar(
                                        title = { Text(tab.title) },
                                        navigationIcon = {
                                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                                Icon(Icons.Default.Menu, contentDescription = "منو")
                                            }
                                        },
                                    )
                                },
                            ) { padding ->
                                Surface(modifier = Modifier.padding(padding)) {
                                    when (tab) {
                                        Tab.DASHBOARD -> DashboardScreen(viewModel) { product ->
                                            tab = if (product.key == ProductKey.TURMERIC) Tab.TURMERIC else Tab.PEPPER
                                        }
                                        Tab.TURMERIC -> ProductScreen(viewModel.turmeric, viewModel)
                                        Tab.PEPPER -> ProductScreen(viewModel.pepper, viewModel)
                                        Tab.FX -> FxScreen(viewModel)
                                        Tab.WORLD -> WorldScreen(viewModel)
                                        Tab.HISTORY_FULL -> ComingSoon("تاریخچه کامل")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun iconFor(t: Tab) = when (t) {
    Tab.DASHBOARD -> Icons.Default.Home
    Tab.TURMERIC, Tab.PEPPER -> Icons.Default.ShoppingCart
    Tab.FX -> Icons.Default.SwapHoriz
    Tab.WORLD -> Icons.Default.Public
    Tab.HISTORY_FULL -> Icons.Default.List
}

@androidx.compose.runtime.Composable
private fun ComingSoon(name: String) {
    Column(Modifier.padding(16.dp)) {
        Text("بخش «$name» به‌زودی در همین اپ اضافه می‌شود.")
    }
}
