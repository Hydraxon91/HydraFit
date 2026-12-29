package com.hydrafit.app.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Platform document pickers for the data-transfer surface. Android offers Storage Access Framework
 * create/open launchers (backup export, history-CSV export, backup import); a platform without a
 * document surface renders no pickers (the section shows a note). The backup export picker also
 * asks whether to encrypt and collects the password before the file is created.
 */
@Composable
expect fun BackupSection(
    isSupported: Boolean,
    busy: Boolean,
    onExportTo: (handle: String, encrypted: Boolean, password: String?) -> Unit,
    onExportCsvTo: (String) -> Unit,
    onExportCardioCsvTo: (String) -> Unit,
    onImportFrom: (String) -> Unit,
    modifier: Modifier = Modifier
)

/** What the export picker may do once the user chooses the destination file. */
internal enum class BackupExportDecision {
    WRITE_PLAIN,
    WRITE_ENCRYPTED,
    ENCRYPTION_LOST
}

/**
 * Decides the export write from the surviving option state. An encrypted request whose password was
 * lost with the recreated UI never proceeds unencrypted: it reports [BackupExportDecision.ENCRYPTION_LOST]
 * and the caller writes nothing.
 */
internal fun backupExportDecision(encrypt: Boolean, password: String): BackupExportDecision = when {
    !encrypt -> BackupExportDecision.WRITE_PLAIN
    password.isEmpty() -> BackupExportDecision.ENCRYPTION_LOST
    else -> BackupExportDecision.WRITE_ENCRYPTED
}
