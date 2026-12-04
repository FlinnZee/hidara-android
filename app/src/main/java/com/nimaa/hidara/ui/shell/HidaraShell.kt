package com.nimaa.hidara.ui.shell

import android.content.Intent
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import com.nimaa.hidara.player.PlayerHub
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.nimaa.hidara.R
import com.nimaa.hidara.graph
import com.nimaa.hidara.ui.LocalNav
import com.nimaa.hidara.ui.Nav
import com.nimaa.hidara.ui.components.LocalToast
import com.nimaa.hidara.ui.home.HomeScreen
import com.nimaa.hidara.ui.library.HistoryScreen
import com.nimaa.hidara.ui.library.LibraryScreen
import com.nimaa.hidara.ui.library.LikedScreen
import com.nimaa.hidara.ui.onboarding.Welcome
import com.nimaa.hidara.ui.pages.AlbumScreen
import com.nimaa.hidara.ui.pages.ArtistScreen
import com.nimaa.hidara.ui.pages.LocalPlaylistScreen
import com.nimaa.hidara.ui.pages.PlaylistScreen
import com.nimaa.hidara.ui.player.MiniPlayer
import com.nimaa.hidara.ui.player.NowPlaying
import com.nimaa.hidara.ui.search.SearchScreen
import com.nimaa.hidara.ui.settings.EffectsScreen
import com.nimaa.hidara.ui.settings.SettingsScreen
import com.nimaa.hidara.ui.settings.SignInScreen
import com.nimaa.hidara.ui.theme.Motion
import com.nimaa.hidara.ui.theme.hidara
import com.nimaa.hidara.ui.update.WhatsNew
import com.nimaa.hidara.ui.mix.MixScreen
import com.nimaa.hidara.ui.settings.LicensesScreen
import com.nimaa.hidara.ui.wrapped.WrappedScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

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

/** Links and taps from outside the app (the notification, a shared YouTube link). */
val Incoming = MutableStateFlow<Intent?>(null)

/** Tabs at the bottom, pages above, the mini player between; Now Playing slides over it all. */
@Composable
fun HidaraShell(navController: NavHostController = rememberNavController()) {
    val graph = LocalContext.current.graph
    val ready by graph.settings.ready.collectAsState()
    val prefs by graph.settings.prefs.collectAsState()
    if (!ready) return
    if (!prefs.onboarded) {
        // A new install starts out up to date: no What's new for it
        LaunchedEffect(Unit) { graph.updater.markSeen() }
        Welcome(onDone = {})
        return
    }
    var whatsNew by remember { mutableStateOf(graph.updater.unseen()) }
    LaunchedEffect(Unit) { if (whatsNew.isEmpty()) graph.updater.markSeen() }

    val toast = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val current by graph.player.current.collectAsState()
    var playerOpen by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    val entry by navController.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val nav = remember(navController) { Nav(navController) { playerOpen = true } }
    // The dock steps aside while a page scrolls down and comes back on the way up
    var dockShown by remember { mutableStateOf(true) }
    val dockScroll = remember { DockScroll { dockShown = it } }
    val dockHidden by androidx.compose.animation.core.animateFloatAsState(
        if (dockShown) 0f else 1f, androidx.compose.animation.core.tween(Motion.MEDIUM), label = "dock",
    )
    LaunchedEffect(route) { dockShown = true }

    LaunchedEffect(Unit) {
        graph.player.connect()
        graph.ytm.syncSoon()
    }
    // A focused text field below would keep its keyboard and handles over Now Playing
    val focus = LocalFocusManager.current
    LaunchedEffect(playerOpen) { if (playerOpen) focus.clearFocus(force = true) }
    // A playback problem while Now Playing is closed: say it, and offer the account when that can help
    val problem by PlayerHub.problem.collectAsState()
    val needsAccount by PlayerHub.problemNeedsAccount.collectAsState()
    val canRetry by PlayerHub.problemCanRetry.collectAsState()
    val connect = stringResource(R.string.connect_ytm)
    val retry = stringResource(R.string.retry)
    LaunchedEffect(problem, needsAccount, canRetry) {
        val text = problem ?: return@LaunchedEffect
        if (playerOpen) return@LaunchedEffect
        val result = toast.showSnackbar(
            message = text,
            actionLabel = when {
                needsAccount -> connect
                canRetry -> retry
                else -> null
            },
            withDismissAction = true,
            duration = SnackbarDuration.Long,
        )
        if (result == SnackbarResult.ActionPerformed) if (needsAccount) nav.signIn() else graph.player.retry()
    }

    // A song or page handed to hidara from outside
    val incoming by Incoming.collectAsState()
    LaunchedEffect(incoming) {
        val intent = incoming ?: return@LaunchedEffect
        Incoming.value = null
        if (intent.getBooleanExtra(com.nimaa.hidara.MainActivity.OPEN_PLAYER, false)) {
            playerOpen = true
            return@LaunchedEffect
        }
        if (intent.getBooleanExtra(com.nimaa.hidara.MainActivity.OPEN_UPDATE, false)) {
            graph.updater.openedFromNotification()
            return@LaunchedEffect
        }
        val text = intent.dataString ?: intent.getStringExtra(Intent.EXTRA_TEXT) ?: return@LaunchedEffect
        val url = Regex("""https?://\S+""").find(text)?.value ?: return@LaunchedEffect
        openLink(Uri.parse(url), nav) { videoId ->
            scope.launch {
                runCatching { graph.music.song(videoId) }.getOrNull()?.let {
                    graph.player.play(listOf(it))
                    playerOpen = true
                }
            }
        }
    }

    fun openTab(target: Tab) {
        tab = target
        navController.navigate(target.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    CompositionLocalProvider(LocalNav provides nav, LocalToast provides toast) {
        Box(Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = hidara.bg0,
                contentWindowInsets = WindowInsets(0.dp),
                snackbarHost = {
                    SnackbarHost(toast) { data ->
                        Snackbar(
                            data,
                            actionOnNewLine = data.visuals.message.length > 60,
                            containerColor = hidara.bg2,
                            contentColor = hidara.fg0,
                            actionColor = hidara.accent,
                            dismissActionContentColor = hidara.fg1,
                        )
                    }
                },
                bottomBar = {
                    if (route != "signin") {
                        val density = androidx.compose.ui.platform.LocalDensity.current
                        val away = with(density) { (DockHeight + 10.dp).toPx() } +
                            WindowInsets.navigationBars.getBottom(density)
                        // Lists fade out under the floating player instead of showing around its edges
                        Column(
                            Modifier
                                .graphicsLayer { translationY = dockHidden * away }
                                .background(
                                    Brush.verticalGradient(0f to Color.Transparent, 0.3f to hidara.bg0.copy(alpha = 0.9f), 1f to hidara.bg0),
                                ),
                        ) {
                            current?.let { song ->
                                // With the dock away the player drops into its place, still above the system bar
                                val inset = WindowInsets.navigationBars.getBottom(density).toFloat()
                                MiniPlayer(song, onOpen = { playerOpen = true }, modifier = Modifier.graphicsLayer { translationY = -dockHidden * inset })
                                Spacer(Modifier.height(8.dp))
                            }
                            Dock(current = Tab.entries.firstOrNull { it.route == route } ?: tab, onSelect = ::openTab)
                        }
                    }
                },
            ) { padding ->
                NavHost(
                    navController = navController,
                    startDestination = Tab.Home.route,
                    modifier = Modifier.fillMaxSize().nestedScroll(dockScroll),
                    enterTransition = { fadeIn(tween(Motion.MEDIUM, easing = Motion.easeOut)) + androidx.compose.animation.slideInVertically(tween(Motion.MEDIUM, easing = Motion.easeOut)) { it / 24 } },
                    exitTransition = { fadeOut(tween(Motion.SHORT)) },
                ) {
                    composable(Tab.Home.route) { HomeScreen(onSearch = { openTab(Tab.Search) }, contentPadding = padding) }
                    composable(Tab.Search.route) { SearchScreen(padding) }
                    composable(Tab.Library.route) { LibraryScreen(padding) }
                    composable(Tab.Wrapped.route) { WrappedScreen(padding) }
                    composable("album/{id}") { AlbumScreen(it.arguments?.getString("id").orEmpty(), padding) }
                    composable("artist/{id}") { ArtistScreen(it.arguments?.getString("id").orEmpty(), padding) }
                    composable("playlist/{id}") { PlaylistScreen(it.arguments?.getString("id").orEmpty(), padding) }
                    composable("local/{id}", listOf(navArgument("id") { type = NavType.LongType })) {
                        LocalPlaylistScreen(it.arguments?.getLong("id") ?: 0, padding)
                    }
                    composable("history") { HistoryScreen(padding) }
                    composable("mix/{id}") { MixScreen(it.arguments?.getString("id").orEmpty(), padding) }
                    composable("licenses") { LicensesScreen(padding) }
                    composable("liked") { LikedScreen(padding) }
                    composable("settings") { SettingsScreen(padding) }
                    composable("effects") { EffectsScreen(padding) }
                    composable("signin") { Box(Modifier.padding(padding)) { SignInScreen() } }
                }
            }
            AnimatedVisibility(
                visible = playerOpen && current != null,
                enter = slideInVertically(tween(Motion.LONG, easing = Motion.easeOut)) { it / 3 } + fadeIn(tween(Motion.MEDIUM)),
                exit = slideOutVertically(tween(Motion.MEDIUM)) { it / 3 } + fadeOut(tween(Motion.SHORT)),
            ) {
                current?.let { NowPlaying(it, onClose = { playerOpen = false }) }
            }
            AnimatedVisibility(
                visible = whatsNew.isNotEmpty(),
                enter = fadeIn(tween(Motion.LONG)),
                exit = fadeOut(tween(Motion.MEDIUM)),
            ) {
                WhatsNew(whatsNew, onDone = {
                    graph.updater.markSeen()
                    whatsNew = emptyList()
                })
            }
        }
    }
}

/** music.youtube.com and youtube.com links: songs play, albums, artists and playlists open. */
private fun openLink(uri: Uri, nav: Nav, play: (String) -> Unit) {
    val host = uri.host.orEmpty()
    val path = uri.path.orEmpty()
    val list = uri.getQueryParameter("list")
    val video = uri.getQueryParameter("v") ?: if (host == "youtu.be") path.trim('/') else null
    when {
        !video.isNullOrBlank() -> play(video)
        path.startsWith("/playlist") && list != null -> nav.playlist(list)
        path.startsWith("/browse/MPREb") -> nav.album(path.removePrefix("/browse/"))
        path.startsWith("/channel/") -> nav.artist(path.removePrefix("/channel/"))
    }
}
