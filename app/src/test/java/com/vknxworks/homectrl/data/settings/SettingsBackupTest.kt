package com.vknxworks.homectrl.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SettingsBackupTest {
    @Test
    fun roundTrip() {
        val s = AppSettings(useDashboards = false, showHidden = true, logbookHours = 6, lockTimeout = LockTimeout.MINUTES_5, hideScreenshots = true)
        val text = SettingsBackups.export(SettingsBackups.from(s, wallpaperColour = false, reduceTransparency = true, appVersion = "0.1.0", now = "2026-12-15T10:00:00Z"))
        assertTrue(text.contains("\"format\": \"homectrl-settings\""))
        val b = SettingsBackups.parse(text)
        val restored = SettingsBackups.apply(b, AppSettings())
        assertFalse(restored.useDashboards)
        assertTrue(restored.showHidden)
        assertEquals(6, restored.logbookHours)
        assertEquals(LockTimeout.IMMEDIATELY, restored.lockTimeout)
        assertTrue(restored.hideScreenshots)
        // Never servers or sign-ins.
        assertFalse(text.contains("server") || text.contains("token"))
    }

    @Test
    fun privacyOnlyStricter() {
        val cur = AppSettings(lockTimeout = LockTimeout.MINUTE_1, hideRecents = true, privateNotifications = true)
        val b = SettingsBackup(lockTimeout = "HOUR_1", hideRecents = false, privateNotifications = false)
        val r = SettingsBackups.apply(b, cur)
        assertEquals(LockTimeout.MINUTE_1, r.lockTimeout)
        assertTrue(r.hideRecents)
        assertTrue(r.privateNotifications)
        assertEquals(LockTimeout.IMMEDIATELY, SettingsBackups.apply(SettingsBackup(lockTimeout = "IMMEDIATELY"), cur).lockTimeout)
    }

    @Test
    fun refused() {
        for (t in listOf("{}", "[]", "not json", "{\"format\":\"docctrl-settings\"}")) {
            try {
                SettingsBackups.parse(t)
                fail(t)
            } catch (e: BackupFormatException) {
                assertFalse(e.newer)
            }
        }
        try {
            SettingsBackups.parse("{\"format\":\"homectrl-settings\",\"version\":2}")
            fail()
        } catch (e: BackupFormatException) {
            assertTrue(e.newer)
        }
    }
}
