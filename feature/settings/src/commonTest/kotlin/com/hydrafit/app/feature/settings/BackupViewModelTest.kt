package com.hydrafit.app.feature.settings

import com.hydrafit.app.core.domain.backup.BACKUP_FORMAT
import com.hydrafit.app.core.domain.backup.BackupActivationRecord
import com.hydrafit.app.core.domain.backup.BackupActivationWorkoutRecord
import com.hydrafit.app.core.domain.backup.BackupApplyError
import com.hydrafit.app.core.domain.backup.BackupApplyMode
import com.hydrafit.app.core.domain.backup.BackupCatalog
import com.hydrafit.app.core.domain.backup.BackupCatalogManifest
import com.hydrafit.app.core.domain.backup.BackupCrypto
import com.hydrafit.app.core.domain.backup.BackupEncryption
import com.hydrafit.app.core.domain.backup.BackupEncryptionKeyStore
import com.hydrafit.app.core.domain.backup.BackupEquipmentRecord
import com.hydrafit.app.core.domain.backup.BackupException
import com.hydrafit.app.core.domain.backup.BackupExerciseRecord
import com.hydrafit.app.core.domain.backup.BackupFailure
import com.hydrafit.app.core.domain.backup.BackupFile
import com.hydrafit.app.core.domain.backup.BackupJson
import com.hydrafit.app.core.domain.backup.BackupMergeKeys
import com.hydrafit.app.core.domain.backup.BackupMergeSelection
import com.hydrafit.app.core.domain.backup.BackupOccurrenceEntryRecord
import com.hydrafit.app.core.domain.backup.BackupOccurrenceRecord
import com.hydrafit.app.core.domain.backup.BackupRepository
import com.hydrafit.app.core.domain.backup.BackupRestPreferenceRecord
import com.hydrafit.app.core.domain.backup.BackupStagingRepository
import com.hydrafit.app.core.domain.backup.BackupValidator
import com.hydrafit.app.core.domain.backup.BackupWorkoutSessionRecord
import com.hydrafit.app.core.domain.backup.BackupWorkoutSetRecord
import com.hydrafit.app.core.domain.backup.ExportBackupUseCase
import com.hydrafit.app.core.domain.backup.PendingBackup
import com.hydrafit.app.core.domain.backup.PreviewBackupUseCase
import com.hydrafit.app.core.domain.backup.PreviewMergeUseCase
import com.hydrafit.app.core.domain.backup.RestoreBackupUseCase
import com.hydrafit.app.core.domain.backup.StagedBackupDocumentJson
import com.hydrafit.app.core.domain.backup.StoredBackupKey
import com.hydrafit.app.core.domain.backup.VerifyBackupSnapshotUseCase
import com.hydrafit.app.core.domain.cardio.CardioActivity
import com.hydrafit.app.core.domain.cardio.CardioActivityType
import com.hydrafit.app.core.domain.cardio.CardioRepository
import com.hydrafit.app.core.domain.engine.ExerciseCatalog
import com.hydrafit.app.core.domain.equipment.Exercise
import com.hydrafit.app.core.domain.fatigue.LoggedSet
import com.hydrafit.app.core.domain.time.TimeProvider
import com.hydrafit.app.core.domain.transfer.ExportWorkoutHistoryCsvUseCase
import com.hydrafit.app.core.domain.transfer.WorkoutHistoryCsvWriter
import com.hydrafit.app.core.domain.workout.PerformedClusterSegment
import com.hydrafit.app.core.domain.workout.WorkoutCluster
import com.hydrafit.app.core.domain.workout.WorkoutLogRepository
import com.hydrafit.app.core.domain.workout.WorkoutSession
import com.hydrafit.app.core.domain.workout.WorkoutSessionRepository
import com.hydrafit.app.core.domain.workout.WorkoutSet
import com.hydrafit.app.core.userdata.backup.BackupFileStore
import com.hydrafit.app.core.userdata.settings.AppVersionProvider
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class BackupViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun exportsToTheChosenDocument() = runTest(dispatcher) {
        val store = FakeBackupFileStore()
        val viewModel = viewModel(store, FakeBackupRepository())

        viewModel.export("content://dest")
        advanceUntilIdle()

        assertTrue(store.written.single().contains("\"format\":\"hydrafit-backup\""))
        assertEquals(BackupStatus.Exported, viewModel.state.value.status)
    }

    @Test
    fun validFileShowsPreviewAndCancelStagesNothing() = runTest(dispatcher) {
        val repository = FakeBackupRepository()
        val staging = FakeBackupStagingRepository()
        val store = FakeBackupFileStore(content = BackupJson.encode(repository.exported))
        val viewModel = viewModel(store, repository, staging)

        viewModel.`import`("content://src")
        advanceUntilIdle()

        assertNotNull(viewModel.state.value.preview)
        viewModel.cancelPreview()
        assertNull(viewModel.state.value.preview)
        assertNull(staging.staged.lastOrNull())
    }

    @Test
    fun invalidFileReportsMalformedWithoutPreview() = runTest(dispatcher) {
        val viewModel =
            viewModel(FakeBackupFileStore(content = "not a backup"), FakeBackupRepository())

        viewModel.`import`("content://src")
        advanceUntilIdle()

        assertNull(viewModel.state.value.preview)
        assertEquals(BackupStatus.Failed(BackupFailure.MALFORMED), viewModel.state.value.status)
    }

    @Test
    fun confirmRestoreStagesAndClearsThePreview() = runTest(dispatcher) {
        val repository = FakeBackupRepository()
        val staging = FakeBackupStagingRepository()
        val store = FakeBackupFileStore(content = BackupJson.encode(repository.exported))
        val viewModel = viewModel(store, repository, staging)

        viewModel.`import`("content://src")
        advanceUntilIdle()
        viewModel.confirmRestore()
        advanceUntilIdle()

        assertNotNull(staging.staged.lastOrNull())
        val staged = StagedBackupDocumentJson.decodeOrLegacy(staging.staged.single().payload)
        assertEquals(BackupApplyMode.REPLACE, staged.mode)
        assertNull(viewModel.state.value.preview)
        assertEquals(BackupStatus.RestoreStaged, viewModel.state.value.status)
    }

    @Test
    fun surfacesAPendingApplyErrorAndClearsIt() = runTest(dispatcher) {
        val staging = FakeBackupStagingRepository()
        staging.pendingError = BackupApplyError(BackupFailure.STARTUP_UNSTABLE, null, 1L)
        val viewModel = viewModel(FakeBackupFileStore(), FakeBackupRepository(), staging)

        advanceUntilIdle()

        assertEquals(
            BackupStatus.Failed(BackupFailure.STARTUP_UNSTABLE),
            viewModel.state.value.status
        )
        assertNull(staging.pendingError)
    }

    @Test
    fun reportsUnsupportedStore() = runTest(dispatcher) {
        val viewModel = viewModel(
            FakeBackupFileStore(isSupported = false),
            FakeBackupRepository()
        )

        assertFalse(viewModel.state.value.isSupported)
    }

    @Test
    fun encryptedExportWritesASealedEnvelope() = runTest(dispatcher) {
        val store = FakeBackupFileStore()
        val encryption = testEncryption(FakeBackupEncryptionCrypto())
        val viewModel = viewModel(store, FakeBackupRepository(), encryption = encryption)

        viewModel.export("content://dest", encrypted = true, password = "pw")
        advanceUntilIdle()

        assertTrue(encryption.looksEncrypted(store.written.single()))
        assertEquals(BackupStatus.Exported, viewModel.state.value.status)
    }

    @Test
    fun anEncryptedExportWithoutAPasswordFailsWithoutWritingPlaintext() = runTest(dispatcher) {
        val store = FakeBackupFileStore()
        val viewModel = viewModel(store, FakeBackupRepository())

        viewModel.export("content://dest", encrypted = true, password = null)
        advanceUntilIdle()

        assertTrue(store.written.isEmpty())
        assertEquals(
            BackupStatus.Failed(BackupFailure.ENCRYPTION_FAILED),
            viewModel.state.value.status
        )
    }

    @Test
    fun anEncryptedImportPromptsAndThenUnlocksIntoAPreview() = runTest(dispatcher) {
        val repository = FakeBackupRepository()
        val encryption = testEncryption(FakeBackupEncryptionCrypto())
        val payload = encryption.sealWithPassword(
            BackupJson.encode(repository.exported),
            "pw".toCharArray()
        )
        val viewModel = viewModel(
            FakeBackupFileStore(content = payload),
            repository,
            encryption = encryption
        )

        viewModel.`import`("content://src")
        advanceUntilIdle()

        assertTrue(viewModel.state.value.unlocking)
        assertNull(viewModel.state.value.preview)

        viewModel.unlockImport("pw")
        advanceUntilIdle()

        assertFalse(viewModel.state.value.unlocking)
        assertNotNull(viewModel.state.value.preview)
        assertNull(viewModel.state.value.status)
    }

    @Test
    fun aWrongUnlockPasswordReportsEncryptionFailure() = runTest(dispatcher) {
        val repository = FakeBackupRepository()
        val encryption = testEncryption(FakeBackupEncryptionCrypto())
        val payload = encryption.sealWithPassword(
            BackupJson.encode(repository.exported),
            "right".toCharArray()
        )
        val viewModel = viewModel(
            FakeBackupFileStore(content = payload),
            repository,
            encryption = encryption
        )

        viewModel.`import`("content://src")
        advanceUntilIdle()
        viewModel.unlockImport("wrong")
        advanceUntilIdle()

        assertFalse(viewModel.state.value.unlocking)
        assertNull(viewModel.state.value.preview)
        assertEquals(
            BackupStatus.Failed(BackupFailure.ENCRYPTION_FAILED),
            viewModel.state.value.status
        )
    }

    @Test
    fun cancelUnlockDiscardsTheHeldCiphertext() = runTest(dispatcher) {
        val repository = FakeBackupRepository()
        val encryption = testEncryption(FakeBackupEncryptionCrypto())
        val payload = encryption.sealWithPassword(
            BackupJson.encode(repository.exported),
            "pw".toCharArray()
        )
        val viewModel = viewModel(
            FakeBackupFileStore(content = payload),
            repository,
            encryption = encryption
        )

        viewModel.`import`("content://src")
        advanceUntilIdle()
        viewModel.cancelUnlock()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.unlocking)
        assertNull(viewModel.state.value.preview)

        viewModel.unlockImport("pw")
        advanceUntilIdle()

        assertNull(viewModel.state.value.preview)
        assertNull(viewModel.state.value.status)
    }

    @Test
    fun importProducesMergeSummaryForANewFile() = runTest(dispatcher) {
        val repository = FakeBackupRepository(exported = backupFileWithOneSession())
        val store = FakeBackupFileStore(content = BackupJson.encode(repository.exported))
        val viewModel = viewModel(store, repository)

        viewModel.`import`("content://src")
        advanceUntilIdle()

        val merge = assertNotNull(viewModel.state.value.mergePreview)
        assertEquals(1, merge.sessions)
        assertEquals(1, merge.sets)
        assertEquals(3, merge.insertCount)
        assertFalse(merge.isEmpty)
        assertNotNull(viewModel.state.value.preview)
    }

    @Test
    fun mergePreviewCountsCustomEquipmentAndKeptLocalEquipment() = runTest(dispatcher) {
        val base = backupFileWithOneSession()
        val file = base.copy(
            equipment = listOf(
                BackupEquipmentRecord("CUSTOM-NEW", "Custom Rack", false, null),
                BackupEquipmentRecord("CUSTOM-LOCAL", "Local Rack", false, null)
            ),
            customExercises = base.customExercises + BackupExerciseRecord(
                id = "custom-2",
                name = "Rack curl",
                requiredEquipment = "CUSTOM-NEW",
                movementPattern = "BICEPS_ISOLATION",
                isUnilateral = false,
                loadCapability = "EXTERNAL",
                involvements = null
            )
        )
        val repository = FakeBackupRepository(
            exported = file,
            mergeKeys = emptyMergeKeys().copy(equipmentIds = setOf("CUSTOM-LOCAL"))
        )
        val store = FakeBackupFileStore(content = BackupJson.encode(file))
        val viewModel = viewModel(store, repository)

        viewModel.`import`("content://src")
        advanceUntilIdle()

        val merge = assertNotNull(viewModel.state.value.mergePreview)
        assertEquals(1, merge.customEquipment)
        assertEquals(1, merge.keptLocalEquipment)
        assertEquals(5, merge.insertCount)
        assertFalse(merge.isEmpty)
    }

    @Test
    fun aSetLinkedToAScheduledWorkoutShowsItsDroppedLinkInTheMergePreview() = runTest(dispatcher) {
        val repository = FakeBackupRepository(exported = backupFileWithOneLinkedSet())
        val store = FakeBackupFileStore(content = BackupJson.encode(repository.exported))
        val viewModel = viewModel(store, repository)

        viewModel.`import`("content://src")
        advanceUntilIdle()

        val merge = assertNotNull(viewModel.state.value.mergePreview)
        assertEquals(1, merge.sets)
        assertEquals(1, merge.droppedOccurrenceLinks)
    }

    @Test
    fun anEmptyBackupMarksTheMergeSelectionEmpty() = runTest(dispatcher) {
        val repository = FakeBackupRepository()
        val store = FakeBackupFileStore(content = BackupJson.encode(repository.exported))
        val viewModel = viewModel(store, repository)

        viewModel.`import`("content://src")
        advanceUntilIdle()

        val merge = assertNotNull(viewModel.state.value.mergePreview)
        assertTrue(merge.isEmpty)
        assertEquals(0, merge.insertCount)
    }

    @Test
    fun confirmMergeStagesAMergeApplyOfTheOriginalPayload() = runTest(dispatcher) {
        val repository = FakeBackupRepository(exported = backupFileWithOneSession())
        val staging = FakeBackupStagingRepository()
        val text = BackupJson.encode(repository.exported)
        val viewModel = viewModel(FakeBackupFileStore(content = text), repository, staging)

        viewModel.`import`("content://src")
        advanceUntilIdle()
        viewModel.confirmMerge()
        advanceUntilIdle()

        val staged = StagedBackupDocumentJson.decodeOrLegacy(staging.staged.single().payload)
        assertEquals(BackupApplyMode.MERGE, staged.mode)
        assertEquals(text, staged.payload)
        assertNull(viewModel.state.value.preview)
        assertNull(viewModel.state.value.mergePreview)
        assertEquals(BackupStatus.MergeStaged, viewModel.state.value.status)
    }

    @Test
    fun confirmMergeWithNothingNewStagesNothing() = runTest(dispatcher) {
        val repository = FakeBackupRepository()
        val staging = FakeBackupStagingRepository()
        val store = FakeBackupFileStore(content = BackupJson.encode(repository.exported))
        val viewModel = viewModel(store, repository, staging)

        viewModel.`import`("content://src")
        advanceUntilIdle()
        viewModel.confirmMerge()
        advanceUntilIdle()

        assertTrue(staging.staged.isEmpty())
        assertNull(viewModel.state.value.status)
    }

    @Test
    fun aMergePreviewFailureReportsTheTypedFailureWithoutPreview() = runTest(dispatcher) {
        val repository = FakeBackupRepository(
            mergeKeysFailure = BackupException(BackupFailure.INVALID_REFERENCE, "broken")
        )
        val store = FakeBackupFileStore(content = BackupJson.encode(repository.exported))
        val viewModel = viewModel(store, repository)

        viewModel.`import`("content://src")
        advanceUntilIdle()

        assertNull(viewModel.state.value.preview)
        assertNull(viewModel.state.value.mergePreview)
        assertEquals(
            BackupStatus.Failed(BackupFailure.INVALID_REFERENCE),
            viewModel.state.value.status
        )
    }

    @Test
    fun anEncryptedUnlockAlsoProducesTheMergeSummary() = runTest(dispatcher) {
        val repository = FakeBackupRepository(exported = backupFileWithOneSession())
        val encryption = testEncryption(FakeBackupEncryptionCrypto())
        val payload = encryption.sealWithPassword(
            BackupJson.encode(repository.exported),
            "pw".toCharArray()
        )
        val viewModel = viewModel(
            FakeBackupFileStore(content = payload),
            repository,
            encryption = encryption
        )

        viewModel.`import`("content://src")
        advanceUntilIdle()
        viewModel.unlockImport("pw")
        advanceUntilIdle()

        val merge = assertNotNull(viewModel.state.value.mergePreview)
        assertEquals(1, merge.sessions)
        assertEquals(1, merge.sets)
    }

    private fun viewModel(
        store: BackupFileStore,
        repository: BackupRepository,
        staging: BackupStagingRepository = FakeBackupStagingRepository(),
        logs: WorkoutLogRepository = FakeWorkoutLogRepository(),
        cardioRepository: CardioRepository = FakeCardioRepository(),
        encryption: BackupEncryption = testEncryption(FakeBackupEncryptionCrypto())
    ): BackupViewModel {
        val preview = PreviewBackupUseCase(BackupValidator(testBackupCatalog()), dispatcher)
        return BackupViewModel(
            exportBackup = ExportBackupUseCase(repository, dispatcher),
            previewBackup = preview,
            previewMerge = PreviewMergeUseCase(preview, repository, dispatcher),
            restoreBackup = RestoreBackupUseCase(preview, staging),
            fileStore = store,
            appVersionProvider = object : AppVersionProvider {
                override val versionName: String = "t"
            },
            timeProvider = TimeProvider { 1L },
            exportWorkoutHistoryCsv = ExportWorkoutHistoryCsvUseCase(
                logs,
                FakeWorkoutSessionRepository(),
                FakeExerciseCatalog()
            ),
            cardioRepository = cardioRepository,
            encryption = encryption
        )
    }

    private fun testEncryption(crypto: BackupCrypto): BackupEncryption = BackupEncryption(
        crypto = crypto,
        keyStore = NoStoredKeyStore(),
        verifySnapshot = VerifyBackupSnapshotUseCase(BackupValidator(testBackupCatalog())),
        dispatcher = dispatcher
    )

    @Test
    fun historyExportWritesTheUseCaseTextUnchanged() = runTest(dispatcher) {
        val store = FakeBackupFileStore()
        val viewModel = viewModel(store, FakeBackupRepository())

        viewModel.exportCsv("content://csv")
        advanceUntilIdle()

        assertEquals(listOf("content://csv"), store.writtenHandles)
        assertEquals(WorkoutHistoryCsvWriter.write(emptyList()), store.written.single())
        assertEquals(BackupStatus.HistoryCsvExported, viewModel.state.value.status)
        assertNotEquals(BackupStatus.Exported, viewModel.state.value.status)
    }

    @Test
    fun historyExportWriteFailureSurfacesThroughTheFailurePath() = runTest(dispatcher) {
        val store = FakeBackupFileStore(writeFailure = IllegalStateException("no space"))
        val viewModel = viewModel(store, FakeBackupRepository())

        viewModel.exportCsv("content://csv")
        advanceUntilIdle()

        assertEquals(BackupStatus.Failed(BackupFailure.IO), viewModel.state.value.status)
        assertTrue(store.written.isEmpty())
    }

    @Test
    fun historyExportFailureBeforeTheWriteLeavesTheDocumentUntouched() = runTest(dispatcher) {
        val store = FakeBackupFileStore()
        val viewModel = viewModel(
            store = store,
            repository = FakeBackupRepository(),
            logs = FakeWorkoutLogRepository(failure = IllegalStateException("unreadable"))
        )

        viewModel.exportCsv("content://csv")
        advanceUntilIdle()

        assertEquals(BackupStatus.Failed(BackupFailure.IO), viewModel.state.value.status)
        assertTrue(store.written.isEmpty())
    }

    @Test
    fun cardioExportWritesCardioCsvToTheChosenDocumentWithDistinctSuccess() = runTest(dispatcher) {
        val store = FakeBackupFileStore()
        val activity = CardioActivity(
            identity = "run-1",
            type = CardioActivityType.RUNNING,
            startedAtMillis = 1_000L,
            durationSeconds = 600,
            distanceMeters = 2_000,
            note = "easy"
        )
        val viewModel = viewModel(
            store = store,
            repository = FakeBackupRepository(),
            cardioRepository = FakeCardioRepository(activities = listOf(activity))
        )

        viewModel.exportCardioCsv("content://cardio")
        advanceUntilIdle()

        assertEquals(listOf("content://cardio"), store.writtenHandles)
        assertEquals(
            "activityType,startedAtMillis,durationSeconds,distanceMeters,note\n" +
                "RUNNING,1000,600,2000,easy\n",
            store.written.single()
        )
        assertEquals(BackupStatus.CardioCsvExported, viewModel.state.value.status)
        assertNotEquals(BackupStatus.HistoryCsvExported, viewModel.state.value.status)
    }

    @Test
    fun cardioReadFailureLeavesTheChosenDocumentUntouched() = runTest(dispatcher) {
        val store = FakeBackupFileStore()
        val viewModel = viewModel(
            store = store,
            repository = FakeBackupRepository(),
            cardioRepository = FakeCardioRepository(failure = IllegalStateException("unreadable"))
        )

        viewModel.exportCardioCsv("content://cardio")
        advanceUntilIdle()

        assertEquals(BackupStatus.Failed(BackupFailure.IO), viewModel.state.value.status)
        assertTrue(store.written.isEmpty())
        assertTrue(store.writtenHandles.isEmpty())
    }

    @Test
    fun cardioExportIgnoresAConcurrentExportWhileTheReadIsInFlight() = runTest(dispatcher) {
        val store = FakeBackupFileStore()
        val gate = CompletableDeferred<Unit>()
        val cardioRepository = FakeCardioRepository(readGate = gate)
        val viewModel = viewModel(
            store = store,
            repository = FakeBackupRepository(),
            cardioRepository = cardioRepository
        )

        viewModel.exportCardioCsv("content://first")
        runCurrent()
        viewModel.exportCardioCsv("content://second")
        assertTrue(viewModel.state.value.inProgress)
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, cardioRepository.readCount)
        assertEquals(listOf("content://first"), store.writtenHandles)
        assertEquals(BackupStatus.CardioCsvExported, viewModel.state.value.status)
    }

    @Test
    fun historyExportCancellationIsRethrownNotReportedAsIo() = runTest(dispatcher) {
        val store = FakeBackupFileStore(writeFailure = CancellationException("cancelled"))
        val viewModel = viewModel(store, FakeBackupRepository())

        viewModel.exportCsv("content://csv")
        advanceUntilIdle()

        // Rethrown, so the export never publishes a failure status (and never writes).
        assertNull(viewModel.state.value.status)
        assertTrue(store.written.isEmpty())
    }

    @Test
    fun aSecondHistoryExportWhileInProgressDoesNotWriteAgain() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val store = FakeBackupFileStore(writeGate = gate)
        val viewModel = viewModel(store, FakeBackupRepository())

        viewModel.exportCsv("content://one")
        advanceUntilIdle()
        viewModel.exportCsv("content://two")
        advanceUntilIdle()
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf("content://one"), store.writtenHandles)
        assertEquals(BackupStatus.HistoryCsvExported, viewModel.state.value.status)
    }

    private class FakeWorkoutLogRepository(private val failure: Throwable? = null) :
        WorkoutLogRepository {
        override suspend fun add(set: WorkoutSet) = Unit

        override suspend fun addCluster(set: WorkoutSet, cluster: WorkoutCluster) = Unit

        override suspend fun appendClusterSegments(
            setId: Long,
            segments: List<PerformedClusterSegment>
        ) = Unit

        override suspend fun assignSession(setId: Long, sessionId: String) = Unit

        override suspend fun delete(id: Long) = Unit

        override suspend fun updateSetPerformedAt(setId: Long, performedAtMillis: Long) = Unit

        override suspend fun all(): List<WorkoutSet> {
            failure?.let { throw it }
            return emptyList()
        }

        override suspend fun lastSetBySession(sessionId: String): WorkoutSet? = null

        override suspend fun setsForOccurrence(occurrenceId: Long): List<WorkoutSet> = emptyList()

        override fun setsFlow(): Flow<List<WorkoutSet>> = emptyFlow()

        override suspend fun loggedSets(): List<LoggedSet> = emptyList()

        override fun loggedSetsFlow(): Flow<List<LoggedSet>> = emptyFlow()

        override suspend fun clear() = Unit
    }

    private class FakeWorkoutSessionRepository : WorkoutSessionRepository {
        override suspend fun create(session: WorkoutSession) = Unit

        override suspend fun end(id: String, endedAtMillis: Long) = Unit

        override suspend fun open(): WorkoutSession? = null

        override fun openFlow(): Flow<WorkoutSession?> = emptyFlow()

        override suspend fun all(): List<WorkoutSession> = emptyList()
    }

    private class FakeExerciseCatalog : ExerciseCatalog {
        override suspend fun all(): List<Exercise> = emptyList()
    }
}

private class FakeBackupRepository(
    var exported: BackupFile = emptyBackupFile(),
    var mergeKeys: BackupMergeKeys = emptyMergeKeys(),
    private val mergeKeysFailure: Throwable? = null
) : BackupRepository {
    var restored: BackupFile? = null

    override suspend fun export(appVersion: String, exportedAtMillis: Long): BackupFile = exported

    override suspend fun restore(file: BackupFile) {
        restored = file
    }

    override suspend fun mergeKeys(): BackupMergeKeys {
        mergeKeysFailure?.let { throw it }
        return mergeKeys
    }

    override suspend fun merge(selection: BackupMergeSelection) = Unit
}

private fun emptyMergeKeys(): BackupMergeKeys = BackupMergeKeys(
    sessionIds = emptySet(),
    bodyWeightDays = emptySet(),
    personalRecordExerciseIds = emptySet(),
    customExerciseIds = emptySet(),
    equipmentIds = emptySet(),
    exerciseOverrideIds = emptySet(),
    exerciseNoteIds = emptySet(),
    exercisePreferenceIds = emptySet(),
    exerciseExclusionIds = emptySet()
)

private class FakeBackupStagingRepository : BackupStagingRepository {
    val staged = mutableListOf<PendingBackup>()
    var pendingError: BackupApplyError? = null

    override suspend fun stage(payload: String, appVersion: String, stagedAtMillis: Long) {
        staged += PendingBackup(payload, appVersion, stagedAtMillis)
    }

    override suspend fun staged(): PendingBackup? = staged.lastOrNull()

    override suspend fun clearStaged() {
        staged.clear()
    }

    override suspend fun recordApplyError(
        failure: BackupFailure,
        message: String?,
        occurredAtMillis: Long
    ) {
        pendingError = BackupApplyError(failure, message, occurredAtMillis)
    }

    override suspend fun applyError(): BackupApplyError? = pendingError

    override suspend fun clearApplyError() {
        pendingError = null
    }
}

private class FakeBackupFileStore(
    override val isSupported: Boolean = true,
    private var content: String = "",
    private val writeGate: CompletableDeferred<Unit>? = null,
    private val writeFailure: Throwable? = null
) : BackupFileStore {
    val written = mutableListOf<String>()
    val writtenHandles = mutableListOf<String>()

    override suspend fun read(handle: String): String = content

    override suspend fun write(handle: String, text: String) {
        writeGate?.await()
        writeFailure?.let { throw it }
        written += text
        writtenHandles += handle
    }
}

private class FakeCardioRepository(
    private val activities: List<CardioActivity> = emptyList(),
    private val failure: Throwable? = null,
    private val readGate: CompletableDeferred<Unit>? = null
) : CardioRepository {
    var readCount = 0
        private set

    override fun activitiesFlow(): Flow<List<CardioActivity>> = emptyFlow()

    override suspend fun all(): List<CardioActivity> {
        readCount++
        readGate?.await()
        failure?.let { throw it }
        return activities
    }

    override suspend fun add(activity: CardioActivity): Long = error("Not used by backup tests")

    override suspend fun update(activity: CardioActivity) = error("Not used by backup tests")

    override suspend fun delete(id: Long) = error("Not used by backup tests")

    override suspend fun byIdentity(identity: String): CardioActivity? =
        error("Not used by backup tests")
}

private fun emptyBackupFile(): BackupFile = BackupFile(
    format = BACKUP_FORMAT,
    formatVersion = 13,
    appVersion = "t",
    exportedAtMillis = 1L,
    catalog = BackupCatalogManifest(emptyList(), seedProfiles = emptyList()),
    settings = null,
    customExercises = emptyList(),
    exerciseOverrides = emptyList(),
    equipment = emptyList(),
    selectedEquipment = emptyList(),
    workoutSets = emptyList(),
    workoutSessions = emptyList(),
    plans = emptyList(),
    planDays = emptyList(),
    planEntries = emptyList(),
    volumeExplanations = emptyList(),
    volumeExplanationStates = emptyList(),
    routines = emptyList(),
    routineWorkouts = emptyList(),
    routineEntries = emptyList(),
    activations = emptyList(),
    activationWorkouts = emptyList(),
    activationEntries = emptyList(),
    occurrences = emptyList(),
    occurrenceEntries = emptyList(),
    scheduleState = null,
    personalRecords = emptyList(),
    preferences = emptyList(),
    exclusions = emptyList(),
    restPreferences = listOf(BackupRestPreferenceRecord(null, 120L))
)

/** One custom exercise, one finished session and one set, so a merge selection is non-empty. */
private fun backupFileWithOneSession(): BackupFile = emptyBackupFile().copy(
    customExercises = listOf(
        BackupExerciseRecord(
            id = "custom-1",
            name = "Test curl",
            requiredEquipment = "",
            movementPattern = "BICEPS_ISOLATION",
            isUnilateral = false,
            loadCapability = "EXTERNAL",
            involvements = null
        )
    ),
    workoutSessions = listOf(
        BackupWorkoutSessionRecord(
            id = "session-1",
            startedAtMillis = 1_000L,
            endedAtMillis = 2_000L,
            localEpochDay = 1L,
            occurrenceId = null
        )
    ),
    workoutSets = listOf(
        BackupWorkoutSetRecord(
            id = 1L,
            exerciseId = "custom-1",
            reps = 10,
            weightKg = 20.0,
            performedAtMillis = 1_500L,
            isWarmup = false,
            involvements = null,
            weekNumber = null,
            cycleNumber = null,
            dayIndex = null,
            rir = null,
            sessionId = "session-1",
            occurrenceId = null,
            occurrenceEntryId = null,
            loadKind = "EXTERNAL"
        )
    )
)

/**
 * As [backupFileWithOneSession], but its set also links to a scheduled workout. Occurrences are
 * excluded from a merge, so the preview counts the set as added without that link.
 */
private fun backupFileWithOneLinkedSet(): BackupFile = backupFileWithOneSession().copy(
    activations = listOf(
        BackupActivationRecord(
            id = 1L,
            templateId = null,
            templateRevision = null,
            sourcePlanId = null,
            name = "Block",
            createdAtMillis = 1L,
            startEpochDay = 1L,
            mode = "SEQUENCE",
            weekdayMask = 0L,
            status = "ACTIVE",
            weekNumber = 1,
            cycleNumber = 1,
            endedAtMillis = null,
            revision = 1
        )
    ),
    activationWorkouts = listOf(
        BackupActivationWorkoutRecord(
            id = 1L,
            activationId = 1L,
            sourceWorkoutId = null,
            position = 0,
            name = "Day",
            focus = "FULL_BODY"
        )
    ),
    occurrences = listOf(
        BackupOccurrenceRecord(
            id = 1L,
            activationId = 1L,
            activationWorkoutId = 1L,
            queuePosition = 0,
            scheduledEpochDay = null,
            notBeforeEpochDay = null,
            startedAtMillis = null,
            resolvedAtMillis = null,
            status = "PENDING",
            revision = 1
        )
    ),
    occurrenceEntries = listOf(
        BackupOccurrenceEntryRecord(
            id = 1L,
            occurrenceId = 1L,
            sourceActivationEntryId = null,
            position = 0,
            exerciseId = "custom-1",
            exerciseName = "Test curl",
            movementPattern = "BICEPS_ISOLATION",
            requiredEquipment = "",
            involvements = null,
            isUnilateral = false,
            sets = 1,
            reps = 10,
            weightKg = 20.0,
            loadCapability = "EXTERNAL",
            loadKind = "EXTERNAL",
            remainingDisposition = null,
            terminalRemainingSets = null
        )
    ),
    workoutSets = backupFileWithOneSession().workoutSets.map { it.copy(occurrenceId = 1L) }
)

/**
 * Deterministic, key-dependent test cipher: the same password round-trips, while a different
 * password derives a different key whose tag does not authenticate, mirroring the real primitive's
 * wrong-password failure without any cryptographic strength.
 */
private class FakeBackupEncryptionCrypto : BackupCrypto {
    override val isSupported: Boolean = true

    override fun randomBytes(size: Int): ByteArray = ByteArray(size) { index -> index.toByte() }

    override fun deriveKey(
        password: CharArray,
        salt: ByteArray,
        iterations: Int,
        keyBytes: Int
    ): ByteArray = ByteArray(keyBytes) { index ->
        val pass = password[index % password.size].code
        (pass xor salt[index % salt.size].toInt() xor index).toByte()
    }

    override fun encrypt(key: ByteArray, nonce: ByteArray, plaintext: ByteArray): ByteArray =
        ByteArray(plaintext.size + 1) { index ->
            if (index == plaintext.size) {
                tag(key)
            } else {
                val mixed = plaintext[index].toInt() xor key[index % key.size].toInt() xor
                    nonce[index % nonce.size].toInt()
                mixed.toByte()
            }
        }

    override fun decrypt(key: ByteArray, nonce: ByteArray, ciphertext: ByteArray): ByteArray {
        val bodySize = ciphertext.size - 1
        if (bodySize < 0 || ciphertext[bodySize] != tag(key)) {
            throw BackupException(BackupFailure.ENCRYPTION_FAILED, "tag mismatch")
        }
        return ByteArray(bodySize) { index ->
            val mixed = ciphertext[index].toInt() xor key[index % key.size].toInt() xor
                nonce[index % nonce.size].toInt()
            mixed.toByte()
        }
    }

    private fun tag(key: ByteArray): Byte =
        key.fold(7) { acc, byte -> (acc * 31 + byte) % 251 }.toByte()
}

/** Manual export and import derive from the entered password, so no unattended key is stored. */
private class NoStoredKeyStore : BackupEncryptionKeyStore {
    override suspend fun load(): StoredBackupKey? = null

    override suspend fun store(key: StoredBackupKey) = Unit

    override suspend fun clear() = Unit
}

private fun testBackupCatalog(): BackupCatalog = object : BackupCatalog {
    override fun seedExerciseIds(): Set<String> = emptySet()

    override fun builtInEquipmentIds(): Set<String> = emptySet()
}
