package app.ocnotes.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalNetworkAccessTest {

    @Test
    fun `asks for local network permission on Android 17 when not granted`() {
        assertTrue(shouldRequestLocalNetworkPermission(sdkInt = 37, granted = false))
        assertTrue(shouldRequestLocalNetworkPermission(sdkInt = 38, granted = false))
    }

    @Test
    fun `never asks before Android 17`() {
        assertFalse(shouldRequestLocalNetworkPermission(sdkInt = 36, granted = false))
        assertFalse(shouldRequestLocalNetworkPermission(sdkInt = 29, granted = false))
    }

    @Test
    fun `does not ask when the permission is already granted`() {
        assertFalse(shouldRequestLocalNetworkPermission(sdkInt = 37, granted = true))
    }
}
