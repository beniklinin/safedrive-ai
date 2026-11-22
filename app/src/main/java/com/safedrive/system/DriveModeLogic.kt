package com.safedrive.system

/** Who turned Drive Mode on. Decides whether a car disconnect may turn it off. */
enum class DriveSource { NONE, CAR, MANUAL }

data class DriveState(val on: Boolean = false, val source: DriveSource = DriveSource.NONE) {
    companion object {
        val OFF = DriveState()
    }
}

sealed interface DriveEvent {
    data class CarConnected(val address: String) : DriveEvent
    data class CarDisconnected(val address: String) : DriveEvent
    data object ManualOn : DriveEvent
    data object ManualOff : DriveEvent

    /** A manual Drive Mode reached its time limit without the car (see [ManualTimer]). */
    data object ManualTimeout : DriveEvent

    /** The user picked a different car (or cleared it). */
    data object CarChanged : DriveEvent
}

/** Pure Drive Mode rules (docs/DECISIONS.md, 2026-11-18). No Android dependencies, unit-tested. */
object DriveModeLogic {
    fun reduce(state: DriveState, event: DriveEvent, selectedCar: String?): DriveState = when (event) {
        // The selected car also takes over a manual Drive Mode: its timer stops, and it ends on disconnect.
        is DriveEvent.CarConnected -> when {
            !isSelected(event.address, selectedCar) -> state
            state.on && state.source != DriveSource.MANUAL -> state
            else -> DriveState(true, DriveSource.CAR)
        }

        // Only a car-started Drive Mode ends on disconnect; a manual one stays until switched off.
        is DriveEvent.CarDisconnected ->
            if (isSelected(event.address, selectedCar) && state.source == DriveSource.CAR) DriveState.OFF else state

        DriveEvent.ManualOn -> if (state.on) state else DriveState(true, DriveSource.MANUAL)

        // Off even while the car is connected; it comes back on with the next connection.
        DriveEvent.ManualOff -> DriveState.OFF

        DriveEvent.CarChanged -> if (state.source == DriveSource.CAR) DriveState.OFF else state

        DriveEvent.ManualTimeout -> if (state.source == DriveSource.MANUAL) DriveState.OFF else state
    }

    private fun isSelected(address: String, selectedCar: String?) =
        selectedCar != null && address.equals(selectedCar, ignoreCase = true)
}
