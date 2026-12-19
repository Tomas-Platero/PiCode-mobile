import { execFile } from "node:child_process";
import { mkdtemp, readFile, rm, writeFile } from "node:fs/promises";
import { availableParallelism, tmpdir } from "node:os";
import { join } from "node:path";
import { promisify } from "node:util";

const execFileAsync = promisify(execFile);

export interface Transcript {
  text: string;
  language?: string;
}

/** Turns recorded audio into text with the model the PC is configured with. */
export type Transcribe = (audio: Buffer, mime: string, language?: string, interim?: boolean) => Promise<Transcript>;

type FetchLike = (input: string, init?: RequestInit) => Promise<Response>;

const MIME_EXTENSIONS: Record<string, string> = {
  "audio/wav": "wav",
  "audio/x-wav": "wav",
  "audio/mp4": "m4a",
  "audio/m4a": "m4a",
  "audio/x-m4a": "m4a",
  "audio/webm": "webm",
  "audio/ogg": "ogg",
  "audio/mpeg": "mp3",
};

function extensionFor(mime: string): string {
  return MIME_EXTENSIONS[mime] ?? "wav";
}

/** Strips non-speech annotations whisper adds on silence or noise (`[Música]`, `[BLANK_AUDIO]`, `♪…♪`). */
export function cleanTranscript(raw: string): string {
  return raw
    .replace(/\[[^\]]*\]/g, " ")
    .replace(/♪[^♪]*♪/g, " ")
    .replace(/\((?:music|música|musica|applause|aplausos|laughter|risas|silence|silencio|inaudible|noise|ruido|background noise)[^)]*\)/gi, " ")
    .replace(/[ \t]+/g, " ")
    .replace(/\s*\n\s*/g, " ")
    .replace(/^[\s,.;:!?-]+/, "")
    .trim();
}

/**
 * Picks the transcription backend from the environment:
 * - PICODE_TRANSCRIBE_PROVIDER=whisper|openai|deepgram overrides auto-detection.
 * - Auto: OPENAI_API_KEY -> openai, DEEPGRAM_API_KEY -> deepgram, otherwise local whisper.
 */
export function createTranscriber(env: NodeJS.ProcessEnv = process.env, fetchImpl: FetchLike = fetch): Transcribe {
  const requested = (env.PICODE_TRANSCRIBE_PROVIDER ?? "").trim().toLowerCase();
  const provider =
    requested ||
    (env.OPENAI_API_KEY ? "openai" : env.DEEPGRAM_API_KEY ? "deepgram" : "whisper");
  switch (provider) {
    case "openai":
      return openAiTranscriber(env, fetchImpl);
    case "deepgram":
      return deepgramTranscriber(env, fetchImpl);
    case "whisper":
      return whisperTranscriber(env);
    default:
      throw new Error(`unknown transcription provider: ${provider}`);
  }
}

function openAiTranscriber(env: NodeJS.ProcessEnv, fetchImpl: FetchLike): Transcribe {
  return async (audio, mime, language) => {
    const key = env.OPENAI_API_KEY;
    if (!key) throw new Error("OPENAI_API_KEY is not set on the PC");
    const base = (env.OPENAI_BASE_URL ?? "https://api.openai.com/v1").replace(/\/+$/, "");
    const form = new FormData();
    form.append("file", new Blob([Uint8Array.from(audio)], { type: mime }), `voice.${extensionFor(mime)}`);
    form.append("model", env.PICODE_TRANSCRIBE_MODEL ?? "gpt-4o-mini-transcribe");
    form.append("response_format", "json");
    if (language) form.append("language", language);
    const response = await fetchImpl(`${base}/audio/transcriptions`, {
      method: "POST",
      headers: { authorization: `Bearer ${key}` },
      body: form,
      signal: AbortSignal.timeout(60_000),
    });
    const body = (await response.json().catch(() => ({}))) as { text?: unknown; error?: { message?: unknown } };
    if (!response.ok) {
      const detail = typeof body.error?.message === "string" ? body.error.message : `HTTP ${response.status}`;
      throw new Error(`transcription failed: ${detail}`);
    }
    if (typeof body.text !== "string") throw new Error("transcription failed: empty response");
    const text = cleanTranscript(body.text);
    if (!text) throw new Error("transcription failed: no speech detected");
    return { text, language };
  };
}

function deepgramTranscriber(env: NodeJS.ProcessEnv, fetchImpl: FetchLike): Transcribe {
  return async (audio, mime, language) => {
    const key = env.DEEPGRAM_API_KEY;
    if (!key) throw new Error("DEEPGRAM_API_KEY is not set on the PC");
    const base = (env.DEEPGRAM_BASE_URL ?? "https://api.deepgram.com/v1").replace(/\/+$/, "");
    const model = env.PICODE_TRANSCRIBE_MODEL ?? "nova-3";
    const params = new URLSearchParams({ model, smart_format: "true", punctuate: "true" });
    if (language) params.set("language", language);
    else params.set("detect_language", "true");
    const response = await fetchImpl(`${base}/listen?${params.toString()}`, {
      method: "POST",
      headers: { authorization: `Token ${key}`, "content-type": mime },
      body: new Uint8Array(audio),
      signal: AbortSignal.timeout(60_000),
    });
    const body = (await response.json().catch(() => ({}))) as {
      err_msg?: unknown;
      results?: { channels?: { detected_language?: string; alternatives?: { transcript?: string }[] }[] };
    };
    if (!response.ok) {
      const detail = typeof body.err_msg === "string" ? body.err_msg : `HTTP ${response.status}`;
      throw new Error(`transcription failed: ${detail}`);
    }
    const channel = body.results?.channels?.[0];
    const text = cleanTranscript(channel?.alternatives?.[0]?.transcript ?? "");
    if (!text) throw new Error("transcription failed: no speech detected");
    return { text, language: channel?.detected_language };
  };
}

/** Local whisper.cpp: no API key, any language, punctuation included. */
function whisperTranscriber(env: NodeJS.ProcessEnv): Transcribe {
  return async (audio, mime, language, interim) => {
    const model = interim && env.PICODE_WHISPER_FAST_MODEL ? env.PICODE_WHISPER_FAST_MODEL : env.PICODE_WHISPER_MODEL;
    if (!model) {
      throw new Error("transcription is not configured on the PC (set OPENAI_API_KEY, DEEPGRAM_API_KEY or PICODE_WHISPER_MODEL)");
    }
    const bin = env.PICODE_WHISPER_BIN ?? "whisper-cli";
    const ffmpeg = env.PICODE_FFMPEG ?? "ffmpeg";
    const dir = await mkdtemp(join(tmpdir(), "picode-voice-"));
    try {
      const suffix = extensionFor(mime);
      const input = join(dir, `input.${suffix}`);
      await writeFile(input, audio);
      let wav = input;
      if (suffix !== "wav") {
        wav = join(dir, "input.wav");
        await execFileAsync(ffmpeg, ["-y", "-i", input, "-ar", "16000", "-ac", "1", "-c:a", "pcm_s16le", wav], {
          timeout: 60_000,
        });
      }
      const prefix = join(dir, "out");
      const configured = Number.parseInt(env.PICODE_WHISPER_THREADS ?? "", 10);
      const threads = Number.isInteger(configured) && configured > 0 ? configured : Math.min(16, Math.max(1, availableParallelism()));
      const args = ["-m", model, "-f", wav, "-l", language ?? "auto", "-t", String(threads), "-otxt", "-of", prefix];
      const { stdout, stderr } = await execFileAsync(bin, args, { timeout: 120_000, maxBuffer: 16 * 1024 * 1024 });
      const text = cleanTranscript(await readFile(`${prefix}.txt`, "utf8"));
      if (!text) throw new Error("transcription failed: no speech detected");
      const detected = /auto-detected language:\s*([a-zA-Z-]+)/.exec(`${stdout}\n${stderr}`)?.[1]?.toLowerCase();
      return { text, language: language ?? detected };
    } finally {
      await rm(dir, { recursive: true, force: true }).catch(() => {});
    }
  };
}
