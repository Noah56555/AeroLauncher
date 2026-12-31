package com.aero.launcher

import android.content.Context

enum class LauncherLayoutMode {
    Auto,
    Mobile,
    Desktop
}

class LauncherPreferences(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "launcher-preferences",
        Context.MODE_PRIVATE
    )

    var backgroundAnimationEnabled: Boolean
        get() = preferences.getBoolean(KEY_BACKGROUND_ANIMATION, true)
        set(value) {
            preferences.edit().putBoolean(KEY_BACKGROUND_ANIMATION, value).apply()
        }

    var layoutMode: LauncherLayoutMode
        get() = preferences.getString(KEY_LAYOUT_MODE, null)
            ?.let { stored -> LauncherLayoutMode.entries.firstOrNull { it.name == stored } }
            ?: LauncherLayoutMode.Auto
        set(value) {
            preferences.edit().putString(KEY_LAYOUT_MODE, value.name).apply()
        }

    private companion object {
        const val KEY_BACKGROUND_ANIMATION = "background_animation_enabled"
        const val KEY_LAYOUT_MODE = "layout_mode"
    }
}
