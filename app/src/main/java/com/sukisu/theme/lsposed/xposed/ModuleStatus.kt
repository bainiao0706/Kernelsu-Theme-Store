package com.sukisu.theme.lsposed.xposed

import android.content.Context

object ModuleStatus {
    private const val PREFS_NAME = "lsposed_status"
    private const val KEY_LAST_PKG = "last_hooked_pkg"
    private const val KEY_LAST_TIME = "last_hooked_time"

    // Hooked by ThemeModuleEntry when loaded into com.sukisu.theme.lsposed
    @JvmStatic
    fun isModuleActive(): Boolean = false

    // Hooked by ThemeModuleEntry when loaded into com.sukisu.theme.lsposed
    @JvmStatic
    fun getXposedVersion(): Int = 0

    fun recordHostHook(context: Context, packageName: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_PKG, packageName)
            .putLong(KEY_LAST_TIME, System.currentTimeMillis())
            .apply()
    }

    fun getLastHookedPackage(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LAST_PKG, "") ?: ""

    fun getLastHookedTime(context: Context): Long =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_TIME, 0L)
}
