package com.github.mytv.myearthquakealert.update

import android.content.pm.PackageInstaller
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InstallFallbackPolicyTest {

    @Test
    fun `cancelled and generic failures fall back to the ROM installer`() {
        assertTrue(SessionInstaller.canFallbackOn(PackageInstaller.STATUS_FAILURE_ABORTED))
        assertTrue(SessionInstaller.canFallbackOn(PackageInstaller.STATUS_FAILURE_BLOCKED))
        assertTrue(SessionInstaller.canFallbackOn(PackageInstaller.STATUS_FAILURE))
    }

    @Test
    fun `package and device problems do not fall back`() {
        assertFalse(SessionInstaller.canFallbackOn(PackageInstaller.STATUS_FAILURE_INVALID))
        assertFalse(SessionInstaller.canFallbackOn(PackageInstaller.STATUS_FAILURE_CONFLICT))
        assertFalse(SessionInstaller.canFallbackOn(PackageInstaller.STATUS_FAILURE_STORAGE))
        assertFalse(SessionInstaller.canFallbackOn(PackageInstaller.STATUS_FAILURE_INCOMPATIBLE))
        assertFalse(SessionInstaller.canFallbackOn(PackageInstaller.STATUS_SUCCESS))
    }

    @Test
    fun `blocked without install permission stays on the permission card`() {
        assertFalse(SessionInstaller.shouldFallback(PackageInstaller.STATUS_FAILURE_BLOCKED, canRequestInstalls = false))
        assertTrue(SessionInstaller.shouldFallback(PackageInstaller.STATUS_FAILURE_BLOCKED, canRequestInstalls = true))
        assertTrue(SessionInstaller.shouldFallback(PackageInstaller.STATUS_FAILURE_ABORTED, canRequestInstalls = true))
        assertFalse(SessionInstaller.shouldFallback(PackageInstaller.STATUS_FAILURE_ABORTED, canRequestInstalls = false))
    }

    @Test
    fun `legacy android versions prefer the system installer before a session`() {
        assertTrue(SessionInstaller.preferSystemInstallerBeforeSession(30))
        assertFalse(SessionInstaller.preferSystemInstallerBeforeSession(31))
    }
}
