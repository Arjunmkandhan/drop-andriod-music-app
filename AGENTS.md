# Agent Operating Rules — MusicPlayer2

> **Highest priority:** These rules are mandatory for every human or automated coding agent. Read this file first, then follow `AGENT_PROTOCOL.md`. No source, test, build, configuration, or documentation changes may begin until the startup sequence is complete.

## 1. Mandatory Startup Sequence — no exceptions

1. Read `AGENTS.md` (this file) first.
2. Read `AGENT_PROTOCOL.md` in full. Treat it as the operating procedure.
3. Read the latest relevant entries in `LOGS.md`; inspect enough history to understand current work, regressions, and unresolved items.
4. Read `TASKS.md` and select only a task whose dependencies and scope are clear.
5. Read `SHARED.md`, check active locks and frozen contracts, then claim the relevant lock before editing.
6. Read `CONTEXT.md` and `ARCHITECTURE.md` sections relevant to the task.
7. Inspect the current branch, latest commit, and working-tree status. Never assume the branch or files match a previous chat.

If a required document is missing or contradictory, stop and resolve/document the discrepancy before implementation. Never skip logs because a task appears small.

## 2. Mandatory engineering record — every task, every session

- **LOGS.md is compulsory.** Append a chronological entry for every completed implementation, bug fix, refactor, documentation/protocol change, investigation that changes the next action, or interrupted handoff. Record date/time with timezone, agent/model identifier, branch, commit SHA (when committed), task/phase, changed paths, behavior/decisions, validation actually performed and exact results, anything not verified, and the next action.
- Include the actual model identifier in every log and handoff, e.g. `[MODEL: GPT-6]`. Never invent a model name or label. If the runtime provides a more specific variant, record that exact variant.
- Update `TASKS.md` with truthful status and `SHARED.md` with lock/handoff state in the same logical documentation commit. Record unverified work as IMPLEMENTED / VERIFICATION PENDING, not DONE.
- Preserve durable decisions and resume context in repository documentation (`LOGS.md`, `TASKS.md`, `SHARED.md`, and the relevant spec). Chat messages are not the project source of truth. Do not claim that ChatGPT Memory was updated unless the product explicitly confirms it.
- Before ending a session, leave a concise resume point: current branch and commit, completed work, pending work, commands/tests and outcomes, known blockers, and the exact next step.

## 3. Build System & Toolchain Guardrails (AGP 9.3.3)

* Do NOT add `org.jetbrains.kotlin.android` or `kotlinOptions { ... }` to `app/build.gradle.kts`. AGP 9.3.3 compiles Kotlin 2.2.10 natively.
* Do NOT change dependency versions in `gradle/libs.versions.toml` unless fixing a verified compiler error and logging `[BREAKING CHANGE]` in both `SHARED.md` and `LOGS.md`.
* Keep `app/src/main/keepRules/rules.keep` intact whenever updating R8/ProGuard rules (`org.mozilla.javascript.**` must remain kept for NewPipeExtractor).
* Do NOT introduce `ffmpeg-kit` or native C/C++ FFmpeg binaries. Use Android `MediaExtractor` + `MediaMuxer`.

## 4. Kotlin, Concurrency & Android API Standards

* All Kotlin packages must reside under `com.example.musicplayer`.
* Never perform filesystem traversal, `MediaMetadataRetriever`, Room queries, OkHttp network calls, or MediaMuxer operations on `Dispatchers.Main`; use `withContext(Dispatchers.IO)` or an appropriate I/O dispatcher.
* Handle Android storage permissions and denied states gracefully.
* Preserve foreground-service type requirements and lifecycle cleanup for playback/download workers.
* Use Jetpack Compose + Material 3 and existing Coil 3 APIs/design system.

## 5. Definition of Done & Handoff

A task may be marked DONE only when:
1. Modified files have been reviewed for syntax, unresolved references, correctness, and relevant regressions.
2. Appropriate unit/instrumentation tests and the required build command have actually run and passed. Record exact commands/results. If the user explicitly says to skip CI/build/device tests, respect that instruction but leave the status as IMPLEMENTED / VERIFICATION PENDING.
3. `TASKS.md`, `SHARED.md`, and `LOGS.md` are updated with truthful status and a handoff.
4. A scoped Conventional Commit exists for the completed logical unit.
5. No secrets, local configuration, build outputs, or machine-specific files are committed.

## 6. Version Control Rules

- Start by checking `git status`, current branch, upstream, and latest remote commit. Never overwrite or discard local work without explicit authorization.
- Use a dedicated task/feature/fix branch. Never work directly on `main`; never merge into `main` unless explicitly requested.
- Make small, atomic, Conventional Commits: `feat(scope): ...`, `fix(scope): ...`, `test(scope): ...`, `docs(scope): ...`, `refactor(scope): ...`, `build(scope): ...`, or `chore(scope): ...`.
- Commit only the files belonging to that logical change. Keep commits buildable where practical. If a user explicitly requests a commit before verification, clearly mark verification pending in the log and task board; never imply it is verified.
- Before pushing, fetch and inspect the latest remote head; use fast-forward updates and never force-push unless explicitly authorized. Push only when the user asks.
- Never commit `local.properties`, credentials, keystores, `.gradle/`, `build/`, APKs, or other generated machine artifacts.
- Create version tags only for user-approved, verified release milestones. Never tag an unverified state as stable.
- After each push, record branch, commit SHA, remote URL, and pull/test instructions in the log.

## 7. Token / Session Handoff

If the session may end before the task is complete:
1. Finish the current file; do not leave partial edits.
2. Append a LOGS.md entry identifying the actual model and current state.
3. Set the task to IN_PROGRESS / VERIFICATION PENDING, never DONE.
4. Add a clear resume point to SHARED.md with branch, commit, completed work, pending work, blockers, and next commands.
5. Commit the handoff documentation when possible.

## 8. Repository Memory

The repository's Markdown records are the durable project memory and must be kept current. At the beginning of every session, read this protocol and the latest log before acting. At the end, write back decisions and progress so another agent can resume without relying on chat history.
