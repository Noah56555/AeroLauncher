package com.aero.launcher

import android.content.Context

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

    private companion object {
        const val KEY_BACKGROUND_ANIMATION = "background_animation_enabled"
    }
}
