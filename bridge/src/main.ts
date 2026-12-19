import { homedir } from "node:os";
import { join } from "node:path";
import { createInterface } from "node:readline";
import { parseArgs } from "node:util";
import QRCode from "qrcode";
import { AuthService, DeviceStore } from "./auth.ts";
import { defaultLaunchSpec } from "./launch.ts";
import { buildPairingUri } from "./pairing-uri.ts";
import { startBridgeServer } from "./server.ts";
import { SessionManager } from "./session-manager.ts";
import { loadOrCreateTlsIdentity } from "./tls.ts";
import { createTranscriber } from "./transcribe.ts";

const USAGE = `Usage:
  node src/main.ts [serve] [--host <ip>] [--port <n>] [--root <dir>]... [--advertise-host <host>] [--pair]
  node src/main.ts devices list
  node src/main.ts devices revoke <deviceId>

serve options:
  --host <ip>              Interface to bind (default 127.0.0.1). Use your Tailscale/LAN IP for the phone.
  --port <n>               Port (default 8787)
  --root <dir>             Folder sessions may start in; repeatable (default: current folder)
  --advertise-host <host>  Host the phone should connect to, if different from --host
  --pair                   Print a pairing QR code on start; type "pair" + Enter to print another
  --allow-all-interfaces   Permit --host 0.0.0.0 / :: (not recommended)

Voice transcription (pick one; the phone only sends audio, the model runs here):
  PICODE_TRANSCRIBE_PROVIDER=whisper|openai|deepgram   (default: auto by the keys below)
  whisper:   PICODE_WHISPER_MODEL=<ggml model>, PICODE_WHISPER_BIN=<whisper-cli> (default on PATH)
  openai:    OPENAI_API_KEY=<key>, optional PICODE_TRANSCRIBE_MODEL=gpt-4o-mini-transcribe
  deepgram:  DEEPGRAM_API_KEY=<key>, optional PICODE_TRANSCRIBE_MODEL=nova-3

State (certificate, paired devices) lives in $PICODE_MOBILE_HOME or ~/.picode-mobile.`;

const stateDir = process.env.PICODE_MOBILE_HOME ?? join(homedir(), ".picode-mobile");
const store = new DeviceStore(join(stateDir, "devices.json"));

const { values, positionals } = parseArgs({
  allowPositionals: true,
  options: {
    host: { type: "string", default: "127.0.0.1" },
    port: { type: "string", default: "8787" },
    root: { type: "string", multiple: true },
    "advertise-host": { type: "string" },
    pair: { type: "boolean", default: false },
    "allow-all-interfaces": { type: "boolean", default: false },
    help: { type: "boolean", short: "h", default: false },
  },
});

function fail(message: string): never {
  console.error(message);
  process.exit(2);
}

const [command = "serve", ...rest] = positionals;

if (values.help) {
  console.error(USAGE);
  process.exit(0);
}

if (command === "devices") {
  const [action, id] = rest;
  if (action === "list") {
    const devices = store.list();
    if (devices.length === 0) console.error("no paired devices");
    for (const d of devices) console.log(`${d.id}  ${d.name}  paired ${new Date(d.createdAt).toISOString()}`);
  } else if (action === "revoke" && id) {
    console.error(store.revoke(id) ? `revoked ${id}` : `no such device: ${id}`);
    process.exit(store.isActive(id) ? 1 : 0);
  } else {
    fail(USAGE);
  }
} else if (command === "serve") {
  await serve();
} else {
  fail(USAGE);
}

async function serve(): Promise<void> {
  const host = values.host!;
  const port = Number(values.port);
  if (!Number.isInteger(port) || port < 0 || port > 65535) fail(`invalid --port: ${values.port}`);
  if ((host === "0.0.0.0" || host === "::") && !values["allow-all-interfaces"]) {
    fail(`refusing to listen on every interface (${host}). Bind a specific IP (e.g. your Tailscale address) or pass --allow-all-interfaces.`);
  }

  const roots = values.root && values.root.length > 0 ? values.root : [process.cwd()];
  const manager = new SessionManager({
    allowedRoots: roots,
    launch: (context) => defaultLaunchSpec(context),
    onStderr: (sessionId, text) => process.stderr.write(`[pi ${sessionId.slice(0, 8)}] ${text}`),
  });
  const auth = new AuthService({ store });
  const identity = await loadOrCreateTlsIdentity(stateDir);
  const server = await startBridgeServer({
    host,
    port,
    manager,
    auth,
    tls: { key: identity.key, cert: identity.cert },
    transcribe: createTranscriber(),
  });

  const loopback = host === "127.0.0.1" || host === "::1" || host === "localhost";
  const advertiseHost = values["advertise-host"] ?? host;
  console.error(`bridge listening on wss://${host}:${server.port}`);
  console.error(`allowed folders: ${roots.join(", ")}`);
  console.error(`certificate fingerprint (sha256): ${identity.fingerprint}`);
  if (loopback && !values["advertise-host"]) {
    console.error("note: bound to loopback, so a phone cannot reach it. Use --host <tailscale/LAN ip> to pair a device.");
  }

  const printPairing = async () => {
    const { code, expiresAt } = auth.codes.issue();
    const uri = buildPairingUri({ host: advertiseHost, port: server.port, code, fingerprint: identity.fingerprint });
    console.error(await QRCode.toString(uri, { type: "terminal", small: true }));
    console.error(`pairing code (single use, expires ${new Date(expiresAt).toLocaleTimeString()}): ${code}`);
    console.error(`uri: ${uri}`);
  };

  if (values.pair) await printPairing();
  else console.error('run with --pair, or type "pair" + Enter, to show a pairing QR code');

  if (process.stdin.isTTY) {
    createInterface({ input: process.stdin }).on("line", (line) => {
      if (line.trim() === "pair") void printPairing();
    });
  }

  const shutdown = async () => {
    await server.close(); // tells the phones first
    manager.closeAll();
    process.exit(0);
  };
  process.on("SIGINT", shutdown);
  process.on("SIGTERM", shutdown);
}
