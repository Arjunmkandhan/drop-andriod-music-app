# Gemini / Antigravity Instructions

Before reading or editing repository files, read and follow this exact startup sequence:
1. `AGENTS.md` — mandatory rules and startup gate.
2. `AGENT_PROTOCOL.md` — full operating procedure.
3. Latest relevant entries in `LOGS.md`.
4. `TASKS.md` — current work and acceptance status.
5. `SHARED.md` — inspect/claim locks and review handoff state.
6. Relevant sections of `CONTEXT.md` and `ARCHITECTURE.md`.
7. Inspect current branch, remote head and working-tree status before editing.

Always claim the relevant lock in `SHARED.md` before source changes. Update `TASKS.md`, `SHARED.md` and `LOGS.md` together at meaningful task boundaries. Record exact verification and never claim tests/device checks that were not run. Keep historical audit/release notes as historical records unless a superseding note is needed.
