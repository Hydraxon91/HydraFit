package com.hydrafit.app.core.domain.backup

import com.hydrafit.app.core.domain.cardio.CardioActivity
import com.hydrafit.app.core.domain.cardio.CardioActivityType
import com.hydrafit.app.core.domain.engine.FatigueSetEffect
import com.hydrafit.app.core.domain.engine.FrozenPlanExplanation
import com.hydrafit.app.core.domain.engine.LoadBaselineSource
import com.hydrafit.app.core.domain.engine.LoadUnavailableReason
import com.hydrafit.app.core.domain.engine.PlanAttribution
import com.hydrafit.app.core.domain.engine.PlannerEngineId
import com.hydrafit.app.core.domain.engine.ProgressionOutcome
import com.hydrafit.app.core.domain.engine.SetTarget
import com.hydrafit.app.core.domain.engine.SlotProgressionPolicyJson
import com.hydrafit.app.core.domain.engine.SlotSetTargetsJson
import com.hydrafit.app.core.domain.engine.SplitFocus
import com.hydrafit.app.core.domain.engine.TrainingGoal
import com.hydrafit.app.core.domain.engine.VolumeExplanationStatus
import com.hydrafit.app.core.domain.equipment.EquipmentStation
import com.hydrafit.app.core.domain.equipment.EquipmentTag
import com.hydrafit.app.core.domain.equipment.ExerciseLoadCapability
import com.hydrafit.app.core.domain.equipment.ExercisePreference
import com.hydrafit.app.core.domain.equipment.MovementPattern
import com.hydrafit.app.core.domain.equipment.StationLoadBasis
import com.hydrafit.app.core.domain.fatigue.MuscleGroup
import com.hydrafit.app.core.domain.routine.ClusterKind
import com.hydrafit.app.core.domain.routine.ClusterPrescription
import com.hydrafit.app.core.domain.routine.ClusterPrescriptionJson
import com.hydrafit.app.core.domain.routine.PrescriptionBounds
import com.hydrafit.app.core.domain.schedule.ActivationStatus
import com.hydrafit.app.core.domain.schedule.GuidedWorkoutTargets
import com.hydrafit.app.core.domain.schedule.OccurrenceEntry
import com.hydrafit.app.core.domain.schedule.OccurrenceStatus
import com.hydrafit.app.core.domain.schedule.RemainingDisposition
import com.hydrafit.app.core.domain.schedule.ScheduleMode
import com.hydrafit.app.core.domain.setup.SETUP_VERSION
import com.hydrafit.app.core.domain.setup.SetupDisposition
import com.hydrafit.app.core.domain.setup.SetupStep
import com.hydrafit.app.core.domain.time.DayOfWeek
import com.hydrafit.app.core.domain.transfer.WorkoutCsvSource
import com.hydrafit.app.core.domain.transfer.WorkoutImportPartition
import com.hydrafit.app.core.domain.unit.DistanceUnit
import com.hydrafit.app.core.domain.unit.WeightUnit
import com.hydrafit.app.core.domain.workout.LoadKind
import com.hydrafit.app.core.domain.workout.NOTE_MAX_LENGTH
import com.hydrafit.app.core.domain.workout.WarmupAction
import com.hydrafit.app.core.domain.workout.WorkoutPrescriptionSnapshotJson
import com.hydrafit.app.core.domain.workout.WorkoutTimingProvenance

/**
 * Validates a whole payload before any write. Rejection is all-or-nothing: an unknown catalog id, a
 * duplicate identity (including a duplicate composite key), a dangling link, an illegal enum, a
 * non-finite number or an unsupported involvement encoding fails the whole file.
 * Catalog definitions/aliases are never imported, so a custom id may not occupy a seed identity and a
 * CAT-P7-named custom stays separate from its same-named seed.
 */
class BackupValidator(private val catalog: BackupCatalog) {

    private fun checkSupersets(entries: List<Pair<String, String?>>) {
        try {
            com.hydrafit.app.core.domain.routine.validateSupersets(
                entries.map { (id, encoded) ->
                    id to encoded?.let(com.hydrafit.app.core.domain.routine.SupersetJson::decode)
                }
            )
        } catch (_: IllegalArgumentException) {
            fail(BackupFailure.INVALID_VALUE)
        }
    }

    fun prepareForRestore(file: BackupFile): BackupFile =
        file.withNonConflictingEquipment(catalog.builtInEquipmentIds()).also { validate(it) }

    fun validate(file: BackupFile) {
        if (file.format != BACKUP_FORMAT || file.formatVersion !in SUPPORTED_FORMAT_VERSIONS) {
            fail(BackupFailure.UNSUPPORTED_VERSION)
        }
        if (file.formatVersion < EXERCISE_NOTES_FORMAT_VERSION && file.exerciseNotes.isNotEmpty()) {
            fail(BackupFailure.INVALID_VALUE)
        }
        if (file.formatVersion < SESSION_NOTES_FORMAT_VERSION && file.sessionNotes.isNotEmpty()) {
            fail(BackupFailure.INVALID_VALUE)
        }
        if (file.formatVersion < WARMUP_PREPARATION_OVERRIDE_FORMAT_VERSION &&
            file.warmupPreparationOverrides.isNotEmpty()
        ) {
            fail(BackupFailure.INVALID_VALUE)
        }
        if (file.formatVersion < GUIDED_TARGETS_FORMAT_VERSION &&
            file.occurrenceEntries.any { it.guidedTargets != null }
        ) {
            fail(BackupFailure.INVALID_VALUE)
        }
        // A slot progression policy does not exist before format 22, so its presence in an older file
        // is a signal the file is not what it claims rather than a rule to adopt. A policy that is
        // present must decode, so a corrupt rule is rejected before any write.
        val policies = file.routineEntries.map { it.progressionPolicy } +
            file.planEntries.map { it.progressionPolicy } +
            file.activationEntries.map { it.progressionPolicy } +
            file.occurrenceEntries.map { it.progressionPolicy }
        if (file.formatVersion < PROGRESSION_POLICY_FORMAT_VERSION && policies.any { it != null }) {
            fail(BackupFailure.INVALID_VALUE)
        }
        policies.filterNotNull().forEach { encoded ->
            if (runCatching { SlotProgressionPolicyJson.decode(encoded) }.isFailure) {
                fail(BackupFailure.INVALID_VALUE)
            }
        }
        // Ordered per-set targets arrive with format 23. A pre-23 file that carries them is not what
        // it claims, and a present list must decode so a corrupt prescription is rejected before any
        // write rather than becoming an approved plan.
        val orderedTargets = file.routineEntries.map { it.setTargets } +
            file.planEntries.map { it.setTargets } +
            file.activationEntries.map { it.setTargets } +
            file.occurrenceEntries.map { it.setTargets }
        if (file.formatVersion < SET_TARGETS_FORMAT_VERSION && orderedTargets.any { it != null }) {
            fail(BackupFailure.INVALID_VALUE)
        }
        file.routineEntries.forEach {
            checkSets(it.sets)
            checkOrderedTargets(it.sets, it.setTargets)
        }
        file.planEntries.forEach {
            checkSets(it.sets)
            checkOrderedTargets(it.sets, it.setTargets)
        }
        file.activationEntries.forEach {
            checkSets(it.sets)
            checkOrderedTargets(it.sets, it.setTargets)
        }
        file.occurrenceEntries.forEach {
            checkSets(it.sets)
            checkOrderedTargets(it.sets, it.setTargets)
        }
        val supersetValues = file.routineEntries.map { it.superset } +
            file.planEntries.map { it.superset } +
            file.activationEntries.map { it.superset } +
            file.occurrenceEntries.map { it.superset }
        if (file.formatVersion < SUPERSET_FORMAT_VERSION && supersetValues.any { it != null }) {
            fail(BackupFailure.INVALID_VALUE)
        }
        file.routineEntries.groupBy { it.workoutId }.values.forEach { entries ->
            checkSupersets(entries.sortedBy { it.position }.map { it.exerciseId to it.superset })
        }
        file.planEntries.groupBy { it.dayId }.values.forEach { entries ->
            checkSupersets(entries.sortedBy { it.position }.map { it.exerciseId to it.superset })
        }
        file.activationEntries.groupBy { it.workoutId }.values.forEach { entries ->
            checkSupersets(entries.sortedBy { it.position }.map { it.exerciseId to it.superset })
        }
        validateStations(file)
        file.occurrenceEntries.groupBy { it.occurrenceId }.values.forEach { entries ->
            checkSupersets(entries.sortedBy { it.position }.map { it.exerciseId to it.superset })
        }
        if (file.formatVersion < SETUP_FORMAT_VERSION &&
            (file.setup != BackupSetupRecord() || file.preferredWeekdays != null)
        ) {
            fail(BackupFailure.INVALID_VALUE)
        }
        if (file.formatVersion < REMINDER_FORMAT_VERSION && file.workoutReminders != null) {
            fail(BackupFailure.INVALID_VALUE)
        }
        // The rest-presentation opt-ins are part of the same format boundary. A pre-12 file that
        // carries either non-default value is rejected all-or-nothing rather than silently
        // normalized: the fields do not exist in that version, so their presence is a signal the
        // file is not what it claims. Missing or false fields remain the legacy "off" compatibility.
        if (file.formatVersion < REMINDER_FORMAT_VERSION &&
            file.trainingGuidance.restCountdownEnabled
        ) {
            fail(BackupFailure.INVALID_VALUE)
        }
        if (file.formatVersion < REMINDER_FORMAT_VERSION &&
            file.trainingGuidance.restCompletionSignalEnabled
        ) {
            fail(BackupFailure.INVALID_VALUE)
        }
        if (file.setup.version != SETUP_VERSION) fail(BackupFailure.INVALID_VALUE)
        enum(file.setup.disposition, SetupDisposition.entries)
        enum(file.setup.step, SetupStep.entries)
        file.preferredWeekdays?.let { weekdays ->
            if (weekdays.size !in 2..6 || weekdays.distinct().size != weekdays.size) {
                fail(BackupFailure.INVALID_VALUE)
            }
            weekdays.forEach { enum(it, DayOfWeek.entries) }
        }

        // Body weight is whole-replaced; a legacy file carrying either section is not what it claims.
        if (file.formatVersion < BODY_WEIGHT_FORMAT_VERSION &&
            (file.bodyWeightMeasurements.isNotEmpty() || file.bodyWeightGoalKg != null)
        ) {
            fail(BackupFailure.INVALID_VALUE)
        }
        val measurementDays = file.bodyWeightMeasurements.map { it.localEpochDay }
        if (measurementDays.distinct().size != measurementDays.size) {
            fail(BackupFailure.INVALID_VALUE)
        }
        file.bodyWeightMeasurements.forEach {
            if (!it.weightKg.isFinite() || it.weightKg <= 0.0) fail(BackupFailure.INVALID_VALUE)
        }
        file.bodyWeightGoalKg?.let {
            if (!it.isFinite() || it <= 0.0) fail(BackupFailure.INVALID_VALUE)
        }

        // Import provenance is whole-replaced, so a file from before format 15 that carries records is
        // not what it claims. Records name a source workout, not a session: an entry whose imported
        // session is absent stays valid, because that is exactly the deleted-history guard.
        if (file.formatVersion < IMPORT_PROVENANCE_FORMAT_VERSION &&
            file.importProvenance.isNotEmpty()
        ) {
            fail(BackupFailure.INVALID_VALUE)
        }
        file.importProvenance.forEach {
            enum(it.source, WorkoutCsvSource.entries)
            if (it.candidateKey.isEmpty() ||
                it.content.isEmpty() ||
                it.importedSessionId.isEmpty()
            ) {
                fail(BackupFailure.INVALID_VALUE)
            }
        }
        uniqueBy(file.importProvenance) { Triple(it.source, it.candidateKey, it.content) }

        // The bucket/partition ledger is whole-replaced too (format 16). It permits an imported
        // bucket to keep its exact approved split, including two sessions with identical content,
        // which the per-session provenance above cannot represent. Its links survive local deletion
        // for the same reason provenance does.
        if (file.formatVersion < IMPORT_BUCKET_FORMAT_VERSION &&
            file.importBuckets.isNotEmpty()
        ) {
            fail(BackupFailure.INVALID_VALUE)
        }
        file.importBuckets.forEach { bucket ->
            enum(bucket.source, WorkoutCsvSource.entries)
            if (bucket.candidateKey.isEmpty() ||
                bucket.content.isEmpty() ||
                bucket.partition.isEmpty() ||
                bucket.importedSessionIds.isEmpty() ||
                bucket.importedSessionIds.any { it.isEmpty() }
            ) {
                fail(BackupFailure.INVALID_VALUE)
            }
            if (bucket.importedSessionIds.distinct().size != bucket.importedSessionIds.size) {
                fail(BackupFailure.INVALID_VALUE)
            }
            // A manifest that cannot be read back, or whose session count disagrees with the links
            // restored beside it, would be reused as if it were the approved partition. Refuse it here
            // rather than let the import ledger carry a record it can never match again.
            val partition = WorkoutImportPartition.decode(bucket.partition)
                ?: fail(BackupFailure.INVALID_VALUE)
            if (partition.sessions.size != bucket.importedSessionIds.size) {
                fail(BackupFailure.INVALID_VALUE)
            }
        }
        uniqueBy(file.importBuckets) { it.source to it.candidateKey }

        val seedExerciseIds = catalog.seedExerciseIds()
        val builtInEquipmentIds = catalog.builtInEquipmentIds()

        val customIds = uniqueBy(file.customExercises) { it.id }
        customIds.forEach { id ->
            if (id in seedExerciseIds) fail(BackupFailure.UNKNOWN_CATALOG_ID)
        }

        val planIds = uniqueBy(file.plans) { it.id }
        val dayIds = uniqueBy(file.planDays) { it.id }
        uniqueBy(file.planEntries) { it.id }
        val planDaysById = file.planDays.associateBy { it.id }
        val planSlots = file.planEntries.mapNotNull { entry ->
            planDaysById[entry.dayId]?.let { day ->
                Triple(day.planId, day.dayIndex, entry.position)
            }
        }.toSet()
        val routineIds = uniqueBy(file.routines) { it.id }
        val routineWorkoutIds = uniqueBy(file.routineWorkouts) { it.id }
        uniqueBy(file.routineEntries) { it.id }
        val activationIds = uniqueBy(file.activations) { it.id }
        val activationWorkoutIds = uniqueBy(file.activationWorkouts) { it.id }
        val activationEntryIds = uniqueBy(file.activationEntries) { it.id }
        val occurrenceIds = uniqueBy(file.occurrences) { it.id }
        val occurrenceEntryIds = uniqueBy(file.occurrenceEntries) { it.id }
        val sessionIds = uniqueBy(file.workoutSessions) { it.id }
        uniqueBy(file.workoutSets) { it.id }
        validateClusters(file)
        validateCardioActivities(file)

        // Natural keys that must not repeat, because restore addresses rows by them.
        uniqueBy(file.equipment) { it.id }
        uniqueBy(file.exerciseOverrides) { it.exerciseId }
        uniqueBy(file.personalRecords) { it.exerciseId }
        uniqueBy(file.preferences) { it.exerciseId }
        uniqueBy(file.exclusions) { it.exerciseId }
        uniqueBy(file.restPreferences) { it.exerciseId }
        uniqueBy(file.volumeExplanations) { it.planId to it.muscle }
        uniqueBy(file.volumeExplanationStates) { it.planId }
        uniqueBy(file.planTargetExplanations) { Triple(it.planId, it.dayIndex, it.position) }
        uniqueBy(file.planTargetExplanationStates) { it.planId }
        uniqueBy(file.entryTargetExplanations) { it.entryKind to it.entryId }
        uniqueBy(file.exerciseNotes) { it.exerciseId }
        uniqueBy(file.sessionNotes) { it.sessionId }
        uniqueBy(file.warmupPreparationOverrides) { it.action }
        uniqueBy(file.selectedEquipment) { it }

        val customEquipmentIds = file.equipment.filter { !it.isBuiltIn }.map { it.id }.toSet()
        customEquipmentIds.forEach { id ->
            if (id in builtInEquipmentIds) fail(BackupFailure.UNKNOWN_CATALOG_ID)
        }
        file.equipment.filter { it.isBuiltIn }.forEach { row ->
            if (row.id !in builtInEquipmentIds) fail(BackupFailure.UNKNOWN_CATALOG_ID)
        }
        val knownEquipment = builtInEquipmentIds + customEquipmentIds
        validateEquipmentProfiles(file, knownEquipment)
        val knownExercises = seedExerciseIds + customIds
        val dedupeSeedKeys = catalog.dedupeSeedKeys()

        // Compatibility exceptions are exact application-owned historical profiles, not imported rules.
        uniqueBy(file.catalog.seedProfiles) { it.id }
        val receiverProfiles = catalog.seedProfiles()
        val previousProfiles = catalog.compatiblePreviousSeedProfiles()
        file.catalog.seedProfiles.forEach { exported ->
            val actual = receiverProfiles[exported.id] ?: fail(BackupFailure.CATALOG_MISMATCH)
            if (
                actual != exported.profile &&
                exported.profile !in previousProfiles[exported.id].orEmpty()
            ) {
                fail(BackupFailure.CATALOG_MISMATCH)
            }
        }

        val workoutToActivation = file.activationWorkouts.associate { it.id to it.activationId }
        val occurrenceEntryToOccurrence =
            file.occurrenceEntries.associate { it.id to it.occurrenceId }

        file.selectedEquipment.forEach { equipment(it, knownEquipment) }

        if (file.formatVersion >= 5 && file.restPreferences.count { it.exerciseId == null } != 1) {
            fail(BackupFailure.INVALID_VALUE)
        }
        file.restPreferences.forEach { preference ->
            if (preference.durationSeconds !in 1L..86_400L) fail(BackupFailure.INVALID_VALUE)
            preference.exerciseId?.let { exercise(it, knownExercises) }
        }
        file.workoutReminders?.let { reminders ->
            reminders.reminderMinuteOfDay?.let { minute ->
                if (minute !in MINUTE_OF_DAY_RANGE) fail(BackupFailure.INVALID_VALUE)
            }
            if (reminders.quietStartMinuteOfDay !in MINUTE_OF_DAY_RANGE ||
                reminders.quietEndMinuteOfDay !in MINUTE_OF_DAY_RANGE
            ) {
                fail(BackupFailure.INVALID_VALUE)
            }
        }

        file.customExercises.forEach {
            enum(it.movementPattern, MovementPattern.entries)
            enum(it.loadCapability, ExerciseLoadCapability.entries)
            equipment(it.requiredEquipment, knownEquipment)
            involvements(it.involvements)
            if (catalog.dedupeNameKey(it.name) in dedupeSeedKeys) {
                fail(BackupFailure.STARTUP_UNSTABLE)
            }
        }
        file.exerciseOverrides.forEach {
            it.movementPattern?.let { value -> enum(value, MovementPattern.entries) }
            it.loadCapability?.let { value -> enum(value, ExerciseLoadCapability.entries) }
            it.requiredEquipment?.let { value -> equipment(value, knownEquipment) }
            exercise(it.exerciseId, knownExercises)
            involvements(it.involvements)
        }
        file.equipment.forEach { it.maxWeightKg?.let { value -> finite(value) } }

        file.workoutSets.forEach {
            exercise(it.exerciseId, knownExercises)
            enum(it.loadKind, LoadKind.entries)
            enum(it.timingProvenance, WorkoutTimingProvenance.entries)
            // A recorded target does not exist before format 21, so its presence in an older file is
            // a signal the file is not what it claims rather than a value to reinterpret.
            if (file.formatVersion < PRESCRIPTION_SNAPSHOT_FORMAT_VERSION &&
                it.prescriptionSnapshot != null
            ) {
                fail(BackupFailure.INVALID_VALUE)
            }
            it.prescriptionSnapshot?.let { encoded ->
                prescriptionSnapshot(encoded, it, file.formatVersion)
            }
            // A set is measured by positive reps or positive whole seconds, never both and never
            // neither. A duration in a format that predates the field is rejected instead of being
            // reinterpreted as a rep count.
            if (file.formatVersion < WORKOUT_SET_METRICS_FORMAT_VERSION &&
                it.durationSeconds != null
            ) {
                fail(BackupFailure.INVALID_VALUE)
            }
            if (file.formatVersion < DISTANCE_FORMAT_VERSION && it.distanceMeters != null) {
                fail(BackupFailure.INVALID_VALUE)
            }
            if (file.formatVersion < FORCE_FORMAT_VERSION &&
                (
                    it.forceNewtons != null ||
                        it.deviceName != null ||
                        it.deviceRatingKg != null
                    )
            ) {
                fail(BackupFailure.INVALID_VALUE)
            }
            val hasReps = it.reps != null && it.reps > 0
            val hasDuration = it.durationSeconds != null && it.durationSeconds > 0
            val hasDistance = it.distanceMeters != null && it.distanceMeters > 0
            val hasForce =
                it.forceNewtons != null && it.forceNewtons.isFinite() && it.forceNewtons > 0
            if (listOf(hasReps, hasDuration, hasDistance, hasForce).count { it } != 1) {
                fail(BackupFailure.INVALID_VALUE)
            }
            if (it.reps != null && it.reps <= 0) fail(BackupFailure.INVALID_VALUE)
            it.durationSeconds?.let { seconds ->
                if (seconds <= 0) fail(BackupFailure.INVALID_VALUE)
            }
            it.distanceMeters?.let { meters ->
                // Performed work is unbounded by design: the app logs any positive value (a long
                // imported ride included), so restore must accept what the writers accepted rather
                // than making a backup this build wrote unrestorable. Prescription caps stay on
                // prescriptions; physical plausibility is not the backup's judgement.
                if (meters <= 0) fail(BackupFailure.INVALID_VALUE)
            }
            it.forceNewtons?.let { newtons ->
                if (!newtons.isFinite() || newtons <= 0.0) {
                    fail(BackupFailure.INVALID_VALUE)
                }
                // A force set is load-free; a rating is identity, never converted into a force.
                if (it.weightKg != null) fail(BackupFailure.INVALID_VALUE)
            }
            if ((it.deviceName != null || it.deviceRatingKg != null) && it.forceNewtons == null) {
                // A device identity only describes a force set.
                fail(BackupFailure.INVALID_VALUE)
            }
            if (it.deviceRatingKg != null && it.deviceName == null) {
                fail(BackupFailure.INVALID_VALUE)
            }
            it.deviceName?.let { name -> if (name.isBlank()) fail(BackupFailure.INVALID_VALUE) }
            it.deviceRatingKg?.let { rating ->
                if (!rating.isFinite() || rating <= 0.0) fail(BackupFailure.INVALID_VALUE)
            }
            if ((it.startedAtElapsedMillis == null) != (it.completedAtElapsedMillis == null)) {
                fail(BackupFailure.INVALID_VALUE)
            }
            it.startedAtElapsedMillis?.let { startedAt ->
                if (startedAt < 0L || it.completedAtElapsedMillis!! < startedAt) {
                    fail(BackupFailure.INVALID_VALUE)
                }
            }
            it.weightKg?.let { value -> finite(value) }
            it.occurrenceId?.let { id -> reference(id, occurrenceIds) }
            it.occurrenceEntryId?.let { id -> reference(id, occurrenceEntryIds) }
            it.sessionId?.let { id -> reference(id, sessionIds) }
            if (it.sessionId == null) fail(BackupFailure.STARTUP_UNSTABLE)
            involvements(it.involvements)
            if (it.occurrenceId != null &&
                it.occurrenceEntryId != null &&
                occurrenceEntryToOccurrence[it.occurrenceEntryId] != it.occurrenceId
            ) {
                fail(BackupFailure.INVALID_REFERENCE)
            }
        }
        file.workoutSessions.forEach {
            it.occurrenceId?.let { id -> reference(id, occurrenceIds) }
        }

        file.planDays.forEach { day ->
            reference(day.planId, planIds)
            enum(day.focus, SplitFocus.entries)
        }
        file.planEntries.forEach { entry ->
            reference(entry.dayId, dayIds)
            exercise(entry.exerciseId, knownExercises)
            enum(entry.movementPattern, MovementPattern.entries)
            enum(entry.loadCapability, ExerciseLoadCapability.entries)
            enum(entry.loadKind, LoadKind.entries)
            prescriptionMetric(
                file.formatVersion,
                entry.reps,
                entry.durationSeconds,
                entry.distanceMeters,
                entry.forceNewtons,
                PLAN_ENTRY_DURATION_FORMAT_VERSION,
                entry.suggestedWeightKg
            )
            entry.suggestedWeightKg?.let { value -> finite(value) }
        }
        file.volumeExplanations.forEach {
            reference(it.planId, planIds)
            enum(it.muscle, MuscleGroup.entries)
            enum(it.attribution, PlanAttribution.entries)
            finite(it.estimatedOtherInvolvementCredits)
        }
        file.volumeExplanationStates.forEach {
            reference(it.planId, planIds)
            enum(it.status, VolumeExplanationStatus.entries)
        }
        val targetReasonPlans = file.planTargetExplanationStates.map { it.planId }.toSet()
        if (file.planTargetExplanations.any { it.planId !in targetReasonPlans }) {
            // A slot reason without its plan-level context would restore an inconsistent plan.
            fail(BackupFailure.INVALID_REFERENCE)
        }
        file.planTargetExplanations.forEach {
            reference(it.planId, planIds)
            if (Triple(it.planId, it.dayIndex, it.position) !in planSlots) {
                fail(BackupFailure.INVALID_REFERENCE)
            }
            if (it.explanationVersion != FrozenPlanExplanation.EXPLANATION_VERSION) {
                fail(BackupFailure.INVALID_VALUE)
            }
            enum(it.baselineSource, LoadBaselineSource.entries)
            enum(it.progressionOutcome, ProgressionOutcome.entries)
            enum(it.setFatigueEffect, FatigueSetEffect.entries)
            enum(it.unavailableReason, LoadUnavailableReason.entries)
            listOf(
                it.baselineRecentEstimateKg,
                it.baselineManualFloorKg,
                it.baselineKg,
                it.progressionDeltaKg,
                it.progressionRoundToKg,
                it.conversionIntensityFraction,
                it.conversionDeloadIntensityScale,
                it.conversionRoundToKg,
                it.conversionUncappedWorkingKg,
                it.conversionEquipmentCeilingKg,
                it.aiProposedKg,
                it.aiDeloadIntensityScale,
                it.aiProgressionBoundKg,
                it.aiEquipmentCeilingKg,
                it.setDeloadVolumeScale
            ).forEach { value -> value?.let { finite(it) } }
        }
        file.planTargetExplanationStates.forEach {
            reference(it.planId, planIds)
            if (it.explanationVersion != FrozenPlanExplanation.EXPLANATION_VERSION) {
                fail(BackupFailure.INVALID_VALUE)
            }
            enum(it.attribution, PlanAttribution.entries)
            finite(it.deloadVolumeScale)
            finite(it.deloadIntensityScale)
        }
        file.entryTargetExplanations.forEach {
            if (it.explanationVersion != FrozenPlanExplanation.EXPLANATION_VERSION) {
                fail(BackupFailure.INVALID_VALUE)
            }
            when (it.entryKind) {
                ENTRY_KIND_ACTIVATION -> reference(it.entryId, activationEntryIds)
                ENTRY_KIND_OCCURRENCE -> reference(it.entryId, occurrenceEntryIds)
                else -> fail(BackupFailure.INVALID_VALUE)
            }
            enum(it.baselineSource, LoadBaselineSource.entries)
            enum(it.progressionOutcome, ProgressionOutcome.entries)
            enum(it.setFatigueEffect, FatigueSetEffect.entries)
            enum(it.unavailableReason, LoadUnavailableReason.entries)
            listOf(
                it.baselineRecentEstimateKg,
                it.baselineManualFloorKg,
                it.baselineKg,
                it.progressionDeltaKg,
                it.progressionRoundToKg,
                it.conversionIntensityFraction,
                it.conversionDeloadIntensityScale,
                it.conversionRoundToKg,
                it.conversionUncappedWorkingKg,
                it.conversionEquipmentCeilingKg,
                it.aiProposedKg,
                it.aiDeloadIntensityScale,
                it.aiProgressionBoundKg,
                it.aiEquipmentCeilingKg,
                it.setDeloadVolumeScale
            ).forEach { value -> value?.let { finite(it) } }
        }

        file.routineWorkouts.forEach {
            reference(it.templateId, routineIds)
            it.focus?.let { value -> enum(value, SplitFocus.entries) }
        }
        file.routineEntries.forEach { entry ->
            reference(entry.workoutId, routineWorkoutIds)
            exercise(entry.exerciseId, knownExercises)
            enum(entry.loadKind, LoadKind.entries)
            prescriptionMetric(
                file.formatVersion,
                entry.reps,
                entry.durationSeconds,
                entry.distanceMeters,
                entry.forceNewtons,
                weightKg = entry.weightKg
            )
            entry.weightKg?.let { value -> finite(value) }
        }
        file.activations.forEach {
            enum(it.mode, ScheduleMode.entries)
            enum(it.status, ActivationStatus.entries)
        }
        file.activationWorkouts.forEach {
            reference(it.activationId, activationIds)
            it.focus?.let { value -> enum(value, SplitFocus.entries) }
        }
        file.activationEntries.forEach { entry ->
            reference(entry.workoutId, activationWorkoutIds)
            exercise(entry.exerciseId, knownExercises)
            enum(entry.movementPattern, MovementPattern.entries)
            enum(entry.loadCapability, ExerciseLoadCapability.entries)
            enum(entry.loadKind, LoadKind.entries)
            equipment(entry.requiredEquipment, knownEquipment)
            prescriptionMetric(
                file.formatVersion,
                entry.reps,
                entry.durationSeconds,
                entry.distanceMeters,
                entry.forceNewtons,
                weightKg = entry.weightKg
            )
            entry.weightKg?.let { value -> finite(value) }
            involvements(entry.involvements)
        }
        file.occurrences.forEach {
            reference(it.activationId, activationIds)
            reference(it.activationWorkoutId, activationWorkoutIds)
            if (workoutToActivation[it.activationWorkoutId] != it.activationId) {
                fail(BackupFailure.INVALID_REFERENCE)
            }
            enum(it.status, OccurrenceStatus.entries)
        }
        file.occurrenceEntries.forEach { entry ->
            reference(entry.occurrenceId, occurrenceIds)
            entry.sourceActivationEntryId?.let { id -> reference(id, activationEntryIds) }
            exercise(entry.exerciseId, knownExercises)
            enum(entry.movementPattern, MovementPattern.entries)
            enum(entry.loadCapability, ExerciseLoadCapability.entries)
            enum(entry.loadKind, LoadKind.entries)
            enum(entry.remainingDisposition, RemainingDisposition.entries)
            equipment(entry.requiredEquipment, knownEquipment)
            prescriptionMetric(
                file.formatVersion,
                entry.reps,
                entry.durationSeconds,
                entry.distanceMeters,
                entry.forceNewtons,
                weightKg = entry.weightKg
            )
            entry.weightKg?.let { value -> finite(value) }
            involvements(entry.involvements)
            entry.guidedTargets?.let { encoded ->
                try {
                    GuidedWorkoutTargets.decode(
                        encoded,
                        OccurrenceEntry(
                            id = entry.id,
                            sourceActivationEntryId = entry.sourceActivationEntryId,
                            position = entry.position,
                            exerciseId = entry.exerciseId,
                            exerciseName = entry.exerciseName,
                            movementPattern = MovementPattern.valueOf(entry.movementPattern),
                            requiredEquipment = entry.requiredEquipment.split(
                                ','
                            ).filter(String::isNotEmpty)
                                .map(::EquipmentTag).toSet(),
                            involvements = null,
                            isUnilateral = entry.isUnilateral,
                            sets = entry.sets,
                            reps = entry.reps,
                            durationSeconds = entry.durationSeconds,
                            weightKg = entry.weightKg,
                            loadCapability = ExerciseLoadCapability.valueOf(entry.loadCapability),
                            loadKind = LoadKind.valueOf(entry.loadKind),
                            progressionPolicy = entry.progressionPolicy?.let(
                                SlotProgressionPolicyJson::decode
                            ),
                            setTargets = entry.setTargets?.let(SlotSetTargetsJson::decode),
                            cluster = entry.cluster?.let(ClusterPrescriptionJson::decode),
                            distanceMeters = entry.distanceMeters,
                            forceNewtons = entry.forceNewtons
                        )
                    )
                } catch (_: IllegalArgumentException) {
                    fail(BackupFailure.INVALID_VALUE)
                }
            }
        }
        file.scheduleState?.let { state ->
            state.activeActivationId?.let { id -> reference(id, activationIds) }
            state.selectedOccurrenceId?.let { id -> reference(id, occurrenceIds) }
        }

        file.personalRecords.forEach {
            exercise(it.exerciseId, knownExercises)
            enum(it.loadKind, LoadKind.entries)
            finite(it.weightKg)
        }
        file.preferences.forEach {
            exercise(it.exerciseId, knownExercises)
            enum(it.preference, ExercisePreference.entries)
        }
        file.exclusions.forEach { exercise(it.exerciseId, knownExercises) }
        file.exerciseNotes.forEach {
            exercise(it.exerciseId, knownExercises)
            if (it.note.length > NOTE_MAX_LENGTH) fail(BackupFailure.INVALID_VALUE)
        }
        file.sessionNotes.forEach {
            reference(it.sessionId, sessionIds)
            if (it.note.length > NOTE_MAX_LENGTH) fail(BackupFailure.INVALID_VALUE)
        }
        file.warmupPreparationOverrides.forEach {
            // An unknown action name is rejected rather than silently dropped, and the measure must be
            // exactly one positive value, mirroring every other prescription slot.
            enum(it.action, WarmupAction.entries)
            prescriptionMetric(
                file.formatVersion,
                it.reps,
                it.durationSeconds,
                null,
                durationFormatVersion = WARMUP_PREPARATION_OVERRIDE_FORMAT_VERSION
            )
        }

        file.settings?.let { settings ->
            enum(settings.engineId, PlannerEngineId.entries)
            enum(settings.trainingGoal, TrainingGoal.entries)
            enum(settings.weightUnit, WeightUnit.entries)
            if (file.formatVersion < DISTANCE_FORMAT_VERSION &&
                settings.distanceUnit != "METERS"
            ) {
                fail(BackupFailure.INVALID_VALUE)
            }
            enum(settings.distanceUnit, DistanceUnit.entries)
        }
    }

    private fun <T, K> uniqueBy(items: List<T>, key: (T) -> K): Set<K> {
        val seen = mutableSetOf<K>()
        items.forEach { if (!seen.add(key(it))) fail(BackupFailure.DUPLICATE_ID) }
        return seen
    }

    private fun exercise(id: String, known: Set<String>) {
        if (id !in known) fail(BackupFailure.UNKNOWN_CATALOG_ID)
    }

    private fun equipment(csv: String, known: Set<String>) {
        csv.split(',')
            .filter { it.isNotEmpty() }
            .forEach { token -> if (token !in known) fail(BackupFailure.UNKNOWN_CATALOG_ID) }
    }

    /**
     * Rejects an involvement string whose tokens are not known muscles (or the pre-MUS-P1 broad names
     * still present in historical snapshots) or whose weights are missing or non-finite. `null` and
     * `""` are both valid and distinct: they mean "not set" and "explicitly cleared".
     */
    private fun involvements(csv: String?) {
        if (csv.isNullOrEmpty()) return
        csv.split(',').forEach { entry ->
            val parts = entry.split(':')
            if (parts.size != 2) fail(BackupFailure.INVALID_VALUE)
            if (parts[0] !in muscleTokens) fail(BackupFailure.INVALID_VALUE)
            val weight = parts[1].toDoubleOrNull()
            if (weight == null || !weight.isFinite()) fail(BackupFailure.INVALID_VALUE)
        }
    }

    private fun reference(id: Long, known: Set<Long>) {
        if (id !in known) fail(BackupFailure.INVALID_REFERENCE)
    }

    private fun reference(id: String, known: Set<String>) {
        if (id !in known) fail(BackupFailure.INVALID_REFERENCE)
    }

    private fun finite(value: Double) {
        if (!value.isFinite()) fail(BackupFailure.INVALID_VALUE)
    }

    /**
     * A prescription slot is measured by positive reps, positive whole seconds, positive whole
     * metres or positive measured newtons, exactly one and never more. A duration in a format that
     * predates the field is rejected instead of being reinterpreted as a rep count.
     * [durationFormatVersion] is the first format that carries the duration for this record family,
     * since a timed accepted-plan slot arrived one format later than a timed routine/frozen slot.
     * [weightKg] is the slot's recorded numeric load; a force slot is load-free, so carrying one is
     * rejected here exactly as it is for a performed force set.
     */
    private fun prescriptionMetric(
        version: Int,
        reps: Int?,
        durationSeconds: Int?,
        distanceMeters: Int?,
        forceNewtons: Double? = null,
        durationFormatVersion: Int = PRESCRIPTION_DURATION_FORMAT_VERSION,
        weightKg: Double? = null
    ) {
        if (version < durationFormatVersion && durationSeconds != null) {
            fail(BackupFailure.INVALID_VALUE)
        }
        if (version < DISTANCE_FORMAT_VERSION && distanceMeters != null) {
            fail(BackupFailure.INVALID_VALUE)
        }
        if (version < FORCE_FORMAT_VERSION && forceNewtons != null) {
            fail(BackupFailure.INVALID_VALUE)
        }
        val hasReps = reps != null && reps > 0
        val hasDuration = durationSeconds != null && durationSeconds > 0
        val hasDistance = distanceMeters != null && distanceMeters > 0
        val hasForce = forceNewtons != null && forceNewtons.isFinite() && forceNewtons > 0
        if (listOf(hasReps, hasDuration, hasDistance, hasForce).count { it } != 1) {
            fail(BackupFailure.INVALID_VALUE)
        }
        // A force slot is load-free: its device rating is identity, never a lifted mass.
        if (hasForce && weightKg != null) fail(BackupFailure.INVALID_VALUE)
        if (reps != null &&
            (reps < PrescriptionBounds.MIN_REPS || reps > PrescriptionBounds.MAX_REPS)
        ) {
            fail(BackupFailure.INVALID_VALUE)
        }
        durationSeconds?.let { if (it <= 0) fail(BackupFailure.INVALID_VALUE) }
        distanceMeters?.let {
            if (it <= 0 || it > PrescriptionBounds.MAX_DISTANCE_METERS) {
                fail(BackupFailure.INVALID_VALUE)
            }
        }
        forceNewtons?.let {
            if (!it.isFinite() ||
                it < PrescriptionBounds.MIN_FORCE_NEWTONS ||
                it > PrescriptionBounds.MAX_FORCE_NEWTONS
            ) {
                fail(BackupFailure.INVALID_VALUE)
            }
        }
    }

    /**
     * A recorded target must decode, must belong to the same exercise and load meaning as the set it
     * is attached to, and must not contradict the set's own measurement.
     *
     * A non-reps slot carrying ordered targets is tolerated here on purpose: released 0.10.x builds
     * could persist that shape, and restore must accept a backup its own supported version wrote.
     * The targets are inert at logging time, and the strict rule lives where a new shape is created.
     */
    private fun checkSets(sets: Int) {
        if (sets !in PrescriptionBounds.MIN_SETS..PrescriptionBounds.MAX_SETS) {
            fail(BackupFailure.INVALID_VALUE)
        }
    }

    private fun checkOrderedTargets(sets: Int, encoded: String?) {
        if (encoded == null) return
        val targets = runCatching { SlotSetTargetsJson.decode(encoded) }.getOrNull()
            ?: fail(BackupFailure.INVALID_VALUE)
        // One target per prescribed set: a mismatch would address the wrong slot on restore.
        if (targets.sets != sets) fail(BackupFailure.INVALID_VALUE)
    }

    private fun prescriptionSnapshot(
        encoded: String,
        set: BackupWorkoutSetRecord,
        formatVersion: Int
    ) {
        val snapshot = try {
            WorkoutPrescriptionSnapshotJson.decode(encoded)
        } catch (_: IllegalArgumentException) {
            fail(BackupFailure.INVALID_VALUE)
        }
        // A policy on a recorded target is a format-2 target; a file that predates format 22 cannot
        // legitimately carry one.
        if (formatVersion < PROGRESSION_POLICY_FORMAT_VERSION &&
            snapshot.progressionPolicy != null
        ) {
            fail(BackupFailure.INVALID_VALUE)
        }
        // A slot index or a prescribed RIR belongs to a format-3 target.
        if (formatVersion < SET_TARGETS_FORMAT_VERSION &&
            (snapshot.setIndex != null || snapshot.targetRir != null)
        ) {
            fail(BackupFailure.INVALID_VALUE)
        }
        if (formatVersion < DISTANCE_FORMAT_VERSION && snapshot.distanceMeters != null) {
            fail(BackupFailure.INVALID_VALUE)
        }
        if (formatVersion < FORCE_FORMAT_VERSION && snapshot.forceNewtons != null) {
            fail(BackupFailure.INVALID_VALUE)
        }
        if (snapshot.exerciseId != set.exerciseId) fail(BackupFailure.INVALID_REFERENCE)
        if (snapshot.loadKind.name != set.loadKind) fail(BackupFailure.INVALID_VALUE)
        // The recorded target is the prescription and the set is the performed work, so their values
        // legitimately differ (a missed rep, a shortened timed set, a corrected set). Only the
        // measurement kind must agree: recording a rep target against distance work, or vice versa,
        // would make the exposure unjudgeable rather than merely different.
        if ((snapshot.reps != null) != (set.reps != null) ||
            (snapshot.durationSeconds != null) != (set.durationSeconds != null) ||
            (snapshot.distanceMeters != null) != (set.distanceMeters != null) ||
            (snapshot.forceNewtons != null) != (set.forceNewtons != null)
        ) {
            fail(BackupFailure.INVALID_VALUE)
        }
        snapshot.weightKg?.let { value -> finite(value) }
        if (snapshot.forceNewtons != null && snapshot.weightKg != null) {
            fail(BackupFailure.INVALID_VALUE)
        }
    }

    /**
     * A performed or prescribed cluster is a format-28 value. A pre-28 file that carries any cluster
     * value is not what it claims, so the whole file is rejected rather than the cluster being
     * silently dropped: an older reader would otherwise restore ordinary work with lost segments.
     */
    private fun validateClusters(file: BackupFile) {
        val hasEntryCluster = file.routineEntries.any { it.cluster != null } ||
            file.planEntries.any { it.cluster != null } ||
            file.activationEntries.any { it.cluster != null } ||
            file.occurrenceEntries.any { it.cluster != null }
        val hasSetCluster = file.workoutSets.any {
            it.clusterKind != null ||
                it.clusterPlannedSegments != null ||
                it.clusterPerformedSegments != null
        }
        if (file.formatVersion < CLUSTER_FORMAT_VERSION &&
            (hasEntryCluster || hasSetCluster || file.workoutClusterSegments.isNotEmpty())
        ) {
            fail(BackupFailure.INVALID_VALUE)
        }

        // A prescribed cluster must decode (including its drop-set/rest-pause load shape), and the
        // grandchild rule applies to a restored file exactly as it does to an authored routine: a
        // cluster prescribes rep-based external-load work only.
        file.routineEntries.forEach {
            checkEntryCluster(
                it.cluster,
                it.reps,
                it.durationSeconds,
                it.distanceMeters,
                it.forceNewtons,
                it.loadKind
            )
        }
        file.planEntries.forEach {
            checkEntryCluster(
                it.cluster,
                it.reps,
                it.durationSeconds,
                it.distanceMeters,
                it.forceNewtons,
                it.loadKind
            )
        }
        file.activationEntries.forEach {
            checkEntryCluster(
                it.cluster,
                it.reps,
                it.durationSeconds,
                it.distanceMeters,
                it.forceNewtons,
                it.loadKind
            )
        }
        file.occurrenceEntries.forEach {
            checkEntryCluster(
                it.cluster,
                it.reps,
                it.durationSeconds,
                it.distanceMeters,
                it.forceNewtons,
                it.loadKind
            )
        }

        // A parent set's three cluster fields are one identity: all present or all absent. The
        // performed count is what the segment rows must match, so it is bounded by the prescription.
        val performedBySet = mutableMapOf<Long, Int>()
        file.workoutSets.forEach { set ->
            val anyCluster = set.clusterKind != null ||
                set.clusterPlannedSegments != null ||
                set.clusterPerformedSegments != null
            if (!anyCluster) return@forEach
            val kind = set.clusterKind ?: fail(BackupFailure.INVALID_VALUE)
            enum(kind, ClusterKind.entries)
            val planned = set.clusterPlannedSegments ?: fail(BackupFailure.INVALID_VALUE)
            val performed = set.clusterPerformedSegments ?: fail(BackupFailure.INVALID_VALUE)
            if (planned !in ClusterPrescription.MIN_SEGMENTS..ClusterPrescription.MAX_SEGMENTS) {
                fail(BackupFailure.INVALID_VALUE)
            }
            if (performed !in 1..planned) fail(BackupFailure.INVALID_VALUE)
            performedBySet[set.id] = performed
        }

        // A segment row belongs to exactly one parent position: a duplicate position, a parent that
        // is not a cluster, and a value outside the performed contract are all corrupt files.
        uniqueBy(file.workoutClusterSegments) { it.setId to it.position }
        file.workoutClusterSegments.forEach { segment ->
            if (segment.setId !in performedBySet) fail(BackupFailure.INVALID_REFERENCE)
            if (segment.reps <= 0) fail(BackupFailure.INVALID_VALUE)
            if (!segment.weightKg.isFinite() || segment.weightKg <= 0.0) {
                fail(BackupFailure.INVALID_VALUE)
            }
            if (segment.rir != null && segment.rir !in SetTarget.MIN_RIR..SetTarget.MAX_RIR) {
                fail(BackupFailure.INVALID_VALUE)
            }
        }
        // The parent's own values are position 0, so a performed cluster records exactly 1..n-1.
        val positionsBySet = file.workoutClusterSegments.groupBy { it.setId }
        performedBySet.forEach { (setId, performed) ->
            val positions = positionsBySet[setId].orEmpty().map { it.position }.sorted()
            if (positions != (1 until performed).toList()) fail(BackupFailure.INVALID_VALUE)
        }
    }

    /**
     * A manual cardio activity is a format-29 value. A pre-29 file that carries any is not what it
     * claims, so the whole file is rejected rather than the section being silently dropped: an older
     * reader would otherwise restore an install with recorded activity missing.
     *
     * Each record is rebuilt as the domain value so the bounds live in one place, which rejects a
     * blank or over-long identity, a non-positive start time, an out-of-range duration, distance or
     * note. The type must be a known activity kind, and no identity may repeat inside the file
     * because restore addresses a cardio row by it.
     */
    private fun validateCardioActivities(file: BackupFile) {
        if (file.formatVersion < CARDIO_FORMAT_VERSION) {
            if (file.cardioActivities.isNotEmpty()) fail(BackupFailure.INVALID_VALUE)
            return
        }
        uniqueBy(file.cardioActivities) { it.identity }
        file.cardioActivities.forEach { record ->
            enum(record.type, CardioActivityType.entries)
            try {
                CardioActivity(
                    identity = record.identity,
                    type = CardioActivityType.valueOf(record.type),
                    startedAtMillis = record.startedAtMillis,
                    durationSeconds = record.durationSeconds,
                    distanceMeters = record.distanceMeters,
                    note = record.note
                ).requireValid()
            } catch (_: IllegalArgumentException) {
                fail(BackupFailure.INVALID_VALUE)
            }
        }
    }

    private fun checkEntryCluster(
        encoded: String?,
        reps: Int?,
        durationSeconds: Int?,
        distanceMeters: Int?,
        forceNewtons: Double?,
        loadKind: String
    ) {
        if (encoded == null) return
        if (runCatching { ClusterPrescriptionJson.decode(encoded) }.isFailure) {
            fail(BackupFailure.INVALID_VALUE)
        }
        if (reps == null ||
            durationSeconds != null ||
            distanceMeters != null ||
            forceNewtons != null ||
            loadKind != LoadKind.EXTERNAL.name
        ) {
            fail(BackupFailure.INVALID_VALUE)
        }
    }

    private fun validateStations(file: BackupFile) {
        val hasSetAttribution = file.workoutSets.any {
            it.stationId != null || it.stationName != null || it.stationLoadBasis != null
        }
        if (file.formatVersion < EQUIPMENT_STATION_FORMAT_VERSION) {
            if (file.equipmentStations.isNotEmpty() || hasSetAttribution) {
                fail(BackupFailure.INVALID_VALUE)
            }
            return
        }
        uniqueBy(file.equipmentStations) { it.id }
        val profileIds = file.equipmentProfiles.mapTo(mutableSetOf()) { it.id }
        val equipmentIds = file.equipment.mapTo(mutableSetOf()) { it.id }
        file.equipmentStations.forEach { station ->
            if (station.id <= 0L ||
                station.profileId !in profileIds ||
                station.equipmentId !in equipmentIds
            ) {
                fail(BackupFailure.INVALID_REFERENCE)
            }
            try {
                EquipmentStation(
                    id = station.id,
                    profileId = station.profileId,
                    equipmentId = EquipmentTag(station.equipmentId),
                    name = station.name,
                    loadBasis = StationLoadBasis.fromStored(station.loadBasis)
                        ?: fail(BackupFailure.INVALID_VALUE),
                    minWeightKg = station.minWeightKg,
                    maxWeightKg = station.maxWeightKg,
                    incrementKg = station.incrementKg,
                    retired = station.retired
                )
            } catch (_: IllegalArgumentException) {
                fail(BackupFailure.INVALID_VALUE)
            }
        }
        file.equipmentStations.filterNot { it.retired }
            .groupBy { it.profileId to it.equipmentId }
            .values
            .forEach { sameEquipment ->
                val names = sameEquipment.map { it.name.lowercase() }
                if (names.distinct().size != names.size) fail(BackupFailure.INVALID_VALUE)
            }
        val stationIds = file.equipmentStations.mapTo(mutableSetOf()) { it.id }
        file.workoutSets.forEach { set ->
            val id = set.stationId
            val name = set.stationName
            val basis = set.stationLoadBasis
            if (id == null && name == null && basis == null) return@forEach
            if (id == null || name == null || basis == null) fail(BackupFailure.INVALID_VALUE)
            val decoded = StationLoadBasis.fromStored(basis)
                ?: fail(BackupFailure.INVALID_VALUE)
            if (id > 0L && id !in stationIds) fail(BackupFailure.INVALID_REFERENCE)
            try {
                com.hydrafit.app.core.domain.equipment.StationAttribution(id, name, decoded)
            } catch (_: IllegalArgumentException) {
                fail(BackupFailure.INVALID_VALUE)
            }
        }
    }

    private fun <E : Enum<E>> enum(value: String?, values: List<E>) {
        if (value != null && values.none { it.name == value }) fail(BackupFailure.INVALID_VALUE)
    }

    private fun fail(failure: BackupFailure): Nothing = throw BackupException(failure)

    private companion object {
        val SUPPORTED_FORMAT_VERSIONS = 1..BACKUP_FORMAT_VERSION

        const val ENTRY_KIND_ACTIVATION = "ACTIVATION"
        const val ENTRY_KIND_OCCURRENCE = "OCCURRENCE"

        /** A local time of day is minutes past midnight. */
        val MINUTE_OF_DAY_RANGE = 0..1439

        /** Muscle names accepted in an involvement snapshot, including the legacy broad names. */
        val muscleTokens: Set<String> =
            MuscleGroup.entries.map { it.name }.toSet() +
                setOf("CHEST", "BACK", "SHOULDERS", "CORE")
    }
}
