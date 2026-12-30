# Integration audit fix plan — 2026-12-30

**Status: implemented and verified 2026-12-30; independent review pending.** Baseline: `main` at
`f34f6b17` (clean apart from the two untracked audit/plan documents). Source evidence:
[integration-audit-2026-12-30.md](integration-audit-2026-12-30.md), including the independent
validation section. The user accepted the recommended decisions on 2026-12-30: **D1 Option A,
D2 Option A, D3 Option A, D4 Option A**, and Chunk 1 includes `name` in the planning fingerprint.
Implementation and the final host/migration/lint/build matrix passed; no push, release or review
verdict is authorized by this record. A release number is not assigned here; fold the work into a
named release only if separately approved.

The plan follows the validation order: mechanical findings first (`F-01`, `F-03`, `F-05`,
`F-06`), then the design-gated findings (`F-02`, `F-04`, `F-07`, plus D4) with the settled
choices below.

## Settled decisions (2026-12-30)

### D1 — F-02: merge and custom equipment

**Settled: Option A (merge custom equipment definitions).**

The merge currently carries custom exercises and overrides while leaving custom equipment
definitions behind, allowing references to equipment that does not exist on the target and a
self-export that fails restore validation.

- **Option A (recommended): merge custom equipment definitions.** Add non-built-in
  `file.equipment` rows to the add-only merge selection and insert them beside the merged custom
  exercises/overrides. Custom equipment ids are name-derived and stable
  (`SqlDelightEquipmentRepository.add` uses `uniqueId(trimmed.toEquipmentId())`), so
  insert-if-absent by id carries the same "same id means same entity" semantics as custom
  exercises; the validator already checks the incoming custom rows (built-in id conflicts and
  `maxWeightKg` finiteness), so the definitions arrive pre-validated. Insert the equipment rows
  before their dependent custom exercises/overrides in the merge transaction. Keep local wins on
  id collision. Leave equipment profiles, ceilings, stations and `selectedEquipment` local
  (profiles remain excluded): `selectedEquipment` is a device-local preference like settings,
  not a catalog definition, so a merged exercise stays unavailable until the user selects the
  equipment in their profile. The merge summary must say that and must include the new custom
  equipment row count in its merged/kept-local disclosure so the summary stays honest. This
  preserves merged custom exercises and keeps the target export restorable.
- **Option B: exclude dependent records.** Drop custom exercises/overrides that require a
  custom equipment id absent locally, and drop/disclose all dependent records (sets, preferences,
  notes, exclusions, personal records, etc.) so no dangling references remain. Larger and loses
  user records at merge time; not recommended.

### D2 — F-04: kg-only weight fields

**Settled: Option A (full conversion in one careful, unsplit chunk; no partial conversion).**

Equipment max weights, station min/max/increment grids, personal-record weights, and the routine
progression step, ordered set-target loads/rounding and cluster segment loads are labeled and
parsed in kilograms regardless of the weight-unit preference.

- **Option A (recommended if the setting should be uniform): convert these surfaces to the
  selected display unit in one careful chunk (do not split).** Display and parse through
  `WeightUnit`; continue storing canonical kilograms and leave the loading inventory's own native
  unit independent. The conversion covers progression step, ordered set-target start/end/round-to
  loads, cluster loads, station min/max/increment and grid summaries, personal-record weights and
  equipment max-weight fields, plus localized strings and tests. It must also settle rounding
  semantics: a `round-to (kg)` step and a station increment do not map cleanly to pound steps, so
  the chunk must define whether the user enters/labels those steps in the selected unit and how
  the canonical kg round-trip is preserved. A partial conversion would make a single screen mix
  units and is explicitly out of scope. Update the living docs to match.
- **Option B: keep them deliberately kg-only.** Make the exception explicit in living docs and
  tests/copy, and record it in `docs/open-items.md` as an intended limitation (like the device
  rating kg exception), with no conversion. Small change; leaves the unit setting inconsistent
  across screens but removes it as an unresolved gap.

### D3 — F-07: onboarding after “Remove all app data”

**Settled: Option A (route to setup immediately after reset completion, with honest copy).**

`ALL_DATA` resets setup to `PENDING/WELCOME`, but the running process stays in the shell and only
the next launch enters onboarding.

- **Option A (recommended): route to setup immediately after the reset succeeds.** Trigger explicit
  navigation from the reset completion in the Settings flow (where `StorageDataSection` already runs
  it), keeping `claimAutomaticEntry`'s one-shot guard untouched so backing out of onboarding does
  not re-arm automatic entry. Keep the next-launch `PENDING` behavior as a fallback. Update status
  copy/tests. Caveat: routing does not by itself purge other tabs' retained ViewModels, so a user
  returning to an old tab can still see cached UI until the next process launch; the completion
  copy should acknowledge that a full refresh happens on next launch, and this stale-cache problem
  is tracked separately as D4 rather than folded into D3.
- **Option B: keep next-launch onboarding and state it.** Change the post-reset status message to
  say to close and reopen HydraFit to set up; minimal scope, no navigation change.

### D4 — stale retained ViewModels after a full reset (separate from D3)

**Settled: Option A (reset shell/navigation state after a successful `ALL_DATA` reset).**
Nav-reset care is required so tab save/restore state (`navigateToAppTab`) cannot resurrect old
entry state; app-lifetime Koin coordinators are re-read from flows and are out of scope.

Even with immediate onboarding routing, retained back-stack ViewModels from before the full reset
can still show cached UI after setup completes. D3's copy can disclose this without fixing it.

- **Option A: reset the shell/navigation state after a successful `ALL_DATA` reset** so old tab
  view-model stores are torn down along with the rest of the session. This is the clean fix but
  requires care with the setup-entry guard and saved tab state; verify no old route can restore
  stale data after setup.
- **Option B: accept and document it.** Keep the current one-shot entry guard and rely on the
  next process launch for a clean shell; say so in the completion copy/open items. Smaller and
  lower risk; stale tabs remain until restart.

## Mechanical chunks (ready for approval once this plan is accepted)

### Chunk 1 — F-01: observe catalog edits in SplitBuilder

- **Finding:** `SplitBuilderViewModel` never collects `ExerciseCatalog.observeAll()`, and the
  planning fingerprint omits raw involvement weights and `isUnilateral`; displayed names/basis and
  deterministic-draft Regenerate therefore go stale after catalog edits.
- **Files (expected):** `feature/splitbuilder/.../SplitBuilderViewModel.kt`,
  `SplitBuilderScreen.kt`/`SplitBuilderUiState.kt` only if display wiring requires it,
  `feature/splitbuilder/src/commonTest/.../SplitBuilderViewModelTest.kt`.
- **Changes:**
  1. Subscribe to `exerciseCatalog.observeAll()` for the ViewModel lifetime and fold catalog
     emissions into the existing input collection without replacing a displayed/accepted plan.
  2. On catalog emission refresh `exerciseNames` and `exerciseLoadBasis`; recompute
     `canRegenerate` for a deterministic draft against the stored last request (matching the
     post-generation rule), so edits unlock Regenerate.
  3. Extend `fingerprintOf`'s catalog signature with sorted `involvements` weights,
     `isUnilateral`, and `name`. A pure rename unlocks Regenerate because the generated plan
     embeds exercise names (settled 2026-12-30); pin this in the test. Refresh displayed names
     immediately on catalog emission as well.
  4. Preserve the existing "source refresh never replaces an accepted plan" and deterministic
     relock tests.
- **Regression tests:** catalog override/custom edit unlocks Regenerate for a deterministic
  draft; involvement-only weight change (without crossing primary/secondary threshold) unlocks;
  unilateral change unlocks; rename refreshes display without unexpected regeneration; accepted
  plan remains displayed; no duplicate generation on emission.
- **Docs:** update the SplitBuilder/planner behavior note if the catalog observation contract is
  documented (and the mechanics reference if affected).

### Chunk 2 — F-03: live decimal format outside open editors

- **Finding:** seven long-lived ViewModels freeze `PresentationNumberFormat` at construction,
  violating the documented rule that open editors freeze format while display text/new editors use
  the live locale format.
- **Files (expected):** `SplitBuilderViewModel.kt`, `RoutinesViewModel.kt`,
  `EquipmentProfilerViewModel.kt`, `CardioViewModel.kt`, `BodyWeightViewModel.kt`,
  `WorkoutLoggerViewModel.kt`, `OnboardingViewModel.kt` plus their UI-state/editor-state classes
  where the captured format lives; affected feature tests.
- **Changes:**
  1. Keep the injected `numberFormatProvider` seam, but stop reading it once for the ViewModel's
     lifetime.
  2. Capture the provider result inside each open editor/dialog state when it opens, so a locale
     change mid-edit cannot reinterpret typed text; use the live provider/current composition
     format for display values and newly opened editors.
  3. Update state factories and prefill/parse paths to carry the per-editor format rather than the
     ViewModel field.
- **Regression tests:** after changing the provider format, a newly opened editor uses the new
  separator; an already-open editor retains its original separator and value meaning; display
  text and newly generated prefills use the live format; existing comma-locale tests stay green
  across split-builder, routines, equipment, cardio, body weight, logger and onboarding.
- **Docs:** reconcile `docs/architecture.md` §1.28 with the per-editor capture rule and update
  affected mechanics reference notes if wording changes.

### Chunk 3 — F-05: freeze the unit in open editors

- **Finding:** changing the unit while a retained editor is open lets Body Weight, Cardio, and the
  SplitBuilder distance measure dialog reinterpret existing digits under the new unit.
- **Files (expected):** `BodyWeightViewModel.kt`/`BodyWeightUiState.kt`,
  `CardioViewModel.kt`/`CardioUiState.kt`,
  `SplitBuilderViewModel.kt`/`SplitBuilderUiState.kt`, and their feature tests.
- **Changes:** follow the existing `RoutineEditorState` pattern: store the display unit in each
  open editor/dialog state when it opens, label/preview with that captured unit, parse/convert on
  submit with the same captured unit, and use the current preference only for new editors/lists.
  This keeps open digits stable while units changed elsewhere still update lists and new editors.
- **Regression tests:** switch weight/distance unit while each editor is open; the typed digits
  keep their original meaning and label; closing/reopening seeds the current unit; list display
  updates live.
- **Docs:** update the mechanics presentation/unit note if needed.

### Chunk 4 — F-06: refresh exercise details on reopen

- **Finding:** `ExerciseDetailsViewModel.load()` no-ops for the same exercise id, so muscles and
  last-session performance stay cached across reopen.
- **Files (expected):** `feature/logger/.../ExerciseDetailsViewModel.kt`,
  `ExerciseDetailsDialog.kt` if the load key/effect needs adjustment,
  `feature/logger/src/commonTest/.../ExerciseDetailsViewModelTest.kt`.
- **Changes:** reload when the dialog opens for an exercise even if it is the same id, with a
  request/generation guard so a late response cannot overwrite a newer open or exercise change;
  keep the existing no-details fallback and don't attach writes. Optionally observe catalog/performance
  through existing read paths if live refresh while open is wanted; the minimum is fresh data on
  each open.
- **Regression tests:** reopen the same exercise after a new set shows updated performance;
  reopening after a muscle/override edit shows updated muscles; stale load result cannot publish
  after dismissal/exercise switch; failures still fall back without crashing.

## Design-gated chunks (decisions settled: D1 A, D2 A, D3 A, D4 A)

### Chunk 5 — F-02: backup merge equipment dependency

- **Files (expected, Option A):**
  `core/domain/.../backup/BackupMergeModels.kt`, `BackupMergePolicy.kt`,
  `core/database/.../SqlDelightBackupRepository.kt`, backup preview strings/UI if counts or copy
  change, `BackupMergePolicyTest.kt`, `SqlDelightBackupRepositoryTest.kt`, plus backup docs.
- **Changes:** add non-built-in custom equipment to merge keys/selection application
  (`customEquipmentToInsert`); insert only rows whose ids are not locally present, before
  dependent custom exercises/overrides; count kept-local equipment; include the new custom
  equipment row count in the merge preview disclosure; keep profiles, ceilings, stations and
  `selectedEquipment` unchanged; make the merge summary state that a merged exercise using merged
  equipment stays unavailable until the user selects that equipment in their profile; validate
  the resulting target export through `PreviewBackupUseCase`.
- **Regression tests:** merge a backup with a custom exercise/override requiring custom
  equipment; merged equipment and exercise resolve, with the exercise unavailable until selected;
  target export re-validates successfully; re-merge adds nothing; id-collision keeps local
  equipment and local selection; merge summary counts/disclosure include equipment; existing
  merge exclusion counts/copy updated.

### Chunk 6 — F-04: weight-unit coverage (Option A or B)

- **Option A files (expected, one careful chunk — no partial conversion):**
  `feature/equipment/.../EquipmentProfilerViewModel.kt`, `EquipmentProfilerUiState.kt`,
  `EquipmentProfilerScreen.kt`, equipment strings in all five languages and tests;
  `feature/routines/.../RoutinesViewModel.kt`, `RoutinesScreen.kt`,
  `ClusterPrescriptionDialog.kt`, routine strings in all five languages and tests; update the
  display/parse paths, rounding semantics (round-to step and station increments in the selected
  unit while preserving canonical kg) and architecture/mechanics docs. Keep stored kg and the
  loading inventory's native unit semantics unchanged.
- **Option B files:** docs (`docs/open-items.md` intended-limitations entry) and tests
  documenting the deliberate kg-only exception, with no UI conversion.
- **Tests:** unit conversion round-trips and localized decimal parsing for every changed surface
  (including non-exact kg↔lb rounding cases); inventory native-unit behavior unchanged;
  translation parity stays green.

### Chunk 7 — F-07: full-reset onboarding outcome (Option A or B)

- **Option A files (expected):** `shared/.../App.kt` or a shell navigation hook,
  `feature/settings/.../StorageDataViewModel.kt`/`StorageDataSection.kt`,
  `OnboardingEntryViewModel.kt` only if startup entry needs adjustment, settings/onboarding tests.
  Trigger explicit setup navigation from reset completion while leaving `claimAutomaticEntry`'s
  one-shot guard untouched; completion copy should note that existing tabs fully refresh on the
  next launch if D4 chooses Option B.
- **Option B files:** settings strings in all languages and any status-message tests.
- **Tests:** full reset success produces the chosen navigation/copy outcome; failed reset does
  not navigate; next-launch `PENDING` behavior remains; backing out of setup does not re-trigger
  automatic entry; settings/onboarding route tests stay green.

### Chunk 8 — D4: stale retained ViewModels after full reset (only if D4 Option A)

- **Files (expected):** `shared/.../App.kt` navigation/shell composition and any reset callback
  from Settings; tests covering tab/back-stack reset and onboarding entry guard.
- **Changes:** after a successful `ALL_DATA` reset and setup completion, tear down old tab
  back-stack/NavBackStackEntry ViewModel stores or reset the shell navigation root so no old route
  restores cached UI; keep `claimAutomaticEntry` one-shot behavior and verify no stale data is
  shown. If D4 Option B is chosen, this chunk is omitted and the limit is documented instead.

## Verification and process

- Each chunk: scoped ktlint format pass, separate `ktlint<SourceSet>Check`, affected module host
  tests with the bounded Gradle wrapper, and relevant existing regression suites. Re-run failures
  fresh; no inherited/UP-TO-DATE result counts as verification.
- Final integration boundary: fresh full matrix (`testAndroidHostTest`,
  `:core:database:verifySqlDelightMigration`, `ktlintCheck`, `:androidApp:assembleDebug`,
  `:shared:compileKotlinIosSimulatorArm64`, `:core:network:compileKotlinIosSimulatorArm64`, Koin
  graph checks as available). UI checks on a verified debug emulator only if requested/needed;
  preserve existing release-verification limits.
- Living docs updated in the same chunk as behavior: `docs/architecture.md`, affected
  `hydrafit-mechanics` references, `docs/qa.md` evidence when checks run, and release notes only
  if the user names a release.
- Commit discipline: default is verify → show status/diff → wait for explicit commit approval per
  commit; if the user approves this plan as a work chunk, create atomic exact-path commits at each
  verified chunk boundary and still gate push separately. No push, tag, release or review verdict
  is authorized here.
- An independent read-only review can be requested after the chunks; review findings and fixes
  remain separately gated.

## Not included

- Any behavior change beyond F-01…F-07 and the settled boundaries in the audit (frozen
  plans/blocks, category split for history/planning, documented midnight/language-search limits).
- Version-number assignment, release notes, publication, new dependencies, module-graph changes,
  schema migrations or CI changes.
