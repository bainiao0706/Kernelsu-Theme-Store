package com.sukisu.theme.lsposed

import android.app.Application

lateinit var moduleApp: ThemeModuleApp
    private set

class ThemeModuleApp : Application() {
    override fun onCreate() {
        super.onCreate()
        moduleApp = this
        com.sukisu.theme.lsposed.bridge.ThemeConfigStore.syncToWorldPrefs(this)
    }
}
