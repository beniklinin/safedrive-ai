package com.safedrive.system

import org.junit.Assert.assertEquals
import org.junit.Test

class FeaturesTest {
    private val all = PermissionState(mic = true, notificationAccess = true, bluetooth = true, postNotifications = true)

    @Test fun nothingMissingWhenAllGranted() = assertEquals(emptyList<Feature>(), Features.missing(all))

    @Test fun eachPermissionTurnsOffOnlyItsFeature() {
        assertEquals(listOf(Feature.LISTEN), Features.missing(all.copy(mic = false)))
        assertEquals(listOf(Feature.READ_MESSAGES), Features.missing(all.copy(notificationAccess = false)))
        assertEquals(listOf(Feature.CAR_DETECTION), Features.missing(all.copy(bluetooth = false)))
        assertEquals(listOf(Feature.ONGOING_NOTIFICATION), Features.missing(all.copy(postNotifications = false)))
    }

    @Test fun mostImportantFirst() {
        val none = PermissionState(mic = false, notificationAccess = false, bluetooth = false, postNotifications = false)
        assertEquals(
            listOf(Feature.READ_MESSAGES, Feature.LISTEN, Feature.CAR_DETECTION, Feature.ONGOING_NOTIFICATION),
            Features.missing(none),
        )
    }
}
