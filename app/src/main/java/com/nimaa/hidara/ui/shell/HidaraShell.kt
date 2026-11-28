package com.nimaa.hidara.ui.shell

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.nimaa.hidara.R
import com.nimaa.hidara.ui.home.HomeScreen
import com.nimaa.hidara.ui.library.LibraryScreen
import com.nimaa.hidara.ui.search.SearchScreen
import com.nimaa.hidara.ui.settings.SettingsScreen
import com.nimaa.hidara.ui.theme.Motion
import com.nimaa.hidara.ui.theme.hidara
import com.nimaa.hidara.ui.wrapped.WrappedScreen

enum class Tab(
    val route: String,
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
    @param:DrawableRes val selectedIcon: Int,
) {
    Home("home", R.string.tab_home, R.drawable.ph_house_simple, R.drawable.ph_house_simple_fill),
    Search("search", R.string.tab_search, R.drawable.ph_magnifying_glass, R.drawable.ph_magnifying_glass_fill),
    Library("library", R.string.tab_library, R.drawable.ph_books, R.drawable.ph_books_fill),
    Wrapped("wrapped", R.string.tab_wrapped, R.drawable.ph_sparkle, R.drawable.ph_sparkle_fill),
}

private const val SETTINGS = "settings"

/** Tabs at the bottom, pages above; Settings opens over the tabs from Home. */
@Composable
fun HidaraShell(navController: NavHostController = rememberNavController()) {
    val entry by navController.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val onTab = Tab.entries.any { it.route == route }

    Scaffold(
        containerColor = hidara.bg0,
        contentWindowInsets = WindowInsets(0.dp),
        bottomBar = { if (onTab) TabBar(current = route, onSelect = navController::openTab) },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Tab.Home.route,
            modifier = Modifier.padding(padding),
            enterTransition = { fadeIn(tween(Motion.MEDIUM, easing = Motion.easeOut)) },
            exitTransition = { fadeOut(tween(Motion.SHORT)) },
        ) {
            composable(Tab.Home.route) {
                HomeScreen(
                    onSearch = { navController.openTab(Tab.Search) },
                    onSettings = { navController.navigate(SETTINGS) },
                )
            }
            composable(Tab.Search.route) { SearchScreen() }
            composable(Tab.Library.route) { LibraryScreen() }
            composable(Tab.Wrapped.route) { WrappedScreen() }
            composable(SETTINGS) { SettingsScreen(onBack = navController::popBackStack) }
        }
    }
}

/** Switch tabs the usual Android way: one copy of each, state kept per tab. */
private fun NavHostController.openTab(tab: Tab) {
    navigate(tab.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** The selected tab sits on a white pill that grows out of its icon. */
@Composable
private fun TabBar(current: String?, onSelect: (Tab) -> Unit) {
    Column {
        HorizontalDivider(thickness = Dp.Hairline, color = hidara.line)
        NavigationBar(containerColor = hidara.bg0, tonalElevation = 0.dp) {
            Tab.entries.forEach { tab ->
                val selected = current == tab.route
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelect(tab) },
                    icon = {
                        Icon(
                            painter = painterResource(if (selected) tab.selectedIcon else tab.icon),
                            contentDescription = null,
                        )
                    },
                    label = { Text(stringResource(tab.label)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = hidara.bg0,
                        selectedTextColor = hidara.fg0,
                        indicatorColor = hidara.fg0,
                        unselectedIconColor = hidara.fg2,
                        unselectedTextColor = hidara.fg2,
                    ),
                )
            }
        }
    }
}
