package com.safedrive.system

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.IntentCompat

private const val TAG = "SafeDriveDriveMode"

/**
 * Bluetooth ACL connect/disconnect (exempt from implicit-broadcast limits, so it arrives while the
 * app is closed). Only the chosen car changes anything; that filtering happens in DriveModeLogic.
 * Never logs device names or addresses.
 */
class CarConnectionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val device = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            ?: return
        val event = when (intent.action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> DriveEvent.CarConnected(device.address)
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> DriveEvent.CarDisconnected(device.address)
            else -> return
        }
        // Diagnostic: event type and whether it is the chosen car only, never the address or name.
        val chosen = DriveModeController.init(context).car()?.address
        val connected = event is DriveEvent.CarConnected
        Log.d(TAG, "bt ${if (connected) "connected" else "disconnected"} matchesCar=${device.address.equals(chosen, ignoreCase = true)}")
        DriveModeController.onEvent(context, event)
    }
}
