package com.vknxworks.homectrl.ui.nav

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation.NavHostController

/** One place that knows where things open. */
class Navigator(val nav: NavHostController) {

    fun navigate(route: Any) = nav.navigate(route) { launchSingleTop = true }

    fun back() {
        nav.popBackStack()
    }

    /** Back to the main screen. */
    fun home() {
        nav.popBackStack(HomeRoute, inclusive = false)
    }
}

val LocalNavigator = staticCompositionLocalOf<Navigator> { error("No navigator") }
