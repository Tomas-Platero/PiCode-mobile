import { after, before, test } from "node:test";
import assert from "node:assert/strict";
import { mkdirSync, mkdtempSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { fileURLToPath } from "node:url";
import WebSocket from "ws";
import { startBridgeServer, type BridgeServer } from "./server.ts";
import { SessionManager } from "./session-manager.ts";

const fakePi = fileURLToPath(new URL("./testing/fake-pi.ts", import.meta.url));

let root: string;
let outside: string;
let manager: SessionManager;
let server: BridgeServer;

before(async () => {
  const base = mkdtempSync(join(tmpdir(), "bridge-test-"));
  root = join(base, "allowed");
  outside = join(base, "outside");
  mkdirSync(join(root, "proj"), { recursive: true });
  mkdirSync(outside);
  manager = new SessionManager({
    allowedRoots: [root],
    launch: () => ({ command: process.execPath, args: [fakePi] }),
    logLimit: 100,
  });
  server = await startBridgeServer({ host: "127.0.0.1", port: 0, manager });
});

after(async () => {
  manager.closeAll();
  await server.close();
  // Windows keeps the folder locked until the fake pi children (cwd = root) finish exiting.
  try {
    rmSync(join(root, ".."), { recursive: true, force: true, maxRetries: 20, retryDelay: 100 });
  } catch {
    // leftover temp dir is harmless; do not fail the suite on cleanup
  }
});

type Msg = Record<string, any>;

async function connect() {
  const ws = new WebSocket(`ws://127.0.0.1:${server.port}`);
  const messages: Msg[] = [];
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
  return { ws, messages, send, waitFor };
}

const isDelta = (text: string) => (m: Msg) =>
  m.type === "event" && m.event.assistantMessageEvent?.delta === text;

test("greets with the protocol version", async () => {
  const c = await connect();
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

  // the approval is answered by someone else while A is offline
  const b = await connect();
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
