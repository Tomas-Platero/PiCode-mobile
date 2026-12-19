import { test } from "node:test";
import assert from "node:assert/strict";
import { cleanTranscript, createTranscriber } from "./transcribe.ts";
import { MAX_TRANSCRIBE_AUDIO_BASE64, parseClientMessage } from "./protocol.ts";

test("openai transcription posts multipart audio and returns the text", async () => {
  let url = "";
  let init: RequestInit | undefined;
  const fakeFetch = async (input: string, options?: RequestInit) => {
    url = input;
    init = options;
    return new Response(JSON.stringify({ text: " ¿Qué tal? " }), { status: 200, headers: { "content-type": "application/json" } });
  };
  const transcribe = createTranscriber(
    { PICODE_TRANSCRIBE_PROVIDER: "openai", OPENAI_API_KEY: "sk-test" },
    fakeFetch as typeof fetch,
  );
  const result = await transcribe(Buffer.from("RIFF"), "audio/wav", "es");
  assert.equal(result.text, "¿Qué tal?");
  assert.equal(url, "https://api.openai.com/v1/audio/transcriptions");
  assert.equal(init?.method, "POST");
  assert.equal((init?.headers as Record<string, string>).authorization, "Bearer sk-test");
  const body = init?.body as FormData;
  assert.equal(body.get("model"), "gpt-4o-mini-transcribe");
  assert.equal(body.get("response_format"), "json");
  assert.equal(body.get("language"), "es");
});

test("openai transcription needs a key", async () => {
  const transcribe = createTranscriber({ PICODE_TRANSCRIBE_PROVIDER: "openai" });
  await assert.rejects(() => transcribe(Buffer.from("x"), "audio/wav"), /OPENAI_API_KEY/);
});

test("deepgram transcription asks for smart formatting and detected language", async () => {
  let url = "";
  let init: RequestInit | undefined;
  const fakeFetch = async (input: string, options?: RequestInit) => {
    url = input;
    init = options;
    return new Response(
      JSON.stringify({
        results: { channels: [{ detected_language: "es", alternatives: [{ transcript: "¿qué tal estás?" }] }] },
      }),
      { status: 200, headers: { "content-type": "application/json" } },
    );
  };
  const transcribe = createTranscriber({ DEEPGRAM_API_KEY: "dg-test" }, fakeFetch as typeof fetch);
  const result = await transcribe(Buffer.from("wav"), "audio/wav");
  assert.equal(result.text, "¿qué tal estás?");
  assert.equal(result.language, "es");
  assert.ok(url.startsWith("https://api.deepgram.com/v1/listen?"));
  const params = new URL(url).searchParams;
  assert.equal(params.get("model"), "nova-3");
  assert.equal(params.get("smart_format"), "true");
  assert.equal(params.get("punctuate"), "true");
  assert.equal(params.get("detect_language"), "true");
  assert.equal((init?.headers as Record<string, string>).authorization, "Token dg-test");
});

test("whisper without a model explains how to configure transcription", async () => {
  const transcribe = createTranscriber({});
  await assert.rejects(() => transcribe(Buffer.from("x"), "audio/wav"), /not configured/);
});

test("an unknown provider is refused at startup", () => {
  assert.throws(() => createTranscriber({ PICODE_TRANSCRIBE_PROVIDER: "bogus" }), /unknown transcription provider/);
});

test("non-speech annotations are stripped from transcripts", () => {
  assert.equal(cleanTranscript("[Música]"), "");
  assert.equal(cleanTranscript("[BLANK_AUDIO]"), "");
  assert.equal(cleanTranscript("Hola ♪ la la ♪"), "Hola");
  assert.equal(cleanTranscript("(música) Hola, ¿qué tal?"), "Hola, ¿qué tal?");
  assert.equal(cleanTranscript("[Música de fondo] Hola, ¿qué tal?"), "Hola, ¿qué tal?");
  assert.equal(cleanTranscript("Hola (por favor), ¿puedes revisar?"), "Hola (por favor), ¿puedes revisar?");
});

test("transcribe frames are validated", () => {
  const audio = Buffer.from("RIFF").toString("base64");
  assert.deepEqual(parseClientMessage({ type: "transcribe", id: "t1", mime: "audio/wav", audio }), {
    type: "transcribe",
    id: "t1",
    mime: "audio/wav",
    audio,
    language: undefined,
    interim: undefined,
  });
  assert.equal(parseClientMessage({ type: "transcribe", mime: "audio/wav", audio }), "id required");
  assert.equal(parseClientMessage({ type: "transcribe", id: "t1", mime: "text/plain", audio }), "unsupported audio type");
  assert.equal(parseClientMessage({ type: "transcribe", id: "t1", mime: "audio/wav", audio: "no!" }), "audio must be base64");
  assert.equal(
    parseClientMessage({ type: "transcribe", id: "t1", mime: "audio/wav", audio: "A".repeat(MAX_TRANSCRIBE_AUDIO_BASE64 + 1) }),
    "audio too large",
  );
  const withLanguage = parseClientMessage({ type: "transcribe", id: "t1", mime: "audio/wav", audio, language: "es-ES" });
  assert.ok(typeof withLanguage !== "string");
  assert.equal(withLanguage.type, "transcribe");
  assert.equal(parseClientMessage({ type: "transcribe", id: "t1", mime: "audio/wav", audio, language: "12" }), "invalid language");
  const interim = parseClientMessage({ type: "transcribe", id: "t1", mime: "audio/wav", audio, interim: true });
  assert.ok(typeof interim !== "string");
  assert.equal(interim.type === "transcribe" && interim.interim, true);
  assert.equal(parseClientMessage({ type: "transcribe", id: "t1", mime: "audio/wav", audio, interim: "yes" }), "interim must be a boolean");
});
