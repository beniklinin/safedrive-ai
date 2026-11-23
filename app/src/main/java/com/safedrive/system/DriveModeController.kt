package com.safedrive.system

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.safedrive.BuildConfig
import com.safedrive.contract.SafeDrive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "SafeDriveDriveMode"

/**
 * Single source of truth for Drive Mode. Every event goes through [DriveModeLogic.reduce]; when
 * on/off changes it tells the brain (contract: Brain.driveMode), starts/stops the service, and
 * saves the state. A manual Drive Mode also gets a time limit ([ManualTimer]). All work runs on
 * the main thread.
 */
object DriveModeController {
    private val main = Handler(Looper.getMainLooper())
    private var store: CarStore? = null
    private lateinit var appContext: Context

    private val _state = MutableStateFlow(DriveState.OFF)
    val state: StateFlow<DriveState> = _state.asStateFlow()

    private val _car = MutableStateFlow<Car?>(null)
    val car: StateFlow<Car?> = _car.asStateFlow()

    /** Loads the saved car and state. Safe to call many times. */
    fun init(context: Context): CarStore {
        store?.let { return it }
        appContext = context.applicationContext
        val s = CarStore(appContext)
        store = s
        _car.value = s.car()
        _state.value = s.state()
        if (_state.value.source == DriveSource.MANUAL) {
            if (ManualTimer.isExpired(s.manualDeadline, now())) {
                // The time limit passed while the process was dead: stay off.
                Log.d(TAG, "driveMode on=false source=MANUAL via=ManualTimeout (restore)")
                _state.value = DriveState.OFF
                s.saveState(DriveState.OFF)
                s.manualDeadline = 0L
            } else if (s.manualDeadline == 0L) {
                armTimer(s) // saved before this version: start the limit now
            } else {
                DriveModeTimeoutReceiver.schedule(appContext, s.manualDeadline)
            }
        }
        if (_state.value.on) {
            // Process restarted while Drive Mode was on: bring the brain and the service back.
            SafeDrive.brain.driveMode(true)
            DriveModeService.start(appContext, _state.value.source)
        }
        return s
    }

    fun onEvent(context: Context, event: DriveEvent) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { onEvent(context, event) }
            return
        }
        val s = init(context)
        val old = _state.value
        val new = DriveModeLogic.reduce(old, event, _car.value?.address)
        if (new == old) return
        _state.value = new
        s.saveState(new)
        if (new.source == DriveSource.MANUAL && old.source != DriveSource.MANUAL) armTimer(s)
        if (new.source != DriveSource.MANUAL && old.source == DriveSource.MANUAL) disarmTimer(s)
        if (new.on != old.on) {
            // via = event type only (CarConnected, ManualOff, ...); never the device address.
            Log.d(TAG, "driveMode on=${new.on} source=${new.source} via=${event::class.simpleName}")
            SafeDrive.brain.driveMode(new.on)
            if (new.on) DriveModeService.start(appContext, new.source) else DriveModeService.stop(appContext)
        } else if (new.on) {
            // Manual → car: same service, only the notification text changes. No new foreground
            // start, so a microphone type the service already has is kept.
            Log.d(TAG, "driveMode source=${new.source} via=${event::class.simpleName}")
            DriveModeService.updateNotification(appContext)
        }
    }

    /** The driver tapped the screen: a manual Drive Mode gets its full time again. A voice "yes" never does. */
    fun onUserTap(context: Context) {
        val s = init(context)
        if (_state.value.source != DriveSource.MANUAL) return
        armTimer(s)
        DriveModeService.updateNotification(appContext)
    }

    /** From [DriveModeTimeoutReceiver]. Checks the saved deadline, so a stale alarm after a tap does nothing. */
    fun onTimeoutAlarm(context: Context) {
        val s = init(context)
        if (_state.value.source == DriveSource.MANUAL && ManualTimer.isExpired(s.manualDeadline, now())) {
            onEvent(context, DriveEvent.ManualTimeout)
        }
    }

    /** When a manual Drive Mode turns itself off (wall-clock ms), or 0 if it is not manual. For the notification. */
    fun manualDeadline(): Long =
        if (_state.value.source == DriveSource.MANUAL) store?.manualDeadline ?: 0L else 0L

    /** Saves the chosen car; if it is already connected, Drive Mode turns on right away. */
    fun selectCar(context: Context, car: Car) {
        val s = init(context)
        if (car.address == _car.value?.address) return
        onEvent(context, DriveEvent.CarChanged)
        s.saveCar(car)
        _car.value = car
        BluetoothAccess.checkConnected(appContext, car.address) {
            onEvent(appContext, DriveEvent.CarConnected(car.address))
        }
    }

    /** Forgets the car (settings). A Drive Mode the car started turns off; a manual one stays. */
    fun clearCar(context: Context) {
        val s = init(context)
        if (_car.value == null) return
        onEvent(context, DriveEvent.CarChanged)
        s.saveCar(null)
        _car.value = null
    }

    /**
     * "Delete all data" (settings): Drive Mode off, the timer alarm cancelled, every saved setting
     * and the car deleted. The caller then clears the rest of the app's data (records, files,
     * permissions) through the system and the process ends, so nothing in memory survives either.
     */
    fun wipeAll(context: Context) {
        val s = init(context)
        onEvent(context, DriveEvent.ManualOff)
        DriveModeTimeoutReceiver.cancel(appContext)
        s.clear()
        SettingsStore(appContext).clear()
        _car.value = null
        Log.d(TAG, "all data wiped")
    }

    private fun armTimer(s: CarStore) {
        val at = ManualTimer.deadline(now(), BuildConfig.MANUAL_TIMEOUT_MIN)
        s.manualDeadline = at
        DriveModeTimeoutReceiver.schedule(appContext, at)
    }

    private fun disarmTimer(s: CarStore) {
        s.manualDeadline = 0L
        DriveModeTimeoutReceiver.cancel(appContext)
    }

    private fun now() = System.currentTimeMillis()
}
