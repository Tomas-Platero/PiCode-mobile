import type { AddressInfo } from "node:net";
import { WebSocketServer, type WebSocket } from "ws";
import {
  ALLOWED_PI_COMMANDS,
  PROTOCOL_VERSION,
  parseClientMessage,
  type ClientMessage,
  type ServerMessage,
} from "./protocol.ts";
import type { SessionManager } from "./session-manager.ts";
import type { Session } from "./session.ts";

export interface BridgeServerOptions {
  host: string;
  port: number;
  manager: SessionManager;
}

export interface BridgeServer {
  port: number;
  close(): Promise<void>;
}

const MAX_PAYLOAD_BYTES = 8 * 1024 * 1024;

export function startBridgeServer(options: BridgeServerOptions): Promise<BridgeServer> {
  const { manager } = options;
  const wss = new WebSocketServer({ host: options.host, port: options.port, maxPayload: MAX_PAYLOAD_BYTES });

  wss.on("connection", (ws) => {
    const unsubscribers = new Map<string, () => void>();
    const send = (message: ServerMessage) => {
      if (ws.readyState === ws.OPEN) ws.send(JSON.stringify(message));
    };

    const attach = (session: Session, since: number) => {
      unsubscribers.get(session.id)?.();
      const subscription = session.subscribe(
        (entry) => send({ type: "event", sessionId: session.id, seq: entry.seq, event: entry.event }),
        since,
      );
      unsubscribers.set(session.id, subscription.unsubscribe);
      send({
        type: "attached",
        sessionId: session.id,
        lastSeq: subscription.lastSeq,
        oldestSeq: subscription.oldestSeq,
        gap: subscription.gap,
      });
      for (const entry of subscription.replay) {
        send({ type: "event", sessionId: session.id, seq: entry.seq, event: entry.event });
      }
    };

    const requireSession = (sessionId: string): Session => {
      const session = manager.get(sessionId);
      if (!session) throw new Error("unknown session");
      return session;
    };

    const handle = async (message: ClientMessage) => {
      switch (message.type) {
        case "list_sessions":
          send({ type: "sessions", sessions: manager.list() });
          break;
        case "create_session": {
          const session = await manager.create({ cwd: message.cwd, name: message.name });
          send({ type: "session_created", session: session.info() });
          attach(session, 0);
          break;
        }
        case "attach":
          attach(requireSession(message.sessionId), message.since ?? 0);
          break;
        case "detach":
          unsubscribers.get(message.sessionId)?.();
          unsubscribers.delete(message.sessionId);
          break;
        case "command": {
          const session = requireSession(message.sessionId);
          const type = String(message.command.type);
          if (!ALLOWED_PI_COMMANDS.has(type)) throw new Error(`command not allowed: ${type}`);
          const response = await session.proc.request(message.command);
          send({ type: "response", sessionId: session.id, id: message.id, response });
          break;
        }
        case "ui_response": {
          const session = requireSession(message.sessionId);
          const { id, value, confirmed, cancelled } = message.response;
          session.proc.write({
            type: "extension_ui_response",
            id,
            ...(value !== undefined ? { value } : {}),
            ...(confirmed !== undefined ? { confirmed } : {}),
            ...(cancelled !== undefined ? { cancelled } : {}),
          });
          break;
        }
        case "close_session":
          requireSession(message.sessionId);
          manager.close(message.sessionId);
          send({ type: "session_closed", sessionId: message.sessionId });
          break;
      }
    };

    send({ type: "hello", protocol: PROTOCOL_VERSION });

    ws.on("message", (data, isBinary) => {
      if (isBinary) return send({ type: "error", message: "binary frames are not supported" });
      let raw: unknown;
      try {
        raw = JSON.parse(data.toString());
      } catch {
        return send({ type: "error", message: "invalid JSON" });
      }
      const parsed = parseClientMessage(raw);
      if (typeof parsed === "string") {
        const id = typeof (raw as { id?: unknown })?.id === "string" ? (raw as { id: string }).id : undefined;
        return send({ type: "error", id, message: parsed });
      }
      handle(parsed).catch((error: unknown) => {
        const id = parsed.type === "command" ? parsed.id : undefined;
        send({ type: "error", id, message: error instanceof Error ? error.message : String(error) });
      });
    });

    const cleanup = () => {
      for (const unsubscribe of unsubscribers.values()) unsubscribe();
      unsubscribers.clear();
    };
    ws.on("close", cleanup);
    ws.on("error", cleanup);
  });

  return new Promise((resolve, reject) => {
    wss.once("error", reject);
    wss.once("listening", () => {
      resolve({
        port: (wss.address() as AddressInfo).port,
        close: () =>
          new Promise<void>((done) => {
            for (const client of wss.clients as Set<WebSocket>) client.terminate();
            wss.close(() => done());
          }),
      });
    });
  });
}
