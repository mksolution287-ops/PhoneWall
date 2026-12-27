package com.lumora.wallpapers.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.lumora.wallpapers.ui.components.GuideState
import com.lumora.wallpapers.ui.components.GuideOverlay
import com.lumora.wallpapers.ui.components.LocalGuide
import com.lumora.wallpapers.ui.components.GuideStep
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.lumora.wallpapers.PhoneWall
import com.lumora.wallpapers.ads.BannerAd
import com.lumora.wallpapers.ads.LocalAds
import com.lumora.wallpapers.data.model.Wallpaper
import com.lumora.wallpapers.ui.browse.BrowseScreen
import com.lumora.wallpapers.ui.collections.CollectionsScreen
import com.lumora.wallpapers.ui.components.LumoraBottomBar
import com.lumora.wallpapers.ui.components.TopLevelTab
import com.lumora.wallpapers.ui.detail.DetailScreen
import com.lumora.wallpapers.ui.favorites.FavoritesScreen
import com.lumora.wallpapers.ui.home.HomeScreen
import com.lumora.wallpapers.ui.language.LanguageScreen
import com.lumora.wallpapers.ui.navigation.BrowseRoute
import com.lumora.wallpapers.ui.navigation.CollectionsRoute
import com.lumora.wallpapers.ui.navigation.DetailRoute
import com.lumora.wallpapers.ui.navigation.FavoritesRoute
import com.lumora.wallpapers.ui.navigation.HomeRoute
import com.lumora.wallpapers.ui.navigation.LanguageRoute
import com.lumora.wallpapers.ui.navigation.OnboardingRoute
import com.lumora.wallpapers.ui.navigation.SettingsRoute
import com.lumora.wallpapers.ui.navigation.SplashRoute
import com.lumora.wallpapers.ui.navigation.TrendingRoute
import com.lumora.wallpapers.ui.navigation.route
import com.lumora.wallpapers.ui.navigation.toDetailRoute
import com.lumora.wallpapers.ui.onboarding.OnboardingScreen
import com.lumora.wallpapers.ui.settings.SettingsScreen
import com.lumora.wallpapers.ui.splash.SplashScreen
import com.lumora.wallpapers.ui.theme.Dimens
import com.lumora.wallpapers.ui.trending.TrendingScreen
import com.onesignal.OneSignal

@Composable
fun LumoraRoot() {
    val container = (LocalContext.current.applicationContext as PhoneWall).container
    val adConfig by container.ads.config.collectAsState()
    val adsReady by container.ads.ready.collectAsState()
    // Reserve space for the adaptive banner only while it can actually show.
    val bannerPad = if (adsReady && adConfig.adsEnabled && adConfig.bannerEnabled) 60.dp else 0.dp

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentTab = TopLevelTab.entries.firstOrNull { tab ->
        backStackEntry?.destination?.hierarchy?.any { it.hasRoute(tab.route::class) } == true
    }
    val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val tabContentPadding = PaddingValues(
        bottom = Dimens.bottomBarHeight + Dimens.bottomBarMargin * 2 + navBarInset + bannerPad,
    )

    // Analytics: screen_view for every destination.
    LaunchedEffect(backStackEntry) {
        backStackEntry?.destination?.route?.let { route ->
            container.analytics.screenView(
                route.substringAfterLast('.').substringBefore('/').substringBefore('?')
            )
        }
    }

    var notificationPromptRequested by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(currentTab != null) {
        if (currentTab != null && !notificationPromptRequested) {
            notificationPromptRequested = true
            OneSignal.Notifications.requestPermission(false)
        }
    }

    val guide = remember { GuideState() }
    CompositionLocalProvider(LocalAds provides container.ads, LocalGuide provides guide) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            LumoraNavHost(navController, tabContentPadding)

            AnimatedVisibility(
                visible = currentTab != null,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) {
                Column(Modifier.navigationBarsPadding()) {
                    LumoraBottomBar(
                        selected = currentTab ?: TopLevelTab.HOME,
                        onSelect = { tab -> if (tab != currentTab) navController.navigateToTab(tab) },
                    )
                    BannerAd()
                }
            }
            GuideOverlay(guide)
        }
    }
}

@Composable
private fun LumoraNavHost(navController: NavHostController, tabPadding: PaddingValues) {
    val guide = LocalGuide.current
    val ads = LocalAds.current
    var openingWallpaper by remember { mutableStateOf(false) }
    val openDetail: (Wallpaper) -> Unit = open@{ wallpaper ->
        val origin = navController.currentBackStackEntry ?: return@open
        if (openingWallpaper || origin.destination.hasRoute(DetailRoute::class)) return@open
        val proceed = {
            openingWallpaper = false
            if (navController.currentBackStackEntry === origin) {
                if (guide.step == GuideStep.SELECT) guide.go(GuideStep.PREVIEW)
                navController.navigate(wallpaper.toDetailRoute()) { launchSingleTop = true }
            }
        }
        openingWallpaper = true
        if (ads == null) proceed() else ads.showInterstitialThen("detail_open", proceed = proceed)
    }
    val openBrowse: (BrowseRoute) -> Unit = { navController.navigate(it) }

    NavHost(navController = navController, startDestination = SplashRoute) {
        composable<SplashRoute> {
            SplashScreen(onFinished = { destination ->
                navController.navigate(destination) { popUpTo<SplashRoute> { inclusive = true } }
            })
        }
        composable<LanguageRoute> {
            LanguageScreen(
                onContinue = { fromSettings ->
                    if (fromSettings) {
                        navController.popBackStack()
                    } else {
                        navController.navigate(OnboardingRoute) { popUpTo<LanguageRoute> { inclusive = true } }
                    }
                },
                onBack = { navController.popBackStack() },
            )
        }
        composable<OnboardingRoute> {
            OnboardingScreen(
                onFinished = { guide.go(GuideStep.SELECT); navController.navigate(HomeRoute) { popUpTo<OnboardingRoute> { inclusive = true } } },
                onBackToLanguage = {
                    navController.navigate(LanguageRoute()) { popUpTo<OnboardingRoute> { inclusive = true } }
                },
            )
        }
        composable<HomeRoute> {
            HomeScreen(contentPadding = tabPadding, onOpenWallpaper = openDetail, onBrowse = openBrowse)
        }
        composable<CollectionsRoute> {
            CollectionsScreen(contentPadding = tabPadding, onBrowse = openBrowse)
        }
        composable<TrendingRoute> {
            TrendingScreen(contentPadding = tabPadding, onOpenWallpaper = openDetail)
        }
        composable<FavoritesRoute> {
            FavoritesScreen(
                contentPadding = tabPadding,
                onOpenWallpaper = openDetail,
                onBrowse = { navController.navigateToTab(TopLevelTab.HOME) },
            )
        }
        composable<SettingsRoute> {
            SettingsScreen(
                contentPadding = tabPadding,
                onOpenLanguage = { navController.navigate(LanguageRoute(fromSettings = true)) },
            )
        }
        composable<BrowseRoute> {
            BrowseScreen(onBack = { navController.popBackStack() }, onOpenWallpaper = openDetail)
        }
        composable<DetailRoute> {
            DetailScreen(onBack = { navController.popBackStack() }, onBrowse = openBrowse)
        }
    }
}

private fun NavHostController.navigateToTab(tab: TopLevelTab) {
    navigate(tab.route) {
        popUpTo<HomeRoute> { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}