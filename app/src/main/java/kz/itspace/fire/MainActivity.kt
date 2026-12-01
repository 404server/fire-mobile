package kz.itspace.fire

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import android.widget.Toast
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kz.itspace.fire.ui.CatalogScreen
import kz.itspace.fire.ui.CallScreen
import kz.itspace.fire.ui.DispatchScreen
import kz.itspace.fire.ui.CallFormScreen
import kz.itspace.fire.ui.theme.FireTheme

class MainActivity : ComponentActivity() {

    private val vm: DispatchViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (android.os.Build.VERSION.SDK_INT >= 37) {
            requestPermissions(arrayOf("android.permission.ACCESS_LOCAL_NETWORK"), 0)
        }
        val catalogVm = ViewModelProvider(this)[CatalogViewModel::class.java]
        setContent {
            FireTheme {
                val nav = rememberNavController()
                val idArg = listOf(navArgument("id") { type = NavType.LongType })
                LaunchedEffect(Unit) {
                    vm.messages.collect { Toast.makeText(this@MainActivity, it, Toast.LENGTH_SHORT).show() }
                }
                NavHost(nav, startDestination = "calls") {
                    composable("calls") {
                        DispatchScreen(
                            vm = vm,
                            onOpenCall = { id -> nav.navigate("call/$id") },
                            onNewCall = { nav.navigate("new") },
                            onCatalog = { nav.navigate("catalog") },
                        )
                    }
                    composable("call/{id}", arguments = idArg) { entry ->
                        val id = entry.arguments!!.getLong("id")
                        CallScreen(vm, id, onEdit = { nav.navigate("edit/$id") }, onBack = { nav.navigateUp() })
                    }
                    composable("catalog") {
                        CatalogScreen(catalogVm, onBack = { nav.navigateUp() })
                    }
                    composable("new") {
                        CallFormScreen(
                            initial = null,
                            onSave = { address, phone, description ->
                                vm.add(address, phone, description) { id ->
                                    nav.navigate("call/$id") { popUpTo("calls") }
                                }
                            },
                            onBack = { nav.navigateUp() },
                        )
                    }
                    composable("edit/{id}", arguments = idArg) { entry ->
                        val id = entry.arguments!!.getLong("id")
                        val calls by vm.calls.collectAsStateWithLifecycle()
                        (calls as? UiState.Success)?.data?.firstOrNull { it.id == id }?.let { call ->
                            CallFormScreen(
                                initial = call,
                                onSave = { address, phone, description ->
                                    vm.edit(call, address, phone, description)
                                    nav.navigateUp()
                                },
                                onBack = { nav.navigateUp() },
                            )
                        }
                    }
                }
            }
        }
    }
}
