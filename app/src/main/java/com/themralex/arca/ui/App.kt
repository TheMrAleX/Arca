package com.themralex.arca.ui

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.themralex.arca.AppContainer
import com.themralex.arca.container
import com.themralex.arca.player.PlayerActivity
import com.themralex.arca.ui.components.BottomNav
import com.themralex.arca.ui.components.SideRail
import com.themralex.arca.ui.components.TopDest
import com.themralex.arca.ui.components.UpdatePrompt
import com.themralex.arca.ui.screens.BackupScreen
import com.themralex.arca.ui.screens.FolderDetailScreen
import com.themralex.arca.ui.screens.FoldersScreen
import com.themralex.arca.ui.screens.HomeScreen
import com.themralex.arca.ui.screens.LibraryScreen
import com.themralex.arca.ui.screens.MovieScreen
import com.themralex.arca.ui.screens.ProfilesScreen
import com.themralex.arca.ui.screens.ReviewScreen
import com.themralex.arca.ui.screens.SearchScreen
import com.themralex.arca.ui.screens.SettingsScreen
import com.themralex.arca.ui.screens.ShowScreen
import com.themralex.arca.ui.screens.WelcomeScreen
import com.themralex.arca.ui.theme.AppTheme
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.serialization.Serializable

// ------------------------------------------------------------------ rutas

@Serializable object HomeRoute
@Serializable data class SearchRoute(val query: String = "")
@Serializable data class LibraryRoute(val tab: Int = 0)
@Serializable object SettingsRoute
@Serializable data class SettingsPageRoute(val page: String)
@Serializable data class MovieRoute(val id: Long)
@Serializable data class ShowRoute(val id: Long)
@Serializable object FoldersRoute
@Serializable data class FolderRoute(val id: Long)
@Serializable data class ReviewRoute(val folderId: Long = -1, val fileId: Long = -1)
@Serializable object ProfilesRoute
@Serializable object BackupRoute
@Serializable object WelcomeRoute

val LocalContainer = staticCompositionLocalOf<AppContainer> { error("sin contenedor") }

/** Acciones de navegación que usan todas las pantallas. */
class Nav(private val nav: NavHostController, private val context: android.content.Context) {
    fun back() { if (!nav.popBackStack()) Unit }
    fun movie(id: Long) = nav.navigate(MovieRoute(id))
    fun show(id: Long) = nav.navigate(ShowRoute(id))
    fun folders() = nav.navigate(FoldersRoute)
    fun folder(id: Long) = nav.navigate(FolderRoute(id))
    fun review(folderId: Long? = null, fileId: Long? = null) = nav.navigate(ReviewRoute(folderId ?: -1, fileId ?: -1))
    fun profiles() = nav.navigate(ProfilesRoute)
    fun backup() = nav.navigate(BackupRoute)
    fun settingsPage(page: String) = nav.navigate(SettingsPageRoute(page)) { launchSingleTop = true }
    fun library(tab: Int) = top(TopDest.LIBRARY, tab)
    fun search(query: String = "") = nav.navigate(SearchRoute(query)) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
    }
    fun play(fileId: Long, fromStart: Boolean = false) = PlayerActivity.start(context, fileId, fromStart)

    fun top(d: TopDest, libraryTab: Int? = null) {
        val route: Any = when (d) {
            TopDest.HOME -> HomeRoute
            TopDest.SEARCH -> SearchRoute()
            TopDest.LIBRARY -> LibraryRoute(libraryTab ?: 0)
            TopDest.SETTINGS -> SettingsRoute
        }
        // «Ver todo» abre una Biblioteca nueva en esa pestaña: se tira la guardada para que al
        // salir se guarde esta y no vuelva a aparecer la vieja.
        if (libraryTab != null) nav.clearBackStack<LibraryRoute>()
        nav.navigate(route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = libraryTab == null }
            launchSingleTop = true
            // Inicio es el fondo de la pila y nunca se guarda, así que no hay nada que restaurar.
            // Además, el popUpTo no inclusivo con saveState le asigna la pila guardada de la
            // pestaña que se deja; restaurarla llevaba a Biblioteca (o parecía no hacer nada).
            restoreState = libraryTab == null && d != TopDest.HOME
        }
    }

    fun finishWelcome() = nav.navigate(HomeRoute) { popUpTo(0) { inclusive = true } }
}

@Composable
fun isLandscape(): Boolean {
    val cfg = LocalConfiguration.current
    return cfg.orientation == Configuration.ORIENTATION_LANDSCAPE
}

@Composable
fun App() {
    val context = LocalContext.current
    val container = context.container
    val settings by container.prefs.settings.collectAsStateWithLifecycle()
    if (!settings.loaded) {
        Box(Modifier.fillMaxSize().background(AppTheme.colors.bg))
        return
    }
    CompositionLocalProvider(LocalContainer provides container) {
        val navController = rememberNavController()
        val nav = androidx.compose.runtime.remember(navController) { Nav(navController, context) }
        val entry by navController.currentBackStackEntryAsState()
        val dest = entry?.destination
        val current = when {
            dest == null -> null
            dest.hasRoute<HomeRoute>() -> TopDest.HOME
            dest.hasRoute<SearchRoute>() -> TopDest.SEARCH
            dest.hasRoute<LibraryRoute>() -> TopDest.LIBRARY
            dest.hasRoute<SettingsRoute>() || dest.hasRoute<SettingsPageRoute>() -> TopDest.SETTINGS
            else -> null
        }
        val landscape = isLandscape()
        val haze = rememberHazeState()
        val profile by container.repo.currentProfile.collectAsStateWithLifecycle()

        Box(Modifier.fillMaxSize().background(AppTheme.colors.bg)) {
            // En horizontal, el riel mide 76 dp MÁS el hueco de la cámara o de la barra del sistema
            // de ese lado; el contenido se aparta lo mismo, y también del lado contrario.
            val dir = LocalLayoutDirection.current
            val safe = WindowInsets.safeDrawing.asPaddingValues()
            val startInset = if (landscape) safe.calculateStartPadding(dir) else 0.dp
            val endInset = if (landscape) safe.calculateEndPadding(dir) else 0.dp
            val railPad = if (landscape && current != null) 76.dp + startInset else startInset
            Box(Modifier.fillMaxSize().hazeSource(haze)) {
                NavHost(
                    navController = navController,
                    startDestination = if (settings.onboarded) HomeRoute else WelcomeRoute,
                    modifier = Modifier.fillMaxSize().padding(start = railPad, end = endInset),
                    enterTransition = { fadeIn() },
                    exitTransition = { fadeOut() },
                    popEnterTransition = { fadeIn() },
                    popExitTransition = { fadeOut() },
                ) {
                    composable<WelcomeRoute> { WelcomeScreen(nav) }
                    composable<HomeRoute> { HomeScreen(nav) }
                    composable<SearchRoute> { SearchScreen(nav, it.toRoute<SearchRoute>().query) }
                    composable<LibraryRoute> { LibraryScreen(nav, it.toRoute<LibraryRoute>().tab) }
                    composable<SettingsRoute> { SettingsScreen(nav) }
                    composable<SettingsPageRoute>(enterTransition = { slideIn() }, popExitTransition = { slideOut() }) {
                        SettingsScreen(nav, it.toRoute<SettingsPageRoute>().page)
                    }
                    composable<MovieRoute>(enterTransition = { slideIn() }, popExitTransition = { slideOut() }) {
                        MovieScreen(nav, it.toRoute<MovieRoute>().id)
                    }
                    composable<ShowRoute>(enterTransition = { slideIn() }, popExitTransition = { slideOut() }) {
                        ShowScreen(nav, it.toRoute<ShowRoute>().id)
                    }
                    composable<FoldersRoute> { FoldersScreen(nav) }
                    composable<FolderRoute> { FolderDetailScreen(nav, it.toRoute<FolderRoute>().id) }
                    composable<ReviewRoute> {
                        val r = it.toRoute<ReviewRoute>()
                        ReviewScreen(nav, r.folderId.takeIf { id -> id >= 0 }, r.fileId.takeIf { id -> id >= 0 })
                    }
                    composable<ProfilesRoute> { ProfilesScreen(nav) }
                    composable<BackupRoute> { BackupScreen(nav) }
                }
            }
            // El gesto de atrás hace exactamente lo mismo que el botón «volver» (misma animación),
            // en vez de la animación predictiva a medio arrastrar. Va después del NavHost para
            // tener prioridad sobre el suyo; las hojas y diálogos abiertos siguen yendo antes.
            BackHandler(enabled = entry != null && navController.previousBackStackEntry != null) {
                navController.popBackStack()
            }
            if (landscape) {
                AnimatedVisibility(current != null, modifier = Modifier.align(Alignment.CenterStart), enter = fadeIn(), exit = fadeOut()) {
                    SideRail(
                        current = current, onSelect = nav::top, haze = haze,
                        avatarName = profile?.name ?: "", avatarColor = profile?.color ?: 0xFF3A3F6BL,
                        onAvatar = nav::profiles,
                    )
                }
            } else {
                AnimatedVisibility(
                    current != null, modifier = Modifier.align(Alignment.BottomCenter),
                    enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
                ) {
                    BottomNav(current, nav::top, haze)
                }
            }
            if (current != null) UpdatePrompt()
        }
    }
}

private fun slideIn(): EnterTransition = fadeIn() + slideInVertically { it / 12 }
private fun slideOut(): ExitTransition = fadeOut() + slideOutVertically { it / 12 }
