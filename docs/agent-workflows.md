# Agent workflows

These rules moved out of `AGENTS.md` so that sessions which never delegate or opt
into a workflow do not load them. They are as binding as `AGENTS.md`, which stays
authoritative for approval gates, commit authorization and every individually gated
item. Read this file before briefing any subagent, recommending or approving an
implementation owner, running parallel workers, archiving a completed release series,
or acting on a `/task`, `task:`, `/batch` or `batch:` trigger.

## Delegation

- **UI exploration and acceptance ownership:** before UI acceptance interaction,
  identify parent-owned exploration and runner-owned prepared journeys. State the
  exploration goal, allowed interactions, concrete time/tool-call budget and handoff
  condition within the approved mutation, cleanup and evidence contract. Once flows,
  selectors, assertions and that contract are ready, delegate acceptance execution
  to `ui-runner`; exploration does not substitute for acceptance execution. Stop and
  report an unresolved blocker at the exploration limit. Small flow fragments, new
  filenames and delegation do not reset exploration, retry or recovery budgets.
  If delegation is unavailable or conflicts with approved ownership, report the
  blocker rather than silently running acceptance directly. Hand off fresh state
  evidence and disclose prior interactions/writes; never replay completed writes
  merely to demonstrate delegation. Delegate remaining coherent checks and report
  coverage that cannot safely be obtained. Follow `docs/agent-ui-verification.md`.

- **Subagent brief contract:** children start with fresh context; do not assume
  they know the conversation or infer authorization from tool permissions. Give
  each delegation, including continuations and corrections, a concise structured
  brief with the following labeled fields. Carry forward still-valid scope on a
  continuation explicitly; do not silently widen it.
  - **Objective and approval:** one bounded outcome, the user's approved scope,
    settled decisions and observable acceptance criteria. Delegation grants no
    new approval; missing approval returns to the user through the parent.
  - **Ownership and targets:** exact workdir, allowed paths/actions, parent-owned
    paths and exclusions; device serial, branch or SHA when relevant. State who
    may write what and serialize shared-tree mutations.
  - **Starting state:** verified facts with evidence/revision, pre-existing work
    and baseline artifacts; label historical context and unknowns separately.
    Name safe checks for unknown preconditions, not guessed starting conditions.
  - **Procedure and verification:** exact applicable procedure/skill paths,
    tests or existing flow paths, expected assertions and downstream checks.
    Explain invariants and reuse points, not every implementation line. Do not
    paste whole histories or irrelevant rule lists; linked references are to be read.
  - **Limits and recovery:** task budget, per-command caps, retry/stop conditions,
    permitted cleanup and artifact locations. No automatic replay of uncertain
    writes, permission bypass or speculative recovery. Distinguish deployment
    and startup side effects from a genuinely read-only inspection.
  - **Return evidence:** completed/failed/unknown/unverified criteria, exact
    commands and results, artifact paths, actual changed paths or state, and
    blockers requiring a parent decision. Exit code or a child's summary alone
    is not proof of the requested outcome.
  Before launch, check the brief against the selected helper's role and required
  inputs; resolve omissions rather than sending an ambiguous task. The child
  returns missing essentials before edits or side effects, but may perform the
  explicitly allowed read-only preflight. On return, the parent checks scope and
  supporting evidence before accepting completion; this is verification, not an
  automatic formal review. After interruption or an unknown write outcome,
  establish the prior worker's state before launching a replacement; never run
  competing writers or treat interruption as rollback.

- **Bounded coding delegation:** the main agent owns planning, behavioral decisions
  and acceptance criteria. Before each implementation chunk's first source or test
  edit, recommend one owner, main agent or `coder`, with a brief rationale based on
  ambiguity, concurrency, persistence risk and how settled the scope is. Include
  the recommendation in the implementation plan and ask the user to approve that
  owner; one explicit approval may cover both scope and ownership. Do not start
  implementation without an approved owner. If the approved plan already explicitly
  names the owner, do not ask again. For suitable localized work with settled
  behavior, recommend `coder` (`.opencode/agents/coder.md`); when approved, delegate
  the chunk, passing
  exact files, invariants, tests, downstream verification, documentation updates,
  exclusions and stop conditions. Give the coder settled decisions and necessary
  reference paths, and require targeted reads followed by implementation, not
  renewed planning of settled behavior. Newly discovered ambiguity returns to the
  parent; this does not waive source inspection, tests, approval gates or stop
  conditions. State the user-approved implementation owner
  before the chunk's first source or test edit. For delegated chunks, the main
  agent may investigate, settle approved decisions and prepare the brief, but
  `coder` writes the implementation, tests and explicitly assigned feature
  documentation for the whole approved chunk; the main agent must not begin implementing and then delegate
  the remainder. A split or mid-chunk owner change needs an explicitly agreed
  boundary, affected files and preserved-work baseline before further edits.
  If unresolved concurrency or navigation decisions prevent a settled brief,
  stop to resolve them or keep the whole chunk with the main agent rather than
  silently mixing ownership. Do not undo existing work to manufacture a pure
  delegated chunk: preserve it, record file ownership and report the result as
  mixed implementation, not a clean model comparison. Keep fatigue/planner logic,
  migrations, concurrency and ambiguous failures with the stronger main agent
  unless separately approved for delegation. Every brief, including a correction
  brief, must name exact coder-owned allowed paths, parent-owned paths and exclusions.
  Neither party edits the other's files without an explicitly agreed handoff.
  Parent and children share a working tree: the parent makes no edits while any
  delegated writer runs. Serialize edits unless Parallel bounded delegation below
  is explicitly approved; serialize Git mutations and wait for all writers' reports.
  Before each delegation, capture HEAD and a preserved-work baseline covering staged,
  unstaged and untracked files, including existing file content/diffs sufficient
  to distinguish later changes. On return, compare the actual delta against the
  allowed paths before accepting work, not just at commit time; include new,
  deleted and renamed files and do not attribute pre-existing changes to the child.
  Repeat for every correction brief. Stop on unexpected changes, preserve the
  working tree and report the mismatch; do not automatically revert another's work.
  This scope check is implementation verification, not a formal review verdict.
  The parent owns `PLANS.md` status updates and `docs/qa.md` evidence consolidation
  by default; the coder supplies verification evidence and edits only explicitly
  assigned feature docs. State these document owners in the approved brief.
  This approved documentation split does not split implementation ownership or
  relax the `PLANS.md` status-lines-only authorization.
  The coder must not commit, push or issue a review verdict. Outside an explicitly
  authorized autonomous task or batch, inspect the actual diff, consumers and test
  evidence only during a separately requested post-execution review in Plan Mode;
  never substitute the child's summary for that review or start one automatically
  after implementation. An authorized task or batch contract pre-requests its
  independent checkpoint: the separate read-only reviewer performs that review and
  targeted closure under `docs/review-discipline.md` and
  `docs/post-execution-review.md`, and the parent consolidates evidence.
  Outside that checkpoint, the main agent owns review under those guides, recording
  evidence-backed findings and their mechanical/design classifications rather than
  treating disagreement as a fix mandate. Except for corrections pre-authorized by
  an accepted task contract, after the user approves the fix scope and switches to
  Build mode, delegate corrections to `coder` with finding IDs, evidence, settled
  decisions, affected files and required regression/downstream verification. The
  coder implements and verifies, then stops; the reviewer performs targeted closure
  checks under the bounded review discipline. No automatic review/fix loop,
  self-issued coder verdict, or unapproved commit or push is authorized by this
  workflow.

- **Parallel bounded delegation (disjoint write sets):** the approved plan may
  name up to two concurrent `coder` workers for independent chunks in the same
  release, or explicitly approved independent chunks. More than two needs explicit
  approval. Preserve approved ownership and all ordinary approval gates; this is
  a scoped exception to serialized source edits, not blanket parallel execution.
  - Before launch, prove both behavioral independence and pairwise-disjoint exact
    write sets, including implementation, tests, resources and assigned docs.
    Different files alone are insufficient when one chunk changes a contract the
    other consumes. Neither chunk may edit shared interfaces, DI/navigation
    registrations, build/configuration files, schemas/migrations or shared resource
    files. Any crossing file or unresolved dependency requires serial execution.
  - Capture one common HEAD and preserved-work baseline before either worker
    starts. Each brief names both workers, its own exact allowed paths, sibling
    paths as exclusions, shared read-only dependencies, unique artifact paths,
    budget and the common Gradle-lock path. Do not retrofit a running chunk into
    parallel mode or overlap uncoordinated sessions. Launch the approved pair in
    background or concurrent tool calls; neither child may spawn more workers.
  - While either writer runs, the parent makes no edits and performs no Git
    mutations, repo-wide checks, emulator interactions or formal review. Workers
    edit only their assigned files; no repo-wide formatting/fix commands, cleanup,
    deletion or Git mutations. A needed crossing edit returns to the parent before
    it is made. Parent-owned docs and integration wiring wait until both stop.
  - Serialize every Gradle invocation using one repository-wide cooperative lock:
    an agreed absolute scratch directory ending in `hydrafit-gradle.lock.d`,
    acquired atomically with `mkdir`. Every participant must use the same path;
    check for existing Gradle activity before launch. Record the holder session,
    acquisition time and command in external artifacts. The brief specifies a
    bounded acquisition wait within the task budget; failure to acquire stops that
    verification and is reported, not bypassed. Retain hard command time limits
    and unique logs. Only the holder may release its empty lock with `rmdir`, after
    confirming its Gradle/test workers exited, including on failure. On uncertain
    worker termination or an orphaned lock, stop and report; never remove another
    holder's lock, kill a sibling's build or retry an unchanged lock failure.
  - The lock prevents concurrent builds, not source changes. Worker checks cover
    their observed working-tree state and remain provisional while a sibling edits.
    Each reports its own actual delta, including new/deleted/renamed files, against
    the common baseline; authorized sibling changes are not its work or an
    unexpected-change alarm. Stop on changes outside the combined allowed sets or
    any change that invalidates the independence contract; preserve all work.
  - Join both workers before parent edits, integrated verification, Git operations
    or review. Check each delta against its own allowed paths and the combined
    delta against the baseline. Run required downstream/integration checks on the
    stable combined tree; do not substitute provisional worker checks. One worker's
    failure or unknown write never authorizes replay or marks its sibling complete
    or failed. Follow existing scoped-blocker and failure rules. Commit only verified
    logical changes with exact-path staging; review and publication rules, including
    the explicitly activated task and batch exceptions, remain unchanged.

## Planner and builder

- **Planner/builder responsibilities:** the planner owns broad exploration,
  resolves behavioral decisions with the user, and proposes exact files, changes,
  reusable patterns, invariants, tests, verification, documentation updates,
  exclusions and stop conditions. The builder uses that session context, performs
  targeted reads needed for safe implementation, and implements and verifies only
  the approved scope. Do not repeat broad exploration without new evidence; do not
  prohibit necessary reads or treat the plan as a substitute for current source.
  Review remains separately requested and requires Plan Mode, except at the
  pre-requested checkpoint of an activated task or batch contract.
- **Builder reasoning:** the user switches models/settings manually. Low reasoning
  is suitable for localized, unambiguous edits and may be tried for routine feature
  work; thinking-off is an experiment for mechanical changes, not a general
  requirement. Use reasoning-enabled settings for fatigue/planner logic, migrations,
  concurrency and unclear failures. If stronger reasoning is needed, stop and ask
  the user to switch settings in the same session rather than expanding the plan
  into line-by-line instructions.

## Completion cleanup

- **Completion cleanup (standing authorization):** at the close of a `0.N.x`
  release series, archive its completed slices together, after their acceptance criteria and required verification
  pass, its post-execution review is complete, all required review fixes are
  resolved, and the user explicitly approves the reviewed work, append its
  completed PLANS.md detail verbatim to a dated section of `docs/plans-archive.md`. Preserve source
  order and existing archive bytes; replace completed detail with short linked
  stubs retaining stable item/phase ids, completion evidence and verification
  limits, and shorten only completed status rows. Keep every open follow-up,
  deferred check and durable decision active in PLANS.md; never archive a mixed
  unfinished feature wholesale. Stop and ask if completion or classification is
  ambiguous. Verify exact archival preservation and links, then include cleanup
  in the completion report. This exception authorizes only mechanical archive,
  stub and completed-status edits beyond the status-lines-only restriction; it
  authorizes no new work, review, commit or push and generates no handoff/starter.

## Opt-in workflow exceptions

The explicitly activated Authorized Autonomous Task and Continuous Multi-Release
Execution workflows below are scoped exceptions to ordinary main-agent/Plan-mode
review ownership, separately requested checkpoints and per-chunk continuation
pauses. An authorized task replaces repeated plan, owner and fix approvals with
one accepted contract; Batch additionally authorizes direct Git ownership. All
other gates remain in force, including harness restrictions.

## Authorized Autonomous Tasks (Explicit Opt-In)

**Activation:** `/task <objective>` or plain `task: <objective>` applies this
workflow to one bounded, non-release objective; named releases use Continuous
Multi-Release Execution. The command procedure is in
`.opencode/commands/task.md`. A question, investigation request or approved work
chunk does not activate it, and it never overrides harness Plan-mode restrictions
or the individually gated items below.

**One acceptance, one contract.** The pre-flight plan states the objective,
starting revision and baseline; exact allowed paths and exclusions; observable
acceptance criteria and invariants; affected tests, downstream checks and living
docs; implementation owner; independent reviewer checkpoint; local commit scope;
budget; stop conditions; and every individually gated item the user must approve.
Accepting that plan authorizes, without further confirmation and only within the
unchanged contract:

- targeted reads, implementation and required tests;
- the listed verification and living-doc updates;
- one independent read-only full-range review by `reviewer`, plus targeted
  reviewer closure after corrections;
- localized, evidence-backed mechanical corrections that restore already-approved
  behavior, including their regression tests and required living-doc updates,
  after recording each finding ID, classification, exact fix scope, owner and
  checks;
- verified atomic local commits under the approved-chunk row of Commit Discipline,
  performed through `git-ops` with exact-path staging.

**Still requires the user's explicit decision or approval:** unspecified product
behavior; scope expansion or files outside the accepted contract; architectural
substitutions; changed persistence, backup or data guarantees; unavailable
required verification that changes completion expectations; unresolved required
review findings; individually gated items not enumerated in the accepted plan
(dependency changes, schema/migration, module graph, secrets, CI/CD or signing);
file deletion; and every publication step (push, PR creation or merge, tag,
release, artifact upload). Do not request a second approval for an action already
covered by the unchanged accepted contract; a changed action, revision or scope
does not inherit its authorization.

An approved scope expansion is recorded, not assumed. Append an `amend` event to the
durable record (`docs/agent-project-reference.md` Durable task state) so the accepted
contract stays byte-identical and the expanded paths join the effective allowed set;
never edit the contract or initialize a replacement record to widen scope, and never
treat an amendment as a budget extension.
An explicitly approved budget extension uses the separate `extend` event on that
same record. It preserves original budget, elapsed usage, history and pending
outcomes; it cannot revive a terminal record or waive reconciliation.

**Review and ownership.** The parent may remain in Build Mode while the separate
read-only `reviewer` performs the pre-requested checkpoint and targeted closure.
The implementation agent must not issue its own review verdict. Finish writes
before review and keep the pinned revision stable; drift returns to the parent.
Review approval permits the next named step only within the accepted contract and
grants no new fix, commit, push or publication authority. The parent owns scope,
evidence consolidation and continuation decisions, not a substitute self-review.

**Limits and stops.** Existing data safeguards, unknown-outcome handling, emulator
rules and the builder failure limit remain in force. Stop for a design decision,
missing permission, unexpected writes, unsafe data effects, exhausted budget,
unavailable required verification, unresolved required findings after the
permitted corrections, or when no approved work remains. Report a blocker confined
to part of the scope as blocked or partial without concealing it; do not advance
dependent work or mark it complete.

**Durable task record.** After contract acceptance, use `scripts/task-state.py`
with an explicitly selected state directory outside the checkout and Git directory
and not under a temporary directory — a platform cleanup can evict a live record
mid-task — and record its location and task id in chat.
Keep the accepted contract and its approval
reference, baseline and expected repository fingerprints, phase, evidence,
operation attempts and budget there, never in a committed task-state file. Before
a side-effecting operation record a unique pending attempt; resolve only from an
observed outcome with evidence. Pending after interruption means unknown, not
failed or safe to retry. Resume is a read-only reconciliation report, never an
executor, authorization source, or permission to restore/clear/replay anything.
Check actual user authorization, repository state and unknown outcomes before
continuing; explicitly checkpoint inspected changes without replacing the baseline.
Revision conflicts require reload; corrupt/unsupported records require a stop, not
automatic reconstruction. Fingerprints are not backups and exclude ignored files.
The helper uses cooperative POSIX locks, not the resource-lease CLI: an exited
writer releases its OS lock without stealing a live holder's resource lease.
See `docs/agent-project-reference.md` Durable task state for commands and limits.

**Completion.** Report the accepted contract, base and final revision, actual
changed paths, per-criterion completed/failed/unknown/unverified outcomes, review
verdict and closure, commits, budget used and remaining blockers. Do not publish
or start follow-up work without new approval.

## Continuous Multi-Release Execution (Explicit Opt-In)

**Short activation:** `/batch <versions> [--budget <duration>]` or plain
`batch: <versions>, budget <duration>` applies the standing defaults in
`.opencode/commands/batch.md` unless explicitly overridden. For example,
`/batch 0.8.1-0.8.3 --budget 60m` covers those three scopes and publishes once, as
0.8.1. By default the run first presents one consolidated pre-flight plan in chat
and waits for acceptance; `--preapproved` (or "plan approved, start") skips only
that stop.
For plain language,
read that file before acting. The pre-flight plan states the resolved scopes,
owners, budget and report paths and surfaces open decisions, so the run starts
once that plan is accepted; do not ask for the same details twice, and ask only
for genuinely missing decisions or approvals. Neither
trigger switches the user's mode/model or activates on its own installation.
The batch ends at implemented, verified, independently reviewed and committed;
publication waits for one explicit user approval of the single folded publication
for the whole batch, not a pause after each release.

This workflow is available only when the user explicitly requests it for named,
ordered releases and approves their scopes, implementation owners, acceptance
criteria, verification requirements and read-only review checkpoints. Approving
this policy or a roadmap grouping does not activate it. Resolve missing behavioral
decisions before starting; an open-ended request to finish the roadmap is not a
settled implementation contract. Resolve the execution/retry budget in the
pre-flight plan — proposing one when the invocation omitted it — and identify
any approved review-report paths before starting.

- **Sequence:** present the required pre-flight plan and obtain acceptance before
  the first edit, then implement each approved chunk → verify its applicable checks →
  obtain independent read-only review at each approved checkpoint → perform only
  pre-authorized mechanical corrections → re-verify → obtain targeted reviewer
  closure → continue to the next named release. Report release results as they
  complete, without routine approval pauses. Do not skip small implementation
  steps or combine release acceptance checks merely to reduce interruptions.
  The plan is one stop at the start, not one per release, and covers execution
  detail and open decisions rather than the approved roadmap grouping. A narrow
  `--preapproved` bypass skips only that stop.
- **Execution readiness:** the pre-flight plan classifies every open decision as
  ANSWER-NOW or NEEDS-EVIDENCE. ANSWER-NOW decisions are resolved before the first
  edit rather than deferred to a decision chunk. While any NEEDS-EVIDENCE decision
  remains open, the run performs a bounded read-only contract pass by default (or
  states that the plan is not execution-ready and offers one), does not present
  speculative migration numbers, backup-format versions, module-graph changes, exact
  chunk paths or verification tiers as settled, and starts only once those decisions
  are resolved or the user has pre-authorized the sourced recommendation.
- **Review-mode exception:** the parent may remain in Build Mode while a separate
  read-only reviewer agent performs the requested reviews and targeted closure
  under `docs/review-discipline.md` and `docs/post-execution-review.md`. The initial
  invocation explicitly requests these checkpoints; no fresh review request or
  manual Plan/Build switch is needed for each one. Use the separate read-only
  `reviewer` agent (`.opencode/agents/reviewer.md`); use a separate `general` agent
  only if it is unavailable, with the same read-only restrictions. Leave the model
  unspecified so review inherits the parent's model and variant unless the user
  explicitly requests an override. `/review` prepares ordinary main-agent reviews
  in Plan Mode; it does not activate this exception or authorize fixes. The
  implementation agent must not issue its own review verdict. The parent owns
  scope, evidence consolidation and continuation decisions, not a substitute
  self-review. This is the scoped exception to the normal main-agent/Plan-mode
  review requirements, not permission to edit during a review.
- **Reviewer isolation:** follow the subagent brief contract, naming exact base,
  revision, paths, approved behavior, verification artifacts, exclusions and
  budget. Finish implementation/Git writes before review; make no competing writes
  during review. The reviewer inspects actual source, consumers, tests and evidence,
  returns a verdict and finding classifications, and must not edit, commit, push
  or perform state-mutating verification. Record approved review documentation
  only after the read-only checkpoint ends. One full-range review and the existing
  bounded closure/reopen rules still apply; an incomplete review prevents progress.
- **Mechanical corrections:** the invocation may pre-authorize localized,
  evidence-backed corrections that restore already-approved behavior within the
  named release paths, including regression tests and required living-doc updates.
  Classify and record each finding, exact fix scope, owner and required checks
  before editing. Previously approved implementation ownership remains in force;
  switching owners needs approval. This replaces only the repeated fix-approval
  pause for that pre-authorized category, not the Fix-Classification Gate.
  Unspecified behavior, design decisions, scope expansion and individually gated
  actions still require the user. No blanket approval to fix everything found.
- **Direct Git ownership:** in this workflow the main agent performs authorized
  Git operations directly, rather than delegating them to `git-ops`, to avoid
  delegation-specific permission interruptions. Serialize Git with all workers.
  Follow the Commit Discipline table, exact-path staging and post-push CI rules;
  this exception changes the operator, not authorization. Pushes still need
  separate approval; merges, tags and publication retain their applicable gates.
  Missing permissions remain blockers: never bypass a prompt or tool restriction.
- **Fold:** a batch publishes once, under its lowest requested version; a
  multi-version request combines its scopes and records the higher included versions
  as "folded into <target>" in the active plans and roadmap. Folding changes the
  publication count only: every included scope keeps its chunks, acceptance criteria,
  verification and independent review checkpoint, and no downstream version is
  renumbered and no historical record or published release is rewritten or retagged.
  Resolve the target in the pre-flight plan and stop if it is already published. Only
  an explicit user override permits several publications from one batch.
- **Publication boundary:** continue through the approved implementation list
  without publishing between releases. At the end, report the folded target version,
  its final candidate revision, each included release's review verdict, verification
  evidence and limits, and the drafted user-facing release notes for the folded
  version at `docs/release-notes/<tag>.md` (covering every included scope; see
  `docs/agent-ci-release.md` Release notes), then request one explicit user approval
  of that single publication. Before that approval, do not push, open PRs, merge,
  tag, build/upload release artifacts or run publication workflows; required debug
  builds and non-publishing checks remain allowed. The approval must follow that
  report rather than replace it: a general instruction to publish (for example "you
  can push", or "finish X and publish them together as Y") is the user asking for the
  report, not the approval itself, so present the enumerated operations as a list and
  wait. One approval can then cover those exact enumerated operations, including
  pushes; changes to scope/revisions or uncovered gates require new approval. Unless
  the user explicitly asks for the whole sequence to run unattended, the user is
  present for the publication steps: execute them one at a time, report each result,
  and let the user review before the next, rather than treating the approval as a
  licence to run push-to-artifact in one pass. This does not waive CI monitoring,
  artifact checks or failure stops: stop on failure. If the user explicitly overrides
  folding and requests several publications, publish in version order oldest-first and
  stop before subsequent releases if a step fails. A batch invocation alone never
  authorizes publication.
- **Scoped blockers:** a blocker confined to part of the approved scope does not
  stop the whole run. Record the failure, evidence, affected acceptance criteria and
  dependencies, mark the affected chunk or release blocked or partial, and continue
  other approved work only where its prerequisites remain valid and it neither
  depends on, conceals nor works around the blocked item. Never mark blocked work
  complete, retry an unchanged failing step, or advance into a later release that
  depends on it. A blocked release cannot be published, and the final report
  distinguishes completed candidates from partial or blocked work.
- **Stop conditions:** stop the whole run for a design decision, missing
  approval/permission that blocks all remaining work, unexpected writes, unsafe data
  effects, unresolved required review findings, unavailable required verification,
  exhausted agreed budget, the existing builder failure limit, or when no independent
  approved work remains. A scoped blocker follows the Scoped blockers bullet, and
  missing approval for a gated operation blocks that operation, not the run, while
  independent work remains. Only pre-authorized corrections may proceed from a
  rejected checkpoint; do not advance to the next release until the reviewed
  revision and required verification are accepted by the reviewer. Report the
  completed releases, evidence, remaining work and decision needed; do not force
  success or silently omit scope. Do not start releases outside the approved list.
- **Harness limits:** this policy cannot override enforced Plan-mode restrictions,
  tool permissions or user-selected models/modes. The agent cannot switch the
  user's mode/model itself. If a harness restriction prevents execution or review,
  stop and ask; do not delegate to evade it.
