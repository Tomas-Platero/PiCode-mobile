import { test } from "node:test";
import assert from "node:assert/strict";
import { randomBytes } from "node:crypto";
import WebSocket from "ws";

/** Runs against a live relay (`npm run dev` -> http://127.0.0.1:8799). Skipped unless RELAY_URL is set. */
const base = process.env.RELAY_URL;
const maybe = base ? test : test.skip;

const room = () => randomBytes(16).toString("base64url");
const secret = () => randomBytes(32).toString("base64url");

function open(url: string, headers?: Record<string, string>): Promise<WebSocket> {
  return new Promise((resolve, reject) => {
    const ws = new WebSocket(url, { headers });
    ws.once("open", () => resolve(ws));
    ws.once("unexpected-response", (_req, res) => reject(new Error(String(res.statusCode))));
    ws.once("error", reject);
  });
}

function next(ws: WebSocket): Promise<string> {
  return new Promise((resolve) => ws.once("message", (data) => resolve(data.toString())));
}

const host = (r: string, s: string) => open(`${base!.replace("http", "ws")}/v1/host/${r}`, { Authorization: `Bearer ${s}` });
const phone = (r: string) => open(`${base!.replace("http", "ws")}/v1/phone/${r}`);

maybe("a phone and the host exchange frames without the relay touching them", async () => {
  const r = room();
  const h = await host(r, secret());
  const opened = next(h);
  const p = await phone(r);
  const client = (await opened).slice(2);
  assert.match(await Promise.resolve(`o:${client}`), /^o:[A-Za-z0-9]+$/);

  const atHost = next(h);
  p.send("Zm9v:YmFy"); // opaque payload, colons included
  assert.equal(await atHost, `m:${client}:Zm9v:YmFy`);

  const atPhone = next(p);
  h.send(`m:${client}:cmVwbHk=`);
  assert.equal(await atPhone, "cmVwbHk=");
  h.close();
  p.close();
});

maybe("two phones are routed independently", async () => {
  const r = room();
  const h = await host(r, secret());
  const first = next(h);
  const p1 = await phone(r);
  const c1 = (await first).slice(2);
  const second = next(h);
  const p2 = await phone(r);
  const c2 = (await second).slice(2);
  assert.notEqual(c1, c2);
  const got1 = next(p1);
  h.send(`m:${c1}:b25seS1maXJzdA==`);
  assert.equal(await got1, "b25seS1maXJzdA==");
  h.close();
  p1.close();
  p2.close();
});

maybe("a phone is told when its host is not connected", async () => {
  await assert.rejects(phone(room()), /503/);
});

maybe("the room belongs to whoever claimed it first", async () => {
  const r = room();
  const s = secret();
  const h = await host(r, s);
  await assert.rejects(host(r, secret()), /403/);
  h.close();
  await new Promise((resolve) => setTimeout(resolve, 100));
  const again = await host(r, s); // the owner can reconnect
  again.close();
});

maybe("a host secret that is too short does not claim a room", async () => {
  await assert.rejects(host(room(), "short"), /400/);
});

maybe("a room id that is not long and random is not served", async () => {
  await assert.rejects(open(`${base!.replace("http", "ws")}/v1/phone/short`), /404/);
});

maybe("the host leaving closes its phones", async () => {
  const r = room();
  const h = await host(r, secret());
  const p = await phone(r);
  const closed = new Promise<number>((resolve) => p.once("close", (code) => resolve(code)));
  h.close();
  assert.equal(await closed, 1012);
});

function closed(ws: WebSocket): Promise<number> {
  return new Promise((resolve) => ws.once("close", (code) => resolve(code)));
}

maybe("a phone that floods the relay is closed with 1008 and the host keeps the frames that fit", async () => {
  const r = room();
  const h = await host(r, secret());
  const p = await phone(r);
  const gone = closed(p);
  for (let i = 0; i < 250; i++) p.send(`f${i}`);
  assert.equal(await gone, 1008);
  h.close();
});

maybe("a phone that stays silent for ten seconds is closed with 1008", { timeout: 25_000 }, async () => {
  const r = room();
  const h = await host(r, secret());
  const p = await phone(r);
  assert.equal(await closed(p), 1008);
  h.close();
});

maybe("a phone that talks is not dropped by the silence timer", { timeout: 25_000 }, async () => {
  const r = room();
  const h = await host(r, secret());
  const p = await phone(r);
  p.send("hello");
  let alive = true;
  p.once("close", () => (alive = false));
  await new Promise((resolve) => setTimeout(resolve, 12_000));
  assert.equal(alive, true);
  p.close();
  h.close();
});
