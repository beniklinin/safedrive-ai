package com.safedrive.system

import com.safedrive.system.DriveEvent.CarChanged
import com.safedrive.system.DriveEvent.CarConnected
import com.safedrive.system.DriveEvent.CarDisconnected
import com.safedrive.system.DriveEvent.ManualOff
import com.safedrive.system.DriveEvent.ManualOn
import org.junit.Assert.assertEquals
import org.junit.Test

class DriveModeLogicTest {
    private val car = "AA:BB:CC:DD:EE:FF"
    private val headphones = "11:22:33:44:55:66"
    private val byCar = DriveState(true, DriveSource.CAR)
    private val manual = DriveState(true, DriveSource.MANUAL)
    private val off = DriveState.OFF

    private fun reduce(state: DriveState, event: DriveEvent, selected: String? = car) =
        DriveModeLogic.reduce(state, event, selected)

    @Test
    fun selectedCarConnectTurnsOn() {
        assertEquals(byCar, reduce(off, CarConnected(car)))
    }

    @Test
    fun addressMatchIgnoresCase() {
        assertEquals(byCar, reduce(off, CarConnected(car.lowercase())))
    }

    @Test
    fun otherDeviceChangesNothing() {
        assertEquals(off, reduce(off, CarConnected(headphones)))
        assertEquals(byCar, reduce(byCar, CarDisconnected(headphones)))
    }

    @Test
    fun noCarSelectedChangesNothing() {
        assertEquals(off, reduce(off, CarConnected(car), selected = null))
    }

    @Test
    fun carDisconnectTurnsOffCarStartedMode() {
        assertEquals(off, reduce(byCar, CarDisconnected(car)))
    }

    @Test
    fun carDisconnectKeepsManualMode() {
        assertEquals(manual, reduce(manual, CarDisconnected(car)))
    }

    @Test
    fun carConnectKeepsManualSource() {
        assertEquals(manual, reduce(manual, CarConnected(car)))
    }

    @Test
    fun manualOnAndOff() {
        assertEquals(manual, reduce(off, ManualOn))
        assertEquals(off, reduce(manual, ManualOff))
    }

    @Test
    fun manualOffWorksWhileCarConnected() {
        val afterOff = reduce(byCar, ManualOff)
        assertEquals(off, afterOff)
        // Stays off on a later disconnect, and comes back with the next connection.
        assertEquals(off, reduce(afterOff, CarDisconnected(car)))
        assertEquals(byCar, reduce(off, CarConnected(car)))
    }

    @Test
    fun manualOnWhileOnByCarKeepsState() {
        assertEquals(byCar, reduce(byCar, ManualOn))
    }

    @Test
    fun changingCarTurnsOffCarStartedModeOnly() {
        assertEquals(off, reduce(byCar, CarChanged))
        assertEquals(manual, reduce(manual, CarChanged))
        assertEquals(off, reduce(off, CarChanged))
    }
}
