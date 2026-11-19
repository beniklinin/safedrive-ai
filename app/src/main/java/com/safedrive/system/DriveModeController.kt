package com.safedrive.system

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.safedrive.contract.SafeDrive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "SafeDriveDriveMode"

/**
 * Single source of truth for Drive Mode. Every event goes through [DriveModeLogic.reduce]; when
 * on/off changes it tells the brain (contract: Brain.driveMode), starts/stops the service, and
 * saves the state. All work runs on the main thread.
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
        if (new.on != old.on) {
            // via = event type only (CarConnected, ManualOff, ...); never the device address.
            Log.d(TAG, "driveMode on=${new.on} source=${new.source} via=${event::class.simpleName}")
            SafeDrive.brain.driveMode(new.on)
            if (new.on) DriveModeService.start(appContext, new.source) else DriveModeService.stop(appContext)
        }
    }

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
}
