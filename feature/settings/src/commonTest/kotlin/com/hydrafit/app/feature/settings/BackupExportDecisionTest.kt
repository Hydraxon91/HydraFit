package com.hydrafit.app.feature.settings

import kotlin.test.Test
import kotlin.test.assertEquals

class BackupExportDecisionTest {

    @Test
    fun anEncryptedExportWhosePasswordWasLostFailsClosed() {
        // The encryption choice survives recreation while the password does not, so the picker must
        // report the lost state and write nothing rather than downgrading to plaintext.
        assertEquals(
            BackupExportDecision.ENCRYPTION_LOST,
            backupExportDecision(encrypt = true, password = "")
        )
    }

    @Test
    fun aSurvivingPasswordStaysEncryptedAndAPlainExportStaysPlain() {
        assertEquals(
            BackupExportDecision.WRITE_ENCRYPTED,
            backupExportDecision(encrypt = true, password = "pw")
        )
        assertEquals(
            BackupExportDecision.WRITE_PLAIN,
            backupExportDecision(encrypt = false, password = "")
        )
        assertEquals(
            BackupExportDecision.WRITE_PLAIN,
            backupExportDecision(encrypt = false, password = "unused")
        )
    }
}
