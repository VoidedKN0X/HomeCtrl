package com.vknxworks.homectrl

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.vknxworks.homectrl.data.ha.Look
import com.vknxworks.homectrl.data.ha.Tr
import com.vknxworks.homectrl.ui.lock.AppLock
import com.vknxworks.homectrl.ui.icons.Mdi
import kotlinx.coroutines.launch

class HomeCtrlApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        Tr.get = { id -> resources.getString(id) }
        Tr.fmt = { id, args -> resources.getString(id, *args) }
        Tr.language = { resources.configuration.locales[0].language }
        Mdi.load(this)
        Look.available = Mdi.names()
        container = AppContainer(this)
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
            }
        })
    }
}
