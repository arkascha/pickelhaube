package org.rustygnome.pickelhaube.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.rustygnome.pickelhaube.tr064.FritzConfig

class BackupRecordsTest {

    private val home = BoxProfile(id = "a", name = "Home", config = FritzConfig(host = "fritz.box", username = "u", password = "pw"))
    private val backup = SettingsBackup(
        profiles = listOf(home),
        activeProfileId = "a",
        options = AppOptions(
            deviceContactsEnabled = false,
            callLogEnabled = false,
            phoneSpeedDialsEnabled = true,
            phoneSpeedDials = listOf(SpeedDial("1", "Anna", "030123")),
            tileDeflections = emptyMap(),
            language = null,
        ),
    )

    private fun fp(b: SettingsBackup, withPasswords: Boolean = false) = BackupRecords.fingerprint(b, withPasswords)

    @Test
    fun `changes someone made change it`() {
        assertNotEquals(fp(backup), fp(backup.copy(profiles = listOf(home.copy(name = "Office")))))
        assertNotEquals(fp(backup), fp(backup.copy(options = backup.options.copy(keyTonesEnabled = true))))
        assertNotEquals(fp(backup), fp(backup.copy(options = backup.options.copy(phoneSpeedDials = emptyList()))))
        assertNotEquals(fp(backup), fp(backup.copy(profiles = emptyList())))
    }

    @Test
    fun `what the app found out on its own does not`() {
        val found = home.copy(model = "FRITZ!Box 7530 AX", serialNumber = "123", callMonitor = true, deviceId = "uuid")
        assertEquals(fp(backup), fp(backup.copy(profiles = listOf(found), activeProfileId = null)))
    }

    @Test
    fun `the password counts only for a backup holding the passwords`() {
        val newPassword = backup.copy(profiles = listOf(home.copy(config = home.config.copy(password = "new"))))
        assertEquals(fp(backup), fp(newPassword))
        assertNotEquals(fp(backup, withPasswords = true), fp(newPassword, withPasswords = true))
    }

    @Test
    fun `the newest comes first, each file once, at most a few`() {
        fun record(uri: String, time: Long) = BackupRecord(uri, uri, time, false, "f")
        var list = emptyList<BackupRecord>()
        (1..7).forEach { list = BackupRecords.adding(list, record("u$it", it.toLong())) }
        assertEquals(listOf("u7", "u6", "u5", "u4", "u3"), list.map { it.uri })
        list = BackupRecords.adding(list, record("u5", 8))
        assertEquals(listOf("u5", "u7", "u6", "u4", "u3"), list.map { it.uri })
        assertEquals(list, BackupRecords.fromJson(BackupRecords.toJson(list)))
        assertEquals(emptyList<BackupRecord>(), BackupRecords.fromJson("not json"))
    }
}
