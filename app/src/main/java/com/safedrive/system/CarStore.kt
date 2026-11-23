package com.safedrive.system

import android.annotation.SuppressLint
import android.content.Context

/** A paired Bluetooth device the user marked as their car. */
data class Car(val address: String, val name: String)

/**
 * Local settings for Drive Mode: the chosen car and the current state (restored if the service
 * restarts). No message content is ever stored here.
 */
class CarStore(context: Context) {
    private val prefs = context.getSharedPreferences("drive_mode", Context.MODE_PRIVATE)

    fun car(): Car? {
        val address = prefs.getString(KEY_ADDRESS, null) ?: return null
        return Car(address, prefs.getString(KEY_NAME, null) ?: address)
    }

    fun saveCar(car: Car?) {
        prefs.edit().apply {
            if (car == null) remove(KEY_ADDRESS).remove(KEY_NAME)
            else putString(KEY_ADDRESS, car.address).putString(KEY_NAME, car.name)
        }.apply()
    }

    fun state(): DriveState {
        val source = runCatching { DriveSource.valueOf(prefs.getString(KEY_SOURCE, null) ?: "") }.getOrNull()
        return if (prefs.getBoolean(KEY_ON, false) && source != null) DriveState(true, source) else DriveState.OFF
    }

    fun saveState(state: DriveState) {
        prefs.edit().putBoolean(KEY_ON, state.on).putString(KEY_SOURCE, state.source.name).apply()
    }

    /** Whether we already explained and asked for the notification permission once. */
    var notificationPermissionAsked: Boolean
        get() = prefs.getBoolean(KEY_NOTIF_ASKED, false)
        set(value) = prefs.edit().putBoolean(KEY_NOTIF_ASKED, value).apply()

    /** When a manual Drive Mode turns itself off (wall-clock ms), 0 = no deadline. A time only, no content. */
    var manualDeadline: Long
        get() = prefs.getLong(KEY_MANUAL_DEADLINE, 0L)
        set(value) = prefs.edit().putLong(KEY_MANUAL_DEADLINE, value).apply()

    /** Deletes the car, the state and the deadline, synchronously (the process may be killed right after). */
    @SuppressLint("ApplySharedPref") // must be on disk before the process is killed
    fun clear() {
        prefs.edit().clear().commit()
    }

    private companion object {
        const val KEY_MANUAL_DEADLINE = "manual_deadline"
        const val KEY_ADDRESS = "car_address"
        const val KEY_NAME = "car_name"
        const val KEY_ON = "state_on"
        const val KEY_SOURCE = "state_source"
        const val KEY_NOTIF_ASKED = "notif_permission_asked"
    }
}
