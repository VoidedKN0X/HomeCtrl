package com.vknxworks.homectrl.data.settings

import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.flow.first

/**
 * The user's own settings as they are saved, or null while those can't be read. For whoever writes them down elsewhere: a
 * settings file made from [SafePrefs.cautious] would say "saved" without them, and put the defaults back later.
 */
suspend fun SafePrefs.own(): Preferences? = dataOrCautious.first().takeIf { it !== cautious }
