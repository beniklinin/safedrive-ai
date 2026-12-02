package com.safedrive.system

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/** BLUETOOTH_CONNECT checks, the paired-device list, and "is this car connected right now". */
object BluetoothAccess {
    /** Runtime permission exists from Android 12; before that BLUETOOTH is granted at install. */
    val needsRuntimePermission: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    fun hasPermission(context: Context): Boolean =
        !needsRuntimePermission ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission") // guarded by hasPermission()
    fun pairedDevices(context: Context): List<Car> {
        if (!hasPermission(context)) return emptyList()
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
        return adapter.bondedDevices.orEmpty()
            .map { Car(it.address, it.name ?: it.address) }
            .sortedBy { it.name.lowercase() }
    }

    /** Calls [onConnected] (main thread, maybe twice) if [address] is connected over A2DP or headset. */
    @SuppressLint("MissingPermission") // guarded by hasPermission()
    fun checkConnected(context: Context, address: String, onConnected: () -> Unit) {
        if (!hasPermission(context)) return
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return
        if (!adapter.isEnabled) return
        for (profile in listOf(BluetoothProfile.A2DP, BluetoothProfile.HEADSET)) {
            adapter.getProfileProxy(
                context,
                object : BluetoothProfile.ServiceListener {
                    override fun onServiceConnected(p: Int, proxy: BluetoothProfile) {
                        val connected = proxy.connectedDevices.any { it.address.equals(address, ignoreCase = true) }
                        adapter.closeProfileProxy(p, proxy)
                        if (connected) onConnected()
                    }

                    override fun onServiceDisconnected(p: Int) = Unit
                },
                profile,
            )
        }
    }
}
