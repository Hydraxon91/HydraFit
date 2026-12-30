package com.hydrafit.app.core.database

import com.hydrafit.app.core.domain.backup.BACKUP_FORMAT
import com.hydrafit.app.core.domain.backup.BACKUP_FORMAT_VERSION
import com.hydrafit.app.core.domain.backup.BackupActivationEntryRecord
import com.hydrafit.app.core.domain.backup.BackupActivationRecord
import com.hydrafit.app.core.domain.backup.BackupActivationWorkoutRecord
import com.hydrafit.app.core.domain.backup.BackupBodyWeightRecord
import com.hydrafit.app.core.domain.backup.BackupCardioActivityRecord
import com.hydrafit.app.core.domain.backup.BackupCatalog
import com.hydrafit.app.core.domain.backup.BackupCatalogManifest
import com.hydrafit.app.core.domain.backup.BackupClusterSegmentRecord
import com.hydrafit.app.core.domain.backup.BackupEntryTargetExplanationRecord
import com.hydrafit.app.core.domain.backup.BackupEquipmentCeilingRecord
import com.hydrafit.app.core.domain.backup.BackupEquipmentProfileRecord
import com.hydrafit.app.core.domain.backup.BackupEquipmentRecord
import com.hydrafit.app.core.domain.backup.BackupEquipmentStationRecord
import com.hydrafit.app.core.domain.backup.BackupExclusionRecord
import com.hydrafit.app.core.domain.backup.BackupExerciseNoteRecord
import com.hydrafit.app.core.domain.backup.BackupExerciseOverrideRecord
import com.hydrafit.app.core.domain.backup.BackupExerciseRecord
import com.hydrafit.app.core.domain.backup.BackupFile
import com.hydrafit.app.core.domain.backup.BackupImportBucketRecord
import com.hydrafit.app.core.domain.backup.BackupImportProvenanceRecord
import com.hydrafit.app.core.domain.backup.BackupMergeKeys
import com.hydrafit.app.core.domain.backup.BackupMergeSelection
import com.hydrafit.app.core.domain.backup.BackupOccurrenceEntryRecord
import com.hydrafit.app.core.domain.backup.BackupOccurrenceRecord
import com.hydrafit.app.core.domain.backup.BackupPersonalRecordRecord
import com.hydrafit.app.core.domain.backup.BackupPlanDayRecord
import com.hydrafit.app.core.domain.backup.BackupPlanEntryRecord
import com.hydrafit.app.core.domain.backup.BackupPlanRecord
import com.hydrafit.app.core.domain.backup.BackupPlanTargetExplanationRecord
import com.hydrafit.app.core.domain.backup.BackupPlanTargetExplanationStateRecord
import com.hydrafit.app.core.domain.backup.BackupPreferenceRecord
import com.hydrafit.app.core.domain.backup.BackupRepository
import com.hydrafit.app.core.domain.backup.BackupRestPreferenceRecord
import com.hydrafit.app.core.domain.backup.BackupRoutineEntryRecord
import com.hydrafit.app.core.domain.backup.BackupRoutineRecord
import com.hydrafit.app.core.domain.backup.BackupRoutineWorkoutRecord
import com.hydrafit.app.core.domain.backup.BackupScheduleStateRecord
import com.hydrafit.app.core.domain.backup.BackupSeedProfile
import com.hydrafit.app.core.domain.backup.BackupSessionNoteRecord
import com.hydrafit.app.core.domain.backup.BackupSettingsRecord
import com.hydrafit.app.core.domain.backup.BackupSetupRecord
import com.hydrafit.app.core.domain.backup.BackupTrainingGuidanceRecord
import com.hydrafit.app.core.domain.backup.BackupVolumeExplanationRecord
import com.hydrafit.app.core.domain.backup.BackupVolumeExplanationStateRecord
import com.hydrafit.app.core.domain.backup.BackupWarmupPreparationOverrideRecord
import com.hydrafit.app.core.domain.backup.BackupWorkoutReminderRecord
import com.hydrafit.app.core.domain.backup.BackupWorkoutSessionRecord
import com.hydrafit.app.core.domain.backup.BackupWorkoutSetRecord
import com.hydrafit.app.core.domain.equipment.LoadingInventory
import com.hydrafit.app.core.domain.equipment.LoadingInventoryJson
import com.hydrafit.app.core.domain.schedule.WorkoutReminderDeliveryGate
import com.hydrafit.app.core.domain.settings.DEFAULT_QUIET_END_MINUTE_OF_DAY
import com.hydrafit.app.core.domain.settings.DEFAULT_QUIET_START_MINUTE_OF_DAY
import com.hydrafit.app.core.domain.workout.unicodeCaseFold

/**
 * Reads the logical backup snapshot from SQLDelight. Every section is read inside one transaction so
 * concurrent writes cannot produce a torn export; the payload is returned as a value, and the caller
 * serializes and writes the file after the transaction has been released.
 */
class SqlDelightBackupRepository(
    private val database: HydraFitDatabase,
    private val catalog: BackupCatalog,
    private val gate: WorkoutReminderDeliveryGate = WorkoutReminderDeliveryGate()
) : BackupRepository {

    override suspend fun export(appVersion: String, exportedAtMillis: Long): BackupFile =
        database.transactionWithResult {
            val profiles = database.readEquipmentProfileState()
            // A deleted profile removes its station rows but not the performed sets that referenced
            // them. Export those frozen labels as merge-only id zero so every exported positive id
            // still references a station in the same file and the file remains restorable.
            val exportedStationIds = profiles.profiles
                .flatMap { it.stations }
                .mapTo(mutableSetOf()) { it.id }
            val exportedSets = database.workoutLogQueries.selectAllSets().executeAsList()
            BackupFile(
                format = BACKUP_FORMAT,
                formatVersion = BACKUP_FORMAT_VERSION,
                appVersion = appVersion,
                exportedAtMillis = exportedAtMillis,
                catalog = BackupCatalogManifest(
                    seedExerciseIds = catalog.seedExerciseIds().sorted(),
                    seedProfiles = catalog.seedProfiles()
                        .map { BackupSeedProfile(it.key, it.value) }
                        .sortedBy { it.id }
                ),
                settings = readSettings(),
                customExercises = database.exerciseQueries.selectAll().executeAsList()
                    .filter { it.isCustom == 1L }
                    .map {
                        BackupExerciseRecord(
                            id = it.id,
                            name = it.name,
                            requiredEquipment = it.requiredEquipment,
                            movementPattern = it.movementPattern,
                            isUnilateral = it.isUnilateral != 0L,
                            loadCapability = it.loadCapability,
                            involvements = it.involvements
                        )
                    },
                exerciseOverrides = database.exerciseOverrideQueries.selectAll().executeAsList()
                    .map {
                        BackupExerciseOverrideRecord(
                            exerciseId = it.exerciseId,
                            name = it.name,
                            requiredEquipment = it.requiredEquipment,
                            movementPattern = it.movementPattern,
                            isUnilateral = it.isUnilateral?.let { v -> v != 0L },
                            loadCapability = it.loadCapability,
                            involvements = it.involvements
                        )
                    },
                equipment = database.equipmentQueries.selectAll().executeAsList().map {
                    BackupEquipmentRecord(
                        id = it.id,
                        name = it.name,
                        isBuiltIn = it.isBuiltIn != 0L,
                        maxWeightKg = profiles.active.maxWeightsKg[
                            com.hydrafit.app.core.domain.equipment.EquipmentTag(it.id)
                        ]
                    )
                },
                selectedEquipment = profiles.active.selected.map { it.id }.sorted(),
                workoutSets = exportedSets.map {
                    BackupWorkoutSetRecord(
                        id = it.id,
                        exerciseId = it.exerciseId,
                        reps = it.reps?.toInt(),
                        weightKg = it.weightKg,
                        performedAtMillis = it.performedAt,
                        isWarmup = it.isWarmup != 0L,
                        involvements = it.involvements,
                        weekNumber = it.weekNumber?.toInt(),
                        cycleNumber = it.cycleNumber?.toInt(),
                        dayIndex = it.dayIndex?.toInt(),
                        rir = it.rir?.toInt(),
                        sessionId = it.sessionId,
                        occurrenceId = it.occurrenceId,
                        occurrenceEntryId = it.occurrenceEntryId,
                        loadKind = it.loadKind,
                        timingProvenance = it.timingProvenance,
                        startedAtElapsedMillis = it.startedAtElapsedMillis,
                        completedAtElapsedMillis = it.completedAtElapsedMillis,
                        durationSeconds = it.durationSeconds?.toInt(),
                        prescriptionSnapshot = it.prescriptionSnapshot,
                        stationId = it.stationId?.let { id ->
                            if (id in exportedStationIds) id else 0L
                        },
                        stationName = it.stationName,
                        stationLoadBasis = it.stationLoadBasis,
                        distanceMeters = it.distanceMeters?.toInt(),
                        forceNewtons = it.forceNewtons,
                        deviceName = it.deviceName,
                        deviceRatingKg = it.deviceRatingKg,
                        clusterKind = it.clusterKind,
                        clusterPlannedSegments = it.clusterPlannedSegments?.toInt(),
                        clusterPerformedSegments = it.clusterPerformedSegments?.toInt()
                    )
                },
                workoutClusterSegments = if (exportedSets.isEmpty()) {
                    emptyList()
                } else {
                    database.workoutClusterQueries
                        .selectSegmentsForSets(exportedSets.map { set -> set.id })
                        .executeAsList()
                        .map {
                            BackupClusterSegmentRecord(
                                setId = it.setId,
                                position = it.position.toInt(),
                                reps = it.reps.toInt(),
                                weightKg = it.weightKg,
                                rir = it.rir?.toInt()
                            )
                        }
                },
                workoutSessions = database.workoutSessionQueries.selectAllSessions()
                    .executeAsList().map {
                        BackupWorkoutSessionRecord(
                            id = it.id,
                            startedAtMillis = it.startedAtMillis,
                            endedAtMillis = it.endedAtMillis,
                            localEpochDay = it.localEpochDay,
                            occurrenceId = it.occurrenceId
                        )
                    },
                plans = database.planHistoryQueries.selectAllPlans().executeAsList().map {
                    BackupPlanRecord(
                        id = it.id,
                        engineId = it.engineId,
                        acceptedAt = it.acceptedAt,
                        weekNumber = it.weekNumber.toInt(),
                        cycleNumber = it.cycleNumber.toInt()
                    )
                },
                planDays = database.planHistoryQueries.selectAllDays().executeAsList().map {
                    BackupPlanDayRecord(
                        id = it.id,
                        planId = it.planId,
                        dayIndex = it.dayIndex.toInt(),
                        focus = it.focus
                    )
                },
                planEntries = database.planHistoryQueries.selectAllEntries().executeAsList().map {
                    BackupPlanEntryRecord(
                        id = it.id,
                        dayId = it.dayId,
                        position = it.position.toInt(),
                        exerciseId = it.exerciseId,
                        sets = it.sets.toInt(),
                        reps = it.reps?.toInt(),
                        durationSeconds = it.durationSeconds?.toInt(),
                        exerciseName = it.exerciseName,
                        movementPattern = it.movementPattern,
                        suggestedWeightKg = it.suggestedWeightKg,
                        loadCapability = it.loadCapability,
                        loadKind = it.loadKind,
                        progressionPolicy = it.progressionPolicy,
                        setTargets = it.setTargets,
                        superset = it.superset,
                        cluster = it.cluster,
                        distanceMeters = it.distanceMeters?.toInt(),
                        forceNewtons = it.forceNewtons
                    )
                },
                volumeExplanations = database.planVolumeExplanationQueries.selectAll()
                    .executeAsList().map {
                        BackupVolumeExplanationRecord(
                            planId = it.planId,
                            muscle = it.muscle,
                            targetSets = it.targetSets.toInt(),
                            isTargetEnforced = it.isTargetEnforced != 0L,
                            directIsolationSets = it.directIsolationSets.toInt(),
                            estimatedOtherInvolvementCredits = it.estimatedOtherInvolvementCredits,
                            unmetReason = it.unmetReason,
                            attribution = it.attribution
                        )
                    },
                volumeExplanationStates = database.planVolumeExplanationStateQueries.selectAll()
                    .executeAsList().map {
                        BackupVolumeExplanationStateRecord(
                            planId = it.planId,
                            status = it.status,
                            assessmentVersion = it.assessmentVersion.toInt()
                        )
                    },
                planTargetExplanations = database.planTargetExplanationQueries.selectAll()
                    .executeAsList()
                    .mapNotNull { row ->
                        // A row with no recorded version is unreadable; the read path treats it as
                        // "no explanation", so export omits it rather than failing the whole backup.
                        val version = row.explanationVersion ?: return@mapNotNull null
                        BackupPlanTargetExplanationRecord(
                            planId = row.planId,
                            dayIndex = row.dayIndex.toInt(),
                            position = row.position.toInt(),
                            explanationVersion = version.toInt(),
                            baselineSource = row.baselineSource,
                            baselineRecentEstimateKg = row.baselineRecentEstimateKg,
                            baselineQualifyingSetCount = row.baselineQualifyingSetCount?.toInt(),
                            baselineManualFloorKg = row.baselineManualFloorKg,
                            baselineKg = row.baselineKg,
                            progressionOutcome = row.progressionOutcome,
                            progressionIncrements = row.progressionIncrements?.toInt(),
                            progressionDeltaKg = row.progressionDeltaKg,
                            progressionRoundToKg = row.progressionRoundToKg,
                            progressionSuccessStreakSize =
                            row.progressionSuccessStreakSize?.toInt(),
                            progressionFailureStreakSize =
                            row.progressionFailureStreakSize?.toInt(),
                            conversionReps = row.conversionReps?.toInt(),
                            conversionIntensityFraction = row.conversionIntensityFraction,
                            conversionDeloadIntensityScale = row.conversionDeloadIntensityScale,
                            conversionRoundToKg = row.conversionRoundToKg,
                            conversionUncappedWorkingKg = row.conversionUncappedWorkingKg,
                            conversionEquipmentCeilingKg = row.conversionEquipmentCeilingKg,
                            conversionEquipmentCeilingBinds =
                            row.conversionEquipmentCeilingBinds?.let { flag -> flag == 1L },
                            aiProposedKg = row.aiProposedKg,
                            aiProposedAccepted = row.aiProposedAccepted?.let { flag -> flag == 1L },
                            aiDeloadScaled = row.aiDeloadScaled?.let { flag -> flag == 1L },
                            aiDeloadIntensityScale = row.aiDeloadIntensityScale,
                            aiProgressionBoundKg = row.aiProgressionBoundKg,
                            aiBoundedByProgression =
                            row.aiBoundedByProgression?.let { flag -> flag == 1L },
                            aiEquipmentCeilingKg = row.aiEquipmentCeilingKg,
                            aiCappedByEquipment = row.aiCappedByEquipment?.let { flag ->
                                flag == 1L
                            },
                            setBaseSets = row.setBaseSets?.toInt(),
                            setDeloadApplied = row.setDeloadApplied?.let { flag -> flag == 1L },
                            setDeloadVolumeScale = row.setDeloadVolumeScale,
                            setFatigueEffect = row.setFatigueEffect,
                            setFinalSets = row.setFinalSets?.toInt(),
                            unavailableReason = row.unavailableReason
                        )
                    },
                planTargetExplanationStates =
                database.planTargetExplanationStateQueries.selectAll()
                    .executeAsList().map {
                        BackupPlanTargetExplanationStateRecord(
                            planId = it.planId,
                            attribution = it.attribution,
                            isDeload = it.isDeload != 0L,
                            deloadVolumeScale = it.deloadVolumeScale,
                            deloadIntensityScale = it.deloadIntensityScale,
                            explanationVersion = it.explanationVersion.toInt()
                        )
                    },
                entryTargetExplanations = database.entryTargetExplanationQueries.selectAll()
                    .executeAsList()
                    .mapNotNull { row ->
                        val version = row.explanationVersion ?: return@mapNotNull null
                        BackupEntryTargetExplanationRecord(
                            entryKind = row.entryKind,
                            entryId = row.entryId,
                            explanationVersion = version.toInt(),
                            baselineSource = row.baselineSource,
                            baselineRecentEstimateKg = row.baselineRecentEstimateKg,
                            baselineQualifyingSetCount = row.baselineQualifyingSetCount?.toInt(),
                            baselineManualFloorKg = row.baselineManualFloorKg,
                            baselineKg = row.baselineKg,
                            progressionOutcome = row.progressionOutcome,
                            progressionIncrements = row.progressionIncrements?.toInt(),
                            progressionDeltaKg = row.progressionDeltaKg,
                            progressionRoundToKg = row.progressionRoundToKg,
                            progressionSuccessStreakSize =
                            row.progressionSuccessStreakSize?.toInt(),
                            progressionFailureStreakSize =
                            row.progressionFailureStreakSize?.toInt(),
                            conversionReps = row.conversionReps?.toInt(),
                            conversionIntensityFraction = row.conversionIntensityFraction,
                            conversionDeloadIntensityScale = row.conversionDeloadIntensityScale,
                            conversionRoundToKg = row.conversionRoundToKg,
                            conversionUncappedWorkingKg = row.conversionUncappedWorkingKg,
                            conversionEquipmentCeilingKg = row.conversionEquipmentCeilingKg,
                            conversionEquipmentCeilingBinds =
                            row.conversionEquipmentCeilingBinds?.let { flag -> flag == 1L },
                            aiProposedKg = row.aiProposedKg,
                            aiProposedAccepted = row.aiProposedAccepted?.let { flag -> flag == 1L },
                            aiDeloadScaled = row.aiDeloadScaled?.let { flag -> flag == 1L },
                            aiDeloadIntensityScale = row.aiDeloadIntensityScale,
                            aiProgressionBoundKg = row.aiProgressionBoundKg,
                            aiBoundedByProgression =
                            row.aiBoundedByProgression?.let { flag -> flag == 1L },
                            aiEquipmentCeilingKg = row.aiEquipmentCeilingKg,
                            aiCappedByEquipment = row.aiCappedByEquipment?.let { flag ->
                                flag == 1L
                            },
                            setBaseSets = row.setBaseSets?.toInt(),
                            setDeloadApplied = row.setDeloadApplied?.let { flag -> flag == 1L },
                            setDeloadVolumeScale = row.setDeloadVolumeScale,
                            setFatigueEffect = row.setFatigueEffect,
                            setFinalSets = row.setFinalSets?.toInt(),
                            unavailableReason = row.unavailableReason
                        )
                    },
                routines = database.routineTemplateQueries.selectAllTemplates()
                    .executeAsList().map {
                        BackupRoutineRecord(
                            id = it.id,
                            name = it.name,
                            revision = it.revision.toInt(),
                            createdAtMillis = it.createdAtMillis,
                            updatedAtMillis = it.updatedAtMillis,
                            archivedAtMillis = it.archivedAtMillis,
                            sourcePlanId = it.sourcePlanId
                        )
                    },
                routineWorkouts = database.routineTemplateQueries.selectAllWorkouts()
                    .executeAsList().map {
                        BackupRoutineWorkoutRecord(
                            id = it.id,
                            templateId = it.templateId,
                            position = it.position.toInt(),
                            name = it.name,
                            focus = it.focus
                        )
                    },
                routineEntries = database.routineTemplateQueries.selectAllEntries()
                    .executeAsList().map {
                        BackupRoutineEntryRecord(
                            id = it.id,
                            workoutId = it.workoutId,
                            position = it.position.toInt(),
                            exerciseId = it.exerciseId,
                            sets = it.sets.toInt(),
                            reps = it.reps?.toInt(),
                            durationSeconds = it.durationSeconds?.toInt(),
                            weightKg = it.weightKg,
                            loadKind = it.loadKind,
                            progressionPolicy = it.progressionPolicy,
                            setTargets = it.setTargets,
                            superset = it.superset,
                            cluster = it.cluster,
                            distanceMeters = it.distanceMeters?.toInt(),
                            forceNewtons = it.forceNewtons
                        )
                    },
                activations = database.trainingScheduleQueries.selectAllActivations()
                    .executeAsList().map {
                        BackupActivationRecord(
                            id = it.id,
                            templateId = it.templateId,
                            templateRevision = it.templateRevision?.toInt(),
                            sourcePlanId = it.sourcePlanId,
                            name = it.name,
                            createdAtMillis = it.createdAtMillis,
                            startEpochDay = it.startEpochDay,
                            mode = it.mode,
                            weekdayMask = it.weekdayMask,
                            status = it.status,
                            weekNumber = it.weekNumber?.toInt(),
                            cycleNumber = it.cycleNumber?.toInt(),
                            endedAtMillis = it.endedAtMillis,
                            revision = it.revision.toInt()
                        )
                    },
                activationWorkouts = database.trainingScheduleQueries
                    .selectAllActivationWorkouts().executeAsList().map {
                        BackupActivationWorkoutRecord(
                            id = it.id,
                            activationId = it.activationId,
                            sourceWorkoutId = it.sourceWorkoutId,
                            position = it.position.toInt(),
                            name = it.name,
                            focus = it.focus
                        )
                    },
                activationEntries = database.trainingScheduleQueries
                    .selectAllActivationEntries().executeAsList().map {
                        BackupActivationEntryRecord(
                            id = it.id,
                            workoutId = it.workoutId,
                            position = it.position.toInt(),
                            exerciseId = it.exerciseId,
                            exerciseName = it.exerciseName,
                            movementPattern = it.movementPattern,
                            requiredEquipment = it.requiredEquipment,
                            involvements = it.involvements,
                            isUnilateral = it.isUnilateral != 0L,
                            sets = it.sets.toInt(),
                            reps = it.reps?.toInt(),
                            durationSeconds = it.durationSeconds?.toInt(),
                            weightKg = it.weightKg,
                            loadCapability = it.loadCapability,
                            loadKind = it.loadKind,
                            progressionPolicy = it.progressionPolicy,
                            setTargets = it.setTargets,
                            superset = it.superset,
                            cluster = it.cluster,
                            distanceMeters = it.distanceMeters?.toInt(),
                            forceNewtons = it.forceNewtons
                        )
                    },
                occurrences = database.trainingScheduleQueries.selectAllOccurrences()
                    .executeAsList().map {
                        BackupOccurrenceRecord(
                            id = it.id,
                            activationId = it.activationId,
                            activationWorkoutId = it.activationWorkoutId,
                            queuePosition = it.queuePosition.toInt(),
                            scheduledEpochDay = it.scheduledEpochDay,
                            notBeforeEpochDay = it.notBeforeEpochDay,
                            startedAtMillis = it.startedAtMillis,
                            resolvedAtMillis = it.resolvedAtMillis,
                            status = it.status,
                            revision = it.revision.toInt()
                        )
                    },
                occurrenceEntries = database.trainingScheduleQueries.selectAllOccurrenceEntries()
                    .executeAsList().map {
                        BackupOccurrenceEntryRecord(
                            id = it.id,
                            occurrenceId = it.occurrenceId,
                            sourceActivationEntryId = it.sourceActivationEntryId,
                            position = it.position.toInt(),
                            exerciseId = it.exerciseId,
                            exerciseName = it.exerciseName,
                            movementPattern = it.movementPattern,
                            requiredEquipment = it.requiredEquipment,
                            involvements = it.involvements,
                            isUnilateral = it.isUnilateral != 0L,
                            sets = it.sets.toInt(),
                            reps = it.reps?.toInt(),
                            durationSeconds = it.durationSeconds?.toInt(),
                            weightKg = it.weightKg,
                            loadCapability = it.loadCapability,
                            loadKind = it.loadKind,
                            remainingDisposition = it.remainingDisposition,
                            terminalRemainingSets = it.terminalRemainingSets?.toInt(),
                            progressionPolicy = it.progressionPolicy,
                            setTargets = it.setTargets,
                            superset = it.superset,
                            cluster = it.cluster,
                            distanceMeters = it.distanceMeters?.toInt(),
                            forceNewtons = it.forceNewtons,
                            guidedTargets = it.guidedTargets
                        )
                    },
                scheduleState = database.trainingScheduleQueries.selectScheduleState()
                    .executeAsOneOrNull()?.let {
                        BackupScheduleStateRecord(
                            activeActivationId = it.activeActivationId,
                            selectedOccurrenceId = it.selectedOccurrenceId,
                            legacyFallbackEnabled = it.legacyFallbackEnabled != 0L
                        )
                    },
                personalRecords = database.personalRecordQueries.selectAll().executeAsList().map {
                    BackupPersonalRecordRecord(
                        exerciseId = it.exerciseId,
                        weightKg = it.weightKg,
                        reps = it.reps.toInt(),
                        updatedAt = it.updatedAt,
                        loadKind = it.loadKind
                    )
                },
                preferences = database.exercisePreferenceQueries.selectAll().executeAsList().map {
                    BackupPreferenceRecord(
                        exerciseId = it.exerciseId,
                        preference = it.preference
                    )
                },
                exclusions = database.exerciseExclusionQueries.selectAll().executeAsList().map {
                    BackupExclusionRecord(exerciseId = it.exerciseId, expiresAt = it.expiresAt)
                },
                restPreferences = listOf(
                    BackupRestPreferenceRecord(
                        exerciseId = null,
                        durationSeconds = database.restPreferenceQueries.selectGlobalDefault()
                            .executeAsOneOrNull()
                            ?: goalRestDefaultSeconds(database.plannerEngineQueries)
                    )
                ) + database.restPreferenceQueries.selectAllExerciseOverrides()
                    .executeAsList()
                    .map {
                        BackupRestPreferenceRecord(
                            exerciseId = it.exerciseId,
                            durationSeconds = it.durationSeconds
                        )
                    },
                trainingGuidance = database.trainingGuidancePreferenceQueries.selectPreferences()
                    .executeAsOneOrNull().let {
                        BackupTrainingGuidanceRecord(
                            restAlertsEnabled = it?.restAlertsEnabled == 1L,
                            shortRestCoachingEnabled = it?.shortRestCoachingEnabled == 1L,
                            restCountdownEnabled = it?.restCountdownEnabled == 1L,
                            restCompletionSignalEnabled = it?.restCompletionSignalEnabled == 1L
                        )
                    },
                workoutReminders = database.workoutReminderPreferenceQueries.selectPreferences()
                    .executeAsOneOrNull().let {
                        BackupWorkoutReminderRecord(
                            remindersEnabled = it?.remindersEnabled == 1L,
                            reminderMinuteOfDay = it?.reminderMinuteOfDay?.toInt(),
                            quietHoursEnabled = it?.quietHoursEnabled == 1L,
                            quietStartMinuteOfDay = it?.quietStartMinuteOfDay?.toInt()
                                ?: DEFAULT_QUIET_START_MINUTE_OF_DAY,
                            quietEndMinuteOfDay = it?.quietEndMinuteOfDay?.toInt()
                                ?: DEFAULT_QUIET_END_MINUTE_OF_DAY
                        )
                    },
                exerciseNotes = database.exerciseNoteQueries.selectAll().executeAsList().map {
                    BackupExerciseNoteRecord(exerciseId = it.exerciseId, note = it.note)
                },
                sessionNotes = database.sessionNoteQueries.selectAll().executeAsList().map {
                    BackupSessionNoteRecord(sessionId = it.sessionId, note = it.note)
                },
                setup = database.setupQueries.selectState().executeAsOne().let {
                    BackupSetupRecord(it.version.toInt(), it.disposition, it.step)
                },
                preferredWeekdays = decodePreferredWeekdays(
                    database.setupQueries.selectWeekdays().executeAsOne().weekdays
                )?.sortedBy { it.ordinal }?.map { it.name },
                bodyWeightMeasurements = database.bodyWeightQueries.selectAllMeasurements()
                    .executeAsList()
                    .map { BackupBodyWeightRecord(it.localEpochDay, it.weightKg) },
                bodyWeightGoalKg = database.bodyWeightQueries.selectGoal()
                    .executeAsOneOrNull()?.weightKg,
                equipmentProfiles = profiles.profiles.map { profile ->
                    BackupEquipmentProfileRecord(
                        profile.id,
                        profile.name,
                        profile.selected.map { it.id }.sorted(),
                        profile.maxWeightsKg.entries.sortedBy { it.key.id }.map {
                            BackupEquipmentCeilingRecord(it.key.id, it.value)
                        },
                        profile.loadingInventory
                    )
                },
                equipmentStations = profiles.profiles.flatMap { profile ->
                    profile.stations.map { station ->
                        BackupEquipmentStationRecord(
                            id = station.id,
                            profileId = station.profileId,
                            equipmentId = station.equipmentId.id,
                            name = station.name,
                            loadBasis = station.loadBasis.name,
                            minWeightKg = station.minWeightKg,
                            maxWeightKg = station.maxWeightKg,
                            incrementKg = station.incrementKg,
                            retired = station.retired
                        )
                    }
                },
                activeEquipmentProfileId = profiles.context.profileId,
                importProvenance = database.workoutImportQueries.selectAllProvenance()
                    .executeAsList().map {
                        BackupImportProvenanceRecord(
                            source = it.source,
                            candidateKey = it.candidateKey,
                            content = it.content,
                            importedSessionId = it.importedSessionId
                        )
                    },
                importBuckets = database.workoutImportBucketQueries.selectAllBuckets()
                    .executeAsList().map { bucket ->
                        BackupImportBucketRecord(
                            source = bucket.source,
                            candidateKey = bucket.candidateKey,
                            content = bucket.content,
                            partition = bucket.partition,
                            importedSessionIds = database.workoutImportBucketQueries
                                .selectLinks(bucket.source, bucket.candidateKey)
                                .executeAsList()
                                .sortedBy { it.ordinal }
                                .map { it.importedSessionId }
                        )
                    },
                warmupPreparationOverrides = database.warmupPreparationOverrideQueries.selectAll()
                    .executeAsList().map {
                        BackupWarmupPreparationOverrideRecord(
                            action = it.action,
                            reps = it.reps?.toInt(),
                            durationSeconds = it.durationSeconds?.toInt()
                        )
                    },
                cardioActivities = database.cardioActivityQueries.selectAll()
                    .executeAsList()
                    .map {
                        BackupCardioActivityRecord(
                            identity = it.identity,
                            type = it.type,
                            startedAtMillis = it.startedAt,
                            durationSeconds = it.durationSeconds.toInt(),
                            distanceMeters = it.distanceMeters?.toInt(),
                            note = it.note
                        )
                    }
                    // Oldest first with ties broken by identity, so repeated exports stay stable.
                    .sortedWith(compareBy({ it.startedAtMillis }, { it.identity }))
            )
        }

    override suspend fun restore(file: BackupFile) = gate.mutate {
        restoreLocked(file)
    }

    /** Reads the live identities for merge selection inside one read transaction. */
    override suspend fun mergeKeys(): BackupMergeKeys = database.transactionWithResult {
        BackupMergeKeys(
            sessionIds = database.workoutSessionQueries.selectAllSessions().executeAsList()
                .mapTo(mutableSetOf()) { it.id },
            bodyWeightDays = database.bodyWeightQueries.selectAllMeasurements().executeAsList()
                .mapTo(mutableSetOf()) { it.localEpochDay },
            personalRecordExerciseIds = database.personalRecordQueries.selectAll().executeAsList()
                .mapTo(mutableSetOf()) { it.exerciseId },
            customExerciseIds = database.exerciseQueries.selectAll().executeAsList()
                .mapTo(mutableSetOf()) { it.id },
            equipmentIds = database.equipmentQueries.selectAll().executeAsList()
                .mapTo(mutableSetOf()) { it.id },
            exerciseOverrideIds = database.exerciseOverrideQueries.selectAll().executeAsList()
                .mapTo(mutableSetOf()) { it.exerciseId },
            exerciseNoteIds = database.exerciseNoteQueries.selectAll().executeAsList()
                .mapTo(mutableSetOf()) { it.exerciseId },
            exercisePreferenceIds = database.exercisePreferenceQueries.selectAll().executeAsList()
                .mapTo(mutableSetOf()) { it.exerciseId },
            exerciseExclusionIds = database.exerciseExclusionQueries.selectAll().executeAsList()
                .mapTo(mutableSetOf()) { it.exerciseId },
            cardioIdentities = database.cardioActivityQueries.selectAll().executeAsList()
                .mapTo(mutableSetOf()) { it.identity }
        )
    }

    /** Applies an add-only merge selection in one transaction; nothing existing is modified. */
    override suspend fun merge(selection: BackupMergeSelection) = gate.mutate {
        database.transaction {
            // Equipment definitions precede dependent custom exercises and overrides. Existing local
            // rows win on an id collision; profiles, ceilings, stations and selection stay local.
            selection.customEquipmentToInsert.forEach {
                database.equipmentQueries.insertIgnore(it.id, it.name, 0)
            }
            selection.customExercisesToInsert.forEach {
                database.exerciseQueries.insertCustom(
                    id = it.id,
                    name = it.name,
                    requiredEquipment = it.requiredEquipment,
                    movementPattern = it.movementPattern,
                    isUnilateral = if (it.isUnilateral) 1L else 0L,
                    loadCapability = it.loadCapability,
                    involvements = it.involvements
                )
            }
            selection.sessionsToInsert.forEach {
                database.workoutSessionQueries.insertSession(
                    id = it.id,
                    startedAtMillis = it.startedAtMillis,
                    endedAtMillis = it.endedAtMillis,
                    localEpochDay = it.localEpochDay
                )
            }
            selection.sessionNotesToInsert.forEach {
                database.sessionNoteQueries.upsert(sessionId = it.sessionId, note = it.note)
            }
            val mergedSetIds = mutableMapOf<Long, Long>()
            selection.setsToInsert.forEach {
                database.workoutLogQueries.insertSetWithTimingProvenance(
                    exerciseId = it.exerciseId,
                    reps = it.reps?.toLong(),
                    weightKg = it.weightKg,
                    performedAt = it.performedAtMillis,
                    isWarmup = if (it.isWarmup) 1L else 0L,
                    involvements = it.involvements,
                    weekNumber = it.weekNumber?.toLong(),
                    cycleNumber = it.cycleNumber?.toLong(),
                    dayIndex = it.dayIndex?.toLong(),
                    rir = it.rir?.toLong(),
                    sessionId = it.sessionId,
                    loadKind = it.loadKind,
                    timingProvenance = it.timingProvenance,
                    startedAtElapsedMillis = it.startedAtElapsedMillis,
                    completedAtElapsedMillis = it.completedAtElapsedMillis,
                    durationSeconds = it.durationSeconds?.toLong(),
                    prescriptionSnapshot = it.prescriptionSnapshot
                )
                val insertedSetId = database.workoutLogQueries.lastInsertedSetId().executeAsOne()
                it.sourceSetId?.let { sourceId -> mergedSetIds[sourceId] = insertedSetId }
                if (it.stationName != null && it.stationLoadBasis != null) {
                    val setId = database.workoutLogQueries.lastInsertedSetId().executeAsOne()
                    database.workoutLogQueries.assignStation(
                        stationId = 0L,
                        stationName = it.stationName,
                        stationLoadBasis = it.stationLoadBasis,
                        id = setId
                    )
                }
                it.distanceMeters?.let { meters ->
                    val setId = database.workoutLogQueries.lastInsertedSetId().executeAsOne()
                    database.workoutLogQueries.assignDistance(meters.toLong(), setId)
                }
                it.forceNewtons?.let { newtons ->
                    val setId = database.workoutLogQueries.lastInsertedSetId().executeAsOne()
                    database.workoutLogQueries.assignForce(newtons, setId)
                }
                if (it.deviceName != null) {
                    val setId = database.workoutLogQueries.lastInsertedSetId().executeAsOne()
                    database.workoutLogQueries.assignDevice(
                        deviceName = it.deviceName,
                        deviceRatingKg = it.deviceRatingKg,
                        id = setId
                    )
                }
                if (it.clusterKind != null) {
                    database.workoutClusterQueries.assignCluster(
                        clusterKind = it.clusterKind,
                        clusterPlannedSegments = it.clusterPlannedSegments?.toLong(),
                        clusterPerformedSegments = it.clusterPerformedSegments?.toLong(),
                        id = insertedSetId
                    )
                }
            }
            // Segments are matched to the fresh local parent id; a segment whose parent was not
            // inserted is never attached to an existing local set.
            selection.clusterSegmentsToInsert.forEach { segment ->
                val setId = checkNotNull(mergedSetIds[segment.setId]) {
                    "A merged cluster segment has no inserted parent"
                }
                database.workoutClusterQueries.insertSegment(
                    setId = setId,
                    position = segment.position.toLong(),
                    reps = segment.reps.toLong(),
                    weightKg = segment.weightKg,
                    rir = segment.rir?.toLong()
                )
            }
            selection.bodyWeightToInsert.forEach {
                database.bodyWeightQueries.insertMeasurement(
                    localEpochDay = it.localEpochDay,
                    weightKg = it.weightKg
                )
            }
            selection.personalRecordsToInsert.forEach {
                database.personalRecordQueries.upsert(
                    exerciseId = it.exerciseId,
                    weightKg = it.weightKg,
                    reps = it.reps.toLong(),
                    updatedAt = it.updatedAt,
                    loadKind = it.loadKind
                )
            }
            selection.preferencesToInsert.forEach {
                database.exercisePreferenceQueries.upsert(
                    exerciseId = it.exerciseId,
                    preference = it.preference
                )
            }
            selection.exclusionsToInsert.forEach {
                database.exerciseExclusionQueries.upsert(
                    exerciseId = it.exerciseId,
                    expiresAt = it.expiresAt
                )
            }
            selection.exerciseNotesToInsert.forEach {
                database.exerciseNoteQueries.upsert(
                    exerciseId = it.exerciseId,
                    note = it.note
                )
            }
            selection.overridesToInsert.forEach {
                database.exerciseOverrideQueries.upsert(
                    exerciseId = it.exerciseId,
                    name = it.name,
                    requiredEquipment = it.requiredEquipment,
                    movementPattern = it.movementPattern,
                    isUnilateral = it.isUnilateral?.let { v -> if (v) 1L else 0L },
                    loadCapability = it.loadCapability,
                    involvements = it.involvements
                )
            }
            // Cardio arrives only with identities the live install does not hold; insertion keeps the
            // file's identity and values and assigns a fresh local row id.
            selection.cardioActivitiesToInsert.forEach {
                database.cardioActivityQueries.insertActivity(
                    identity = it.identity,
                    type = it.type,
                    startedAt = it.startedAtMillis,
                    durationSeconds = it.durationSeconds.toLong(),
                    distanceMeters = it.distanceMeters?.toLong(),
                    note = it.note
                )
            }
        }
    }

    private fun restoreLocked(file: BackupFile) {
        database.transaction {
            database.setupQueries.updateState(
                file.setup.version.toLong(),
                file.setup.disposition,
                file.setup.step,
                0L
            )
            database.setupQueries.updateWeekdays(file.preferredWeekdays?.joinToString(","))
            // Delete included user-owned data, children before parents. Seeded catalog rows,
            // built-in equipment and credentials/model files are left untouched.
            database.exerciseOverrideQueries.deleteAll()
            database.exercisePreferenceQueries.deleteAll()
            database.restPreferenceQueries.deleteAll()
            database.trainingGuidancePreferenceQueries.deleteAll()
            database.workoutReminderPreferenceQueries.deleteAll()
            database.reminderDeliveryQueries.deleteAll()
            database.restCountdownQueries.deletePersisted()
            database.bodyWeightQueries.deleteAllMeasurements()
            database.bodyWeightQueries.clearGoal()
            database.exerciseExclusionQueries.deleteAll()
            database.exerciseNoteQueries.deleteAll()
            database.sessionNoteQueries.deleteAll()
            database.warmupPreparationOverrideQueries.deleteAll()
            database.personalRecordQueries.deleteAll()
            // A segment row references a set id. Nothing guarantees a restored parent will not reuse
            // an old local id, so every current set's segments are cleared before the rows go.
            database.workoutLogQueries.selectAllSets().executeAsList().forEach { existing ->
                database.workoutClusterQueries.deleteSegmentsForSet(existing.id)
            }
            database.workoutLogQueries.deleteAllSets()
            database.workoutSessionQueries.deleteAllSessions()
            database.workoutImportQueries.deleteAllProvenance()
            database.workoutImportBucketQueries.deleteBucketLinks()
            database.workoutImportBucketQueries.deleteBuckets()
            database.planVolumeExplanationStateQueries.deleteAll()
            database.planVolumeExplanationQueries.deleteAll()
            database.planTargetExplanationQueries.deleteAll()
            database.planTargetExplanationStateQueries.deleteAll()
            database.entryTargetExplanationQueries.deleteAll()
            database.planHistoryQueries.deleteAllEntries()
            database.planHistoryQueries.deleteAllDays()
            database.planHistoryQueries.deleteAllPlans()
            database.trainingScheduleQueries.deleteAllOccurrenceEntries()
            database.trainingScheduleQueries.deleteAllOccurrences()
            database.trainingScheduleQueries.deleteAllActivationEntries()
            database.trainingScheduleQueries.deleteAllActivationWorkouts()
            database.trainingScheduleQueries.deleteAllActivations()
            database.routineTemplateQueries.deleteAllEntries()
            database.routineTemplateQueries.deleteAllWorkouts()
            database.routineTemplateQueries.deleteAllTemplates()
            database.exerciseQueries.deleteAllCustom()
            database.equipmentProfileQueries.deleteState()
            database.equipmentStationQueries.deleteAllStations()
            database.equipmentProfileQueries.deleteAllEntries()
            database.equipmentProfileQueries.deleteAllProfiles()
            database.equipmentQueries.deleteCustomEquipment()
            database.userEquipmentQueries.deleteAllSelected()

            // Restore may run before startup seeding on an upgraded install. Recreate missing
            // canonical rows before applying their exported ceilings, not after those writes.
            SeedEquipmentCatalog(database).seed()

            // Equipment: built-in rows stay; custom rows are re-created, then every max weight applied.
            file.equipment.forEach { equipment ->
                if (!equipment.isBuiltIn) {
                    database.equipmentQueries.insert(equipment.id, equipment.name, 0)
                }
                database.equipmentQueries.updateMaxWeight(equipment.maxWeightKg, equipment.id)
            }
            file.selectedEquipment.forEach { database.userEquipmentQueries.insertSelected(it) }
            restoreEquipmentProfiles(file)
            database.trainingGuidancePreferenceQueries.restorePreferences(
                if (file.trainingGuidance.restAlertsEnabled) 1L else 0L,
                if (file.trainingGuidance.shortRestCoachingEnabled) 1L else 0L,
                if (file.trainingGuidance.restCountdownEnabled) 1L else 0L,
                if (file.trainingGuidance.restCompletionSignalEnabled) 1L else 0L
            )
            file.workoutReminders?.let { reminders ->
                database.workoutReminderPreferenceQueries.restorePreferences(
                    if (reminders.remindersEnabled) 1L else 0L,
                    reminders.reminderMinuteOfDay?.toLong(),
                    if (reminders.quietHoursEnabled) 1L else 0L,
                    reminders.quietStartMinuteOfDay.toLong(),
                    reminders.quietEndMinuteOfDay.toLong()
                )
            }
            file.restPreferences.forEach { preference ->
                val exerciseId = preference.exerciseId
                if (exerciseId == null) {
                    database.restPreferenceQueries.upsertGlobalDefault(preference.durationSeconds)
                } else {
                    database.restPreferenceQueries.upsertExerciseOverride(
                        exerciseId,
                        exerciseId,
                        preference.durationSeconds
                    )
                }
            }

            file.workoutSessions.forEach { session ->
                database.workoutSessionQueries.insertSessionWithOccurrence(
                    id = session.id,
                    startedAtMillis = session.startedAtMillis,
                    endedAtMillis = session.endedAtMillis,
                    localEpochDay = session.localEpochDay,
                    occurrenceId = session.occurrenceId
                )
            }
            // Whole replacement: a legacy (pre-13) file carries no measurement section, so the
            // deleted rows above stay deleted and the restored install reports no body weight.
            file.bodyWeightMeasurements.forEach {
                database.bodyWeightQueries.insertMeasurement(it.localEpochDay, it.weightKg)
            }
            file.bodyWeightGoalKg?.let { database.bodyWeightQueries.upsertGoal(it) }
            file.sessionNotes.forEach {
                database.sessionNoteQueries.upsert(it.sessionId, it.note)
                database.sessionNoteQueries.updateSearchNote(
                    searchNote = unicodeCaseFold(it.note),
                    sessionId = it.sessionId
                )
            }
            file.customExercises.forEach { exercise ->
                database.exerciseQueries.insertCustom(
                    id = exercise.id,
                    name = exercise.name,
                    requiredEquipment = exercise.requiredEquipment,
                    movementPattern = exercise.movementPattern,
                    isUnilateral = if (exercise.isUnilateral) 1L else 0L,
                    loadCapability = exercise.loadCapability,
                    involvements = exercise.involvements
                )
                // The stored projection is the effective name, so a rename of this custom follows.
                database.refreshExerciseSearchName(exercise.id)
            }
            file.exerciseOverrides.forEach { override ->
                database.exerciseOverrideQueries.upsert(
                    exerciseId = override.exerciseId,
                    name = override.name,
                    requiredEquipment = override.requiredEquipment,
                    movementPattern = override.movementPattern,
                    isUnilateral = override.isUnilateral?.let { if (it) 1L else 0L },
                    loadCapability = override.loadCapability,
                    involvements = override.involvements
                )
                // A restored rename decides the effective display name, so its projection follows.
                database.refreshExerciseSearchName(override.exerciseId)
            }
            file.personalRecords.forEach { record ->
                database.personalRecordQueries.upsert(
                    exerciseId = record.exerciseId,
                    weightKg = record.weightKg,
                    reps = record.reps.toLong(),
                    updatedAt = record.updatedAt,
                    loadKind = record.loadKind
                )
            }
            file.preferences.forEach {
                database.exercisePreferenceQueries.upsert(it.exerciseId, it.preference)
            }
            file.exclusions.forEach {
                database.exerciseExclusionQueries.upsert(it.exerciseId, it.expiresAt)
            }
            file.exerciseNotes.forEach {
                database.exerciseNoteQueries.upsert(it.exerciseId, it.note)
            }
            file.warmupPreparationOverrides.forEach {
                database.warmupPreparationOverrideQueries.upsert(
                    action = it.action,
                    reps = it.reps?.toLong(),
                    durationSeconds = it.durationSeconds?.toLong()
                )
            }

            file.plans.forEach { plan ->
                database.planHistoryQueries.insertPlanWithId(
                    id = plan.id,
                    engineId = plan.engineId,
                    acceptedAt = plan.acceptedAt,
                    weekNumber = plan.weekNumber.toLong(),
                    cycleNumber = plan.cycleNumber.toLong()
                )
            }
            file.planDays.forEach { day ->
                database.planHistoryQueries.insertDayWithId(
                    id = day.id,
                    planId = day.planId,
                    dayIndex = day.dayIndex.toLong(),
                    focus = day.focus
                )
            }
            file.planEntries.forEach { entry ->
                database.planHistoryQueries.insertEntryWithId(
                    id = entry.id,
                    dayId = entry.dayId,
                    position = entry.position.toLong(),
                    exerciseId = entry.exerciseId,
                    sets = entry.sets.toLong(),
                    reps = entry.reps?.toLong(),
                    durationSeconds = entry.durationSeconds?.toLong(),
                    exerciseName = entry.exerciseName,
                    movementPattern = entry.movementPattern,
                    suggestedWeightKg = entry.suggestedWeightKg,
                    loadCapability = entry.loadCapability,
                    loadKind = entry.loadKind,
                    progressionPolicy = entry.progressionPolicy,
                    setTargets = entry.setTargets,
                    distanceMeters = entry.distanceMeters?.toLong(),
                    forceNewtons = entry.forceNewtons
                )
            }
            file.planEntries.forEach { entry ->
                database.planHistoryQueries.setEntrySuperset(
                    entry.superset,
                    entry.dayId,
                    entry.position.toLong()
                )
            }
            file.planEntries.forEach { entry ->
                database.planHistoryQueries.setPlanEntryCluster(
                    entry.cluster,
                    entry.dayId,
                    entry.position.toLong()
                )
            }
            file.volumeExplanations.forEach { explanation ->
                database.planVolumeExplanationQueries.insert(
                    planId = explanation.planId,
                    muscle = explanation.muscle,
                    targetSets = explanation.targetSets.toLong(),
                    isTargetEnforced = if (explanation.isTargetEnforced) 1L else 0L,
                    directIsolationSets = explanation.directIsolationSets.toLong(),
                    estimatedOtherInvolvementCredits = explanation.estimatedOtherInvolvementCredits,
                    unmetReason = explanation.unmetReason,
                    attribution = explanation.attribution
                )
            }
            file.volumeExplanationStates.forEach { state ->
                database.planVolumeExplanationStateQueries.upsert(
                    planId = state.planId,
                    status = state.status,
                    assessmentVersion = state.assessmentVersion.toLong()
                )
            }
            file.planTargetExplanationStates.forEach { state ->
                database.planTargetExplanationStateQueries.upsert(
                    planId = state.planId,
                    attribution = state.attribution,
                    isDeload = if (state.isDeload) 1L else 0L,
                    deloadVolumeScale = state.deloadVolumeScale,
                    deloadIntensityScale = state.deloadIntensityScale,
                    explanationVersion = state.explanationVersion.toLong()
                )
            }
            file.planTargetExplanations.forEach { explanation ->
                database.planTargetExplanationQueries.insertExplanation(
                    planId = explanation.planId,
                    dayIndex = explanation.dayIndex.toLong(),
                    position = explanation.position.toLong(),
                    explanationVersion = explanation.explanationVersion.toLong(),
                    baselineSource = explanation.baselineSource,
                    baselineRecentEstimateKg = explanation.baselineRecentEstimateKg,
                    baselineQualifyingSetCount =
                    explanation.baselineQualifyingSetCount?.toLong(),
                    baselineManualFloorKg = explanation.baselineManualFloorKg,
                    baselineKg = explanation.baselineKg,
                    progressionOutcome = explanation.progressionOutcome,
                    progressionIncrements = explanation.progressionIncrements?.toLong(),
                    progressionDeltaKg = explanation.progressionDeltaKg,
                    progressionRoundToKg = explanation.progressionRoundToKg,
                    progressionSuccessStreakSize =
                    explanation.progressionSuccessStreakSize?.toLong(),
                    progressionFailureStreakSize =
                    explanation.progressionFailureStreakSize?.toLong(),
                    conversionReps = explanation.conversionReps?.toLong(),
                    conversionIntensityFraction = explanation.conversionIntensityFraction,
                    conversionDeloadIntensityScale = explanation.conversionDeloadIntensityScale,
                    conversionRoundToKg = explanation.conversionRoundToKg,
                    conversionUncappedWorkingKg = explanation.conversionUncappedWorkingKg,
                    conversionEquipmentCeilingKg = explanation.conversionEquipmentCeilingKg,
                    conversionEquipmentCeilingBinds =
                    explanation.conversionEquipmentCeilingBinds?.let { if (it) 1L else 0L },
                    aiProposedKg = explanation.aiProposedKg,
                    aiProposedAccepted =
                    explanation.aiProposedAccepted?.let { if (it) 1L else 0L },
                    aiDeloadScaled = explanation.aiDeloadScaled?.let { if (it) 1L else 0L },
                    aiDeloadIntensityScale = explanation.aiDeloadIntensityScale,
                    aiProgressionBoundKg = explanation.aiProgressionBoundKg,
                    aiBoundedByProgression =
                    explanation.aiBoundedByProgression?.let { if (it) 1L else 0L },
                    aiEquipmentCeilingKg = explanation.aiEquipmentCeilingKg,
                    aiCappedByEquipment = explanation.aiCappedByEquipment?.let {
                        if (it) 1L else 0L
                    },
                    setBaseSets = explanation.setBaseSets?.toLong(),
                    setDeloadApplied = explanation.setDeloadApplied?.let { if (it) 1L else 0L },
                    setDeloadVolumeScale = explanation.setDeloadVolumeScale,
                    setFatigueEffect = explanation.setFatigueEffect,
                    setFinalSets = explanation.setFinalSets?.toLong(),
                    unavailableReason = explanation.unavailableReason
                )
            }
            file.entryTargetExplanations.forEach { explanation ->
                database.entryTargetExplanationQueries.insertExplanation(
                    entryKind = explanation.entryKind,
                    entryId = explanation.entryId,
                    explanationVersion = explanation.explanationVersion.toLong(),
                    baselineSource = explanation.baselineSource,
                    baselineRecentEstimateKg = explanation.baselineRecentEstimateKg,
                    baselineQualifyingSetCount =
                    explanation.baselineQualifyingSetCount?.toLong(),
                    baselineManualFloorKg = explanation.baselineManualFloorKg,
                    baselineKg = explanation.baselineKg,
                    progressionOutcome = explanation.progressionOutcome,
                    progressionIncrements = explanation.progressionIncrements?.toLong(),
                    progressionDeltaKg = explanation.progressionDeltaKg,
                    progressionRoundToKg = explanation.progressionRoundToKg,
                    progressionSuccessStreakSize =
                    explanation.progressionSuccessStreakSize?.toLong(),
                    progressionFailureStreakSize =
                    explanation.progressionFailureStreakSize?.toLong(),
                    conversionReps = explanation.conversionReps?.toLong(),
                    conversionIntensityFraction = explanation.conversionIntensityFraction,
                    conversionDeloadIntensityScale = explanation.conversionDeloadIntensityScale,
                    conversionRoundToKg = explanation.conversionRoundToKg,
                    conversionUncappedWorkingKg = explanation.conversionUncappedWorkingKg,
                    conversionEquipmentCeilingKg = explanation.conversionEquipmentCeilingKg,
                    conversionEquipmentCeilingBinds =
                    explanation.conversionEquipmentCeilingBinds?.let { if (it) 1L else 0L },
                    aiProposedKg = explanation.aiProposedKg,
                    aiProposedAccepted =
                    explanation.aiProposedAccepted?.let { if (it) 1L else 0L },
                    aiDeloadScaled = explanation.aiDeloadScaled?.let { if (it) 1L else 0L },
                    aiDeloadIntensityScale = explanation.aiDeloadIntensityScale,
                    aiProgressionBoundKg = explanation.aiProgressionBoundKg,
                    aiBoundedByProgression =
                    explanation.aiBoundedByProgression?.let { if (it) 1L else 0L },
                    aiEquipmentCeilingKg = explanation.aiEquipmentCeilingKg,
                    aiCappedByEquipment = explanation.aiCappedByEquipment?.let {
                        if (it) 1L else 0L
                    },
                    setBaseSets = explanation.setBaseSets?.toLong(),
                    setDeloadApplied = explanation.setDeloadApplied?.let { if (it) 1L else 0L },
                    setDeloadVolumeScale = explanation.setDeloadVolumeScale,
                    setFatigueEffect = explanation.setFatigueEffect,
                    setFinalSets = explanation.setFinalSets?.toLong(),
                    unavailableReason = explanation.unavailableReason
                )
            }

            file.routines.forEach { routine ->
                database.routineTemplateQueries.insertTemplateWithId(
                    id = routine.id,
                    name = routine.name,
                    revision = routine.revision.toLong(),
                    createdAtMillis = routine.createdAtMillis,
                    updatedAtMillis = routine.updatedAtMillis,
                    archivedAtMillis = routine.archivedAtMillis,
                    sourcePlanId = routine.sourcePlanId
                )
            }
            file.routineWorkouts.forEach { workout ->
                database.routineTemplateQueries.insertWorkoutWithId(
                    id = workout.id,
                    templateId = workout.templateId,
                    position = workout.position.toLong(),
                    name = workout.name,
                    focus = workout.focus
                )
            }
            file.routineEntries.forEach { entry ->
                database.routineTemplateQueries.insertEntryWithId(
                    id = entry.id,
                    workoutId = entry.workoutId,
                    position = entry.position.toLong(),
                    exerciseId = entry.exerciseId,
                    sets = entry.sets.toLong(),
                    reps = entry.reps?.toLong(),
                    durationSeconds = entry.durationSeconds?.toLong(),
                    weightKg = entry.weightKg,
                    loadKind = entry.loadKind,
                    progressionPolicy = entry.progressionPolicy,
                    setTargets = entry.setTargets,
                    distanceMeters = entry.distanceMeters?.toLong(),
                    forceNewtons = entry.forceNewtons
                )
            }

            file.routineEntries.forEach { entry ->
                database.routineTemplateQueries.setEntrySuperset(
                    entry.superset,
                    entry.workoutId,
                    entry.position.toLong()
                )
            }
            file.routineEntries.forEach { entry ->
                database.routineTemplateQueries.setEntryCluster(
                    entry.cluster,
                    entry.workoutId,
                    entry.position.toLong()
                )
            }
            file.activations.forEach { activation ->
                database.trainingScheduleQueries.insertActivationWithId(
                    id = activation.id,
                    templateId = activation.templateId,
                    templateRevision = activation.templateRevision?.toLong(),
                    sourcePlanId = activation.sourcePlanId,
                    name = activation.name,
                    createdAtMillis = activation.createdAtMillis,
                    startEpochDay = activation.startEpochDay,
                    mode = activation.mode,
                    weekdayMask = activation.weekdayMask,
                    status = activation.status,
                    weekNumber = activation.weekNumber?.toLong(),
                    cycleNumber = activation.cycleNumber?.toLong(),
                    endedAtMillis = activation.endedAtMillis,
                    revision = activation.revision.toLong()
                )
            }
            file.activationWorkouts.forEach { workout ->
                database.trainingScheduleQueries.insertActivationWorkoutWithId(
                    id = workout.id,
                    activationId = workout.activationId,
                    sourceWorkoutId = workout.sourceWorkoutId,
                    position = workout.position.toLong(),
                    name = workout.name,
                    focus = workout.focus
                )
            }
            file.activationEntries.forEach { entry ->
                database.trainingScheduleQueries.insertActivationEntryWithId(
                    id = entry.id,
                    workoutId = entry.workoutId,
                    position = entry.position.toLong(),
                    exerciseId = entry.exerciseId,
                    exerciseName = entry.exerciseName,
                    movementPattern = entry.movementPattern,
                    requiredEquipment = entry.requiredEquipment,
                    involvements = entry.involvements,
                    isUnilateral = if (entry.isUnilateral) 1L else 0L,
                    sets = entry.sets.toLong(),
                    reps = entry.reps?.toLong(),
                    durationSeconds = entry.durationSeconds?.toLong(),
                    weightKg = entry.weightKg,
                    loadCapability = entry.loadCapability,
                    loadKind = entry.loadKind,
                    progressionPolicy = entry.progressionPolicy,
                    setTargets = entry.setTargets,
                    distanceMeters = entry.distanceMeters?.toLong(),
                    forceNewtons = entry.forceNewtons
                )
            }
            file.activationEntries.forEach { entry ->
                database.trainingScheduleQueries.setActivationSuperset(
                    entry.superset,
                    entry.workoutId,
                    entry.position.toLong()
                )
            }
            file.activationEntries.forEach { entry ->
                database.trainingScheduleQueries.setActivationCluster(
                    entry.cluster,
                    entry.workoutId,
                    entry.position.toLong()
                )
            }
            file.occurrences.forEach { occurrence ->
                database.trainingScheduleQueries.insertOccurrenceWithId(
                    id = occurrence.id,
                    activationId = occurrence.activationId,
                    activationWorkoutId = occurrence.activationWorkoutId,
                    queuePosition = occurrence.queuePosition.toLong(),
                    scheduledEpochDay = occurrence.scheduledEpochDay,
                    notBeforeEpochDay = occurrence.notBeforeEpochDay,
                    startedAtMillis = occurrence.startedAtMillis,
                    resolvedAtMillis = occurrence.resolvedAtMillis,
                    status = occurrence.status,
                    revision = occurrence.revision.toLong()
                )
            }
            file.occurrenceEntries.forEach { entry ->
                database.trainingScheduleQueries.insertOccurrenceEntryWithId(
                    id = entry.id,
                    occurrenceId = entry.occurrenceId,
                    sourceActivationEntryId = entry.sourceActivationEntryId,
                    position = entry.position.toLong(),
                    exerciseId = entry.exerciseId,
                    exerciseName = entry.exerciseName,
                    movementPattern = entry.movementPattern,
                    requiredEquipment = entry.requiredEquipment,
                    involvements = entry.involvements,
                    isUnilateral = if (entry.isUnilateral) 1L else 0L,
                    sets = entry.sets.toLong(),
                    reps = entry.reps?.toLong(),
                    durationSeconds = entry.durationSeconds?.toLong(),
                    weightKg = entry.weightKg,
                    loadCapability = entry.loadCapability,
                    loadKind = entry.loadKind,
                    remainingDisposition = entry.remainingDisposition,
                    terminalRemainingSets = entry.terminalRemainingSets?.toLong(),
                    progressionPolicy = entry.progressionPolicy,
                    setTargets = entry.setTargets,
                    distanceMeters = entry.distanceMeters?.toLong(),
                    forceNewtons = entry.forceNewtons,
                    guidedTargets = null
                )
            }
            file.occurrenceEntries.forEach { entry ->
                entry.guidedTargets?.let { payload ->
                    database.trainingScheduleQueries.applyGuidedTargets(payload, entry.id)
                }
            }
            file.occurrenceEntries.forEach { entry ->
                database.trainingScheduleQueries.setOccurrenceSuperset(
                    entry.superset,
                    entry.occurrenceId,
                    entry.position.toLong()
                )
            }
            file.occurrenceEntries.forEach { entry ->
                database.trainingScheduleQueries.setOccurrenceCluster(
                    entry.cluster,
                    entry.occurrenceId,
                    entry.position.toLong()
                )
            }
            val state = file.scheduleState
            if (state == null) {
                database.trainingScheduleQueries.deleteScheduleState()
            } else {
                database.trainingScheduleQueries.upsertScheduleState(
                    activeActivationId = state.activeActivationId,
                    selectedOccurrenceId = state.selectedOccurrenceId,
                    legacyFallbackEnabled = if (state.legacyFallbackEnabled) 1L else 0L
                )
            }

            file.workoutSets.forEach { set ->
                database.workoutLogQueries.insertSetWithIdAndTimingProvenance(
                    id = set.id,
                    exerciseId = set.exerciseId,
                    reps = set.reps?.toLong(),
                    weightKg = set.weightKg,
                    performedAt = set.performedAtMillis,
                    isWarmup = if (set.isWarmup) 1L else 0L,
                    involvements = set.involvements,
                    weekNumber = set.weekNumber?.toLong(),
                    cycleNumber = set.cycleNumber?.toLong(),
                    dayIndex = set.dayIndex?.toLong(),
                    rir = set.rir?.toLong(),
                    sessionId = set.sessionId,
                    occurrenceId = set.occurrenceId,
                    occurrenceEntryId = set.occurrenceEntryId,
                    loadKind = set.loadKind,
                    timingProvenance = set.timingProvenance,
                    startedAtElapsedMillis = set.startedAtElapsedMillis,
                    completedAtElapsedMillis = set.completedAtElapsedMillis,
                    durationSeconds = set.durationSeconds?.toLong(),
                    prescriptionSnapshot = set.prescriptionSnapshot
                )
                if (set.stationId != null) {
                    database.workoutLogQueries.assignStation(
                        stationId = set.stationId,
                        stationName = requireNotNull(set.stationName),
                        stationLoadBasis = requireNotNull(set.stationLoadBasis),
                        id = set.id
                    )
                }
                set.distanceMeters?.let { meters ->
                    database.workoutLogQueries.assignDistance(meters.toLong(), set.id)
                }
                set.forceNewtons?.let { newtons ->
                    database.workoutLogQueries.assignForce(newtons, set.id)
                }
                if (set.deviceName != null) {
                    database.workoutLogQueries.assignDevice(
                        deviceName = set.deviceName,
                        deviceRatingKg = set.deviceRatingKg,
                        id = set.id
                    )
                }
                if (set.clusterKind != null) {
                    database.workoutClusterQueries.assignCluster(
                        clusterKind = set.clusterKind,
                        clusterPlannedSegments = set.clusterPlannedSegments?.toLong(),
                        clusterPerformedSegments = set.clusterPerformedSegments?.toLong(),
                        id = set.id
                    )
                }
            }
            file.workoutClusterSegments.forEach { segment ->
                database.workoutClusterQueries.insertSegment(
                    setId = segment.setId,
                    position = segment.position.toLong(),
                    reps = segment.reps.toLong(),
                    weightKg = segment.weightKg,
                    rir = segment.rir?.toLong()
                )
            }
            // Cardio is whole-replaced as its own collection: every stored activity is removed, then
            // the file's activities come back verbatim with their identities. Row ids are local and
            // deliberately fresh, and no resistance table, session or occurrence is touched.
            database.cardioActivityQueries.selectAll().executeAsList()
                .forEach { database.cardioActivityQueries.deleteActivity(it.id) }
            file.cardioActivities.forEach { activity ->
                database.cardioActivityQueries.insertActivity(
                    identity = activity.identity,
                    type = activity.type,
                    startedAt = activity.startedAtMillis,
                    durationSeconds = activity.durationSeconds.toLong(),
                    distanceMeters = activity.distanceMeters?.toLong(),
                    note = activity.note
                )
            }

            file.importProvenance.forEach { record ->
                database.workoutImportQueries.insertProvenance(
                    source = record.source,
                    candidateKey = record.candidateKey,
                    content = record.content,
                    importedSessionId = record.importedSessionId
                )
            }

            file.importBuckets.forEach { bucket ->
                database.workoutImportBucketQueries.insertBucket(
                    source = bucket.source,
                    candidateKey = bucket.candidateKey,
                    content = bucket.content,
                    partition = bucket.partition
                )
                bucket.importedSessionIds.forEachIndexed { ordinal, sessionId ->
                    database.workoutImportBucketQueries.insertLink(
                        source = bucket.source,
                        candidateKey = bucket.candidateKey,
                        ordinal = ordinal.toLong(),
                        importedSessionId = sessionId
                    )
                }
            }

            val settings = file.settings
            database.plannerEngineQueries.insertIgnoreRow(
                settings?.engineId ?: "DETERMINISTIC"
            )
            database.plannerEngineQueries.updateEngine(settings?.engineId ?: "DETERMINISTIC")
            database.plannerEngineQueries.updateDaysPerWeek(
                (settings?.daysPerWeek ?: 4).toLong()
            )
            database.plannerEngineQueries.updateTrainingGoal(
                settings?.trainingGoal ?: "BALANCED"
            )
            database.plannerEngineQueries.updateShareWorkoutData(
                if (settings?.shareWorkoutData == true) 1L else 0L
            )
            database.plannerEngineQueries.updateWeightUnit(settings?.weightUnit ?: "KG")
            database.plannerEngineQueries.updateDistanceUnit(settings?.distanceUnit ?: "METERS")
            database.plannerEngineQueries.updateGuidedWorkoutEnabled(
                if (settings?.guidedWorkoutEnabled == true) 1L else 0L
            )
        }
    }

    private fun restoreEquipmentProfiles(file: BackupFile) {
        val profiles = if (file.formatVersion >= 14) {
            file.equipmentProfiles
        } else {
            listOf(
                BackupEquipmentProfileRecord(
                    1L,
                    "My equipment",
                    file.selectedEquipment,
                    database.equipmentQueries.selectAll().executeAsList().mapNotNull { row ->
                        row.maxWeightKg?.let { BackupEquipmentCeilingRecord(row.id, it) }
                    },
                    LoadingInventory()
                )
            )
        }
        profiles.forEach { profile ->
            database.equipmentProfileQueries.restoreProfile(
                profile.id,
                profile.name,
                LoadingInventoryJson.encode(profile.loadingInventory)
            )
            val ceilings = profile.ceilings.associate { it.equipmentId to it.maxWeightKg }
            (profile.selectedEquipment + ceilings.keys).distinct().forEach { id ->
                database.equipmentProfileQueries.upsertEntry(
                    profile.id,
                    id,
                    if (id in profile.selectedEquipment) 1L else 0L,
                    ceilings[id]
                )
            }
        }
        database.equipmentProfileQueries.restoreState(
            if (file.formatVersion >= 14) requireNotNull(file.activeEquipmentProfileId) else 1L
        )
        file.equipmentStations.forEach { station ->
            database.equipmentStationQueries.restoreStation(
                id = station.id,
                profileId = station.profileId,
                equipmentId = station.equipmentId,
                name = station.name,
                loadBasis = station.loadBasis,
                minWeightKg = station.minWeightKg,
                maxWeightKg = station.maxWeightKg,
                incrementKg = station.incrementKg,
                retired = if (station.retired) 1L else 0L
            )
        }
    }

    /** Reads the single planner-settings row; null when the user has never changed any setting. */
    private fun readSettings(): BackupSettingsRecord? {
        val queries = database.plannerEngineQueries
        val engineId = queries.selectEngine().executeAsOneOrNull() ?: return null
        return BackupSettingsRecord(
            engineId = engineId,
            daysPerWeek = (queries.selectDaysPerWeek().executeAsOneOrNull() ?: 4L).toInt(),
            trainingGoal = queries.selectTrainingGoal().executeAsOneOrNull() ?: "BALANCED",
            shareWorkoutData = (queries.selectShareWorkoutData().executeAsOneOrNull() ?: 0L) != 0L,
            weightUnit = queries.selectWeightUnit().executeAsOneOrNull() ?: "KG",
            guidedWorkoutEnabled =
            queries.selectGuidedWorkoutEnabled().executeAsOneOrNull()?.let { it != 0L } ?: false,
            distanceUnit = queries.selectDistanceUnit().executeAsOneOrNull() ?: "METERS"
        )
    }
}
