package kz.itspace.fire

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.merge
import kz.itspace.fire.ui.CallFormScreen
import kz.itspace.fire.ui.CallScreen
import kz.itspace.fire.ui.CatalogScreen
import kz.itspace.fire.ui.DispatchScreen
import kz.itspace.fire.ui.LoginScreen
import kz.itspace.fire.ui.ProfileScreen
import kz.itspace.fire.ui.theme.FireTheme
import kz.itspace.fire.work.Notifier

class MainActivity : ComponentActivity() {

    private val authVm: AuthViewModel by viewModels()
    private val dispatchVm: DispatchViewModel by viewModels()
    private val catalogVm: CatalogViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 37) {
            requestPermissions(arrayOf("android.permission.ACCESS_LOCAL_NETWORK"), 0)
        }
        setContent {
            FireTheme {
                val nav = rememberNavController()
                val loggedIn by authVm.loggedIn.collectAsStateWithLifecycle()
                val profile by authVm.profile.collectAsStateWithLifecycle()
                val start = remember { if (authVm.loggedIn.value) "calls" else "catalog" }
                val idArg = listOf(navArgument("id") { type = NavType.LongType })

                LaunchedEffect(Unit) {
                    merge(dispatchVm.messages, catalogVm.messages).collect { toast(it) }
                }
                // Вход/выход/истечение токена: сбрасываем стек и уводим на подходящий экран.
                LaunchedEffect(Unit) {
                    authVm.loggedIn.drop(1).collect { now ->
                        if (!now && authVm.sessionExpired) toast("Сессия истекла, войдите снова")
                        nav.resetTo(if (now) "calls" else "login")
                    }
                }
                NotificationPermission(loggedIn)

                /** Защищённые экраны: без сессии вместо них показывается вход. */
                val restricted: @Composable (@Composable () -> Unit) -> Unit = { content ->
                    if (loggedIn) content() else LoginScreen(authVm, onGuest = { nav.resetTo("catalog") })
                }

                NavHost(nav, startDestination = start) {
                    composable("catalog") {
                        CatalogScreen(catalogVm, guest = !loggedIn, onLogin = { nav.navigate("login") }, onBack = { nav.navigateUp() })
                    }
                    composable("login") {
                        LoginScreen(authVm, onGuest = { nav.resetTo("catalog") })
                    }
                    composable("calls") {
                        restricted {
                            DispatchScreen(
                                vm = dispatchVm,
                                onOpenCall = { id -> nav.navigate("call/$id") },
                                onNewCall = { nav.navigate("new") },
                                onCatalog = { nav.navigate("catalog") },
                                onProfile = { nav.navigate("profile") },
                            )
                        }
                    }
                    composable("call/{id}", arguments = idArg) { entry ->
                        val id = entry.arguments!!.getLong("id")
                        restricted {
                            val canDelete = (profile as? UiState.Success)?.data?.canDelete == true
                            CallScreen(dispatchVm, id, canDelete, onEdit = { nav.navigate("edit/$id") }, onBack = { nav.navigateUp() })
                        }
                    }
                    composable("new") {
                        restricted {
                            CallFormScreen(
                                initial = null,
                                onSave = { address, phone, description ->
                                    dispatchVm.add(address, phone, description) { id ->
                                        nav.navigate("call/$id") { popUpTo("calls") }
                                    }
                                },
                                onBack = { nav.navigateUp() },
                            )
                        }
                    }
                    composable("edit/{id}", arguments = idArg) { entry ->
                        val id = entry.arguments!!.getLong("id")
                        restricted {
                            val calls by dispatchVm.calls.collectAsStateWithLifecycle()
                            (calls as? UiState.Success)?.data?.firstOrNull { it.id == id }?.let { call ->
                                CallFormScreen(
                                    initial = call,
                                    onSave = { address, phone, description ->
                                        dispatchVm.edit(call, address, phone, description)
                                        nav.navigateUp()
                                    },
                                    onBack = { nav.navigateUp() },
                                )
                            }
                        }
                    }
                    composable("profile") {
                        restricted { ProfileScreen(authVm, onBack = { nav.navigateUp() }) }
                    }
                }
            }
        }
    }

    /** Android 13+: разрешение на уведомления спрашиваем после входа — гостю уведомления не нужны. */
    @Composable
    private fun NotificationPermission(loggedIn: Boolean) {
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) toast("Уведомления о новых вызовах отключены. Включить можно в настройках приложения")
        }
        LaunchedEffect(loggedIn) {
            if (loggedIn && Build.VERSION.SDK_INT >= 33 && !Notifier.canNotify(this@MainActivity)) {
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
}

private fun NavHostController.resetTo(route: String) = navigate(route) {
    popUpTo(graph.id) { inclusive = true }
}
