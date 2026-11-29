package com.rumpinzx.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import com.rumpinzx.app.player.PlayerController
import com.rumpinzx.app.ui.*

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PlayerController.connect(this)
        setContent { RumpinTheme { AppRoot(vm) } }
    }
}

private data class Tab(val route: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

@Composable
private fun AppRoot(vm: AppViewModel) {
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm.message) { vm.message?.let { snackbar.showSnackbar(it); vm.message = null } }
    val playerError = PlayerController.state.collectAsState().value.error
    LaunchedEffect(playerError) { playerError?.let { snackbar.showSnackbar(it); PlayerController.clearError() } }

    if (vm.user == null) {
        Scaffold(containerColor = Bg, snackbarHost = { SnackbarHost(snackbar) }) { pad ->
            Box(Modifier.padding(pad)) { AuthScreen(vm) }
        }
        return
    }

    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val tabs = listOf(
        Tab("home", "Beranda", Icons.Filled.Home),
        Tab("search", "Cari", Icons.Filled.Search),
        Tab("library", "Koleksi", Icons.Filled.LibraryMusic),
        Tab("profile", "Profil", Icons.Filled.Person)
    )
    val fullScreen = route == "nowplaying"

    Scaffold(
        containerColor = Bg,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (!fullScreen) Column {
                MiniPlayer(onOpen = { nav.navigate("nowplaying") })
                NavigationBar(containerColor = Surface1) {
                    tabs.forEach { t ->
                        NavigationBarItem(
                            selected = route == t.route,
                            onClick = { navigateTab(nav, t.route) },
                            icon = { Icon(t.icon, t.label) },
                            label = { Text(t.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = androidx.compose.ui.graphics.Color.Black,
                                indicatorColor = Neon, selectedTextColor = Neon
                            )
                        )
                    }
                }
            }
        }
    ) { pad ->
        NavHost(nav, startDestination = "home", modifier = Modifier.padding(pad)) {
            composable("home") { HomeScreen(vm, onAlbum = { nav.navigate("album/$it") }) }
            composable("search") { SearchScreen(vm) }
            composable("library") {
                LibraryScreen(vm, onPlaylist = { nav.navigate("playlist/$it") }, onFavorites = { nav.navigate("favorites") })
            }
            composable("profile") {
                ProfileScreen(vm, onFavorites = { nav.navigate("favorites") }, onSettings = { nav.navigate("settings") }, onPremium = { nav.navigate("premium") })
            }
            composable("favorites") { FavoritesScreen(vm) { nav.popBackStack() } }
            composable("settings") { SettingsScreen(vm) { nav.popBackStack() } }
            composable("premium") { PremiumScreen(vm) { nav.popBackStack() } }
            composable("album/{id}", listOf(navArgument("id") { type = NavType.StringType })) {
                AlbumScreen(vm, it.arguments?.getString("id") ?: "") { nav.popBackStack() }
            }
            composable("playlist/{id}", listOf(navArgument("id") { type = NavType.StringType })) {
                PlaylistScreen(vm, it.arguments?.getString("id") ?: "") { nav.popBackStack() }
            }
            composable("nowplaying") { NowPlayingScreen(vm) { nav.popBackStack() } }
        }
    }
}

private fun navigateTab(nav: NavHostController, route: String) {
    nav.navigate(route) {
        popUpTo("home") { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
