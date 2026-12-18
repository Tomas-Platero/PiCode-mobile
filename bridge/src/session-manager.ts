import { randomUUID } from "node:crypto";
import { realpathSync, statSync } from "node:fs";
import { isAbsolute, relative, resolve } from "node:path";
import type { PiLaunchSpec } from "./pi-process.ts";
import type { SessionInfo } from "./protocol.ts";
import { Session } from "./session.ts";

export type SessionUpdate = { type: "updated"; session: SessionInfo } | { type: "closed"; sessionId: string };

export interface SessionManagerOptions {
  /** Folders a phone may start sessions in (the folder allowlist). The first one is the default. */
  allowedRoots: string[];
  launch(context: { cwd: string }): PiLaunchSpec;
  maxSessions?: number;
  logLimit?: number;
  onStderr?(sessionId: string, text: string): void;
}

export class SessionManager {
  private readonly roots: string[];
  private readonly sessions = new Map<string, Session>();
  private readonly options: SessionManagerOptions;
  private readonly watchers = new Set<(update: SessionUpdate) => void>();

  constructor(options: SessionManagerOptions) {
    if (options.allowedRoots.length === 0) throw new Error("at least one allowed root is required");
    this.options = options;
    this.roots = options.allowedRoots.map((root) => realpathSync(resolve(root)));
  }

  /** Be told when any session changes state or is closed. Returns an unsubscribe function. */
  watch(listener: (update: SessionUpdate) => void): () => void {
    this.watchers.add(listener);
    return () => {
      this.watchers.delete(listener);
    };
  }

  private notify(update: SessionUpdate): void {
    for (const watcher of this.watchers) watcher(update);
  }

  /** Resolve a requested cwd against the allowlist (symlinks resolved). Throws if not allowed. */
  resolveCwd(requested?: string): string {
    let real: string;
    try {
      real = realpathSync(resolve(requested ?? this.roots[0]));
    } catch {
      throw new Error("folder does not exist");
    }
    if (!statSync(real).isDirectory()) throw new Error("not a directory");
    const allowed = this.roots.some((root) => {
      const rel = relative(root, real);
      return rel === "" || (!rel.startsWith("..") && !isAbsolute(rel));
    });
    if (!allowed) throw new Error("folder is not in the allowlist");
    return real;
  }

  async create(request: { cwd?: string; name?: string }): Promise<Session> {
    const live = [...this.sessions.values()].filter((s) => !s.exited).length;
    if (live >= (this.options.maxSessions ?? 8)) throw new Error("too many active sessions");

    const cwd = this.resolveCwd(request.cwd);
    const id = randomUUID();
    const session = new Session({
      id,
      cwd,
      spec: { ...this.options.launch({ cwd }), cwd },
      logLimit: this.options.logLimit,
      onStderr: (text) => this.options.onStderr?.(id, text),
      onInfoChange: (changed) => {
        if (this.sessions.get(id) === changed) this.notify({ type: "updated", session: changed.info() });
      },
    });
    session.start();
    this.sessions.set(id, session);

    if (request.name) {
      // Sent as an RPC command, never as argv: client text must not reach a shell.
      try {
        const response = await session.proc.request({ type: "set_session_name", name: request.name }, 10_000);
        if (response.success === true) session.name = request.name;
      } catch {
        // best-effort; the session is still usable without a name
      }
    }
    return session;
  }

  get(id: string): Session | undefined {
    return this.sessions.get(id);
  }

  list(): SessionInfo[] {
    return [...this.sessions.values()].map((s) => s.info());
  }

  close(id: string): boolean {
    const session = this.sessions.get(id);
    if (!session) return false;
    session.proc.stop();
    this.sessions.delete(id);
    this.notify({ type: "closed", sessionId: id });
    return true;
  }

  closeAll(): void {
    for (const id of [...this.sessions.keys()]) this.close(id);
  }
}
