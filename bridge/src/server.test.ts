import { after, before, test } from "node:test";
import assert from "node:assert/strict";
import { mkdirSync, mkdtempSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { fileURLToPath } from "node:url";
import WebSocket from "ws";
import { AuthService, DeviceStore, FailureThrottle } from "./auth.ts";
import { startBridgeServer, type BridgeServer } from "./server.ts";
import { SessionManager } from "./session-manager.ts";
import { loadOrCreateTlsIdentity } from "./tls.ts";

const fakePi = fileURLToPath(new URL("./testing/fake-pi.ts", import.meta.url));

let base: string;
let root: string;
let outside: string;
let manager: SessionManager;
let auth: AuthService;
let server: BridgeServer;

const launch = () => ({ command: process.execPath, args: [fakePi] });

before(async () => {
  base = mkdtempSync(join(tmpdir(), "bridge-test-"));
  root = join(base, "allowed");
  outside = join(base, "outside");
  mkdirSync(join(root, "proj"), { recursive: true });
  mkdirSync(outside);
  manager = new SessionManager({ allowedRoots: [root], launch, logLimit: 100 });
  auth = new AuthService({
    store: new DeviceStore(join(base, "devices.json")),
    // generous: every test client connects from 127.0.0.1
    throttle: new FailureThrottle(1000),
  });
  server = await startBridgeServer({
    host: "127.0.0.1",
    port: 0,
    manager,
    auth,
    authDeadlineMs: 400,
    revalidateMs: 50,
  });
});

after(async () => {
  manager.closeAll();
  await server.close();
  // Windows keeps the folder locked until the fake pi children (cwd = root) finish exiting.
  try {
    rmSync(base, { recursive: true, force: true, maxRetries: 20, retryDelay: 100 });
  } catch {
    // leftover temp dir is harmless; do not fail the suite on cleanup
  }
});

type Msg = Record<string, any>;

interface ClientOptions {
  port?: number;
  scheme?: "ws" | "wss";
  wsOptions?: WebSocket.ClientOptions;
  /** Skip the automatic pairing so a test can exercise authentication itself. */
  raw?: boolean;
  authService?: AuthService;
}

async function connect(options: ClientOptions = {}) {
  const ws = new WebSocket(`${options.scheme ?? "ws"}://127.0.0.1:${options.port ?? server.port}`, options.wsOptions);
  const messages: Msg[] = [];
  const closed = new Promise<{ code: number }>((resolve) => ws.on("close", (code) => resolve({ code })));
  ws.on("message", (data) => messages.push(JSON.parse(data.toString())));
  await new Promise<void>((resolve, reject) => {
    ws.once("open", resolve);
    ws.once("error", reject);
  });
  const send = (message: Msg) => ws.send(JSON.stringify(message));
  const waitFor = async (predicate: (m: Msg) => boolean, ms = 5000): Promise<Msg> => {
    const deadline = Date.now() + ms;
    for (;;) {
      const found = messages.find(predicate);
      if (found) return found;
      if (Date.now() > deadline) throw new Error(`timed out; got ${JSON.stringify(messages.map((m) => m.type))}`);
      await new Promise((r) => setTimeout(r, 10));
    }
  };
  const client = { ws, messages, send, waitFor, closed, deviceId: "", token: "" };
  if (!options.raw) {
    const service = options.authService ?? auth;
    send({ type: "pair", code: service.codes.issue().code, deviceName: "test-phone" });
    const paired = await waitFor((m) => m.type === "paired");
    client.deviceId = paired.deviceId;
    client.token = paired.token;
    messages.length = 0;
  }
  return client;
}

const isDelta = (text: string) => (m: Msg) =>
  m.type === "event" && m.event.assistantMessageEvent?.delta === text;

test("greets with the protocol version", async () => {
  const c = await connect({ raw: true });
  const hello = await c.waitFor((m) => m.type === "hello");
  assert.equal(hello.protocol, 1);
  c.ws.close();
});

test("create_session auto-attaches and replays startup events from seq 1", async () => {
  const c = await connect();
  c.send({ type: "create_session", cwd: join(root, "proj"), name: "demo" });
  const created = await c.waitFor((m) => m.type === "session_created");
  assert.equal(created.session.name, "demo");
  const attached = await c.waitFor((m) => m.type === "attached");
  assert.equal(attached.gap, false);
  const first = await c.waitFor((m) => m.type === "event");
  assert.equal(first.seq, 1);
  assert.equal(first.event.method, "setStatus");
  c.ws.close();
});

test("full approval flow: prompt -> ui request -> confirm -> reply -> settled", async () => {
  const c = await connect();
  c.send({ type: "create_session" });
  const { session } = await c.waitFor((m) => m.type === "session_created");

  c.send({ type: "command", sessionId: session.sessionId, id: "c1", command: { type: "prompt", message: "rm -rf x" } });
  const response = await c.waitFor((m) => m.type === "response" && m.id === "c1");
  assert.equal(response.response.success, true);
  assert.equal(response.response.data.disposition, "started");

  const ui = await c.waitFor((m) => m.type === "event" && m.event.type === "extension_ui_request" && m.event.method === "confirm");
  assert.equal(ui.event.title, "Allow dangerous command?");

  c.send({ type: "ui_response", sessionId: session.sessionId, response: { id: ui.event.id, confirmed: true } });
  await c.waitFor(isDelta("approved"));
  await c.waitFor((m) => m.type === "event" && m.event.type === "agent_settled");
  c.ws.close();
});

test("a denied approval reaches pi as confirmed:false", async () => {
  const c = await connect();
  c.send({ type: "create_session" });
  const { session } = await c.waitFor((m) => m.type === "session_created");
  c.send({ type: "command", sessionId: session.sessionId, command: { type: "prompt", message: "x" } });
  const ui = await c.waitFor((m) => m.type === "event" && m.event.method === "confirm");
  c.send({ type: "ui_response", sessionId: session.sessionId, response: { id: ui.event.id, confirmed: false } });
  await c.waitFor(isDelta("denied"));
  c.ws.close();
});

test("rejects commands outside the allowlist without forwarding them", async () => {
  const c = await connect();
  c.send({ type: "create_session" });
  const { session } = await c.waitFor((m) => m.type === "session_created");
  c.send({ type: "command", sessionId: session.sessionId, id: "b1", command: { type: "bash", command: "whoami" } });
  const error = await c.waitFor((m) => m.type === "error" && m.id === "b1");
  assert.match(error.message, /not allowed/);
  c.ws.close();
});

test("rejects a cwd outside the folder allowlist, including path traversal", async () => {
  const c = await connect();
  c.send({ type: "create_session", cwd: outside });
  assert.match((await c.waitFor((m) => m.type === "error")).message, /allowlist/);
  c.messages.length = 0;
  c.send({ type: "create_session", cwd: join(root, "proj", "..", "..", "outside") });
  assert.match((await c.waitFor((m) => m.type === "error")).message, /allowlist/);
  c.ws.close();
});

test("rejects malformed messages", async () => {
  const c = await connect();
  c.ws.send("not json");
  assert.match((await c.waitFor((m) => m.type === "error")).message, /invalid JSON/);
  c.messages.length = 0;
  c.send({ type: "attach" });
  assert.match((await c.waitFor((m) => m.type === "error")).message, /sessionId/);
  c.ws.close();
});

test("a reconnecting client resumes with `since` and gets only what it missed", async () => {
  const a = await connect();
  a.send({ type: "create_session" });
  const { session } = await a.waitFor((m) => m.type === "session_created");
  a.send({ type: "command", sessionId: session.sessionId, command: { type: "prompt", message: "x" } });
  const ui = await a.waitFor((m) => m.type === "event" && m.event.method === "confirm");
  const lastSeen = ui.seq;
  a.ws.close(); // phone drops

  // the same device comes back on a new connection using its stored token
  const b = await connect({ raw: true });
  b.send({ type: "auth", deviceId: a.deviceId, token: a.token });
  await b.waitFor((m) => m.type === "authed");
  b.send({ type: "attach", sessionId: session.sessionId, since: lastSeen });
  const attached = await b.waitFor((m) => m.type === "attached");
  assert.equal(attached.gap, false);
  b.send({ type: "ui_response", sessionId: session.sessionId, response: { id: ui.event.id, confirmed: true } });
  await b.waitFor(isDelta("approved"));
  const seqs = b.messages.filter((m) => m.type === "event").map((m) => m.seq);
  assert.ok(seqs.every((s) => s > lastSeen), `unexpected replay of seen events: ${seqs}`);
  assert.deepEqual(seqs, [...seqs].sort((x, y) => x - y));
  b.ws.close();
});

test("close_session stops the process and removes the session", async () => {
  const c = await connect();
  c.send({ type: "create_session" });
  const { session } = await c.waitFor((m) => m.type === "session_created");
  c.send({ type: "close_session", sessionId: session.sessionId });
  await c.waitFor((m) => m.type === "session_closed");
  c.send({ type: "attach", sessionId: session.sessionId });
  assert.match((await c.waitFor((m) => m.type === "error")).message, /unknown session/);
  c.ws.close();
});

// ---- authentication ----

test("an unauthenticated client cannot do anything and is disconnected", async () => {
  const c = await connect({ raw: true });
  c.send({ type: "list_sessions" });
  assert.match((await c.waitFor((m) => m.type === "error")).message, /authentication required/);
  assert.equal((await c.closed).code, 4401);
});

test("a connection that never authenticates is closed after the deadline", async () => {
  const c = await connect({ raw: true });
  assert.equal((await c.closed).code, 4401);
});

test("a wrong pairing code is refused and closes the connection", async () => {
  const c = await connect({ raw: true });
  auth.codes.issue();
  c.send({ type: "pair", code: "WRONGCODE1", deviceName: "x" });
  assert.match((await c.waitFor((m) => m.type === "error")).message, /invalid credentials/);
  assert.equal((await c.closed).code, 4401);
});

test("a pairing code cannot be used twice", async () => {
  const { code } = auth.codes.issue();
  const first = await connect({ raw: true });
  first.send({ type: "pair", code, deviceName: "one" });
  await first.waitFor((m) => m.type === "paired");

  const second = await connect({ raw: true });
  second.send({ type: "pair", code, deviceName: "two" });
  assert.match((await second.waitFor((m) => m.type === "error")).message, /invalid credentials/);
  first.ws.close();
});

test("a bad device token is refused", async () => {
  const paired = await connect();
  const c = await connect({ raw: true });
  c.send({ type: "auth", deviceId: paired.deviceId, token: "not-the-token" });
  assert.match((await c.waitFor((m) => m.type === "error")).message, /invalid credentials/);
  assert.equal((await c.closed).code, 4401);
  paired.ws.close();
});

test("revoking a device closes its live connection and blocks re-auth", async () => {
  const c = await connect();
  assert.equal(auth.store.revoke(c.deviceId), true);
  assert.equal((await c.closed).code, 4403);

  const again = await connect({ raw: true });
  again.send({ type: "auth", deviceId: c.deviceId, token: c.token });
  assert.match((await again.waitFor((m) => m.type === "error")).message, /invalid credentials/);
});

test("repeated failures from one address are throttled", async () => {
  const strict = new AuthService({
    store: new DeviceStore(join(base, "strict-devices.json")),
    throttle: new FailureThrottle(3),
  });
  const strictServer = await startBridgeServer({ host: "127.0.0.1", port: 0, manager, auth: strict });
  try {
    for (let i = 0; i < 3; i++) {
      const c = await connect({ port: strictServer.port, raw: true });
      c.send({ type: "pair", code: "BADCODE", deviceName: "x" });
      await c.closed;
    }
    const c = await connect({ port: strictServer.port, raw: true });
    c.send({ type: "pair", code: strict.codes.issue().code, deviceName: "x" });
    assert.match((await c.waitFor((m) => m.type === "error")).message, /too many failed attempts/);
  } finally {
    await strictServer.close();
  }
});

// ---- TLS with certificate pinning ----

test("WSS: a client pinning the bridge certificate connects; a different pin is refused", async () => {
  const identity = await loadOrCreateTlsIdentity(join(base, "tls"));
  const tlsAuth = new AuthService({ store: new DeviceStore(join(base, "tls-devices.json")) });
  const tlsServer = await startBridgeServer({
    host: "127.0.0.1",
    port: 0,
    manager,
    auth: tlsAuth,
    tls: { key: identity.key, cert: identity.cert },
  });
  try {
    assert.match(identity.fingerprint, /^[0-9a-f]{64}$/);
    // Trust exactly this certificate (the QR delivers its fingerprint); the hostname is irrelevant.
    const pinned = { ca: identity.cert, checkServerIdentity: (() => undefined) as never };
    const ok = await connect({ port: tlsServer.port, scheme: "wss", wsOptions: pinned, authService: tlsAuth });
    ok.send({ type: "list_sessions" });
    await ok.waitFor((m) => m.type === "sessions");
    ok.ws.close();

    const other = await loadOrCreateTlsIdentity(join(base, "tls-other"));
    assert.notEqual(other.fingerprint, identity.fingerprint);
    await assert.rejects(
      connect({
        port: tlsServer.port,
        scheme: "wss",
        wsOptions: { ca: other.cert, checkServerIdentity: (() => undefined) as never },
        raw: true,
      }),
    );
  } finally {
    await tlsServer.close();
  }
});
