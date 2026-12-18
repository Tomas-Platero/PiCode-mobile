import { existsSync } from "node:fs";
import { homedir } from "node:os";
import { join } from "node:path";
import type { PiLaunchSpec } from "./pi-process.ts";

/**
 * Default way to start pi in RPC mode. Prefers running pi's own launcher through
 * the current Node binary (no shell, no .cmd shim). Falls back to `pi` on PATH.
 * Sessions are persisted by pi so they can be resumed later.
 */
export function defaultLaunchSpec(context: { resumeId?: string } = {}): PiLaunchSpec {
  // `resumeId` was validated as letters, digits and dashes by the session manager, so it is safe even for the shell fallback.
  const resume = context.resumeId ? ["--session", context.resumeId] : [];
  const launcher = process.env.PI_LAUNCHER ?? join(homedir(), ".pi", "agent", "bin", "pi-launcher.js");
  if (existsSync(launcher)) {
    return { command: process.execPath, args: [launcher, "--mode", "rpc", ...resume] };
  }
  return { command: "pi", args: ["--mode", "rpc", ...resume], shell: process.platform === "win32" };
}
