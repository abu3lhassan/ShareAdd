package com.example.shareadd

import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import org.junit.Assert.assertEquals
import org.junit.Test

class BiometricUnlockTest {
    @Test
    fun android9And10UseStrongBiometricsWithoutDeviceCredential() {
        assertEquals(BIOMETRIC_STRONG, shareAddAuthenticators(28))
        assertEquals(BIOMETRIC_STRONG, shareAddAuthenticators(29))
    }

    @Test
    fun supportedVersionsKeepDeviceCredentialFallback() {
        assertEquals(BIOMETRIC_STRONG or DEVICE_CREDENTIAL, shareAddAuthenticators(26))
        assertEquals(BIOMETRIC_STRONG or DEVICE_CREDENTIAL, shareAddAuthenticators(27))
        assertEquals(BIOMETRIC_STRONG or DEVICE_CREDENTIAL, shareAddAuthenticators(30))
        assertEquals(BIOMETRIC_STRONG or DEVICE_CREDENTIAL, shareAddAuthenticators(36))
    }
}
