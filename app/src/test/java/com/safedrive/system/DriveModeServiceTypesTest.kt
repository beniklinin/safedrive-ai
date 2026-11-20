package com.safedrive.system

import android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
import android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
import android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
import com.safedrive.system.DriveModeService.Companion.fgsTypes
import org.junit.Assert.assertEquals
import org.junit.Test

/** Foreground service types: the microphone type keeps listening alive with the screen off. */
class DriveModeServiceTypesTest {

    @Test fun manualWithMicIsMicrophoneOnly() =
        assertEquals(FOREGROUND_SERVICE_TYPE_MICROPHONE, fgsTypes(34, DriveSource.MANUAL, mic = true))

    @Test fun manualWithoutMicIsSpecialUseOnAndroid14() =
        assertEquals(FOREGROUND_SERVICE_TYPE_SPECIAL_USE, fgsTypes(34, DriveSource.MANUAL, mic = false))

    @Test fun manualWithoutMicBeforeAndroid14UsesManifestTypes() =
        assertEquals(0, fgsTypes(33, DriveSource.MANUAL, mic = false))

    @Test fun carWithMicAddsMicrophone() =
        assertEquals(
            FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or FOREGROUND_SERVICE_TYPE_MICROPHONE,
            fgsTypes(34, DriveSource.CAR, mic = true),
        )

    @Test fun carWithoutMicIsConnectedDeviceOnly() =
        assertEquals(FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE, fgsTypes(34, DriveSource.CAR, mic = false))

    @Test fun noMicrophoneTypeOnAndroid10() =
        assertEquals(FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE, fgsTypes(29, DriveSource.CAR, mic = true))

    @Test fun noTypesBeforeAndroid10() =
        assertEquals(0, fgsTypes(28, DriveSource.CAR, mic = true))
}
