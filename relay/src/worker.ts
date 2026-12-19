import { DurableObject } from "cloudflare:workers";
import { MAX_FRAME_CHARS, encodeToHost, hashSecret, isValidRoomId, parseFromHost, secretMatches } from "./envelope.ts";
import { FIRST_FRAME_MS, firstFrameOverdue, newBucket, take, type Bucket } from "./limits.ts";

export interface Env {
  ROOM: DurableObjectNamespace<Room>;
}

const MAX_PHONES = 8;

/**
 * Blind relay. A host (the bridge on a PC) and its phones meet in one room. The relay forwards opaque
 * frames between them and keeps no copy: everything is encrypted end to end with a key that only
 * travels in the pairing QR. Routes:
 *   GET /v1/host/<room>   websocket, `Authorization: Bearer <host secret>` (first connection claims the room)
 *   GET /v1/phone/<room>  websocket
 */
export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    if (url.pathname === "/v1/health") return new Response("ok");
    const match = /^\/v1\/(host|phone)\/([^/]+)$/.exec(url.pathname);
    if (!match || !isValidRoomId(match[2])) return new Response("not found", { status: 404 });
    if (request.headers.get("Upgrade")?.toLowerCase() !== "websocket") return new Response("websocket required", { status: 426 });

    // The role comes from the path only; a client can never set it through a header.
    const forwarded = new Request(request);
    forwarded.headers.set("x-relay-role", match[1]);
    return env.ROOM.get(env.ROOM.idFromName(match[2])).fetch(forwarded);
  },
};

/** Per-phone state, kept on the socket so it survives the Durable Object hibernating. */
interface PhoneState {
  openedAt: number;
  sent: boolean;
  bucket: Bucket;
}

function randomClientId(): string {
  const bytes = crypto.getRandomValues(new Uint8Array(6));
  return [...bytes].map((b) => b.toString(36).padStart(2, "0")).join("").slice(0, 10);
}

export class Room extends DurableObject<Env> {
  override async fetch(request: Request): Promise<Response> {
    const role = request.headers.get("x-relay-role");
    if (role === "host") return this.acceptHost(request);
    if (role === "phone") return this.acceptPhone();
    return new Response("not found", { status: 404 });
  }

  private async acceptHost(request: Request): Promise<Response> {
    const bearer = /^Bearer (.+)$/.exec(request.headers.get("Authorization") ?? "")?.[1] ?? "";
    const stored = await this.ctx.storage.get<string>("hostHash");
    if (stored === undefined) {
      if (bearer.length < 32) return new Response("host secret too short", { status: 400 });
      await this.ctx.storage.put("hostHash", await hashSecret(bearer));
    } else if (!(await secretMatches(bearer, stored))) {
      return new Response("forbidden", { status: 403 });
    }
    // One host at a time: a reconnect replaces the old socket.
    for (const old of this.ctx.getWebSockets("host")) old.close(1012, "replaced");
    const pair = new WebSocketPair();
    this.ctx.acceptWebSocket(pair[1], ["host"]);
    return new Response(null, { status: 101, webSocket: pair[0] });
  }

  private acceptPhone(): Response {
    const host = this.ctx.getWebSockets("host")[0];
    if (host === undefined) return new Response("host offline", { status: 503 });
    if (this.ctx.getWebSockets("phone").length >= MAX_PHONES) return new Response("too many phones", { status: 429 });
    const client = randomClientId();
    const pair = new WebSocketPair();
    this.ctx.acceptWebSocket(pair[1], ["phone", `p:${client}`]);
    const now = Date.now();
    pair[1].serializeAttachment({ openedAt: now, sent: false, bucket: newBucket(now) } satisfies PhoneState);
    void this.ctx.storage.setAlarm(now + FIRST_FRAME_MS); // closes the phone if it never says anything
    host.send(encodeToHost({ kind: "open", client }));
    return new Response(null, { status: 101, webSocket: pair[0] });
  }

  override webSocketMessage(ws: WebSocket, message: string | ArrayBuffer): void {
    if (typeof message !== "string") return void ws.close(1003, "text frames only");
    if (message.length > MAX_FRAME_CHARS + 64) return void ws.close(1009, "frame too large");
    const tags = this.ctx.getTags(ws);
    if (tags.includes("host")) {
      const frame = parseFromHost(message);
      if (frame === null) return void ws.close(1008, "bad frame");
      const phone = this.ctx.getWebSockets(`p:${frame.client}`)[0];
      if (phone === undefined) return;
      if (frame.kind === "message") phone.send(frame.data);
      else phone.close(1000, "closed by host");
      return;
    }
    const client = tags.find((t) => t.startsWith("p:"))?.slice(2);
    const host = this.ctx.getWebSockets("host")[0];
    if (client === undefined || host === undefined) return void ws.close(1013, "host offline");
    const state = ws.deserializeAttachment() as PhoneState | null;
    const now = Date.now();
    const bucket = take(state?.bucket ?? newBucket(now), now);
    if (bucket === null) return void ws.close(1008, "too many frames");
    ws.serializeAttachment({ openedAt: state?.openedAt ?? now, sent: true, bucket } satisfies PhoneState);
    host.send(encodeToHost({ kind: "message", client, data: message }));
  }

  override webSocketClose(ws: WebSocket): void {
    const tags = this.ctx.getTags(ws);
    if (tags.includes("host")) {
      for (const phone of this.ctx.getWebSockets("phone")) phone.close(1012, "host left");
      return;
    }
    const client = tags.find((t) => t.startsWith("p:"))?.slice(2);
    const host = this.ctx.getWebSockets("host")[0];
    if (client !== undefined && host !== undefined) host.send(encodeToHost({ kind: "close", client }));
  }

  /** Drops phones that connected and then stayed silent past the first-frame deadline. */
  override async alarm(): Promise<void> {
    const now = Date.now();
    let waiting = false;
    for (const phone of this.ctx.getWebSockets("phone")) {
      const state = phone.deserializeAttachment() as PhoneState | null;
      if (state === null || state.sent) continue;
      if (firstFrameOverdue(state.openedAt, state.sent, now)) phone.close(1008, "no first frame");
      else waiting = true;
    }
    if (waiting) await this.ctx.storage.setAlarm(now + 1_000);
  }

  override webSocketError(ws: WebSocket): void {
    this.webSocketClose(ws);
  }
}
