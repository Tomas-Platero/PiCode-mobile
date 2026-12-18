/**
 * Phase 0 spike: spawn `pi --mode rpc`, query state/models, send one prompt
 * and stream the reply. Throwaway code to validate the protocol assumptions.
 *
 * Usage: node spike/rpc-spike.ts [prompt]
 */
import { spawn } from "node:child_process";
import { JsonlSplitter, serializeRecord } from "../src/jsonl.ts";

const prompt = process.argv[2] ?? "Reply with exactly the single word: pong";
const TIMEOUT_MS = 120_000;

// shell:true so Windows resolves pi.cmd; args are static so there is no injection surface.
const child = spawn("pi", ["--mode", "rpc", "--no-session"], {
  shell: process.platform === "win32",
  stdio: ["pipe", "pipe", "pipe"],
});

const pending = new Map<string, (r: any) => void>();
let nextId = 1;

function send(command: Record<string, unknown>): Promise<any> {
  const id = String(nextId++);
  return new Promise((resolve) => {
    pending.set(id, resolve);
    child.stdin.write(serializeRecord({ ...command, id }));
  });
}

const settled = new Promise<void>((resolve) => {
  const splitter = new JsonlSplitter();
  child.stdout.setEncoding("utf8");

  const handle = (line: string) => {
    let msg: any;
    try {
      msg = JSON.parse(line);
    } catch {
      console.error("[non-JSON stdout]", line);
      return;
    }
    if (msg.type === "response" && pending.has(msg.id)) {
      pending.get(msg.id)!(msg);
      pending.delete(msg.id);
    } else if (msg.type === "message_update") {
      const e = msg.assistantMessageEvent;
      if (e?.type === "text_delta") process.stdout.write(e.delta ?? "");
    } else if (msg.type === "tool_execution_start") {
      console.log(`\n[tool] ${msg.toolName}`);
    } else if (msg.type === "extension_ui_request") {
      console.log(`\n[ui_request] ${msg.method}`, msg.title ?? "");
    } else if (msg.type === "agent_settled") {
      resolve();
    } else {
      console.error(`[event] ${msg.type}`);
    }
  };

  child.stdout.on("data", (chunk: string) => splitter.push(chunk).forEach(handle));
  child.stdout.on("end", () => splitter.flush().forEach(handle));
});

child.stderr.setEncoding("utf8");
child.stderr.on("data", (d: string) => process.stderr.write(`[pi stderr] ${d}`));

const timer = setTimeout(() => {
  console.error("\nTimed out waiting for agent_settled");
  child.kill();
  process.exit(1);
}, TIMEOUT_MS);

const state = await send({ type: "get_state" });
console.log("get_state ->", JSON.stringify(state.data ?? state).slice(0, 400));

const models = await send({ type: "get_available_models" });
const list = models.data?.models ?? models.data ?? [];
console.log("available models:", Array.isArray(list) ? list.length : "unknown shape");

console.log(`\nprompt: ${prompt}\n--- reply ---`);
const started = await send({ type: "prompt", message: prompt });
console.log("\n[prompt response]", JSON.stringify(started.data ?? started));
await settled;
console.log("\n--- agent_settled ---");

clearTimeout(timer);
child.stdin.end(); // orderly shutdown
