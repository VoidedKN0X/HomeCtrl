package com.vknxworks.homectrl

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.vknxworks.homectrl.data.ha.Tr
import com.vknxworks.homectrl.ui.lock.AppLock
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

class HomeCtrlApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        Tr.get = { id -> resources.getString(id) }
        Tr.fmt = { id, args -> resources.getString(id, *args) }
        Tr.language = { resources.configuration.locales[0].language }
        container = AppContainer(this)
        com.vknxworks.homectrl.ui.Net.start(this)
        // Android blocked the network while HomeCtrl was behind other apps without its background service:
        // once it may again, dropped connections and held sensor reports go out.
        container.appScope.launch {
            com.vknxworks.homectrl.ui.Net.allowed.distinctUntilChanged().drop(1).collect { ok ->
                if (ok) {
                    container.hub.networkAllowed()
                    container.background.networkAllowed()
                }
            }
        }
        // Another network (home Wi-Fi, mobile data, a VPN on or off): nothing goes over the old one's connections any
        // more, and Home Assistant's page moves to the address that answers there.
        container.appScope.launch {
            com.vknxworks.homectrl.ui.Net.onChange {
                com.vknxworks.homectrl.data.ha.forgetConnections()
                container.hub.networkChanged()
                container.web.networkChanged()
            }
        }
        // Background work (notifications, sensors) starts once the saved settings are read.
        container.appScope.launch {
            container.settings.current()
            container.background.start()
        }
        // The app lock: locks after the chosen time away ("Lock again").
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                AppLock.onForeground(container.vault.enabled, container.settings.settings.value.lockTimeout.millis)
            }

            override fun onStop(owner: LifecycleOwner) {
                AppLock.onBackground(container.vault.enabled, container.settings.settings.value.lockTimeout.millis)
                // Back on the home screen: a favourites widget there shows how things are now.
                container.appScope.launch { com.vknxworks.homectrl.notify.FavouritesWidget.refresh(this@HomeCtrlApp) }
            }
        })
    }
}
