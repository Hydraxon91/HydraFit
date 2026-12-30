# Integration audit — 2026-12-30

## Scope, evidence and approval

The user asked whether `v0.16.0` is on `main` and, if so, to switch to `main` and run a
comprehensive read-only analysis of how well each system is integrated with the others
— especially whether changing one variable updates every dependent surface.

Branch state at the time of the audit:

- `main` was switched from `feature/0.16.0-release-ledger` and fast-forwarded to
  `f34f6b17` (matching `origin/main`), the merge of PR #81 containing 0.16.0.
- `7d7a13ec` (`docs: record v0.16.0 publication`) exists only on
  `feature/0.16.0-release-ledger` / `origin/feature/0.16.0-release-ledger`. `main`'s
  `PLANS.md` still says **IN PROGRESS** at line 125 even though
  `docs/release-notes/v0.16.0.md` is present.
- The working tree was clean at the start and end of the source audit.

Source baseline: `f34f6b17`.

The analysis was static and read-only. No builds, tests, migrations, restores, phone
access or emulator interactions were performed. **Confirmed** means directly traced in
the current source, not reproduced on a device. This is a bounded integration review,
not exhaustive clearance of every system or combination. It records existing behavior;
it does not establish which release introduced each item. Findings follow
[review discipline](review-discipline.md). No commit, push or publication is
authorized by this record.

## Integration scorecard

| Variable / change | Consumers that react automatically | Notes |
| --- | --- | --- |
| Weight unit | Logger inputs, history, records, progress charts, body weight, cardio, routines list/main weights, split-builder display | Several kg-only surfaces remain; see F-04 and F-05 |
| Distance unit | Logger, history, cardio, progress, routines editor, split-builder display | An open split-builder measure dialog can reinterpret a typed value; see F-05 |
| Language / decimal format | Compose resources recompose via activity recreation; exercise/equipment names read in composition; notification text uses the process locale | Long-lived ViewModels keep the old decimal format; see F-03 |
| Theme / colour mode | `AppThemePreferenceStore` `StateFlow` at `App.kt` | Live |
| Body weight | Body-weight screen, pull-strength comparison, backup/restore, clear category | Not fed into planner weights (documented open item) |
| Goal / days-per-week / engine / sharing | `SqlDelightWorkoutPlanSourcesRepository` combines these into `WorkoutPlanSources`; SplitBuilder recalculates and enables Regenerate | Accepted/active plans stay frozen by design |
| Equipment profile / selection / ceilings / loading inventory / stations | Plan sources (profile revision plus all fields), logger calculator/drafts/pickers, exercise availability, replacement validation | Profile switch bumps revision; backup includes profiles, stations and inventory. Merge has a dependency gap; see F-02 |
| Exercise catalog (custom adds/edits/deletes, built-in overrides, exclusions, preferences) | Catalog flows in logger, fatigue, progress, history, routines and replacement validation; search projection refreshed by every writer; custom-exercise dedupe remaps references | SplitBuilder does not observe catalog edits; see F-01. `ExerciseDetailsViewModel` caches; see F-06 |
| Logged set add/correct/delete | Fatigue (`loggedSetsFlow` combines exercise, override and set rows), progression-history invalidation anchor, progress charts/history, weekly summary, post-workout records, planner inputs | Good; corrections and imports flow through the same queries |
| Plan accept / slot swap / measure edit / delete | Plan history observers, weekly-summary latest plan, active block via `ApplyPlanEditToActiveBlockUseCase` (pending unstarted occurrences only), guided-target clearing when prescription changes, volume explanation invalidation on substitution | Slot edits carry into the active block; deletion clears source-plan provenance |
| Routine template edit/delete/activate | Template list, delete guarded against any activation reference, activation snapshots frozen prescription | Template edits intentionally do not rewrite active activations |
| Occurrence replace / measure change / guided targets | Replacement and measure guard recorded/started slots; `update()` clears guided targets when targets change; rest/reminder coordinators observe schedule, occurrences, sessions and preferences | Comprehensive; frozen-context boundaries hold |
| Reminders / rest alerts | App-lifetime coordinators in Koin observe preferences, schedule/occurrences, sessions, countdown, guided flag and delivery changes; boot/timezone receiver revalidates | Good |
| Backup / restore | Versioned JSON across all tables; local-only `reminderDelivery`/`restCountdown` cleared; staged apply before writers at startup; seeding/dedupe/backfills run after | Replace path comprehensive; merge has F-02 and minor disclosure limits |
| Clear data categories | Single-transaction clears in FK order; guard on referenced custom exercises; re-seeds equipment profile; clears staging on all-data reset | Category boundaries and onboarding timing need confirmation; see F-07 |
| Startup / migrations | `ApplyStagedBackup` → seed exercises → seed equipment → custom dedupe → session backfill → search backfill → ready | Ordering is correct; the 0.16 `PlanHistory.sq` diff is query-only (no missing `.sqm`) |

## Findings

### F-01 — SplitBuilder does not observe catalog edits; its fingerprint also misses some catalog fields

- **Severity/status:** major / confirmed.
- **Source:** `feature/splitbuilder/src/commonMain/kotlin/com/hydrafit/app/feature/splitbuilder/SplitBuilderViewModel.kt:112-145, 1027-1092, 1311-1355`.
- **Expected:** editing a built-in override or custom exercise re-enables Regenerate for a
  deterministic draft and refreshes displayed names/catalog facts.
- **Actual/evidence:** the `init` block subscribes to plan history, active activation,
  distance unit, parameter preferences and `observeWorkoutPlanInputs`, but never
  subscribes to `ExerciseCatalog.observeAll()`. The comment at `1311-1313` says the
  catalog is folded into the fingerprint so editing an exercise re-enables Regenerate
  even though plan sources do not observe the catalog, but there is no catalog emission
  to trigger recomputation. `fingerprintOf` (`1315-1355`) includes
  `primaryMuscles`, `secondaryMuscles`, equipment, pattern, custom flag and load
  capability, but not the raw involvement weights or `isUnilateral`.
- **Impact:** for an unaccepted deterministic draft, Regenerate stays disabled until
  another observed flow emits; SplitBuilder's `exerciseNames` / load-basis maps can
  remain stale after a rename or catalog edit. Accepted plans already have
  `canRegenerate = true`, so the main impact there is stale displayed data.
- **Remediation classification:** mechanical integration gap relative to the comment and
  documented behavior; verification should cover catalog observation and fingerprint
  fields.

### F-02 — Backup merge can create references to custom equipment it does not merge

- **Severity/status:** major / confirmed by code trace.
- **Source:** `core/domain/src/commonMain/kotlin/com/hydrafit/app/core/domain/backup/BackupMergePolicy.kt:67-70, 119-136`; `core/database/src/commonMain/kotlin/com/hydrafit/app/core/database/SqlDelightBackupRepository.kt:690-700, 816-827`; `core/domain/src/commonMain/kotlin/com/hydrafit/app/core/domain/backup/BackupValidator.kt:300-310, 352-365, 740-744`.
- **Expected:** a merge never introduces a record whose referenced equipment identity does
  not exist locally, or it excludes/discloses dependent records.
- **Actual/evidence:** `BackupMergePolicy` selects `exerciseOverrides` and
  `customExercises` using only local exercise-id presence. Merge does not carry
  `file.equipment` custom rows or `selectedEquipment`, yet inserts the selected custom
  exercises and overrides. The restore validator builds `knownEquipment` from built-in
  equipment plus custom equipment present in the file and rejects any custom
  exercise/override whose `requiredEquipment` token is absent.
- **Failure mode:** the source backup contains a custom exercise or override requiring
  custom equipment tag `CUSTOM_X`; merging on a target without `CUSTOM_X` inserts the
  exercise/override but not the equipment row. The exercise becomes unusable there, and
  the target's next exported backup fails its own restore validation with
  `UNKNOWN_CATALOG_ID` because `CUSTOM_X` is absent from `file.equipment`.
- **Data impact:** no existing data is lost, but merged rows reference missing catalog
  identities and the resulting self-export is rejected on restore.
- **Remediation classification:** design decision. Either merge custom equipment catalog
  rows too, or filter/skip dependent records and disclose the omission (equipment
  profiles are already explicitly outside merge v1 scope).

### F-03 — Language change leaves ViewModels with the old decimal separator

- **Severity/status:** medium / confirmed.
- **Source:** `AndroidAppLanguage` recreation in `androidApp/src/main/kotlin/com/hydrafit/app/MainActivity.kt:40`; ViewModel survival noted in `docs/architecture.md:1764-1766`; frozen formats at `SplitBuilderViewModel.kt:81-82`, `RoutinesViewModel.kt:74-78`, `EquipmentProfilerViewModel.kt:55-59`, `CardioViewModel.kt:44-51`, `BodyWeightViewModel.kt:48-54`, `WorkoutLoggerViewModel.kt:144-150`, `OnboardingViewModel.kt:71-75`.
- **Expected (per `docs/architecture.md:1693-1698`):** each open editor freezes its
  format so a locale change mid-edit cannot reinterpret typed text; display text and
  newly opened editors use the live locale format.
- **Actual/evidence:** those ViewModels capture `PresentationNumberFormat` once at
  construction and never observe `AppLanguageStore`. Activity recreation retains them
  across a language change. `LoggerLoadingCalculatorViewModel` is not affected because
  it calls `numberFormatProvider()` per calculation (`84`).
- **Impact:** after switching e.g. English → German, retained ViewModels continue
  seeding new dialogs and parsing typed values with `.` instead of `,`; entering the
  new locale separator in a freshly opened editor can be rejected, and prefilled display
  text uses the old separator until the process or ViewModel is recreated.
- **Remediation classification:** mechanical correction if the documented contract is
  authoritative (freeze per open editor, not per ViewModel lifetime).

### F-04 — Weight-unit preference is not applied to equipment weight fields and routine progression/target editors

- **Severity/status:** medium / confirmed; likely partly deliberate and needs a product
  decision.
- **Source:**
  - Equipment strings: `feature/equipment/src/commonMain/composeResources/values/strings.xml:35, 105, 246-253`
    (`Max weight (kg)`, `Best weight (kg)`, station min/max/increment and grid summary);
    PR row `EquipmentProfilerScreen.kt:614`; parsing at
    `EquipmentProfilerViewModel.kt:179-199, 295-323, 385-462`.
  - Routine editor strings: `feature/routines/src/commonMain/composeResources/values/strings.xml:54-57, 73-75, 84-85, 111, 117`
    (`Load step (kg)`, `Start/End load (kg)`, `Round to (kg)`, cluster load summaries);
    UI at `RoutinesScreen.kt:1502, 1626, 207, 1710`; parsing in `RoutinesViewModel.kt`
    around 459, 553, 939, 1375-1391.
- **Expected:** the weight-unit setting governs user-facing weight input and display.
- **Actual/evidence:** primary screens observe `WeightUnitRepository`, but these
  surfaces hardcode or label kg and parse/store the entered number as kilograms. A user
  who selected pounds sees routine/logger/history/progress weights in lb while
  equipment ceilings/stations/PRs and routine progression, ordered set-target and
  cluster load fields remain kg-only.
- **Impact:** cross-screen unit inconsistency; because labels explicitly say “kg”, it
  may be an intentional limitation rather than a mislabel. `Device rating (kg)` is
  separately documented as deliberate and is not counted here.
- **Remediation classification:** design decision (apply the display unit everywhere or
  document/kg-only fields as an explicit exception).

### F-05 — Unit change can reinterpret an open editor in retained screens

- **Severity/status:** minor / confirmed by code path; requires switching units while an
  editor state survives in a retained ViewModel (tab save/restore path in `App.kt`).
- **Source:** `BodyWeightViewModel.kt:72-73, 159-177`; `CardioViewModel.kt:70-71, 315`;
  `SplitBuilderViewModel.kt:123-124, 797, 876`. Contrast: `WorkoutLoggerViewModel.kt:378-392`
  converts open text on unit flow; `RoutinesViewModel.kt:1299-1345` freezes
  `editor.unit`/`editor.distanceUnit` when opening the editor.
- **Expected:** an open editor's digits are never reinterpreted under a new unit.
- **Actual/evidence:** `BodyWeightViewModel` updates only `state.weightUnit` on
  `unitFlow`, while `onEditorSubmit` parses the existing editor text against the new
  unit. `CardioViewModel` does the same for `distanceUnit`. `SplitBuilderViewModel`
  seeds the distance measure dialog in the display unit at open, but confirms with the
  current `state.distanceUnit`.
- **Impact:** if units change while the editor is open, the same digits can be saved as
  a different value. Low likelihood because units are changed from Settings, but the
  behavior differs across screens.
- **Remediation classification:** mechanical correction consistent with the logger's
  unit-change handling.

### F-06 — Exercise details cache is never refreshed for the same exercise

- **Severity/status:** minor / confirmed.
- **Source:** `feature/logger/src/commonMain/kotlin/com/hydrafit/app/feature/logger/ExerciseDetailsViewModel.kt:34-44`;
  `ExerciseDetailsDialog.kt:30-31`; `WorkoutLoggerModule.kt:45`.
- **Expected:** reopening the exercise instructions reflects current muscles and current
  performance after new sets are logged or the exercise is edited.
- **Actual/evidence:** `load()` returns early when `loadedFor == exerciseId`; the
  ViewModel is a root/NavBackStackEntry-scoped `koinViewModel`, so the dialog reuses the
  same cached details on reopen.
- **Impact:** reopen the exercise instructions after logging a new set or editing its
  muscles/override and the dialog shows stale performance/muscles until the process or
  route ViewModel is recreated.
- **Remediation classification:** mechanical correction (observe/reload rather than
  keying on the first load).

### F-07 — “Remove all app data” resets setup to PENDING but the running app stays in the shell

- **Severity/status:** minor / confirmed; behavior/UX decision needed.
- **Source:** `core/database/src/commonMain/kotlin/com/hydrafit/app/core/database/SqlDelightDataManagementRepository.kt:189-191`;
  `feature/onboarding/src/commonMain/kotlin/com/hydrafit/app/feature/onboarding/OnboardingEntryViewModel.kt:26-60`;
  `OnboardingNavigation.kt:129-134`; `feature/settings/src/commonMain/composeResources/values/strings.xml:371`;
  `shared/src/commonMain/kotlin/com/hydrafit/app/App.kt:277-286`.
- **Expected:** either immediately route to setup after a full reset, or tell the user
  that setup happens after reopening.
- **Actual/evidence:** the database resets `setupState` to `PENDING/WELCOME`, and the
  current screen only shows “All app data removed.” `OnboardingEntryViewModel` reads
  disposition once and `claimAutomaticEntry()` is one-shot per process, so automatic
  setup entry only occurs on the next process launch. `openSetup` remains a manual
  Settings action.
- **Impact:** after a full reset the user remains in the old shell with empty data and
  no restart instruction; retained ViewModels can also hold cached UI state until
  recreated. The next launch enters onboarding.
- **Remediation classification:** design/UX decision (immediate navigation or restart
  prompt vs treating next-launch onboarding as intended and updating status copy).

## Boundaries and known limits observed

- Accepted plans and active blocks are deliberately frozen when goals, equipment,
  preferences, exclusions, logs or catalog change; SplitBuilder exposes Regenerate
  instead of rewriting them. There is no “active block is stale” warning outside
  SplitBuilder, so changing equipment/goal after scheduling needs that behavior
  confirmed.
- `WORKOUT_HISTORY` clear removes sets/sessions/session notes/cardio/cluster rows but
  leaves schedule occurrence statuses (`FINISHED`, etc.) and import provenance intact
  (`SqlDelightDataManagementRepository.kt:65-71`; `WorkoutImport.sq` comments explicitly
  keep provenance so removed imported history is not resurrected). The test
  `clearingWorkoutHistoryRemovesOnlyHistory` pins this category split, but the active
  block can then show completed progress with an empty history.
- `EXERCISE_DATA` clear removes overrides/notes/preferences/exclusions/custom definitions
  and custom rest overrides, but keeps built-in per-exercise rest overrides and global
  warm-up overrides; likely intentional category boundaries.
- Backup merge excludes full-graph plans/routines/activations/occurrences/equipment
  profiles and does not carry singleton fields such as body-weight goal, rest/guidance/
  reminder preferences, weekdays, warm-up overrides or setup. The UI’s “other setup
  preferences also stay as they are” covers this generally, but the excluded count only
  counts `settings` plus `scheduleState`, not those other rows.
- Documented limits already in `docs/open-items.md`: the weekly card does not roll over
  at midnight; history search IDs do not refresh after a language change; released APK
  runtime remains unverified; device rating kg is intentionally not unit-converted.

## Independent validation — 2026-12-30

A second read-only static pass validated every finding above before fixing, against the
same baseline (`main` at `f34f6b17`, re-confirmed at validation time). Verdicts are
`CONFIRM` (directly traced in current source), `DOWNGRADE`, `DISPUTE`, or `NEEDS_CODE`;
all seven findings were confirmed with no severity mismatches. Evidence anchors were
re-checked line by line; discrepancies found during validation are noted per finding.

| ID | Verdict | Severity | Risk / gap noted at validation |
| --- | --- | --- | --- |
| F-01 | CONFIRM | major | Fingerprint also omits `name`; involvement-only edits stay invisible even once catalog observation is added |
| F-02 | CONFIRM | major | Also drops `selectedEquipment`; integrity-only, no data loss, as stated |
| F-03 | CONFIRM | medium | All seven ViewModels verified frozen; logger loading calculator unaffected as stated |
| F-04 | CONFIRM | medium | "(kg)" labels disclose the limit; partly deliberate, needs product decision |
| F-05 | CONFIRM | minor | Low likelihood, but inconsistent with logger/routines unit-change handling |
| F-06 | CONFIRM | minor | Dialog receives fresh instructions via composition; only cached muscles/performance go stale |
| F-07 | CONFIRM | minor | `claimAutomaticEntry` one-shot guard verified; next-launch onboarding works |

Fix order (mechanical before design-gated): **F-01, F-03, F-05, F-06, F-02, F-04, F-07**.

### Validation evidence

- **F-01:** `SplitBuilderViewModel` init (`SplitBuilderViewModel.kt:111-152`) subscribes
  plan history, active activation, distance unit, parameter preferences and
  `observeWorkoutPlanInputs` only — no `ExerciseCatalog.observeAll()` subscription
  anywhere in the file. Fingerprint recomputation happens only inside the
  `observeWorkoutPlanInputs` collect (`:1027`, `:1092`), so catalog edits emit nothing.
  `fingerprintOf` (`:1315-1357`) includes id, equipment, muscle sets, pattern, custom
  flag and load capability but omits `involvements` (`Exercise.kt:22`),
  `isUnilateral` (`Exercise.kt:14`) and `name` — the last is an additional gap beyond
  the finding as written, though a rename alone does not change the deterministic plan.
- **F-02:** `BackupMergePolicy.select` (`:67-70`) filters overrides and custom exercises
  by local exercise-id presence only; the selection contains no `file.equipment` or
  `file.selectedEquipment` rows. `SqlDelightBackupRepository.merge` inserts the selected
  custom exercises and overrides (`:690-700`, `:816-827`) without any custom-equipment
  insert. `BackupValidator` builds `knownEquipment` from built-ins plus only the file's
  own custom equipment (`:300-310`) and rejects unknown equipment tokens with
  `UNKNOWN_CATALOG_ID` (`:740-744`), so the target's next export fails its own restore
  validation. Chain traced end to end.
- **F-03:** all seven constructors freeze the format once:
  `SplitBuilderViewModel.kt:82`, `RoutinesViewModel.kt:78`,
  `EquipmentProfilerViewModel.kt:59`, `CardioViewModel.kt:51`,
  `BodyWeightViewModel.kt:54` (in `feature/progress`),
  `WorkoutLoggerViewModel.kt:148`, `OnboardingViewModel.kt:75`.
  `MainActivity.kt:39-40` recreates the activity on language change and
  `docs/architecture.md:1764-1766` itself confirms ViewModels survive that recreation,
  so the documented "display text uses the live format" contract
  (`docs/architecture.md:1695-1696`) is violated for retained ViewModels.
- **F-04:** kg-labeled strings verified at `feature/equipment/.../strings.xml:35, 105,
  246-248, 253` and `feature/routines/.../strings.xml:54, 73-75, 111`.
  `EquipmentProfilerViewModel` has no `WeightUnitRepository` dependency at all;
  `RoutinesViewModel` observes the unit (`:153-155`) but only for list/main display,
  not the progression/set-target/cluster load fields. Because labels explicitly say
  "(kg)", this is plausibly a disclosed limitation rather than a mislabel — the
  product decision the finding calls for.
- **F-05:** `BodyWeightViewModel` (`:72-73`, `:159-177`) updates only
  `state.weightUnit` on `unitFlow` while `onEditorSubmit` parses the open editor text
  against the now-current unit; `CardioViewModel` does the same for `distanceUnit`
  (`:70-71`, `:315`); `SplitBuilderViewModel` seeds the distance measure dialog in the
  display unit at open (`:797`) but converts on confirm with `current.distanceUnit`
  (`:876`). All three re-interpret open digits after a mid-open unit switch; contrast
  paths (`WorkoutLoggerViewModel.kt:378-392`, `RoutinesViewModel.kt:1299-1345`) behave
  correctly.
- **F-06:** `ExerciseDetailsViewModel.load` early-returns on
  `loadedFor == exerciseId` (`:34-38`) and is a `koinViewModel` scoped to the
  surrounding view-model store owner (`ExerciseDetailsDialog.kt:30`), so reopening the
  dialog within the same screen reuses the first load's muscles/performance.
- **F-07:** `SqlDelightDataManagementRepository` resets `setupState` to
  `PENDING/WELCOME` (`:189-191`); `OnboardingEntryViewModel.claimAutomaticEntry`
  (`:43-49`) is guarded by a one-shot `handled` flag for the process lifetime, so
  automatic setup entry after a full reset happens only on the next process launch,
  as the finding states.

This validation changed no source, tests, configuration or data, and authorizes no fix;
each finding still needs its own approved plan under
[review discipline](review-discipline.md).
