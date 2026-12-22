package com.vknxworks.homectrl.ui.nav

import kotlinx.serialization.Serializable

/** The main screen: Home Assistant's own pages (or the welcome screen without a server). */
@Serializable data object HomeRoute

// HomeCtrl's own screens, opened from Home Assistant's settings ("Companion app"), a shortcut or the error page
@Serializable data object YouRoute
@Serializable data object SettingsRoute
@Serializable data class ServerRoute(val id: String)
@Serializable data class SignInRoute(val id: String? = null)
