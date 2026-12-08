package com.nexus.remote

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.nexus.remote.ui.theme.NexusColors
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.nexus.remote.domain.DeviceCategory
import com.nexus.remote.ui.components.Haptics
import com.nexus.remote.ui.components.LocalUiPrefs
import com.nexus.remote.ui.components.UiPrefs
import com.nexus.remote.ui.screens.CustomRemoteScreen
import com.nexus.remote.ui.screens.DiscoverScreen
import com.nexus.remote.ui.screens.HomeScreen
import com.nexus.remote.ui.screens.RemoteScreen
import com.nexus.remote.ui.screens.SettingsScreen
import com.nexus.remote.ui.screens.WizardScreen
import com.nexus.remote.ui.theme.NexusTheme
import com.nexus.remote.ui.viewmodel.CustomRemoteViewModel
import com.nexus.remote.ui.viewmodel.DiscoverViewModel
import com.nexus.remote.ui.viewmodel.HomeViewModel
import com.nexus.remote.ui.viewmodel.RemoteViewModel
import com.nexus.remote.ui.viewmodel.SettingsViewModel
import com.nexus.remote.ui.viewmodel.WizardViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as NexusApp).container

        setContent {
            NexusTheme {
                val settingsVm: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory(container))
                val settings by settingsVm.settings.collectAsState()
                val view = LocalView.current
                val prefs = remember(settings.haptics, settings.holdToRepeat, view) {
                    UiPrefs(Haptics(view, settings.haptics), settings.holdToRepeat)
                }
                LaunchedEffect(settings.keepScreenOn) {
                    if (settings.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }

                CompositionLocalProvider(LocalUiPrefs provides prefs) {
                  // A Surface supplies the default text/icon colour; without it text is drawn black on the dark background.
                  Surface(modifier = Modifier.fillMaxSize(), color = NexusColors.Background, contentColor = Color.White) {
                    val nav = rememberNavController()
                    NavHost(
                        navController = nav,
                        startDestination = "home",
                        enterTransition = { slideInHorizontally(tween(260)) { it / 6 } + fadeIn(tween(260)) },
                        exitTransition = { fadeOut(tween(160)) },
                        popEnterTransition = { fadeIn(tween(220)) },
                        popExitTransition = { slideOutHorizontally(tween(240)) { it / 6 } + fadeOut(tween(200)) }
                    ) {
                        composable("home") {
                            val vm: HomeViewModel = viewModel(factory = HomeViewModel.Factory(container))
                            HomeScreen(
                                vm = vm,
                                onOpenRemote = { nav.navigate("remote/$it") },
                                onAddRemote = { cat -> nav.navigate("wizard?category=${cat?.dbId.orEmpty()}") },
                                onOpenSettings = { nav.navigate("settings") },
                                onCustom = { nav.navigate("custom") },
                                onDiscover = { nav.navigate("discover") }
                            )
                        }
                        composable("discover") {
                            val vm: DiscoverViewModel = viewModel(factory = DiscoverViewModel.Factory(container))
                            DiscoverScreen(
                                vm = vm,
                                onClose = { nav.popBackStack() },
                                onSaved = { id -> nav.navigate("remote/$id") { popUpTo("home") } }
                            )
                        }
                        composable(
                            "remote/{id}",
                            arguments = listOf(navArgument("id") { type = NavType.LongType })
                        ) { entry ->
                            val id = entry.arguments?.getLong("id") ?: 0L
                            val vm: RemoteViewModel = viewModel(key = "remote-$id", factory = RemoteViewModel.Factory(id, container))
                            RemoteScreen(
                                vm = vm,
                                onBack = { nav.popBackStack() },
                                onOpenWizard = { nav.navigate("wizard?category=") },
                                onEditCustom = { profileId -> nav.navigate("custom?profile=${android.net.Uri.encode(profileId)}&remote=$id") }
                            )
                        }
                        composable(
                            "wizard?category={category}",
                            arguments = listOf(navArgument("category") { type = NavType.StringType; defaultValue = "" })
                        ) { entry ->
                            val raw = entry.arguments?.getString("category").orEmpty()
                            val start = if (raw.isBlank()) null else DeviceCategory.fromDbId(raw)
                            val vm: WizardViewModel = viewModel(factory = WizardViewModel.Factory(container))
                            WizardScreen(
                                vm = vm,
                                startCategory = start,
                                onClose = { nav.popBackStack() },
                                onSaved = { id ->
                                    nav.navigate("remote/$id") { popUpTo("home") }
                                },
                                onCustom = { nav.navigate("custom") }
                            )
                        }
                        composable(
                            "custom?profile={profile}&remote={remote}",
                            arguments = listOf(
                                navArgument("profile") { type = NavType.StringType; defaultValue = "" },
                                navArgument("remote") { type = NavType.LongType; defaultValue = 0L }
                            )
                        ) { entry ->
                            val profileId = entry.arguments?.getString("profile").orEmpty().ifBlank { null }
                            val remoteId = entry.arguments?.getLong("remote") ?: 0L
                            val vm: CustomRemoteViewModel = viewModel(
                                key = "custom-${profileId ?: "new"}-$remoteId",
                                factory = CustomRemoteViewModel.Factory(container, profileId, remoteId, DeviceCategory.OTHER)
                            )
                            CustomRemoteScreen(
                                vm = vm,
                                onClose = { nav.popBackStack() },
                                onSaved = { id -> nav.navigate("remote/$id") { popUpTo("home") } }
                            )
                        }
                        composable("settings") {
                            SettingsScreen(
                                vm = settingsVm,
                                hardware = { container.irController.hardwareStatus() },
                                onBack = { nav.popBackStack() }
                            )
                        }
                    }
                  }
                }
            }
        }
    }
}
