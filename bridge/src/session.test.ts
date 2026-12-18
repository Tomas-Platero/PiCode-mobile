import { test } from "node:test";
import assert from "node:assert/strict";
import { fileURLToPath } from "node:url";
import { Session } from "./session.ts";

const fakePi = fileURLToPath(new URL("./testing/fake-pi.ts", import.meta.url));

function makeSession(logLimit?: number): Session {
  const session = new Session({
    id: "s1",
    cwd: process.cwd(),
    spec: { command: process.execPath, args: [fakePi] },
    logLimit,
  });
  session.start();
  return session;
}

async function waitFor(condition: () => boolean, ms = 5000): Promise<void> {
  const deadline = Date.now() + ms;
  while (!condition()) {
    if (Date.now() > deadline) throw new Error("timed out");
    await new Promise((r) => setTimeout(r, 10));
  }
}

test("assigns increasing seq starting at 1 and excludes command responses", async () => {
  const session = makeSession();
  await waitFor(() => session.lastSeq >= 1); // boot setStatus
  const response = await session.proc.request({ type: "get_state" });
  assert.equal(response.success, true);
  assert.equal(session.lastSeq, 1, "responses must not be logged as events");
  const sub = session.subscribe(() => {}, 0);
  assert.deepEqual(
    sub.replay.map((e) => e.seq),
    [1],
  );
  session.proc.stop();
});

test("subscribe replays only events after `since` and then streams live ones", async () => {
  const session = makeSession();
  await waitFor(() => session.lastSeq >= 1);
  await session.proc.request({ type: "prompt", message: "hi" }); // agent_start, ui request
  await waitFor(() => session.lastSeq >= 3);

  const live: number[] = [];
  const sub = session.subscribe((e) => live.push(e.seq), 1);
  assert.deepEqual(
    sub.replay.map((e) => e.seq),
    [2, 3],
  );
  assert.equal(sub.gap, false);

  session.proc.write({ type: "extension_ui_response", id: "ui1", confirmed: true });
  await waitFor(() => live.length >= 3);
  assert.deepEqual(live.slice(0, 3), [4, 5, 6]);
  sub.unsubscribe();
  session.proc.stop();
});

test("reports a gap when events were evicted from the ring buffer", async () => {
  const session = makeSession(2);
  await waitFor(() => session.lastSeq >= 1);
  await session.proc.request({ type: "prompt", message: "hi" });
  await waitFor(() => session.lastSeq >= 3);
  const sub = session.subscribe(() => {}, 0);
  assert.equal(sub.gap, true);
  assert.equal(sub.oldestSeq, 2);
  assert.deepEqual(
    sub.replay.map((e) => e.seq),
    [2, 3],
  );
  session.proc.stop();
});

test("logs an exit event, rejects pending requests and refuses later ones", async () => {
  const session = makeSession();
  await waitFor(() => session.lastSeq >= 1);
  await assert.rejects(session.proc.request({ type: "crash" }), /exited/);
  await waitFor(() => session.exited);
  const sub = session.subscribe(() => {}, 0);
  const last = sub.replay.at(-1)!;
  assert.equal(last.event.type, "bridge_session_exit");
  assert.equal(last.event.code, 3);
  await assert.rejects(session.proc.request({ type: "get_state" }), /not running/);
});

test("an open approval survives eviction from the ring buffer and is redelivered on attach", async () => {
  const session = makeSession(3);
  await waitFor(() => session.lastSeq >= 1);
  await session.proc.request({ type: "prompt", message: "x" });
  await waitFor(() => session.lastSeq >= 3); // boot, agent_start, confirm request
  // Push the request out of the 3-event log with unrelated events.
  for (let i = 0; i < 5; i++) (session as unknown as { append(e: object): void }).append({ type: "noise", i });
  const sub = session.subscribe(() => {}, 0);
  const ids = sub.replay.filter((e) => e.event.type === "extension_ui_request").map((e) => e.event.id);
  assert.deepEqual(ids, ["ui1"], "pending confirm must be redelivered even if evicted");
  session.proc.stop();
});

test("a resolved approval is no longer redelivered", async () => {
  const session = makeSession(2);
  await waitFor(() => session.lastSeq >= 1);
  await session.proc.request({ type: "prompt", message: "x" });
  await waitFor(() => session.lastSeq >= 3);
  session.announceApprovalResolved("ui1");
  for (let i = 0; i < 5; i++) (session as unknown as { append(e: object): void }).append({ type: "noise", i });
  const sub = session.subscribe(() => {}, 0);
  assert.equal(sub.replay.some((e) => e.event.type === "extension_ui_request"), false);
  session.proc.stop();
});
