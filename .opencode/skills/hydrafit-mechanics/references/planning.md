# Planning mechanics

Readable overviews of the two engines, kept in step with the code: `docs/planner-deterministic.md` (selection,
ranking, arm volume, loads, fatigue use) and `docs/planner-groq-prompts.md` (the prompt, schema, sanitizer and
failure mapping). Update them with any change to those mechanics.

User-authored routines, frozen activation/occurrence slots and accepted-plan slots support
exclusive reps, whole seconds or whole metres. Generation otherwise prescribes the engine's own rep
scheme, with one app-owned exception: `ExerciseMeasureDefaults` maps built-in exercise ids to a
preferred measure, and Plank is generated as 30 seconds — an approved product default, not a
physiological claim. Both the deterministic engine and the model sanitizer replace reps with that
duration, keep no load and fabricate no ordered rep targets; every other exercise stays rep-based.
The preference is domain metadata, not a schema column, backup field or user setting, and stored rep
values are never converted. Apart from that generated measurement, an accepted-plan slot's seconds or metres
are the user's own measure edit, made in SplitBuilder's per-slot measure action (Reps/Seconds/
Distance plus a value; a distance is entered in the selected display unit and stored as whole metres;
invalid input writes nothing). A draft edit is state-only and carries into acceptance; an
accepted-plan edit persists in place like a swap and keeps the plan's id and acceptance time. Swap
and occurrence replacement adopt the candidate's natural measure: a built-in timed exercise takes
the app's timed default (30 seconds, no load, no rep policy/targets), while every other candidate is
counted reps (a rep slot keeps its reps and policy; a former timed/distance/force slot gets the
candidate's goal-range starting reps and policy). Plan-to-routine conversion carries the measure,
and Regenerate produces a fresh plan applying the current preferred measure, so a user-set duration
or distance is not preserved across regeneration. A timed or distance slot is skipped by rep-based load progression
rather than counted as zero reps, and performed timed/distance sets do not enter rep-derived fatigue
or load inputs; a distance slot keeps its own load separate from the distance. Informational
soreness/exhaustion storage is deferred; do not infer that the existing fatigue-based skip/reduce
behavior consumes user reports.

Editing an unstarted occurrence matches existing prescription metadata by exercise id only when that
id occurs once. If an occurrence contains duplicate exercise entries, the editor rejects the request
without writing rather than guessing which `progressionPolicy`, ordered `setTargets`, or cluster
belongs to the edited slot. A future stable-entry-identity editing contract is deferred; no heuristic
mapping is applied. A unique compatible clustered entry continues to preserve its recorded cluster.

## Curated planner superset pairing (0.10.3)

`PlanRequest.plannerSupersetPreference` is null by default; a non-null
`PlannerSupersetPreference(transitionSeconds, pairRestSeconds)` opts in. `GenerateWeeklySplitUseCase`
applies `PlannerSupersetPairing` after the selected engine returns, so deterministic and cloud output follow one rule. Only already-selected curated biceps/triceps isolation slots
are grouped. Since 0.15.4, when a day has both but none adjacent, one is moved next to the other;
nothing is added or re-prescribed, and an already-paired slot is left alone. `SeededPlannerQualityTest`
fails when the curated ids drift from the plannable seeded biceps and triceps isolations. Custom exercises and `close-grip-bench-press` are excluded (the catalog classifies it as a
compound `HORIZONTAL_PUSH`, not an isolation pattern). Grouping never changes fatigue or
progression inputs. Accepted plans copy the frozen group through `AcceptWeeklyPlanUseCase`.

## Confirmed planning dates (decay-only projection)

SplitBuilder's separate date editor lets the user confirm the exact next N workout civil dates
from chosen weekdays plus a start date, shift them all by one week, or clear them to unknown.
Confirmed dates travel as `PlanRequest.workoutEpochDays` with `fatigueByWorkout`, one recorded-
history fatigue map per date, produced by `ObserveWorkoutPlanInputsUseCase` with the same local
clock time as `nowMillis` and the current fixed UTC offset; recorded sets after `nowMillis` are
excluded. Dates must be exactly `daysPerWeek`, strictly increasing, non-past and within the
supported epoch-day range, or the observer falls back to undated planning.

This is **decay only**: a later date sees the recorded history decayed further, and no
hypothetical fatigue from earlier planned workouts is added. The deterministic engine reads
`PlanRequest.fatigueForWorkout(dayIndex)` per day; AI prompts and every other consumer still use
`muscleFatigue`, so projection must not be described as complete schedule simulation. Undated
requests keep the previous behavior exactly.

Date, frequency or clock validity changes cancel in-flight generation and preserve the displayed
draft or accepted plan, setting `canRegenerate`; nothing regenerates or replaces a frozen plan
automatically — an ordinary source refresh (a logged set moves fatigue and load inputs) keeps an
accepted plan displayed and accepted, while an explicit frequency or sets change still regenerates
and resets the displayed plan; Regenerate applies refreshed inputs on demand. Regenerate then Accept
stays explicit, and Accept/schedule is refused while the shown draft's dates are stale,
re-checked when Confirm is pressed so a schedule dialog opened before the context changed cannot
activate it; an undated draft becomes stale once dates are confirmed. Generation dates are separate
from a persistent training block's schedule: confirming dates never moves an existing block, the
block dialog is seeded from the same configuration, and a preview that disagrees with the draft's
dates requires Regenerate first. Showing a historical accepted plan resets the shown draft's date
provenance to unknown rather than implying persisted dates. Per-date fatigue does not enter
substitution, which keeps ranking against current fatigue.

Paths are relative to the repository root; package shorthand is defined in
`../SKILL.md`. Read current source and relevant tests before using this reference.

## Planner inputs and weight semantics

`PlannerCandidateEligibility` excludes `NECK_ISOLATION` and the two curated neck IDs even
after pattern overrides. Shrugs (`TRAP_ISOLATION`) are plannable since 0.15.3: traps have no
volume target, so `selectExercises` plans at most one shrug a week (3 sets at most), on the first
PULL or UPPER day with a slot left after unmet direct arm work and the weekly floors (fresh-first).
Must-haves (direct arm coverage, floor fills, the shrug, and one leg extension plus one leg curl
on LOWER/LEGS days) may fill a day to `PlannerExerciseCounts.mustHaveMax(sessionLength)` (8 Standard,
11 Longer); ordinary deficit accessories stop at `targetMax(sessionLength)` (6 Standard, 9 Longer).
`PlanRequest.sessionLength` comes from the remembered split-builder choice. This manual-only policy applies to
deterministic selection, both AI prompt catalogs, sanitization and planner-backed replacements.
`PlannerLibraryOnlyExercises.ids` is a second, deny-style gate in the same filter: seeded duplicates
and novelty variants (for example Standing Military Press, Push-Up Wide, Scissor Kick) stay in the
Library but are never planned. It lists seeded ids only, so custom exercises and new seed rows stay
plannable unless added on purpose; `SeededPlannerQualityTest` fails on a stale id or if one reaches a
plan. Manual logging and routine authoring retain the full catalog. Existing traps deficit deferral
is unchanged; don't infer automatic neck/traps prescriptions from the added seeds.

Tibialis anterior, serratus anterior and iliopsoas-focused hip flexors participate
in the existing weekly-volume/deficit and fatigue ranking, with the same heuristic
volume windows as other targetable groups. Only the existing `TRAPS` exclusion remains.
Tibialis currently has no seeded training source; a custom mapping can supply candidates.

Equipment availability and ceilings come from one active-profile snapshot. The profile/revision
context travels through `WorkoutPlanSources` and `WorkoutPlanInputs`, not historical prescriptions.
SplitBuilder preserves the displayed plan when that context changes and enables explicit
regeneration; in-flight old-context generation is cancelled and late results check cancellation.
Profile switching never rewrites an accepted plan or an active occurrence.

The input path is:

```text
SqlDelightWorkoutPlanSourcesRepository.observe()
  -> ObserveWorkoutPlanInputsUseCase
  -> WorkoutPlanInputs(request, requestedEngine)
  -> GenerateWeeklySplitUseCase
  -> WorkoutPlannerEngineProvider.get().generatePlan(request)
```

`engine/PlanRequest.kt` carries:

```text
daysPerWeek, availableEquipment, muscleFatigue, splitPreference, nowMillis,
goal, setsPerExercise, accessorySetsPerExercise,
recentExerciseIdsByPattern, suggestedWeightsKg, recentWeightCaps,
withheldWeightExerciseIds, equipmentMaxWeights, exercisePreferences,
loadingInventory,
includeWorkoutData, recentWeights, weekNumber, cycleNumber, isDeload
```

Important distinction: `PlanRequest.suggestedWeightsKg` contains estimated 1RM
baselines adjusted by progression, despite the name. The output field
`PlannedExercise.suggestedWeightKg` is a working-set load. AI prompt wording
must not accidentally present a 1RM baseline as a ready-to-lift working weight.

Manual PRs enter the baseline through `WorkoutPlanSources.personalRecords`.
They are not workout sets and do not add fatigue. An eligible external manual PR of at least
three reps is a **floor**, not an all-history exemption: the planner baseline is the
session-balanced recent estimate (or the manual estimate when evidence is thin) raised to at
least the eligible manual value. A manual PR recorded below three reps does not raise the
rep-range automatic baseline but remains the eligible floor for a one- or two-rep
prescription. See the recent-performance load rule under "Exact weight and rep
defaults" below.

AI history and weight suggestions are gated by `includeWorkoutData`.
Deterministic suggestions are local computations and do not require the AI
sharing toggle.

### Exercise load semantics (EX-02)

An exercise's **capability** (`Exercise.loadCapability`) is separate from a
recorded number's **kind** (`LoadKind`). Capability is `EXTERNAL`,
`BODYWEIGHT_ONLY`, `BODYWEIGHT_ADDABLE` or `UNSPECIFIED`; it is curated per
built-in (`ExerciseLoadDefaults`, applied in both `DefaultExercises.ex` helpers),
editable per built-in (`exerciseOverride.loadCapability`) and required for new
customs. Never infer it from equipment: Ab Roll and the calf-raise-on-a-dumbbell
use apparatus without carrying its weight. Kind is `EXTERNAL`, `BODYWEIGHT`,
`ADDED` or `LEGACY_UNSPECIFIED`; `null`/`0.0`/positive stay distinct.

`WorkoutLoadPolicy` is the single pure rule. Automatic estimated-1RM generation
(`DeterministicWorkoutPlannerEngine`, `WeeklyPlanSanitizer`, `SubstituteExerciseUseCase`)
is **external-only** and skips `UNSPECIFIED` too. `BuildPlannerLoadInputsUseCase`
filters the baseline/PRs by `contributesToLoadMath` and feeds estimated-load progression
only typed `EXTERNAL` sets against typed `EXTERNAL` prescriptions, so a pre-EX-02 plan
seeds the baseline (when the exercise is external today) but not a streak. It also builds
a separate added-load baseline from typed `ADDED` sets (see Added-load progression). Legacy
rows are never rewritten. `WorkoutLoadPolicy.reconcile` snaps routine/occurrence
edits onto the current capability. `LogWorkoutSetUseCase` enforces the shape at
persistence; the Logger resolves manual/plan/occurrence authority and requires an
explicit decision for `LEGACY_UNSPECIFIED` drafts before logging. Snapshot
capability is frozen on accepted plans and activation/occurrence entries.

Fatigue stays unchanged: `SqlDelightWorkoutLogRepository.mapLoggedSets` passes a
neutral relative load for `BODYWEIGHT`/`ADDED` (`weightKg = null`) but keeps
external/legacy weights, so historical replay figures do not move. Migration
`27.sqm` adds the columns and marks all existing load rows legacy/unspecified;
the seed backfills built-in capability.

### Station load identity (0.11.0)

A performed set may carry a frozen `StationAttribution` (local station id, name and load
basis). Station identity is profile-scoped and independent of the mutable station row.
`BuildPlannerLoadInputsUseCase` excludes every station-attributed set from the generic
suggested baseline, progression history and AI recent-weight context; with no generic
evidence it withholds a number rather than mixing two physical stacks. The Logger lets the
user pick a compatible station and prefills from that station's own latest set. Manual
personal records and plan prescriptions stay exercise-level in this slice, so they never
claim station identity. Progress charts can filter All, unattributed or one station; the
All view preserves prior behavior. See `docs/architecture.md` and the 0.11.0 batch plan.

### Added-load progression (EX-02-A, 0.11.2)

A `BODYWEIGHT_ADDABLE` exercise may be prescribed a numeric **added** load without an estimate.
`BuildPlannerLoadInputsUseCase` takes each such exercise's latest qualifying recorded added set as
its baseline and runs it through the same streak rule as external load:
`ProgressWeightsUseCase.resolve(baseline, history, pauseIncrements, nowMillis, loadKind = ADDED)` and
`ProgressionHistory.replay(..., loadKind)` judge only same-kind rep/load exposures, with the existing
increment and miss handling. Progression history therefore needs the recorded prescription target of
the same kind; external work never judges an added prescription and vice versa, and force, timed and
distance targets are never eligible.

A qualifying added set is non-warmup, not station-attributed, not in the future, carries a rep count
and a positive finite added load, and carries no duration, distance or force measurement. Recency is
`performedAtMillis` with the stored id breaking ties, so the baseline is deterministic. The baseline
is the recorded number itself: nothing is estimated from reps, `EXTERNAL` e1RM math, body mass or a
deload intensity scale. A deload pauses increments (`pauseIncrements`) rather than scaling the added
number, because EX-02-A approved no deload factor for it.

`PlannerLoadInputs.suggestedAddedLoadsKg` and `PlanRequest.suggestedAddedLoadsKg` carry the result.
Both the deterministic engine and `WeeklyPlanSanitizer` prescribe it with `LoadKind.ADDED` and ignore
a model's `suggestedWeightKg` for those slots; `resolveCandidatePrescribedLoad` (substitution and
occurrence replacement) applies the same rule. An exercise with no qualifying recorded added set keeps
its typed no-number `BODYWEIGHT` prescription, so missing evidence is never filled with an invented
number. Ordered per-set targets and load explanations remain external-only: ordered targets cannot
describe added load, and added-load slots carry no persisted `LoadOriginExplanation` because the
entry-explanation columns have no load-kind field. No schema or migration was needed.

### Exact weight and rep defaults

0.8.0 descriptive progress uses `workout/ExerciseProgressCalculator.kt`, not planner-baseline
calculations. It reuses unadjusted Epley with the existing 1–15-rep eligibility for positive typed
external loads, without recency/sample thresholds, progression, manual floors or working-load
rounding. Bodyweight/added comparisons are separate; legacy rows have no load-derived records.
Warm-ups/future rows do not aggregate. First observations establish baselines, ties retain holder
ids and strict improvements use earlier timestamps only. Requested occurrence events replay against
all earlier exercise history, not today's maximum or a chart window. The post-finish summary (C5)
reads those events through `workout/ObserveOccurrenceRecordsUseCase.kt`, which scopes membership to
the occurrence's own recorded exercises (`ExerciseProgressRepository.observeOccurrenceExerciseIds`),
restarts on a membership change, retracts a removed exercise and passes an unused single-day chart
range so events stay independent of any displayed window. Missing quality self-report
never means verified technique; partial workouts can have descriptive records without prescription
success. Manual PR writes and all existing planner policy remain unchanged; broader LT-10 decisions
remain open under the explicitly narrowed C1–C3 prerequisite in PLANS.md.

Sources: domain `engine/OneRepMax.kt`, `SuggestedWeightConfig.kt`,
`VolumeAwareReps.kt`, `TrainingGoal.kt`, and `ProgressionConfig.kt`.

```text
Epley estimated 1RM = weightKg * (1 + reps / 30.0)
maxRepsForEstimate = 15
rirBuffer = 0.10                      (applies up to 6 reps)
highRepRirBuffer = 0.02               (applies from 12 reps; linear taper between 6 and 12)
roundToKg = 2.5
bufferForReps(reps) = rirBuffer up to 6 reps, highRepRirBuffer from 12, linear in between
intensityForReps(reps) = curveFor(reps) * (1 - bufferForReps(reps))
roundToIncrement(weightKg) = round(weightKg / roundToKg) * roundToKg
```

Verbatim NSCA curve, reps to fraction of 1RM:

```text
1:1.00  2:0.95  3:0.93  4:0.90  5:0.87
6:0.85  7:0.83  8:0.80  9:0.77  10:0.75
11:0.73 12:0.70 13:0.68 14:0.67 15:0.65
16:0.64 17:0.63 18:0.62 19:0.61 20:0.60
```

`curveFor` clamps reps to the table's bounds and uses `0.7` if a custom curve
lacks that key. It does not interpolate between entries.

The deterministic engine and model sanitizer share the same e1RM-to-working-load
conversion (`SuggestedWeightConfig.workingWeightFor`): prescribed reps, the existing
intensity/buffer, deload scale, nearest-increment rounding, then equipment ceiling.
The model sanitizer retains a below-bound proposal and clips only proposals above
the shared bound.

```text
working = roundToIncrement(progressed1RM * intensityForReps(reps) * deloadScale)
generic = EquipmentWeightLimit.clamp(working, ceilingFor(exercise))
suggestedWeightKg =
  no applicable saved implement -> generic
  otherwise                    -> highest reachable load at or below the unrounded
                                  working bound and the equipment ceiling
                                  (no number at all when nothing is reachable)
```

### Saved loading inventory (0.10.5)

`PlanRequest.loadingInventory` carries the active profile's saved bars, plates and
dumbbells from `WorkoutPlanSources.loadingInventory`
(`EquipmentProfileState.active.loadingInventory`), so an automatic load can land on a
load the equipment can actually make. The shared helpers live in
`engine/PlannerLoadRounding.kt` (`resolveInventoryLoad`,
`hasApplicableLoadingInventory`, `roundOrderedTargetsToInventory`) and reuse
`calculatePlateLoading`/`calculateDumbbellLoading`, including their native KG/LB ticks:
a bound in kilograms is converted into the inventory's unit before solving, never
compared against raw ticks. Selection is **always downward** — the highest reachable
load at or below the unrounded working bound and the equipment ceiling, never the
nearest value and never one above the bound. A known inventory with no reachable load
withholds the numeric target instead of rounding up.

A compatible implement is a dumbbell for a `DUMBBELL` exercise and a bar for
`BARBELL`/`EZ_BAR`/`TRAP_BAR`; when several match, the highest reachable load wins.
A named `progressionPolicy.equipmentId` is authoritative for the implement's kind as well as its
identity: an id of the wrong kind (or absent from the inventory) withholds the load rather than
borrowing another implement's grid. Both engines and the sanitizer resolve from the raw
pre-generic-rounding bound, so a generic step cannot lift an unreachable value onto the grid.
Dumbbell loads stay per dumbbell. Machines and other equipment are not represented in
`LoadingInventory` and keep the generic increment estimate, as does any exercise with
no applicable saved implement (`2.5 kg` generic rounding plus the SplitBuilder estimate
disclosure). Inventory rounding is presentation-neutral: it adds no new
`LoadUnavailableReason`, persists nothing new, and never rewrites a stored plan.
SplitBuilder derives `LoadInventoryDisclosure` for a plan generated in the session and
shows none for a reopened persisted plan, which records no inventory provenance.
The derived outcomes stay distinguishable without a new stored encoding: every
automatic load is `INVENTORY_ROUNDED` or `ESTIMATE_WITHOUT_INVENTORY`, a converted
number — or a sanitized `aiAdjustment.proposedAccepted` number — that produced no
reachable target is `NO_REACHABLE_LOAD`, and no conversion with
`INSUFFICIENT_RECENT_EVIDENCE` means missing history. An ordered slot is classified
from its actual numeric and withheld targets before its scalar suggestion, so a
numeric ordered target is not called unreachable just because the slot has no scalar
number. Scalar, ordered-only and replacement surfaces derive the same outcome. The
swap dialog shows the selected candidate's own outcome (never an unrelated slot's
cause) and says nothing when that outcome is unknown.

`BuildPlannerLoadInputsUseCase` derives the recent baseline as the **median of each
session's best** eligible external or compatible-legacy Epley estimate inside the inclusive
`[now − 42 days, now]` interval. Qualifying sets are non-warmup rows with a positive finite
weight and a 1–15 rep count; they must number at least two, and that threshold counts sets,
not sessions — there is no minimum session count. Each `sessionId` casts exactly one vote,
its highest per-set estimate, so one ascending-load session cannot vote several times. Votes
are sorted ascending; an even number of votes averages the two middle values. A qualifying
set with no `sessionId` casts its own vote rather than merging with other unattributed rows,
so unknown grouping can neither pool unrelated work into one strong vote nor hide it. A
single loose set or one unusually heavy session therefore no longer sets the bound on its
own. Horizon, session balancing and sample size are product/engineering defaults, not
validated capacity thresholds.
Future-dated sets are excluded from planner baseline, recency and progression inputs.
No execution-quality, actual RIR, intentionally-light-work or deload-intent inference
is made; qualifying light work can lower the suggestion. Insufficient or expired
evidence withholds an automatic numeric load instead of falling back to all-time
history. An eligible external manual PR of **at least three reps** is a floor, not an
exemption, and the maximum eligible estimate among such records applies. A manual PR
below three reps stays reference-only for a rep-range prescription (three or more
prescribed reps) but remains the eligible floor for a short prescription of one or two
reps, including the short sets of a mixed ordered prescription; it is carried apart
from the rep-range baseline so it cannot lift a rep-range target. Ordered targets are
re-derived per target: the 1–2-rep sets may use the floor while the 3+-rep sets of the
same prescription cannot, with or without a saved inventory. A manual-only short-rep
floor can therefore generate the short targets of a mixed prescription even when the
slot has no scalar bound; the range targets stay blank. With only that record
and thin recent evidence, a rep-range exercise is withheld rather than given an invented
number. Progression
follows tempering, and its resulting e1RM bound is carried in
`PlanRequest.recentWeightCaps` for both Deterministic and `WeeklyPlanSanitizer`.
Yang et al. 2022 (https://doi.org/10.1123/japa.2020-0493) concerns lower-limb
strength retention in middle-aged/older adults; it does not establish this lookback
window, sample threshold or prescription ceiling. See PLANS.md C2D for the approved
contract and its scope limits.

Reps since 0.15.4 (supersedes Option C's fixed reps; sets remain the volume knob):
each goal has compound and isolation rep ranges (`TrainingGoal.compoundRepRange`/
`isolationRepRange`; since 0.15.7 a compound flagged `isUnilateral` uses
`unilateralCompoundRepRange`, reps per side, through `TrainingGoal.repRange(isCompound,
isUnilateral)`), and both engines take the week's reps from `RepProgression`
(double progression over `PlanRequest.repProgressions`, the last comparable
non-deload target per external exercise) and attach the range as the slot's
`SlotProgressionPolicy`. A held load replaces the e1RM conversion. Since 0.15.7 a miss
targets the weakest set at the held load (`MATCH_WEAKEST`), or one load step down at the
range floor when that set fell below the range (`STEP_DOWN_LOAD`);
`ProgressionHistory.lastRepTarget` supplies the history and also judges a finished guided
workout (sets on one slot, differing only in per-set reps) against its highest set target.
Load progression (`exposures`/`replay`) and in-block `SlotProgressionResolver` are unchanged. `VolumeAwareReps`
is no longer called by either engine.

```text
reps = if (isCompound) goal.compoundReps else goal.isolationReps
DEFAULT_SETS_PER_EXERCISE = 3  // declared in PlanRequest.kt
```

| Goal | Compound sets | Accessory sets | Compound reps | Isolation reps |
| --- | --- | --- | --- | --- |
| BALANCED | 3 | 2 | 6 | 12 |
| STRENGTH | 4 | 3 | 5 | 8 |
| HYPERTROPHY | 3 | 2 | 8 | 12 |
| ENDURANCE | 2 | 2 | 15 | 15 |

Progression defaults: `successStreak = 3`, `failureStreak = 3`,
`roundToKg = 2.5`, `maxIncrements = 5`. Completion is judged against each set's own
**recorded target**, never merely the heaviest logged set and never today's accepted
plan.

`WorkoutSet.prescriptionSnapshot` carries the target captured at submission
(`WorkoutPrescriptionSnapshotJson`, version 1: exercise, prescribed sets, reps or
duration, load kind, nullable target load, deload flag). The Logger captures the
tapped occurrence entry, else today's accepted-plan slot, and writes it in the same
statement as the set; a backdated set with no attributable slot records no target.
Corrections rewrite performance only — a target is never rewritten.

`ProgressionHistory` (`engine/ProgressionHistory.kt`) groups one exercise's
non-warmup recorded work by **explicit session**, orders sessions by earliest
performed time, and classifies each exposure against its own target:

Sets with a stored cluster identity (complete or partial) are excluded from both
ordinary and ordered progression before session grouping. They do not create an
`UNKNOWN` exposure or break an ordinary streak. A mixed session is judged from its
ordinary sets only; a session containing only clusters contributes no progression
evidence. The recorded cluster identity remains available in exercise history and
replay so filtering never erases or reclassifies the stored work.

- `SUCCESS` — the session is closed at or before `nowMillis`, every set in it names
  the same comparable target, the target is a non-deload typed external rep target
  with a positive load, and at least `sets` recorded sets reached both the target
  reps and load.
- `MISS` — the same, but fewer sets reached the target.
- `UNKNOWN` — an open session, a session not fully recorded, a blank or
  explicit-zero recorded load (which cannot establish weighted target success or
  failure), mixed or absent targets, a legacy/bodyweight/timed target, or a deload
  target.

An `UNKNOWN` exposure **breaks the streak without counting as a miss**: missing
evidence never becomes demonstrated failure, and no reduction is applied. A change
of comparable target also restarts the streak, so work performed against a different
prescription is never stitched into one block. Two sessions on the same local day
stay separate; they are never combined into one success.

Legacy rows have no recorded target and stay `UNKNOWN`. `SqlDelightWorkoutPlanSourcesRepository`
supplies one coherent `ProgressionHistory` (sets, sessions, and occurrence-derived
targets for rows written before format 21) and invalidates on set, session,
occurrence and activation writes. Occurrence-derived targets are used only when the
attribution is unambiguous (matching entry, exercise and occurrence), so a
replacement or an unattributed row is never guessed. The 2026-10-15 narrowing that
let 0.8.0 charts ship independently is now superseded: the integrity contract is
implemented, and remaining 0.10.x progression **policy** stays in PLANS.md.

Sources: domain `engine/OneRepMax.kt`, `SuggestedWeightConfig.kt`,
`VolumeAwareReps.kt`, `TrainingGoal.kt`, `ProgressionConfig.kt`,
`ProgressionHistory.kt`; `workout/WorkoutPrescriptionSnapshot.kt`.

### Approved slot progression policy (0.10.1)

A prescription slot may carry a user-authored `SlotProgressionPolicy`
(`engine/SlotProgressionPolicy.kt`, strict versioned JSON): `minReps`, `maxReps`, an
`incrementKg` load step and an optional `equipmentId`. Both numbers are user inputs — the
app never invents a rep range or an increment, and no range here is claimed optimal. The
policy is stored on `routineEntry`, `planHistoryEntry`, `activationEntry` and
`occurrenceEntry` (additive migration `57.sqm`), travels into the recorded target as
snapshot format 2, and is carried by backup format 22 and prescription interchange v3.

`ResolveSlotProgressionUseCase` (`engine/SlotProgressionResolver.kt`) evaluates one slot
against its own recorded history and returns `ADVANCE_REPS`, `ADVANCE_LOAD`, `HOLD` or
`REVIEW` with a recorded reason. Comparability is the slot's current prescription: an
exposure counts only when its recorded target names the same exercise, set count, rep
count and load, is a typed external rep target, is not a deload, and carries the same
approved policy. Any other exposure — a changed prescription or policy, a legacy row with
no target, a bodyweight or timed target, an unjudgeable session — breaks the run without
counting as a miss.

- `ADVANCE_REPS` after `successStreak` (3) comparable successes while `reps < maxReps`.
- `ADVANCE_LOAD` after the same run at `maxReps`: the load takes `incrementKg` and reps
  return to `minReps`.
- `REVIEW` after `failureStreak` (3) comparable misses. A miss run never removes load
  automatically.
- `HOLD` for anything else, with `NOT_ELIGIBLE` (timed, non-external, blank or zero
  load), `PAUSED_DELOAD`, `INSUFFICIENT_COMPARABLE_WORK`, `EQUIPMENT_UNRESOLVED`,
  `NO_REACHABLE_INCREMENT` or `LOAD_CEILING_REACHED`.

A named `equipmentId` resolves the step onto that bar's or dumbbell's real grid using the
existing `calculatePlateLoading`/`calculateDumbbellLoading` helpers. Inventory ticks are
native to the active inventory's unit, so a pound inventory converts the kilogram target
to pounds before solving and converts the reachable load back to kilograms; a kilogram is
never compared against raw pound ticks. The exact weight is used when loadable, otherwise
the nearest loadable weight above it. An identity absent from the inventory or an
unsupported inventory unit holds rather than borrowing another grid. Without an identity
the numeric step applies directly. A known `equipmentCeilingKg` blocks any increase the
equipment cannot provide.

The resolver changes nothing by itself: no frozen occurrence, activation, accepted plan or
recorded history is rewritten, and applying a suggestion is a separate explicit edit. The
existing NSCA/e1RM load math, the manual-PR floor, the recent-window baseline, the deload
pause and automatic-load withholding are unchanged; the policy never feeds
`PlanRequest.suggestedWeightsKg`.

Limits for 0.10.1: the suggestion is computed and unit-tested but has no UI surface — the
Routines editor authors the policy only, and `equipmentCeilingKg` is supplied by callers
that already hold ceiling context, which the authoring UI does not.

### Ordered per-set prescriptions (0.10.2)

A slot may carry an ordered per-set target list instead of one repeated prescription.
`SlotSetTargets` (`engine/SlotSetTargets.kt`) holds an ordered `List<SetTarget>` plus an
optional `SetPrescriptionRecipeSnapshot` describing the manual recipe that produced it. `SetTarget` carries its own reps or
seconds, load kind, load and optional `targetRir`; `equivalentRpe` is the derived
presentation of the same target (`RPE = 10 − RIR`), never a second stored value. A slot
with no ordered list keeps its existing single repeated target, so a legacy or simply
repeated prescription is never reinterpreted as an ordered one.

**The list and the set count are one value.** `SlotSetTargets.sets` is always the list size,
and `RoutineTemplateValidator`, `PrescriptionValidator` and `BackupValidator` all reject a
slot whose `setTargets.sets` disagrees with its `sets`; `RoutineTemplateValidator`
additionally rejects targets whose load kind differs from the slot's, since the routine
editor is the authoring path for that pair. The Logger derives a set's slot index from the
count agreement, so a mismatch would address the wrong slot.

Storage is additive migration `58.sqm` (nullable `setTargets` on the four prescription
stores, schema 58→59). The recorded target is snapshot format 3, which adds `setIndex` and
`targetRir`; formats 1 and 2 stay readable and reject the new fields. Backup format 23 and
prescription interchange v4 carry the ordered list, and pre-format carriers are rejected.

**Manual recipes.** `BuildSetPrescriptionUseCase` turns a `SetPrescriptionRequest` (shape,
sets, start/end reps, start/end loads, rounding step, optional RIR) into ordered targets and
records the recipe, so reopening a slot shows what the user entered rather than an inferred
shape. Shapes are `STRAIGHT`, `ASCENDING_LOAD`, `DESCENDING_LOAD` and `PYRAMID`; the pyramid
places the peak load and trough reps at the middle set. They are configurable recipes, not
claims of superiority.

**Automatic generation.** `ApplySetPrescriptionRecipeUseCase` builds a slot's ordered targets
from an `AutomaticSetPrescription` (the user's shape, `minReps`/`maxReps` and optional RIR)
using the planner's existing estimated-1RM conversion for each set's reps — never an
arbitrary percentage ladder. It is external-load-only and produces nothing without a rep
count, an external slot or an estimated-1RM bound. `PlanRequest.automaticSetPrescription`
carries the opt-in (absent means no automatic ordered prescription, so every existing plan
shape is unchanged), `ObserveWorkoutPlanInputsUseCase` assembles it, and **both** the
deterministic engine and `WeeklyPlanSanitizer` apply the same stage, so no engine can bypass
it. SplitBuilder owns the opt-in UI.

An automatically generated prescription records **no** `SetPrescriptionRecipeSnapshot`: a
recipe describes the manual builder's own inputs, and the manual builder interpolates loads
between endpoints while this path converts each set's own reps, so a recorded recipe would
promise a reopen it cannot reproduce. The editor shows a recipe-less slot's stored targets
with empty inputs rather than inventing a shape.

**Ordered progression.** `ProgressionHistory.orderedExposures` judges a session slot by slot.
A session is comparable only when every recorded set names one of that prescription's own
slots exactly once and its recorded target matches that slot (loads compared on the gram);
success requires **every** prescribed slot to have reached its own reps and load, so a
surplus set can never substitute for a missed one. `ResolveSlotProgressionUseCase.resolveOrdered`
advances every set by one rep while the whole prescription stays inside the policy's range,
then takes the policy's load step with reps back at the floor; misses ask for review.

**Slot-attributed evidence and explicit apply (AUD-14).** A suggestion is not drawn from the
exercise-level replay above. `SlotProgressionContextRepository.inputsFor(occurrenceId)` makes one
coherent, off-main read per occurrence: each entry's slot key is derived from the existing
attribution chain — occurrence entry → source activation entry → activation workout → activation —
and the single `readProgressionHistory()` snapshot is filtered to those keys, together with the
active loading inventory and max weights the load step is bounded by. A template-backed activation
keys as `T<templateId>:<workoutPosition>:<entryPosition>`; a plan-backed one keys as
`P<sourcePlanId>:<workoutPosition>:<entryPosition>`. Nothing is stored, so a newly accepted plan
starts a new plan lineage and its slots hold until they have their own recorded work. That is a
deliberate conservative choice, not instability: there is no plan-series identity to carry
evidence across accepted plans. Within one lineage two activations of the same slot share a key, a
second slot with the same exercise does not, and legacy or unattributed rows have no key and
therefore no evidence.

`SuggestSlotProgressionUseCase.decisionsFor(occurrenceId)` validates the occurrence and active
selection once, then returns a decision for every policy-bearing entry; the single-entry `invoke`
is a thin wrapper over the batch call for the apply path, not a second evidence read. An entry with
no policy gets no decision. The gate requires the occurrence to be the active selected, unresolved
guided occurrence and resolves each entry's effective (guided, else frozen) targets. It holds with
an explicit reason for a missing key (`INSUFFICIENT_COMPARABLE_WORK`), a cluster, a timed, distance
or force slot, mixed hand-edited scalar targets, a deload week (`PAUSED_DELOAD`) or an equipment
identity absent from the active inventory (`EQUIPMENT_UNRESOLVED`). Load-kind eligibility differs
by recipe: scalar progression accepts `EXTERNAL` and `ADDED` weighted rep targets, while ordered
progression accepts only `EXTERNAL` and holds `NOT_ELIGIBLE` otherwise, so an added-load ordered
slot is never scored or sent to review. `canApply` is true only for a real
`ADVANCE_REPS`/`ADVANCE_LOAD` change, compared against the current target values.
`ApplySlotProgressionSuggestionUseCase` recomputes that decision, refuses when any set of the slot
is already recorded, and writes one `GuidedTargetPatch` per set position through
`ApplyGuidedWorkoutTargetsUseCase`: the next unstarted occurrence's working targets change, never
the routine template, activation baseline or recorded history. Scalar and ordered targets use the
same policy-owned rule; the planner's exercise-level replay is never stacked on top and nothing
applies automatically.

### Selection, schedule, and periodization

Deterministic candidate ordering: explicit user preference (`PlanRequest.exercisePreferences`,
`PREFER` < `NEUTRAL` < `PREFER_LESS`; absent ids are neutral), largest remaining
weighted volume deficit, weighted fatigue, freshness within the generated week,
previous-plan compound rotation, equipment rank, then exercise id. Preference is a soft
first tier among candidates that already passed the equipment, soreness and direct-arm
coverage gates; it is never inferred, never decays and `PREFER_LESS` never removes a
candidate (it is not EX-01 exclusion). Coverage is the next key so a negligible difference
in the unvalidated fatigue estimate cannot override a much larger coverage deficit; fatigue
is used within a class, not as a tolerance.

EX-01 exclusions are a separate, harder gate: `PlanRequest.excludedExerciseIds` (active
exclusions only, computed by `ObserveWorkoutPlanInputsUseCase` from `WorkoutPlanSources.exerciseExclusions`)
removes candidates before ranking in the Deterministic engine, `WeeklyPlanSanitizer`,
`SubstituteExerciseUseCase` and both model engines' available-id lists. Exclusions cannot be
bypassed; `Prefer-less` is not an exclusion. If a requested focus has no equipment/exclusion-eligible
work, the engines preflight `PlannerCandidateEligibility.requireWorkouts` and fail with a non-transient
`NO_ELIGIBLE_EXERCISES` before generating; an empty output that still had eligible work is reported
separately as `NO_USABLE_EXERCISES`.
The weighted ledger accumulates
selected sets × involvement weight; it is planned volume, not performed-history
volume or a validated direct/indirect hypertrophy conversion. Accessories fill
toward four exercises/day, then chase deficits up to six. Unfilled weighted
targets remain possible. The weekly `minSets`/`targetSets`/`maxSets` window is a
soft heuristic: the selector chases `targetSets`, treats `maxSets` as a pre-pick
gate with possible whole-slot overshoot, and uses `minSets` only as the weekly floor of
`WeeklyVolumeTargets.FLOOR_MUSCLES` (chest upper/lower, lats, upper back, quads, hamstrings, glutes, side
delts): a floor muscle below its paced `minSets` gets an isolation exercise (`floorRanking`) after direct
arm work and before the shrug; for every other muscle `minSets` stays report-only. Since 0.15.7 a gap
must be at least `MIN_ADDITION_GAP_SETS` (2 weighted sets) to add an accessory or floor fill, and every
non-compound addition (plus the lunge) is sized to its gap: `MIN_SIZED_SETS` (2) up to its normal count,
by the largest paced target gap of its main muscles, the arm's owed direct-set share, or the knee
isolation's own muscle (quads for the extension and lunge, hamstrings for the curl). The sized count is
the recorded base count; a deload applies it after the deload scale. The Groq sanitizer keeps fixed
counts. Each chest region's Balanced target is 10 (was 12). In a deload week
`WeeklyVolumeTargets.forGoal` scales the whole window by `PeriodizationConfig.deloadVolumeScale`
(0.7), because the ledger counts the already reduced sets; without it a deload would chase the full
deficit and pad each day with extra exercises. `SubstituteExerciseUseCase` still ranks against the
unscaled window.

A five-day Auto week is `UPPER, LOWER, PUSH, PULL, LEGS` (`SplitResolver.focusSequence`) so legs are
trained as often as push and pull; an explicitly chosen split is never rewritten, and every other
Auto frequency still cycles its resolved split. The Groq prompt uses the same sequence. The
taper's 2% high-rep buffer is a product default fitted loosely to one user's recorded plan versus
logged loads (small sample: 29 sets at 11+ reps), not a validated prescription.

The isolation pool is focus-scoped and determines reachability (a catalog
exercise whose pattern is in no pool is never auto-selected): push adds
triceps/shoulder isolation plus chest fly; pull adds biceps/forearm isolation; upper adds
biceps/triceps/forearm/shoulder isolation; legs/lower adds leg isolation, calf raises and
core; full-body is the union. A lower or legs day has three compound slots, squat (including leg
press and hack squat), then hinge, then lunge; the lunge slot is decided after the leg extension and
leg curl must-haves and offered only while the quads are at least 2 weighted sets under their paced
target (a calf or glute credit no longer admits it),
so the squat pattern always leads (it is inserted after the other compounds). The leg extension and
leg curl pools need the muscle at `targetedInvolvementCutoff` (0.7) or more, not just `MAIN_INVOLVEMENT`. Full-body days still
share one squat/hinge/lunge group. These are product reachability choices informed by
general resistance-training evidence (e.g. pec-deck/chest-fly regional
hypertrophy), not a claim that each isolation exercise is optimal.
FOREARM_ISOLATION (0.8.1) never uses the dedicated direct-arm priority/target. Since 0.15.6
forearms have no weekly volume target at all (like traps), so a forearm deficit never selects a wrist
exercise: grip work is loaded by every pull, press and curl, the catalog credits none of it, and the
wrist exercises stay planner-eligible and in the library for manual use. The direct arm slot is ranked
by that arm's own shortfall (`armRanking`), not the maximum over every muscle the exercise touches, so
a dip's lower-chest credit cannot lift it above a pushdown. Existing exclusions, soreness and
daily caps still apply; no TRAPS policy or fatigue constants change.

Compounds are chosen one per focus group; a compound not yet used this week is preferred,
but one repeats when no alternative exists so a later day is not left incomplete. A compound
slot ranks its candidates by the mean deficit of the muscles its own pattern exists to train
(`PATTERN_PRIMARY_MUSCLES`: chest for horizontal push, delts for vertical push, and so on) that the
exercise actually works, with a weight at or above the 0.7 targeted-involvement cutoff counting in
full; equal scores are separated by how many of those muscles the lift reaches, then by the existing
fatigue, freshness, equipment and id keys. This replaced a single-muscle maximum that let a close-grip
press (triceps 1.0) outrank a bench press (chest 0.7) and left chest at one or two weighted sets.
Isolation work is also fresh-first: an isolation exercise not yet used this week is tried before a
repeat (`pickFreshFirst`), and one the user marked Prefer is never treated as stale. Direct arm work
beyond the weekly target is a last resort once other isolation candidates remain. A pull day's
isolation pool includes shoulder isolation, so rear-delt work can fill it.

The deterministic planner also targets direct isolation sets for BICEPS and TRICEPS per normal
generated week, the same number for both arms: `DirectArmCoverage.targetSetsPerMuscle(days, goal,
sessionLength)` is 4 for a two-day week, 6 for three or four days and 8 for five or six; a Longer session
from three days up targets 12 (0.15.7); Endurance keeps 4 at any frequency. A direct arm exercise uses the
selected accessory count, raised only as far as the split's arm slots need to reach the target
(`setsPerArmExercise`: one slot per arm on an upper or full-body day, two on a push or pull day, doubled on
a Longer session; the same rule in every goal since 0.15.4), then sized to the day's owed share. A day
caps its arm exercises to that slot model, and a 1-set remainder carries forward rather than adding an
extra exercise; a deload targets 2 direct sets per arm and keeps a reduced-set arm exercise. Since 0.15.4 weekly volume targets are per muscle
(`WeeklyVolumeTargets.BALANCED_TARGET_SETS`, scaled to each goal by `sizeFactor`; traps none), paced across the days
that can mainly train each muscle, and an accessory is added only while a muscle it mainly trains
(involvement >= `MAIN_INVOLVEMENT` 0.5) is under its paced target; there is no forced 4-exercise minimum. A set qualifies
only when the exercise uses the matching `BICEPS_ISOLATION` or
`TRICEPS_ISOLATION` pattern and has positive effective involvement for that
muscle; the involvement-weight tier is not a biological cutoff. While an arm
target is unmet, compatible arm isolation candidates take priority over
discretionary accessories, even when compound weighted credits already meet that
muscle's ordinary weighted target. When both arms are still below target, the
arm with fewer direct sets is fed first so one arm cannot take every slot.
Equipment, soreness skip/reduction rules,
selected set counts, and the six-exercise daily cap still apply; whole accessory
slots may overshoot the target, and constrained plans report unmet coverage.
Normal arm targets are not chased during deloads. `WeeklyPlan.armCoverage`
separates direct isolation sets from estimated other involvement credits and
reports a bounded unmet reason; it is not performed volume or a growth guarantee.
On acceptance, `AcceptWeeklyPlanUseCase` freezes this assessment with a
`PlanAttribution` (`DETERMINISTIC` vs an `AI_GENERATED` assessment, never a
claimed model rationale) into the `planVolumeExplanation` table, read back into
`AcceptedPlan.armCoverage`/`volumeAttribution` (legacy plans have none). A
`planVolumeExplanationState` row (migration `31.sqm`) records `AVAILABLE` or
`INVALIDATED_BY_SUBSTITUTION`, so a substituted plan is distinguished from a
legacy one after reload; both acceptance paths (`accept` and `acceptAndActivate`)
share one writer. A confirmed substitution clears the assessment rows and marks
the state row in the same transaction; the UI then says the explanation is
unavailable rather than reconstructing it from today's catalog. Only a recorded
deterministic skip reports `ALL_COMPATIBLE_CANDIDATES_SKIPPED_FOR_FATIGUE`; an
`AI_GENERATED` assessment reports `COMPATIBLE_CANDIDATES_ABOVE_SORENESS_THRESHOLD`
instead, because the sanitizer does not run the planner's selection branch.

Cloud planner prompts receive advisory arm-coverage guidance, and their
sanitized plans receive the same coverage assessment without rejection for
missing direct work. Coverage assessment is persisted with accepted plans (see
above); it is not performed volume. The
four-set value is a product default, not a validated minimum or optimum.
The ordering lives in `DeterministicWorkoutPlannerEngine.rankCandidates` (with
`pickFirstNonSore` for the skip); `SubstituteExerciseUseCase` reuses both to swap
one slot of an accepted plan, so a replacement is ranked like a fresh pick.
`ReplaceOccurrenceExerciseUseCase` is a separate manual occurrence-only action: same-pattern
equipment/exclusion/soreness-eligible alternatives are listed by name/id, and a candidate's own
current baseline is converted at the unchanged reps with the occurrence activation's deload flag
and equipment ceiling. The replacement records the candidate's own conversion reasoning in the
same atomic write; the replaced slot's reasoning is never inherited. Missing/withheld history
produces no numeric load. Confirmation rechecks
the preview and delegates to the atomic untouched-slot write; accepted-plan substitution is not
reused because it mutates the master plan and preserves the old load.

Guided per-set editing uses an occurrence-only `guidedTargets` payload: complete effective targets are
keyed by zero-based set position and override the original ordered target, or the original scalar plus
cluster fallback, without changing those source columns. Apply merges only explicitly masked editor
fields into every remaining position; omitted fields and prescribed RIR stay unchanged, and load kind
plus nullable weight are one atomic edit. Reset stages the original values in the Logger editor; any
subsequent changes are sent with `resetRemaining` in the same Apply request and transaction. Completed
positions retain their overrides, warm-ups are not target positions, and any partial performed cluster
refuses the atomic write. Payloads are strict version 1, added in backup format 30 and schema migration
65.sqm; the guided Logger uses `ApplyGuidedWorkoutTargetsUseCase` to persist edits and derives progress,
drafts and recorded target snapshots from the resulting effective targets. Force-device attribution,
actual RIR and performed time remain one-set-only transient values; Reset clears RIR/time as before.
Hard equipment/exclusion eligibility is shared through
`PlannerCandidateEligibility` (used by the deterministic engine, sanitizer,
substitution and both model engines; the model engines and the deterministic
engine preflight `requireWorkouts` and fail with `NO_ELIGIBLE_EXERCISES` before
generating when a requested focus has no eligible work).
When replacing a qualifying biceps/triceps isolation slot, coverage-preserving same-pattern
replacements rank first; other same-pattern options remain available for explicit user choice.
Weighted fatigue is the maximum of
`involvementWeight * muscleFatigue`; skip/reduce decisions instead use raw
fatigue of targeted muscles. The engine reads `reduceThreshold`, `skipThreshold`
and `targetedInvolvementCutoff` from `FatigueConfig.kt`; inspect those fields for
current values rather than introducing separate planner threshold constants.

```text
MIN_DAYS = 2; MAX_DAYS = 6
MIN_SETS = 1; MAX_SETS = 8
CUSTOM_EQUIPMENT_RANK = 20
```

`PreferredWeekdaysRepository` (`:core:userdata`) stores undecided (`null`) or 2–6 preferred weekdays.
`SqlDelightPreferredWeekdaysRepository` saves a selection and its planning frequency atomically;
clearing to undecided preserves frequency. It creates or modifies no training block. The Routines
activation dialog resolves the saved preferences when it opens and uses the Mon/Wed/Fri
`DefaultWeekdays` while they are undecided or when the read fails; opening it writes nothing and
confirmation remains
explicit. The Plan tab's Start-block scheduler still derives its weekdays from the plan rather than
from these preferences.

`SplitResolver` resolves AUTO to FULL_BODY for 2–3 days, UPPER_LOWER for 4,
and PUSH_PULL_LEGS otherwise. Foci cycle through the selected split.

`PeriodizationConfig` defaults:

```text
cycleLength = 4
deloadWeek = 4
deloadVolumeScale = 0.7
deloadIntensityScale = 0.8
isDeload(weekNumber) = weekNumber == deloadWeek
nextWeek(currentWeek) = (currentWeek % cycleLength) + 1
```

A week is an accepted-plan ordinal, not a calendar week. Deload sets are rounded
and bounded to at least one. The next request advances from the latest accepted
plan; progression pauses increments when that accepted plan is a deload.
