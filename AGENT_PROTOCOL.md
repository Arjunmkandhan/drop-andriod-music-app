# Agent Protocol — MusicPlayer2

> **READ THIS FIRST.** Mandatory for every AI agent (Antigravity, Codex, Claude Code, Gemini, and others). Read `AGENTS.md` first, then this protocol, before any action. No exceptions for small fixes or documentation-only work.

## 0. Highest-priority operating contract

1. **Startup gate:** Read `AGENTS.md`, then this entire file, then the latest `LOGS.md` entries. Continue with `TASKS.md`, `SHARED.md`, relevant `CONTEXT.md` and `ARCHITECTURE.md` sections. Inspect branch, remote head, and working-tree status before editing.
2. **Logs are mandatory:** Every meaningful task/session must append to `LOGS.md`. This includes implementation, bug fixes, investigations that alter the plan, protocol/documentation changes, failed attempts, and interrupted work. Never finish a task or session with no handoff record.
3. **Model identity is mandatory in logs:** Use `[MODEL: <actual-model-id>]` on every log and handoff entry. Record the actual model identity supplied by the runtime; do not substitute an alias or invent a variant. Example format: `[2026-12-02 18:30 IST] [AGENT: Codex] [MODEL: GPT-6]`.
4. **Version control is mandatory:** Use a dedicated branch, inspect status before work, make atomic Conventional Commits, fetch before pushing, and record commit SHA/branch. Never discard work, force-push, merge to main, or push without the user's authorization.
5. **Truthful status:** `DONE` means the required build/tests passed. If builds/CI/device tests are skipped or unavailable, use `IMPLEMENTED — VERIFICATION PENDING` and state exactly what remains.
6. **Durable context:** Keep decisions, constraints, current state, and resume instructions in repository docs. Chat is not the project's source of truth. Never claim ChatGPT Memory was saved unless explicitly confirmed by the product.
7. **Handoff:** Update `TASKS.md`, `SHARED.md`, and `LOGS.md` together at each meaningful task boundary. Include completed work, paths, validation, unresolved risks, current branch/commit, and the exact next step.

If the required docs conflict or are missing, stop and reconcile them before coding. Do not begin implementation until startup and lock checks are complete.

---

## 1. Fast onboarding sequence

| Order | File / action | Purpose |
|---|---|---|
| 1 | `AGENTS.md` | Highest-priority rules and mandatory logging/version control |
| 2 | `AGENT_PROTOCOL.md` | This complete operating procedure |
| 3 | Latest relevant `LOGS.md` entries | Recent changes, regressions, validation and handoff |
| 4 | `TASKS.md` | Select the next eligible task and verify dependencies |
| 5 | `SHARED.md` | Locks, frozen contracts, current handoff |
| 6 | Relevant `CONTEXT.md` sections | Product scope and locked versions |
| 7 | Relevant `ARCHITECTURE.md` sections | Package layout, ownership and data flow |
| 8 | Git state | Branch, upstream, latest remote SHA and clean/dirty working tree |

Do not read unrelated source files. Read the exact files required for the claimed task.

## 2. Before editing

```text
[ ] Read AGENTS.md and AGENT_PROTOCOL.md
[ ] Read the latest LOGS.md entries and understand pending work
[ ] Read the relevant TASKS.md row and verify dependencies
[ ] Inspect current branch, upstream, remote head and git status
[ ] Read SHARED.md §2 and check for conflicting locks
[ ] Claim the relevant lock in SHARED.md before touching source files
[ ] Read relevant CONTEXT.md / ARCHITECTURE.md contracts
[ ] Identify acceptance criteria and validation commands
```

If the task is documentation-only, still follow the startup sequence and log the change; a source-code lock may not be necessary, but do not edit around another agent's active documentation ownership.

## 3. Coding and platform rules

| Rule | Detail |
|---|---|
| Kotlin namespace | `com.example.musicplayer` |
| I/O threading | File traversal, Room, OkHttp, MediaMetadataRetriever, MediaMuxer → I/O dispatcher; never block Main |
| UI | Jetpack Compose + Material 3 (`MusicPlayerTheme`) |
| Images | Existing Coil 3 APIs (`coil3.compose.AsyncImage`) |
| No FFmpeg | Use Android `MediaExtractor` + `MediaMuxer` |
| Kotlin Gradle plugin | Do not add `org.jetbrains.kotlin.android` or legacy `kotlinOptions`; AGP 9.3.3 compiles Kotlin natively |
| Versions | Do not change `libs.versions.toml` without verified need and a [BREAKING CHANGE] entry in both SHARED.md and LOGS.md |
| Secrets | Never log or commit credentials, tokens, private keys or user secrets |

## 4. Mandatory logs and project memory

### 4.1 LOGS.md — compulsory

Append a new entry after every meaningful task boundary and before ending a session. Include:
- Timestamp with timezone (IST when working in this project context).
- Agent identity and exact model identifier, e.g. `[AGENT: Codex] [MODEL: GPT-6]`.
- Branch and task/phase.
- Commit SHA (or explicitly state uncommitted).
- Every changed path.
- What changed, why, important decisions and compatibility implications.
- Exact commands/tests/builds run and their outcomes.
- Explicitly list tests/builds/CI/device checks not run.
- Remaining risks, next task and exact next command/action.

Use this format:

```markdown
## [YYYY-MM-DD HH:MM IST] [AGENT: <agent>] [MODEL: <actual model>] — <short title>
**Branch:** `<branch>`
**Commit:** `<sha | pending>`
**Phase/Task:** <ticket or task>
**Files changed:** <paths>
**Summary:** <what changed and why>
**Validation:** <exact commands and results>
**Not run / limitations:** <honest list>
**Next agent should:** <exact next action>
```

Do not rewrite history or silently remove old log entries. If a previous log entry is inaccurate, append a correction with a link/reference.

### 4.2 Repository as durable memory

- Put long-lived requirements in `AGENTS.md` / `AGENT_PROTOCOL.md`.
- Put product decisions in `CONTEXT.md` / relevant design docs.
- Put current work and ticket status in `TASKS.md`.
- Put ownership, locks, contracts and resume state in `SHARED.md`.
- Put chronological activity and exact validation in `LOGS.md`.
- At handoff, ensure a new agent can resume from these files without needing the previous chat.
- ChatGPT's personal Memory is separate and may be updated asynchronously; repository records are the authoritative project memory. Do not claim Memory changed unless the product confirms it.

## 5. Definition of Done

A task is DONE only if:
1. The implementation matches acceptance criteria and relevant architecture contracts.
2. Modified code is reviewed for correctness, error paths, lifecycle, threading and regressions.
3. Required unit/instrumentation tests and build checks actually ran and passed.
4. `TASKS.md` says DONE only after that verification.
5. The lock in `SHARED.md` is released and a concise handoff is appended.
6. `LOGS.md` records changed paths, model, commit, exact validation, limitations and next step.
7. A scoped Conventional Commit exists and contains only the logical task.

If the user explicitly requests skipping CI/build/device tests, obey that request, but use `IMPLEMENTED — VERIFICATION PENDING`; record skipped checks. Never fabricate a passing result.

## 6. Version control and commit protocol

### 6.1 Before work
- Run `git status --short --branch`, `git branch --show-current`, inspect upstream and fetch remote refs.
- Preserve unrelated local changes. Never use `reset --hard`, `clean -fd`, or destructive checkout commands without explicit authorization.
- Work on a dedicated feature/fix/docs branch, not `main`.

### 6.2 Commits
- Use Conventional Commits: `feat(scope): ...`, `fix(scope): ...`, `test(scope): ...`, `refactor(scope): ...`, `docs(scope): ...`, `build(scope): ...`, `chore(scope): ...`.
- One logical change per commit; stage only intended paths; inspect the staged diff before committing.
- Prefer buildable checkpoints. If a user explicitly asks for a commit while verification is pending, commit atomically but document the exact pending checks; never call it verified.
- Never commit `local.properties`, secrets, keystores, `.gradle/`, `build/`, APKs or generated machine artifacts.

### 6.3 Pushes and releases
- Push only when the user explicitly asks.
- Before pushing, fetch and inspect the remote branch head. Push fast-forward only; never force-push unless explicitly authorized.
- After push, verify the branch head and record remote branch, commit SHA and pull instructions in LOGS.md.
- Create version tags only for user-approved, fully verified stable milestones. Never tag an unverified build as stable.
- Never merge to `main` unless explicitly requested.

## 7. Multi-agent coordination

- Read `SHARED.md` before editing.
- Claim non-overlapping locks before source changes; do not edit locked files owned by another agent.
- Respect frozen interface contracts. A contract change requires a [BREAKING CHANGE] notice and coordination.
- Update lock status and handoff after each ticket.
- Keep each agent's work bounded to its assigned ticket. Do not opportunistically change unrelated modules.

## 8. Session / token handoff

If work cannot be completed:
1. Finish the current file; never leave malformed partial content.
2. Update `TASKS.md` to IN_PROGRESS / VERIFICATION PENDING, not DONE.
3. Append a model-identified entry to `LOGS.md`.
4. Update `SHARED.md` with current branch/commit, completed items, pending work, blockers and exact next step.
5. Commit the handoff documentation when possible.

---

## 9. Project-specific toolchain and design reference

- AGP: 9.3.3; Kotlin: 2.2.10 (AGP built-in compiler).
- KSP: 2.2.10-2.0.2; Compose BOM: 2025.02.00.
- Media3: 1.11.1; Room: 2.8.5; WorkManager: 2.12.0.
- Coil: 3.0.4; OkHttp: 4.12.0; NewPipeExtractor: 0.26.5.
- `compileSdk = 36`; do not bump without verified compatibility and an approved breaking-change record.
- Gradle wrapper currently uses a machine-specific distribution URL; record this as a local verification prerequisite.
- Theme: dark-first VLC-inspired Material 3; use existing components and navigation conventions.

For additional subsystem details, read the relevant section of `ARCHITECTURE.md` and the most recent task handoff in `LOGS.md`.
