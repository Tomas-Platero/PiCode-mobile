/**
 * Wire protocol between the Android app and the bridge (protocol v1).
 *
 * The bridge is a thin proxy over pi's RPC protocol: pi records are carried
 * unmodified inside `event` / `response` envelopes, tagged with a session id
 * and a monotonically increasing `seq` so a reconnecting client can resume.
 */
export const PROTOCOL_VERSION = 1;

export type JsonObject = Record<string, unknown>;

/**
 * pi RPC commands a phone may send. Anything else is rejected.
 *
 * Deliberately excluded: `bash` (arbitrary shell outside the agent loop),
 * `switch_session` (takes an arbitrary file path), `export_html` (writes a file).
 */
export const ALLOWED_PI_COMMANDS: ReadonlySet<string> = new Set([
  "prompt",
  "steer",
  "follow_up",
  "abort",
  "clear_queue",
  "set_steering_mode",
  "set_follow_up_mode",
  "get_state",
  "get_messages",
  "get_entries",
  "get_tree",
  "get_session_stats",
  "get_last_assistant_text",
  "get_commands",
  "set_model",
  "cycle_model",
  "get_available_models",
  "set_thinking_level",
  "cycle_thinking_level",
  "get_available_thinking_levels",
  "set_session_name",
  "new_session",
  "fork",
  "clone",
  "get_fork_messages",
  "compact",
  "set_auto_compaction",
  "set_auto_retry",
  "abort_retry",
]);

export interface SessionInfo {
  sessionId: string;
  cwd: string;
  name: string | null;
  createdAt: number;
  lastSeq: number;
  exited: boolean;
  /** True between `agent_start` and `agent_settled`. */
  running: boolean;
  /** Epoch ms of the last event from pi. */
  lastActivity: number;
}

/** Messages accepted before the connection is authenticated. Everything else is refused. */
export const PRE_AUTH_MESSAGE_TYPES: ReadonlySet<string> = new Set(["pair", "auth"]);

/** Things the phone may ask the PC's PiCode to do for it. A closed list: the phone never sends a command. */
export const HOST_ACTIONS = ["open_providers", "open_connectors"] as const;
export type HostAction = (typeof HOST_ACTIONS)[number];

export type ClientMessage =
  | { type: "pair"; code: string; deviceName: string }
  | { type: "auth"; deviceId: string; token: string }
  | { type: "list_sessions" }
  | { type: "list_folders"; path?: string }
  | { type: "list_history" }
  | { type: "list_workspaces" }
  | { type: "create_session"; cwd?: string; name?: string; resumeId?: string; workspaceId?: string }
  | { type: "attach"; sessionId: string; since?: number }
  | { type: "detach"; sessionId: string }
  | { type: "command"; sessionId: string; id?: string; command: JsonObject }
  | {
      type: "ui_response";
      sessionId: string;
      response: { id: string; value?: unknown; confirmed?: boolean; cancelled?: boolean };
    }
  | { type: "close_session"; sessionId: string }
  | { type: "host_action"; action: HostAction }
  | { type: "get_connectors"; id: string }
  | { type: "transcribe"; id: string; mime: string; audio: string; language?: string; interim?: boolean };

export type ServerMessage =
  | { type: "hello"; protocol: number }
  | { type: "paired"; deviceId: string; token: string }
  | { type: "authed"; deviceId: string }
  | { type: "sessions"; sessions: SessionInfo[] }
  | { type: "session_created"; session: SessionInfo }
  /** `path` null = the allowed roots; `parent` null = go back to the roots. */
  | { type: "folders"; path: string | null; parent: string | null; folders: { path: string; name: string }[] }
  | { type: "history"; items: { id: string; cwd: string; title: string; modified: number }[] }
  | { type: "workspaces"; current: string | null; workspaces: { id: string; name: string; kind: "workspace" | "project"; folders: string[]; cwd: string; current: boolean }[] }
  | { type: "attached"; sessionId: string; lastSeq: number; oldestSeq: number; gap: boolean }
  | { type: "event"; sessionId: string; seq: number; event: JsonObject }
  | { type: "response"; sessionId: string; id?: string; response: JsonObject }
  | { type: "session_closed"; sessionId: string }
  /** `handled` false: this bridge has no PiCode window to act (the standalone bridge); tell the person to do it on the PC. */
  | { type: "host_action_result"; action: HostAction; handled: boolean }
  /** PiCode's connectors. This bridge has no PiCode window, so it always answers `available: false`. */
  | { type: "connectors"; id: string; available: false; items: [] }
  /** Pushed to every authenticated device when a session starts/stops running or exits. */
  | { type: "session_updated"; session: SessionInfo }
  /** The bridge is shutting down on purpose; the socket closes right after with code 1001. */
  | { type: "server_closing" }
  /** Answer to a `transcribe` frame: the model's text, punctuation included. */
  | { type: "transcript"; id: string; text: string; language?: string }
  | { type: "error"; id?: string; message: string };

/** Audio types the phone may send for transcription. */
export const TRANSCRIBE_MIME_TYPES: ReadonlySet<string> = new Set([
  "audio/wav",
  "audio/x-wav",
  "audio/mp4",
  "audio/m4a",
  "audio/x-m4a",
  "audio/webm",
  "audio/ogg",
  "audio/mpeg",
]);

/** Base64 budget for one voice clip (~4 MB, about 90 s of 16 kHz mono PCM in WAV). */
export const MAX_TRANSCRIBE_AUDIO_BASE64 = 4_000_000;

export function isObject(value: unknown): value is JsonObject {
  return typeof value === "object" && value !== null && !Array.isArray(value);
}

/** Validate an untrusted parsed JSON value as a ClientMessage. Returns an error string on failure. */
export function parseClientMessage(value: unknown): ClientMessage | string {
  if (!isObject(value) || typeof value.type !== "string") return "message must be an object with a string `type`";
  const str = (key: string): string | undefined => {
    const v = value[key];
    return typeof v === "string" && v.length > 0 && v.length <= 4096 ? v : undefined;
  };
  switch (value.type) {
    case "pair": {
      const code = str("code");
      const deviceName = typeof value.deviceName === "string" ? value.deviceName.trim() : "";
      if (!code) return "code required";
      if (deviceName.length === 0 || deviceName.length > 100) return "deviceName must be 1-100 characters";
      return { type: "pair", code, deviceName };
    }
    case "auth": {
      const deviceId = str("deviceId");
      const token = str("token");
      return deviceId && token ? { type: "auth", deviceId, token } : "deviceId and token required";
    }
    case "list_sessions":
      return { type: "list_sessions" };
    case "list_folders": {
      if (value.path !== undefined && str("path") === undefined) return "path must be a non-empty string";
      return { type: "list_folders", path: str("path") };
    }
    case "list_history":
      return { type: "list_history" };
    case "list_workspaces":
      return { type: "list_workspaces" };
    case "create_session": {
      if (value.resumeId !== undefined && str("resumeId") === undefined) return "resumeId must be a non-empty string";
      if (value.cwd !== undefined && str("cwd") === undefined) return "cwd must be a non-empty string";
      if (value.name !== undefined && (typeof value.name !== "string" || value.name.length > 200)) {
        return "name must be a string of at most 200 characters";
      }
      if (value.workspaceId !== undefined && (typeof value.workspaceId !== "string" || value.workspaceId.length === 0 || value.workspaceId.length > 1000)) {
        return "workspaceId must be a non-empty string";
      }
      return {
        type: "create_session",
        cwd: str("cwd"),
        name: value.name as string | undefined,
        resumeId: str("resumeId"),
        workspaceId: value.workspaceId as string | undefined,
      };
    }
    case "attach": {
      const sessionId = str("sessionId");
      if (!sessionId) return "sessionId required";
      const since = value.since;
      if (since !== undefined && (typeof since !== "number" || !Number.isInteger(since) || since < 0)) {
        return "since must be a non-negative integer";
      }
      return { type: "attach", sessionId, since: since as number | undefined };
    }
    case "detach":
    case "close_session": {
      const sessionId = str("sessionId");
      return sessionId ? { type: value.type, sessionId } : "sessionId required";
    }
    case "command": {
      const sessionId = str("sessionId");
      if (!sessionId) return "sessionId required";
      if (!isObject(value.command) || typeof value.command.type !== "string") return "command.type required";
      if (value.id !== undefined && typeof value.id !== "string") return "id must be a string";
      return { type: "command", sessionId, id: value.id as string | undefined, command: value.command };
    }
    case "ui_response": {
      const sessionId = str("sessionId");
      if (!sessionId) return "sessionId required";
      const r = value.response;
      if (!isObject(r) || typeof r.id !== "string" || r.id.length === 0) return "response.id required";
      if (r.confirmed !== undefined && typeof r.confirmed !== "boolean") return "response.confirmed must be boolean";
      if (r.cancelled !== undefined && typeof r.cancelled !== "boolean") return "response.cancelled must be boolean";
      return {
        type: "ui_response",
        sessionId,
        response: { id: r.id, value: r.value, confirmed: r.confirmed, cancelled: r.cancelled },
      };
    }
    case "host_action": {
      const action = HOST_ACTIONS.find((candidate) => candidate === value.action);
      return action ? { type: "host_action", action } : "unknown host action";
    }
    case "get_connectors": {
      const id = str("id");
      return id ? { type: "get_connectors", id } : "id required";
    }
    case "transcribe": {
      const id = str("id");
      const mime = str("mime");
      const audio = typeof value.audio === "string" ? value.audio : undefined;
      if (!id) return "id required";
      if (!mime || !TRANSCRIBE_MIME_TYPES.has(mime)) return "unsupported audio type";
      if (!audio) return "audio required";
      if (audio.length > MAX_TRANSCRIBE_AUDIO_BASE64) return "audio too large";
      if (!/^[A-Za-z0-9+/]+={0,2}$/.test(audio)) return "audio must be base64";
      if (value.language !== undefined && (typeof value.language !== "string" || !/^[a-zA-Z]{2,3}(-[A-Za-z0-9]+)?$/.test(value.language))) {
        return "invalid language";
      }
      if (value.interim !== undefined && typeof value.interim !== "boolean") return "interim must be a boolean";
      return {
        type: "transcribe",
        id,
        mime,
        audio,
        language: value.language as string | undefined,
        interim: value.interim as boolean | undefined,
      };
    }
    default:
      return `unknown message type: ${value.type}`;
  }
}
