import { parseArgs } from "node:util";
import { defaultLaunchSpec } from "./launch.ts";
import { startBridgeServer } from "./server.ts";
import { SessionManager } from "./session-manager.ts";

const LOOPBACK_HOSTS = new Set(["127.0.0.1", "::1", "localhost"]);

const { values } = parseArgs({
  options: {
    host: { type: "string", default: "127.0.0.1" },
    port: { type: "string", default: "8787" },
    root: { type: "string", multiple: true },
  },
});

const host = values.host!;
const port = Number(values.port);
if (!Number.isInteger(port) || port < 0 || port > 65535) {
  console.error(`invalid --port: ${values.port}`);
  process.exit(2);
}

// Pairing and authentication arrive in phase 2. Until then, anything that can reach the
// socket controls an agent that runs shell commands, so only loopback is allowed.
if (!LOOPBACK_HOSTS.has(host)) {
  console.error(`refusing to listen on ${host}: authentication is not implemented yet (phase 2). Use 127.0.0.1.`);
  process.exit(2);
}

const roots = values.root && values.root.length > 0 ? values.root : [process.cwd()];
const manager = new SessionManager({
  allowedRoots: roots,
  launch: () => defaultLaunchSpec(),
  onStderr: (sessionId, text) => process.stderr.write(`[pi ${sessionId.slice(0, 8)}] ${text}`),
});

const server = await startBridgeServer({ host, port, manager });
console.error(`bridge listening on ws://${host}:${server.port}`);
console.error(`allowed folders: ${roots.join(", ")}`);

const shutdown = async () => {
  manager.closeAll();
  await server.close();
  process.exit(0);
};
process.on("SIGINT", shutdown);
process.on("SIGTERM", shutdown);
