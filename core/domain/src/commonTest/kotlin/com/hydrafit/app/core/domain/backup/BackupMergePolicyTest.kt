package com.hydrafit.app.core.domain.backup

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BackupMergePolicyTest {

    @Test
    fun addsNewSessionsWithTheirSetsAndNote() {
        val selection = BackupMergePolicy.select(
            file(
                sessions = listOf(session("s1")),
                sets = listOf(set(sessionId = "s1", id = 1L), set(sessionId = "s1", id = 2L)),
                sessionNotes = listOf(BackupSessionNoteRecord("s1", "note"))
            ),
            noLocalKeys()
        )

        assertEquals(listOf("s1"), selection.sessionsToInsert.map { it.id })
        assertEquals(2, selection.setsToInsert.size)
        assertEquals(listOf("s1", "s1"), selection.setsToInsert.map { it.sessionId })
        assertEquals(listOf("note"), selection.sessionNotesToInsert.map { it.note })
        assertEquals(0, selection.keptLocalSessions)
        assertEquals(0, selection.keptLocalRows)
        assertEquals(0, selection.skippedUnattachedSets)
        assertEquals(4, selection.insertCount)
        assertTrue(!selection.isEmpty)
    }

    @Test
    fun mergeCarriesTheFrozenStationLabelWithoutALocalIdentity() {
        val selection = BackupMergePolicy.select(
            file(
                sessions = listOf(session("s1")),
                sets = listOf(
                    set(sessionId = "s1", id = 1L).copy(
                        stationId = 9L,
                        stationName = "Cable row A",
                        stationLoadBasis = "TOTAL"
                    )
                )
            ),
            noLocalKeys()
        )

        val merged = selection.setsToInsert.single()
        assertEquals("Cable row A", merged.stationName)
        assertEquals("TOTAL", merged.stationLoadBasis)
    }

    @Test
    fun mergeCarriesAForceReadingAndItsDevice() {
        val selection = BackupMergePolicy.select(
            file(
                sessions = listOf(session("s1")),
                sets = listOf(
                    set(sessionId = "s1", id = 1L).copy(
                        reps = null,
                        weightKg = null,
                        loadKind = "BODYWEIGHT",
                        forceNewtons = 250.0,
                        deviceName = "Grip meter",
                        deviceRatingKg = 40.0
                    )
                )
            ),
            noLocalKeys()
        )

        val merged = selection.setsToInsert.single()
        assertEquals(250.0, merged.forceNewtons)
        assertEquals("Grip meter", merged.deviceName)
        assertEquals(40.0, merged.deviceRatingKg)
        assertNull(merged.weightKg)
    }

    @Test
    fun skipsSessionsAlreadyPresentWithTheirSetsAndNotes() {
        val selection = BackupMergePolicy.select(
            file(
                sessions = listOf(session("s1"), session("s2")),
                sets = listOf(set(sessionId = "s1", id = 1L), set(sessionId = "s2", id = 2L)),
                sessionNotes = listOf(BackupSessionNoteRecord("s1", "kept"))
            ),
            noLocalKeys().copy(sessionIds = setOf("s1"))
        )

        assertEquals(listOf("s2"), selection.sessionsToInsert.map { it.id })
        assertEquals(listOf("s2"), selection.setsToInsert.map { it.sessionId })
        assertEquals(0, selection.sessionNotesToInsert.size)
        assertEquals(1, selection.keptLocalSessions)
    }

    @Test
    fun skipsInProgressSessionsWithoutInserting() {
        val selection = BackupMergePolicy.select(
            file(
                sessions = listOf(session("open", endedAtMillis = null)),
                sets = listOf(set(sessionId = "open", id = 1L)),
                sessionNotes = listOf(BackupSessionNoteRecord("open", "n"))
            ),
            noLocalKeys()
        )

        assertEquals(0, selection.sessionsToInsert.size)
        assertEquals(0, selection.setsToInsert.size)
        assertEquals(0, selection.sessionNotesToInsert.size)
        assertEquals(1, selection.skippedOpenSessions)
        assertEquals(0, selection.keptLocalSessions)
        assertTrue(selection.isEmpty)
    }

    @Test
    fun keptLocalCountsOnlySessionsAlreadyPresent() {
        val selection = BackupMergePolicy.select(
            file(sessions = listOf(session("closed"), session("open", endedAtMillis = null))),
            noLocalKeys().copy(sessionIds = setOf("closed"))
        )

        assertEquals(0, selection.sessionsToInsert.size)
        assertEquals(1, selection.skippedOpenSessions)
        assertEquals(1, selection.keptLocalSessions)
    }

    @Test
    fun mergeInsertsAClusterParentWithItsSegments() {
        val parent = set(sessionId = "s1", id = 7L).copy(
            clusterKind = "DROP_SET",
            clusterPlannedSegments = 3,
            clusterPerformedSegments = 3
        )
        val selection = BackupMergePolicy.select(
            file(
                sessions = listOf(session("s1")),
                sets = listOf(parent),
                clusterSegments = listOf(
                    BackupClusterSegmentRecord(7L, 1, 10, 90.0, 1),
                    BackupClusterSegmentRecord(7L, 2, 8, 80.0, null)
                )
            ),
            noLocalKeys()
        )

        val merged = selection.setsToInsert.single()
        assertEquals("DROP_SET", merged.clusterKind)
        assertEquals(3, merged.clusterPlannedSegments)
        assertEquals(3, merged.clusterPerformedSegments)
        assertEquals(7L, merged.sourceSetId)
        assertEquals(listOf(7L, 7L), selection.clusterSegmentsToInsert.map { it.setId })
        assertEquals(listOf(1, 2), selection.clusterSegmentsToInsert.map { it.position })
        assertEquals(4, selection.insertCount)
    }

    @Test
    fun mergeNeverAttachesSegmentsToASkippedSessionsParent() {
        val selection = BackupMergePolicy.select(
            file(
                sessions = listOf(session("s1")),
                sets = listOf(
                    set(sessionId = "s1", id = 7L).copy(
                        clusterKind = "DROP_SET",
                        clusterPlannedSegments = 2,
                        clusterPerformedSegments = 2
                    )
                ),
                clusterSegments = listOf(BackupClusterSegmentRecord(7L, 1, 10, 90.0))
            ),
            noLocalKeys().copy(sessionIds = setOf("s1"))
        )

        assertTrue(selection.isEmpty)
        assertEquals(0, selection.setsToInsert.size)
        assertEquals(0, selection.clusterSegmentsToInsert.size)
    }

    @Test
    fun remergeOfAClusterFileAddsNoSegment() {
        val clusterFile = file(
            sessions = listOf(session("s1")),
            sets = listOf(
                set(sessionId = "s1", id = 7L).copy(
                    clusterKind = "REST_PAUSE",
                    clusterPlannedSegments = 3,
                    clusterPerformedSegments = 3
                )
            ),
            clusterSegments = listOf(
                BackupClusterSegmentRecord(7L, 1, 10, 90.0, 1),
                BackupClusterSegmentRecord(7L, 2, 9, 90.0, null)
            )
        )

        val first = BackupMergePolicy.select(clusterFile, noLocalKeys())
        assertEquals(2, first.clusterSegmentsToInsert.size)

        val localAfterFirst = noLocalKeys().copy(
            sessionIds = first.sessionsToInsert.map { it.id }.toSet()
        )
        val second = BackupMergePolicy.select(clusterFile, localAfterFirst)

        assertTrue(second.isEmpty)
        assertEquals(0, second.setsToInsert.size)
        assertEquals(0, second.clusterSegmentsToInsert.size)
    }

    @Test
    fun mergeCarriesNewCustomEquipmentWithItsDependentExercisesAndKeepsLocalCollisions() {
        val selection = BackupMergePolicy.select(
            file(
                equipment = listOf(
                    BackupEquipmentRecord("BARBELL", "Barbell", true, null),
                    customEquipment("CUSTOM-NEW", "Custom Rack"),
                    customEquipment("CUSTOM-LOCAL", "Local Rack")
                ),
                customExercises = listOf(
                    customExercise("user-rack-squat", requiredEquipment = "CUSTOM-NEW")
                ),
                overrides = listOf(
                    override("back-squat").copy(requiredEquipment = "CUSTOM-NEW")
                )
            ),
            noLocalKeys().copy(equipmentIds = setOf("BARBELL", "CUSTOM-LOCAL"))
        )

        assertEquals(listOf("CUSTOM-NEW"), selection.customEquipmentToInsert.map { it.id })
        assertEquals("Custom Rack", selection.customEquipmentToInsert.single().name)
        assertEquals(1, selection.keptLocalCustomEquipment)
        assertEquals(1, selection.keptLocalRows)
        assertEquals("CUSTOM-NEW", selection.customExercisesToInsert.single().requiredEquipment)
        assertEquals("CUSTOM-NEW", selection.overridesToInsert.single().requiredEquipment)
        assertEquals(3, selection.insertCount)
        assertNull(
            selection.excluded.firstOrNull {
                it.category == BackupMergeExcludedCategory.EQUIPMENT_PROFILES
            }
        )
    }

    @Test
    fun remergeOfCustomEquipmentAddsNothing() {
        val file = file(equipment = listOf(customEquipment("CUSTOM-1", "Custom Rack")))
        val first = BackupMergePolicy.select(file, noLocalKeys())
        assertEquals(listOf("CUSTOM-1"), first.customEquipmentToInsert.map { it.id })
        assertEquals(1, first.insertCount)

        val second = BackupMergePolicy.select(
            file,
            noLocalKeys().copy(equipmentIds = first.customEquipmentToInsert.map { it.id }.toSet())
        )

        assertTrue(second.isEmpty)
        assertTrue(second.customEquipmentToInsert.isEmpty())
        assertEquals(1, second.keptLocalCustomEquipment)
        assertEquals(1, second.keptLocalRows)
        assertEquals(0, second.insertCount)
    }

    @Test
    fun fileCustomCollidingWithALocalSeededIdKeepsTheLocalRow() {
        val selection = BackupMergePolicy.select(
            file(customExercises = listOf(customExercise("back-squat"))),
            noLocalKeys().copy(customExerciseIds = setOf("back-squat"))
        )

        assertEquals(0, selection.customExercisesToInsert.size)
        assertEquals(1, selection.keptLocalRows)
    }

    @Test
    fun countsUnattachedLegacySetsWithoutInserting() {
        val selection = BackupMergePolicy.select(
            file(
                sessions = listOf(session("s1")),
                sets = listOf(
                    set(sessionId = null, id = 1L),
                    set(sessionId = "s1", id = 2L)
                )
            ),
            noLocalKeys()
        )

        assertEquals(1, selection.skippedUnattachedSets)
        assertEquals(1, selection.setsToInsert.size)
        assertEquals("s1", selection.setsToInsert.single().sessionId)
    }

    @Test
    fun keepsLocalRowsForInsertIfAbsentCollections() {
        val selection = BackupMergePolicy.select(
            file(
                bodyWeight = listOf(
                    BackupBodyWeightRecord(5L, 80.0),
                    BackupBodyWeightRecord(6L, 81.0)
                ),
                personalRecords = listOf(pr("exA"), pr("exB")),
                preferences = listOf(BackupPreferenceRecord("exA", "PREFER")),
                exclusions = listOf(BackupExclusionRecord("exA", null)),
                exerciseNotes = listOf(BackupExerciseNoteRecord("exA", "n")),
                overrides = listOf(override("exA")),
                customExercises = listOf(customExercise("cx1"), customExercise("cx2"))
            ),
            noLocalKeys().copy(
                bodyWeightDays = setOf(5L),
                personalRecordExerciseIds = setOf("exA"),
                exercisePreferenceIds = setOf("exA"),
                exerciseExclusionIds = setOf("exA"),
                exerciseNoteIds = setOf("exA"),
                exerciseOverrideIds = setOf("exA"),
                customExerciseIds = setOf("cx1")
            )
        )

        assertEquals(listOf(6L), selection.bodyWeightToInsert.map { it.localEpochDay })
        assertEquals(listOf("exB"), selection.personalRecordsToInsert.map { it.exerciseId })
        assertEquals(0, selection.preferencesToInsert.size)
        assertEquals(0, selection.exclusionsToInsert.size)
        assertEquals(0, selection.exerciseNotesToInsert.size)
        assertEquals(0, selection.overridesToInsert.size)
        assertEquals(listOf("cx2"), selection.customExercisesToInsert.map { it.id })
        assertEquals(6, selection.keptLocalRows)
    }

    @Test
    fun remergeOfTheSameFileIsIdempotent() {
        val rich = file(
            sessions = listOf(session("s1")),
            sets = listOf(set(sessionId = "s1", id = 1L)),
            sessionNotes = listOf(BackupSessionNoteRecord("s1", "note")),
            bodyWeight = listOf(BackupBodyWeightRecord(5L, 80.0)),
            personalRecords = listOf(pr("exA")),
            preferences = listOf(BackupPreferenceRecord("exB", "NEUTRAL")),
            exclusions = listOf(BackupExclusionRecord("exC", null)),
            exerciseNotes = listOf(BackupExerciseNoteRecord("exD", "n")),
            overrides = listOf(override("exE")),
            customExercises = listOf(customExercise("cx1"))
        )

        val first = BackupMergePolicy.select(rich, noLocalKeys())
        assertTrue(first.insertCount > 0)

        val localAfterFirst = noLocalKeys().copy(
            sessionIds = first.sessionsToInsert.map { it.id }.toSet(),
            bodyWeightDays = first.bodyWeightToInsert.map { it.localEpochDay }.toSet(),
            personalRecordExerciseIds = first.personalRecordsToInsert.map { it.exerciseId }.toSet(),
            customExerciseIds = first.customExercisesToInsert.map { it.id }.toSet(),
            exerciseOverrideIds = first.overridesToInsert.map { it.exerciseId }.toSet(),
            exerciseNoteIds = first.exerciseNotesToInsert.map { it.exerciseId }.toSet(),
            exercisePreferenceIds = first.preferencesToInsert.map { it.exerciseId }.toSet(),
            exerciseExclusionIds = first.exclusionsToInsert.map { it.exerciseId }.toSet()
        )

        val second = BackupMergePolicy.select(rich, localAfterFirst)

        assertTrue(second.isEmpty)
        assertEquals(0, second.insertCount)
        assertEquals(1, second.keptLocalSessions)
        assertEquals(6, second.keptLocalRows)
        assertEquals(0, second.setsWithDroppedOccurrenceLinks)
    }

    @Test
    fun countsDroppedOccurrenceLinksOnlyForInsertedSets() {
        val selection = BackupMergePolicy.select(
            file(
                sessions = listOf(session("s1"), session("s2")),
                sets = listOf(
                    set(sessionId = "s1", id = 1L, occurrenceId = 9L),
                    set(sessionId = "s2", id = 2L, occurrenceEntryId = 9L)
                )
            ),
            noLocalKeys().copy(sessionIds = setOf("s1"))
        )

        assertEquals(listOf("s2"), selection.setsToInsert.map { it.sessionId })
        assertEquals(1, selection.setsWithDroppedOccurrenceLinks)
    }

    @Test
    fun reportsExcludedCollectionsWithPositiveCounts() {
        val selection = BackupMergePolicy.select(
            file(
                plans = listOf(BackupPlanRecord(1L, "DETERMINISTIC", 5L, 1, 1)),
                routines = listOf(BackupRoutineRecord(1L, "r", 1, 1L, 1L, null, null)),
                activations = listOf(activation()),
                occurrences = listOf(
                    BackupOccurrenceRecord(1L, 1L, 1L, 0, null, null, null, null, "QUEUED", 1)
                ),
                settings = BackupSettingsRecord("DETERMINISTIC", 3, "HYPERTROPHY", false, "KG"),
                scheduleState = BackupScheduleStateRecord(null, null, false),
                importProvenance = listOf(
                    BackupImportProvenanceRecord("FITNOTES", "k", "{}", "s9")
                )
            ),
            noLocalKeys()
        )

        val excluded = selection.excluded.associate { it.category to it.count }
        assertEquals(1, excluded[BackupMergeExcludedCategory.ACCEPTED_PLANS])
        assertEquals(1, excluded[BackupMergeExcludedCategory.ROUTINES])
        assertEquals(1, excluded[BackupMergeExcludedCategory.ACTIVATIONS])
        assertEquals(1, excluded[BackupMergeExcludedCategory.OCCURRENCES])
        assertEquals(2, excluded[BackupMergeExcludedCategory.SETTINGS])
        assertEquals(1, excluded[BackupMergeExcludedCategory.IMPORT_LEDGER])
        assertNull(excluded[BackupMergeExcludedCategory.EQUIPMENT_PROFILES])
    }
}

private fun noLocalKeys() = BackupMergeKeys(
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

private fun file(
    sessions: List<BackupWorkoutSessionRecord> = emptyList(),
    sets: List<BackupWorkoutSetRecord> = emptyList(),
    clusterSegments: List<BackupClusterSegmentRecord> = emptyList(),
    sessionNotes: List<BackupSessionNoteRecord> = emptyList(),
    bodyWeight: List<BackupBodyWeightRecord> = emptyList(),
    personalRecords: List<BackupPersonalRecordRecord> = emptyList(),
    preferences: List<BackupPreferenceRecord> = emptyList(),
    exclusions: List<BackupExclusionRecord> = emptyList(),
    exerciseNotes: List<BackupExerciseNoteRecord> = emptyList(),
    overrides: List<BackupExerciseOverrideRecord> = emptyList(),
    customExercises: List<BackupExerciseRecord> = emptyList(),
    equipment: List<BackupEquipmentRecord> = emptyList(),
    plans: List<BackupPlanRecord> = emptyList(),
    routines: List<BackupRoutineRecord> = emptyList(),
    activations: List<BackupActivationRecord> = emptyList(),
    occurrences: List<BackupOccurrenceRecord> = emptyList(),
    settings: BackupSettingsRecord? = null,
    scheduleState: BackupScheduleStateRecord? = null,
    importProvenance: List<BackupImportProvenanceRecord> = emptyList()
): BackupFile = emptyBackupFile().copy(
    equipmentProfiles = emptyList(),
    activeEquipmentProfileId = null,
    workoutSessions = sessions,
    workoutSets = sets,
    workoutClusterSegments = clusterSegments,
    sessionNotes = sessionNotes,
    bodyWeightMeasurements = bodyWeight,
    personalRecords = personalRecords,
    preferences = preferences,
    exclusions = exclusions,
    exerciseNotes = exerciseNotes,
    exerciseOverrides = overrides,
    customExercises = customExercises,
    equipment = equipment,
    plans = plans,
    routines = routines,
    activations = activations,
    occurrences = occurrences,
    settings = settings,
    scheduleState = scheduleState,
    importProvenance = importProvenance
)

private fun session(id: String, endedAtMillis: Long? = 2L) = BackupWorkoutSessionRecord(
    id = id,
    startedAtMillis = 1L,
    endedAtMillis = endedAtMillis,
    localEpochDay = 1L,
    occurrenceId = null
)

private fun set(
    sessionId: String?,
    id: Long,
    occurrenceId: Long? = null,
    occurrenceEntryId: Long? = null
) = BackupWorkoutSetRecord(
    id = id,
    exerciseId = "ex1",
    reps = 8,
    weightKg = 50.0,
    performedAtMillis = 10L + id,
    isWarmup = false,
    involvements = null,
    weekNumber = null,
    cycleNumber = null,
    dayIndex = null,
    rir = null,
    sessionId = sessionId,
    occurrenceId = occurrenceId,
    occurrenceEntryId = occurrenceEntryId,
    loadKind = "EXTERNAL"
)

private fun pr(exerciseId: String) = BackupPersonalRecordRecord(
    exerciseId = exerciseId,
    weightKg = 100.0,
    reps = 5,
    updatedAt = 1L,
    loadKind = "EXTERNAL"
)

private fun override(exerciseId: String) = BackupExerciseOverrideRecord(
    exerciseId = exerciseId,
    name = null,
    requiredEquipment = null,
    movementPattern = null,
    isUnilateral = null,
    loadCapability = null,
    involvements = null
)

private fun customExercise(id: String, requiredEquipment: String = "BARBELL") =
    BackupExerciseRecord(
        id = id,
        name = "Custom",
        requiredEquipment = requiredEquipment,
        movementPattern = "SQUAT",
        isUnilateral = false,
        loadCapability = "EXTERNAL",
        involvements = null
    )

private fun customEquipment(id: String, name: String) = BackupEquipmentRecord(
    id = id,
    name = name,
    isBuiltIn = false,
    maxWeightKg = null
)

private fun activation() = BackupActivationRecord(
    id = 1L,
    templateId = null,
    templateRevision = null,
    sourcePlanId = null,
    name = "a",
    createdAtMillis = 1L,
    startEpochDay = 1L,
    mode = "WEEKLY",
    weekdayMask = 0L,
    status = "ACTIVE",
    weekNumber = null,
    cycleNumber = null,
    endedAtMillis = null,
    revision = 1
)
