# PiCode Mobile

Android client + Node bridge for the Pi coding agent. Read `PLAN.md` first: it holds the architecture, phases and decisions.

## Commands (run in `bridge/`)

- `npm test` — node:test unit tests
- `npm run typecheck` — `tsc --noEmit`
- `npm run spike` — live round trip against `pi --mode rpc` (costs a few tokens)

## Conventions

- Code, comments, docs, commit messages: English. Conventional Commits. No AI attribution lines.
- TypeScript runs directly on Node (type stripping): no enums, no namespaces, no parameter properties; import with the `.ts` extension.
- Pi RPC framing is strict JSONL split on LF only. Never use `node:readline` for it (it splits on U+2028/U+2029). Use `src/jsonl.ts`.
- stdout of `pi --mode rpc` is protocol only; stderr is diagnostics and must never be parsed.
- The bridge is always WSS + authenticated; never add an unauthenticated or plain-WS mode. Never bind 0.0.0.0 by default; never offer a "bypass permissions" mode to the phone.
- Secrets (device tokens, pairing codes) are never logged and never stored in clear; compare them in constant time.
- Pi RPC changes between releases: verify against `pi --help` / docs.pi.dev before relying on a command.
- Tests-first for behavior changes; the bridge is tested against recorded event streams, not a live model.

## Phase tracking

Update the "Phase 0 spike results"-style notes in `PLAN.md` when a phase finishes, with what was verified.
