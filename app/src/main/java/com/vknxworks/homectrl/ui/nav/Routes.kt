package com.vknxworks.homectrl.ui.nav

import kotlinx.serialization.Serializable

/** The main screen: Home Assistant's layout (or the welcome screen without a server). */
@Serializable data object HomeRoute

// Opened from the drawer, the ⋮ menu or the You page
@Serializable data object YouRoute
@Serializable data object SettingsRoute
@Serializable data object SearchRoute
@Serializable data object FavouritesRoute
@Serializable data class AssistRoute(val question: String? = null)
@Serializable data class NotificationsRoute(val server: String? = null)
@Serializable data class EntityLogbookRoute(val id: String)
@Serializable data class ServerRoute(val id: String)
@Serializable data class SignInRoute(val id: String? = null)
