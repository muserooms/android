package io.github.muserooms.ui.setup

import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.BLUETOOTH_ADVERTISE
import android.Manifest.permission.BLUETOOTH_CONNECT
import android.Manifest.permission.POST_NOTIFICATIONS
import android.Manifest.permission.RECORD_AUDIO
import org.junit.Assert.assertEquals
import org.junit.Test

class AppPermissionsTest {
    @Test
    fun `asks only for what this Android knows`() {
        assertEquals(setOf(RECORD_AUDIO, ACCESS_FINE_LOCATION), AppPermissions.needed(30).toSet())
        assertEquals(setOf(RECORD_AUDIO, ACCESS_FINE_LOCATION, BLUETOOTH_ADVERTISE, BLUETOOTH_CONNECT), AppPermissions.needed(31).toSet())
        assertEquals(setOf(RECORD_AUDIO, ACCESS_FINE_LOCATION, BLUETOOTH_ADVERTISE, BLUETOOTH_CONNECT, POST_NOTIFICATIONS), AppPermissions.needed(33).toSet())
    }
}
