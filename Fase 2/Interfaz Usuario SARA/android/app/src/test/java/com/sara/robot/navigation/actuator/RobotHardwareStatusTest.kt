package com.sara.robot.navigation.actuator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RobotHardwareStatusTest {

    @Test
    fun defaultTractionPwm_staysAtMedium150() {
        val status = RobotHardwareStatus()
        assertEquals(150, status.calibratedTractionPwm)
    }

    @Test
    fun usbPermissionPrompt_isDeferredOnlyWhenMissingPermissionAndDeferralActive() {
        assertTrue(SerialDispatcher.shouldDeferUsbPermissionPrompt(hasUsbPermission = false, deferPrompt = true))
        assertFalse(SerialDispatcher.shouldDeferUsbPermissionPrompt(hasUsbPermission = true, deferPrompt = true))
        assertFalse(SerialDispatcher.shouldDeferUsbPermissionPrompt(hasUsbPermission = false, deferPrompt = false))
    }
}
