package com.safedrive.system

import android.annotation.SuppressLint
import android.content.Context
import com.safedrive.contract.SourceApp

/**
 * App settings on the phone (SharedPreferences "settings"): flags and switches only. No message
 * content, no sender names and no group names are ever stored here.
 */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** The first-run wizard was finished or skipped. */
    var onboardingDone: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDING_DONE, false)
        set(value) = prefs.edit().putBoolean(KEY_ONBOARDING_DONE, value).apply()

    var whatsappEnabled: Boolean
        get() = prefs.getBoolean(KEY_WHATSAPP, true)
        set(value) = prefs.edit().putBoolean(KEY_WHATSAPP, value).apply()

    var smsEnabled: Boolean
        get() = prefs.getBoolean(KEY_SMS, true)
        set(value) = prefs.edit().putBoolean(KEY_SMS, value).apply()

    var muteGroups: Boolean
        get() = prefs.getBoolean(KEY_MUTE_GROUPS, MessageSettings.DEFAULT.muteGroups)
        set(value) = prefs.edit().putBoolean(KEY_MUTE_GROUPS, value).apply()

    fun messageSettings(): MessageSettings = MessageSettings(
        enabledApps = buildSet {
            if (whatsappEnabled) add(SourceApp.WHATSAPP)
            if (smsEnabled) add(SourceApp.SMS)
        },
        muteGroups = muteGroups,
    )

    /** Deletes every setting, synchronously (the process may be killed right after). */
    @SuppressLint("ApplySharedPref") // must be on disk before the process is killed
    fun clear() {
        prefs.edit().clear().commit()
    }

    companion object {
        const val FILE = "settings"
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
        private const val KEY_WHATSAPP = "app_whatsapp"
        private const val KEY_SMS = "app_sms"
        private const val KEY_MUTE_GROUPS = "mute_groups"
    }
}
