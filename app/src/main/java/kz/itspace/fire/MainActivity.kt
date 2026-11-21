package kz.itspace.fire

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import android.widget.Toast
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kz.itspace.fire.ui.CallScreen
import kz.itspace.fire.ui.DispatchScreen
import kz.itspace.fire.ui.CallFormScreen
import kz.itspace.fire.ui.theme.FireTheme

class MainActivity : ComponentActivity() {

    private val vm: DispatchViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FireTheme {
                val nav = rememberNavController()
                val idArg = listOf(navArgument("id") { type = NavType.IntType })
                LaunchedEffect(Unit) {
                    vm.messages.collect { Toast.makeText(this@MainActivity, it, Toast.LENGTH_SHORT).show() }
                }
                NavHost(nav, startDestination = "calls") {
                    composable("calls") {
                        DispatchScreen(
                            vm = vm,
                            onOpenCall = { id -> nav.navigate("call/$id") },
                            onNewCall = { nav.navigate("new") },
                        )
                    }
                    composable("call/{id}", arguments = idArg) { entry ->
                        val id = entry.arguments!!.getInt("id")
                        CallScreen(vm, id, onEdit = { nav.navigate("edit/$id") }, onBack = { nav.navigateUp() })
                    }
                    composable("new") {
                        CallFormScreen(
                            initial = null,
                            onSave = { address, incident, phone, note ->
                                vm.addAlarm(address, incident, phone, note) { id ->
                                    nav.navigate("call/$id") { popUpTo("calls") }
                                }
                            },
                            onBack = { nav.navigateUp() },
                        )
                    }
                    composable("edit/{id}", arguments = idArg) { entry ->
                        val id = entry.arguments!!.getInt("id")
                        val alarms by vm.alarms.collectAsStateWithLifecycle()
                        alarms.firstOrNull { it.id == id }?.let { alarm ->
                            CallFormScreen(
                                initial = alarm,
                                onSave = { address, incident, phone, note ->
                                    vm.editAlarm(id, address, incident, phone, note)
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
