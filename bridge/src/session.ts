import { PiProcess, type PiLaunchSpec } from "./pi-process.ts";
import type { JsonObject, SessionInfo } from "./protocol.ts";

export interface LoggedEvent {
  seq: number;
  event: JsonObject;
}

export interface Subscription {
  /** Events with seq > `since` still held in the log, to deliver before any live event. */
  replay: LoggedEvent[];
  /** True when events between `since` and the oldest retained one were evicted. */
  gap: boolean;
  oldestSeq: number;
  lastSeq: number;
  unsubscribe(): void;
}

export interface SessionOptions {
  id: string;
  cwd: string;
  spec: PiLaunchSpec;
  /** Max events retained for replay (ring buffer). */
  logLimit?: number;
  onStderr?(text: string): void;
}

/**
 * One pi process plus an append-only, bounded event log. Every pi record
 * (except command responses) gets a monotonically increasing `seq`, so a
 * client that reconnects can resume with `since` and receive what it missed.
 */
export class Session {
  readonly id: string;
  readonly cwd: string;
  readonly createdAt = Date.now();
  readonly proc: PiProcess;
  name: string | null = null;
  exited = false;

  private readonly log: LoggedEvent[] = [];
  private readonly logLimit: number;
  private nextSeq = 1;
  private readonly listeners = new Set<(entry: LoggedEvent) => void>();

  constructor(options: SessionOptions) {
    this.id = options.id;
    this.cwd = options.cwd;
    this.logLimit = options.logLimit ?? 5_000;
    this.proc = new PiProcess(options.spec, {
      onRecord: (record) => this.append(record),
      onExit: (code) => {
        this.exited = true;
        this.append({ type: "bridge_session_exit", code });
      },
      onStderr: options.onStderr,
    });
  }

  start(): void {
    this.proc.start();
  }

  get lastSeq(): number {
    return this.nextSeq - 1;
  }

  get oldestSeq(): number {
    return this.log.length > 0 ? this.log[0].seq : this.nextSeq;
  }

  info(): SessionInfo {
    return {
      sessionId: this.id,
      cwd: this.cwd,
      name: this.name,
      createdAt: this.createdAt,
      lastSeq: this.lastSeq,
      exited: this.exited,
    };
  }

  /**
   * Register a live listener and return the backlog. The caller must deliver
   * `replay` before returning to the event loop so ordering is preserved.
   */
  subscribe(listener: (entry: LoggedEvent) => void, since = 0): Subscription {
    const gap = this.log.length > 0 && since + 1 < this.oldestSeq;
    const replay = this.log.filter((entry) => entry.seq > since);
    this.listeners.add(listener);
    return {
      replay,
      gap,
      oldestSeq: this.oldestSeq,
      lastSeq: this.lastSeq,
      unsubscribe: () => {
        this.listeners.delete(listener);
      },
    };
  }

  private append(event: JsonObject): void {
    const entry: LoggedEvent = { seq: this.nextSeq++, event };
    this.log.push(entry);
    if (this.log.length > this.logLimit) this.log.shift();
    for (const listener of this.listeners) listener(entry);
  }
}
