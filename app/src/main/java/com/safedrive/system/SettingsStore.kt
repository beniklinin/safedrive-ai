package com.safedrive.system

import android.content.Context

/** App settings on the phone (SharedPreferences "settings"). No message content is ever stored here. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** The first-run wizard was finished or skipped. */
    var onboardingDone: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDING_DONE, false)
        set(value) = prefs.edit().putBoolean(KEY_ONBOARDING_DONE, value).apply()

    companion object {
        const val FILE = "settings"
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
    }
}
