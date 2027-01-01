"use client";

import { useEffect, useState } from "react";
import { Providers, enhance, getJson } from "@/lib/api";

/** Suggests a rewrite. The user's text changes only when they accept it. */
export function EnhanceButton({ text, onAccept }: { text: string; onAccept: (text: string) => void }) {
  const [providers, setProviders] = useState<Providers>();
  const [choice, setChoice] = useState<string>(); // "provider/model"
  const [suggestion, setSuggestion] = useState<{ source: string; text: string }>();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string>();

  useEffect(() => {
    getJson<Providers>("/providers")
      .then(setProviders)
      .catch((e: Error) => setError(e.message));
  }, []);

  // Notes are private, so the local model is the default.
  const local = providers?.available.find((p) => p.id === "ollama");
  const selected = choice ?? (local ? `ollama/${local.models[0]}` : "");
  const [provider, ...rest] = selected.split("/");

  async function run() {
    setBusy(true);
    setError(undefined);
    setSuggestion(undefined);
    try {
      setSuggestion({ source: text, text: await enhance(text, provider, rest.join("/")) });
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="w-full space-y-2">
      <div className="flex flex-wrap items-center gap-2 text-sm">
        <button type="button" className="rounded border px-3 py-1" disabled={busy || !selected || !text.trim()} onClick={run}>
          {busy ? "Enhancing…" : "✨ Enhance with AI"}
        </button>
        <select
          aria-label="Model for enhancing"
          className="rounded border bg-transparent p-1"
          value={selected}
          onChange={(e) => setChoice(e.target.value)}
        >
          {providers?.available.map((p) => (
            <optgroup key={p.id} label={p.id}>
              {p.models.map((m) => (
                <option key={m} value={`${p.id}/${m}`}>
                  {m}
                </option>
              ))}
            </optgroup>
          ))}
        </select>
        {selected && provider !== "ollama" && <span className="opacity-60">This text will be sent to {provider}.</span>}
      </div>
      {error && <p role="alert" className="text-red-500">{error}</p>}
      {/* Hidden once the text has been edited, so accepting cannot overwrite newer changes. */}
      {suggestion?.source === text && (
        <div className="space-y-2 rounded border border-blue-500/50 p-2">
          <p className="whitespace-pre-wrap break-words">{suggestion.text}</p>
          <button
            type="button"
            className="mr-2 rounded border px-3 py-1"
            onClick={() => {
              onAccept(suggestion.text);
              setSuggestion(undefined);
            }}
          >
            Use this
          </button>
          <button type="button" className="rounded border px-3 py-1" onClick={() => setSuggestion(undefined)}>
            Discard
          </button>
        </div>
      )}
    </div>
  );
}
